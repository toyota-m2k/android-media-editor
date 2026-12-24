package io.github.toyota32k.lib.media.editor.model

import io.github.toyota32k.media.lib.types.RangeMs
import org.junit.Assert.assertEquals
import org.junit.Test

class TrialRangesTest {
    private val duration = 100_000L
    private val limit = 10_000L
    private fun calc(from: Long, vararg ranges: RangeMs) = TrialRanges.calc(ranges.toList(), duration, from, limit)

    @Test
    fun fromPosition() {
        assertEquals(listOf(RangeMs(50_000, 100_000)), calc(50_000, RangeMs(0, 0)))
        assertEquals(
            listOf(RangeMs(15_000, 20_000), RangeMs(40_000, 90_000)),
            calc(15_000, RangeMs(0, 20_000), RangeMs(40_000, 90_000)))
    }

    @Test
    fun noTrimmingMeansWhole() {
        assertEquals(listOf(RangeMs(50_000, 100_000)), calc(50_000))
        assertEquals(listOf(RangeMs(90_000, 100_000)), calc(99_000))
    }

    @Test
    fun nearTheEndTakesLastPart() {
        assertEquals(listOf(RangeMs(90_000, 100_000)), calc(95_000, RangeMs(0, 100_000)))
        assertEquals(listOf(RangeMs(90_000, 100_000)), calc(90_000, RangeMs(0, 100_000)))
        // 後ろの 4 秒と、その前の範囲の終わりの 6 秒
        assertEquals(
            listOf(RangeMs(44_000, 50_000), RangeMs(80_000, 84_000)),
            calc(82_000, RangeMs(0, 50_000), RangeMs(80_000, 84_000)))
        // 有効範囲より後ろ
        assertEquals(listOf(RangeMs(40_000, 50_000)), calc(95_000, RangeMs(0, 50_000)))
    }

    @Test
    fun tinyFragmentIsDropped() {
        assertEquals(listOf(RangeMs(80_000, 89_500)), calc(85_000, RangeMs(0, 50_000), RangeMs(80_000, 89_500)))
    }

    @Test
    fun shortVideoIgnoresPosition() {
        assertEquals(listOf(RangeMs(0, 4_000), RangeMs(10_000, 14_000)), calc(13_000, RangeMs(0, 4_000), RangeMs(10_000, 14_000)))
    }
}
