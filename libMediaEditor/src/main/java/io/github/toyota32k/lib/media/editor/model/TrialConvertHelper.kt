package io.github.toyota32k.lib.media.editor.model

import android.content.Context
import android.graphics.Rect
import io.github.toyota32k.compose.dialog.showConfirmMessageBox
import io.github.toyota32k.lib.media.editor.compose.awaitTaskCatching
import io.github.toyota32k.lib.media.editor.dialog.ProgressDialog
import io.github.toyota32k.logger.UtLog
import io.github.toyota32k.media.lib.io.IInputMediaFile
import io.github.toyota32k.media.lib.processor.ConvertOptions
import io.github.toyota32k.media.lib.processor.Processor
import io.github.toyota32k.media.lib.processor.contract.IConvertResult
import io.github.toyota32k.media.lib.report.Report
import io.github.toyota32k.media.lib.strategy.IVideoStrategy
import io.github.toyota32k.media.lib.strategy.PresetAudioStrategies
import io.github.toyota32k.media.lib.strategy.PresetVideoStrategies
import io.github.toyota32k.media.lib.types.RangeMs
import io.github.toyota32k.media.lib.types.Rotation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class TrialConvertHelper(
    val inputFile: IInputMediaFile,
    var keepHdr: Boolean,
    val rotation: Rotation,
    val cropRect: Rect?,
    val trimmingRanges: List<RangeMs>,
    val durationMs:Long,
    var videoStrategy: IVideoStrategy = PresetVideoStrategies.InvalidStrategy,
) {
    val logger = UtLog("CH", AmeGlobal.logger)
    var trimFileName: String = "trim"
//    var optFileName: String = "opt"

    var result: IConvertResult? = null
        private set
    @Suppress("unused")
    val report: Report? get() = result?.report

    /**
     * トリミング実行後の再生時間
     */
    val trimmedDuration:Long
        get() = calcTrimmedDuration(durationMs, trimmingRanges)

    private suspend fun safeConvert(applicationContext: Context, limitDuration:Long, ranges: List<RangeMs>, brightness:Float): File? {
        return awaitTaskCatching("ConvertHelper", null) {
            val trimFile = File(applicationContext.cacheDir ?: throw IllegalStateException("no cacheDir"), trimFileName)
            val processor = Processor()
            val processorOptions = ConvertOptions.Builder()
                .input(inputFile)
                .output(trimFile)
                .audioStrategy(PresetAudioStrategies.AACDefault)
                .videoStrategy(videoStrategy)
                .crop(cropRect)
                .keepHDR(keepHdr)
                .rotate(rotation)
                .brightness(brightness)
                .trimming {
                    addRangesMs(ranges)
                }
                .limitDuration(limitDuration)
                .build()

            val progressSink = ProgressDialog.showProgressDialog("Trial Convert", processor)
            var error: Throwable? = null
            result = withContext(Dispatchers.IO) {
                try {
                    processor.convert(processorOptions, progressSink::onProgress)
                } catch (e: Throwable) {
                    error = e
                    logger.error(e)
                    null
                }
            }

            try {
                if (result?.succeeded == true) {
                    trimFile
                } else {
                    showConfirmMessageBox("Transcode Error", result?.errorMessage ?: result?.exception?.message ?: error?.message ?: "Unknown Error.")
                    trimFile.safeDelete()   // processor が削除しているはずだが念のため
                    null
                }
            } finally {
                progressSink.complete()
            }
        }
    }
    private fun File.safeDelete() {
        try {
            if (exists()) {
                delete()
            }
        } catch (_:Throwable) {}
    }

    suspend fun tryConvert(applicationContext: Context, convertFrom:Long, limitDuration:Long, brightness:Float): File? {
//        assert(videoStrategy != null) { "tryConvert: videoStrategy is null" }
        val ranges = TrialRanges.calc(trimmingRanges, durationMs, convertFrom, limitDuration)
        return safeConvert(applicationContext, limitDuration, ranges, brightness)
    }

    companion object {
        // Trimming後のdurationを計算
        fun calcTrimmedDuration(duration:Long, trimmingRanges: List<RangeMs>):Long {
            return if (trimmingRanges.isEmpty()) duration else trimmingRanges.fold(0L) { acc, range ->
                val end = if (range.endMs==0L) duration else range.endMs
                acc + end - range.startMs
            }
        }
    }
}