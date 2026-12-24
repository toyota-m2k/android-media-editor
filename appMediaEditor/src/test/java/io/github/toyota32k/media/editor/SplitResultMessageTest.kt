package io.github.toyota32k.media.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SplitResultMessageTest {
    private fun of(saved: Int, total: Int, cancelled: Boolean = false, error: String? = null) =
        SplitResultMessage.of(saved, total, cancelled, error)

    @Test
    fun completed() {
        assertEquals(SplitResultMessage("Completed", "2 files saved."), of(2, 2))
        assertEquals(SplitResultMessage("Completed", "1 file saved."), of(1, 1))
    }

    @Test
    fun failed() {
        assertEquals(SplitResultMessage("Split Error", "broken\n2 of 3 files saved."), of(2, 3, error = "broken"))
        assertEquals(SplitResultMessage("Split Error", "broken"), of(0, 2, error = "broken"))
        assertEquals(SplitResultMessage("Split Error", "Unknown Error"), of(0, 2))
    }

    @Test
    fun cancelled() {
        assertNull(of(0, 2, cancelled = true))
        assertEquals(SplitResultMessage("Cancelled", "1 of 2 files saved."), of(1, 2, cancelled = true))
    }
}
