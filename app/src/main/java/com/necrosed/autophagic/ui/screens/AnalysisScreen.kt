package com.necrosed.autophagic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.necrosed.autophagic.core.FileCategory
import com.necrosed.autophagic.data.repository.FileFilter
import com.necrosed.autophagic.scanner.AppStorage
import com.necrosed.autophagic.ui.MainViewModel
import com.necrosed.autophagic.ui.StorageViewModel
import com.necrosed.autophagic.ui.components.*
import com.necrosed.autophagic.ui.theme.*

// ═══════════════════════════════════════════════════════════════
// ANALYSIS — five tabs, each one job:
//   OVERVIEW   what is using space
//   FILES      find and filter files
//   APPS       per-app sizes (where games and app data live)
//   FINDINGS   things worth a look
//   DUPLICATES duplicate groups, review queue, age classes
// ═══════════════════════════════════════════════════════════════

val ANALYSIS_TABS = listOf("OVERVIEW", "FILES", "APPS", "FINDINGS", "DUPLICATES")

@Composable
fun AnalysisScreen(
    vm: StorageViewModel, mainVm: MainViewModel, actions: AppActions,
    tab: Int, onTab: (Int) -> Unit, goMap: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        SubTabs(ANALYSIS_TABS, tab, onTab)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                0 -> Overview(vm, actions, goMap) { onTab(1) }
                1 -> FilesTab(vm)
                2 -> AppsTab(vm, actions)
                3 -> FindingsTab(vm) { onTab(1) }
                4 -> DuplicatesTab(mainVm)
            }
        }
    }
}

// ─── OVERVIEW ───────────────────────────────────────────────────

@Composable
private fun Overview(vm: StorageViewModel, actions: AppActions, goMap: () -> Unit, toFiles: () -> Unit) {
    val scan by vm.activeScan.collectAsStateWithLifecycle()
    val a by vm.analysis.collectAsStateWithLifecycle()
    var terminal by remember { mutableStateOf<String?>(null) }
    var exportOpen by remember { mutableStateOf(false) }

    val s = scan
    if (s == null) { BioEmptyState("NO DATA", "Run a scan first."); return }
    val total = a.categories.sumOf { it.bytes }.coerceAtLeast(1L)
    val maxDir = a.largestDirs.maxOfOrNull { it.sizeBytes } ?: 1L
    val maxExt = a.extensions.take(8).maxOfOrNull { it.bytes } ?: 1L

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BioButton(if (exportOpen) "EXPORT ▴" else "EXPORT ▾", { exportOpen = !exportOpen }, color = AutoGray)
                BioButton(if (terminal == null) "TERMINAL VIEW" else "CLOSE", {
                    if (terminal == null) vm.export("TXT") { terminal = it } else terminal = null
                }, color = AutoGreen)
            }
            if (exportOpen) Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("TEXT", false) { vm.export("TXT") { actions.shareText("AUTOPHAGIC report", it) } }
                Chip("CSV", false) { vm.export("CSV") { actions.shareText("AUTOPHAGIC top files", it) } }
                Chip("JSON", false) { vm.export("JSON") { actions.shareText("AUTOPHAGIC report", it) } }
            }
        }
        terminal?.let { t ->
            item {
                Text(t, style = AutoData.copy(color = AutoGreenHi, fontSize = 12.sp, fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth().padding(20.dp).background(AutoSurface).padding(12.dp).horizontalScroll(rememberScrollState()))
            }
        }
        item { BioSectionHeader("BY TYPE", "${"%,d".format(s.fileCount)} files · ${formatBytes(s.totalBytes)}") }
        items(a.categories) { c ->
            SizeBarRow(c.category.lowercase().replaceFirstChar { it.uppercase() }.replace("_data", " / data"), "${"%,d".format(c.cnt)} files", c.bytes, c.bytes.toFloat() / total, categoryColor(c.category),
                Modifier.clickable { vm.applyFilter(FileFilter(category = c.category)); toFiles() }, "${"%.0f".format(c.bytes * 100.0 / total)}%")
        }
        item { BioSectionHeader("BIGGEST FILE FORMATS", "Tap to list them") }
        items(a.extensions.take(8)) { e ->
            SizeBarRow(if (e.ext.isEmpty()) "(no extension)" else ".${e.ext}", "${"%,d".format(e.cnt)} files", e.bytes, e.bytes.toFloat() / maxExt, AutoGreen,
                Modifier.clickable { vm.applyFilter(FileFilter(ext = e.ext)); toFiles() })
        }
        item { BioSectionHeader("BIGGEST FOLDERS", "Tap to open in the map") }
        items(a.largestDirs.take(12), key = { it.nodeId }) { d ->
            SizeBarRow(d.name, d.path.substringBeforeLast('/').removePrefix("/storage/emulated/0").ifEmpty { "/" }, d.sizeBytes, d.sizeBytes.toFloat() / maxDir, AutoGreen,
                Modifier.clickable { vm.openDir(d.nodeId); goMap() }, "${"%,d".format(d.fileCount)} files")
        }
        if (a.issues.isNotEmpty()) {
            item {
                BioSectionHeader("COULD NOT BE READ", "${s.errorCount} places")
                Text("Android does not let any file manager open these. Their size is not in the totals above; per-app sizes are under APPS.",
                    style = AutoMicro.copy(color = AutoGray), modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
            }
            items(a.issues.take(8)) { i ->
                Text(i.path, style = AutoMicro.copy(color = AutoGray, fontFamily = FontFamily.Monospace), modifier = Modifier.padding(horizontal = 20.dp, vertical = 3.dp))
            }
        }
        item { Spacer(Modifier.height(32.dp)) }
    }
}

// ─── FILES ──────────────────────────────────────────────────────

@Composable
private fun FilesTab(vm: StorageViewModel) {
    val f by vm.filter.collectAsStateWithLifecycle()
    val files by vm.filtered.collectAsStateWithLifecycle()
    val (cnt, bytes) = vm.filteredTotals.collectAsStateWithLifecycle().value
    val queue by vm.queue.collectAsStateWithLifecycle()
    var query by remember(f.query) { mutableStateOf(f.query ?: "") }
    var ext by remember(f.ext) { mutableStateOf(f.ext ?: "") }
    var more by remember { mutableStateOf(false) }
    val mb = 1024L * 1024
    val now = remember { System.currentTimeMillis() }
    val day = 86_400_000L

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("ALL", f.category == null) { vm.applyFilter(f.copy(category = null)) }
                FileCategory.entries.filter { it != FileCategory.FOLDER }.forEach { c ->
                    Chip(c.name.lowercase().replaceFirstChar { it.uppercase() }.replace("_data", "/data"), f.category == c.name) { vm.applyFilter(f.copy(category = c.name)) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                SearchField(query, { query = it }, "search by name", Modifier.weight(1f))
                BioButton("GO", { vm.applyFilter(f.copy(query = query.ifBlank { null }, ext = ext.ifBlank { null })) })
                Chip(if (more) "LESS" else "MORE", more) { more = !more }
            }
            if (more) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Bigger than", style = AutoMicro.copy(color = AutoGray))
                    listOf("any" to 0L, "10 MB" to 10 * mb, "100 MB" to 100 * mb, "1 GB" to 1024 * mb).forEach { (l, v) ->
                        Chip(l, f.minSize == v) { vm.applyFilter(f.copy(minSize = v)) }
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Older than", style = AutoMicro.copy(color = AutoGray))
                    listOf("any" to Long.MAX_VALUE, "6 months" to now - 180 * day, "1 year" to now - 365 * day).forEach { (l, v) ->
                        Chip(l, if (v == Long.MAX_VALUE) f.modifiedBefore == Long.MAX_VALUE else f.modifiedBefore != Long.MAX_VALUE && kotlin.math.abs(f.modifiedBefore - v) < 5 * day) {
                            vm.applyFilter(f.copy(modifiedBefore = v))
                        }
                    }
                }
                SearchField(ext, { ext = it.trim().trimStart('.') }, "file extension, e.g. mp4", Modifier.fillMaxWidth())
            }
            Text("${"%,d".format(cnt)} files · ${formatBytes(bytes)}", style = AutoData.copy(color = AutoIvory))
        }
        BioDivider(color = AutoLineMid)
        val max = files.maxOfOrNull { it.sizeBytes } ?: 1L
        LazyColumn(Modifier.weight(1f)) {
            items(files, key = { it.nodeId }) { n ->
                NodeRow(n, max, queue.any { it.path == n.path }, { vm.select(n) },
                    { if (queue.any { it.path == n.path }) vm.queueRemove(n) else vm.queueAdd(n) })
            }
            if (files.size.toLong() < cnt) item { Box(Modifier.fillMaxWidth().padding(20.dp)) { BioButton("SHOW MORE", { vm.moreFiltered() }) } }
            if (files.isEmpty()) item { BioEmptyState("NO MATCHES", "Try a different filter.") }
        }
    }
}

// ─── APPS ───────────────────────────────────────────────────────

@Composable
private fun AppsTab(vm: StorageViewModel, actions: AppActions) {
    val st by vm.apps.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf("ALL") }
    LaunchedEffect(Unit) { vm.refreshApps() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshApps() }   // back from the settings page

    if (!st.hasAccess) {
        Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("WHERE DO MY GAMES AND APPS LIVE?", style = AutoLabel.copy(color = AutoGreenHi))
            Text("A file scan can't see inside apps. Games keep most of their data in private folders that Android blocks for every file manager.",
                style = AutoData.copy(color = AutoIvory))
            Text("Android does know how big each app is. Allow \"Usage access\" for Autophagic and this tab will list every app with its size. It only reads sizes; nothing is changed or removed.",
                style = AutoMicro.copy(color = AutoGray))
            BioButton("ALLOW USAGE ACCESS", { actions.requestUsageAccess() })
        }
        return
    }
    if (st.loading && st.apps.isEmpty()) { BioLoading(Modifier.fillMaxSize()); return }

    val shown = when (filter) {
        "GAMES" -> st.apps.filter { it.isGame }
        "APPS" -> st.apps.filter { !it.isGame && !it.isSystem }
        "SYSTEM" -> st.apps.filter { it.isSystem }
        else -> st.apps
    }
    val max = shown.maxOfOrNull { it.totalBytes } ?: 1L
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(formatBytes(st.apps.sumOf { it.totalBytes }), style = AutoMetric)
                Text("used by ${st.apps.size} apps · games ${formatBytes(st.apps.filter { it.isGame }.sumOf { it.totalBytes })}", style = AutoData.copy(color = AutoGray))
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ALL", "GAMES", "APPS", "SYSTEM").forEach { Chip(it.lowercase().replaceFirstChar { c -> c.uppercase() }, filter == it) { filter = it } }
                }
            }
        }
        items(shown, key = { it.pkg }) { app -> AppRow(app, max) { actions.openAppSettings(app.pkg) } }
        item {
            Text("Size = the app itself + its data (cache included). \"Manage\" opens Android's own App info page, where you can clear cache or storage, or uninstall.",
                style = AutoMicro.copy(color = AutoGray), modifier = Modifier.padding(20.dp))
        }
    }
}

@Composable
private fun AppRow(app: AppStorage, max: Long, onManage: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(app.label, style = AutoFileName, maxLines = 1)
                Text("app ${formatBytes(app.appBytes)} · data ${formatBytes(app.dataBytes - app.cacheBytes)} · cache ${formatBytes(app.cacheBytes)}",
                    style = AutoMicro.copy(color = AutoGray), maxLines = 1)
            }
            Text(formatBytes(app.totalBytes), style = AutoData.copy(color = AutoPaper))
            Spacer(Modifier.width(10.dp))
            Chip("Manage", false, onManage)
        }
        Box(Modifier.fillMaxWidth().height(3.dp).background(AutoLine)) {
            Box(Modifier.fillMaxWidth((app.totalBytes.toFloat() / max).coerceIn(0.004f, 1f)).height(3.dp).background(if (app.isGame) AutophagicTheme.data.video else AutoGreen))
        }
    }
}

// ─── FINDINGS ───────────────────────────────────────────────────

@Composable
private fun FindingsTab(vm: StorageViewModel, toFiles: () -> Unit) {
    val a by vm.analysis.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize()) {
        item { BioSectionHeader("WORTH A LOOK", "Observations, not instructions. Old or large never means safe to delete") }
        items(a.findings, key = { it.title }) { f ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(f.title, style = AutoLabel.copy(color = AutoAccumHi))
                Text(f.detail, style = AutoData.copy(color = AutoIvory))
                f.filter?.let { fl -> BioButton(f.action.uppercase(), { vm.applyFilter(fl); toFiles() }, color = AutoGreen) }
            }
            BioDivider(color = AutoLine)
        }
        if (a.findings.isEmpty()) item { BioEmptyState("NOTHING NOTABLE", "No rule matched this scan.") }
    }
}

// ─── DUPLICATES ─────────────────────────────────────────────────

@Composable
private fun DuplicatesTab(mainVm: MainViewModel) {
    val progress by mainVm.scanProgress.collectAsStateWithLifecycle()
    var view by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Finds files that are byte-for-byte identical (checked with a full SHA-256) and photos that merely look alike. Look-alikes are only suggestions.",
                style = AutoMicro.copy(color = AutoGray))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BioButton(if (progress != null) "ANALYSING…" else "FIND DUPLICATES", { mainVm.runMetabolicCycle() }, enabled = progress == null)
                if (progress != null) BioButton("CANCEL", { mainVm.cancelMetabolicCycle() }, color = AutoCritHi)
            }
            progress?.let { Text(it.message, style = AutoMicro.copy(color = AutoAccumHi)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Groups", view == 0) { view = 0 }
                Chip("Review queue", view == 1) { view = 1 }
                Chip("By age", view == 2) { view = 2 }
            }
        }
        BioDivider(color = AutoLineMid)
        Box(Modifier.weight(1f)) {
            when (view) { 0 -> RedundantScreen(mainVm); 1 -> CycleScreen(mainVm); else -> EcologyScreen(mainVm) }
        }
    }
}
