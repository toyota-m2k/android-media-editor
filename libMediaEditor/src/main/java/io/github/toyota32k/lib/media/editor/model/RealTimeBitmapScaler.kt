package io.github.toyota32k.lib.media.editor.model

import io.github.toyota32k.utils.GenericDisposable
import io.github.toyota32k.utils.IDisposable
import io.github.toyota32k.utils.android.RefBitmap
import io.github.toyota32k.utils.android.RefBitmapFlow
import io.github.toyota32k.utils.android.RefBitmapHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 画像の解像度変更操作用に、スケールされたビットマップをリアルタイムに生成するクラス
 */
class RealTimeBitmapScaler : IDisposable {
    companion object {
        const val MIN_LENGTH = 100f // px
        private const val STEP = 8

        /** 1 段階小さくする（8 の倍数に揃える） */
        internal fun stepDown(length: Float): Float =
            ((((length.roundToInt() + STEP - 1) / STEP) * STEP) - STEP).toFloat().coerceAtLeast(MIN_LENGTH)

        /** 1 段階大きくする（8 の倍数に揃える。元のサイズは超えない） */
        internal fun stepUp(length: Float, orgLength: Float): Float =
            ((length.roundToInt() / STEP) * STEP + STEP).toFloat().coerceAtMost(orgLength)

        /** 長辺 preset ピクセルに変更できるか */
        internal fun isPresetAvailable(preset: Int, orgLength: Float): Boolean =
            MIN_LENGTH * 2 < orgLength && orgLength.roundToInt() >= preset
    }

    var sourceBitmap:RefBitmap? by RefBitmapHolder()
    val bitmap: RefBitmapFlow = RefBitmapFlow()

    private val busy = AtomicBoolean(false)
    private var scaledWidth:Int = 0
    private var scaledHeight:Int = 0
    private val mOrgLongSideLength = MutableStateFlow(MIN_LENGTH+1f)
    /** 元の画像の長辺の長さ（変更できる解像度の上限） */
    val orgLongSideLength: StateFlow<Float> = mOrgLongSideLength.asStateFlow()
    /** 変更後の長辺の長さ */
    val longSideLength = MutableStateFlow(0f)
    val isResolutionChanged = longSideLength.map {
        it != orgLongSideLength.value
    }
    val isDirty:Boolean get() = longSideLength.value != orgLongSideLength.value
    var tryAgain = false
    /** 元の画像を差し替えるたびに変わる値（longSideLength が前の画像と同じでも、作り直すため） */
    private val sourceRevision = MutableStateFlow(0)


    fun setSource(sourceBitmap:RefBitmap?) {
        if (this.sourceBitmap === sourceBitmap) return

        bitmap.value = sourceBitmap
        this.sourceBitmap = sourceBitmap
        if (sourceBitmap != null) {
            mOrgLongSideLength.value = max(sourceBitmap.width, sourceBitmap.height).toFloat()
            longSideLength.value = orgLongSideLength.value
            scaledWidth = sourceBitmap.width
            scaledHeight = sourceBitmap.height
        } else {
            mOrgLongSideLength.value = MIN_LENGTH+1f
            longSideLength.value = 0f
            scaledWidth = 0
            scaledHeight = 0
        }
        sourceRevision.value++
    }

    fun resetResolution() {
        longSideLength.value = orgLongSideLength.value
    }

    /** 1 段階小さくする */
    fun decrease() {
        longSideLength.value = stepDown(longSideLength.value)
    }

    /** 1 段階大きくする */
    fun increase() {
        longSideLength.value = stepUp(longSideLength.value, orgLongSideLength.value)
    }

    /**
     * longSideLength を監視して、解像度を変更した画像（bitmap）を作り続ける。
     * scope がキャンセルされるか、戻り値を dispose するまで続く。
     */
    fun observeResolution(scope: CoroutineScope): IDisposable {
        val job = scope.launch {
            combine(longSideLength, sourceRevision) { length, _ -> length }.collect {
                deflateBitmap(it / orgLongSideLength.value)
            }
        }
        return GenericDisposable { job.cancel() }
    }

    private suspend fun deflateBitmap(newScale:Float) {
        val sourceBitmap = this.sourceBitmap?.takeIf { it.hasBitmap } ?: return
        if (!busy.getAndSet(true)) {
            var s = newScale
            try {
                while (true) {
                    tryAgain = false
                    val w = (sourceBitmap.width * s).toInt().coerceAtLeast(1)
                    val h = (sourceBitmap.height * s).toInt().coerceAtLeast(1)
                    if (w != scaledWidth || h != scaledHeight) {
                        if (w == sourceBitmap.width && h == sourceBitmap.height) {
                            bitmap.value = sourceBitmap
                        } else {
                            // 変換中に別の画像に切り替わっても recycle されないよう、変換が終わるまで参照を保持する
                            val bmp = sourceBitmap.addRef().let {
                                try {
                                    withContext(Dispatchers.IO) { it.scale(w, h) }
                                } finally {
                                    it.release()
                                }
                            }
                            if (this.sourceBitmap !== sourceBitmap) {
                                // 変換中に別の画像に切り替わった
                                bmp.use {}
                                return
                            }
                            bitmap.value = bmp
                        }
                        scaledWidth = w
                        scaledHeight = h
                    }
                    if (!tryAgain) break
                    s = longSideLength.value / orgLongSideLength.value
                }
            } finally {
                busy.set(false)
            }
        } else {
            tryAgain = true
        }
    }

    override fun dispose() {
        sourceBitmap = null
        bitmap.value = null
    }
}
