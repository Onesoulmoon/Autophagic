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
// CYCLE SCREEN — METABOLIZE ACTION
//
// The only screen where destruction occurs — and only
// after the user explicitly confirms.
//
// Flow:
//   1. User stages files in ECOLOGY and REDUNDANT screens
//   2. CYCLE shows the full staged batch for review
//   3. [ INITIATE METABOLIZE ] → confirm dialog
//   4. Execute → files sent to system trash (MediaStore.trash)
//   5. Ledger updated — reclaimed bytes recorded
//
// Also: trigger button to run a fresh metabolic cycle scan.
// ═══════════════════════════════════════════════════════════════

@Composable
fun CycleScreen(viewModel: MainViewModel) {
    val batch   by viewModel.stagedBatch.collectAsStateWithLifecycle()
    val status  by viewModel.status.collectAsStateWithLifecycle()
    val biomass by viewModel.biomass.collectAsStateWithLifecycle()
    var showConfirmDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().bioScanlines(),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        item { BioSectionHeader(title = "METABOLIC CYCLE", subtitle = "OBSERVE · PROPOSE · METABOLIZE") }

        // ── CYCLE TRIGGER ───────────────────────────────────────
        item {
            Box(Modifier.padding(horizontal = 12.dp)) {
                CycleTriggerPanel(
                    biomass   = biomass,
                    status    = status,
                    onRun     = { viewModel.runMetabolicCycle() },
                    onClear   = { viewModel.clearStatus() }
                )
            }
        }

        // ── STAGED BATCH ────────────────────────────────────────
        item {
            BioSectionHeader(
                title    = "STAGED FOR METABOLISM",
                subtitle = if (batch != null)
                    "${batch!!.count} FILES · ${formatBytes(batch!!.totalBytes)}"
                else "NOTHING STAGED"
            )
        }

        if (batch == null || batch!!.count == 0) {
            item {
                BioEmptyState(
                    title    = "BATCH EMPTY",
                    subtitle = "Stage files in ECOLOGY or REDUNDANT\nto prepare for metabolism."
                )
            }
        } else {
            // Metabolize action button — shown before file list so it's immediately visible
            item {
                Box(Modifier.padding(horizontal = 12.dp)) {
                    Box(
                        modifier = Modifier.fillMaxWidth()
                            .background(AutoCritVeil.copy(alpha = 0.5f))
                            .border(Dp(0.5f), AutoCritical.copy(alpha = 0.4f))
                            .cellWall(AutoCritical.copy(alpha = 0.6f))
                            .padding(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("METABOLIZE STAGED BATCH",
                                style = AutoMassHead.copy(color = AutoCritical, letterSpacing = 2.sp))
                            Text(
                                "${batch!!.count} items · ${formatBytes(batch!!.totalBytes)} · " +
                                "Files will be sent to system trash.",
                                style = AutoMicro.copy(color = AutoIvory)
                            )
                            BioButton(
                                label   = "INITIATE METABOLIZE",
                                onClick = { showConfirmDialog = true },
                                color   = AutoCritical,
                                enabled = status !is AutoStatus.Working,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // Staged file list
            item { BioSectionHeader(title = "STAGED FILES") }
            items(batch!!.items, key = { it.id }) { file ->
                BiomassFileRow(
                    file      = file,
                    onUnstage = { viewModel.unstageFile(file.id) }
                )
            }
        }

        item { Spacer(Modifier.height(80.dp)) }
    }

    // ── CONFIRM DIALOG ──────────────────────────────────────────
    if (showConfirmDialog && batch != null) {
        MetabolizeConfirmDialog(
            batch     = batch!!,
            onConfirm = {
                viewModel.executeMetabolize()
                showConfirmDialog = false
            },
            onDismiss = { showConfirmDialog = false }
        )
    }
}

// ─── CYCLE TRIGGER PANEL ────────────────────────────────────────

@Composable
private fun CycleTriggerPanel(
    biomass: DigitalBiomass?,
    status: AutoStatus,
    onRun: () -> Unit,
    onClear: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxWidth()
            .background(AutoSurface)
            .border(Dp(0.5f), AutoLine)
            .cellWall(AutoGreenDim)
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("METABOLIC CYCLE ENGINE", style = AutoLabel.copy(color = AutoGreenDim))
            Text(
                "The cycle ingests all MediaStore-indexed files, classifies them " +
                "by age and type, computes SHA-256 hashes for exact deduplication, " +
                "and applies perceptual hashing for visual duplicate detection.\n" +
                "The organism observes. It never acts without your confirmation.",
                style = AutoMicro.copy(color = AutoGrayDim)
            )

            biomass?.let { b ->
                BioDotRule()
                AutoDataRow("TOTAL BIOMASS",  formatBytes(b.totalBytes))
                AutoDataRow("RECLAIMABLE",    formatBytes(b.reclaimableBytes),
                    valueColor = if (b.reclaimableBytes > b.totalBytes * 0.1f) AutoCritical else AutoGreenDim)
                AutoDataRow("REDUNDANT MASS", formatBytes(b.redundantBytes), valueColor = AutoRedundant)
            }

            BioDotRule()

            // Status display
            when (status) {
                is AutoStatus.Working -> {
                    Text(status.message, style = AutoMicro.copy(color = AutoGreenDim))
                }
                is AutoStatus.Done -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(status.message, style = AutoMicro.copy(color = AutoGreenHi),
                            modifier = Modifier.weight(1f))
                        Text("✕", style = AutoMicro.copy(color = AutoGhost),
                            modifier = Modifier.clickable { onClear() })
                    }
                }
                is AutoStatus.Failure -> {
                    Text(status.message, style = AutoMicro.copy(color = AutoCritical))
                }
                else -> {}
            }

            BioButton(
                label   = if (status is AutoStatus.Working) "CYCLE RUNNING..." else "RUN METABOLIC CYCLE",
                onClick = onRun,
                color   = AutoGreen,
                enabled = status !is AutoStatus.Working,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

// ─── CONFIRM DIALOG ─────────────────────────────────────────────

@Composable
private fun MetabolizeConfirmDialog(
    batch: RecycleBatch,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize().background(AutoVoid.copy(alpha = 0.85f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(0.9f)
                .background(AutoSurface)
                .border(Dp(0.5f), AutoCritical.copy(alpha = 0.5f))
                .cellWall(AutoCritical.copy(alpha = 0.7f), size = 10.dp)
                .clickable(enabled = false) {}
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("METABOLIZE CONFIRMATION",
                style = AutoMassHead.copy(color = AutoCritical, letterSpacing = 2.sp))
            BioDivider(color = AutoCritical.copy(alpha = 0.3f))

            Text(
                "The following will be sent to the system recycle bin:",
                style = AutoMicro.copy(color = AutoGrayDim)
            )
            Text(
                "${batch.count} FILES",
                style = AutoData.copy(color = AutoCritical, fontSize = 20.sp)
            )
            Text(
                formatBytes(batch.totalBytes) + " TO BE RECLAIMED",
                style = AutoMicro.copy(color = AutoIvory)
            )
            Text(
                "Files go to system trash — you can restore them from there.\n" +
                "This action cannot be undone from within AUTOPHAGIC.",
                style = AutoMicro.copy(color = AutoGrayDim)
            )

            BioDotRule()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BioButton("CANCEL", onDismiss, Modifier.weight(1f), AutoGrayDim)
                BioButton("CONFIRM METABOLIZE", onConfirm, Modifier.weight(1f), AutoCritical)
            }
        }
    }
}
