package com.necrosed.autophagic.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.necrosed.autophagic.data.db.entity.ScanAccess
import com.necrosed.autophagic.data.repository.Comparison
import com.necrosed.autophagic.data.db.dao.SizeChange
import com.necrosed.autophagic.ui.MainViewModel
import com.necrosed.autophagic.ui.StorageViewModel
import com.necrosed.autophagic.ui.components.*
import com.necrosed.autophagic.ui.theme.*

// ═══════════════════════════════════════════════════════════════
// HISTORY — snapshots, real path-based comparison, ledger
// Every number here comes from comparing two stored scans.
// ═══════════════════════════════════════════════════════════════

private val TABS = listOf("SNAPSHOTS", "COMPARE", "LEDGER")

@Composable
fun HistoryScreen(vm: StorageViewModel, mainVm: MainViewModel, goMap: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        SubTabs(TABS, tab) { tab = it }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                0 -> Snapshots(vm, goMap) { tab = 1 }
                1 -> CompareTab(vm)
                2 -> OrganismScreen(mainVm)
            }
        }
    }
}

@Composable
private fun Snapshots(vm: StorageViewModel, goMap: () -> Unit, toCompare: () -> Unit) {
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val active by vm.activeScan.collectAsStateWithLifecycle()
    var picked by remember { mutableStateOf(listOf<Long>()) }

    if (sessions.isEmpty()) { BioEmptyState("NO SNAPSHOTS", "Every completed scan is kept here so you can compare it with a later one."); return }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Select two scans to compare. The last ${com.necrosed.autophagic.data.repository.StorageRepository.KEEP_SCANS} unpinned scans are kept; pin one to keep it. Snapshots store file metadata, which itself uses storage.",
                    style = AutoMicro.copy(color = AutoGray))
                BioButton("COMPARE SELECTED", {
                    val two = sessions.filter { it.id in picked }.sortedBy { it.startedAt }
                    if (two.size == 2) { vm.compare(two[0].id, two[1].id); toCompare() }
                }, enabled = picked.size == 2)
            }
        }
        items(sessions, key = { it.id }) { s ->
            val on = s.id in picked
            Column(Modifier.fillMaxWidth().clickable {
                picked = if (on) picked - s.id else (picked + s.id).takeLast(2)
            }.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (on) "☑" else "☐", style = AutoData.copy(color = AutoGreen, fontSize = 14.sp))
                    Text(formatDate(s.startedAt), style = AutoLabel.copy(color = AutoPaper))
                    Text(if (s.pinned) "PINNED" else "", style = AutoMicro.copy(color = AutoAccumHi))
                    if (active?.id == s.id) Text("VIEWING", style = AutoMicro.copy(color = AutoGreenHi))
                }
                Text("${s.mode} · ${if (s.access == ScanAccess.FULL) "FILESYSTEM" else "MEDIA INDEX"} · ${formatBytes(s.totalBytes)} · ${"%,d".format(s.fileCount)} files · ${s.errorCount} errors",
                    style = AutoMicro.copy(color = AutoGray))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BioButton("VIEW MAP", { vm.viewSnapshot(s); goMap() }, color = AutoGray)
                    BioButton(if (s.pinned) "UNPIN" else "PIN", { vm.setPinned(s.id, !s.pinned) }, color = AutoGray)
                    BioButton("DELETE", { vm.deleteSnapshot(s.id); picked = picked - s.id }, color = AutoCritHi)
                }
            }
            BioDivider(color = AutoLine)
        }
    }
}

@Composable
private fun CompareTab(vm: StorageViewModel) {
    val c by vm.comparison.collectAsStateWithLifecycle()
    val busy by vm.comparing.collectAsStateWithLifecycle()
    when {
        busy -> BioLoading(Modifier.fillMaxSize())
        c == null -> BioEmptyState("NO COMPARISON", "Pick two snapshots in SNAPSHOTS.")
        else -> ComparisonView(c!!)
    }
}

@Composable
private fun ComparisonView(c: Comparison) {
    val net = c.newer.totalBytes - c.older.totalBytes
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("STORAGE COMPARISON", style = AutoLabel.copy(color = AutoGreenHi))
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Column { Text(formatBytes(c.older.totalBytes), style = AutoMetric); Text("PREVIOUS · ${formatDate(c.older.startedAt)}", style = AutoMicro.copy(color = AutoGrayDim)) }
                    Column { Text(formatBytes(c.newer.totalBytes), style = AutoMetric); Text("CURRENT · ${formatDate(c.newer.startedAt)}", style = AutoMicro.copy(color = AutoGrayDim)) }
                }
                Text("NET ${if (net >= 0) "+" else "−"}${formatBytes(kotlin.math.abs(net))}", style = AutoData.copy(color = if (net > 0) AutoAccumHi else AutoGreenHi, fontSize = 16.sp))
                if (!c.comparable) Text(
                    "These scans used different access levels (filesystem vs media index), so they saw different sets of files. Differences below may reflect that, not real changes.",
                    style = AutoMicro.copy(color = AutoCritHi)
                )
                Text("NEW FILES  ${"%,d".format(c.added.cnt)}  (+${formatBytes(c.added.bytes)})", style = AutoData.copy(color = AutoIvory, fontSize = 13.sp))
                Text("DELETED    ${"%,d".format(c.removed.cnt)}  (−${formatBytes(c.removed.bytes)})", style = AutoData.copy(color = AutoIvory, fontSize = 13.sp))
                Text("CHANGED SIZE ${"%,d".format(c.resized.cnt)}  (${if (c.resized.bytes >= 0) "+" else "−"}${formatBytes(kotlin.math.abs(c.resized.bytes))})", style = AutoData.copy(color = AutoIvory, fontSize = 13.sp))
            }
        }
        item { BioSectionHeader("FOLDERS THAT CHANGED MOST", "Recursive size, then vs now") }
        items(c.dirChanges, key = { "d:" + it.path }) { ChangeRow(it) }
        item { BioSectionHeader("LARGEST NEW FILES") }
        items(c.addedFiles.take(50), key = { "a:" + it.path }) { SizeBarRow(it.name, it.path.substringBeforeLast('/'), it.sizeBytes, 1f, AutoGreen) }
        item { BioSectionHeader("FILES THAT GREW OR SHRANK") }
        items(c.resizedFiles.take(50), key = { "r:" + it.path }) { ChangeRow(it) }
        item { BioSectionHeader("LARGEST REMOVED FILES") }
        items(c.removedFiles.take(50), key = { "x:" + it.path }) { SizeBarRow(it.name, it.path.substringBeforeLast('/'), it.sizeBytes, 1f, AutoCritical) }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun ChangeRow(ch: SizeChange) {
    val d = ch.newSize - ch.oldSize
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text(ch.name, style = AutoFileName, maxLines = 1)
        Text(ch.path.substringBeforeLast('/'), style = AutoMicro.copy(color = AutoGray), maxLines = 1)
        Text("${formatBytes(ch.oldSize)} → ${formatBytes(ch.newSize)}   ${if (d >= 0) "+" else "−"}${formatBytes(kotlin.math.abs(d))}",
            style = AutoData.copy(color = if (d > 0) AutoAccumHi else AutoGreenHi, fontSize = 13.sp))
    }
}
