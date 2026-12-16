package com.necrosed.autophagic.data.model

// ═══════════════════════════════════════════════════════════════
// AUTOPHAGIC — DOMAIN MODELS
// ═══════════════════════════════════════════════════════════════

// ─── DIGITAL BIOMASS ────────────────────────────────────────────

data class DigitalBiomass(
    val totalBytes: Long,
    val activeBytes: Long,
    val activeCount: Int,
    val stableBytes: Long,
    val stableCount: Int,
    val dormantBytes: Long,
    val dormantCount: Int,
    val redundantBytes: Long,
    val redundantCount: Int,
    val wasteBytes: Long,
    val wasteCount: Int
) {
    val totalCount get() = activeCount + stableCount + dormantCount + redundantCount + wasteCount
    val reclaimableBytes get() = redundantBytes + wasteBytes
    val reclaimableCount get() = redundantCount + wasteCount
}

// ─── BIOMASS FILE ───────────────────────────────────────────────

data class BiomassFile(
    val id: Long,
    val contentUri: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val dateAdded: Long,
    val dateModified: Long,
    val relativePath: String,
    val massClass: MassClass,
    val exactHash: String?,
    val perceptualHash: Long,
    val duplicateGroupId: Long?,
    val visualSimilarity: Float,
    val stagedForRecycle: Boolean,
    val isGroupRepresentative: Boolean
)

enum class MassClass(val displayName: String) {
    ACTIVE    ("ACTIVE"),
    STABLE    ("STABLE"),
    DORMANT   ("DORMANT"),
    REDUNDANT ("REDUNDANT"),
    WASTE     ("WASTE");

    companion object {
        fun from(s: String) = entries.firstOrNull { it.name == s } ?: STABLE
    }
}

// ─── DUPLICATE GROUP ────────────────────────────────────────────

data class DuplicateGroup(
    val id: Long,
    val groupType: String,           // "EXACT" | "VISUAL"
    val representativeUri: String,
    val memberCount: Int,
    val totalSizeBytes: Long,
    val sharedHash: String?,
    val members: List<BiomassFile> = emptyList(),
    val title: String = "",
    // Bytes reclaimable = total minus the one copy we keep. With members loaded the
    // representative (listed first) is exact; without them assume equal-sized copies.
    // (The old default reported the whole group as reclaimable when members were not loaded.)
    val reclaimableBytes: Long =
        if (members.isNotEmpty()) totalSizeBytes - members.first().sizeBytes
        else if (memberCount > 0) totalSizeBytes - totalSizeBytes / memberCount
        else 0L
)

// ─── METABOLIC CYCLE ────────────────────────────────────────────

data class MetabolicCycle(
    val id: Long,
    val startedAt: Long,
    val completedAt: Long?,
    val status: String,
    val biomass: DigitalBiomass
)

// ─── METABOLIC STATE ────────────────────────────────────────────
// The "organism's" current condition — shown on home screen

data class MetabolicState(
    val lastCycleAt: Long?,
    val nextCycleAt: Long?,
    val biomass: DigitalBiomass?,
    val pendingClusters: Int,
    val totalReclaimed: Long,
    val totalItemsReclaimed: Int,
    val isImbalanced: Boolean    // true when redundant+waste > 10% of total
)

// ─── LEDGER ENTRY ───────────────────────────────────────────────

data class LedgerEntry(
    val id: Long,
    val cycleDate: String,
    val accumulatedBytes: Long,
    val redundantBytes: Long,
    val reclaimedBytes: Long,
    val itemsReclaimed: Int,
    val createdAt: Long
)

// ─── PROJECT CLUSTER ────────────────────────────────────────────

data class ProjectCluster(
    val id: Long,
    val commonPath: String,
    val fileCount: Int,
    val totalSizeBytes: Long,
    val actionTaken: String,
    val detectedAt: Long
)

// ─── RECYCLE BATCH ──────────────────────────────────────────────
// What the user has staged for the METABOLIZE action

data class RecycleBatch(
    val items: List<BiomassFile>,
    val totalBytes: Long = items.sumOf { it.sizeBytes },
    val count: Int = items.size
)

// ─── SCAN PROGRESS ──────────────────────────────────────────────

data class ScanProgress(
    val phase: ScanPhase,
    val examined: Int,
    val total: Int,
    val message: String
)

enum class ScanPhase {
    IDLE, INGESTING, CLASSIFYING, HASHING, DEDUPLICATING, COMPLETE
}
