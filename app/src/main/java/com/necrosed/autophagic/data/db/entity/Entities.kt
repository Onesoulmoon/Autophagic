package com.necrosed.autophagic.data.db.entity

import androidx.room.*

// ═══════════════════════════════════════════════════════════════
// AUTOPHAGIC — DATABASE ENTITIES
//
// biomass_items      — every file observed by the scanner
// duplicate_groups   — clusters of exact or visual duplicates
// metabolic_cycles   — one row per scan cycle
// metabolic_ledger   — long-term history of accumulation/reclaim
// project_clusters   — potential NECROWARE handoff candidates
// ═══════════════════════════════════════════════════════════════

// ─── BIOMASS ITEM ───────────────────────────────────────────────

@Entity(
    tableName = "biomass_items",
    indices = [
        Index(value = ["content_uri"], unique = true),
        Index(value = ["mass_class"]),
        Index(value = ["duplicate_group_id"]),
        Index(value = ["scanned_at"]),
        Index(value = ["mime_type"]),
        Index(value = ["size_bytes"])
    ]
)
data class BiomassItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    // Android content URI — the stable address for this file
    @ColumnInfo(name = "content_uri")
    val contentUri: String,

    @ColumnInfo(name = "file_name")
    val fileName: String,

    @ColumnInfo(name = "mime_type")
    val mimeType: String = "",

    @ColumnInfo(name = "size_bytes")
    val sizeBytes: Long = 0L,

    // Milliseconds — from MediaStore
    @ColumnInfo(name = "date_added")
    val dateAdded: Long = 0L,

    @ColumnInfo(name = "date_modified")
    val dateModified: Long = 0L,

    // Original path for display — may not be accessible
    @ColumnInfo(name = "relative_path")
    val relativePath: String = "",

    // ACTIVE | STABLE | DORMANT | REDUNDANT | WASTE
    @ColumnInfo(name = "mass_class")
    val massClass: String = MassClassNames.STABLE,

    // SHA-256 hex — null until hashed
    @ColumnInfo(name = "exact_hash")
    val exactHash: String? = null,

    // 64-bit pHash — stored as Long. 0 = not computed
    @ColumnInfo(name = "perceptual_hash")
    val perceptualHash: Long = 0L,

    // FK → duplicate_groups.id. Null if not part of a group
    @ColumnInfo(name = "duplicate_group_id")
    val duplicateGroupId: Long? = null,

    // 0.0–1.0 — visual similarity to group representative
    @ColumnInfo(name = "visual_similarity")
    val visualSimilarity: Float = 1.0f,

    // Whether the user has staged this for recycling
    @ColumnInfo(name = "staged_for_recycle")
    val stagedForRecycle: Boolean = false,

    // Whether this is the "keep" representative of a duplicate group
    @ColumnInfo(name = "is_group_representative")
    val isGroupRepresentative: Boolean = false,

    @ColumnInfo(name = "scanned_at")
    val scannedAt: Long = System.currentTimeMillis()
)

object MassClassNames {
    const val ACTIVE    = "ACTIVE"      // accessed < 7 days
    const val STABLE    = "STABLE"      // accessed 7–90 days
    const val DORMANT   = "DORMANT"     // accessed > 90 days
    const val REDUNDANT = "REDUNDANT"   // exact or visual duplicate
    const val WASTE     = "WASTE"       // temp, cache, disposable

    val all = listOf(ACTIVE, STABLE, DORMANT, REDUNDANT, WASTE)
}

// ─── DUPLICATE GROUP ────────────────────────────────────────────

@Entity(
    tableName = "duplicate_groups",
    indices = [Index(value = ["group_type"])]
)
data class DuplicateGroupEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    // EXACT | VISUAL
    @ColumnInfo(name = "group_type")
    val groupType: String,

    // Content URI of the file we recommend keeping
    @ColumnInfo(name = "representative_uri")
    val representativeUri: String,

    @ColumnInfo(name = "member_count")
    val memberCount: Int,

    @ColumnInfo(name = "total_size_bytes")
    val totalSizeBytes: Long,

    // For EXACT groups — the shared SHA-256 hash
    @ColumnInfo(name = "shared_hash")
    val sharedHash: String? = null,

    @ColumnInfo(name = "detected_at")
    val detectedAt: Long = System.currentTimeMillis()
)

object DuplicateType {
    const val EXACT  = "EXACT"   // byte-identical
    const val VISUAL = "VISUAL"  // perceptually similar
}

// ─── METABOLIC CYCLE ────────────────────────────────────────────

@Entity(
    tableName = "metabolic_cycles",
    indices = [Index(value = ["completed_at"])]
)
data class MetabolicCycleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "started_at")
    val startedAt: Long,

    @ColumnInfo(name = "completed_at")
    val completedAt: Long? = null,

    @ColumnInfo(name = "total_examined")
    val totalExamined: Int = 0,

    @ColumnInfo(name = "total_size_bytes")
    val totalSizeBytes: Long = 0L,

    @ColumnInfo(name = "active_count")
    val activeCount: Int = 0,

    @ColumnInfo(name = "active_size")
    val activeSize: Long = 0L,

    @ColumnInfo(name = "stable_count")
    val stableCount: Int = 0,

    @ColumnInfo(name = "stable_size")
    val stableSize: Long = 0L,

    @ColumnInfo(name = "dormant_count")
    val dormantCount: Int = 0,

    @ColumnInfo(name = "dormant_size")
    val dormantSize: Long = 0L,

    @ColumnInfo(name = "redundant_count")
    val redundantCount: Int = 0,

    @ColumnInfo(name = "redundant_size")
    val redundantSize: Long = 0L,

    @ColumnInfo(name = "waste_count")
    val wasteCount: Int = 0,

    @ColumnInfo(name = "waste_size")
    val wasteSize: Long = 0L,

    // RUNNING | COMPLETE | ABORTED
    @ColumnInfo(name = "status")
    val status: String = CycleStatus.RUNNING
)

object CycleStatus {
    const val RUNNING  = "RUNNING"
    const val COMPLETE = "COMPLETE"
    const val ABORTED  = "ABORTED"
}

// ─── METABOLIC LEDGER ───────────────────────────────────────────

@Entity(
    tableName = "metabolic_ledger",
    indices = [Index(value = ["cycle_date"])]
)
data class LedgerEntryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    // YYYY-MM-DD string for grouping by day
    @ColumnInfo(name = "cycle_date")
    val cycleDate: String,

    @ColumnInfo(name = "cycle_id")
    val cycleId: Long,

    // Bytes added to device storage since last cycle
    @ColumnInfo(name = "accumulated_bytes")
    val accumulatedBytes: Long = 0L,

    // Bytes identified as redundant
    @ColumnInfo(name = "redundant_bytes")
    val redundantBytes: Long = 0L,

    // Bytes actually reclaimed by user action
    @ColumnInfo(name = "reclaimed_bytes")
    val reclaimedBytes: Long = 0L,

    @ColumnInfo(name = "items_reclaimed")
    val itemsReclaimed: Int = 0,

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis()
)

// ─── PROJECT CLUSTER ────────────────────────────────────────────

@Entity(
    tableName = "project_clusters",
    indices = [Index(value = ["detected_at"])]
)
data class ProjectClusterEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "common_path")
    val commonPath: String,

    @ColumnInfo(name = "file_count")
    val fileCount: Int,

    @ColumnInfo(name = "total_size_bytes")
    val totalSizeBytes: Long,

    // PENDING | INTERRED | RECYCLED | DISMISSED
    @ColumnInfo(name = "action_taken")
    val actionTaken: String = ClusterAction.PENDING,

    @ColumnInfo(name = "detected_at")
    val detectedAt: Long = System.currentTimeMillis()
)

object ClusterAction {
    const val PENDING   = "PENDING"
    const val INTERRED  = "INTERRED"   // Sent to NECROWARE
    const val RECYCLED  = "RECYCLED"
    const val DISMISSED = "DISMISSED"
}
