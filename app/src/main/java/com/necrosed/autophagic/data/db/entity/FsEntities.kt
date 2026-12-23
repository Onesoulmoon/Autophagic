package com.necrosed.autophagic.data.db.entity

import androidx.room.*

// ═══════════════════════════════════════════════════════════════
// STORAGE MAP ENTITIES (schema v3)
//
// scan_sessions — one row per filesystem scan (also the snapshot)
// fs_nodes      — every directory and file seen by a scan
// scan_issues   — paths the scan could not read (shown honestly)
//
// Node ids are per-scan counters, so (scan_id, node_id) is the key.
// Directory rows hold RECURSIVE size and counts, written when the
// walker leaves the directory.
// ═══════════════════════════════════════════════════════════════

object ScanAccess {
    const val FULL  = "FULL"    // all-files access: real filesystem walk
    const val MEDIA = "MEDIA"   // MediaStore only: indexed media/downloads/docs
}

object ScanStatus {
    const val RUNNING   = "RUNNING"
    const val COMPLETE  = "COMPLETE"
    const val CANCELLED = "CANCELLED"
    const val FAILED    = "FAILED"
}

@Entity(
    tableName = "scan_sessions",
    indices = [Index(value = ["started_at"])]
)
data class ScanSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "finished_at") val finishedAt: Long? = null,
    @ColumnInfo(name = "mode") val mode: String,
    @ColumnInfo(name = "access") val access: String,
    @ColumnInfo(name = "root_path") val rootPath: String,
    @ColumnInfo(name = "status") val status: String = ScanStatus.RUNNING,
    @ColumnInfo(name = "file_count") val fileCount: Long = 0,
    @ColumnInfo(name = "dir_count") val dirCount: Long = 0,
    @ColumnInfo(name = "total_bytes") val totalBytes: Long = 0,
    @ColumnInfo(name = "error_count") val errorCount: Int = 0,
    @ColumnInfo(name = "volume_total") val volumeTotal: Long = 0,
    @ColumnInfo(name = "volume_free") val volumeFree: Long = 0,
    @ColumnInfo(name = "pinned") val pinned: Boolean = false
)

@Entity(
    tableName = "fs_nodes",
    primaryKeys = ["scan_id", "node_id"],
    indices = [
        Index(value = ["scan_id", "parent_id", "size_bytes"]),
        Index(value = ["scan_id", "size_bytes"]),
        Index(value = ["scan_id", "path"]),
        Index(value = ["scan_id", "category"])
    ]
)
data class FsNodeEntity(
    @ColumnInfo(name = "scan_id") val scanId: Long,
    @ColumnInfo(name = "node_id") val nodeId: Long,
    // 0 = no parent (root)
    @ColumnInfo(name = "parent_id") val parentId: Long,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "path") val path: String,
    @ColumnInfo(name = "is_dir") val isDir: Boolean,
    // Files: own size. Directories: recursive size.
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "file_count") val fileCount: Long,
    @ColumnInfo(name = "dir_count") val dirCount: Long,
    @ColumnInfo(name = "modified") val modified: Long,
    @ColumnInfo(name = "ext") val ext: String,
    // FileCategory.name
    @ColumnInfo(name = "category") val category: String,
    @ColumnInfo(name = "mime") val mime: String,
    // content:// URI in MEDIA mode, null in FULL mode
    @ColumnInfo(name = "uri") val uri: String?,
    // bit 0 = hidden, bit 1 = unreadable directory
    @ColumnInfo(name = "flags") val flags: Int
) {
    val isHidden get() = flags and FLAG_HIDDEN != 0
    val isUnreadable get() = flags and FLAG_UNREADABLE != 0

    companion object {
        const val FLAG_HIDDEN = 1
        const val FLAG_UNREADABLE = 2
    }
}

@Entity(
    tableName = "scan_issues",
    indices = [Index(value = ["scan_id"])]
)
data class ScanIssueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "scan_id") val scanId: Long,
    @ColumnInfo(name = "path") val path: String,
    @ColumnInfo(name = "reason") val reason: String
)
