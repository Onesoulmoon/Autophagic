package com.necrosed.autophagic.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.necrosed.autophagic.ui.theme.*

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
        subtitle?.let { Text(it, style = AutoMicro.copy(color = AutoGray)) }
        Spacer(Modifier.height(5.dp))
    }
}
