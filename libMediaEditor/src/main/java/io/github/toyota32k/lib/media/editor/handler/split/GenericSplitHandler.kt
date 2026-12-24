package io.github.toyota32k.lib.media.editor.handler.split

import android.content.Context
import io.github.toyota32k.lib.media.editor.handler.save.AbstractProgressSaveFileTask
import io.github.toyota32k.lib.media.editor.handler.save.IProgressSink
import io.github.toyota32k.lib.media.editor.handler.save.IProgressSinkProvider
import io.github.toyota32k.lib.media.editor.handler.save.ISaveFileTask
import io.github.toyota32k.lib.media.editor.handler.save.ISourceToInputMediaFile
import io.github.toyota32k.lib.media.editor.handler.save.SaveTaskListenerImpl
import io.github.toyota32k.lib.media.editor.model.AmeGlobal
import io.github.toyota32k.lib.media.editor.model.IMultiOutputFileSelector
import io.github.toyota32k.lib.media.editor.model.IMultiSplitResult
import io.github.toyota32k.lib.media.editor.model.ISourceInfo
import io.github.toyota32k.lib.media.editor.model.ISplitHandler
import io.github.toyota32k.lib.media.editor.model.IVideoSourceInfo
import io.github.toyota32k.lib.media.editor.model.MediaEditorModel.VideoSourceInfoImpl.Companion.toRangeMsList
import io.github.toyota32k.lib.player.common.formatTimeMs
import io.github.toyota32k.media.lib.io.IInputMediaFile
import io.github.toyota32k.media.lib.io.IOutputMediaFile
import io.github.toyota32k.media.lib.processor.ConvertOptions
import io.github.toyota32k.media.lib.processor.Processor
import io.github.toyota32k.media.lib.processor.contract.ICancellable
import io.github.toyota32k.media.lib.processor.contract.IConvertResult
import io.github.toyota32k.media.lib.processor.contract.IMultiPhaseProgress
import io.github.toyota32k.media.lib.processor.contract.IProgress
import io.github.toyota32k.media.lib.processor.contract.IProgress.ValueUnit
import io.github.toyota32k.media.lib.strategy.PresetAudioStrategies
import io.github.toyota32k.media.lib.strategy.PresetVideoStrategies
import io.github.toyota32k.media.lib.types.RangeMs
import io.github.toyota32k.media.lib.types.RangeUs.Companion.formatAsMs
import io.github.toyota32k.media.lib.types.Rotation
import io.github.toyota32k.utils.UtLib
import kotlinx.coroutines.flow.MutableStateFlow

abstract class AbstractSplitHandler(showSplitButton:Boolean) : ISplitHandler {
    val logger = AmeGlobal.logger
    override val showSplitButton = MutableStateFlow(showSplitButton)
    override val listener = SaveTaskListenerImpl<ISourceInfo, IMultiSplitResult>()
    companion object {
        const val MIN_RANGE = 100L // 100ms
    }
}

interface ISplitTask : ISaveFileTask, IProgressSinkProvider

class CancellerWrapper : ICancellable {
    private var outerCanceller: ICancellable? = null
    private var cancelled: Boolean = false
    fun setCanceller(canceller: ICancellable) {
        outerCanceller = canceller
        if (isCancelled) {
            canceller.cancel()
        }
    }

    val isCancelled: Boolean get() = cancelled
    override fun cancel() {
        cancelled = true
        outerCanceller?.cancel()
    }
}

class SplitTask : AbstractProgressSaveFileTask(), ISplitTask

/**
 * 現在の再生位置で分割する
 */
class GenericSplitHandler(
    context: Context,
    showSplitButton: Boolean,
    val startSplitTask:()->ISplitTask?={ SplitTask() },
    val sourceToInputMediaFile: ISourceToInputMediaFile = ISourceToInputMediaFile.Default(context)
    ) : AbstractSplitHandler(showSplitButton) {
    constructor(
        showSplitButton: Boolean,
        startSplitTask:()->ISplitTask?={ SplitTask() },
        sourceToInputMediaFile: ISourceToInputMediaFile = ISourceToInputMediaFile.Default()
    ) : this(UtLib.applicationContext, showSplitButton, startSplitTask, sourceToInputMediaFile)

    val applicationContext = context.applicationContext ?: throw IllegalStateException("applicationContext is null")

    /**
     * 分割結果（複数ファイル）
     */
    class MultiResult : IMultiSplitResult {
        override val results: MutableList<IConvertResult> = mutableListOf()
        override val succeeded: Boolean get() = results.all { it.succeeded }
        override val cancelled: Boolean get() = results.any { it.cancelled }
        override val exception: Throwable? get() = results.firstOrNull { !it.cancelled && it.exception!=null }?.exception
        override val errorMessage: String? get() = results.firstOrNull { !it.cancelled && it.errorMessage!=null }?.errorMessage

        fun add(result: IConvertResult) = apply {
            results.add(result)
        }

        fun cancel(inputFile: IInputMediaFile?): MultiResult = apply {
            add(Processor.ConvertResult.cancelled(inputFile))
        }

        fun error(inputFile: IInputMediaFile?, e: Throwable, msg: String? = null): MultiResult = apply {
            add(Processor.ConvertResult.error( e,msg, inputFile))
        }

        /**
         * 失敗・キャンセルした範囲の、書きかけのファイルを削除する。
         * 成功した範囲のファイルは残す。エラーの内容を呼び出し元に伝えるため、結果は書き換えない。
         */
        fun finalize() {
            results.filter { !it.succeeded }.forEach { it.outputFile?.safeDelete() }
        }
    }

    class SplitProgress(val sink: IProgressSink?): IMultiPhaseProgress {
        lateinit var inner: IProgress
        var currentId:Int = 0
        fun next() {
            currentId++
        }
        fun onProgress(progress:IProgress) {
            if (sink!=null) {
                this.inner = progress
                sink.onProgress(this)
            }
        }

        private val innerAsMultiResult get() = inner as? IMultiPhaseProgress
        private val innerDescription get() = innerAsMultiResult?.phase?.description ?: ""
        inner class Phase() : IMultiPhaseProgress.IPhase {
            override val description: String
                get() =  "$innerDescription #$currentId"
            override val valueUnit: IProgress.ValueUnit
                get() = innerAsMultiResult?.phase?.valueUnit ?: ValueUnit.BYTES
        }
        override val phaseCount: Int
            get() = innerAsMultiResult?.phaseCount?: 1
        override val phase: IMultiPhaseProgress.IPhase = Phase()
        override val total: Long
            get() = inner.total
        override val current: Long
            get() = inner.current
        override val remainingTime: Long
            get() = inner.remainingTime
        override val valueUnit: IProgress.ValueUnit
            get() = inner.valueUnit
    }

    /**
     * 現在の再生位置で分割する
     * UI上で指定されたトリミングを反映した状態で、カーソル位置で２つに分割する。
     * 分割位置によっては、左側、あるいは、右側が空になる可能性があり、必ずしも２つのファイルが生成するとは限らない。
     */
    override suspend fun splitAtCurrentPosition(sourceInfo: IVideoSourceInfo, optimize:Boolean, fileSelector: IMultiOutputFileSelector): IMultiSplitResult {
        val task = startSplitTask() ?: return MultiResult().cancel(null)
        if (sourceInfo.positionMs<MIN_RANGE||sourceInfo.durationMs-MIN_RANGE < sourceInfo.positionMs) {
            return rejected("requested range is too short.")
        }
        val inFile = sourceToInputMediaFile.toInputMediaFile(sourceInfo.source)
        val ranges = splitRangesAt(sourceInfo.positionMs, sourceInfo.durationMs, sourceInfo.trimmingRanges)
        val optionsBuilder = createOptionsBuilder(sourceInfo, inFile)
            .trimming {
                addRangesMs(sourceInfo.trimmingRanges)
            }
        return split(task, sourceInfo, inFile, ranges, fileSelector,
            buildOptions = { range, outFile ->
                optionsBuilder
                    .output(outFile)
                    .clipStartMs(range.startMs)
                    .clipEndMs(range.endMs)
                    .build()
            },
            evaluate = { range, result -> evaluateResult(result, range.endMs - range.startMs) })
    }

    /**
     * トリミング範囲リスト（有効範囲のリスト）の各範囲毎（つまり、有効なチャプター毎）に分割する。
     * 有効範囲の数（sourceInfo.trimmingRanges.size)と出力ファイル数が一致する。
     */
    override suspend fun splitByChapters(sourceInfo: IVideoSourceInfo, optimize:Boolean, fileSelector: IMultiOutputFileSelector): IMultiSplitResult {
        val task = startSplitTask() ?: return MultiResult().cancel(null)
        val ranges = sourceInfo.chapters.toRangeMsList(sourceInfo.durationMs)
        if (ranges.isEmpty()) {
            return rejected("no enabled chapter to split.")
        }
        val inFile = sourceToInputMediaFile.toInputMediaFile(sourceInfo.source)
        val optionsBuilder = createOptionsBuilder(sourceInfo, inFile)
        return split(task, sourceInfo, inFile, ranges, fileSelector,
            buildOptions = { range, outFile ->
                optionsBuilder
                    .output(outFile)
                    .trimming {
                        reset()
                        addRangeMs(range)
                    }
                    .build()
            })
    }

    /** 分割できない条件なので、何もせずにエラーを通知する */
    private fun rejected(message: String): MultiResult {
        logger.warn(message)
        return MultiResult().error(null, IllegalArgumentException(message)).also { listener.onSaveTaskCompleted(it) }
    }

    private fun createOptionsBuilder(sourceInfo: IVideoSourceInfo, inFile: IInputMediaFile): ConvertOptions.Builder {
        return ConvertOptions.Builder()
            .videoStrategy(PresetVideoStrategies.InvalidStrategy)
            .audioStrategy(PresetAudioStrategies.AACDefault)
            .input(inFile)
            .keepHDR(true)
            .keepVideoProfile(true)
            .rotate(Rotation.relative(sourceInfo.rotation))
            .crop(sourceInfo.cropRect)
            .brightness(sourceInfo.brightness)
            .optimize(applicationContext, removeFreeAtom = true)
    }

    private fun evaluateResult(result: IConvertResult, requiredDurationMs:Long): IConvertResult {
        if (result.succeeded) {
            val report = result.report
            if (report==null) {
                logger.error("result.report is null")
                return Processor.ConvertResult.error(IllegalStateException("no report"), null, result.inputFile)
            }
            if ((requiredDurationMs - report.output.duration) > 2000L) {
                logger.error("difference between required duration and output duration is too large. required=${requiredDurationMs.formatAsMs()}, output=${report.output.duration.formatAsMs()}")
                return Processor.ConvertResult.error(IllegalStateException("output duration is too short"),null, result.inputFile)
            }
        }
        return result
    }

    /**
     * ranges の各範囲を、それぞれファイルに書き出す。
     * どこかで失敗・キャンセルしたら、残りの範囲は処理せず、同じ結果（失敗・キャンセル）とする。
     */
    private suspend fun split(
        task: ISplitTask,
        sourceInfo: IVideoSourceInfo,
        inFile: IInputMediaFile,
        ranges: List<RangeMs>,
        fileSelector: IMultiOutputFileSelector,
        buildOptions: (RangeMs, IOutputMediaFile) -> ConvertOptions,
        evaluate: (RangeMs, IConvertResult) -> IConvertResult = { _, result -> result },
    ): IMultiSplitResult {
        if (!fileSelector.initialize(ranges)) {
            return MultiResult().cancel(inFile)
        }
        val processor = Processor()
        val cancellerWrapper = CancellerWrapper()
        val multiResult = MultiResult()
        task.onStart(cancellerWrapper)
        try {
            listener.onSaveTaskStarted(sourceInfo)
            val splitProgress = SplitProgress(task.progressSink)

            suspend fun convert(index: Int, range: RangeMs): IConvertResult {
                if (cancellerWrapper.isCancelled) return Processor.ConvertResult.cancelled(inFile)
                var created: IOutputMediaFile? = null
                val result = try {
                    val outFile = fileSelector.selectOutputFile(index, range.startMs) ?: return Processor.ConvertResult.cancelled(inFile)
                    if (inFile == outFile) throw IllegalStateException("cannot overwrite input file on splitting file.")
                    created = outFile
                    val options = buildOptions(range, outFile)
                    cancellerWrapper.setCanceller(processor)
                    splitProgress.next()
                    evaluate(range, processor.convert(options, splitProgress::onProgress))
                } catch (e: Throwable) {
                    logger.error(e)
                    Processor.ConvertResult.error(e, e.message, inFile)
                }
                if (!result.succeeded) {
                    if (result.hasError) {
                        logger.error("split failed. ${result.errorMessage} ${range.startMs.formatAsMs()}-${range.endMs.formatAsMs()}")
                    }
                    created?.safeDelete()
                }
                return result
            }

            var failed: IConvertResult? = null
            ranges.forEachIndexed { index, range ->
                val result = failed ?: convert(index, range)
                if (!result.succeeded) failed = result
                multiResult.add(result)
            }
            multiResult.finalize()
            fileSelector.finalize(multiResult)
            listener.onSaveTaskCompleted(multiResult)
        } finally {
            task.onEnd()
        }
        return multiResult
    }
}

/**
 * 再生位置で２つに分けた範囲のうち、有効範囲（trimmingRanges）を含むものを返す。
 * trimmingRanges が空なら、全体が有効とみなす。
 */
internal fun splitRangesAt(positionMs: Long, durationMs: Long, trimmingRanges: List<RangeMs>): List<RangeMs> {
    return listOf(RangeMs(0, positionMs), RangeMs(positionMs, durationMs)).filter { part ->
        trimmingRanges.isEmpty() || trimmingRanges.any {
            val end = if (it.endMs == 0L) durationMs else it.endMs
            it.startMs < part.endMs && part.startMs < end
        }
    }
}
