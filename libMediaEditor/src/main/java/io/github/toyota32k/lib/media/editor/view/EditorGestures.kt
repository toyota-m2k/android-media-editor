package io.github.toyota32k.lib.media.editor.view

import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import io.github.toyota32k.lib.player.compose.PlayerFlickThresholds

/**
 * エディター画面の拡大・スクロールの状態
 *
 * scale はコンテンツの中央を基準とする拡大率、offset はコンテンツの中央の移動量（ピクセル）。
 *
 * android-media-player-compose の PlayerZoomState は、PlayerHost 以外から表示領域を設定できないため、
 * エディター用に用意したもの。
 */
@Stable
class EditorZoomState(initialScale: Float = 1f, initialOffset: Offset = Offset.Zero, val minScale: Float = 1f, val maxScale: Float = 10f) {
    var scale by mutableFloatStateOf(initialScale)
        private set
    var offset by mutableStateOf(initialOffset)
        private set

    private var geometry = EditorZoomGeometry(Size.Zero, Size.Zero, Offset.Zero)

    val isZoomed: Boolean get() = scale != 1f || offset != Offset.Zero

    /** 拡大・スクロールをやめて、元の表示に戻す */
    fun reset() {
        scale = 1f
        offset = Offset.Zero
    }

    /** centroid（表示領域内の座標）を中心に zoomChange 倍し、pan だけ移動する */
    fun transform(centroid: Offset, pan: Offset, zoomChange: Float) {
        val newScale = (scale * zoomChange).coerceIn(minScale, maxScale)
        val newOffset = geometry.transform(offset, scale, newScale, centroid, pan)
        scale = newScale
        offset = newOffset
    }

    internal fun updateLayout(newGeometry: EditorZoomGeometry) {
        if (geometry == newGeometry) return
        geometry = newGeometry
        offset = newGeometry.clampOffset(offset, scale)
    }

    companion object {
        val Saver: Saver<EditorZoomState, *> = listSaver(
            save = { listOf(it.scale, it.offset.x, it.offset.y, it.minScale, it.maxScale) },
            restore = { EditorZoomState(it[0], Offset(it[1], it[2]), it[3], it[4]) },
        )
    }
}

@Composable
fun rememberEditorZoomState(minScale: Float = 1f, maxScale: Float = 10f): EditorZoomState =
    rememberSaveable(saver = EditorZoomState.Saver) { EditorZoomState(minScale = minScale, maxScale = maxScale) }

/** ピンチで拡大、ドラッグでスクロールする */
internal fun Modifier.editorZoomGestures(state: EditorZoomState): Modifier =
    pointerInput(state) {
        detectTransformGestures { centroid, pan, zoom, _ ->
            state.transform(centroid, pan, zoom)
        }
    }

/**
 * フリックを検出する。
 * - タップや拡大の処理を妨げないよう、イベントは消費せず Initial パスで観察するだけにする。
 * - 2 本指以上の操作（ピンチ）と、拡大中（ドラッグはスクロールになる）は無視する。
 */
internal fun Modifier.editorFlickGestures(state: EditorZoomState, thresholds: PlayerFlickThresholds, onFlick: (EditorFlick) -> Unit): Modifier =
    pointerInput(state, thresholds) {
        val minDistance = thresholds.minDistance.toPx()
        val minVelocity = thresholds.minVelocity.toPx()
        awaitPointerEventScope {
            while (true) {
                // 最初の指が触れるのを待つ
                var event = awaitPointerEvent(PointerEventPass.Initial)
                val down = event.changes.firstOrNull { it.pressed && !it.previousPressed } ?: continue
                val tracker = VelocityTracker()
                tracker.addPointerInputChange(down)
                var end = down.position
                var multiTouch = false
                // 指が離れるまで追跡する
                while (true) {
                    event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.count { it.pressed } > 1) multiTouch = true
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    tracker.addPointerInputChange(change)
                    end = change.position
                    if (!change.pressed) break
                }
                if (multiTouch || state.isZoomed) continue
                val v = tracker.calculateVelocity()
                classifyFlick(end - down.position, Offset(v.x, v.y), minDistance, minVelocity)?.let(onFlick)
            }
        }
    }
