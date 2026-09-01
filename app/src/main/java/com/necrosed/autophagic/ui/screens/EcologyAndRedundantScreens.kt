package com.necrosed.autophagic.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.necrosed.autophagic.data.model.*
import com.necrosed.autophagic.ui.MainViewModel
import com.necrosed.autophagic.ui.components.*
import com.necrosed.autophagic.ui.theme.*

// ═══════════════════════════════════════════════════════════════
// ECOLOGY SCREEN — BIOMASS BREAKDOWN BY CLASS
// ═══════════════════════════════════════════════════════════════

@Composable
fun EcologyScreen(viewModel: MainViewModel) {
    val biomass       by viewModel.biomass.collectAsStateWithLifecycle()
    val selectedClass by viewModel.selectedClass.collectAsStateWithLifecycle()
    val classFiles    by viewModel.classFiles.collectAsStateWithLifecycle()

    if (selectedClass != null) {
        ClassDetailView(
            massClass = selectedClass!!,
            files     = classFiles,
            onClose   = viewModel::clearSelectedClass,
            onStage   = { viewModel.stageFile(it) },
            onUnstage = { viewModel.unstageFile(it) }
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().bioScanlines(),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        item { BioSectionHeader(title = "DIGITAL ECOLOGY", subtitle = "BIOMASS BY MASS CLASS") }

        biomass?.let { b ->
            item {
                Box(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                    BiomassBar(b)
                }
            }

            // Mass class tiles — tap to drill in
            items(MassClass.entries) { cls ->
                val (count, bytes) = when (cls) {
                    MassClass.ACTIVE    -> b.activeCount    to b.activeBytes
                    MassClass.STABLE    -> b.stableCount    to b.stableBytes
                    MassClass.DORMANT   -> b.dormantCount   to b.dormantBytes
                    MassClass.REDUNDANT -> b.redundantCount to b.redundantBytes
                    MassClass.WASTE     -> b.wasteCount     to b.wasteBytes
                }
                if (count == 0) return@items
                Box(Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
                    MassClassTile(
                        massClass = cls,
                        count     = count,
                        bytes     = bytes,
                        total     = b.totalBytes,
                        onClick   = { viewModel.openClass(cls) }
                    )
                }
            }
        } ?: item {
            BioEmptyState(
                title    = "NO BIOMASS DATA",
                subtitle = "Run a metabolic cycle to classify storage."
            )
        }

        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun MassClassTile(
    massClass: MassClass,
    count: Int, bytes: Long, total: Long,
    onClick: () -> Unit
) {
    val color    = massColor(massClass.name)
    val fraction = (bytes.toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f)

    Box(
        modifier = Modifier.fillMaxWidth()
            .background(massVeil(massClass.name))
            .border(Dp(0.5f), color.copy(alpha = 0.3f))
            .cellWall(color.copy(alpha = 0.5f))
            .clickable { onClick() }
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(massClass.displayName,
                    style = AutoMassHead.copy(color = color, letterSpacing = 3.sp))
                Text("$count FILES  ${formatBytes(bytes)}",
                    style = AutoMicro.copy(color = color))
            }
            // Fraction bar
            Box(Modifier.fillMaxWidth().height(3.dp).background(AutoLine)) {
                Box(Modifier.fillMaxWidth(fraction).height(3.dp).background(color.copy(alpha = 0.7f)))
            }
            Text(
                when (massClass) {
                    MassClass.ACTIVE    -> "Modified within 7 days. Likely in use."
                    MassClass.STABLE    -> "Modified 7–90 days ago. Stable reference material."
                    MassClass.DORMANT   -> "Unmodified for 90+ days. Potential recovery candidates."
                    MassClass.REDUNDANT -> "Exact or visual duplicates. Safe to metabolize."
                    MassClass.WASTE     -> "Temporary files and cache. Reclaimable immediately."
                },
                style = AutoMicro.copy(color = AutoGrayDim)
            )
            Text("EXAMINE →", style = AutoMicro.copy(color = color, letterSpacing = 2.sp))
        }
    }
}

// ─── CLASS DETAIL VIEW ──────────────────────────────────────────

@Composable
private fun ClassDetailView(
    massClass: MassClass,
    files: List<BiomassFile>,
    onClose: () -> Unit,
    onStage: (Long) -> Unit,
    onUnstage: (Long) -> Unit
) {
    val color = massColor(massClass.name)
    LazyColumn(
        modifier = Modifier.fillMaxSize().bioScanlines(),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
            ) {
                Text("← ECOLOGY", style = AutoMicro.copy(color = AutoGreenDim),
                    modifier = Modifier.clickable { onClose() })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(massClass.displayName, style = AutoBadge.copy(color = color, letterSpacing = 2.sp),
                        modifier = Modifier.border(Dp(0.5f), color.copy(alpha = 0.4f))
                            .padding(horizontal = 5.dp, vertical = 2.dp))
                    Text("${files.size} FILES  ${formatBytes(files.sumOf { it.sizeBytes })}",
                        style = AutoMicro.copy(color = AutoGrayDim))
                }
            }
            BioDivider()
        }
        if (files.isEmpty()) {
            item { BioEmptyState("NO FILES", "No files in this mass class.") }
        } else {
            items(files, key = { it.id }) { file ->
                BiomassFileRow(file = file,
                    onStage   = if (!file.isGroupRepresentative) ({ onStage(file.id) }) else null,
                    onUnstage = if (file.stagedForRecycle) ({ onUnstage(file.id) }) else null)
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

// ═══════════════════════════════════════════════════════════════
// REDUNDANT SCREEN — DUPLICATE BROWSER
// ═══════════════════════════════════════════════════════════════

@Composable
fun RedundantScreen(viewModel: MainViewModel) {
    val groups        by viewModel.duplicateGroups.collectAsStateWithLifecycle()
    val selectedGroup by viewModel.selectedGroup.collectAsStateWithLifecycle()

    if (selectedGroup != null) {
        GroupDetailView(
            group     = selectedGroup!!,
            onClose   = viewModel::clearSelectedGroup,
            onStageAll = { viewModel.stageGroup(selectedGroup!!.id) },
            onClearAll = { viewModel.clearGroupStaging(selectedGroup!!.id) },
            onStage    = { viewModel.stageFile(it) },
            onUnstage  = { viewModel.unstageFile(it) }
        )
        return
    }

    val totalRedundant = remember(groups) { groups.sumOf { it.reclaimableBytes } }

    LazyColumn(
        modifier = Modifier.fillMaxSize().bioScanlines(),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        item {
            BioSectionHeader(
                title    = "REDUNDANT MASS",
                subtitle = "${groups.size} GROUPS · ${formatBytes(totalRedundant)} RECLAIMABLE"
            )
        }

        if (groups.isEmpty()) {
            item {
                BioEmptyState(
                    title    = "NO DUPLICATES DETECTED",
                    subtitle = "Run a metabolic cycle to scan for redundant mass."
                )
            }
        } else {
            items(groups, key = { it.id }) { group ->
                Box(Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
                    DuplicateGroupCard(group = group, onClick = { viewModel.openGroup(group.id) })
                }
            }
        }

        item { Spacer(Modifier.height(80.dp)) }
    }
}

// ─── GROUP DETAIL VIEW ──────────────────────────────────────────

@Composable
private fun GroupDetailView(
    group: DuplicateGroup,
    onClose: () -> Unit,
    onStageAll: () -> Unit,
    onClearAll: () -> Unit,
    onStage: (Long) -> Unit,
    onUnstage: (Long) -> Unit
) {
    val stagedCount = group.members.count { it.stagedForRecycle }

    LazyColumn(
        modifier = Modifier.fillMaxSize().bioScanlines(),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
            ) {
                Text("← REDUNDANT", style = AutoMicro.copy(color = AutoGreenDim),
                    modifier = Modifier.clickable { onClose() })
                Column(horizontalAlignment = Alignment.End) {
                    Text(group.groupType, style = AutoBadge.copy(color = AutoGreenDim, letterSpacing = 2.sp))
                    Text("${group.memberCount} COPIES  ${formatBytes(group.totalSizeBytes)}",
                        style = AutoMicro.copy(color = AutoGrayDim))
                }
            }
            BioDivider()
        }

        // Summary
        item {
            Box(
                modifier = Modifier.fillMaxWidth().padding(12.dp)
                    .background(AutoSurface).border(Dp(0.5f), AutoLine).padding(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AutoDataRow("TYPE", group.groupType)
                    AutoDataRow("COPIES", "${group.memberCount}")
                    AutoDataRow("TOTAL SIZE", formatBytes(group.totalSizeBytes))
                    AutoDataRow("RECLAIMABLE", formatBytes(group.reclaimableBytes), valueColor = AutoGreenHi)
                    group.sharedHash?.let {
                        AutoDataRow("HASH", it.take(16) + "…")
                    }
                }
            }
        }

        // Batch actions
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BioButton("STAGE ALL DUPLICATES", onStageAll, Modifier.weight(1f), AutoCritical)
                if (stagedCount > 0)
                    BioButton("CLEAR STAGING", onClearAll, Modifier.weight(1f), AutoGrayDim)
            }
        }

        // Members
        item { BioSectionHeader(title = "MEMBERS", subtitle = "${group.members.size} FILES") }
        items(group.members, key = { it.id }) { file ->
            BiomassFileRow(
                file      = file,
                onStage   = if (!file.isGroupRepresentative) ({ onStage(file.id) }) else null,
                onUnstage = if (file.stagedForRecycle) ({ onUnstage(file.id) }) else null
            )
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}
