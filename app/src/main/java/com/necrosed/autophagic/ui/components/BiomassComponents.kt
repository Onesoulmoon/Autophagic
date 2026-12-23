package com.necrosed.autophagic.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.necrosed.autophagic.data.model.BiomassFile
import com.necrosed.autophagic.data.model.DigitalBiomass
import com.necrosed.autophagic.data.model.MassClass
import com.necrosed.autophagic.ui.theme.*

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
                Text(
                    formatBytes(biomass.totalBytes),
                    style = AutoData.copy(color = AutoGreen, fontSize = 14.sp)
                )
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

// ─── FILE ROW ───────────────────────────────────────────────────

@Composable
fun BiomassFileRow(
    file: BiomassFile,
    modifier: Modifier = Modifier,
    onStage: (() -> Unit)? = null,
    onUnstage: (() -> Unit)? = null
) {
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
                    Text(
                        "✓", style = AutoMicro.copy(color = AutoCritical),
                        modifier = Modifier.clickable { onUnstage?.invoke() }
                    )
                } else {
                    Text(
                        "◯", style = AutoMicro.copy(color = AutoGrayDim),
                        modifier = Modifier.clickable { onStage?.invoke() }
                    )
                }
            } else {
                Text("KEEP", style = AutoMicro.copy(color = AutoGreenDim, letterSpacing = 1.sp))
            }
        }
    }
}
