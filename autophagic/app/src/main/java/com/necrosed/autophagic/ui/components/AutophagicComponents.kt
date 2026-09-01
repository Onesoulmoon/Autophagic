package com.necrosed.autophagic.ui.components

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.necrosed.autophagic.data.model.*
import com.necrosed.autophagic.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

// ═══════════════════════════════════════════════════════════════
// AUTOPHAGIC — COMPONENT LIBRARY
// Aesthetic: Cellular / Microscopic Laboratory
// ═══════════════════════════════════════════════════════════════

// ─── SCANLINES ──────────────────────────────────────────────────

fun Modifier.bioScanlines(alpha: Float = 0.025f): Modifier = this.drawWithContent {
    drawContent()
    var y = 0f
    while (y < size.height) {
        drawRect(Color.Black.copy(alpha = alpha), Offset(0f, y), Size(size.width, 1.dp.toPx()))
        y += 5.dp.toPx()
    }
}

// ─── CELL WALL CORNERS ──────────────────────────────────────────

fun Modifier.cellWall(
    color: Color = AutoLine,
    size: Dp = 7.dp,
    sw: Dp = Dp(0.5f)
): Modifier = this.drawBehind {
    val s = size.toPx(); val p = sw.toPx()
    val w = this.size.width; val h = this.size.height
    listOf(
        Offset(0f, s) to Offset(0f, 0f), Offset(0f, 0f) to Offset(s, 0f),
        Offset(w - s, 0f) to Offset(w, 0f), Offset(w, 0f) to Offset(w, s),
        Offset(0f, h - s) to Offset(0f, h), Offset(0f, h) to Offset(s, h),
        Offset(w - s, h) to Offset(w, h), Offset(w, h - s) to Offset(w, h)
    ).forEach { (a, b) -> drawLine(color, a, b, p) }
}

// ─── DIVIDERS ───────────────────────────────────────────────────

@Composable
fun BioDivider(modifier: Modifier = Modifier, color: Color = AutoLine) {
    Box(modifier = modifier.fillMaxWidth().height(Dp(0.5f)).background(color))
}

@Composable
fun BioDotRule(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().height(8.dp).drawBehind {
        var x = 0f; val cy = size.height / 2f
        while (x < size.width) {
            drawRect(AutoGhost, Offset(x, cy), Size(2.dp.toPx(), 1.dp.toPx()))
            x += 6.dp.toPx()
        }
    })
}

// ─── SECTION HEADER ─────────────────────────────────────────────

@Composable
fun BioSectionHeader(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        BioDivider()
        Spacer(Modifier.height(5.dp))
        Text(title, style = AutoLabel)
        subtitle?.let { Text(it, style = AutoMicro.copy(color = AutoGhost)) }
        Spacer(Modifier.height(5.dp))
    }
}

// ─── MASS CLASS BADGE ───────────────────────────────────────────

@Composable
fun MassClassBadge(massClass: MassClass, modifier: Modifier = Modifier) {
    val color = massColor(massClass.name)
    Text(
        text  = massClass.displayName,
        style = AutoBadge.copy(color = color, letterSpacing = 2.sp),
        modifier = modifier
            .border(Dp(0.5f), color.copy(alpha = 0.5f))
            .padding(horizontal = 5.dp, vertical = 2.dp)
    )
}

// ─── BIOMASS BAR ────────────────────────────────────────────────

@Composable
fun BiomassBar(
    biomass: DigitalBiomass,
    modifier: Modifier = Modifier
) {
    val total = biomass.totalBytes.toFloat().coerceAtLeast(1f)
    Column(modifier = modifier) {
        Text("DIGITAL BIOMASS", style = AutoLabel)
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier.fillMaxWidth().height(8.dp)
                .background(AutoLine)
        ) {
            Row(Modifier.fillMaxSize()) {
                SegmentedBar(biomass.activeBytes,    total, AutoGreenHi)
                SegmentedBar(biomass.stableBytes,    total, AutoBio)
                SegmentedBar(biomass.dormantBytes,   total, AutoAccum)
                SegmentedBar(biomass.redundantBytes, total, AutoRedundant)
                SegmentedBar(biomass.wasteBytes,     total, AutoCritical)
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            listOf(
                "ACT" to AutoGreenHi,
                "STA" to AutoBio,
                "DOR" to AutoAccum,
                "RED" to AutoRedundant,
                "WST" to AutoCritical
            ).forEach { (label, color) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box(Modifier.size(5.dp).background(color))
                    Text(label, style = AutoMicro.copy(color = color, fontSize = 7.sp))
                }
            }
        }
    }
}

@Composable
private fun RowScope.SegmentedBar(bytes: Long, total: Float, color: Color) {
    val fraction = (bytes / total).coerceIn(0f, 1f)
    if (fraction <= 0f) return
    Box(modifier = Modifier.fillMaxHeight().weight(fraction.coerceAtLeast(0.001f)).background(color))
}

// ─── BIOMASS TALLY ──────────────────────────────────────────────

@Composable
fun BiomassTally(biomass: DigitalBiomass, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth()
            .background(AutoSurface)
            .border(Dp(0.5f), AutoLine)
            .cellWall(AutoGreenDim)
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            BioTallyRow("ACTIVE",    biomass.activeCount,    biomass.activeBytes,    AutoGreenHi)
            BioTallyRow("STABLE",    biomass.stableCount,    biomass.stableBytes,    AutoBio)
            BioTallyRow("DORMANT",   biomass.dormantCount,   biomass.dormantBytes,   AutoAccum)
            BioTallyRow("REDUNDANT", biomass.redundantCount, biomass.redundantBytes, AutoRedundant)
            BioTallyRow("WASTE",     biomass.wasteCount,     biomass.wasteBytes,     AutoCritical)
            BioDotRule()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("TOTAL", style = AutoLabel.copy(letterSpacing = 2.sp))
                Text(formatBytes(biomass.totalBytes),
                    style = AutoData.copy(color = AutoGreen, fontSize = 14.sp))
            }
        }
    }
}

@Composable
private fun BioTallyRow(label: String, count: Int, bytes: Long, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.width(3.dp).height(12.dp).background(color.copy(alpha = 0.7f)))
            Text(label, style = AutoLabel.copy(color = color))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("$count", style = AutoMicro.copy(color = AutoGrayDim))
            Text(formatBytes(bytes), style = AutoData.copy(color = color, fontSize = 11.sp))
        }
    }
}

// ─── DUPLICATE GROUP CARD ───────────────────────────────────────

@Composable
fun DuplicateGroupCard(
    group: DuplicateGroup,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val color = if (group.groupType == "EXACT") AutoGreenDim else AutoAccumHi
    Box(
        modifier = modifier.fillMaxWidth()
            .background(AutoSurface)
            .border(Dp(0.5f), color.copy(alpha = 0.3f))
            .cellWall(color.copy(alpha = 0.5f))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(14.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        group.groupType,
                        style = AutoBadge.copy(color = color, letterSpacing = 2.sp),
                        modifier = Modifier
                            .border(Dp(0.5f), color.copy(alpha = 0.4f))
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                    Text("${group.memberCount} COPIES",
                        style = AutoMicro.copy(color = AutoGrayDim))
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    group.representativeUri.substringAfterLast('/'),
                    style = AutoFileName,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(formatBytes(group.totalSizeBytes),
                    style = AutoData.copy(color = color, fontSize = 13.sp))
                Text("−${formatBytes(group.reclaimableBytes)} reclaimable",
                    style = AutoMicro.copy(color = AutoGrayDim))
            }
        }
    }
}

// ─── FILE ROW ───────────────────────────────────────────────────

@Composable
fun BiomassFileRow(
    file: BiomassFile,
    modifier: Modifier = Modifier,
    onStage: (() -> Unit)? = null,
    onUnstage: (() -> Unit)? = null
) {
    val color = massColor(file.massClass.name)
    Row(
        modifier = modifier.fillMaxWidth()
            .background(if (file.stagedForRecycle) AutoCritVeil else AutoSurface)
            .border(Dp(0.5f), if (file.stagedForRecycle) AutoCritical.copy(alpha = 0.3f) else AutoLine)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(file.fileName, style = AutoFileName, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${formatBytes(file.sizeBytes)}  ${formatRelative(file.dateModified)}",
                style = AutoMicro
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MassClassBadge(file.massClass)
            if (!file.isGroupRepresentative) {
                if (file.stagedForRecycle) {
                    Text("✓", style = AutoMicro.copy(color = AutoCritical),
                        modifier = Modifier.clickable { onUnstage?.invoke() })
                } else {
                    Text("◯", style = AutoMicro.copy(color = AutoGrayDim),
                        modifier = Modifier.clickable { onStage?.invoke() })
                }
            } else {
                Text("KEEP", style = AutoMicro.copy(color = AutoGreenDim, letterSpacing = 1.sp))
            }
        }
    }
}

// ─── DATA ROW ───────────────────────────────────────────────────

@Composable
fun AutoDataRow(label: String, value: String, modifier: Modifier = Modifier,
    valueColor: Color = AutoPaper) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = AutoLabel, modifier = Modifier.width(120.dp))
        Box(modifier = Modifier.weight(1f).padding(horizontal = 4.dp).height(8.dp)
            .drawBehind {
                var x = 0f; val cy = size.height / 2f
                while (x < size.width) {
                    drawRect(AutoGhost, Offset(x, cy), Size(2.dp.toPx(), 1.dp.toPx()))
                    x += 5.dp.toPx()
                }
            })
        Text(value, style = AutoData.copy(color = valueColor, fontSize = 11.sp))
    }
}

// ─── ACTION BUTTON ──────────────────────────────────────────────

@Composable
fun BioButton(
    label: String, onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = AutoGreen,
    enabled: Boolean = true
) {
    val c = if (enabled) color else AutoGrayDim
    Box(
        modifier = modifier
            .border(Dp(0.5f), c.copy(alpha = 0.7f))
            .background(c.copy(alpha = 0.06f))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text("[ $label ]", style = AutoLabel.copy(color = c, letterSpacing = 2.sp))
    }
}

// ─── EMPTY STATE ────────────────────────────────────────────────

@Composable
fun BioEmptyState(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("◌", style = AutoWordmark.copy(color = AutoGhost, fontSize = 28.sp),
            textAlign = TextAlign.Center)
        Spacer(Modifier.height(14.dp))
        Text(title, style = AutoLabel.copy(color = AutoGrayDim), textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, style = AutoMicro.copy(color = AutoGhost), textAlign = TextAlign.Center)
    }
}

// ─── LOADING ────────────────────────────────────────────────────

@Composable
fun BioLoading(modifier: Modifier = Modifier) {
    var prog by remember { mutableIntStateOf(0) }
    val msgs = listOf("INITIALIZING ORGANISM...", "INGESTING BIOMASS...",
        "CLASSIFYING MASS...", "COMPUTING HASHES...", "READY.")
    var msgIdx by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (prog < 100) {
            kotlinx.coroutines.delay(25)
            prog = (prog + 3).coerceAtMost(100)
            msgIdx = ((prog / 100f) * (msgs.size - 1)).toInt()
        }
    }
    Column(modifier = modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center) {
        Text("AUTOPHAGIC", style = AutoWordmark)
        Text("DIGITAL METABOLISM ENGINE",
            style = AutoLabel.copy(color = AutoGrayDim, letterSpacing = 4.sp))
        Spacer(Modifier.height(28.dp))
        BioDivider()
        Spacer(Modifier.height(16.dp))
        Text(msgs.getOrElse(msgIdx) { "" }, style = AutoMicro.copy(color = AutoGreenDim))
        Spacer(Modifier.height(8.dp))
        val filled = (prog / 10).coerceIn(0, 10)
        Text("█".repeat(filled) + "░".repeat(10 - filled) + "  $prog%",
            style = AutoData.copy(color = AutoGreen, fontSize = 12.sp))
    }
}

// ─── HELPERS ────────────────────────────────────────────────────

fun formatBytes(bytes: Long): String = when {
    bytes < 1024L          -> "$bytes B"
    bytes < 1_048_576L     -> "${bytes / 1024} KB"
    bytes < 1_073_741_824L -> "${bytes / 1_048_576} MB"
    else                   -> "${"%.1f".format(bytes / 1_073_741_824.0)} GB"
}

private val dtFmt = SimpleDateFormat("dd·MMM·yyyy", Locale.getDefault())
fun formatDate(ms: Long): String = dtFmt.format(Date(ms)).uppercase()
fun formatRelative(ms: Long): String {
    val days = (System.currentTimeMillis() - ms) / 86_400_000L
    return when {
        days < 1   -> "TODAY"
        days < 7   -> "${days}D AGO"
        days < 30  -> "${days / 7}W AGO"
        days < 365 -> "${days / 30}MO AGO"
        else       -> "${days / 365}Y AGO"
    }
}
