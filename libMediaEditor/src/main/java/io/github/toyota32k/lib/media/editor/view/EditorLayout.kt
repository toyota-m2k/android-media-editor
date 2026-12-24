package io.github.toyota32k.lib.media.editor.view

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import io.github.toyota32k.utils.gesture.Direction
import kotlin.math.abs
import kotlin.math.min

/*
 * エディター画面の座標計算（状態を持たない純粋な計算）
 */

/**
 * 動画・画像を表示する領域の大きさ
 * @param size 回転する前の大きさ（この大きさで配置してから、回転する）
 * @param visualSize 回転した後の、見た目の大きさ
 */
internal data class EditorContentLayout(val size: Size, val visualSize: Size)

/**
 * 動画・画像を、縦横比を保って表示領域に収める大きさを求める。
 *
 * @param viewport 表示領域
 * @param source 動画・画像のサイズ。分からなければ null（表示領域いっぱいにする）
 * @param rotation 回転角（度。90 の倍数）
 * @param margin 動画・画像の周囲に確保する余白（切り抜きのハンドル用）。結果の大きさには、この余白を含む。
 */
internal fun fitContent(viewport: Size, source: Size?, rotation: Int, margin: Float): EditorContentLayout {
    if (viewport.width <= 0f || viewport.height <= 0f) return EditorContentLayout(Size.Zero, Size.Zero)
    val quarterTurn = abs(rotation % 180) != 0
    val visual = if (source == null || source.width <= 0f || source.height <= 0f) {
        viewport
    } else {
        val w = if (quarterTurn) source.height else source.width
        val h = if (quarterTurn) source.width else source.height
        val ratio = min(
            (viewport.width - margin * 2).coerceAtLeast(1f) / w,
            (viewport.height - margin * 2).coerceAtLeast(1f) / h,
        )
        Size(w * ratio + margin * 2, h * ratio + margin * 2)
    }
    return EditorContentLayout(if (quarterTurn) Size(visual.height, visual.width) else visual, visual)
}

/**
 * 拡大・スクロールの計算
 *
 * @param viewport 表示領域
 * @param content 拡大する前の、見た目の大きさ
 * @param contentCenter 拡大・スクロールする前の、コンテンツの中心（表示領域の中心からの位置）
 */
internal data class EditorZoomGeometry(val viewport: Size, val content: Size, val contentCenter: Offset) {
    /**
     * スクロール量を、コンテンツが表示領域から不必要にはみ出さない範囲に収める。
     * - 表示領域より大きい方向は、端が表示領域の内側に入らない範囲で動かせる。
     * - 表示領域に収まる方向は動かせない（拡大によって端がはみ出すときだけ、収まる位置にずらす）。
     */
    fun clampOffset(offset: Offset, scale: Float): Offset = Offset(
        clampAxis(offset.x, content.width * scale, viewport.width, contentCenter.x),
        clampAxis(offset.y, content.height * scale, viewport.height, contentCenter.y),
    )

    private fun clampAxis(offset: Float, size: Float, viewport: Float, center: Float): Float {
        val over = size - viewport
        val clamped = if (over < 1f) {
            val limit = (-over / 2f).coerceAtLeast(0f)
            center.coerceIn(-limit, limit) - center
        } else {
            (center + offset).coerceIn(-over / 2f, over / 2f) - center
        }
        // 浮動小数点の誤差で、拡大していないのにずれて見えないよう、微小なずれは 0 にする。
        // （Offset の等価比較はビット比較なので、-0.0 も 0.0 にしておく）
        return if (abs(clamped) < 0.5f) 0f else clamped
    }

    /**
     * 点 [centroid]（表示領域の左上からの位置）を中心に、scale を newScale に変え、pan だけ動かしたときのスクロール量
     */
    fun transform(offset: Offset, scale: Float, newScale: Float, centroid: Offset, pan: Offset): Offset {
        // centroid の下にあるコンテンツの点が、拡大後も centroid の下に来るようにする
        val pivot = centroid - Offset(viewport.width / 2f, viewport.height / 2f) - contentCenter
        return clampOffset((offset - pivot) * (newScale / scale) + pivot + pan, newScale)
    }
}

/**
 * フリックの判定結果
 * @param vertical true:縦、false:横
 * @param direction Start:上／左、End:下／右
 */
internal data class EditorFlick(val vertical: Boolean, val direction: Direction)

/**
 * 移動量と速度から、フリックかどうかを判定する（UtGestureInterpreter、PlayerHost と同じ判定）。
 * @return フリックでなければ null
 */
internal fun classifyFlick(delta: Offset, velocity: Offset, minDistance: Float, minVelocity: Float): EditorFlick? {
    val vertical = abs(delta.y) >= abs(delta.x)
    val distance = if (vertical) delta.y else delta.x
    val speed = if (vertical) velocity.y else velocity.x
    if (abs(distance) <= minDistance || abs(speed) <= minVelocity) return null
    return EditorFlick(vertical, if (distance > 0) Direction.End else Direction.Start)
}
