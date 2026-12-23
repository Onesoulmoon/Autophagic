package com.necrosed.autophagic.scanner

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.core.content.ContextCompat
import com.necrosed.autophagic.core.Categories
import com.necrosed.autophagic.core.FileCategory
import com.necrosed.autophagic.data.db.dao.FsDao
import com.necrosed.autophagic.data.db.entity.FsNodeEntity
import com.necrosed.autophagic.data.db.entity.ScanAccess
import com.necrosed.autophagic.data.db.entity.ScanIssueEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.FileVisitor
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import kotlin.coroutines.coroutineContext

// ═══════════════════════════════════════════════════════════════
// FILESYSTEM SCANNER
//
//  FULL access  : real recursive walk (java.nio, one stat per entry)
//  MEDIA access : MediaStore index, rebuilt into a directory tree
//
// Directory sizes are RECURSIVE and written when the walker leaves a
// directory. Nodes are streamed to Room in batches, so memory stays
// flat for 300 000+ files. Symlinks are skipped (no loops, no double
// counting). Unreadable paths are counted and listed, never hidden.
// ═══════════════════════════════════════════════════════════════

enum class ScanMode(val label: String) {
    QUICK("QUICK"),     // common user folders
    FULL("FULL"),       // everything accessible
    CUSTOM("CUSTOM"),   // chosen folders
    MEDIA("MEDIA"),     // MediaStore only (no special permission)
    LARGE("LARGE")      // FULL walk, but only files >= LARGE_THRESHOLD are stored
}

data class FsProgress(
    val bytes: Long, val files: Long, val dirs: Long, val errors: Int,
    val currentPath: String,
    /** 0..1, an ESTIMATE (used volume bytes vs. bytes seen so far). */
    val estimate: Float
)

data class FsScanOutcome(
    val files: Long, val dirs: Long, val bytes: Long, val errors: Int,
    val volumeTotal: Long, val volumeFree: Long
)

class FsScanner(private val context: Context) {

    companion object {
        const val LARGE_THRESHOLD = 100L * 1024 * 1024
        private const val BATCH = 1000
        private const val MAX_ISSUES = 300
        private val QUICK_FOLDERS = listOf(
            "DCIM", "Pictures", "Movies", "Music", "Download", "Documents",
            "Podcasts", "Recordings", "Audiobooks", "Android/media"
        )
    }

    val storageRoot: File get() = Environment.getExternalStorageDirectory()

    /** True only when a real filesystem walk can see (most of) shared storage. */
    fun hasFullAccess(): Boolean = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> Environment.isExternalStorageManager()
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> false   // scoped storage, no legacy opt-out at targetSdk 34
        else -> ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun topLevelFolders(): List<File> =
        (storageRoot.listFiles() ?: emptyArray()).filter { it.isDirectory && !it.name.startsWith(".") }
            .sortedBy { it.name.lowercase() }

    fun volumeStats(): Pair<Long, Long> = try {
        val s = StatFs(storageRoot.path)
        (s.blockCountLong * s.blockSizeLong) to (s.availableBlocksLong * s.blockSizeLong)
    } catch (_: Exception) { 0L to 0L }

    // ─── ENTRY POINT ────────────────────────────────────────────

    suspend fun scan(
        scanId: Long,
        mode: ScanMode,
        customPaths: List<String>,
        dao: FsDao,
        onProgress: (FsProgress) -> Unit
    ): FsScanOutcome = withContext(Dispatchers.IO) {
        val (volTotal, volFree) = volumeStats()
        val ctx = Ctx(scanId, dao, onProgress, volTotal - volFree,
            minStore = if (mode == ScanMode.LARGE) LARGE_THRESHOLD else 0L)

        if (mode == ScanMode.MEDIA || !hasFullAccess()) {
            scanMediaStore(ctx)
        } else {
            val rootPath = storageRoot.absolutePath
            when (mode) {
                ScanMode.FULL, ScanMode.LARGE -> walk(ctx, storageRoot.toPath(), null)
                else -> {
                    val roots = if (mode == ScanMode.QUICK)
                        QUICK_FOLDERS.map { File(storageRoot, it) }
                    else customPaths.map { File(it) }
                    val tree = DirTree(rootPath, ctx.ids)
                    roots.filter { it.isDirectory }.forEach { walk(ctx, it.toPath(), tree) }
                    tree.flushInto(ctx)
                }
            }
        }
        ctx.flush()
        if (ctx.issues.isNotEmpty()) dao.insertIssues(ctx.issues)
        FsScanOutcome(ctx.files, ctx.dirs, ctx.rootBytes, ctx.errors, volTotal, volFree)
    }

    // ─── CONTEXT ────────────────────────────────────────────────

    private class IdGen { private var n = 1L; fun next() = n++ }

    private class Ctx(
        val scanId: Long, val dao: FsDao, val onProgress: (FsProgress) -> Unit,
        val volumeUsed: Long, val minStore: Long
    ) {
        val ids = IdGen()
        val batch = ArrayList<FsNodeEntity>(BATCH + 8)
        val issues = ArrayList<ScanIssueEntity>()
        var files = 0L; var dirs = 0L; var bytes = 0L; var errors = 0
        var rootBytes = 0L
        var current = ""
        private var lastEmit = 0L

        fun add(n: FsNodeEntity) {
            batch += n
            if (batch.size >= BATCH) flush()
        }

        fun flush() {
            if (batch.isEmpty()) return
            val copy = ArrayList(batch); batch.clear()
            runBlocking { dao.insertNodes(copy) }   // always on a background IO thread
        }

        fun issue(path: String, reason: String) {
            errors++
            if (issues.size < MAX_ISSUES) issues += ScanIssueEntity(scanId = scanId, path = path, reason = reason)
        }

        fun tick(force: Boolean = false) {
            val now = System.currentTimeMillis()
            if (!force && now - lastEmit < 200) return
            lastEmit = now
            val est = if (volumeUsed > 0) (bytes.toDouble() / volumeUsed).coerceIn(0.0, 0.99).toFloat() else 0f
            onProgress(FsProgress(bytes, files, dirs, errors, current, est))
        }
    }

    // ─── ANCESTOR TREE (QUICK / CUSTOM / MEDIA modes) ───────────

    private class DirAcc(val id: Long, val parentId: Long, val name: String, val path: String) {
        var bytes = 0L; var files = 0L; var dirs = 0L; var modified = 0L
    }

    private class DirTree(val rootPath: String, val ids: IdGen) {
        val byPath = LinkedHashMap<String, DirAcc>()
        val byId = HashMap<Long, DirAcc>()

        init {
            val r = DirAcc(ids.next(), 0L, rootPath.substringAfterLast('/').ifEmpty { rootPath }, rootPath)
            byPath[rootPath] = r; byId[r.id] = r
        }

        fun dirFor(path: String): DirAcc {
            byPath[path]?.let { return it }
            val parentPath = path.substringBeforeLast('/', rootPath).ifEmpty { rootPath }
            val parent = if (parentPath == path) byPath.getValue(rootPath) else dirFor(parentPath)
            val d = DirAcc(ids.next(), parent.id, path.substringAfterLast('/'), path)
            byPath[path] = d; byId[d.id] = d
            return d
        }

        /** Rolls children into parents (deepest first) and emits every tree directory. */
        fun flushInto(ctx: Ctx) {
            for (d in byPath.values.sortedByDescending { it.path.length }) {
                byId[d.parentId]?.let { p ->
                    p.bytes += d.bytes; p.files += d.files; p.dirs += d.dirs + 1
                    if (d.modified > p.modified) p.modified = d.modified
                }
                ctx.add(dirNode(ctx.scanId, d.id, d.parentId, d.name, d.path, d.bytes, d.files, d.dirs, d.modified, 0))
            }
            byId[1L]?.let { ctx.rootBytes = it.bytes; ctx.files = it.files; ctx.dirs = it.dirs }
        }
    }

    // ─── FULL WALK ──────────────────────────────────────────────

    private class Frame(val id: Long, val parentId: Long, val path: String, val name: String, val modified: Long) {
        var bytes = 0L; var files = 0L; var dirs = 0L
    }

    private suspend fun walk(ctx: Ctx, start: Path, tree: DirTree?) {
        val job: Job? = coroutineContext[Job]
        val parentAcc = tree?.dirFor(start.parent?.toString() ?: tree.rootPath)
        val stack = ArrayDeque<Frame>()

        val visitor: FileVisitor<Path> = object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (job?.isActive == false) return FileVisitResult.TERMINATE
                val parent = stack.lastOrNull()?.id ?: parentAcc?.id ?: 0L
                val name = dir.fileName?.toString() ?: dir.toString()
                stack.addLast(Frame(ctx.ids.next(), parent, dir.toString(), name, attrs.lastModifiedTime().toMillis()))
                ctx.current = dir.toString()
                return FileVisitResult.CONTINUE
            }

            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (job?.isActive == false) return FileVisitResult.TERMINATE
                if (attrs.isSymbolicLink || !attrs.isRegularFile) return FileVisitResult.CONTINUE
                val frame = stack.last()
                val size = attrs.size()
                frame.bytes += size; frame.files++
                ctx.bytes += size; ctx.files++
                if (size >= ctx.minStore) {
                    val name = file.fileName.toString()
                    val ext = Categories.extensionOf(name)
                    ctx.add(
                        FsNodeEntity(
                            scanId = ctx.scanId, nodeId = ctx.ids.next(), parentId = frame.id,
                            name = name, path = file.toString(), isDir = false, sizeBytes = size,
                            fileCount = 0, dirCount = 0, modified = attrs.lastModifiedTime().toMillis(),
                            ext = ext, category = Categories.of(ext).name, mime = "", uri = null,
                            flags = if (name.startsWith(".")) FsNodeEntity.FLAG_HIDDEN else 0
                        )
                    )
                }
                ctx.tick()
                return FileVisitResult.CONTINUE
            }

            override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult {
                if (job?.isActive == false) return FileVisitResult.TERMINATE
                // Usually a directory Android will not let us open (e.g. Android/data on 11+).
                val parent = stack.lastOrNull()
                ctx.issue(file.toString(), exc.javaClass.simpleName)
                if (parent != null) {
                    parent.dirs++
                    ctx.dirs++
                    ctx.add(dirNode(ctx.scanId, ctx.ids.next(), parent.id,
                        file.fileName?.toString() ?: file.toString(), file.toString(),
                        0, 0, 0, 0, FsNodeEntity.FLAG_UNREADABLE))
                }
                return FileVisitResult.CONTINUE
            }

            override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
                val f = stack.removeLast()
                ctx.dirs++
                ctx.add(dirNode(ctx.scanId, f.id, f.parentId, f.name, f.path, f.bytes, f.files, f.dirs, f.modified,
                    if (f.name.startsWith(".")) FsNodeEntity.FLAG_HIDDEN else 0))
                val up = stack.lastOrNull()
                if (up != null) { up.bytes += f.bytes; up.files += f.files; up.dirs += f.dirs + 1 }
                else if (parentAcc != null) {
                    parentAcc.bytes += f.bytes; parentAcc.files += f.files; parentAcc.dirs += f.dirs + 1
                    if (f.modified > parentAcc.modified) parentAcc.modified = f.modified
                } else ctx.rootBytes = f.bytes
                if (exc != null) ctx.issue(dir.toString(), exc.javaClass.simpleName)
                return FileVisitResult.CONTINUE
            }
        }

        try {
            Files.walkFileTree(start, visitor)
        } catch (e: IOException) {
            ctx.issue(start.toString(), e.javaClass.simpleName)
        }
        ctx.tick(force = true)
        coroutineContext.ensureActive()   // surface cancellation as CancellationException
    }

    // ─── MEDIASTORE FALLBACK ────────────────────────────────────

    private suspend fun scanMediaStore(ctx: Ctx) {
        val rootPath = storageRoot.absolutePath
        val tree = DirTree(rootPath, ctx.ids)
        ctx.issue(
            "$rootPath (everything outside indexed media, downloads and documents)",
            "ALL_FILES_ACCESS_NOT_GRANTED"
        )
        MediaScanner(context).scanAsFlow(0L).collect { item ->
            coroutineContext.ensureActive()
            val rel = item.relativePath
            val dirPath = when {
                rel.startsWith("/") -> rel.substringBeforeLast('/')                       // API < 29: full DATA path
                rel.isBlank() -> rootPath
                else -> rootPath + "/" + rel.trim('/')
            }
            val dir = tree.dirFor(dirPath)
            val ext = Categories.extensionOf(item.fileName)
            val size = item.sizeBytes
            dir.bytes += size; dir.files++
            if (item.dateModified > dir.modified) dir.modified = item.dateModified
            ctx.bytes += size; ctx.files++
            ctx.current = dirPath
            ctx.add(
                FsNodeEntity(
                    scanId = ctx.scanId, nodeId = ctx.ids.next(), parentId = dir.id,
                    name = item.fileName, path = "$dirPath/${item.fileName}", isDir = false,
                    sizeBytes = size, fileCount = 0, dirCount = 0, modified = item.dateModified,
                    ext = ext, category = Categories.of(ext, item.mimeType).name,
                    mime = item.mimeType, uri = item.contentUri,
                    flags = if (item.fileName.startsWith(".")) FsNodeEntity.FLAG_HIDDEN else 0
                )
            )
            ctx.tick()
        }
        tree.flushInto(ctx)
        ctx.tick(force = true)
    }
}

private fun dirNode(
    scanId: Long, id: Long, parent: Long, name: String, path: String,
    bytes: Long, files: Long, dirs: Long, modified: Long, flags: Int
) = FsNodeEntity(
    scanId = scanId, nodeId = id, parentId = parent, name = name, path = path, isDir = true,
    sizeBytes = bytes, fileCount = files, dirCount = dirs, modified = modified,
    ext = "", category = FileCategory.FOLDER.name, mime = "", uri = null, flags = flags
)
