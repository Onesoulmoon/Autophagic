package com.necrosed.autophagic.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.necrosed.autophagic.data.model.DuplicateGroup
import com.necrosed.autophagic.ui.theme.*

// ─── DUPLICATE GROUP CARD ───────────────────────────────────────

@Composable
fun DuplicateGroupCard(
    group: DuplicateGroup,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val color = if (group.groupType == "EXACT") AutoGreenDim else AutoAccumHi
    val clickModifier: Modifier = if (onClick != null) Modifier.clickable { onClick() } else Modifier
    Box(
        modifier = modifier.fillMaxWidth()
            .background(AutoSurface)
            .border(Dp(0.5f), color.copy(alpha = 0.3f))
            .cellWall(color.copy(alpha = 0.5f))
            .then(clickModifier)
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
                    Text(
                        "${group.memberCount} COPIES",
                        style = AutoMicro.copy(color = AutoGrayDim)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    group.title.ifBlank { group.representativeUri.substringAfterLast('/') },
                    style = AutoFileName,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    formatBytes(group.totalSizeBytes),
                    style = AutoData.copy(color = color, fontSize = 13.sp)
                )
                Text(
                    "−${formatBytes(group.reclaimableBytes)} reclaimable",
                    style = AutoMicro.copy(color = AutoGrayDim)
                )
            }
        }
    }
}

// ─── DATA ROW ───────────────────────────────────────────────────

@Composable
fun AutoDataRow(
    label: String, value: String, modifier: Modifier = Modifier,
    valueColor: Color = AutoPaper
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = AutoLabel, modifier = Modifier.width(120.dp))
        Box(
            modifier = Modifier.weight(1f).padding(horizontal = 4.dp).height(8.dp)
                .drawBehind {
                    var x = 0f; val cy = size.height / 2f
                    while (x < size.width) {
                        drawRect(AutoGhost, Offset(x, cy), Size(2.dp.toPx(), 1.dp.toPx()))
                        x += 5.dp.toPx()
                    }
                }
        )
        Text(value, style = AutoData.copy(color = valueColor, fontSize = 11.sp))
    }
}
