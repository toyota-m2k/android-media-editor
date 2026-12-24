package io.github.toyota32k.lib.media.editor.dialog

import io.github.toyota32k.lib.media.editor.dialog.SliderPartitionDialog.SliderPartitionViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SliderPartitionTest {
    private val min = 60 * 1000L
    private fun viewModel(durationMin: Long, spanMs: Long) =
        SliderPartitionViewModel().apply { initWith(SliderPartition(true, durationMin * min, spanMs)) }

    @Test
    fun defaultIsThreeMinutes() {
        val vm = SliderPartitionViewModel().apply { initWith(SliderPartition.create(30 * min)) }
        assertEquals(3, vm.presetSpan.value)
        assertEquals(3 * min, vm.toSliderPartition().span)
    }

    @Test
    fun presetAndCustom() {
        assertEquals(10, viewModel(30, 10 * min).presetSpan.value)
        val vm = viewModel(30, 7 * min)
        assertEquals(SliderPartitionViewModel.CUSTOM, vm.presetSpan.value)
        assertEquals(7f, vm.customSpan.value)
        assertEquals(7 * min, vm.toSliderPartition().span)
    }

    @Test
    fun customIsInRange() {
        assertEquals(1f, viewModel(30, 100L).customSpan.value)
        val vm = viewModel(5, 60 * min)
        assertEquals(vm.maxSpan.toFloat(), vm.customSpan.value)
    }

    @Test
    fun spanIsShorterThanDuration() {
        // 2～3分の動画では、既定の 3 分は選べない
        val vm = SliderPartitionViewModel().apply { initWith(SliderPartition.create(150_000L)) }
        assertEquals(SliderPartitionViewModel.CUSTOM, vm.presetSpan.value)
        assertEquals(2 * min, vm.toSliderPartition().toModel()?.spanLength)
        vm.customSpan.value = 3f
        assertEquals(2 * min, vm.toSliderPartition().toModel()?.spanLength)
        assertEquals(1 * min, viewModel(2, 3 * min).toSliderPartition().toModel()?.spanLength)
        assertEquals(2 * min, viewModel(3, 3 * min).toSliderPartition().toModel()?.spanLength)
    }

    @Test
    fun reset() {
        assertFalse(viewModel(30, 3 * min).apply { reset = true }.toSliderPartition().enabled)
    }
}
