package com.necrosed.autophagic.data.repository

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.necrosed.autophagic.data.db.dao.BiomassDao
import com.necrosed.autophagic.data.db.entity.*
import com.necrosed.autophagic.data.db.entity.MassClassNames
import com.necrosed.autophagic.data.model.*
import com.necrosed.autophagic.scanner.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

class BiomassRepository(
    private val dao: BiomassDao,
    private val context: Context
) {
    private val mediaScanner   = MediaScanner(context)

    // ─── OBSERVE ────────────────────────────────────────────────

    fun observeBiomass(): Flow<DigitalBiomass?> =
        dao.observeAll().map { items ->
            if (items.isEmpty()) null
            else buildBiomass(items)
        }

    fun observeByClass(massClass: String): Flow<List<BiomassFile>> =
        dao.observeByClass(massClass).map { list -> list.map { it.toDomain() } }

    fun observeDuplicateGroups(): Flow<List<DuplicateGroup>> =
        dao.observeGroups().map { groups -> groups.map { it.toDomain() } }

    fun observePendingClusters(): Flow<List<ProjectCluster>> =
        dao.observePendingClusters().map { list -> list.map { it.toDomain() } }

    // ─── FULL METABOLIC SCAN ─────────────────────────────────────

    suspend fun runFullScan(
        cycleId: Long,
        onProgress: suspend (ScanProgress) -> Unit = {}
    ): DigitalBiomass = withContext(Dispatchers.IO) {
        // Phase 1: Ingest from MediaStore
        onProgress(ScanProgress(ScanPhase.INGESTING, 0, 0, "INGESTING BIOMASS..."))
        val ingest = mediaScanner.ingestAll { count ->
            onProgress(ScanProgress(ScanPhase.INGESTING, count, count, "INGESTING — $count FILES"))
        }

        // Insert all items (replace existing)
        dao.clearAll()
        dao.clearGroups()
        dao.insertItems(ingest.items)

        // Phase 2: Classify by age
        onProgress(ScanProgress(ScanPhase.CLASSIFYING, 0, ingest.items.size, "CLASSIFYING MASS..."))
        val classifications = MassClassifier.classifyBatch(ingest.items)
        classifications.forEach { (id, cls) -> dao.updateMassClass(id, cls) }

        // Phase 3: Exact hash deduplication
        onProgress(ScanProgress(ScanPhase.HASHING, 0, ingest.items.size, "COMPUTING HASHES..."))
        runExactDeduplication(onProgress)

        // Phase 4: Perceptual hash (images only)
        onProgress(ScanProgress(ScanPhase.DEDUPLICATING, 0, 0, "VISUAL DEDUPLICATION..."))
        runVisualDeduplication(onProgress)

        // Phase 5: Project cluster detection
        val allItems = dao.observeAll().let {
            dao.getByClass(MassClassNames.DORMANT)
        }
        val clusters = ProjectDetector.detectClusters(allItems)
        clusters.forEach { dao.insertCluster(it) }

        onProgress(ScanProgress(ScanPhase.COMPLETE, ingest.items.size, ingest.items.size, "METABOLIC CYCLE COMPLETE"))

        // Build and return final biomass snapshot
        val finalItems = buildBiomassFromDb()
        finalItems ?: DigitalBiomass(0L, 0L, 0, 0L, 0, 0L, 0, 0L, 0, 0L, 0)
    }

    // ─── EXACT DEDUPLICATION ────────────────────────────────────

    private suspend fun runExactDeduplication(onProgress: suspend (ScanProgress) -> Unit) {
        val hashGroups = mutableMapOf<String, MutableList<BiomassItemEntity>>()
        val unhashed   = dao.getUnhashed(500)

        unhashed.forEachIndexed { i, item ->
            val uri  = Uri.parse(item.contentUri)
            val hash = ContentHasher.hashUri(context, uri) ?: return@forEachIndexed
            dao.updateExactHash(item.id, hash)
            dao.updateMassClass(item.id, item.massClass)
            hashGroups.getOrPut(hash) { mutableListOf() }.add(item)
            if (i % 20 == 0) onProgress(ScanProgress(ScanPhase.HASHING, i, unhashed.size, "HASHING $i/${unhashed.size}"))
        }

        // Create duplicate groups for hashes with multiple files
        hashGroups.filter { it.value.size > 1 }.forEach { (hash, members) ->
            val rep     = members.maxByOrNull { it.dateAdded } ?: members.first()
            val groupId = dao.insertGroup(
                DuplicateGroupEntity(
                    groupType          = DuplicateType.EXACT,
                    representativeUri  = rep.contentUri,
                    memberCount        = members.size,
                    totalSizeBytes     = members.sumOf { it.sizeBytes },
                    sharedHash         = hash
                )
            )
            members.forEach { member ->
                dao.assignToGroup(member.id, groupId, member.id == rep.id)
                dao.updateMassClass(member.id, MassClassNames.REDUNDANT)
            }
        }
    }

    // ─── VISUAL DEDUPLICATION ───────────────────────────────────

    private suspend fun runVisualDeduplication(onProgress: suspend (ScanProgress) -> Unit) {
        val images = dao.getUnpHashed(100)
        val hashed = mutableListOf<Pair<BiomassItemEntity, Long>>()

        images.forEachIndexed { i, item ->
            val uri   = Uri.parse(item.contentUri)
            val pHash = PerceptualHasher.hashUri(context, uri) ?: return@forEachIndexed
            dao.updatePerceptualHash(item.id, pHash)
            hashed.add(item to pHash)
            if (i % 10 == 0) onProgress(ScanProgress(ScanPhase.DEDUPLICATING, i, images.size, "VISUAL HASH $i/${images.size}"))
        }

        // Find visual duplicates using Hamming distance
        val grouped = mutableSetOf<Long>()
        for (i in hashed.indices) {
            if (hashed[i].first.id in grouped) continue
            val (baseItem, baseHash) = hashed[i]
            val similar = mutableListOf(baseItem)

            for (j in (i + 1) until hashed.size) {
                val (compItem, compHash) = hashed[j]
                if (compItem.id in grouped) continue
                val dist = PerceptualHasher.hammingDistance(baseHash, compHash)
                if (dist <= PerceptualHasher.SIMILARITY_THRESHOLD_BITS) {
                    similar.add(compItem)
                }
            }

            if (similar.size > 1) {
                val rep     = similar.maxByOrNull { it.dateAdded } ?: similar.first()
                val groupId = dao.insertGroup(
                    DuplicateGroupEntity(
                        groupType         = DuplicateType.VISUAL,
                        representativeUri = rep.contentUri,
                        memberCount       = similar.size,
                        totalSizeBytes    = similar.sumOf { it.sizeBytes }
                    )
                )
                similar.forEach { member ->
                    val sim = PerceptualHasher.similarity(baseHash,
                        hashed.find { it.first.id == member.id }?.second ?: baseHash)
                    dao.insertItem(member.copy(
                        duplicateGroupId      = groupId,
                        visualSimilarity      = sim,
                        isGroupRepresentative = member.id == rep.id,
                        massClass             = if (member.id != rep.id) MassClassNames.REDUNDANT else member.massClass
                    ))
                    grouped.add(member.id)
                }
            }
        }
    }

    // ─── RECYCLE ────────────────────────────────────────────────

    suspend fun stageForRecycle(id: Long) = dao.setStagedForRecycle(id, true)
    suspend fun unstageForRecycle(id: Long) = dao.setStagedForRecycle(id, false)
    suspend fun stageGroupForRecycle(groupId: Long) = dao.stageGroupForRecycle(groupId)
    suspend fun clearGroupStaging(groupId: Long) = dao.clearGroupStaging(groupId)

    suspend fun getStagedBatch(): RecycleBatch {
        val staged = dao.getStaged().map { it.toDomain() }
        return RecycleBatch(staged)
    }

    // Execute recycle: send to system trash where supported, delete otherwise
    suspend fun executeRecycle(batch: RecycleBatch): Int = withContext(Dispatchers.IO) {
        var recycled = 0
        batch.items.forEach { file ->
            val uri = Uri.parse(file.contentUri)
            val success = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    MediaStore.createTrashRequest(context.contentResolver, listOf(uri), true)
                    true
                } else {
                    context.contentResolver.delete(uri, null, null) > 0
                }
            } catch (_: Exception) { false }
            if (success) recycled++
        }
        recycled
    }

    // ─── BIOMASS READS ──────────────────────────────────────────

    suspend fun getCurrentBiomass(): DigitalBiomass? = buildBiomassFromDb()

    suspend fun getDuplicateGroupWithMembers(groupId: Long): DuplicateGroup? {
        val group   = dao.getGroup(groupId) ?: return null
        val members = dao.getGroupMembers(groupId).map { it.toDomain() }
        return group.toDomain(members)
    }

    suspend fun getFilesForClass(massClass: String): List<BiomassFile> =
        dao.getByClass(massClass).map { it.toDomain() }

    suspend fun updateClusterAction(id: Long, action: String) =
        dao.updateClusterAction(id, action)

    suspend fun getTotalReclaimed() = dao.totalReclaimed()

    // ─── LEDGER ─────────────────────────────────────────────────

    suspend fun recordLedgerEntry(
        cycleId: Long, accumulatedBytes: Long,
        redundantBytes: Long, reclaimedBytes: Long, itemsReclaimed: Int
    ) {
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            .format(Date())
        dao.insertLedgerEntry(
            LedgerEntryEntity(
                cycleDate       = dateStr,
                cycleId         = cycleId,
                accumulatedBytes = accumulatedBytes,
                redundantBytes  = redundantBytes,
                reclaimedBytes  = reclaimedBytes,
                itemsReclaimed  = itemsReclaimed
            )
        )
    }

    fun observeRecentLedger(): Flow<List<LedgerEntry>> =
        dao.observeRecentLedger(30).map { list -> list.map { it.toDomain() } }

    // ─── CYCLE ──────────────────────────────────────────────────

    suspend fun startCycle(): Long =
        dao.insertCycle(MetabolicCycleEntity(startedAt = System.currentTimeMillis()))

    suspend fun completeCycle(id: Long, biomass: DigitalBiomass) {
        val existing = dao.getLatestCycle() ?: return
        dao.updateCycle(existing.copy(
            completedAt    = System.currentTimeMillis(),
            status         = CycleStatus.COMPLETE,
            totalExamined  = biomass.totalCount,
            totalSizeBytes = biomass.totalBytes,
            activeCount    = biomass.activeCount,   activeSize = biomass.activeBytes,
            stableCount    = biomass.stableCount,   stableSize = biomass.stableBytes,
            dormantCount   = biomass.dormantCount,  dormantSize = biomass.dormantBytes,
            redundantCount = biomass.redundantCount, redundantSize = biomass.redundantBytes,
            wasteCount     = biomass.wasteCount,    wasteSize = biomass.wasteBytes
        ))
    }

    suspend fun getLatestCycle(): MetabolicCycle? {
        val entity  = dao.getLatestCycle() ?: return null
        val biomass = getCurrentBiomass() ?: return null
        return entity.toDomain(biomass)
    }

    // ─── PRIVATE HELPERS ────────────────────────────────────────

    private suspend fun buildBiomassFromDb(): DigitalBiomass? {
        val total = dao.totalCount()
        if (total == 0) return null
        return DigitalBiomass(
            totalBytes     = dao.totalSize(),
            activeBytes    = dao.sizeByClass(MassClassNames.ACTIVE),
            activeCount    = dao.countByClass(MassClassNames.ACTIVE),
            stableBytes    = dao.sizeByClass(MassClassNames.STABLE),
            stableCount    = dao.countByClass(MassClassNames.STABLE),
            dormantBytes   = dao.sizeByClass(MassClassNames.DORMANT),
            dormantCount   = dao.countByClass(MassClassNames.DORMANT),
            redundantBytes = dao.sizeByClass(MassClassNames.REDUNDANT),
            redundantCount = dao.countByClass(MassClassNames.REDUNDANT),
            wasteBytes     = dao.sizeByClass(MassClassNames.WASTE),
            wasteCount     = dao.countByClass(MassClassNames.WASTE)
        )
    }

    private fun buildBiomass(items: List<BiomassItemEntity>): DigitalBiomass {
        fun count(cls: String) = items.count { it.massClass == cls }
        fun size(cls: String)  = items.filter { it.massClass == cls }.sumOf { it.sizeBytes }
        return DigitalBiomass(
            totalBytes     = items.sumOf { it.sizeBytes },
            activeBytes    = size(MassClassNames.ACTIVE),    activeCount = count(MassClassNames.ACTIVE),
            stableBytes    = size(MassClassNames.STABLE),    stableCount = count(MassClassNames.STABLE),
            dormantBytes   = size(MassClassNames.DORMANT),   dormantCount = count(MassClassNames.DORMANT),
            redundantBytes = size(MassClassNames.REDUNDANT), redundantCount = count(MassClassNames.REDUNDANT),
            wasteBytes     = size(MassClassNames.WASTE),     wasteCount = count(MassClassNames.WASTE)
        )
    }

    // ─── ENTITY → DOMAIN ────────────────────────────────────────

    private fun BiomassItemEntity.toDomain() = BiomassFile(
        id = id, contentUri = contentUri, fileName = fileName, mimeType = mimeType,
        sizeBytes = sizeBytes, dateAdded = dateAdded, dateModified = dateModified,
        relativePath = relativePath, massClass = MassClass.from(massClass),
        exactHash = exactHash, perceptualHash = perceptualHash,
        duplicateGroupId = duplicateGroupId, visualSimilarity = visualSimilarity,
        stagedForRecycle = stagedForRecycle, isGroupRepresentative = isGroupRepresentative
    )

    private fun DuplicateGroupEntity.toDomain(members: List<BiomassFile> = emptyList()) =
        DuplicateGroup(
            id = id, groupType = groupType, representativeUri = representativeUri,
            memberCount = memberCount, totalSizeBytes = totalSizeBytes,
            sharedHash = sharedHash, members = members
        )

    private fun MetabolicCycleEntity.toDomain(biomass: DigitalBiomass) =
        MetabolicCycle(id, startedAt, completedAt, status, biomass)

    private fun LedgerEntryEntity.toDomain() =
        LedgerEntry(id, cycleDate, accumulatedBytes, redundantBytes, reclaimedBytes, itemsReclaimed, createdAt)

    private fun ProjectClusterEntity.toDomain() =
        ProjectCluster(id, commonPath, fileCount, totalSizeBytes, actionTaken, detectedAt)
}
