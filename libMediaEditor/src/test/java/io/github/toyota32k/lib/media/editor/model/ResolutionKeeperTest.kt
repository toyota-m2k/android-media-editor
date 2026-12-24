package io.github.toyota32k.lib.media.editor.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResolutionKeeperTest {
    private val a = Any()
    private val b = Any()

    @Test
    fun requestedValueIsKeptUntilLoaded() {
        val keeper = ResolutionKeeper()
        keeper.request(a, 640)
        // 読み込む前に保存しても、指定した値が失われない
        assertEquals(640, keeper.get(a, 0))
        assertFalse(keeper.isLoaded(a))
        assertEquals(640, keeper.onLoaded(a))
        assertTrue(keeper.isLoaded(a))
        assertEquals(480, keeper.get(a, 480))
    }

    @Test
    fun reloadKeepsResolution() {
        val keeper = ResolutionKeeper()
        keeper.onLoaded(a)
        keeper.onUnloading(480)
        assertEquals(480, keeper.get(a, 0))
        keeper.onUnloading(0) // 続けて取り除かれても上書きしない
        assertEquals(480, keeper.onLoaded(a))
    }

    @Test
    fun resolutionIsNotCarriedToAnotherPhoto() {
        val keeper = ResolutionKeeper()
        keeper.onLoaded(a)
        assertEquals(0, keeper.get(b, 480))
        keeper.request(b, 0)
        keeper.onUnloading(480) // a の画像が取り除かれた
        assertEquals(0, keeper.get(b, 480))
        assertEquals(0, keeper.onLoaded(b))

        keeper.onUnloading(320)
        assertEquals(0, keeper.onLoaded(a))
    }
}
