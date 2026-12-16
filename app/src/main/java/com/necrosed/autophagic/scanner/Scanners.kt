package com.necrosed.autophagic.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.ParcelFileDescriptor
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

    private const val SAMPLE = 64 * 1024

    /**
     * Cheap pre-filter: SHA-256 over size + first 64 KB + last 64 KB. Two files with different
     * partial hashes cannot be identical, so multi-GB videos are only fully read when their
     * head and tail already match.
     */
    fun partialHash(context: Context, uri: Uri, size: Long): String? = try {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            ParcelFileDescriptor.AutoCloseInputStream(pfd).use { stream ->
                val ch = stream.channel
                val digest = MessageDigest.getInstance("SHA-256")
                digest.update(size.toString().toByteArray())
                val head = java.nio.ByteBuffer.allocate(minOf(SAMPLE.toLong(), size).toInt())
                ch.position(0); while (head.hasRemaining() && ch.read(head) > 0) { }
                digest.update(head.array(), 0, head.position())
                if (size > SAMPLE) {
                    val tailLen = minOf(SAMPLE.toLong(), size - SAMPLE).toInt()
                    val tail = java.nio.ByteBuffer.allocate(tailLen)
                    ch.position(size - tailLen); while (tail.hasRemaining() && ch.read(tail) > 0) { }
                    digest.update(tail.array(), 0, tail.position())
                }
                digest.digest().joinToString("") { "%02x".format(it) }
            }
        }
    } catch (_: Exception) { null }

    fun hashUri(context: Context, uri: Uri): String? = try {
        val digest = MessageDigest.getInstance("SHA-256")
        val ok = context.contentResolver.openInputStream(uri)?.use { stream ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val read = stream.read(buf)
                if (read == -1) break
                digest.update(buf, 0, read)
            }
            true
        } ?: false
        if (ok) digest.digest().joinToString("") { "%02x".format(it) } else null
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

    /**
     * Hamming distance <= 6 of 64 bits (~90% identical structure).
     * Was 10, which grouped different screenshots of the same app UI as "duplicates".
     * Visual groups are always SUGGESTIONS: they must be reviewed, never auto-selected.
     */
    const val SIMILARITY_THRESHOLD_BITS = 6

    private const val N = 32
    // cos(pi * u * (2x + 1) / (2N)) for u in 0..7, x in 0..N-1 — computed once, not 65 000 times per image
    private val COS = Array(8) { u -> DoubleArray(N) { x -> cos(PI * u * (2 * x + 1) / (2.0 * N)) } }

    fun hashUri(context: Context, uri: Uri): Long? {
      return try {
        // Pass 1: bounds only. A 100-megapixel photo decoded at full size would OOM.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val shortSide = minOf(bounds.outWidth, bounds.outHeight)
        if (shortSide <= 0) return null
        var sample = 1
        while (shortSide / (sample * 2) >= 64) sample *= 2

        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val bitmap = BitmapFactory.decodeStream(stream, null, options)
            if (bitmap == null) null
            else try { computeHash(bitmap) } finally { if (!bitmap.isRecycled) bitmap.recycle() }
        }
      } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null }
    }

    private fun computeHash(bitmap: Bitmap): Long {
        val resized = Bitmap.createScaledBitmap(bitmap, N, N, true)
        val pixels = DoubleArray(N * N)
        for (y in 0 until N) for (x in 0 until N) {
            val px = resized.getPixel(x, y)
            pixels[y * N + x] = 0.299 * ((px shr 16) and 0xFF) + 0.587 * ((px shr 8) and 0xFF) + 0.114 * (px and 0xFF)
        }
        if (resized !== bitmap && !resized.isRecycled) resized.recycle()

        val dct = DoubleArray(64)
        for (u in 0 until 8) for (v in 0 until 8) {
            var sum = 0.0
            for (y in 0 until N) {
                val cy = COS[v][y]
                for (x in 0 until N) sum += pixels[y * N + x] * COS[u][x] * cy
            }
            val cu = if (u == 0) 1.0 / Math.sqrt(2.0) else 1.0
            val cv = if (v == 0) 1.0 / Math.sqrt(2.0) else 1.0
            dct[u * 8 + v] = (2.0 / N) * cu * cv * sum
        }
        val mean = dct.drop(1).average()
        var hash = 0L
        dct.forEachIndexed { i, v -> if (v > mean) hash = hash or (1L shl i) }
        return hash
    }

    fun hammingDistance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)
    fun similarity(a: Long, b: Long): Float = 1f - hammingDistance(a, b) / 64f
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
