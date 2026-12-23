package com.necrosed.autophagic.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.necrosed.autophagic.core.FileCategory
import com.necrosed.autophagic.data.db.entity.FsNodeEntity
import com.necrosed.autophagic.ui.StorageViewModel
import com.necrosed.autophagic.ui.theme.*

/** The scan root is shown as "Internal storage" instead of the raw folder name ("0"). */
fun FsNodeEntity.displayName(): String = if (parentId == 0L) "Internal storage" else name

// ─── SUB-TABS / CHIPS ───────────────────────────────────────────

@Composable
fun SubTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        labels.forEachIndexed { i, l ->
            val on = i == selected
            Text(
                l, modifier = Modifier.clickable { onSelect(i) }.padding(vertical = 4.dp),
                style = AutoLabel.copy(color = if (on) AutoGreenHi else AutoGrayDim, letterSpacing = 1.sp, fontSize = 13.sp)
            )
        }
    }
    BioDivider(color = AutoLineMid)
}

@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = if (selected) AutoGreenHi else AutoGray
    Box(
        Modifier.border(0.5.dp, c.copy(alpha = if (selected) 0.9f else 0.4f), AutophagicShapes.small)
            .background(if (selected) AutoGreenVeil else Color.Transparent, AutophagicShapes.small)
            .clickable { onClick() }.padding(horizontal = 12.dp, vertical = 7.dp)
    ) { Text(label, style = AutoMicro.copy(color = c, fontSize = 11.sp)) }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    Box(
        modifier.border(0.5.dp, AutoLineActive, AutophagicShapes.small).padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        if (value.isEmpty()) Text(hint, style = AutoData.copy(color = AutoGhost, fontSize = 13.sp))
        BasicTextField(
            value = value, onValueChange = onChange, singleLine = true,
            textStyle = AutoData.copy(color = AutoPaper, fontSize = 13.sp),
            cursorBrush = SolidColor(AutoGreenHi), modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun categoryColor(name: String): Color {
    val d = AutophagicTheme.data
    return d.forCategory(runCatching { FileCategory.valueOf(name) }.getOrDefault(FileCategory.OTHER))
}

// ─── ROWS ───────────────────────────────────────────────────────

@Composable
fun SizeBarRow(
    title: String, subtitle: String?, bytes: Long, fraction: Float, color: Color,
    modifier: Modifier = Modifier, trailing: String? = null
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = AutoFileName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                subtitle?.let { Text(it, style = AutoMicro.copy(color = AutoGray, fontFamily = FontFamily.Monospace), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(formatBytes(bytes), style = AutoData.copy(color = AutoPaper, fontSize = 13.sp))
                trailing?.let { Text(it, style = AutoMicro.copy(color = AutoGrayDim)) }
            }
        }
        Spacer(Modifier.height(3.dp))
        Box(Modifier.fillMaxWidth().height(3.dp).background(AutoLine)) {
            Box(Modifier.fillMaxWidth(fraction.coerceIn(0.003f, 1f)).height(3.dp).background(color))
        }
    }
}

@Composable
fun NodeRow(
    n: FsNodeEntity, maxBytes: Long, inQueue: Boolean,
    onClick: () -> Unit, onToggleQueue: (() -> Unit)?
) {
    Row(Modifier.fillMaxWidth().clickable { onClick() }, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.padding(start = 16.dp).size(8.dp).background(if (n.isDir) AutophagicTheme.data.folder else categoryColor(n.category)))
        SizeBarRow(
            title = n.name, subtitle = n.path.substringBeforeLast('/'), bytes = n.sizeBytes,
            fraction = if (maxBytes > 0) n.sizeBytes.toFloat() / maxBytes else 0f,
            color = if (n.isDir) AutoGrayDim else categoryColor(n.category),
            modifier = Modifier.weight(1f).padding(start = 0.dp),
            trailing = if (n.isDir) "${n.fileCount} files" else formatRelative(n.modified)
        )
        if (onToggleQueue != null && !n.isDir) {
            Checkbox(
                checked = inQueue, onCheckedChange = { onToggleQueue() },
                colors = CheckboxDefaults.colors(checkedColor = AutoGreen, uncheckedColor = AutoGrayDim, checkmarkColor = AutoVoid)
            )
        }
    }
}

// ─── INSPECT SHEET ──────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InspectSheet(vm: StorageViewModel, onEnterDir: (FsNodeEntity) -> Unit) {
    val node by vm.selected.collectAsStateWithLifecycle()
    val n = node ?: return
    val scan by vm.activeScan.collectAsStateWithLifecycle()
    val queue by vm.queue.collectAsStateWithLifecycle()
    val hash by vm.hash.collectAsStateWithLifecycle()
    val hashing by vm.hashing.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val share = scan?.totalBytes?.takeIf { it > 0 }?.let { n.sizeBytes * 100.0 / it }

    ModalBottomSheet(
        onDismissRequest = { vm.select(null) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AutoSurface, shape = AutophagicShapes.large
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(n.name, style = AutoFileName.copy(fontSize = 15.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                if (n.isDir) "FOLDER" else "${n.category} · ${n.ext.uppercase().ifEmpty { "NO EXTENSION" }}",
                style = AutoMicro.copy(color = AutoGreen)
            )
            Spacer(Modifier.height(4.dp))
            Prop("SIZE", formatBytes(n.sizeBytes) + "  (${"%,d".format(n.sizeBytes)} B)")
            if (n.isDir) Prop("CONTAINS", "${n.fileCount} files · ${n.dirCount} folders")
            Prop("MODIFIED", if (n.modified > 0) formatDate(n.modified) + "  ·  " + formatRelative(n.modified) else "UNKNOWN")
            Prop("DIRECTORY", n.path.substringBeforeLast('/'))
            share?.let { Prop("STORAGE SHARE", "${"%.1f".format(it)}% OF SCANNED DATA") }
            Prop("SOURCE", if (n.uri != null) "MEDIASTORE (content URI)" else "FILESYSTEM PATH")
            if (n.isHidden) Prop("HIDDEN", "YES")
            if (n.isUnreadable) Prop("ACCESS", "ANDROID DID NOT ALLOW READING THIS FOLDER")
            hash?.let {
                Prop("MD5", it.md5); Prop("SHA-1", it.sha1); Prop("SHA-256", it.sha256)
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (n.isDir) {
                    BioButton("OPEN FOLDER", { vm.select(null); onEnterDir(n) })
                } else {
                    BioButton("OPEN", { openNode(ctx, n) })
                    BioButton("SHARE", { shareNode(ctx, n) })
                    BioButton(if (hashing) "HASHING..." else "HASH", { vm.computeHash(n) }, enabled = !hashing)
                }
                BioButton("COPY PATH", { copyPath(ctx, n.path) })
                if (!n.isDir) {
                    val queued = queue.any { it.path == n.path }
                    BioButton(
                        if (queued) "REMOVE FROM QUEUE" else "ADD TO REVIEW QUEUE",
                        { if (queued) vm.queueRemove(n) else vm.queueAdd(n) },
                        color = if (queued) AutoGray else AutoAccumHi
                    )
                }
            }
        }
    }
}

@Composable
private fun Prop(k: String, v: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(k, style = AutoMicro.copy(color = AutoGrayDim), modifier = Modifier.width(96.dp))
        Text(v, style = AutoData.copy(color = AutoIvory, fontSize = 13.sp), modifier = Modifier.weight(1f))
    }
}

// ─── REVIEW QUEUE DIALOG ────────────────────────────────────────

@Composable
fun QueueDialog(vm: StorageViewModel, onDismiss: () -> Unit) {
    val queue by vm.queue.collectAsStateWithLifecycle()
    val total = queue.sumOf { it.sizeBytes }
    val toTrash = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && queue.isNotEmpty() && queue.all { it.uri != null }

    AlertDialog(
        onDismissRequest = onDismiss, containerColor = AutoSurface, shape = AutophagicShapes.large,
        title = { Text("REVIEW QUEUE", style = AutoLabel.copy(color = AutoGreenHi, letterSpacing = 2.sp)) },
        text = {
            Column {
                Text("${queue.size} files · ${formatBytes(total)}", style = AutoData.copy(color = AutoPaper, fontSize = 15.sp))
                Text(
                    if (toTrash) "Android will ask you to confirm moving these to the trash. Space is freed when the trash is emptied."
                    else "THESE FILES WILL BE DELETED PERMANENTLY. There is no trash for files outside the media index.",
                    style = AutoMicro.copy(color = if (toTrash) AutoGray else AutoCritHi), modifier = Modifier.padding(vertical = 6.dp)
                )
                LazyColumn(Modifier.heightIn(max = 280.dp)) {
                    items(queue, key = { it.path }) { n ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(n.name, style = AutoFileName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(n.path.substringBeforeLast('/'), style = AutoMicro.copy(color = AutoGray), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(formatBytes(n.sizeBytes), style = AutoData.copy(fontSize = 13.sp), modifier = Modifier.padding(horizontal = 6.dp))
                            Text("✕", style = AutoData.copy(color = AutoCritical), modifier = Modifier.clickable { vm.queueRemove(n) }.padding(6.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            BioButton(if (toTrash) "CONTINUE" else "DELETE PERMANENTLY", { vm.queueExecute(); onDismiss() },
                color = AutoCritHi, enabled = queue.isNotEmpty())
        },
        dismissButton = { BioButton("CLOSE", onDismiss, color = AutoGray) }
    )
}
