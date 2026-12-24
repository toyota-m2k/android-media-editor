package io.github.toyota32k.lib.media.editor.dialog

import android.app.Application
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.lib.media.editor.R
import io.github.toyota32k.lib.media.editor.compose.LabeledRadioButton
import io.github.toyota32k.lib.media.editor.compose.awaitTaskCatching
import io.github.toyota32k.lib.media.editor.model.TrialConvertHelper
import io.github.toyota32k.lib.player.common.formatSize
import io.github.toyota32k.media.lib.strategy.IVideoStrategy
import io.github.toyota32k.media.lib.strategy.PresetAudioStrategies
import io.github.toyota32k.media.lib.strategy.PresetVideoStrategies
import io.github.toyota32k.media.lib.strategy.PresetVideoStrategies.isValid
import io.github.toyota32k.utils.TimeSpan
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds

/**
 * 動画の保存時に、画質・明るさ・HDR を選ぶダイアログ
 */
class SelectQualityDialog(private val viewModel: QualityViewModel) : UtComposeDialog() {
    enum class VideoQuality(@param:StringRes val strId:Int, val strategy: IVideoStrategy) {
        Highest(R.string.highest_quality, PresetVideoStrategies.InvalidStrategy),
        High(R.string.high_quality, PresetVideoStrategies.HEVC1080LowProfile),
        Middle(R.string.middle_quality, PresetVideoStrategies.HEVC720Profile),
        Low(R.string.low_quality, PresetVideoStrategies.HEVC720LowProfile);

        fun estimateSize(duration:Long):Long? {
            return if (strategy.isValid) (strategy.bitRate.max + PresetAudioStrategies.AACDefault.bitRatePerChannel.max) * duration / 8000 else null // bytes
        }
    }

    class QualityViewModel(application: Application) : AndroidViewModel(application) {
        private class TrialCache {
            private data class TrialType(val quality: VideoQuality, val keepHdr:Boolean, val brightnessIndex:Int) {
                companion object {
                    fun typeOf(vq: VideoQuality, keepHdr:Boolean, brightnessIndex:Int):TrialType {
                        return TrialType(vq, keepHdr, brightnessIndex)
                    }
                }
            }
            private val map = mutableMapOf<TrialType, File>()

            fun fileNameOf(vq: VideoQuality, keepHdr:Boolean, brightnessIndex: Int):String {
                return "${vq.name}_${if(keepHdr) "1" else "0"}_${brightnessIndex}"
            }

            fun get(vq: VideoQuality, keepHdr:Boolean, brightnessIndex: Int):File? {
                val type = TrialType.typeOf(vq, keepHdr, brightnessIndex)
                val cached = map[type]
                if (cached!=null && !cached.exists()) {
                    map.remove(type)
                    return null
                }
                return cached
            }

            private fun File.safeDelete() {
                try {
                    if (exists()) {
                        delete()
                    }
                } catch (_:Throwable) {}
            }

            fun put(vq: VideoQuality, keepHdr:Boolean, brightnessIndex:Int, file:File) {
                val type = TrialType.typeOf(vq, keepHdr, brightnessIndex)
                val old = map[type]
                if (old!=null && old!=file) {
                    old.safeDelete()
                }
                map[type] = file
            }
            fun clear() {
                map.values.forEach {
                    it.safeDelete()
                }
                map.clear()
            }
        }

        lateinit var trialConvertHelper: TrialConvertHelper private set
        lateinit var durationText:String private set

        var convertFrom:Long = 0L
        val quality = MutableStateFlow(VideoQuality.High)
        val sourceHdr = MutableStateFlow(false)
        val keepHdr = MutableStateFlow(true)
        val brightnessIndex = MutableStateFlow(0f)
        private val trialCache = TrialCache()

        val brightness:Float get() {
            val index = brightnessIndex.value.roundToInt()
            return if (index == 0) 1f
            else 10f.pow(index.toFloat()*3f/100f)
        }
        val estimatedSizes = mapOf(
            VideoQuality.Highest to MutableStateFlow(0L),
            VideoQuality.High to MutableStateFlow(0L),
            VideoQuality.Middle to MutableStateFlow(0L),
            VideoQuality.Low to MutableStateFlow(0L),
        )

        fun setConvertHelper(helper:TrialConvertHelper) {
            trialConvertHelper = helper
            val trimmedDuration = trialConvertHelper.trimmedDuration
            estimatedSizes.forEach { (quality, flow) ->
                flow.value = quality.estimateSize(trimmedDuration) ?: (trialConvertHelper.inputFile.getLength() * trialConvertHelper.trimmedDuration / trialConvertHelper.durationMs)
            }
            durationText = TimeSpan(trimmedDuration).formatAuto()
        }

        override fun onCleared() {
            trialCache.clear()
            super.onCleared()
        }

        /**
         * 変換を試みる。
         * 変換に成功したら変換後のファイルを返す。
         * 変換に失敗したらnullを返す。
         */
        private suspend fun tryConvert(brightness:Float, brightnessIndex: Int):File? {
            val cached = trialCache.get(quality.value, keepHdr.value, brightnessIndex)
            if (cached!=null) {
                return cached
            }
            trialConvertHelper.trimFileName = trialCache.fileNameOf(quality.value, keepHdr.value, brightnessIndex)
            trialConvertHelper.keepHdr = keepHdr.value && sourceHdr.value
            trialConvertHelper.videoStrategy = quality.value.strategy
            return trialConvertHelper.tryConvert(getApplication(), convertFrom, 10.seconds.inWholeMilliseconds, brightness)?.apply {
                trialCache.put(quality.value, keepHdr.value, brightnessIndex, this)
                val report = trialConvertHelper.report
                if (trialConvertHelper.result?.succeeded==true && report!=null) {
                    var bitRate = report.output.videoSummary?.bitRate
                    if (bitRate!=null && bitRate > 0) {
                        val audioBitRate = report.output.audioSummary?.bitRate
                        if (audioBitRate != null && audioBitRate > 0) {
                            bitRate += audioBitRate
                        }
                        estimatedSizes[quality.value]?.value = bitRate * trialConvertHelper.trimmedDuration / 8000
                    }
                }
            }
        }

        /**
         * 現在の設定で、先頭（または現在位置から）10秒だけ変換し、結果をプレビューする
         */
        fun tryConvertAndPreview() {
            if (!quality.value.strategy.isValid) return
            UtComposeTask.launch("testCommand") {
                val workFile = tryConvert(brightness, brightnessIndex.value.roundToInt())
                if (workFile != null) {
                    VideoPreviewDialog.show(workFile.toUri().toString(), "preview")
                }
            }
        }
    }

    init {
        cancellable = false
        leftButtonType = ButtonType.CANCEL
        rightButtonType = ButtonType.DONE
        optionButtonType = ButtonType.custom("Try", true)
        optionButtonWithAccent = true
        gravityOption = GravityOption.CENTER
        widthOption = WidthOption.LIMIT(400)
        heightOption = HeightOption.AUTO_SCROLL
        title = viewModel.getApplication<Application>().getString(R.string.video_quality)
    }

    override fun onOptionButtonTapped() {
        viewModel.tryConvertAndPreview()
    }

    @Composable
    override fun Content() {
        val quality by viewModel.quality.collectAsState()
        val brightnessIndex by viewModel.brightnessIndex.collectAsState()
        val sourceHdr by viewModel.sourceHdr.collectAsState()
        val keepHdr by viewModel.keepHdr.collectAsState()
        SideEffect { optionButtonEnabled = quality.strategy.isValid }

        Column(Modifier.fillMaxWidth()) {
            Column(Modifier.selectableGroup()) {
                VideoQuality.entries.forEach { q ->
                    val size by viewModel.estimatedSizes.getValue(q).collectAsState()
                    LabeledRadioButton(
                        "${stringResource(q.strId)}   ca ${formatSize(size)}",
                        selected = quality == q,
                        modifier = Modifier.fillMaxWidth(),
                        // 明るさの変更や切り抜きには再エンコードが必要
                        enabled = q != VideoQuality.Highest || (brightnessIndex == 0f && viewModel.trialConvertHelper.cropRect == null),
                    ) { viewModel.quality.value = q }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.brightness))
                Slider(
                    value = brightnessIndex,
                    // + 0f は -0.0 を 0.0 にするため
                    onValueChange = { viewModel.brightnessIndex.value = it.roundToInt().toFloat() + 0f },
                    valueRange = -5f..5f,
                    steps = 9,
                    modifier = Modifier.weight(1f).padding(start = 30.dp),
                )
            }
            if (sourceHdr) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .toggleable(keepHdr, role = Role.Switch) { viewModel.keepHdr.value = it },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.keep_hdr), Modifier.weight(1f))
                    Switch(checked = keepHdr, onCheckedChange = null)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text(stringResource(R.string.duration_label))
                Text(viewModel.durationText, Modifier.weight(1f).padding(start = 16.dp), textAlign = TextAlign.End)
            }
        }
    }

    companion object {
        data class Result(val quality: VideoQuality, val keepHdr: Boolean, val brightness:Float)
        suspend fun show(hdr:Boolean, helper:TrialConvertHelper, pos:Long):Result? {
            return awaitTaskCatching(SelectQualityDialog::class.java.name, null) {
                val vm = createViewModel<QualityViewModel>().apply {
                    setConvertHelper(helper)
                    sourceHdr.value = hdr
                    convertFrom = pos
                }
                if(showDialog(SelectQualityDialog(vm)).status.positive) {
                    Result(vm.quality.value, vm.keepHdr.value, vm.brightness)
                } else null
            }
        }
    }
}
