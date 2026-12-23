package com.necrosed.autophagic.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import com.necrosed.autophagic.core.FileCategory
import com.necrosed.autophagic.core.Squarify
import com.necrosed.autophagic.core.TItem
import com.necrosed.autophagic.core.TRect
import com.necrosed.autophagic.data.db.entity.FsNodeEntity
import com.necrosed.autophagic.data.repository.MapLevel
import com.necrosed.autophagic.data.repository.MapTile
import com.necrosed.autophagic.ui.ColorMode
import com.necrosed.autophagic.ui.theme.*
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

// ═══════════════════════════════════════════════════════════════
// TREEMAP CANVAS — area == size. Squarified layout, one drawing
// pass, viewport-aware (never more than ~60 outer + ~240 nested
// rectangles regardless of how many files the scan holds).
//
// Gestures: tap = inspect · double-tap folder = zoom in (navigate)
// · long-press = inspect/actions · pinch/drag = visual zoom ·
// double-tap empty space = reset zoom.
// ═══════════════════════════════════════════════════════════════

private class Placed(val tile: MapTile, val r: TRect, val inner: List<Placed>, val hue: Float)

@Composable
fun TreemapCanvas(
    level: MapLevel?,
    colorMode: ColorMode,
    highlight: String,
    selectedId: Long?,
    onTap: (FsNodeEntity) -> Unit,
    onOpenDir: (FsNodeEntity) -> Unit,
    onLongPress: (FsNodeEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current.density
    val data = AutophagicTheme.data
    val measurer = rememberTextMeasurer(cacheSize = 256)
    var size by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(level?.dir?.nodeId) { scale = 1f; pan = Offset.Zero }

    val placed: List<Placed> = remember(level, size, density) {
        if (level == null || size.width == 0 || size.height == 0) emptyList()
        else layoutLevel(level, size.width.toDouble(), size.height.toDouble(), density)
    }
    val maxWeight = remember(level) { (level?.tiles?.maxOfOrNull { it.weight } ?: 1L).coerceAtLeast(1L) }
    val now = remember(level) { System.currentTimeMillis() }
    val q = highlight.trim().lowercase()

    fun hit(p: Offset): Placed? {
        val x = ((p.x - pan.x) / scale).toDouble()
        val y = ((p.y - pan.y) / scale).toDouble()
        for (o in placed) if (o.r.contains(x, y)) {
            return o.inner.firstOrNull { it.r.contains(x, y) } ?: o
        }
        return null
    }

    Box(modifier.fillMaxSize().onSizeChanged { size = it }) {
        Canvas(
            Modifier.fillMaxSize()
                .pointerInput(placed, scale, pan) {
                    detectTapGestures(
                        onTap = { p -> hit(p)?.tile?.node?.let(onTap) },
                        onDoubleTap = { p ->
                            val h = hit(p)
                            val node = h?.tile?.node
                            when {
                                node != null && node.isDir -> onOpenDir(node)
                                h == null -> { scale = 1f; pan = Offset.Zero }
                            }
                        },
                        onLongPress = { p -> hit(p)?.tile?.node?.let(onLongPress) }
                    )
                }
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, dPan, zoom, _ ->
                        val ns = (scale * zoom).coerceIn(1f, 8f)
                        pan = (pan - centroid) * (ns / scale) + centroid + dPan
                        scale = ns
                    }
                }
        ) {
            val gap = 1.5f * density
            withTransform({
                translate(pan.x, pan.y)
                scale(scale, scale, Offset.Zero)
            }) {
                for (o in placed) {
                    val node = o.tile.node
                    val matches = q.isEmpty() || (node?.name?.lowercase()?.contains(q) == true)
                    val alpha = if (matches) 1f else 0.22f
                    val rect = o.r.inset((gap / 2).toDouble())
                    if (rect.w < 1 || rect.h < 1) continue
                    val base = colorFor(o.tile, o.hue, colorMode, data, maxWeight, now)
                    drawRect(base.copy(alpha = alpha), Offset(rect.x.toFloat(), rect.y.toFloat()), Size(rect.w.toFloat(), rect.h.toFloat()))

                    // nested children
                    for (c in o.inner) {
                        val cr = c.r.inset((gap / 2).toDouble())
                        if (cr.w < 1 || cr.h < 1) continue
                        val cc = colorFor(c.tile, o.hue, colorMode, data, maxWeight, now)
                        val cm = q.isEmpty() || c.tile.node?.name?.lowercase()?.contains(q) == true
                        drawRect(cc.copy(alpha = if (cm) 1f else 0.2f), Offset(cr.x.toFloat(), cr.y.toFloat()), Size(cr.w.toFloat(), cr.h.toFloat()))
                        if (selectedId != null && c.tile.id == selectedId) outline(cr, data.tileLabel.copy(alpha = 1f), 2f * density)
                        if (cr.w * scale > 90 * density && cr.h * scale > 36 * density)
                            label(measurer, c.tile.label, c.tile.weight, cr, density, cc)
                    }

                    if (selectedId != null && o.tile.id == selectedId) outline(rect, AutoGreenHi, 2f * density)
                    if (q.isNotEmpty() && matches && node != null) outline(rect, AutoGreenHi, 1.5f * density)

                    // header label for outer tile
                    val bigEnough = rect.w * scale > 70 * density && rect.h * scale > 30 * density
                    if (bigEnough) label(measurer, o.tile.label, o.tile.weight, rect, density, base, header = o.inner.isNotEmpty())
                }
            }
        }
    }
}

// ─── LAYOUT ─────────────────────────────────────────────────────

private fun layoutLevel(level: MapLevel, w: Double, h: Double, density: Float): List<Placed> {
    val items = level.tiles.map { TItem(it.id, it.weight) }
    val byId = level.tiles.associateBy { it.id }
    val outer = Squarify.layout(items, TRect(0.0, 0.0, w, h))
    return outer.mapIndexed { i, t ->
        val tile = byId.getValue(t.id)
        val hue = ((tile.label.hashCode() and 0x7fffffff) % 360).toFloat()
        var inner = emptyList<Placed>()
        val headerH = 20.0 * density
        if (tile.node?.isDir == true && tile.inner.isNotEmpty() && t.rect.w > 80 * density && t.rect.h > 56 * density) {
            val pad = 2.0 * density
            val b = TRect(t.rect.x + pad, t.rect.y + headerH, t.rect.w - 2 * pad, t.rect.h - headerH - pad)
            if (b.w > 24 && b.h > 24) {
                val innerItems = ArrayList<TItem>(tile.inner.map { TItem(it.id, it.weight) })
                val rest = tile.weight - tile.inner.sumOf { it.weight }
                if (rest > 0) innerItems += TItem(Squarify.OTHER_ID, rest)
                val innerById = tile.inner.associateBy { it.id }
                inner = Squarify.layout(innerItems, b).map { it2 ->
                    val mt = innerById[it2.id] ?: MapTile(Squarify.OTHER_ID, null, it2.weight, "")
                    Placed(mt, it2.rect, emptyList(), hue)
                }
            }
        }
        Placed(tile, t.rect, inner, hue)
    }
}

// ─── COLOUR ─────────────────────────────────────────────────────

private fun colorFor(tile: MapTile, hue: Float, mode: ColorMode, data: AutophagicColors, maxWeight: Long, now: Long): Color {
    val n = tile.node ?: return AutoSurfaceMid          // "N more items" / remainder filler
    return when (mode) {
        ColorMode.TYPE -> if (n.isDir) data.folder else data.forCategory(runCatching { FileCategory.valueOf(n.category) }.getOrDefault(FileCategory.OTHER))
        ColorMode.DIRECTORY -> Color.hsv(hue, if (n.isDir) 0.28f else 0.40f, if (n.isDir) 0.38f else 0.62f)
        ColorMode.AGE -> {
            val days = max(0.0, (now - n.modified) / 86_400_000.0)
            val t = (ln(1.0 + days) / ln(1.0 + 1500.0)).coerceIn(0.0, 1.0).toFloat()
            if (t < 0.5f) lerpColor(data.ageRecent, data.ageMid, t * 2) else lerpColor(data.ageMid, data.ageOld, (t - 0.5f) * 2)
        }
        ColorMode.SIZE -> {
            val t = (ln(1.0 + tile.weight) / ln(1.0 + maxWeight)).coerceIn(0.0, 1.0).toFloat()
            lerpColor(data.ageOld, data.ageRecent, t)
        }
    }
}

private fun lerpColor(a: Color, b: Color, t: Float): Color = Color(
    red = a.red + (b.red - a.red) * t, green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t, alpha = 1f
)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.outline(r: TRect, c: Color, width: Float) =
    drawRect(c, Offset(r.x.toFloat(), r.y.toFloat()), Size(r.w.toFloat(), r.h.toFloat()), style = Stroke(width))

private val LabelStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.label(
    measurer: androidx.compose.ui.text.TextMeasurer,
    name: String, bytes: Long, r: TRect, density: Float, bg: Color, header: Boolean = false
) {
    val lum = 0.299f * bg.red + 0.587f * bg.green + 0.114f * bg.blue
    val color = if (lum > 0.5f) Color(0xFF0E0D13) else Color(0xFFE8E6EE)
    val text = if (header || r.h < 44 * density) "$name  ${formatBytes(bytes)}" else "$name\n${formatBytes(bytes)}"
    val maxW = (r.w - 6 * density).toFloat()
    val maxH = (r.h - 4 * density).toFloat()
    if (maxW <= 8f || maxH <= 8f) return
    drawText(
        measurer, text, Offset((r.x + 3 * density).toFloat(), (r.y + 2 * density).toFloat()),
        style = LabelStyle.copy(color = color), overflow = TextOverflow.Ellipsis,
        maxLines = if (header) 1 else 2, size = Size(maxW, min(maxH, 40f * density))
    )
}
