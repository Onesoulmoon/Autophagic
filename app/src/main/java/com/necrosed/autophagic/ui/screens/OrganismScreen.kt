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
import com.necrosed.autophagic.ui.AutoStatus
import com.necrosed.autophagic.ui.MainViewModel
import com.necrosed.autophagic.ui.components.*
import com.necrosed.autophagic.ui.theme.*

// ═══════════════════════════════════════════════════════════════
// ORGANISM SCREEN — HOME / METABOLIC STATE
//
// The organism's vital signs. Not a dashboard — a living panel.
// Shows imbalance state, biomass overview, ledger, and project
// clusters flagged for NECROWARE handoff.
// ═══════════════════════════════════════════════════════════════

@Composable
fun OrganismScreen(viewModel: MainViewModel) {
    val state    by viewModel.metabolicState.collectAsStateWithLifecycle()
    val biomass  by viewModel.biomass.collectAsStateWithLifecycle()
    val ledger   by viewModel.recentLedger.collectAsStateWithLifecycle()
    val clusters by viewModel.pendingClusters.collectAsStateWithLifecycle()
    val status   by viewModel.status.collectAsStateWithLifecycle()
    val progress by viewModel.scanProgress.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize().bioScanlines(),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        // ── WORDMARK ────────────────────────────────────────────
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 18.dp)) {
                Text("AUTOPHAGIC", style = AutoWordmark)
                Text("DIGITAL METABOLISM ENGINE",
                    style = AutoLabel.copy(color = AutoGrayDim, letterSpacing = 5.sp))
                Spacer(Modifier.height(12.dp))
                BioDivider()
            }
        }

        // ── METABOLIC STATE PANEL ────────────────────────────────
        item {
            Box(Modifier.padding(horizontal = 12.dp)) {
                MetabolicStatePanel(state = state, isScanning = status is AutoStatus.Working)
            }
        }

        // ── SCAN PROGRESS ───────────────────────────────────────
        progress?.let { prog ->
            item {
                Box(
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .background(AutoSurfaceMid)
                        .border(Dp(0.5f), AutoGreenDim.copy(alpha = 0.4f))
                        .padding(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(prog.message, style = AutoMicro.copy(color = AutoGreenDim))
                        if (prog.total > 0) {
                            val frac = prog.examined.toFloat() / prog.total.coerceAtLeast(1)
                            val filled = (frac * 20).toInt().coerceIn(0, 20)
                            Text(
                                "█".repeat(filled) + "░".repeat(20 - filled),
                                style = AutoData.copy(color = AutoGreen, fontSize = 11.sp)
                            )
                        }
                    }
                }
            }
        }

        // ── STATUS BAR ──────────────────────────────────────────
        if (status !is AutoStatus.Idle && progress == null) {
            item {
                val (msg, color) = when (status) {
                    is AutoStatus.Done    -> (status as AutoStatus.Done).message to AutoGreenHi
                    is AutoStatus.Working -> (status as AutoStatus.Working).message to AutoGreenDim
                    is AutoStatus.Failure -> (status as AutoStatus.Failure).message to AutoCritical
                    else -> "" to AutoGray
                }
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp)
                        .background(AutoSurfaceMid)
                        .border(Dp(0.5f), color.copy(alpha = 0.4f))
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(msg, style = AutoMicro.copy(color = color), modifier = Modifier.weight(1f))
                    if (status !is AutoStatus.Working)
                        Text("✕", style = AutoMicro.copy(color = AutoGhost),
                            modifier = Modifier.clickable { viewModel.clearStatus() })
                }
            }
        }

        // ── BIOMASS ─────────────────────────────────────────────
        biomass?.let { b ->
            item {
                BioSectionHeader(
                    title    = "DIGITAL BIOMASS",
                    subtitle = formatBytes(b.totalBytes) + " · ${b.totalCount} FILES"
                )
            }
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BiomassBar(b, Modifier.fillMaxWidth())
                    BiomassTally(b)
                }
            }
        }

        // ── PROJECT CLUSTERS (NECROWARE HANDOFF) ─────────────────
        if (clusters.isNotEmpty()) {
            item {
                BioSectionHeader(
                    title    = "POTENTIAL REMAINS",
                    subtitle = "${clusters.size} PROJECT CLUSTER(S) DETECTED"
                )
            }
            items(clusters.take(3)) { cluster ->
                Box(Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
                    ProjectClusterCard(
                        cluster  = cluster,
                        onInter  = { viewModel.markClusterInterred(cluster.id) },
                        onDismiss = { viewModel.dismissCluster(cluster.id) }
                    )
                }
            }
        }

        // ── METABOLIC LEDGER ─────────────────────────────────────
        if (ledger.isNotEmpty()) {
            item {
                BioSectionHeader(
                    title    = "METABOLIC LEDGER",
                    subtitle = "RECENT CYCLES"
                )
            }
            item {
                Box(Modifier.padding(horizontal = 12.dp)) {
                    LedgerPanel(ledger = ledger.take(7))
                }
            }
        }

        item { Spacer(Modifier.height(80.dp)) }
    }
}

// ─── METABOLIC STATE PANEL ──────────────────────────────────────

@Composable
private fun MetabolicStatePanel(state: MetabolicState?, isScanning: Boolean) {
    val isImbalanced = state?.isImbalanced == true

    Box(
        modifier = Modifier.fillMaxWidth()
            .background(if (isImbalanced) AutoCritVeil.copy(alpha = 0.4f) else AutoSurface)
            .border(Dp(0.5f), if (isImbalanced) AutoCritical.copy(alpha = 0.3f) else AutoLine)
            .cellWall(if (isImbalanced) AutoCritical.copy(alpha = 0.5f) else AutoGreenDim)
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                if (isImbalanced) "METABOLIC IMBALANCE DETECTED"
                else if (state == null) "ORGANISM DORMANT — NO CYCLE RUN"
                else "ORGANISM STABLE",
                style = AutoMassHead.copy(
                    color = if (isImbalanced) AutoCritical else AutoGreenHi,
                    letterSpacing = 3.sp
                )
            )
            BioDotRule()
            state?.let { s ->
                s.lastCycleAt?.let { AutoDataRow("LAST CYCLE",   formatDate(it)) }
                s.nextCycleAt?.let { AutoDataRow("NEXT REVIEW",  formatDate(it)) }
                if (s.totalReclaimed > 0)
                    AutoDataRow("TOTAL RECLAIMED", formatBytes(s.totalReclaimed), valueColor = AutoGreenHi)
                s.biomass?.let { b ->
                    AutoDataRow("RECLAIMABLE",
                        formatBytes(b.reclaimableBytes) + " · ${b.reclaimableCount} items",
                        valueColor = if (isImbalanced) AutoCritical else AutoGreenDim)
                }
            }
        }
    }
}

// ─── PROJECT CLUSTER CARD ───────────────────────────────────────

@Composable
private fun ProjectClusterCard(
    cluster: ProjectCluster,
    onInter: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxWidth()
            .background(AutoAccumVeil.copy(alpha = 0.4f))
            .border(Dp(0.5f), AutoAccum.copy(alpha = 0.3f))
            .cellWall(AutoAccum.copy(alpha = 0.5f))
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("DORMANT CLUSTER DETECTED", style = AutoLabel.copy(color = AutoAccumHi))
            Text(cluster.commonPath, style = AutoFileName.copy(color = AutoIvory),
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${cluster.fileCount} FILES", style = AutoMicro.copy(color = AutoGrayDim))
                Text(formatBytes(cluster.totalSizeBytes), style = AutoMicro.copy(color = AutoAccumHi))
                Text(formatDate(cluster.detectedAt), style = AutoMicro.copy(color = AutoGhost))
            }
            Text("Pattern: code + assets + documents. Possible abandoned project.",
                style = AutoMicro.copy(color = AutoGrayDim))
            BioDotRule()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BioButton("DISMISS", onDismiss, Modifier.weight(1f), AutoGrayDim)
                BioButton("INTER IN NECROWARE", onInter, Modifier.weight(1f), AutoAccum)
            }
        }
    }
}

// ─── LEDGER PANEL ───────────────────────────────────────────────

@Composable
private fun LedgerPanel(ledger: List<LedgerEntry>) {
    Box(
        modifier = Modifier.fillMaxWidth()
            .background(AutoSurface)
            .border(Dp(0.5f), AutoLine)
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ledger.forEach { entry ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(entry.cycleDate, style = AutoMicro.copy(color = AutoGhost),
                        modifier = Modifier.width(70.dp))
                    if (entry.accumulatedBytes > 0)
                        Text("+${formatBytes(entry.accumulatedBytes)}",
                            style = AutoMicro.copy(color = AutoAccum))
                    if (entry.redundantBytes > 0)
                        Text("-${formatBytes(entry.redundantBytes)} redundant",
                            style = AutoMicro.copy(color = AutoRedundant))
                    if (entry.reclaimedBytes > 0)
                        Text("= ${formatBytes(entry.reclaimedBytes)} reclaimed",
                            style = AutoMicro.copy(color = AutoGreenHi))
                }
            }
        }
    }
}
