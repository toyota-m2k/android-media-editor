package io.github.toyota32k.lib.media.editor.view

import android.graphics.Bitmap
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import io.github.toyota32k.lib.media.editor.model.MediaEditorModel
import io.github.toyota32k.lib.player.compose.PlayerFlickDefaults
import io.github.toyota32k.lib.player.compose.PlayerFlickThresholds
import io.github.toyota32k.lib.player.compose.PlayerPhotoView
import io.github.toyota32k.lib.player.model.IPlayerModel
import io.github.toyota32k.lib.player.model.PlayerControllerModel
import io.github.toyota32k.utils.gesture.Direction
import kotlin.math.roundToInt
import io.github.toyota32k.lib.player.compose.R as PlayerComposeR

/**
 * 編集する動画・画像の表示領域
 *
 * android-media-player-compose の PlayerHost に、次の 2 つを加えたもの。
 * - 解像度を変更した画像の表示
 * - 切り抜き編集用のマスク（CropMaskView）
 *
 * 切り抜きの編集中は、拡大を元に戻し、ジェスチャ（拡大、タップ、フリック）を受け付けない。
 *
 * 引数の意味は PlayerHost と同じ。
 */
@Composable
fun EditorPlayerHost(
    model: MediaEditorModel,
    modifier: Modifier = Modifier,
    zoomState: EditorZoomState = rememberEditorZoomState(),
    contentAlignment: Alignment = Alignment.Center,
    background: Color = Color.Black,
    maskColors: CropMaskColors = CropMaskDefaults.colors(),
    onTap: ((Offset) -> Unit)? = null,
    onDoubleTap: ((Offset) -> Unit)? = null,
    onLongPress: ((Offset) -> Unit)? = null,
    onFlickVertical: ((Direction) -> Unit)? = null,
    onFlickHorizontal: ((Direction) -> Unit)? = null,
    flickThresholds: PlayerFlickThresholds = PlayerFlickDefaults.thresholds,
) {
    val playerModel = model.playerModel
    val player by playerModel.exoPlayer.collectAsStateWithLifecycle()
    val videoSize by playerModel.videoSize.collectAsStateWithLifecycle()
    val rotation by playerModel.rotation.collectAsStateWithLifecycle()
    val currentSource by playerModel.currentSource.collectAsStateWithLifecycle()
    val photoContent by playerModel.photoContent.collectAsStateWithLifecycle()
    val isLoading by playerModel.isLoading.collectAsStateWithLifecycle()
    val isError by playerModel.isError.collectAsStateWithLifecycle()
    val errorMessage by playerModel.errorMessage.collectAsStateWithLifecycle()
    val photoViewerOption by playerModel.photoViewerOption.collectAsStateWithLifecycle()
    val isPhoto = photoViewerOption.isEnabled && currentSource?.isPhoto == true

    val cropping by model.cropHandler.isCroppingNow.collectAsStateWithLifecycle(false)
    val cropImageModel = model.cropHandler.cropImageModel
    val isResolutionChanged by cropImageModel.isResolutionChanged.collectAsStateWithLifecycle(false)
    val scaledBitmap by cropImageModel.bitmapScaler.bitmap.collectAsStateWithLifecycle()

    // スナップショットの提供。モデルは弱参照で持つので、composition が参照を保持する
    val surfaceState = remember(playerModel) { EditorVideoSurfaceState(playerModel) }
    DisposableEffect(model, surfaceState) {
        model.playerControllerModel.exoPlayerSnapshotSource = surfaceState
        onDispose {
            if (model.playerControllerModel.exoPlayerSnapshotSource === surfaceState) {
                model.playerControllerModel.exoPlayerSnapshotSource = null
            }
        }
    }

    // ソースが変わったとき、切り抜きを始めたときは、拡大を元に戻す
    LaunchedEffect(currentSource) { zoomState.reset() }
    LaunchedEffect(cropping) { if (cropping) zoomState.reset() }

    // pointerInput を作り直さずに済むよう、コールバックは最新のものを参照する
    val currentOnFlickVertical by rememberUpdatedState(onFlickVertical)
    val currentOnFlickHorizontal by rememberUpdatedState(onFlickHorizontal)
    val flickEnabled = onFlickVertical != null || onFlickHorizontal != null
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnDoubleTap by rememberUpdatedState(onDoubleTap)
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    val hasDoubleTap = onDoubleTap != null
    val hasLongPress = onLongPress != null

    val gestures = if (cropping) Modifier else {
        Modifier
            .editorZoomGestures(zoomState)
            .then(
                if (flickEnabled) {
                    Modifier.editorFlickGestures(zoomState, flickThresholds) { flick ->
                        if (flick.vertical) currentOnFlickVertical?.invoke(flick.direction)
                        else currentOnFlickHorizontal?.invoke(flick.direction)
                    }
                } else Modifier
            )
            .pointerInput(hasDoubleTap, hasLongPress) {
                detectTapGestures(
                    onTap = { currentOnTap?.invoke(it) },
                    onDoubleTap = if (hasDoubleTap) ({ currentOnDoubleTap?.invoke(it) }) else null,
                    onLongPress = if (hasLongPress) ({ currentOnLongPress?.invoke(it) }) else null,
                )
            }
    }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(background)
            .clipToBounds()
            .then(gestures)
    ) {
        val padding = if (cropping) CropMaskDefaults.handleRadius else 0.dp
        val viewport = Size(
            (if (constraints.hasBoundedWidth) constraints.maxWidth else constraints.minWidth).toFloat(),
            (if (constraints.hasBoundedHeight) constraints.maxHeight else constraints.minHeight).toFloat(),
        )
        val content = fitContent(
            viewport,
            videoSize?.let { Size(it.width.toFloat(), it.height.toFloat()) },
            rotation,
            with(LocalDensity.current) { padding.toPx() },
        )
        // 回転後の見た目の大きさで配置を決める
        val visualPosition = contentAlignment.align(
            IntSize(content.visualSize.width.roundToInt(), content.visualSize.height.roundToInt()),
            IntSize(viewport.width.roundToInt(), viewport.height.roundToInt()),
            LocalLayoutDirection.current,
        )
        val contentCenter = Offset(visualPosition.x + content.visualSize.width / 2f, visualPosition.y + content.visualSize.height / 2f)
        zoomState.updateLayout(EditorZoomGeometry(viewport, content.visualSize, contentCenter - Offset(viewport.width / 2f, viewport.height / 2f)))

        Box(
            Modifier
                .layout { measurable, constraints ->
                    // 90度回転するときは、回転前の大きさが表示領域を超えることがあるので、制約を無視した大きさで測る
                    val w = content.size.width.roundToInt()
                    val h = content.size.height.roundToInt()
                    val placeable = measurable.measure(Constraints.fixed(w, h))
                    layout(constraints.constrainWidth(viewport.width.roundToInt()), constraints.constrainHeight(viewport.height.roundToInt())) {
                        placeable.place((contentCenter.x - w / 2f).roundToInt(), (contentCenter.y - h / 2f).roundToInt())
                    }
                }
                .graphicsLayer {
                    rotationZ = rotation.toFloat()
                    scaleX = zoomState.scale
                    scaleY = zoomState.scale
                    translationX = zoomState.offset.x
                    translationY = zoomState.offset.y
                },
        ) {
            val media = Modifier.fillMaxSize().padding(padding)
            // 動画の surface は常に配置しておき、写真のときは見えなくする（付け外しで黒画面にならないように）
            EditorVideoSurface(player, surfaceState, media.graphicsLayer { alpha = if (isPhoto) 0f else 1f })
            if (isPhoto) {
                PlayerPhotoView(playerModel, photoContent, media, model.playerControllerModel.okHttpClient)
                if (isResolutionChanged) {
                    // 解像度を変更した画像
                    RefBitmapImage(scaledBitmap, currentSource?.name, media)
                }
            }
            CropMaskView(model.cropHandler.maskViewModel, Modifier.fillMaxSize(), editable = cropping, padding = padding, colors = maskColors)
        }

        if (isLoading) {
            CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
        if (isError) {
            Text(
                text = errorMessage ?: stringResource(PlayerComposeR.string.player_compose_error),
                color = MaterialTheme.colorScheme.onError,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                    .padding(8.dp),
            )
        }
    }
}

private fun Constraints.constrainWidth(width: Int) = width.coerceIn(minWidth, maxWidth)
private fun Constraints.constrainHeight(height: Int) = height.coerceIn(minHeight, maxHeight)

/**
 * 動画の描画先（TextureView）を保持し、スナップショットを提供する。
 *
 * android-media-player-compose の PlayerVideoSurfaceState は、画面に表示している大きさでしか取得できない。
 * エディターでは、動画本来の解像度のスナップショットが必要なので、別に用意したもの。
 */
@Stable
private class EditorVideoSurfaceState(private val playerModel: IPlayerModel) : PlayerControllerModel.IScreenshotSource {
    var textureView: TextureView? by mutableStateOf(null)

    override suspend fun takeScreenshot(): Bitmap? {
        val view = textureView?.takeIf { it.isAvailable } ?: return null
        val size = playerModel.videoSize.value ?: return view.bitmap
        return view.getBitmap(size.width, size.height)
    }
}

@Composable
private fun EditorVideoSurface(player: Player?, state: EditorVideoSurfaceState, modifier: Modifier) {
    AndroidView(
        factory = { context -> TextureView(context).also { state.textureView = it } },
        onRelease = { if (state.textureView === it) state.textureView = null },
        modifier = modifier,
    )
    val view = state.textureView
    DisposableEffect(player, view) {
        if (player != null && view != null) {
            player.setVideoTextureView(view)
        }
        onDispose {
            if (player != null && view != null) {
                player.clearVideoTextureView(view)
            }
        }
    }
}
