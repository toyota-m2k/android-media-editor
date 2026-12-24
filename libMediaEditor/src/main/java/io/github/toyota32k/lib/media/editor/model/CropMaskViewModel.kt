package io.github.toyota32k.lib.media.editor.model

import android.graphics.Rect
import android.util.Size
import io.github.toyota32k.lib.player.model.VisibleAreaParams
import io.github.toyota32k.utils.UtLib
import io.github.toyota32k.utils.android.RefBitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

typealias MaskCoreParams = VisibleAreaParams

/**
 * CropMaskView 用のモデル
 *
 * マスクの範囲は、画像に対する割合（0.0～1.0）で保持する。画面上の座標との変換は CropMaskGeometry が行う。
 */
class CropMaskViewModel {
    /** マスクの縦横比の制約 */
    val aspectMode = MutableStateFlow(AspectMode.FREE)

    private val mMaskParams = MutableStateFlow(MaskCoreParams.IDENTITY)

    /** マスクの範囲 */
    val maskParams: StateFlow<MaskCoreParams> = mMaskParams.asStateFlow()

    fun getParams(): MaskCoreParams = mMaskParams.value

    fun setParams(p: MaskCoreParams) {
        mMaskParams.value = p
        cropFlows.update()
    }

    fun resetCrop() {
        setParams(MaskCoreParams.IDENTITY)
    }

    private fun getDeviceScreenSize(): Pair<Float, Float> {
        return UtLib.applicationContext.resources.displayMetrics.run {
            max(widthPixels, heightPixels).toFloat() to min(widthPixels, heightPixels).toFloat()
        }
    }

    /**
     * aspectMode に対応する縦横比（幅/高さ）。制約なしなら null
     */
    val aspectRatio: Float? get() = when (val mode = aspectMode.value) {
        AspectMode.FREE -> null
        AspectMode.ASPECT_SCREEN_LANDSCAPE -> getDeviceScreenSize().let { (long, short) -> long / short }
        AspectMode.ASPECT_SCREEN_PORTRAIT -> getDeviceScreenSize().let { (long, short) -> short / long }
        else -> mode.horizontal / mode.vertical
    }

    /**
     * 現在のマスクを、aspectMode の縦横比に合わせる（左上を固定し、右下を動かす）。
     * 画像のサイズ（updateCropFlow）が設定されていなければ何もしない。
     */
    fun adjustAspect() {
        if (cropFlows.width <= 0f || cropFlows.height <= 0f) return
        setParams(CropMaskGeometry(getParams(), cropFlows.width, cropFlows.height, 0f).adjustAspect(aspectRatio))
    }

    // 切り抜きモードか？
    val isCroppingNow = MutableStateFlow(false)
    // 切り抜かれているか？
    val isCropped = MutableStateFlow(false)

    interface ICropFlows {
        val cropSx: StateFlow<Int>
        val cropSy: StateFlow<Int>
        val cropWidth: StateFlow<Int>
        val cropHeight: StateFlow<Int>
    }
    inner class CropFlows : ICropFlows {
        override val cropSx = MutableStateFlow(0)
        override val cropSy = MutableStateFlow(0)
        override val cropWidth = MutableStateFlow(0)
        override val cropHeight = MutableStateFlow(0)

        var width: Float = 0f
            private set
        var height: Float = 0f
            private set

        fun setSize(width: Float, height: Float): CropFlows {
            this.width = width
            this.height = height
            update()
            return this
        }

        internal fun update() {
            isCropped.value = !getParams().isIdentity
            if (width == 0f || height == 0f) return
            cropRect(width, height).also {
                cropSx.value = it.sx
                cropSy.value = it.sy
                cropWidth.value = it.width
                cropHeight.value = it.height
            }
        }
    }
    val cropFlows: CropFlows = CropFlows()

    /**
     * 切り抜く画像のサイズを設定する。cropFlows に、切り抜く範囲がピクセル単位で流れるようになる。
     */
    fun updateCropFlow(size: Size?) {
        if (size != null) {
            cropFlows.setSize(size.width.toFloat(), size.height.toFloat())
        } else {
            cropFlows.setSize(0f, 0f)
        }
    }

    data class CropRect(val sx: Int, val sy: Int, val width: Int, val height: Int) {
        val asRect: Rect get() = Rect(sx, sy, sx + width, sy + height)
    }
    private fun cropRect(width: Float, height: Float): CropRect {
        val p = getParams()
        return CropRect(
            (p.rsx * width).roundToInt(),
            (p.rsy * height).roundToInt(),
            ((p.rex - p.rsx) * width).roundToInt(),
            ((p.rey - p.rsy) * height).roundToInt(),
        )
    }
    fun cropRect(width: Int, height: Int): CropRect = cropRect(width.toFloat(), height.toFloat())
    fun cropRect(bitmap: RefBitmap): CropRect = cropRect(bitmap.width, bitmap.height)

    /**
     * ソース画像から mask情報に従って crop 領域を切り出す
     *
     * @param bitmap ソース画像
     * @return 切り出した画像 (cropWidth x cropHeight)
     */
    fun cropBitmap(bitmap: RefBitmap): RefBitmap {
        val crop = cropRect(bitmap)
        if (crop.sx == 0 && crop.sy == 0 && crop.width == bitmap.width && crop.height == bitmap.height) return bitmap
        // 左上とサイズを別々に四捨五入しているため、1px はみ出すことがある
        return bitmap.crop(crop.sx, crop.sy, min(crop.width, bitmap.width - crop.sx), min(crop.height, bitmap.height - crop.sy))
    }
}
