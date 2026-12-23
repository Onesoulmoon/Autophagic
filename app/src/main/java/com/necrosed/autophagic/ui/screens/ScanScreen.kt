package com.necrosed.autophagic.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.necrosed.autophagic.R
import com.necrosed.autophagic.data.repository.FileFilter
import com.necrosed.autophagic.scanner.ScanMode
import com.necrosed.autophagic.ui.StorageViewModel
import com.necrosed.autophagic.ui.components.*
import com.necrosed.autophagic.ui.theme.*

// ═══════════════════════════════════════════════════════════════
// SCAN — one primary action, then a calm summary.
// Details live in the other tabs; this screen stays short.
// ═══════════════════════════════════════════════════════════════

private data class ModeInfo(val mode: ScanMode, val title: String, val text: String, val needsFull: Boolean)

private val MODES = listOf(
    ModeInfo(ScanMode.QUICK, "QUICK", "Your usual folders: photos, videos, music, downloads, documents.", false),
    ModeInfo(ScanMode.FULL, "FULL", "Everything Android lets this app read.", true),
    ModeInfo(ScanMode.CUSTOM, "CUSTOM", "Pick the folders to scan.", true),
    ModeInfo(ScanMode.MEDIA, "MEDIA", "Only files Android has indexed. Needs no special access.", false),
    ModeInfo(ScanMode.LARGE, "LARGE", "Only files of 100 MB or more are listed. Folder totals stay complete.", true)
)

@Composable
fun ScanScreen(
    vm: StorageViewModel, actions: AppActions,
    onOpenMap: () -> Unit, onShowFiles: () -> Unit, onOpenApps: () -> Unit
) {
    val full by vm.fullAccess.collectAsStateWithLifecycle()
    val scanning by vm.scanning.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val latest by vm.latest.collectAsStateWithLifecycle()
    val volume by vm.volume.collectAsStateWithLifecycle()
    val analysis by vm.analysis.collectAsStateWithLifecycle()
    val since by vm.since.collectAsStateWithLifecycle()

    var mode by remember { mutableStateOf(ScanMode.QUICK) }
    var showPicker by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf(setOf<String>()) }

    val info = MODES.first { it.mode == mode }
    val unavailable = info.needsFull && !full

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        // ─── header ─────────────────────────────────────────────
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(
                painterResource(R.drawable.autophagic_logo), contentDescription = "Autophagic",
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop
            )
            Spacer(Modifier.width(14.dp))
            Text("AUTOPHAGIC", style = AutoWordmark, modifier = Modifier.weight(1f))
        }

        // ─── storage at a glance ────────────────────────────────
        val (total, free) = volume
        val used = (total - free).coerceAtLeast(0)
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(formatBytes(used), style = AutoMetric)
                Text("  used of ${formatBytes(total)}", style = AutoData.copy(color = AutoGray))
            }
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(AutoLine)) {
                Box(Modifier.fillMaxWidth(if (total > 0) (used.toFloat() / total).coerceIn(0.02f, 1f) else 0.02f).height(6.dp).background(AutoGreen))
            }
            Text("${formatBytes(free)} free", style = AutoMicro.copy(color = AutoGray))
        }

        Spacer(Modifier.height(24.dp))

        // ─── the one action ─────────────────────────────────────
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MODES.forEach { m -> Chip(m.title, mode == m.mode) { if (!scanning) mode = m.mode } }
            }
            Text(
                if (unavailable) "${info.text} Needs all-files access." else info.text,
                style = AutoMicro.copy(color = if (unavailable) AutoAccumHi else AutoGray)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (scanning) {
                    BioButton("CANCEL", { vm.cancelScan() }, color = AutoCritHi)
                } else {
                    BioButton("SCAN STORAGE", {
                        val effective = if (unavailable) ScanMode.MEDIA else mode
                        if (effective == ScanMode.CUSTOM) showPicker = true else vm.startScan(effective)
                    })
                    if (latest != null) BioButton("RESCAN", { vm.rescan() }, color = AutoGray)
                }
            }
            if (!full) {
                Text("Only files in Android's media index can be seen right now. Grant all-files access for a complete scan.", style = AutoMicro.copy(color = AutoGray))
                BioButton("GRANT ALL-FILES ACCESS", { actions.requestAllFilesAccess() }, color = AutoAccumHi)
            }
        }

        // ─── progress ───────────────────────────────────────────
        progress?.let { p ->
            Spacer(Modifier.height(20.dp))
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${formatBytes(p.bytes)} indexed", style = AutoMetric)
                Box(Modifier.fillMaxWidth().height(4.dp).background(AutoLine)) {
                    Box(Modifier.fillMaxWidth(p.estimate.coerceIn(0.01f, 1f)).height(4.dp).background(AutoGreen))
                }
                Text("about ${(p.estimate * 100).toInt()}% (an estimate) · ${"%,d".format(p.files)} files", style = AutoData.copy(color = AutoIvory))
                Text(p.currentPath.ifEmpty { "…" }, style = AutoMicro.copy(color = AutoGray, fontFamily = FontFamily.Monospace), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        message?.let {
            Text(it, style = AutoLabel.copy(color = AutoAccumHi), modifier = Modifier.padding(20.dp).clickable { vm.clearMessage() })
        }

        // ─── results ────────────────────────────────────────────
        latest?.let { s ->
            Spacer(Modifier.height(28.dp))

            since?.let { c ->
                val net = c.newer.totalBytes - c.older.totalBytes
                val grew = c.dirChanges.firstOrNull { it.newSize > it.oldSize }
                BioSectionHeader("SINCE LAST SCAN", formatRelative(c.older.startedAt))
                Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${if (net >= 0) "+" else "−"}${formatBytes(kotlin.math.abs(net))}", style = AutoMetric.copy(color = if (net > 0) AutoAccumHi else AutoGreenHi))
                    Text("${"%,d".format(c.added.cnt)} new files · ${"%,d".format(c.removed.cnt)} removed", style = AutoData.copy(color = AutoIvory))
                    grew?.let { Text("Biggest growth: ${it.name} (+${formatBytes(it.newSize - it.oldSize)})", style = AutoMicro.copy(color = AutoGray)) }
                }
                Spacer(Modifier.height(12.dp))
            }

            if (analysis.findings.isNotEmpty()) {
                BioSectionHeader("WORTH A LOOK", "Observations, not instructions")
                analysis.findings.take(3).forEach { f ->
                    Column(
                        Modifier.fillMaxWidth().clickable { f.filter?.let { fl -> vm.applyFilter(fl); onShowFiles() } }.padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(f.title, style = AutoLabel.copy(color = AutoAccumHi))
                        Text(f.detail, style = AutoData.copy(color = AutoIvory, fontSize = 14.sp))
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            BioSectionHeader("LAST SCAN", "${formatDate(s.startedAt)} · ${s.mode.lowercase()}")
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${formatBytes(s.totalBytes)} in ${"%,d".format(s.fileCount)} files", style = AutoData.copy(color = AutoPaper))
                val gap = (s.volumeTotal - s.volumeFree) - s.totalBytes
                if (gap > 1_048_576L) Text(
                    "${formatBytes(gap)} of used space isn't visible to a file scan: apps' private data, games' data and the system. See ANALYSIS → APPS for per-app sizes.",
                    style = AutoMicro.copy(color = AutoGray)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BioButton("OPEN MAP", onOpenMap)
                    BioButton("APP SIZES", onOpenApps, color = AutoGray)
                }
            }
        } ?: if (!scanning) BioEmptyState("NOTHING SCANNED YET", "Press SCAN STORAGE. Nothing is ever deleted automatically.") else Unit
    }

    if (showPicker) {
        val folders = remember { vm.topLevelFolders() }
        AlertDialog(
            onDismissRequest = { showPicker = false }, containerColor = AutoSurface,
            title = { Text("CHOOSE FOLDERS", style = AutoLabel.copy(color = AutoGreenHi)) },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(folders) { path ->
                        Row(Modifier.fillMaxWidth().clickable { chosen = if (path in chosen) chosen - path else chosen + path }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(path in chosen, { chosen = if (path in chosen) chosen - path else chosen + path },
                                colors = CheckboxDefaults.colors(checkedColor = AutoGreen, uncheckedColor = AutoGrayDim, checkmarkColor = AutoVoid))
                            Text(path.substringAfterLast('/'), style = AutoFileName)
                        }
                    }
                }
            },
            confirmButton = { BioButton("SCAN", { showPicker = false; vm.startScan(ScanMode.CUSTOM, chosen.toList()) }, enabled = chosen.isNotEmpty()) },
            dismissButton = { BioButton("CANCEL", { showPicker = false }, color = AutoGray) }
        )
    }
}
