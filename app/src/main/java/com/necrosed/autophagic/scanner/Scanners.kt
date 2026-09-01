package com.necrosed.autophagic.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.necrosed.autophagic.data.db.entity.BiomassItemEntity
import com.necrosed.autophagic.data.db.entity.MassClassNames
import com.necrosed.autophagic.data.db.entity.ProjectClusterEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import kotlin.math.cos
import kotlin.math.PI

// ═══════════════════════════════════════════════════════════════
// CONTENT HASHER — SHA-256 exact hash
//
// Computes a SHA-256 digest over file content via ContentResolver.
// Byte-identical files will always produce the same hash.
// Used for Tier 1 duplicate detection.
// ═══════════════════════════════════════════════════════════════

object ContentHasher {

    fun hashUri(context: Context, uri: Uri): String? = try {
        val digest = MessageDigest.getInstance("SHA-256")
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val buf = ByteArray(8192)
            var read: Int
            while (stream.read(buf).also { read = it } != -1) {
                digest.update(buf, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    } catch (_: Exception) { null }
}

// ═══════════════════════════════════════════════════════════════
// PERCEPTUAL HASHER — DCT-based pHash for images
//
// Produces a 64-bit hash representing the visual structure of
// an image. Similar images produce hashes with small Hamming
// distance (few bits different).
//
// Algorithm:
//   1. Resize image to 32×32 grayscale
//   2. Apply 2D DCT across the 32×32 grid
//   3. Take the top-left 8×8 DCT coefficients (low frequencies)
//   4. Compute mean of these 64 values
//   5. Each bit: 1 if coefficient > mean, 0 otherwise
//   6. Result: 64-bit integer representing visual fingerprint
//
// Hamming distance ≤ 10 → visually similar (90%+ match)
// Hamming distance ≤ 5  → near-identical
// ═══════════════════════════════════════════════════════════════

object PerceptualHasher {

    const val SIMILARITY_THRESHOLD_BITS = 10   // Hamming distance ≤ 10 = similar

    fun hashUri(context: Context, uri: Uri): Long? = try {
        val options = BitmapFactory.Options().apply {
            inSampleSize   = 4    // Pre-scale for efficiency
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val bitmap = BitmapFactory.decodeStream(stream, null, options)
                ?: return null
            val hash = computeHash(bitmap)
            bitmap.recycle()
            hash
        }
    } catch (_: Exception) { null }

    private fun computeHash(bitmap: Bitmap): Long {
        // Step 1: Resize to 32×32
        val resized = Bitmap.createScaledBitmap(bitmap, 32, 32, true)
        val size    = 32

        // Step 2: Convert to grayscale double array
        val pixels = DoubleArray(size * size)
        for (y in 0 until size) {
            for (x in 0 until size) {
                val px = resized.getPixel(x, y)
                val r  = (px shr 16) and 0xFF
                val g  = (px shr 8)  and 0xFF
                val b  = px          and 0xFF
                pixels[y * size + x] = 0.299 * r + 0.587 * g + 0.114 * b
            }
        }
        resized.recycle()

        // Step 3: 2D DCT — compute for top-left 8×8 block only
        val dct = DoubleArray(64)
        for (u in 0 until 8) {
            for (v in 0 until 8) {
                var sum = 0.0
                for (y in 0 until size) {
                    for (x in 0 until size) {
                        sum += pixels[y * size + x] *
                            cos(PI * u * (2 * x + 1) / (2.0 * size)) *
                            cos(PI * v * (2 * y + 1) / (2.0 * size))
                    }
                }
                val cu = if (u == 0) 1.0 / Math.sqrt(2.0) else 1.0
                val cv = if (v == 0) 1.0 / Math.sqrt(2.0) else 1.0
                dct[u * 8 + v] = (2.0 / size) * cu * cv * sum
            }
        }

        // Step 4: Mean (exclude DC component at [0,0])
        val mean = dct.drop(1).average()

        // Step 5: Build 64-bit hash
        var hash = 0L
        dct.forEachIndexed { i, v -> if (v > mean) hash = hash or (1L shl i) }
        return hash
    }

    fun hammingDistance(a: Long, b: Long): Int =
        java.lang.Long.bitCount(a xor b)

    fun similarity(a: Long, b: Long): Float =
        1f - hammingDistance(a, b) / 64f
}

// ═══════════════════════════════════════════════════════════════
// MASS CLASSIFIER
//
// Assigns a MassClass to each BiomassItem based on:
//   AGE        → how long since date_modified
//   ACTIVITY   → proxied by date_modified (MediaStore doesn't
//                expose last-accessed reliably)
//   TYPE       → mime type signals (cache dirs, temp files)
//
// Classification is a recommendation — it does not delete anything.
// ═══════════════════════════════════════════════════════════════

object MassClassifier {

    private const val ACTIVE_THRESHOLD_DAYS  = 7L
    private const val STABLE_THRESHOLD_DAYS  = 90L
    // Beyond STABLE_THRESHOLD_DAYS = DORMANT

    // MIME types and path patterns that signal WASTE
    private val WASTE_MIMES = setOf(
        "application/octet-stream"  // Generic, often temp
    )
    private val WASTE_PATH_PATTERNS = listOf(
        ".tmp", ".temp", "/.cache/", "/cache/", "/tmp/",
        "thumbs.db", ".DS_Store", "desktop.ini"
    )

    fun classify(item: BiomassItemEntity, now: Long = System.currentTimeMillis()): String {
        // Already marked redundant by deduplication engine — preserve that
        if (item.massClass == MassClassNames.REDUNDANT) return MassClassNames.REDUNDANT

        // Check for waste signals first
        val lowerPath = item.relativePath.lowercase()
        val lowerName = item.fileName.lowercase()
        if (WASTE_PATH_PATTERNS.any { lowerPath.contains(it) || lowerName.contains(it) })
            return MassClassNames.WASTE

        // Classify by age of last modification
        val ageDays = (now - item.dateModified) / (24L * 60 * 60 * 1000)
        return when {
            ageDays <= ACTIVE_THRESHOLD_DAYS -> MassClassNames.ACTIVE
            ageDays <= STABLE_THRESHOLD_DAYS -> MassClassNames.STABLE
            else                             -> MassClassNames.DORMANT
        }
    }

    fun classifyBatch(
        items: List<BiomassItemEntity>,
        now: Long = System.currentTimeMillis()
    ): List<Pair<Long, String>> =
        items.map { item -> item.id to classify(item, now) }
}

// ═══════════════════════════════════════════════════════════════
// PROJECT DETECTOR
//
// Identifies clusters of files in a common directory that look
// like an abandoned project — grouped code, assets, documents.
// These are offered for NECROWARE handoff, never auto-moved.
// ═══════════════════════════════════════════════════════════════

object ProjectDetector {

    private const val MIN_FILES_IN_CLUSTER    = 5
    private const val MIN_CLUSTER_SIZE_BYTES  = 512 * 1024L  // 512 KB minimum

    // File extensions that suggest a project cluster
    private val CODE_EXTENSIONS  = setOf("kt", "java", "py", "js", "ts", "html", "css",
        "xml", "gradle", "json", "dart", "swift", "go", "rs")
    private val ASSET_EXTENSIONS = setOf("png", "jpg", "svg", "webp", "gif", "ttf", "mp3")
    private val DOC_EXTENSIONS   = setOf("md", "txt", "pdf", "docx", "xlsx")

    suspend fun detectClusters(
        items: List<BiomassItemEntity>
    ): List<ProjectClusterEntity> = withContext(Dispatchers.Default) {
        // Group dormant files by their top-level relative path
        val dormant = items.filter { it.massClass == MassClassNames.DORMANT }
        val byPath  = dormant.groupBy { extractTopPath(it.relativePath) }

        byPath
            .filter { (_, files) ->
                files.size >= MIN_FILES_IN_CLUSTER &&
                files.sumOf { it.sizeBytes } >= MIN_CLUSTER_SIZE_BYTES &&
                hasProjectSignals(files)
            }
            .map { (path, files) ->
                ProjectClusterEntity(
                    commonPath     = path,
                    fileCount      = files.size,
                    totalSizeBytes = files.sumOf { it.sizeBytes }
                )
            }
    }

    private fun extractTopPath(relativePath: String): String {
        val parts = relativePath.trim('/').split("/")
        return when {
            parts.size >= 2 -> parts.take(2).joinToString("/")
            parts.isNotEmpty() -> parts.first()
            else -> relativePath
        }
    }

    private fun hasProjectSignals(files: List<BiomassItemEntity>): Boolean {
        val extensions = files.map { f ->
            f.fileName.substringAfterLast('.', "").lowercase()
        }.toSet()
        val hasCode   = extensions.any { it in CODE_EXTENSIONS }
        val hasAssets = extensions.any { it in ASSET_EXTENSIONS }
        val hasDocs   = extensions.any { it in DOC_EXTENSIONS }
        // A project cluster has at least 2 of the 3 signal types
        return listOf(hasCode, hasAssets, hasDocs).count { it } >= 2
    }
}
