package com.necrosed.autophagic.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.necrosed.autophagic.ui.components.*
import com.necrosed.autophagic.ui.screens.*
import com.necrosed.autophagic.ui.theme.*

// ═══════════════════════════════════════════════════════════════
// AUTOPHAGIC — NAVIGATION SCAFFOLD
//
//   SCAN     — access, scan modes, progress, last result
//   MAP      — treemap + explorer, inspection, review queue
//   ANALYSIS — overview, files/filters, types, findings, duplicates
//   HISTORY  — snapshots, comparison, ledger
//
// The review queue (files chosen for removal) is global: it stays
// visible above the navigation bar and nothing happens until the
// user confirms it in the review dialog.
// ═══════════════════════════════════════════════════════════════

enum class AutoTab(val label: String, val symbol: String) {
    SCAN     ("SCAN",     "◉"),
    MAP      ("MAP",      "▦"),
    ANALYSIS ("ANALYSIS", "≋"),
    HISTORY  ("HISTORY",  "⟲"),
}

@Composable
fun MainScreen(viewModel: MainViewModel, storageVm: StorageViewModel, actions: AppActions) {
    val isLoading   by viewModel.isLoading.collectAsStateWithLifecycle()
    val stagedBatch by viewModel.stagedBatch.collectAsStateWithLifecycle()
    val queue       by storageVm.queue.collectAsStateWithLifecycle()
    val queueMsg    by storageVm.queueMessage.collectAsStateWithLifecycle()
    val latest      by storageVm.latest.collectAsStateWithLifecycle()
    var activeTab   by remember { mutableStateOf(AutoTab.SCAN) }
    var analysisTab by remember { mutableIntStateOf(0) }
    var showQueue   by remember { mutableStateOf(false) }

    // ── system trash confirmation (Android 11+) ──────────────────
    var trashSource by remember { mutableIntStateOf(0) }   // 0 = duplicates queue, 1 = file queue
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val ok = r.resultCode == Activity.RESULT_OK
        if (trashSource == 0) viewModel.onTrashResult(ok) else storageVm.onTrashResult(ok)
    }
    LaunchedEffect(Unit) {
        viewModel.trashRequests.collect { trashSource = 0; launcher.launch(IntentSenderRequest.Builder(it).build()) }
    }
    LaunchedEffect(Unit) {
        storageVm.trashRequests.collect { trashSource = 1; launcher.launch(IntentSenderRequest.Builder(it).build()) }
    }
    // The user may have granted all-files access in system settings.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { storageVm.refreshAccess() }

    Box(Modifier.fillMaxSize().background(AutoVoid)) {
        if (isLoading) {
            BioLoading(Modifier.fillMaxSize())
        } else {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                if (activeTab != AutoTab.SCAN) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("AUTOPHAGIC", style = AutoLabel.copy(color = AutoGreenHi, letterSpacing = 3.sp, fontSize = 11.sp))
                        latest?.let { Text("${formatBytes(it.totalBytes)} SCANNED · ${formatRelative(it.startedAt)}", style = AutoMicro.copy(color = AutoGray)) }
                    }
                    BioDivider(color = AutoLine.copy(alpha = 0.5f))
                }

                Box(Modifier.weight(1f)) {
                    when (activeTab) {
                        AutoTab.SCAN     -> ScanScreen(
                            storageVm, actions,
                            onOpenMap = { activeTab = AutoTab.MAP },
                            onShowFiles = { analysisTab = 1; activeTab = AutoTab.ANALYSIS },
                            onOpenApps = { analysisTab = 2; activeTab = AutoTab.ANALYSIS }
                        )
                        AutoTab.MAP      -> MapScreen(storageVm)
                        AutoTab.ANALYSIS -> AnalysisScreen(storageVm, viewModel, actions, analysisTab, { analysisTab = it }) { activeTab = AutoTab.MAP }
                        AutoTab.HISTORY  -> HistoryScreen(storageVm, viewModel) { activeTab = AutoTab.MAP }
                    }
                }

                queueMsg?.let { m ->
                    Text(m, style = AutoLabel.copy(color = AutoAccumHi, fontSize = 10.sp),
                        modifier = Modifier.fillMaxWidth().background(AutoSurface).clickable { storageVm.clearQueueMessage() }.padding(16.dp))
                }
                if (queue.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().background(AutoSurfaceMid).padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("REVIEW QUEUE · ${queue.size} files · ${formatBytes(queue.sumOf { it.sizeBytes })}", style = AutoData.copy(color = AutoPaper, fontSize = 11.sp))
                        BioButton("REVIEW", { showQueue = true }, color = AutoAccumHi)
                    }
                }

                AutoBottomNav(
                    activeTab   = activeTab,
                    stagedCount = (stagedBatch?.count ?: 0) + queue.size,
                    onTabSelect = { activeTab = it }
                )
            }
        }

        InspectSheet(storageVm) { dir -> storageVm.openDir(dir.nodeId); activeTab = AutoTab.MAP }
        if (showQueue) QueueDialog(storageVm) { showQueue = false }
    }
}

// ─── BOTTOM NAV ─────────────────────────────────────────────────

@Composable
private fun AutoBottomNav(
    activeTab: AutoTab,
    stagedCount: Int,
    onTabSelect: (AutoTab) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(AutoVoid)
    ) {
        BioDivider(color = AutoLineMid)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            AutoTab.entries.forEach { tab ->
                AutoNavItem(
                    tab         = tab,
                    isActive    = tab == activeTab,
                    badge       = if (tab == AutoTab.ANALYSIS && stagedCount > 0) stagedCount else null,
                    onClick     = { onTabSelect(tab) }
                )
            }
        }
    }
}

@Composable
private fun AutoNavItem(
    tab: AutoTab,
    isActive: Boolean,
    badge: Int?,
    onClick: () -> Unit
) {
    val color = if (isActive) AutoGreen else AutoGrayDim

    Box {
        Column(
            modifier = Modifier
                .clickable { onClick() }
                .drawBehind {
                    if (isActive) drawLine(AutoGreen,
                        Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
                }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(tab.symbol, style = AutoData.copy(color = color, fontSize = 14.sp))
            Text(tab.label,  style = AutoNav.copy(color = color))
        }

        // Badge dot — staged items in CYCLE
        if (badge != null && badge > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 8.dp)
                    .size(6.dp)
                    .background(
                        AutoCritical,
                        shape = androidx.compose.foundation.shape.CircleShape
                    )
            )
        }
    }
}
