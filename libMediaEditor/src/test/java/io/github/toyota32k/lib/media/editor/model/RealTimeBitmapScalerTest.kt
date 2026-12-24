package io.github.toyota32k.lib.media.editor.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RealTimeBitmapScalerTest {
    @Test
    fun stepDown() {
        assertEquals(792f, RealTimeBitmapScaler.stepDown(800f))
        assertEquals(800f, RealTimeBitmapScaler.stepDown(801f))
        assertEquals(800f, RealTimeBitmapScaler.stepDown(807f))
        assertEquals(100f, RealTimeBitmapScaler.stepDown(104f))
        assertEquals(100f, RealTimeBitmapScaler.stepDown(100f))
    }

    @Test
    fun stepUp() {
        assertEquals(808f, RealTimeBitmapScaler.stepUp(800f, 1000f))
        assertEquals(808f, RealTimeBitmapScaler.stepUp(807f, 1000f))
        assertEquals(1001f, RealTimeBitmapScaler.stepUp(1000f, 1001f))
    }

    @Test
    fun presets() {
        assertTrue(RealTimeBitmapScaler.isPresetAvailable(720, 720f))
        assertFalse(RealTimeBitmapScaler.isPresetAvailable(1280, 1279f))
        assertFalse(RealTimeBitmapScaler.isPresetAvailable(100, 200f))
    }
}
