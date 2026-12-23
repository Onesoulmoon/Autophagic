package com.necrosed.autophagic.core

import kotlin.math.max
import kotlin.math.min

// ═══════════════════════════════════════════════════════════════
// SQUARIFIED TREEMAP (Bruls, Huizing, van Wijk)
// Pure Kotlin. Area of each rectangle is proportional to weight;
// rectangles are kept as close to square as possible.
// ═══════════════════════════════════════════════════════════════

data class TRect(val x: Double, val y: Double, val w: Double, val h: Double) {
    val right get() = x + w
    val bottom get() = y + h
    val area get() = w * h
    fun contains(px: Double, py: Double) = px >= x && px < right && py >= y && py < bottom
    fun inset(d: Double): TRect {
        val nw = max(0.0, w - 2 * d)
        val nh = max(0.0, h - 2 * d)
        return TRect(x + (w - nw) / 2, y + (h - nh) / 2, nw, nh)
    }
}

data class TItem(val id: Long, val weight: Long)
data class TTile(val id: Long, val rect: TRect, val weight: Long)

object Squarify {

    /**
     * Lays out [items] inside [bounds]. Items with weight <= 0 are dropped.
     * Output order = descending weight. Total tile area == bounds.area.
     */
    fun layout(items: List<TItem>, bounds: TRect): List<TTile> {
        val sorted = items.filter { it.weight > 0 }.sortedByDescending { it.weight }
        if (sorted.isEmpty() || bounds.w <= 0.0 || bounds.h <= 0.0) return emptyList()

        val total = sorted.sumOf { it.weight }.toDouble()
        val scale = bounds.area / total
        val out = ArrayList<TTile>(sorted.size)

        var rect = bounds
        var i = 0
        val row = ArrayList<TItem>()
        var rowArea = 0.0
        var rowMin = Double.MAX_VALUE
        var rowMax = 0.0

        fun worst(sumArea: Double, minA: Double, maxA: Double, side: Double): Double {
            val s2 = sumArea * sumArea
            val side2 = side * side
            return max(side2 * maxA / s2, s2 / (side2 * minA))
        }

        fun flush() {
            if (row.isEmpty()) return
            if (rect.w >= rect.h) {
                // Column on the left edge
                val colW = if (rect.h > 0) rowArea / rect.h else 0.0
                var y = rect.y
                for (it in row) {
                    val a = it.weight * scale
                    val h = if (colW > 0) a / colW else 0.0
                    out += TTile(it.id, TRect(rect.x, y, colW, h), it.weight)
                    y += h
                }
                rect = TRect(rect.x + colW, rect.y, max(0.0, rect.w - colW), rect.h)
            } else {
                // Row along the top edge
                val rowH = if (rect.w > 0) rowArea / rect.w else 0.0
                var x = rect.x
                for (it in row) {
                    val a = it.weight * scale
                    val w = if (rowH > 0) a / rowH else 0.0
                    out += TTile(it.id, TRect(x, rect.y, w, rowH), it.weight)
                    x += w
                }
                rect = TRect(rect.x, rect.y + rowH, rect.w, max(0.0, rect.h - rowH))
            }
            row.clear(); rowArea = 0.0; rowMin = Double.MAX_VALUE; rowMax = 0.0
        }

        while (i < sorted.size) {
            val item = sorted[i]
            val a = item.weight * scale
            val side = min(rect.w, rect.h)
            if (row.isEmpty()) {
                row += item; rowArea = a; rowMin = a; rowMax = a; i++
            } else {
                val current = worst(rowArea, rowMin, rowMax, side)
                val next = worst(rowArea + a, min(rowMin, a), max(rowMax, a), side)
                if (next <= current) {
                    row += item; rowArea += a; rowMin = min(rowMin, a); rowMax = max(rowMax, a); i++
                } else {
                    flush()
                }
            }
        }
        flush()
        return out
    }

    /**
     * Keeps the [maxTiles] heaviest items and folds the rest into one synthetic
     * item with id [OTHER_ID], so a 300 000-file directory never becomes 300 000 tiles.
     * Optionally also folds items below [minShare] of the total (off by default, otherwise a flat distribution collapses to one tile).
     */
    fun foldSmall(
        items: List<TItem>,
        maxTiles: Int = 60,
        minShare: Double = 0.0
    ): Pair<List<TItem>, Int> {
        val sorted = items.filter { it.weight > 0 }.sortedByDescending { it.weight }
        val total = sorted.sumOf { it.weight }.toDouble()
        if (total <= 0.0) return emptyList<TItem>() to 0
        val keep = ArrayList<TItem>()
        var foldedWeight = 0L
        var foldedCount = 0
        for ((idx, it) in sorted.withIndex()) {
            if (idx < maxTiles && it.weight / total >= minShare) keep += it
            else { foldedWeight += it.weight; foldedCount++ }
        }
        if (foldedCount > 0) keep += TItem(OTHER_ID, foldedWeight)
        return keep to foldedCount
    }

    const val OTHER_ID = -1L

    /** Hit test; returns the tile id under (x, y) or null. */
    fun hit(tiles: List<TTile>, x: Double, y: Double): TTile? = tiles.firstOrNull { it.rect.contains(x, y) }
}
