package com.necrosed.autophagic.data.db.dao

import androidx.room.*
import com.necrosed.autophagic.data.db.entity.*
import kotlinx.coroutines.flow.Flow

data class CategoryStat(val category: String, val cnt: Long, val bytes: Long)
data class ExtStat(val ext: String, val cnt: Long, val bytes: Long)
data class CountBytes(val cnt: Long, val bytes: Long)
data class SizeChange(
    val path: String, val name: String, val isDir: Boolean,
    val oldSize: Long, val newSize: Long
)

@Dao
interface FsDao {

    // ─── SESSIONS ───────────────────────────────────────────────
    @Insert suspend fun insertSession(s: ScanSessionEntity): Long
    @Update suspend fun updateSession(s: ScanSessionEntity)

    @Query("SELECT * FROM scan_sessions WHERE id = :id")
    suspend fun session(id: Long): ScanSessionEntity?

    @Query("SELECT * FROM scan_sessions ORDER BY started_at DESC")
    fun observeSessions(): Flow<List<ScanSessionEntity>>

    @Query("SELECT * FROM scan_sessions WHERE status = 'COMPLETE' ORDER BY started_at DESC LIMIT 1")
    suspend fun latestComplete(): ScanSessionEntity?

    @Query("SELECT * FROM scan_sessions WHERE status = 'COMPLETE' ORDER BY started_at DESC LIMIT 1")
    fun observeLatestComplete(): Flow<ScanSessionEntity?>

    @Query("UPDATE scan_sessions SET status = 'FAILED', finished_at = :now WHERE status = 'RUNNING'")
    suspend fun failStaleRunning(now: Long)

    @Query("UPDATE scan_sessions SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    // ─── NODES ──────────────────────────────────────────────────
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNodes(nodes: List<FsNodeEntity>)

    @Query("SELECT * FROM fs_nodes WHERE scan_id = :scan AND node_id = :node")
    suspend fun node(scan: Long, node: Long): FsNodeEntity?

    @Query("SELECT * FROM fs_nodes WHERE scan_id = :scan AND parent_id = 0 LIMIT 1")
    suspend fun root(scan: Long): FsNodeEntity?

    @Query("""SELECT * FROM fs_nodes WHERE scan_id = :scan AND parent_id = :parent
              ORDER BY size_bytes DESC LIMIT :limit""")
    suspend fun childrenBySize(scan: Long, parent: Long, limit: Int): List<FsNodeEntity>

    @Query("""SELECT * FROM fs_nodes WHERE scan_id = :scan AND parent_id = :parent
              ORDER BY is_dir DESC, name COLLATE NOCASE ASC LIMIT :limit OFFSET :offset""")
    suspend fun childrenByName(scan: Long, parent: Long, limit: Int, offset: Int): List<FsNodeEntity>

    @Query("""SELECT * FROM fs_nodes WHERE scan_id = :scan AND parent_id = :parent
              ORDER BY size_bytes DESC LIMIT :limit OFFSET :offset""")
    suspend fun childrenPageBySize(scan: Long, parent: Long, limit: Int, offset: Int): List<FsNodeEntity>

    @Query("SELECT COUNT(*) FROM fs_nodes WHERE scan_id = :scan AND parent_id = :parent")
    suspend fun childCount(scan: Long, parent: Long): Int

    // ─── ANALYSIS ───────────────────────────────────────────────
    @Query("""SELECT * FROM fs_nodes
              WHERE scan_id = :scan AND is_dir = 0
                AND size_bytes >= :minSize AND size_bytes <= :maxSize
                AND modified <= :modifiedBefore
                AND (:category IS NULL OR category = :category)
                AND (:ext IS NULL OR ext = :ext)
                AND (:query IS NULL OR name LIKE '%' || :query || '%')
              ORDER BY size_bytes DESC LIMIT :limit OFFSET :offset""")
    suspend fun filesFiltered(
        scan: Long, minSize: Long, maxSize: Long, modifiedBefore: Long,
        category: String?, ext: String?, query: String?, limit: Int, offset: Int
    ): List<FsNodeEntity>

    @Query("""SELECT * FROM fs_nodes WHERE scan_id = :scan AND is_dir = 1 AND parent_id != 0
              ORDER BY size_bytes DESC LIMIT :limit""")
    suspend fun largestDirs(scan: Long, limit: Int): List<FsNodeEntity>

    @Query("""SELECT category, COUNT(*) AS cnt, COALESCE(SUM(size_bytes),0) AS bytes
              FROM fs_nodes WHERE scan_id = :scan AND is_dir = 0 GROUP BY category
              ORDER BY bytes DESC""")
    suspend fun categoryStats(scan: Long): List<CategoryStat>

    @Query("""SELECT ext, COUNT(*) AS cnt, COALESCE(SUM(size_bytes),0) AS bytes
              FROM fs_nodes WHERE scan_id = :scan AND is_dir = 0 GROUP BY ext
              ORDER BY bytes DESC LIMIT :limit""")
    suspend fun extensionStats(scan: Long, limit: Int): List<ExtStat>

    @Query("""SELECT COUNT(*) FROM fs_nodes WHERE scan_id = :scan AND is_dir = 1
              AND file_count = 0 AND dir_count = 0 AND parent_id != 0""")
    suspend fun emptyDirCount(scan: Long): Int

    @Query("""SELECT * FROM fs_nodes WHERE scan_id = :scan AND is_dir = 1
              AND file_count = 0 AND dir_count = 0 AND parent_id != 0 LIMIT :limit""")
    suspend fun emptyDirs(scan: Long, limit: Int): List<FsNodeEntity>

    @Query("""SELECT COUNT(*) AS cnt, COALESCE(SUM(size_bytes),0) AS bytes FROM fs_nodes
              WHERE scan_id = :scan AND is_dir = 0
                AND size_bytes >= :minSize AND size_bytes <= :maxSize
                AND modified <= :modifiedBefore
                AND (:category IS NULL OR category = :category)
                AND (:ext IS NULL OR ext = :ext)
                AND (:query IS NULL OR name LIKE '%' || :query || '%')""")
    suspend fun filteredTotals(
        scan: Long, minSize: Long, maxSize: Long, modifiedBefore: Long,
        category: String?, ext: String?, query: String?
    ): CountBytes

    @Query("SELECT * FROM fs_nodes WHERE scan_id = :scan AND is_dir = 0 AND path = :path LIMIT 1")
    suspend fun fileByPath(scan: Long, path: String): FsNodeEntity?

    @Query("SELECT COUNT(*) FROM scan_issues WHERE scan_id = :scan")
    suspend fun issueCount(scan: Long): Int

    // ─── ISSUES ─────────────────────────────────────────────────
    @Insert suspend fun insertIssues(issues: List<ScanIssueEntity>)

    @Query("SELECT * FROM scan_issues WHERE scan_id = :scan LIMIT :limit")
    suspend fun issues(scan: Long, limit: Int): List<ScanIssueEntity>

    // ─── COMPARISON (path-based; a = older, b = newer) ──────────
    @Query("""SELECT COUNT(*) AS cnt, COALESCE(SUM(n.size_bytes),0) AS bytes FROM fs_nodes n
              WHERE n.scan_id = :b AND n.is_dir = 0
              AND NOT EXISTS (SELECT 1 FROM fs_nodes o WHERE o.scan_id = :a AND o.path = n.path)""")
    suspend fun addedTotals(a: Long, b: Long): CountBytes

    @Query("""SELECT n.* FROM fs_nodes n WHERE n.scan_id = :b AND n.is_dir = 0
              AND NOT EXISTS (SELECT 1 FROM fs_nodes o WHERE o.scan_id = :a AND o.path = n.path)
              ORDER BY n.size_bytes DESC LIMIT :limit""")
    suspend fun addedFiles(a: Long, b: Long, limit: Int): List<FsNodeEntity>

    @Query("""SELECT COUNT(*) AS cnt, COALESCE(SUM(o.size_bytes),0) AS bytes FROM fs_nodes o
              WHERE o.scan_id = :a AND o.is_dir = 0
              AND NOT EXISTS (SELECT 1 FROM fs_nodes n WHERE n.scan_id = :b AND n.path = o.path)""")
    suspend fun removedTotals(a: Long, b: Long): CountBytes

    @Query("""SELECT o.* FROM fs_nodes o WHERE o.scan_id = :a AND o.is_dir = 0
              AND NOT EXISTS (SELECT 1 FROM fs_nodes n WHERE n.scan_id = :b AND n.path = o.path)
              ORDER BY o.size_bytes DESC LIMIT :limit""")
    suspend fun removedFiles(a: Long, b: Long, limit: Int): List<FsNodeEntity>

    @Query("""SELECT COUNT(*) AS cnt, COALESCE(SUM(n.size_bytes - o.size_bytes),0) AS bytes
              FROM fs_nodes n JOIN fs_nodes o ON o.path = n.path AND o.scan_id = :a
              WHERE n.scan_id = :b AND n.is_dir = 0 AND n.size_bytes != o.size_bytes""")
    suspend fun resizedTotals(a: Long, b: Long): CountBytes

    @Query("""SELECT n.path AS path, n.name AS name, n.is_dir AS isDir,
                     o.size_bytes AS oldSize, n.size_bytes AS newSize
              FROM fs_nodes n JOIN fs_nodes o ON o.path = n.path AND o.scan_id = :a
              WHERE n.scan_id = :b AND n.is_dir = 0 AND n.size_bytes != o.size_bytes
              ORDER BY ABS(n.size_bytes - o.size_bytes) DESC LIMIT :limit""")
    suspend fun resizedFiles(a: Long, b: Long, limit: Int): List<SizeChange>

    @Query("""SELECT n.path AS path, n.name AS name, n.is_dir AS isDir,
                     COALESCE(o.size_bytes, 0) AS oldSize, n.size_bytes AS newSize
              FROM fs_nodes n LEFT JOIN fs_nodes o ON o.path = n.path AND o.scan_id = :a
              WHERE n.scan_id = :b AND n.is_dir = 1 AND n.parent_id != 0
                AND n.size_bytes != COALESCE(o.size_bytes, 0)
              ORDER BY ABS(n.size_bytes - COALESCE(o.size_bytes, 0)) DESC LIMIT :limit""")
    suspend fun directoryChanges(a: Long, b: Long, limit: Int): List<SizeChange>

    // ─── CLEANUP ────────────────────────────────────────────────
    @Query("DELETE FROM fs_nodes WHERE scan_id = :scan")
    suspend fun deleteNodes(scan: Long)

    @Query("DELETE FROM scan_issues WHERE scan_id = :scan")
    suspend fun deleteIssues(scan: Long)

    @Query("DELETE FROM scan_sessions WHERE id = :scan")
    suspend fun deleteSession(scan: Long)

    @Query("""SELECT id FROM scan_sessions WHERE pinned = 0
              ORDER BY started_at DESC LIMIT -1 OFFSET :keep""")
    suspend fun unpinnedBeyond(keep: Int): List<Long>

    /** Removes rows after the user deleted the underlying files, in the latest scan only. */
    @Query("DELETE FROM fs_nodes WHERE scan_id = :scan AND path = :path AND is_dir = 0")
    suspend fun deleteFileByPath(scan: Long, path: String)

    /** Keeps ancestor directory totals consistent after one file was removed from disk. */
    @Query("""UPDATE fs_nodes SET size_bytes = size_bytes - :size, file_count = file_count - 1
              WHERE scan_id = :scan AND is_dir = 1
              AND substr(:path, 1, length(path) + 1) = path || '/'""")
    suspend fun shrinkAncestors(scan: Long, path: String, size: Long)

    @Query("""UPDATE scan_sessions SET total_bytes = total_bytes - :size, file_count = file_count - 1
              WHERE id = :scan""")
    suspend fun shrinkSession(scan: Long, size: Long)
}
