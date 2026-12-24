package io.github.toyota32k.lib.media.editor.view

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.toyota32k.lib.media.editor.model.MediaEditorModel
import io.github.toyota32k.lib.player.compose.ControlPanel
import io.github.toyota32k.lib.player.compose.PlayerFlickDefaults
import io.github.toyota32k.lib.player.compose.PlayerFlickThresholds
import io.github.toyota32k.lib.player.compose.PlayerSliderColors
import io.github.toyota32k.lib.player.compose.PlayerSliderDefaults
import io.github.toyota32k.lib.player.compose.PlayerSliderDimensions
import io.github.toyota32k.lib.player.compose.VolumePanel
import io.github.toyota32k.utils.gesture.Direction

/**
 * 動画・画像の編集画面
 *
 * 表示領域（EditorPlayerHost）の上端に編集用のパネル（EditorControlPanel）、下端にプレーヤーのパネル（ControlPanel）を重ねたもの。
 * android-media-player-compose の VideoPlayer を編集用に拡張したものに当たる。
 *
 * @param showPanels false なら、上下のパネルを画面の外に隠す（スライドして出入りする）
 * @param panelBackground 上下のパネルの背景
 * @param panelContentColor 上下のパネルの文字と、下のパネルのボタンの色
 * @param editorButtonColor 上のパネルのボタンの色
 * @param editorPanelModifier 上のパネルに追加する Modifier（幅の制限など）。パネルは右上に置く。
 * @param controlPanelPadding 下のパネルの内側の余白
 * @param onTap など。意味は PlayerHost と同じ。切り抜きの編集中は呼ばれない。
 */
@Composable
fun EditorPlayerView(
    model: MediaEditorModel,
    modifier: Modifier = Modifier,
    zoomState: EditorZoomState = rememberEditorZoomState(),
    showPanels: Boolean = true,
    contentAlignment: Alignment = Alignment.Center,
    playerBackground: Color = Color.Black,
    panelBackground: Color = MaterialTheme.colorScheme.surface.copy(alpha = 0x50 / 255f),
    panelContentColor: Color = MaterialTheme.colorScheme.onSurface,
    editorButtonColor: Color = MaterialTheme.colorScheme.primary,
    editorPanelModifier: Modifier = Modifier,
    editorPanelPadding: PaddingValues = PaddingValues(0.dp),
    controlPanelPadding: PaddingValues = PaddingValues(0.dp),
    sliderColors: PlayerSliderColors = PlayerSliderDefaults.colors(),
    sliderDimensions: PlayerSliderDimensions = PlayerSliderDefaults.dimensions,
    maskColors: CropMaskColors = CropMaskDefaults.colors(),
    onTap: ((Offset) -> Unit)? = null,
    onDoubleTap: ((Offset) -> Unit)? = null,
    onLongPress: ((Offset) -> Unit)? = null,
    onFlickVertical: ((Direction) -> Unit)? = null,
    onFlickHorizontal: ((Direction) -> Unit)? = null,
    flickThresholds: PlayerFlickThresholds = PlayerFlickDefaults.thresholds,
) {
    val controllerModel = model.playerControllerModel
    val showControlPanel by controllerModel.showControlPanel.collectAsStateWithLifecycle()
    val cropping by model.cropHandler.isCroppingNow.collectAsStateWithLifecycle(false)
    val currentSource by model.playerModel.currentSource.collectAsStateWithLifecycle()
    var showVolumePanel by rememberSaveable { mutableStateOf(false) }
    // 写真に切り替わったら音量パネルは閉じる
    LaunchedEffect(currentSource) {
        if (currentSource?.isPhoto == true) showVolumePanel = false
    }

    Box(modifier.clipToBounds()) {
        EditorPlayerHost(
            model,
            Modifier.fillMaxSize(),
            zoomState = zoomState,
            contentAlignment = contentAlignment,
            background = playerBackground,
            maskColors = maskColors,
            onTap = onTap,
            onDoubleTap = onDoubleTap,
            onLongPress = onLongPress,
            onFlickVertical = onFlickVertical,
            onFlickHorizontal = onFlickHorizontal,
            flickThresholds = flickThresholds,
        )
        AnimatedVisibility(
            visible = showPanels,
            modifier = Modifier.align(Alignment.TopEnd),
            enter = slideInVertically(tween(PANEL_ANIMATION_DURATION)) { -it },
            exit = slideOutVertically(tween(PANEL_ANIMATION_DURATION)) { -it },
        ) {
            EditorControlPanel(
                model,
                editorPanelModifier,
                background = panelBackground,
                contentColor = panelContentColor,
                buttonColor = editorButtonColor,
                contentPadding = editorPanelPadding,
            )
        }
        if (showVolumePanel) {
            // パネルの外をタップしたら閉じる
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(remember { MutableInteractionSource() }, indication = null) { showVolumePanel = false }
            )
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            if (showVolumePanel) {
                CompositionLocalProvider(LocalContentColor provides panelContentColor) {
                    VolumePanel(controllerModel, Modifier.padding(start = 50.dp, end = 50.dp, bottom = 20.dp).background(panelBackground))
                }
            }
            if (showControlPanel && !cropping) {
                AnimatedVisibility(
                    visible = showPanels,
                    enter = slideInVertically(tween(PANEL_ANIMATION_DURATION)) { it },
                    exit = slideOutVertically(tween(PANEL_ANIMATION_DURATION)) { it },
                ) {
                    ControlPanel(
                        controllerModel,
                        background = panelBackground,
                        contentColor = panelContentColor,
                        contentPadding = controlPanelPadding,
                        sliderColors = sliderColors,
                        sliderDimensions = sliderDimensions,
                        onVolumeClick = {
                            if (model.playerModel.currentSource.value?.isPhoto != true) {
                                showVolumePanel = true
                            }
                        },
                    )
                }
            }
        }
    }
}

private const val PANEL_ANIMATION_DURATION = 200
