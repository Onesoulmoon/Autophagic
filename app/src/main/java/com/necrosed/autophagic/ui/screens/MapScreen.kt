package com.necrosed.autophagic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.necrosed.autophagic.ui.ColorMode
import com.necrosed.autophagic.ui.MapView
import com.necrosed.autophagic.ui.StorageViewModel
import com.necrosed.autophagic.ui.components.*
import com.necrosed.autophagic.ui.theme.*

// ═══════════════════════════════════════════════════════════════
// MAP — treemap + directory explorer over the active scan
// ═══════════════════════════════════════════════════════════════

@Composable
fun MapScreen(vm: StorageViewModel) {
    val scan by vm.activeScan.collectAsStateWithLifecycle()
    val level by vm.mapLevel.collectAsStateWithLifecycle()
    val crumbs by vm.crumbs.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val colorMode by vm.colorMode.collectAsStateWithLifecycle()
    val view by vm.mapView.collectAsStateWithLifecycle()
    val highlight by vm.highlight.collectAsStateWithLifecycle()
    val explorer by vm.explorer.collectAsStateWithLifecycle()
    val bySize by vm.explorerBySize.collectAsStateWithLifecycle()
    val queue by vm.queue.collectAsStateWithLifecycle()

    if (scan == null) {
        BioEmptyState("NO MAP YET", "Run a scan from the SCAN tab to see where your storage went.")
        return
    }

    Column(Modifier.fillMaxSize()) {
        // breadcrumbs
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("↑", style = AutoData.copy(color = if (crumbs.size > 1) AutoGreenHi else AutoGhost, fontSize = 16.sp),
                modifier = Modifier.clickable(enabled = crumbs.size > 1) { vm.up() }.padding(end = 10.dp))
            crumbs.forEachIndexed { i, c ->
                val last = i == crumbs.lastIndex
                Text(
                    c.displayName(),
                    style = AutoData.copy(color = if (last) AutoPaper else AutoGray, fontSize = 13.sp),
                    modifier = Modifier.clickable(enabled = !last) { vm.openDir(c.nodeId) }
                )
                if (!last) Text("  ›  ", style = AutoData.copy(color = AutoGhost, fontSize = 13.sp))
            }
        }

        // controls
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Chip("MAP", view == MapView.TREEMAP) { vm.setMapView(MapView.TREEMAP) }
            Chip("LIST", view == MapView.LIST) { vm.setMapView(MapView.LIST) }
            Spacer(Modifier.width(6.dp))
            if (view == MapView.TREEMAP) ColorMode.entries.forEach { m -> Chip(m.label, colorMode == m) { vm.setColorMode(m) } }
            else Chip(if (bySize) "BY SIZE" else "BY NAME", true) { vm.toggleExplorerSort() }
        }
        SearchField(highlight, vm::setHighlight, "highlight by name", Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp))

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (view == MapView.TREEMAP) {
                if (level == null || level!!.tiles.isEmpty()) {
                    BioEmptyState("EMPTY", "Nothing with size was found in this folder.")
                } else {
                    TreemapCanvas(
                        level = level, colorMode = colorMode, highlight = highlight, selectedId = selected?.nodeId,
                        onTap = { vm.select(it) }, onOpenDir = { vm.openDir(it.nodeId) }, onLongPress = { vm.select(it) },
                        modifier = Modifier.fillMaxSize().padding(2.dp)
                    )
                }
            } else {
                val state = rememberLazyListState()
                val maxBytes = explorer.maxOfOrNull { it.sizeBytes } ?: 1L
                val nearEnd by remember { derivedStateOf { (state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= explorer.size - 20 } }
                LaunchedEffect(nearEnd, explorer.size) { if (nearEnd) vm.explorerMore() }
                LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
                    items(explorer, key = { it.nodeId }) { n ->
                        NodeRow(n, maxBytes, inQueue = queue.any { it.path == n.path },
                            onClick = { if (n.isDir) vm.openDir(n.nodeId) else vm.select(n) },
                            onToggleQueue = { if (queue.any { it.path == n.path }) vm.queueRemove(n) else vm.queueAdd(n) })
                    }
                    if (explorer.isEmpty()) item { BioEmptyState("EMPTY", "No items here.") }
                }
            }
        }

        level?.let { l ->
            Text(
                "${l.dir.displayName()} · ${formatBytes(l.dir.sizeBytes)} · ${"%,d".format(l.dir.fileCount)} files" +
                    (if (l.foldedCount > 0) " · ${l.foldedCount} small items grouped" else "") +
                    "\ntap = details · double-tap a folder = open · pinch = zoom",
                style = AutoMicro.copy(color = AutoGrayDim), modifier = Modifier.fillMaxWidth().background(AutoVoid).padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }
    }
}
