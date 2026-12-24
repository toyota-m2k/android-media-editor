package io.github.toyota32k.media.editor.dialog

import android.app.Application
import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.Rect
import android.util.Size
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.showConfirmMessageBox
import io.github.toyota32k.lib.media.editor.handler.AndroidMediaFile.safeSaveBitmap
import io.github.toyota32k.lib.media.editor.handler.ExportFileProvider
import io.github.toyota32k.lib.media.editor.handler.MediaFileProvider
import io.github.toyota32k.lib.media.editor.model.AmeGlobal
import io.github.toyota32k.lib.media.editor.model.CropMaskViewModel
import io.github.toyota32k.lib.media.editor.model.MaskCoreParams
import io.github.toyota32k.lib.media.editor.model.RealTimeBitmapScaler
import io.github.toyota32k.lib.media.editor.view.AspectButton
import io.github.toyota32k.lib.media.editor.view.CropMaskDefaults
import io.github.toyota32k.lib.media.editor.view.CropMaskView
import io.github.toyota32k.lib.media.editor.view.RefBitmapImage
import io.github.toyota32k.media.editor.R
import io.github.toyota32k.media.editor.compose.LabeledCheckbox
import io.github.toyota32k.media.editor.compose.awaitTaskCatching
import io.github.toyota32k.media.editor.dialog.WallpaperDialog.WallpaperViewModel
import io.github.toyota32k.utils.android.RefBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import io.github.toyota32k.lib.media.editor.R as EditorR

/**
 * スナップショットを切り抜いて、壁紙に設定、またはファイルに保存するダイアログ
 */
class SnapshotDialog(private val viewModel: SnapshotViewModel) : UtComposeDialog() {
    class SnapshotViewModel(application: Application) : AndroidViewModel(application) {
        var defaultFileName: String = "image"
            private set
        private val bitmapScaler = RealTimeBitmapScaler()
        val bitmap get() = bitmapScaler.bitmap
        val maskViewModel = CropMaskViewModel()

        val sizeText = maskViewModel.cropFlows.run {
            combine(cropWidth, cropHeight, bitmapScaler.bitmap) { w, h, bitmap ->
                "$w x $h  (${if (bitmap != null) "${bitmap.width} x ${bitmap.height}" else ""})"
            }
        }

        fun setup(bitmap: RefBitmap, initialName: String, maskParams: MaskCoreParams?) = apply {
            bitmapScaler.setSource(bitmap)
            if (maskParams != null) {
                maskViewModel.setParams(maskParams)
            }
            defaultFileName = initialName
            maskViewModel.updateCropFlow(Size(bitmap.width, bitmap.height))
        }

        private fun setWallpaper(bitmap: RefBitmap, vm: WallpaperViewModel, hintRect: Rect?): Boolean {
            return try {
                val flags = (if (vm.lockScreen.value) WallpaperManager.FLAG_LOCK else 0) or
                        (if (vm.homeScreen.value) WallpaperManager.FLAG_SYSTEM else 0)
                if (flags == 0) return false
                bitmap.use { bmp ->
                    WallpaperManager.getInstance(getApplication()).setBitmap(bmp, hintRect, true, flags)
                }
                true
            } catch (e: Throwable) {
                AmeGlobal.logger.error(e)
                false
            }
        }

        private suspend fun saveToFile(bitmap: RefBitmap, vm: WallpaperViewModel): Boolean {
            val outputFile = when (vm.fileStore.value) {
                WallpaperViewModel.FileStore.SAVE_FILE -> ExportFileProvider("")
                WallpaperViewModel.FileStore.SAVE_IN_ALBUM -> MediaFileProvider("")
            }.getOutputFile("image/jpeg", vm.displayName.value.ifBlank { defaultFileName }) ?: return false
            return withContext(Dispatchers.IO) { outputFile.safeSaveBitmap(bitmap, Bitmap.CompressFormat.JPEG, 100) }
        }

        /**
         * WallpaperDialog で選ばれた方法で保存する
         * @return false: 保存できなかった（保存先の選択がキャンセルされた場合を含む）
         */
        suspend fun save(vm: WallpaperViewModel): Boolean {
            // 保存が終わるまで、参照を保持する
            val source = bitmapScaler.bitmap.value?.addRef() ?: throw IllegalStateException("no bitmap")
            try {
                val toWallpaper = vm.target.value == WallpaperViewModel.Target.WALLPAPER
                val cropped = maskViewModel.isCropped.value
                if (toWallpaper && cropped && vm.useCropHint.value) {
                    // 切り抜かずに、範囲をヒントとして渡す
                    return withContext(Dispatchers.IO) { setWallpaper(source, vm, maskViewModel.cropRect(source).asRect) }
                }
                val target = (if (cropped) withContext(Dispatchers.IO) { maskViewModel.cropBitmap(source) } else source).addRef()
                return try {
                    if (toWallpaper) {
                        withContext(Dispatchers.IO) { setWallpaper(target, vm, null) }
                    } else {
                        saveToFile(target, vm)
                    }
                } finally {
                    target.release()
                }
            } finally {
                source.release()
            }
        }

        override fun onCleared() {
            super.onCleared()
            bitmapScaler.dispose()
        }
    }

    init {
        cancellable = false
        heightOption = HeightOption.FULL
        widthOption = WidthOption.FULL
        title = "Snapshot"
        leftButtonType = ButtonType.CANCEL
        rightButtonType = ButtonType.OK
    }

    override suspend fun confirmToCompletePositive(): Boolean {
        return owner.awaitSubTask {
            val vm = createViewModel<WallpaperViewModel>().apply { displayName.value = viewModel.defaultFileName }
            if (!showDialog(WallpaperDialog(vm)).status.ok) return@awaitSubTask false
            viewModel.save(vm).also { saved ->
                if (!saved) {
                    showConfirmMessageBox("Snapshot", "Failed to save snapshot")
                }
            }
        }
    }

    @Composable
    override fun Content() {
        Column(Modifier.fillMaxSize()) {
            Toolbar()
            val bitmap by viewModel.bitmap.collectAsState()
            Box(Modifier.fillMaxWidth().weight(1f).padding(top = 5.dp), contentAlignment = Alignment.Center) {
                val image = bitmap ?: return@Box
                // 画像とマスクには同じ余白を付けて重ねる
                Box(Modifier.aspectRatio(image.width.toFloat() / image.height)) {
                    RefBitmapImage(image, null, Modifier.fillMaxSize().padding(CropMaskDefaults.handleRadius), ContentScale.FillBounds)
                    CropMaskView(viewModel.maskViewModel, Modifier.fillMaxSize())
                }
            }
        }
    }

    @Composable
    private fun Toolbar() {
        val sizeText by viewModel.sizeText.collectAsState("")
        val aspectMode by viewModel.maskViewModel.aspectMode.collectAsState()
        // どこにも結び付いていないチェックボックス（View 版から）
        var wallpaper by rememberSaveable { mutableStateOf(false) }
        val color = MaterialTheme.colorScheme.onSecondaryContainer
        CompositionLocalProvider(LocalContentColor provides color) {
            Row(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LabeledCheckbox(stringResource(R.string.wallpaper), wallpaper, { wallpaper = it })
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                    Text(sizeText, Modifier.padding(4.dp).padding(end = 10.dp), style = MaterialTheme.typography.bodyMedium)
                }
                AspectButton(
                    aspectMode,
                    onSelect = { viewModel.maskViewModel.aspectMode.value = it },
                    modifier = Modifier.size(75.dp, 40.dp),
                    color = color,
                    supportScreenAspect = true,
                )
                IconButton(onClick = { viewModel.maskViewModel.resetCrop() }, modifier = Modifier.size(40.dp)) {
                    Icon(painterResource(EditorR.drawable.ic_full), stringResource(EditorR.string.reset_crop))
                }
            }
        }
    }

    companion object {
        suspend fun showBitmap(source: RefBitmap, initialName: String, maskParams: MaskCoreParams? = null) {
            awaitTaskCatching(SnapshotDialog::class.java.name, Unit) {
                val vm = createViewModel<SnapshotViewModel>().setup(source, initialName, maskParams)
                showDialog(SnapshotDialog(vm))
            }
        }
    }
}
