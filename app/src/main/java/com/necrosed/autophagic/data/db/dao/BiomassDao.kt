package com.necrosed.autophagic.data.db.dao

import androidx.room.*
import com.necrosed.autophagic.data.db.entity.*
import kotlinx.coroutines.flow.Flow

@Dao
interface BiomassDao {

    // ─── BIOMASS ITEMS ──────────────────────────────────────────

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: BiomassItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<BiomassItemEntity>)

    @Update
    suspend fun updateItem(item: BiomassItemEntity)

    @Query("SELECT * FROM biomass_items ORDER BY size_bytes DESC")
    fun observeAll(): Flow<List<BiomassItemEntity>>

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
