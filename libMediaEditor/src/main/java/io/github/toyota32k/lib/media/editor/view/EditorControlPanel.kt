package io.github.toyota32k.lib.media.editor.view

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.toyota32k.compose.util.Viewbox
import io.github.toyota32k.lib.media.editor.R
import io.github.toyota32k.lib.media.editor.handler.ExportFileProvider
import io.github.toyota32k.lib.media.editor.model.AspectMode
import io.github.toyota32k.lib.media.editor.model.ICropHandler
import io.github.toyota32k.lib.media.editor.model.MediaEditorModel
import io.github.toyota32k.lib.media.editor.model.RealTimeBitmapScaler
import io.github.toyota32k.lib.media.editor.model.VideoSaveMode
import io.github.toyota32k.lib.player.compose.PlayerIcons
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 動画・画像編集用のコントロールパネル
 *
 * 編集モード（MediaEditorModel.editMode）によって、チャプター編集・保存などのボタン列、切り抜き用のボタン列、
 * 解像度変更用のパネルのどれかを、右寄せで表示する。
 *
 * @param buttonColor ボタンの色
 */
@Composable
fun EditorControlPanel(
    model: MediaEditorModel,
    modifier: Modifier = Modifier,
    background: Color = MaterialTheme.colorScheme.surface.copy(alpha = 0x50 / 255f),
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    buttonColor: Color = MaterialTheme.colorScheme.primary,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    buttonSize: Dp = 40.dp,
) {
    val editMode by model.editMode.collectAsStateWithLifecycle(MediaEditorModel.EditMode.NORMAL)
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Box(modifier.fillMaxWidth().padding(contentPadding)) {
            when (editMode) {
                MediaEditorModel.EditMode.NORMAL -> ButtonRow(background) { MainButtons(model, buttonColor, buttonSize) }
                MediaEditorModel.EditMode.CROP -> ButtonRow(background) { CropButtons(model.cropHandler, buttonColor, buttonSize) }
                MediaEditorModel.EditMode.RESOLUTION -> ResolutionPanel(
                    model.cropHandler, buttonColor, buttonSize,
                    Modifier.align(Alignment.CenterEnd).background(background).padding(5.dp),
                )
            }
        }
    }
}

/** ボタン列。幅が足りなければ縮小する */
@Composable
private fun ButtonRow(background: Color, content: @Composable () -> Unit) {
    Viewbox(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Row(Modifier.background(background).padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            content()
        }
    }
}

@Composable
private fun PanelButton(
    painter: Painter,
    @StringRes description: Int,
    color: Color,
    size: Dp,
    enabled: Boolean = true,
    flipHorizontal: Boolean = false,
    flipVertical: Boolean = false,
    onClick: () -> Unit,
) {
    IconButton(onClick, Modifier.size(size), enabled = enabled) {
        Icon(
            painter,
            stringResource(description),
            Modifier.graphicsLayer(scaleX = if (flipHorizontal) -1f else 1f, scaleY = if (flipVertical) -1f else 1f),
            tint = if (enabled) color else MaterialTheme.colorScheme.onSurface.copy(alpha = 0x50 / 255f),
        )
    }
}

@Composable
private fun PanelButton(
    @DrawableRes icon: Int,
    @StringRes description: Int,
    color: Color,
    size: Dp,
    enabled: Boolean = true,
    flipHorizontal: Boolean = false,
    onClick: () -> Unit,
) = PanelButton(painterResource(icon), description, color, size, enabled, flipHorizontal, onClick = onClick)

@Composable
private fun <T> PanelMenu(expanded: Boolean, items: List<Pair<T, Int>>, onDismiss: () -> Unit, onSelect: (T) -> Unit) {
    DropdownMenu(expanded, onDismissRequest = onDismiss) {
        items.forEach { (value, label) ->
            DropdownMenuItem(
                text = { Text(stringResource(label)) },
                onClick = {
                    onDismiss()
                    onSelect(value)
                },
            )
        }
    }
}

/** チャプター編集、切り抜き・分割・解像度変更の開始、保存 */
@Composable
private fun MainButtons(model: MediaEditorModel, color: Color, size: Dp) {
    val chapterHandler = model.chapterEditorHandler
    val chapterEditable by chapterHandler.chapterEditable.collectAsStateWithLifecycle(false)
    val canUndo by chapterHandler.canUndo.collectAsStateWithLifecycle(false)
    val canRedo by chapterHandler.canRedo.collectAsStateWithLifecycle(false)
    val croppable by model.cropHandler.croppable.collectAsStateWithLifecycle(false)
    val showSplit by model.splitHandler.showSplitButton.collectAsStateWithLifecycle(false)
    val showSave by model.saveFileHandler.showSaveButton.collectAsStateWithLifecycle(false)
    val isVideo by model.playerModel.isCurrentSourceVideo.collectAsStateWithLifecycle()
    val isPhoto by model.playerModel.isCurrentSourcePhoto.collectAsStateWithLifecycle()
    // 保存・分割には時間がかかるので、画面の回転などで中断されないよう、モデルのスコープで実行する
    val scope = model.playerModel.scope

    if (chapterEditable) {
        PanelButton(rememberVectorPainter(PlayerIcons.Marker), R.string.make_chapter, color, size, flipVertical = true) { chapterHandler.addChapter() }
        PanelButton(R.drawable.ic_skip_marker, R.string.make_chapter_and_skip, color, size) { chapterHandler.addSkippedChapterBefore() }
        PanelButton(R.drawable.ic_forbidden, R.string.make_region_skip, color, size) { chapterHandler.toggleSkipChapter() }
        PanelButton(R.drawable.ic_expand_right, R.string.remove_prev_chapter, color, size, flipHorizontal = true) { chapterHandler.removeChapterBefore() }
        PanelButton(R.drawable.ic_expand_right, R.string.remove_next_chapter, color, size) { chapterHandler.removeChapterAfter() }
        PanelButton(R.drawable.ic_undo, R.string.undo_chapter, color, size, enabled = canUndo) { chapterHandler.undoChapter() }
        PanelButton(R.drawable.ic_redo, R.string.redo_chapter, color, size, enabled = canRedo) { chapterHandler.redoChapter() }
    }
    if (croppable) {
        PanelButton(R.drawable.ic_crop, R.string.crop, color, size) { model.cropHandler.beginCrop() }
    }
    if (showSplit && isVideo) {
        var menu by remember { mutableStateOf(false) }
        Box {
            PanelButton(R.drawable.ic_chop, R.string.chop_video, color, size) { menu = true }
            PanelMenu(
                menu,
                listOf(
                    MediaEditorModel.SplitMode.AT_POSITION to R.string.split_at_current_position,
                    MediaEditorModel.SplitMode.BY_CHAPTERS to R.string.split_by_chapters,
                ),
                onDismiss = { menu = false },
            ) { mode -> scope.launch { model.splitVideo(mode) } }
        }
    }
    if (isPhoto) {
        PanelButton(R.drawable.ic_deflate, R.string.resolution_button, color, size) { model.cropHandler.beginResolutionChanging() }
    }
    if (showSave) {
        var menu by remember { mutableStateOf(false) }
        Box {
            PanelButton(rememberVectorPainter(PlayerIcons.Save), R.string.save_video, color, size) {
                val item = model.playerModel.currentSource.value ?: return@PanelButton
                if (item.isPhoto) {
                    scope.launch { model.saveFile(ExportFileProvider("-(edited)")) }
                } else {
                    menu = true
                }
            }
            PanelMenu(
                menu,
                listOf(
                    VideoSaveMode.ALL to R.string.save_all,
                    VideoSaveMode.CHAPTER to R.string.save_current_chapter,
                    VideoSaveMode.CURRENT_RANGES to R.string.save_current_active_range,
                    VideoSaveMode.LEFT to R.string.save_left,
                    VideoSaveMode.RIGHT to R.string.save_right,
                ),
                onDismiss = { menu = false },
            ) { mode -> scope.launch { model.saveVideo(mode) } }
        }
    }
}

/** 切り抜き */
@Composable
private fun CropButtons(handler: ICropHandler, color: Color, size: Dp) {
    val sizeText by handler.sizeText.collectAsStateWithLifecycle("")
    val aspectMode by handler.cropAspectMode.collectAsStateWithLifecycle(AspectMode.FREE)
    val showCompleteCancel by handler.showCompleteCancelButton.collectAsStateWithLifecycle(false)

    Text(sizeText, style = MaterialTheme.typography.bodyMedium)
    AspectButton(aspectMode, onSelect = { handler.maskViewModel.aspectMode.value = it }, modifier = Modifier.size(60.dp, size), color = color)
    PanelButton(R.drawable.ic_memory_plus, R.string.crop_store_to_memory, color, size) { handler.setCropToMemory() }
    PanelButton(R.drawable.ic_memory, R.string.crop_restore_from_memory, color, size) { handler.restoreCropFromMemory() }
    PanelButton(R.drawable.ic_full, R.string.reset_crop, color, size) { handler.resetCrop() }
    if (showCompleteCancel) {
        PanelButton(R.drawable.ic_close, R.string.cancel, color, size) { handler.cancelCrop() }
        PanelButton(R.drawable.ic_check, R.string.complete, color, size) { handler.completeCrop() }
    }
}

/**
 * 切り抜く範囲の縦横比を選ぶボタン（タップするとメニューを表示する）
 *
 * @param supportScreenAspect true なら、画面の縦横比（Landscape / Portrait）も選べるようにする（壁紙用）
 */
@Composable
fun AspectButton(
    aspectMode: AspectMode,
    onSelect: (AspectMode) -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    supportScreenAspect: Boolean = false,
) {
    var menu by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { menu = true }, modifier = modifier, contentPadding = PaddingValues(0.dp)) {
            Text(aspectMode.label, color = color, maxLines = 1)
        }
        PanelMenu(
            menu,
            listOf(
                AspectMode.FREE to R.string.aspect_free,
                AspectMode.ASPECT_4_3 to R.string.aspect_4_3,
                AspectMode.ASPECT_16_9 to R.string.aspect_16_9,
                AspectMode.ASPECT_4_3_PORTRAIT to R.string.aspect_4_3_portrait,
                AspectMode.ASPECT_16_9_PORTRAIT to R.string.aspect_16_9_portrait,
            ) + if (supportScreenAspect) {
                listOf(
                    AspectMode.ASPECT_SCREEN_LANDSCAPE to R.string.aspect_screen_landscape,
                    AspectMode.ASPECT_SCREEN_PORTRAIT to R.string.aspect_screen_portrait,
                )
            } else emptyList(),
            onDismiss = { menu = false },
            onSelect = onSelect,
        )
    }
}

/** 解像度の変更 */
@Composable
private fun ResolutionPanel(handler: ICropHandler, color: Color, size: Dp, modifier: Modifier) {
    Column(modifier) {
        Row {
            PanelButton(R.drawable.ic_full, R.string.reset_resolution, color, size) { handler.resetResolution() }
            PanelButton(R.drawable.ic_close, R.string.cancel, color, size) { handler.cancelResolutionChanging() }
            PanelButton(R.drawable.ic_check, R.string.complete, color, size) { handler.completeResolutionChanging() }
        }
        BitmapResolutionSlider(handler.cropImageModel.bitmapScaler, Modifier.width(300.dp))
    }
}

/**
 * RealTimeBitmapScaler の解像度を変えるスライダーとボタン
 *
 * @param presets ボタンで選べる解像度（長辺のピクセル数）
 */
@Composable
fun BitmapResolutionSlider(
    scaler: RealTimeBitmapScaler,
    modifier: Modifier = Modifier,
    presets: List<Int> = listOf(480, 720, 1280, 1920),
) {
    val length by scaler.longSideLength.collectAsStateWithLifecycle()
    val orgLength by scaler.orgLongSideLength.collectAsStateWithLifecycle()
    val max = orgLength.coerceAtLeast(RealTimeBitmapScaler.MIN_LENGTH + 1f)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier
                .fillMaxWidth()
                // スライダーを操作し損ねたとき、後ろの動画・画像への操作にならないようにする
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledIconButton(onClick = scaler::decrease, modifier = Modifier.size(48.dp)) {
                Icon(painterResource(R.drawable.ic_minus), stringResource(R.string.decrease_resolution))
            }
            Slider(
                value = length.coerceIn(RealTimeBitmapScaler.MIN_LENGTH, max),
                onValueChange = { scaler.longSideLength.value = it.roundToInt().toFloat() },
                valueRange = RealTimeBitmapScaler.MIN_LENGTH..max,
                modifier = Modifier.weight(1f),
            )
            FilledIconButton(onClick = scaler::increase, modifier = Modifier.size(48.dp)) {
                Icon(painterResource(R.drawable.ic_plus), stringResource(R.string.increase_resolution))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            presets.forEach { preset ->
                Button(
                    onClick = { scaler.longSideLength.value = preset.toFloat() },
                    enabled = RealTimeBitmapScaler.isPresetAvailable(preset, orgLength),
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.width(70.dp),
                ) {
                    Text(preset.toString())
                }
            }
        }
    }
}
