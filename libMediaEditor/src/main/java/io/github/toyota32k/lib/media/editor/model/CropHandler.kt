package io.github.toyota32k.lib.media.editor.model

import io.github.toyota32k.lib.player.model.IPlayerModel
import io.github.toyota32k.utils.android.RefBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlin.math.roundToInt

/**
 * ICropHandlerの標準実装
 * オーバーライドして動作をカスタマイズすることも可能。
 */
open class CropHandler(val playerModel: IPlayerModel, croppable: Boolean, showCompleteCancelButton:Boolean) : ICropHandler {
    override val croppable = MutableStateFlow(croppable)
    override val showCompleteCancelButton = MutableStateFlow(showCompleteCancelButton)
    override val cropAspectMode get() = maskViewModel.aspectMode
    override val resolutionChangingNow = MutableStateFlow(false)
    override val canChangeResolution = MutableStateFlow(false)

    override val maskViewModel: CropMaskViewModel = CropMaskViewModel()
    override val cropImageModel: CropImageModel = CropImageModel(maskViewModel)

    private val resolutionKeeper = ResolutionKeeper()
    private val scope = CoroutineScope(playerModel.scope.coroutineContext + SupervisorJob(playerModel.scope.coroutineContext[Job]))
    init {
        // 表示中の画像・動画に合わせて、切り抜き・解像度変更の対象を更新する
        playerModel.shownBitmap.onEach { ref ->
            val bmp = ref?.takeIf { it.hasBitmap }
            canChangeResolution.value = bmp != null
            setSourceBitmap(bmp)
        }.launchIn(scope)
        playerModel.videoSize.onEach { size ->
            maskViewModel.updateCropFlow(size)
        }.launchIn(scope)
        cropImageModel.bitmapScaler.observeResolution(scope)
    }

    override val sizeText: Flow<String> = combine(playerModel.isCurrentSourcePhoto, playerModel.videoSize, maskViewModel.cropFlows.cropWidth, maskViewModel.cropFlows.cropHeight, cropImageModel.bitmapScaler.bitmap) { isPhoto, videoSize, width, height, bmp ->
        val bitmap = bmp?.bitmapOrNull
        if (isPhoto && bitmap !=null) {
            "$width x $height (${bitmap.width} x ${bitmap.height})"
        } else if (videoSize!=null){
            "$width x $height (${videoSize.width} x ${videoSize.height})"
        } else ""
    }

    private val storedCropParams = MutableStateFlow<MaskCoreParams?>(null)
    private var originalCropParam = MaskCoreParams.IDENTITY

    override val isCroppingNow: MutableStateFlow<Boolean> get() = maskViewModel.isCroppingNow
    override val isCropped: Flow<Boolean> get() = maskViewModel.isCropped
    override val isResolutionChanged: Flow<Boolean> = combine(canChangeResolution, cropImageModel.isResolutionChanged) { canChange, isChanged -> canChange && isChanged }
    override val isDirty: Boolean get() = maskViewModel.isCropped.value || (canChangeResolution.value && cropImageModel.isDirty)

    @Suppress("unused")
    fun setAspectMode(mode: AspectMode) {
        maskViewModel.aspectMode.value = mode
    }

    override fun beginCrop() {
        if (!croppable.value) return
        isCroppingNow.value = true
        originalCropParam = maskViewModel.getParams()
    }
    override fun resetCrop() {
        maskViewModel.resetCrop()
    }
    override fun cancelCrop() {
        maskViewModel.setParams(originalCropParam)
        isCroppingNow.value = false
    }
    override fun completeCrop() {
        isCroppingNow.value = false
    }
    override fun setCropToMemory() {
        storedCropParams.value = maskViewModel.getParams().run { if (isIdentity) null else this }
    }
    override fun restoreCropFromMemory() {
        maskViewModel.setParams(storedCropParams.value ?: return)
    }
    private var oldResolutionValue:Float = 0f
    override fun beginResolutionChanging() {
        oldResolutionValue = cropImageModel.bitmapScaler.longSideLength.value
        resolutionChangingNow.value = true
    }
    override fun completeResolutionChanging() {
        resolutionChangingNow.value = false
    }
    override fun cancelResolutionChanging() {
        cropImageModel.bitmapScaler.longSideLength.value = oldResolutionValue
        resolutionChangingNow.value = false
    }
    override fun resetResolution() {
        cropImageModel.bitmapScaler.resetResolution()
    }

    /** 読み込み済みの画像の、いまの解像度（長辺の長さ）。変更されていなければ 0 */
    private val actualResolution: Int
        get() = cropImageModel.bitmapScaler.run { if (isDirty) longSideLength.value.roundToInt() else 0 }

    private fun setSourceBitmap(bitmap: RefBitmap?) {
        resolutionKeeper.onUnloading(actualResolution)
        cropImageModel.setSourceBitmap(bitmap)
        if (bitmap != null) {
            applyResolution(resolutionKeeper.onLoaded(playerModel.currentSource.value))
        }
    }

    private fun applyResolution(resolution: Int) {
        cropImageModel.bitmapScaler.run {
            longSideLength.value = if (resolution <= 0) orgLongSideLength.value else resolution.toFloat().coerceAtMost(orgLongSideLength.value)
        }
    }

    override var resolutionInt: Int
        get() {
            val source = playerModel.currentSource.value?.takeIf { it.isPhoto } ?: return 0
            return resolutionKeeper.get(source, actualResolution)
        }
        set(value) {
            val source = playerModel.currentSource.value?.takeIf { it.isPhoto } ?: return
            if (resolutionKeeper.isLoaded(source)) {
                applyResolution(value)
            } else {
                resolutionKeeper.request(source, value)
            }
        }

    override fun cancelMode(): Boolean {
        if (isCroppingNow.value) {
            cancelCrop()
            return true
        }
        if (resolutionChangingNow.value) {
            cancelResolutionChanging()
            return true
        }
        return false
    }

    override fun dispose() {
        scope.cancel()
        cropImageModel.dispose()
    }
}