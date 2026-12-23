package com.necrosed.autophagic.core

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class TreemapTest {

    @Test fun layoutIsAreaProportionalInBoundsAndNonOverlapping() {
        val rnd = Random(42)
        repeat(100) {
            val n = rnd.nextInt(1, 80)
            val items = (1..n).map { TItem(it.toLong(), (rnd.nextDouble(1.0, 1e9) * rnd.nextDouble()).toLong() + 1) }
            val b = TRect(0.0, 0.0, rnd.nextDouble(100.0, 1200.0), rnd.nextDouble(100.0, 2400.0))
            val tiles = Squarify.layout(items, b)
            assertEquals(items.size, tiles.size)
            assertEquals(b.area, tiles.sumOf { it.rect.area }, b.area * 1e-6)
            val total = items.sumOf { it.weight }.toDouble()
            for (t in tiles) {
                val expected = t.weight / total * b.area
                assertEquals(expected, t.rect.area, expected * 1e-6 + 1e-6)
                assertTrue(t.rect.x >= -1e-6 && t.rect.y >= -1e-6 && t.rect.right <= b.right + 1e-6 && t.rect.bottom <= b.bottom + 1e-6)
            }
            for (i in tiles.indices) for (j in i + 1 until tiles.size) {
                val a = tiles[i].rect; val c = tiles[j].rect
                val ox = minOf(a.right, c.right) - maxOf(a.x, c.x)
                val oy = minOf(a.bottom, c.bottom) - maxOf(a.y, c.y)
                assertFalse("overlap", ox > 1e-6 && oy > 1e-6)
            }
        }
    }

    @Test fun foldKeepsTotalWeightAndBoundsTileCount() {
        val big = (1..5000).map { TItem(it.toLong(), (5000 - it + 1).toLong()) }
        val (kept, folded) = Squarify.foldSmall(big, maxTiles = 60)
        assertTrue(kept.size <= 61)
        assertEquals(4940, folded)
        assertEquals(big.sumOf { it.weight }, kept.sumOf { it.weight })
    }

    @Test fun degenerateInputs() {
        assertTrue(Squarify.layout(emptyList(), TRect(0.0, 0.0, 10.0, 10.0)).isEmpty())
        assertTrue(Squarify.layout(listOf(TItem(1, 5)), TRect(0.0, 0.0, 0.0, 10.0)).isEmpty())
        assertTrue(Squarify.layout(listOf(TItem(1, 0)), TRect(0.0, 0.0, 10.0, 10.0)).isEmpty())
    }

    @Test fun categories() {
        assertEquals(FileCategory.VIDEO, Categories.of("mkv"))
        assertEquals(FileCategory.IMAGE, Categories.of("", "image/png"))
        assertEquals("gz", Categories.extensionOf("a.tar.GZ"))
        assertEquals("", Categories.extensionOf(".hidden"))
        assertTrue(Categories.looksLikeCacheOrTemp("/x/cache/y", "a.bin"))
        assertFalse(Categories.looksLikeCacheOrTemp("/DCIM/", "a.jpg"))
    }
}
