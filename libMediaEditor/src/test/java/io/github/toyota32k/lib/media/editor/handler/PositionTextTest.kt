package io.github.toyota32k.lib.media.editor.handler

import org.junit.Assert.assertEquals
import org.junit.Test

class PositionTextTest {
    @Test
    fun positionText() {
        assertEquals("", positionTextForFileName(0))
        assertEquals("0.5", positionTextForFileName(5_000))
        assertEquals("59.59", positionTextForFileName(3_599_999))
        assertEquals("1.0.0", positionTextForFileName(3_600_000))
        assertEquals("2.3.4", positionTextForFileName(((2 * 60 + 3) * 60 + 4) * 1000L))
    }
}
