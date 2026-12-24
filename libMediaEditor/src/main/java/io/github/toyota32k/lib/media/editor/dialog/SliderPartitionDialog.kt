package io.github.toyota32k.lib.media.editor.dialog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.lib.media.editor.R
import io.github.toyota32k.lib.media.editor.compose.LabeledRadioButton
import io.github.toyota32k.lib.media.editor.compose.awaitTaskCatching
import io.github.toyota32k.lib.player.model.RangedPlayModel
import io.github.toyota32k.utils.TimeSpan
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class SliderPartition(
    val enabled: Boolean,
    val duration: Long,
    val span: Long) {
    companion object {
        fun fromModel(model: RangedPlayModel?, duration: Long): SliderPartition {
            return if (model != null) SliderPartition(true, model.duration, model.spanLength) else create(duration)
        }
        fun create(duration: Long): SliderPartition {
            return SliderPartition(true, duration, SliderPartitionDialog.DEFAULT_SPAN_MIN * 60 * 1000L)
        }
    }
    fun toModel(): RangedPlayModel? {
        return if (enabled) RangedPlayModel(duration, span) else null
    }
}

/**
 * スライダーを分割して表示する（一部分だけを拡大して編集する）ときの、分割の長さを選ぶダイアログ
 */
class SliderPartitionDialog(private val viewModel: SliderPartitionViewModel) : UtComposeDialog() {
    class SliderPartitionViewModel : ViewModel() {
        var reset = false
        var naturalDuration: Long = 0L
            private set
        val minSpan = 1 // min
        val maxSpan get() = ((naturalDuration - minSpan) / 60000).toInt().coerceAtLeast(minSpan + 1)

        /** 選択できる長さの上限（分）。動画全体より短くなければならない */
        val spanLimit: Int get() = ((naturalDuration - 1) / 60000).toInt().coerceAtLeast(minSpan)

        /** 3, 5, 10（分）。CUSTOM なら customSpan を使う */
        val presetSpan = MutableStateFlow(DEFAULT_SPAN_MIN)
        val customSpan = MutableStateFlow(1f)

        fun initWith(params: SliderPartition?) {
            if (params == null) return
            naturalDuration = params.duration
            val spanInMin = (params.span / 60000L).toInt()
            if (spanInMin in PRESETS && spanInMin <= spanLimit) {
                presetSpan.value = spanInMin
            } else {
                presetSpan.value = CUSTOM
                customSpan.value = spanInMin.coerceIn(minSpan, spanLimit).toFloat()
            }
        }

        val spanInMin: Long get() = (if (presetSpan.value == CUSTOM) customSpan.value.roundToLong() else presetSpan.value.toLong()).coerceAtMost(spanLimit.toLong())

        fun toSliderPartition(): SliderPartition {
            return SliderPartition(!reset, naturalDuration, spanInMin * 60000L)
        }

        companion object {
            const val CUSTOM = 0
            val PRESETS = listOf(3, 5, 10)
        }
    }

    init {
        draggable = true
        scrollable = true
        heightOption = HeightOption.AUTO_SCROLL
        widthOption = WidthOption.LIMIT(400)
        gravityOption = GravityOption.CENTER
        leftButtonType = ButtonType.CANCEL
        rightButtonType = ButtonType.OK
        optionButtonType = ButtonType.custom("Reset", false)
        title = "Partial Edit -- ${TimeSpan(viewModel.naturalDuration).formatAuto()}"
    }

    override fun onOptionButtonTapped() {
        viewModel.reset = true
        onPositive()
    }

    @Composable
    override fun Content() {
        val preset by viewModel.presetSpan.collectAsState()
        val custom by viewModel.customSpan.collectAsState()
        Column(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.label_part_span))
            Column(Modifier.selectableGroup()) {
                listOf(
                    3 to R.string.span_3_min,
                    5 to R.string.span_5_min,
                    10 to R.string.span_10_min,
                    SliderPartitionViewModel.CUSTOM to R.string.span_custom,
                ).forEach { (value, label) ->
                    LabeledRadioButton(stringResource(label), preset == value, enabled = value <= viewModel.spanLimit) { viewModel.presetSpan.value = value }
                }
            }
            Text(
                if (preset == SliderPartitionViewModel.CUSTOM) "${custom.roundToInt().coerceAtMost(viewModel.spanLimit)} min" else "$preset min",
                modifier = Modifier.align(Alignment.End),
            )
            val min = viewModel.minSpan
            val max = viewModel.maxSpan
            Slider(
                value = custom,
                onValueChange = { viewModel.customSpan.value = it.roundToInt().toFloat() },
                valueRange = min.toFloat()..max.toFloat(),
                // steps は両端を除いた目盛りの数。長い動画では目盛りだらけになるので、値の丸めだけで済ませる
                steps = (max - min - 1).let { if (it <= 60) it else 0 },
            )
        }
    }

    companion object {
        const val MIN_DURATION = 60 * 2 * 1000L     // 2分以上ないとSliderが作れない
        internal const val DEFAULT_SPAN_MIN = 3

        suspend fun show(currentParams: SliderPartition?): SliderPartition? {
            return awaitTaskCatching(SliderPartitionDialog::class.java.name, null) {
                val vm = createViewModel<SliderPartitionViewModel>().apply { initWith(currentParams) }
                if (showDialog(SliderPartitionDialog(vm)).status.ok) vm.toSliderPartition() else null
            }
        }
    }
}
