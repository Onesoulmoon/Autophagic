package com.necrosed.autophagic.data.repository

import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.room.withTransaction
import com.necrosed.autophagic.data.db.AutophagicDatabase
import com.necrosed.autophagic.data.db.dao.ClassStat
import com.necrosed.autophagic.data.db.entity.*
import com.necrosed.autophagic.data.model.*
import com.necrosed.autophagic.scanner.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

// ═══════════════════════════════════════════════════════════════
// BIOMASS REPOSITORY — duplicate / age analysis over MediaStore
//
// Fixes vs. the previous version:
//  • Scans are incremental: ids, hashes and the review queue survive
//    a rescan (old code ran DELETE FROM biomass_items every time).
//  • One scan at a time (worker and UI could run two concurrently).
//  • Deduplication covers EVERY candidate (old code looked at only
//    the first 500 unhashed files and 100 images, then stopped).
//  • Hashing is staged: group by size → head/tail hash → full hash.
//  • Visual grouping no longer overwrites perceptual hashes / exact
//    groups (it re-inserted stale row copies).
//  • Aggregates come from SQL GROUP BY, not from loading every row.
//  • Recycling goes through MediaStore's user-confirmed trash request;
//    the old code never launched the request, so nothing was trashed
//    while the UI reported success.
//  • A duplicate group can never lose all of its copies.
// ═══════════════════════════════════════════════════════════════

class BiomassRepository(
    private val db: AutophagicDatabase,
    private val context: Context
) {
    private val dao = db.biomassDao()
    private val mediaScanner = MediaScanner(context)

    companion object {
        private val scanLock = Mutex()
        private const val DAY_MS = 86_400_000L
        private const val PHASH_FAILED = Long.MIN_VALUE
        val EMPTY = DigitalBiomass(0L, 0L, 0, 0L, 0, 0L, 0, 0L, 0, 0L, 0)
    }

    // ─── OBSERVE ────────────────────────────────────────────────

    fun observeBiomass(): Flow<DigitalBiomass?> =
        dao.observeClassStats().map { stats -> toBiomass(stats) }.flowOn(Dispatchers.IO)

    fun observeByClass(massClass: String): Flow<List<BiomassFile>> =
        dao.observeByClass(massClass).map { list -> list.map { it.toDomain() } }.flowOn(Dispatchers.IO)

    fun observeDuplicateGroups(): Flow<List<DuplicateGroup>> =
        dao.observeGroups().map { groups ->
            val names = dao.representativeNames().associate { it.groupId to it.fileName }
            groups.map { it.toDomain().copy(title = names[it.id] ?: "") }
        }.flowOn(Dispatchers.IO)

    fun observePendingClusters(): Flow<List<ProjectCluster>> =
        dao.observePendingClusters().map { list -> list.map { it.toDomain() } }.flowOn(Dispatchers.IO)

    // ─── FULL SCAN ──────────────────────────────────────────────

    /** Returns the stored biomass unchanged if another scan is already running. */
    suspend fun runFullScan(
        cycleId: Long,
        onProgress: suspend (ScanProgress) -> Unit = {}
    ): DigitalBiomass = withContext(Dispatchers.IO) {
        if (!scanLock.tryLock()) return@withContext getCurrentBiomass() ?: EMPTY
        try {
            val seenAt = System.currentTimeMillis()

            // Phase 1 — incremental ingest
            onProgress(ScanProgress(ScanPhase.INGESTING, 0, 0, "INGESTING..."))
            var total = 0
            val batch = ArrayList<BiomassItemEntity>(200)
            suspend fun flushBatch() {
                if (batch.isEmpty()) return
                db.withTransaction {
                    for (it in batch) {
                        val updated = dao.touch(
                            it.contentUri, it.fileName, it.mimeType, it.sizeBytes,
                            it.dateAdded, it.dateModified, it.relativePath, seenAt
                        )
                        if (updated == 0) dao.insertIgnore(it)
                    }
                }
                batch.clear()
            }
            mediaScanner.scanAsFlow(seenAt).collect { item ->
                batch += item
                total++
                if (batch.size >= 200) {
                    flushBatch()
                    onProgress(ScanProgress(ScanPhase.INGESTING, total, total, "INGESTING — $total FILES"))
                }
            }
            flushBatch()

            // No rows at all usually means the media permission was revoked, not that the phone
            // is empty. Do not wipe the previous results in that case.
            if (total > 0) dao.deleteUnseen(seenAt)

            // Phase 2 — classification (single SQL pass)
            onProgress(ScanProgress(ScanPhase.CLASSIFYING, 0, total, "CLASSIFYING MASS..."))
            val now = System.currentTimeMillis()
            dao.classifyByAge(now - 7 * DAY_MS, now - 90 * DAY_MS)
            dao.markWaste()

            // Phase 3 — duplicates
            dao.clearGroups()
            dao.resetGrouping()
            onProgress(ScanProgress(ScanPhase.HASHING, 0, total, "COMPARING FILES..."))
            runExactDeduplication(onProgress)
            onProgress(ScanProgress(ScanPhase.DEDUPLICATING, 0, 0, "VISUAL COMPARISON..."))
            runVisualDeduplication(onProgress)
            dao.remarkRedundant()
            dao.unstageRepresentatives()

            // Phase 4 — project clusters (no pile-up of stale PENDING rows)
            dao.clearPendingClusters()
            ProjectDetector.detectClusters(dao.getByClass(MassClassNames.DORMANT))
                .forEach { dao.insertCluster(it) }

            onProgress(ScanProgress(ScanPhase.COMPLETE, total, total, "CYCLE COMPLETE"))
            getCurrentBiomass() ?: EMPTY
        } finally {
            scanLock.unlock()
        }
    }

    // ─── EXACT DEDUPLICATION (size → head/tail → full SHA-256) ───

    private suspend fun runExactDeduplication(onProgress: suspend (ScanProgress) -> Unit) {
        val sizes = dao.duplicateCandidateSizes()
        sizes.forEachIndexed { i, size ->
            currentCoroutineContext().ensureActive()
            if (i % 5 == 0) onProgress(
                ScanProgress(ScanPhase.HASHING, i, sizes.size, "COMPARING $i/${sizes.size}")
            )

            val items = dao.itemsBySize(size)
            val known = items.filter { it.exactHash != null }
            val fresh = items.filter { it.exactHash == null }

            // Fresh files only need a full read if they could match something.
            val needFull = ArrayList<BiomassItemEntity>()
            if (known.isEmpty()) {
                val buckets = HashMap<String, MutableList<BiomassItemEntity>>()
                for (f in fresh) {
                    val ph = ContentHasher.partialHash(context, Uri.parse(f.contentUri), f.sizeBytes) ?: continue
                    buckets.getOrPut(ph) { mutableListOf() }.add(f)
                }
                buckets.values.filter { it.size > 1 }.forEach { needFull += it }
            } else {
                needFull += fresh   // must be compared against already-hashed copies
            }

            for (f in needFull) {
                currentCoroutineContext().ensureActive()
                ContentHasher.hashUri(context, Uri.parse(f.contentUri))?.let {
                    dao.updateExactHash(f.id, it)
                }
            }

            val hashed = dao.itemsBySize(size).filter { it.exactHash != null }
            hashed.groupBy { it.exactHash!! }
                .filter { it.value.size > 1 }
                .forEach { (hash, members) ->
                    val rep = members.maxByOrNull { it.dateAdded } ?: members.first()
                    val gid = dao.insertGroup(
                        DuplicateGroupEntity(
                            groupType = DuplicateType.EXACT,
                            representativeUri = rep.contentUri,
                            memberCount = members.size,
                            totalSizeBytes = members.sumOf { it.sizeBytes },
                            sharedHash = hash
                        )
                    )
                    members.forEach { dao.assignToGroup(it.id, gid, it.id == rep.id) }
                }
        }
    }

    // ─── VISUAL DEDUPLICATION (suggestions only) ────────────────

    private suspend fun runVisualDeduplication(onProgress: suspend (ScanProgress) -> Unit) {
        var done = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            val batch = dao.getUnpHashed(100)
            if (batch.isEmpty()) break
            for (item in batch) {
                val h = PerceptualHasher.hashUri(context, Uri.parse(item.contentUri))
                dao.updatePerceptualHash(item.id, h ?: PHASH_FAILED)   // always progresses
                done++
            }
            onProgress(ScanProgress(ScanPhase.DEDUPLICATING, done, 0, "VISUAL HASH $done"))
        }

        val images = dao.hashedUngroupedImages()
        val used = BooleanArray(images.size)
        for (i in images.indices) {
            if (used[i]) continue
            val seed = images[i]
            val cluster = mutableListOf(seed)
            for (j in i + 1 until images.size) {
                if (used[j]) continue
                if (PerceptualHasher.hammingDistance(seed.perceptualHash, images[j].perceptualHash)
                    <= PerceptualHasher.SIMILARITY_THRESHOLD_BITS) {
                    cluster += images[j]; used[j] = true
                }
            }
            if (cluster.size < 2) continue
            used[i] = true

            val rep = cluster.maxByOrNull { it.dateAdded } ?: seed
            val gid = dao.insertGroup(
                DuplicateGroupEntity(
                    groupType = DuplicateType.VISUAL,
                    representativeUri = rep.contentUri,
                    memberCount = cluster.size,
                    totalSizeBytes = cluster.sumOf { it.sizeBytes }
                )
            )
            cluster.forEach { m ->
                dao.assignToGroup(m.id, gid, m.id == rep.id)
                dao.updateSimilarity(m.id, PerceptualHasher.similarity(seed.perceptualHash, m.perceptualHash))
            }
        }
    }

    // ─── REVIEW QUEUE ───────────────────────────────────────────

    suspend fun stageForRecycle(id: Long) = dao.setStagedForRecycle(id, true)
    suspend fun unstageForRecycle(id: Long) = dao.setStagedForRecycle(id, false)
    suspend fun stageGroupForRecycle(groupId: Long) = dao.stageGroupForRecycle(groupId)
    suspend fun clearGroupStaging(groupId: Long) = dao.clearGroupStaging(groupId)

    /**
     * The batch the user will confirm. Guarantees that no duplicate group loses every copy:
     * if all members of a group are staged, one (the representative) is un-staged.
     */
    suspend fun getStagedBatch(): RecycleBatch {
        val staged = dao.getStaged()
        val protectedIds = HashSet<Long>()
        staged.filter { it.duplicateGroupId != null }
            .groupBy { it.duplicateGroupId!! }
            .forEach { (gid, members) ->
                if (members.size >= dao.groupSize(gid)) {
                    val keep = members.firstOrNull { it.isGroupRepresentative }
                        ?: members.maxByOrNull { it.dateAdded }!!
                    protectedIds += keep.id
                    dao.setStagedForRecycle(keep.id, false)
                }
            }
        return RecycleBatch(staged.filter { it.id !in protectedIds }.map { it.toDomain() })
    }

    /**
     * Android 11+: returns the system confirmation (trash) for the whole batch.
     * It must be launched from an Activity; nothing is trashed until the user approves it.
     */
    fun buildTrashRequest(batch: RecycleBatch): IntentSender? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || batch.items.isEmpty()) return null
        val uris = batch.items.map { Uri.parse(it.contentUri) }
        return MediaStore.createTrashRequest(context.contentResolver, uris, true).intentSender
    }

    /** Android 10 and below: direct delete. Returns the ids that were actually removed. */
    suspend fun deleteDirect(batch: RecycleBatch): List<Long> = withContext(Dispatchers.IO) {
        batch.items.filter { f ->
            try { context.contentResolver.delete(Uri.parse(f.contentUri), null, null) > 0 }
            catch (_: Exception) { false }
        }.map { it.id }
    }

    /** Drops rows for files that are gone, repairs the duplicate groups they belonged to. */
    suspend fun finalizeRemoved(items: List<BiomassFile>): Pair<Int, Long> = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext 0 to 0L
        val groupIds = items.mapNotNull { it.duplicateGroupId }.toSet()
        db.withTransaction {
            items.map { it.id }.chunked(500).forEach { dao.deleteByIds(it) }
            for (gid in groupIds) {
                val remaining = dao.groupSize(gid)
                if (remaining < 2) {
                    dao.clearGroupAssignments(gid)
                    dao.deleteGroup(gid)
                } else {
                    val members = dao.getGroupMembers(gid)
                    if (members.none { it.isGroupRepresentative }) {
                        val rep = members.maxByOrNull { it.dateAdded } ?: members.first()
                        dao.assignToGroup(rep.id, gid, true)
                        dao.updateGroupRep(gid, rep.contentUri)
                    }
                    dao.updateGroupTotals(gid, remaining, dao.groupBytes(gid))
                }
            }
            val now = System.currentTimeMillis()
            dao.classifyByAge(now - 7 * DAY_MS, now - 90 * DAY_MS)
            dao.markWaste()
            dao.remarkRedundant()
        }
        items.size to items.sumOf { it.sizeBytes }
    }

    // ─── BIOMASS READS ──────────────────────────────────────────

    suspend fun getCurrentBiomass(): DigitalBiomass? = toBiomass(dao.classStats())

    suspend fun getDuplicateGroupWithMembers(groupId: Long): DuplicateGroup? {
        val group = dao.getGroup(groupId) ?: return null
        return group.toDomain(dao.getGroupMembers(groupId).map { it.toDomain() })
    }

    suspend fun getFilesForClass(massClass: String): List<BiomassFile> =
        dao.getByClass(massClass).map { it.toDomain() }

    suspend fun updateClusterAction(id: Long, action: String) = dao.updateClusterAction(id, action)
    suspend fun getTotalReclaimed() = dao.totalReclaimed()
    suspend fun totalSizeNow() = dao.totalSizeNow()

    // ─── LEDGER ─────────────────────────────────────────────────

    suspend fun recordLedgerEntry(
        cycleId: Long, accumulatedBytes: Long,
        redundantBytes: Long, reclaimedBytes: Long, itemsReclaimed: Int
    ) {
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        dao.insertLedgerEntry(
            LedgerEntryEntity(
                cycleDate = dateStr, cycleId = cycleId,
                accumulatedBytes = accumulatedBytes, redundantBytes = redundantBytes,
                reclaimedBytes = reclaimedBytes, itemsReclaimed = itemsReclaimed
            )
        )
    }

    fun observeRecentLedger(): Flow<List<LedgerEntry>> =
        dao.observeRecentLedger(30).map { list -> list.map { it.toDomain() } }

    // ─── CYCLE ──────────────────────────────────────────────────

    /** A cycle left RUNNING by a crash used to block every future scan forever. */
    suspend fun abortStaleCycles() =
        dao.abortStaleCycles(System.currentTimeMillis() - 6 * 3_600_000L, System.currentTimeMillis())

    suspend fun startCycle(): Long {
        abortStaleCycles()
        return dao.insertCycle(MetabolicCycleEntity(startedAt = System.currentTimeMillis()))
    }

    suspend fun abortCycle(id: Long) = dao.abortCycle(id, System.currentTimeMillis())
    suspend fun hasRunningCycle(): Boolean = dao.getRunningCycle() != null

    suspend fun completeCycle(id: Long, biomass: DigitalBiomass) {
        val existing = dao.getCycle(id) ?: return
        dao.updateCycle(existing.copy(
            completedAt = System.currentTimeMillis(),
            status = CycleStatus.COMPLETE,
            totalExamined = biomass.totalCount,
            totalSizeBytes = biomass.totalBytes,
            activeCount = biomass.activeCount, activeSize = biomass.activeBytes,
            stableCount = biomass.stableCount, stableSize = biomass.stableBytes,
            dormantCount = biomass.dormantCount, dormantSize = biomass.dormantBytes,
            redundantCount = biomass.redundantCount, redundantSize = biomass.redundantBytes,
            wasteCount = biomass.wasteCount, wasteSize = biomass.wasteBytes
        ))
    }

    suspend fun getLatestCycle(): MetabolicCycle? {
        val entity = dao.getLatestCycle() ?: return null
        val biomass = getCurrentBiomass() ?: return null
        return entity.toDomain(biomass)
    }

    // ─── HELPERS ────────────────────────────────────────────────

    private fun toBiomass(stats: List<ClassStat>): DigitalBiomass? {
        if (stats.isEmpty()) return null
        fun c(cls: String) = stats.firstOrNull { it.massClass == cls }?.cnt?.toInt() ?: 0
        fun b(cls: String) = stats.firstOrNull { it.massClass == cls }?.bytes ?: 0L
        return DigitalBiomass(
            totalBytes = stats.sumOf { it.bytes },
            activeBytes = b(MassClassNames.ACTIVE), activeCount = c(MassClassNames.ACTIVE),
            stableBytes = b(MassClassNames.STABLE), stableCount = c(MassClassNames.STABLE),
            dormantBytes = b(MassClassNames.DORMANT), dormantCount = c(MassClassNames.DORMANT),
            redundantBytes = b(MassClassNames.REDUNDANT), redundantCount = c(MassClassNames.REDUNDANT),
            wasteBytes = b(MassClassNames.WASTE), wasteCount = c(MassClassNames.WASTE)
        )
    }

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
