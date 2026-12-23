package com.necrosed.autophagic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.necrosed.autophagic.data.model.DuplicateGroup
import com.necrosed.autophagic.ui.MainViewModel
import com.necrosed.autophagic.ui.components.*
import com.necrosed.autophagic.ui.theme.*

// ═══════════════════════════════════════════════════════════════
// REDUNDANT SCREEN — DUPLICATE BROWSER
// ═══════════════════════════════════════════════════════════════

@Composable
fun RedundantScreen(viewModel: MainViewModel) {
    val groups        by viewModel.duplicateGroups.collectAsStateWithLifecycle()
    val selectedGroup by viewModel.selectedGroup.collectAsStateWithLifecycle()

    if (selectedGroup != null) {
        GroupDetailView(
            group      = selectedGroup!!,
            onClose    = viewModel::clearSelectedGroup,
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
                Text(
                    "← REDUNDANT", style = AutoMicro.copy(color = AutoGreenDim),
                    modifier = Modifier.clickable { onClose() }
                )
                Column(horizontalAlignment = Alignment.End) {
                    Text(group.groupType, style = AutoBadge.copy(color = AutoGreenDim, letterSpacing = 2.sp))
                    Text(
                        "${group.memberCount} COPIES  ${formatBytes(group.totalSizeBytes)}",
                        style = AutoMicro.copy(color = AutoGrayDim)
                    )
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
