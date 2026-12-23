package com.necrosed.autophagic.data.repository

import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.necrosed.autophagic.core.FileCategory
import com.necrosed.autophagic.core.Squarify
import com.necrosed.autophagic.core.TItem
import com.necrosed.autophagic.data.db.AutophagicDatabase
import com.necrosed.autophagic.data.db.dao.CountBytes
import com.necrosed.autophagic.data.db.dao.SizeChange
import com.necrosed.autophagic.data.db.entity.*
import com.necrosed.autophagic.scanner.FsProgress
import com.necrosed.autophagic.scanner.FsScanner
import com.necrosed.autophagic.scanner.ScanMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import kotlin.coroutines.cancellation.CancellationException

// ═══════════════════════════════════════════════════════════════
// STORAGE REPOSITORY — scans, map levels, analysis, comparison, actions
// ═══════════════════════════════════════════════════════════════

data class FileFilter(
    val minSize: Long = 0L,
    val maxSize: Long = Long.MAX_VALUE,
    val modifiedBefore: Long = Long.MAX_VALUE,
    val category: String? = null,
    val ext: String? = null,
    val query: String? = null
)

/** One rectangle of the treemap. [node] is null for the synthetic "N more items" tile. */
data class MapTile(
    val id: Long,
    val node: FsNodeEntity?,
    val weight: Long,
    val label: String,
    val inner: List<MapTile> = emptyList()
)

data class MapLevel(
    val dir: FsNodeEntity,
    val tiles: List<MapTile>,
    val foldedCount: Int,
    val foldedBytes: Long
)

data class Finding(
    val title: String,
    val detail: String,
    val count: Long,
    val bytes: Long,
    val filter: FileFilter?,
    val action: String
)

data class Comparison(
    val older: ScanSessionEntity,
    val newer: ScanSessionEntity,
    val comparable: Boolean,
    val added: CountBytes,
    val removed: CountBytes,
    val resized: CountBytes,
    val addedFiles: List<FsNodeEntity>,
    val removedFiles: List<FsNodeEntity>,
    val resizedFiles: List<SizeChange>,
    val dirChanges: List<SizeChange>
)

data class HashResult(val md5: String, val sha1: String, val sha256: String)

class StorageRepository(
    private val db: AutophagicDatabase,
    private val context: Context
) {
    private val dao = db.fsDao()
    val scanner = FsScanner(context)

    companion object {
        private val scanLock = Mutex()
        const val KEEP_SCANS = 6
        private const val NESTED_TILES = 10
        private const val NESTED_PARENTS = 24
    }

    // ─── OBSERVE ────────────────────────────────────────────────

    fun observeSessions(): Flow<List<ScanSessionEntity>> = dao.observeSessions()
    fun observeLatest(): Flow<ScanSessionEntity?> = dao.observeLatestComplete()
    suspend fun latest(): ScanSessionEntity? = dao.latestComplete()
    suspend fun session(id: Long) = dao.session(id)
    suspend fun setPinned(id: Long, pinned: Boolean) = dao.setPinned(id, pinned)

    suspend fun deleteSession(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteNodes(id); dao.deleteIssues(id); dao.deleteSession(id)
    }

    // ─── SCAN ───────────────────────────────────────────────────

    /** Returns null if a scan is already running. Cancellation removes the partial scan. */
    suspend fun runScan(
        mode: ScanMode,
        customPaths: List<String>,
        onProgress: (FsProgress) -> Unit
    ): ScanSessionEntity? = withContext(Dispatchers.IO) {
        if (!scanLock.tryLock()) return@withContext null
        var scanId = 0L
        try {
            dao.failStaleRunning(System.currentTimeMillis())   // we hold the lock: any RUNNING row is a leftover
            val access = if (mode == ScanMode.MEDIA || !scanner.hasFullAccess()) ScanAccess.MEDIA else ScanAccess.FULL
            val started = ScanSessionEntity(
                startedAt = System.currentTimeMillis(), mode = mode.name, access = access,
                rootPath = scanner.storageRoot.absolutePath
            )
            scanId = dao.insertSession(started)

            val out = scanner.scan(scanId, mode, customPaths, dao, onProgress)
            val done = started.copy(
                id = scanId, finishedAt = System.currentTimeMillis(), status = ScanStatus.COMPLETE,
                fileCount = out.files, dirCount = out.dirs, totalBytes = out.bytes,
                errorCount = out.errors, volumeTotal = out.volumeTotal, volumeFree = out.volumeFree
            )
            dao.updateSession(done)

            // Keep history bounded: snapshots cost storage themselves.
            dao.unpinnedBeyond(KEEP_SCANS).forEach { old ->
                if (old != scanId) { dao.deleteNodes(old); dao.deleteIssues(old); dao.deleteSession(old) }
            }
            done
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                if (scanId != 0L) { dao.deleteNodes(scanId); dao.deleteIssues(scanId); dao.deleteSession(scanId) }
            }
            throw e
        } catch (e: Exception) {
            if (scanId != 0L) {
                dao.deleteNodes(scanId); dao.deleteIssues(scanId)
                dao.session(scanId)?.let { dao.updateSession(it.copy(status = ScanStatus.FAILED, finishedAt = System.currentTimeMillis())) }
            }
            throw e
        } finally {
            scanLock.unlock()
        }
    }

    // ─── MAP / EXPLORER ─────────────────────────────────────────

    suspend fun rootOf(scanId: Long): FsNodeEntity? = dao.root(scanId)
    suspend fun node(scanId: Long, nodeId: Long): FsNodeEntity? = dao.node(scanId, nodeId)

    suspend fun breadcrumbs(scanId: Long, nodeId: Long): List<FsNodeEntity> {
        val out = ArrayList<FsNodeEntity>()
        var cur = dao.node(scanId, nodeId)
        var guard = 0
        while (cur != null && guard++ < 64) {
            out += cur
            cur = if (cur.parentId == 0L) null else dao.node(scanId, cur.parentId)
        }
        return out.reversed()
    }

    /** One treemap level: heaviest children (bounded tile count) + nested top children. */
    suspend fun mapLevel(scanId: Long, dirId: Long): MapLevel? = withContext(Dispatchers.IO) {
        val dir = dao.node(scanId, dirId) ?: return@withContext null
        val children = dao.childrenBySize(scanId, dirId, 400)
        val keep = Squarify.foldSmall(children.map { TItem(it.nodeId, it.sizeBytes) }, maxTiles = 60).first
            .filter { it.id != Squarify.OTHER_ID }
        val byId = children.associateBy { it.nodeId }

        var nestedBudget = NESTED_PARENTS
        val tiles = ArrayList<MapTile>(keep.size + 1)
        for (item in keep) {
            val n = byId.getValue(item.id)
            val inner = if (n.isDir && nestedBudget-- > 0) {
                dao.childrenBySize(scanId, n.nodeId, NESTED_TILES).filter { it.sizeBytes > 0 }
                    .map { MapTile(it.nodeId, it, it.sizeBytes, it.name) }
            } else emptyList()
            tiles += MapTile(n.nodeId, n, n.sizeBytes, n.name, inner)
        }

        // Everything in this directory that is not in a listed tile: small items, files that a
        // LARGE scan did not store, unreadable content. Computed from the directory total so the
        // map always adds up to the real size.
        val remainderBytes = (dir.sizeBytes - keep.sumOf { it.weight }).coerceAtLeast(0L)
        val remainderCount = (dao.childCount(scanId, dirId) - keep.size).coerceAtLeast(0)
        if (remainderBytes > 0L) {
            tiles += MapTile(
                Squarify.OTHER_ID, null, remainderBytes,
                if (remainderCount > 0) "$remainderCount more items" else "not listed"
            )
        }
        MapLevel(dir, tiles, remainderCount, remainderBytes)
    }

    suspend fun explorerPage(scanId: Long, parentId: Long, bySize: Boolean, offset: Int, limit: Int = 200): List<FsNodeEntity> =
        if (bySize) dao.childrenPageBySize(scanId, parentId, limit, offset)
        else dao.childrenByName(scanId, parentId, limit, offset)

    suspend fun childCount(scanId: Long, parentId: Long) = dao.childCount(scanId, parentId)

    // ─── ANALYSIS ───────────────────────────────────────────────

    suspend fun files(scanId: Long, f: FileFilter, limit: Int, offset: Int = 0): List<FsNodeEntity> =
        dao.filesFiltered(scanId, f.minSize, f.maxSize, f.modifiedBefore, f.category, f.ext?.lowercase(),
            f.query?.takeIf { it.isNotBlank() }, limit, offset)

    suspend fun totals(scanId: Long, f: FileFilter): CountBytes =
        dao.filteredTotals(scanId, f.minSize, f.maxSize, f.modifiedBefore, f.category, f.ext?.lowercase(),
            f.query?.takeIf { it.isNotBlank() })

    /**
     * A folder that only wraps one big child (Download → Quick Share → Terminus, all 6.0 GB)
     * says the same thing three times. Keep the deepest one.
     */
    suspend fun largestDirs(scanId: Long, limit: Int): List<FsNodeEntity> {
        val all = dao.largestDirs(scanId, limit * 4)
        return all.filter { d ->
            all.none { c -> c.nodeId != d.nodeId && c.path.startsWith(d.path + "/") && c.sizeBytes >= d.sizeBytes * 0.95 }
        }.take(limit)
    }
    suspend fun categoryStats(scanId: Long) = dao.categoryStats(scanId)
    suspend fun extensionStats(scanId: Long, limit: Int = 30) = dao.extensionStats(scanId, limit)
    suspend fun issues(scanId: Long) = dao.issues(scanId, 300)
    suspend fun emptyDirs(scanId: Long, limit: Int = 200) = dao.emptyDirs(scanId, limit)

    /** Rule-based and factual. Never says "safe to delete": old or large does not mean disposable. */
    suspend fun findings(scan: ScanSessionEntity): List<Finding> = withContext(Dispatchers.IO) {
        val id = scan.id
        val now = System.currentTimeMillis()
        val yearAgo = now - 365L * 86_400_000L
        val gb = 1024L * 1024 * 1024
        val mb = 1024L * 1024
        val out = ArrayList<Finding>()

        suspend fun add(title: String, detail: (CountBytes) -> String, f: FileFilter, action: String) {
            val t = totals(id, f)
            if (t.cnt > 0) out += Finding(title, detail(t), t.cnt, t.bytes, f, action)
        }

        add("IN ANDROID'S TRASH", { "${it.cnt} deleted files (${fmt(it.bytes)}) are still stored in Android's trash. Android removes them by itself after about 30 days." },
            FileFilter(query = ".trashed-"), "Show")
        for (e in listOf("tmp", "temp", "crdownload", "part")) {
            add("TEMPORARY FILES (.$e)", { "${it.cnt} files, ${fmt(it.bytes)}. Apps normally clean these up; a few may belong to a download still in progress." },
                FileFilter(ext = e), "Show")
        }
        add("VERY LARGE FILES", { "${it.cnt} files over 1 GB occupy ${fmt(it.bytes)} in total." },
            FileFilter(minSize = gb), "Review")
        add("LARGE FILES NOT MODIFIED IN A YEAR", { "${it.cnt} files over 200 MB, unchanged for 12+ months: ${fmt(it.bytes)}." },
            FileFilter(minSize = 200 * mb, modifiedBefore = yearAgo), "Review or move")
        add("LARGE ARCHIVES", { "${it.cnt} archives over 100 MB: ${fmt(it.bytes)}. Contents have not been inspected." },
            FileFilter(minSize = 100 * mb, category = FileCategory.ARCHIVE.name), "Inspect")
        add("INSTALLER FILES", { "${it.cnt} APK/installer files over 50 MB: ${fmt(it.bytes)}." },
            FileFilter(minSize = 50 * mb, category = FileCategory.APK.name), "Review installers")
        add("LARGE FILES, UNKNOWN TYPE", { "${it.cnt} files over 100 MB with an unrecognised extension: ${fmt(it.bytes)}." },
            FileFilter(minSize = 100 * mb, category = FileCategory.OTHER.name), "Inspect properties")

        val empties = dao.emptyDirCount(id)
        if (empties > 0) out += Finding("EMPTY DIRECTORIES", "$empties directories contain nothing.", empties.toLong(), 0L, null, "Remove if desired")
        out
    }

    // ─── COMPARISON ─────────────────────────────────────────────

    suspend fun compare(olderId: Long, newerId: Long): Comparison? = withContext(Dispatchers.IO) {
        val a = dao.session(olderId) ?: return@withContext null
        val b = dao.session(newerId) ?: return@withContext null
        Comparison(
            older = a, newer = b,
            // Different access modes see different sets of files; the diff would mislead.
            comparable = a.access == b.access,
            added = dao.addedTotals(a.id, b.id), removed = dao.removedTotals(a.id, b.id),
            resized = dao.resizedTotals(a.id, b.id),
            addedFiles = dao.addedFiles(a.id, b.id, 100), removedFiles = dao.removedFiles(a.id, b.id, 100),
            resizedFiles = dao.resizedFiles(a.id, b.id, 100), dirChanges = dao.directoryChanges(a.id, b.id, 50)
        )
    }

    // ─── FILE ACTIONS ───────────────────────────────────────────

    /** Android 11+, MediaStore-backed rows: the system's own trash confirmation. */
    fun buildTrashRequest(nodes: List<FsNodeEntity>): IntentSender? {
        val uris = nodes.mapNotNull { it.uri?.let(Uri::parse) }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || uris.isEmpty() || uris.size != nodes.size) return null
        return MediaStore.createTrashRequest(context.contentResolver, uris, true).intentSender
    }

    /** Direct delete (all-files access). Returns the nodes that were really removed. */
    suspend fun deleteDirect(scanId: Long, nodes: List<FsNodeEntity>): List<FsNodeEntity> = withContext(Dispatchers.IO) {
        nodes.filter { n ->
            try {
                if (n.uri != null) context.contentResolver.delete(Uri.parse(n.uri), null, null) > 0
                else File(n.path).let { it.exists() && it.delete() }
            } catch (_: Exception) { false }
        }
    }

    /** Keeps the stored scan consistent with the disk after files were removed. */
    suspend fun forgetRemoved(scanId: Long, removed: List<FsNodeEntity>) = withContext(Dispatchers.IO) {
        for (n in removed) {
            if (n.isDir) continue
            dao.shrinkAncestors(scanId, n.path, n.sizeBytes)
            dao.shrinkSession(scanId, n.sizeBytes)
            dao.deleteFileByPath(scanId, n.path)
        }
    }

    suspend fun hash(node: FsNodeEntity): HashResult? = withContext(Dispatchers.IO) {
        try {
            val md5 = MessageDigest.getInstance("MD5")
            val sha1 = MessageDigest.getInstance("SHA-1")
            val sha256 = MessageDigest.getInstance("SHA-256")
            val stream: InputStream = node.uri?.let { context.contentResolver.openInputStream(Uri.parse(it)) }
                ?: File(node.path).inputStream()
            stream.use { s ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = s.read(buf)
                    if (n < 0) break
                    md5.update(buf, 0, n); sha1.update(buf, 0, n); sha256.update(buf, 0, n)
                }
            }
            HashResult(hex(md5.digest()), hex(sha1.digest()), hex(sha256.digest()))
        } catch (_: Exception) { null }
    }

    // ─── REPORT EXPORT ──────────────────────────────────────────

    suspend fun report(scan: ScanSessionEntity, format: String): String = withContext(Dispatchers.IO) {
        val id = scan.id
        val top = files(id, FileFilter(), 500)
        val dirs = largestDirs(id, 50)
        val cats = categoryStats(id)
        val issues = issues(id)
        when (format) {
            "CSV" -> buildString {
                appendLine("path,size_bytes,category,modified_ms")
                top.forEach { appendLine("${csv(it.path)},${it.sizeBytes},${it.category},${it.modified}") }
            }
            "JSON" -> buildString {
                append("{\"scan\":{\"id\":${scan.id},\"started\":${scan.startedAt},\"mode\":\"${scan.mode}\",")
                append("\"access\":\"${scan.access}\",\"files\":${scan.fileCount},\"dirs\":${scan.dirCount},")
                append("\"bytes\":${scan.totalBytes},\"errors\":${scan.errorCount}},")
                append("\"categories\":[").append(cats.joinToString(",") { "{\"category\":\"${it.category}\",\"files\":${it.cnt},\"bytes\":${it.bytes}}" }).append("],")
                append("\"directories\":[").append(dirs.joinToString(",") { "{\"path\":${json(it.path)},\"bytes\":${it.sizeBytes}}" }).append("],")
                append("\"largest_files\":[").append(top.joinToString(",") { "{\"path\":${json(it.path)},\"bytes\":${it.sizeBytes},\"category\":\"${it.category}\"}" }).append("],")
                append("\"unreadable\":[").append(issues.joinToString(",") { "{\"path\":${json(it.path)},\"reason\":\"${it.reason}\"}" }).append("]}")
            }
            else -> buildString {
                appendLine("AUTOPHAGIC :: STORAGE REPORT")
                appendLine("ACCESS ${scan.access}  MODE ${scan.mode}")
                appendLine("FILES ${scan.fileCount}  DIRS ${scan.dirCount}  SCANNED ${fmt(scan.totalBytes)}  ERRORS ${scan.errorCount}")
                if (scan.access == ScanAccess.MEDIA) appendLine("NOTE: MediaStore scan. Files outside indexed media/downloads/documents are not included.")
                appendLine("\nTOP DIRECTORIES"); dirs.take(15).forEach { appendLine("%-10s %s".format(fmt(it.sizeBytes), it.path)) }
                appendLine("\nCATEGORIES"); cats.forEach { appendLine("%-10s %-10s %d files".format(it.category, fmt(it.bytes), it.cnt)) }
                appendLine("\nLARGEST FILES"); top.take(30).forEach { appendLine("%-10s %s".format(fmt(it.sizeBytes), it.path)) }
                if (issues.isNotEmpty()) { appendLine("\nNOT READABLE"); issues.take(30).forEach { appendLine("${it.reason}  ${it.path}") } }
            }
        }
    }

    private fun csv(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
    private fun json(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    private fun fmt(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1_048_576L -> "${bytes / 1024} KB"
        bytes < 1_073_741_824L -> "${bytes / 1_048_576} MB"
        else -> "${"%.1f".format(bytes / 1_073_741_824.0)} GB"
    }
}
