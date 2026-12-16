package com.necrosed.autophagic.data.db.dao

import androidx.room.*
import com.necrosed.autophagic.data.db.entity.*
import kotlinx.coroutines.flow.Flow

data class RepName(
    @ColumnInfo(name = "duplicate_group_id") val groupId: Long,
    @ColumnInfo(name = "file_name") val fileName: String
)

data class ClassStat(
    @ColumnInfo(name = "mass_class") val massClass: String,
    val cnt: Long,
    val bytes: Long
)

@Dao
interface BiomassDao {

    // ─── BIOMASS ITEMS ──────────────────────────────────────────

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: BiomassItemEntity): Long

    @Transaction
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<BiomassItemEntity>)

    @Update
    suspend fun updateItem(item: BiomassItemEntity)

    @Query("SELECT * FROM biomass_items WHERE mass_class = :cls ORDER BY size_bytes DESC")
    fun observeByClass(cls: String): Flow<List<BiomassItemEntity>>

    @Query("SELECT * FROM biomass_items WHERE mass_class = :cls ORDER BY size_bytes DESC")
    suspend fun getByClass(cls: String): List<BiomassItemEntity>

    @Query("SELECT * FROM biomass_items WHERE duplicate_group_id = :groupId ORDER BY is_group_representative DESC, size_bytes DESC")
    suspend fun getGroupMembers(groupId: Long): List<BiomassItemEntity>

    @Query("SELECT * FROM biomass_items WHERE staged_for_recycle = 1")
    suspend fun getStaged(): List<BiomassItemEntity>

    @Query("SELECT * FROM biomass_items WHERE content_uri = :uri LIMIT 1")
    suspend fun getByUri(uri: String): BiomassItemEntity?

    @Query("SELECT COUNT(*) FROM biomass_items WHERE mass_class = :cls")
    suspend fun countByClass(cls: String): Int

    @Query("SELECT COALESCE(SUM(size_bytes), 0) FROM biomass_items WHERE mass_class = :cls")
    suspend fun sizeByClass(cls: String): Long

    @Query("SELECT COALESCE(SUM(size_bytes), 0) FROM biomass_items")
    suspend fun totalSize(): Long

    @Query("SELECT COUNT(*) FROM biomass_items")
    suspend fun totalCount(): Int

    @Query("""
        UPDATE biomass_items
        SET staged_for_recycle = :staged
        WHERE id = :id
    """)
    suspend fun setStagedForRecycle(id: Long, staged: Boolean)

    @Query("UPDATE biomass_items SET staged_for_recycle = 1 WHERE duplicate_group_id = :groupId AND is_group_representative = 0")
    suspend fun stageGroupForRecycle(groupId: Long)

    @Query("UPDATE biomass_items SET staged_for_recycle = 0 WHERE duplicate_group_id = :groupId")
    suspend fun clearGroupStaging(groupId: Long)

    @Query("UPDATE biomass_items SET mass_class = :cls WHERE id = :id")
    suspend fun updateMassClass(id: Long, cls: String)

    @Query("UPDATE biomass_items SET exact_hash = :hash WHERE id = :id")
    suspend fun updateExactHash(id: Long, hash: String)

    @Query("UPDATE biomass_items SET perceptual_hash = :hash WHERE id = :id")
    suspend fun updatePerceptualHash(id: Long, hash: Long)

    @Query("UPDATE biomass_items SET duplicate_group_id = :groupId, is_group_representative = :isRep WHERE id = :id")
    suspend fun assignToGroup(id: Long, groupId: Long, isRep: Boolean)

    // Find items with the same exact hash (excluding self)
    @Query("SELECT * FROM biomass_items WHERE exact_hash = :hash AND id != :excludeId")
    suspend fun findExactDuplicates(hash: String, excludeId: Long): List<BiomassItemEntity>

    // Items without a hash yet — for incremental hashing
    @Query("SELECT * FROM biomass_items WHERE exact_hash IS NULL AND mass_class != 'WASTE' LIMIT :limit")
    suspend fun getUnhashed(limit: Int = 100): List<BiomassItemEntity>

    // Image items without a perceptual hash — for incremental pHash
    @Query("""
        SELECT * FROM biomass_items
        WHERE perceptual_hash = 0
        AND mime_type LIKE 'image/%'
        AND mass_class != 'WASTE'
        LIMIT :limit
    """)
    suspend fun getUnpHashed(limit: Int = 50): List<BiomassItemEntity>

    // Clear all biomass for a fresh scan
    @Query("DELETE FROM biomass_items")
    suspend fun clearAll()


    @Query("SELECT duplicate_group_id, file_name FROM biomass_items WHERE is_group_representative = 1 AND duplicate_group_id IS NOT NULL")
    suspend fun representativeNames(): List<RepName>

    // ─── AGGREGATES (no whole-table loads) ──────────────────────

    @Query("""SELECT mass_class, COUNT(*) AS cnt, COALESCE(SUM(size_bytes),0) AS bytes
              FROM biomass_items GROUP BY mass_class""")
    fun observeClassStats(): Flow<List<ClassStat>>

    @Query("""SELECT mass_class, COUNT(*) AS cnt, COALESCE(SUM(size_bytes),0) AS bytes
              FROM biomass_items GROUP BY mass_class""")
    suspend fun classStats(): List<ClassStat>

    // ─── INCREMENTAL INGEST (keeps ids, hashes and staging across scans) ─

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(item: BiomassItemEntity): Long

    /**
     * Refreshes metadata of a known file. If size or mtime changed the stored hashes
     * are invalidated (SQLite evaluates every expression against the OLD row).
     */
    @Query("""UPDATE biomass_items SET
                exact_hash      = CASE WHEN size_bytes != :size OR date_modified != :modified THEN NULL ELSE exact_hash END,
                perceptual_hash = CASE WHEN size_bytes != :size OR date_modified != :modified THEN 0 ELSE perceptual_hash END,
                file_name = :name, mime_type = :mime, size_bytes = :size,
                date_added = :added, date_modified = :modified,
                relative_path = :path, scanned_at = :seenAt
              WHERE content_uri = :uri""")
    suspend fun touch(
        uri: String, name: String, mime: String, size: Long,
        added: Long, modified: Long, path: String, seenAt: Long
    ): Int

    @Query("DELETE FROM biomass_items WHERE scanned_at < :seenAt")
    suspend fun deleteUnseen(seenAt: Long): Int

    @Query("DELETE FROM biomass_items WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    // ─── CLASSIFICATION (single SQL pass) ───────────────────────

    @Query("""UPDATE biomass_items SET mass_class = CASE
                WHEN date_modified >= :activeCut THEN 'ACTIVE'
                WHEN date_modified >= :stableCut THEN 'STABLE'
                ELSE 'DORMANT' END""")
    suspend fun classifyByAge(activeCut: Long, stableCut: Long)

    @Query("""UPDATE biomass_items SET mass_class = 'WASTE'
              WHERE lower(file_name) LIKE '%.tmp' OR lower(file_name) LIKE '%.temp'
                 OR lower(file_name) LIKE '%.crdownload' OR lower(file_name) LIKE '%.part'
                 OR ('/' || lower(relative_path)) LIKE '%/cache/%'
                 OR ('/' || lower(relative_path)) LIKE '%/.cache/%'
                 OR ('/' || lower(relative_path)) LIKE '%/.thumbnails/%'""")
    suspend fun markWaste()

    // ─── DEDUPLICATION ──────────────────────────────────────────

    @Query("UPDATE biomass_items SET duplicate_group_id = NULL, is_group_representative = 0, visual_similarity = 1.0")
    suspend fun resetGrouping()

    /** Only sizes shared by 2+ files can contain byte-identical duplicates. */
    @Query("""SELECT size_bytes FROM biomass_items WHERE size_bytes > 0
              GROUP BY size_bytes HAVING COUNT(*) > 1 ORDER BY size_bytes DESC""")
    suspend fun duplicateCandidateSizes(): List<Long>

    @Query("SELECT * FROM biomass_items WHERE size_bytes = :size")
    suspend fun itemsBySize(size: Long): List<BiomassItemEntity>

    @Query("""SELECT * FROM biomass_items
              WHERE perceptual_hash != 0 AND perceptual_hash != -9223372036854775808
                AND duplicate_group_id IS NULL AND mime_type LIKE 'image/%'""")
    suspend fun hashedUngroupedImages(): List<BiomassItemEntity>

    @Query("UPDATE biomass_items SET visual_similarity = :sim WHERE id = :id")
    suspend fun updateSimilarity(id: Long, sim: Float)

    /** A group representative is the copy we keep; it must never sit in the recycle queue. */
    @Query("UPDATE biomass_items SET staged_for_recycle = 0 WHERE is_group_representative = 1")
    suspend fun unstageRepresentatives()

    @Query("SELECT COUNT(*) FROM biomass_items WHERE duplicate_group_id = :groupId")
    suspend fun groupSize(groupId: Long): Int

    @Query("SELECT COUNT(*) FROM biomass_items WHERE duplicate_group_id = :groupId AND staged_for_recycle = 1")
    suspend fun groupStagedCount(groupId: Long): Int

    @Query("DELETE FROM duplicate_groups WHERE id = :id")
    suspend fun deleteGroup(id: Long)

    @Query("UPDATE duplicate_groups SET member_count = :n, total_size_bytes = :bytes WHERE id = :id")
    suspend fun updateGroupTotals(id: Long, n: Int, bytes: Long)


    @Query("UPDATE biomass_items SET duplicate_group_id = NULL, is_group_representative = 0, visual_similarity = 1.0 WHERE duplicate_group_id = :groupId")
    suspend fun clearGroupAssignments(groupId: Long)

    /** Every non-representative member of a group is redundant; run after any (re)classification. */
    @Query("UPDATE biomass_items SET mass_class = 'REDUNDANT' WHERE duplicate_group_id IS NOT NULL AND is_group_representative = 0")
    suspend fun remarkRedundant()

    @Query("SELECT COALESCE(SUM(size_bytes), 0) FROM biomass_items WHERE duplicate_group_id = :groupId")
    suspend fun groupBytes(groupId: Long): Long

    @Query("UPDATE duplicate_groups SET representative_uri = :uri WHERE id = :id")
    suspend fun updateGroupRep(id: Long, uri: String)

    @Query("DELETE FROM project_clusters WHERE action_taken = 'PENDING'")
    suspend fun clearPendingClusters()

    // ─── CYCLE HOUSEKEEPING ─────────────────────────────────────

    @Query("SELECT * FROM metabolic_cycles WHERE id = :id")
    suspend fun getCycle(id: Long): MetabolicCycleEntity?

    @Query("UPDATE metabolic_cycles SET status = 'ABORTED', completed_at = :now WHERE status = 'RUNNING' AND started_at < :cutoff")
    suspend fun abortStaleCycles(cutoff: Long, now: Long)

    @Query("UPDATE metabolic_cycles SET status = 'ABORTED', completed_at = :now WHERE id = :id AND status = 'RUNNING'")
    suspend fun abortCycle(id: Long, now: Long)

    @Query("SELECT COALESCE(SUM(size_bytes), 0) FROM biomass_items")
    suspend fun totalSizeNow(): Long

    // ─── DUPLICATE GROUPS ───────────────────────────────────────

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGroup(group: DuplicateGroupEntity): Long

    @Query("SELECT * FROM duplicate_groups ORDER BY total_size_bytes DESC")
    fun observeGroups(): Flow<List<DuplicateGroupEntity>>

    @Query("SELECT * FROM duplicate_groups ORDER BY total_size_bytes DESC")
    suspend fun getAllGroups(): List<DuplicateGroupEntity>

    @Query("SELECT * FROM duplicate_groups WHERE id = :id")
    suspend fun getGroup(id: Long): DuplicateGroupEntity?

    @Query("SELECT * FROM duplicate_groups WHERE shared_hash = :hash LIMIT 1")
    suspend fun getGroupByHash(hash: String): DuplicateGroupEntity?

    @Query("SELECT COALESCE(SUM(total_size_bytes), 0) FROM duplicate_groups")
    suspend fun totalRedundantSize(): Long

    @Query("DELETE FROM duplicate_groups")
    suspend fun clearGroups()

    // ─── METABOLIC CYCLES ───────────────────────────────────────

    @Insert
    suspend fun insertCycle(cycle: MetabolicCycleEntity): Long

    @Update
    suspend fun updateCycle(cycle: MetabolicCycleEntity)

    @Query("SELECT * FROM metabolic_cycles ORDER BY started_at DESC LIMIT 1")
    suspend fun getLatestCycle(): MetabolicCycleEntity?

    @Query("SELECT * FROM metabolic_cycles ORDER BY started_at DESC LIMIT :n")
    suspend fun getRecentCycles(n: Int = 5): List<MetabolicCycleEntity>

    @Query("SELECT * FROM metabolic_cycles WHERE status = 'RUNNING' LIMIT 1")
    suspend fun getRunningCycle(): MetabolicCycleEntity?

    // ─── METABOLIC LEDGER ───────────────────────────────────────

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLedgerEntry(entry: LedgerEntryEntity): Long

    @Query("SELECT * FROM metabolic_ledger ORDER BY created_at DESC LIMIT :n")
    fun observeRecentLedger(n: Int = 30): Flow<List<LedgerEntryEntity>>

    @Query("SELECT * FROM metabolic_ledger ORDER BY created_at DESC LIMIT :n")
    suspend fun getRecentLedger(n: Int = 30): List<LedgerEntryEntity>

    @Query("SELECT COALESCE(SUM(reclaimed_bytes), 0) FROM metabolic_ledger")
    suspend fun totalReclaimed(): Long

    @Query("SELECT COALESCE(SUM(items_reclaimed), 0) FROM metabolic_ledger")
    suspend fun totalItemsReclaimed(): Int

    // ─── PROJECT CLUSTERS ───────────────────────────────────────

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCluster(cluster: ProjectClusterEntity): Long

    @Query("SELECT * FROM project_clusters WHERE action_taken = 'PENDING' ORDER BY total_size_bytes DESC")
    fun observePendingClusters(): Flow<List<ProjectClusterEntity>>

    @Query("UPDATE project_clusters SET action_taken = :action WHERE id = :id")
    suspend fun updateClusterAction(id: Long, action: String)
}
