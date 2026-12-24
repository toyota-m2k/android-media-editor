package io.github.toyota32k.lib.media.editor.handler.split

import io.github.toyota32k.media.lib.processor.Processor
import io.github.toyota32k.media.lib.types.RangeMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitTest {
    private val left = RangeMs(0, 40_000)
    private val right = RangeMs(40_000, 100_000)
    private fun split(vararg trimming: RangeMs) = splitRangesAt(40_000, 100_000, trimming.toList())

    @Test
    fun bothSides() {
        assertEquals(listOf(left, right), split())
        assertEquals(listOf(left, right), split(RangeMs(0, 0)))
        assertEquals(listOf(left, right), split(RangeMs(10_000, 20_000), RangeMs(90_000, 100_000)))
    }

    @Test
    fun emptySideIsSkipped() {
        assertEquals(listOf(right), split(RangeMs(40_000, 100_000)))
        assertEquals(listOf(left), split(RangeMs(0, 40_000)))
    }

    @Test
    fun errorIsKeptAfterFinalize() {
        val result = GenericSplitHandler.MultiResult()
            .add(Processor.ConvertResult.succeeded(null, null, null, null))
            .error(null, IllegalStateException("broken"), "broken")
        result.finalize()
        assertFalse(result.succeeded)
        assertFalse(result.cancelled)
        assertTrue(result.hasError)
        assertEquals("broken", result.errorMessage)
        assertEquals(1, result.results.count { it.succeeded })
    }

    @Test
    fun cancelledResult() {
        val result = GenericSplitHandler.MultiResult().cancel(null)
        result.finalize()
        assertTrue(result.cancelled)
        assertFalse(result.hasError)
    }
}
