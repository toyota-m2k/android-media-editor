package io.github.toyota32k.lib.media.editor.model

import kotlin.math.max

/**
 * 切り抜きマスクのどこに触れたか
 */
internal enum class CropMaskHit {
    None,
    LeftTop,
    RightTop,
    LeftBottom,
    RightBottom,
    Move,
}

/**
 * 切り抜きマスクの座標計算（状態を持たない純粋な計算）
 *
 * [params] は、画像に対する割合（0.0～1.0）で表したマスクの範囲。
 * それを、画面上の矩形（幅 [rawWidth]、高さ [rawHeight]、周囲に [padding] の余白）に対応付ける。
 * 座標はすべて、余白を含めた矩形の左上を原点とするピクセル値。
 *
 * @param padding 周囲の余白（四隅のハンドルの半径に相当）
 */
internal data class CropMaskGeometry(
    val params: MaskCoreParams,
    val rawWidth: Float,
    val rawHeight: Float,
    val padding: Float,
) {
    // 余白を除いたサイズ
    val viewWidth: Float = (rawWidth - padding * 2).coerceAtLeast(1f)
    val viewHeight: Float = (rawHeight - padding * 2).coerceAtLeast(1f)

    // マスクが動ける範囲
    val minX: Float get() = padding
    val minY: Float get() = padding
    val maxX: Float get() = viewWidth + padding
    val maxY: Float get() = viewHeight + padding

    // マスクの位置
    val sx: Float get() = params.rsx * viewWidth + padding
    val sy: Float get() = params.rsy * viewHeight + padding
    val ex: Float get() = params.rex * viewWidth + padding
    val ey: Float get() = params.rey * viewHeight + padding

    /** マスクの幅・高さの最小値（ハンドルが重ならない大きさ） */
    val minMaskSize: Float get() = padding * 2

    // 最小サイズと画面の端の両方は守れないとき（小さいマスクを読み込んだときなど）は、画面の端を優先する
    private fun clampX(left: Boolean, x: Float): Float =
        if (left) x.coerceAtMost(ex - minMaskSize).coerceAtLeast(minX)
        else x.coerceAtLeast(sx + minMaskSize).coerceAtMost(maxX)

    private fun clampY(top: Boolean, y: Float): Float =
        if (top) y.coerceAtMost(ey - minMaskSize).coerceAtLeast(minY)
        else y.coerceAtLeast(sy + minMaskSize).coerceAtMost(maxY)

    // 端に揃えたときは、丸め誤差が出ないよう、ちょうど 0 または 1 にする
    private fun toRatioX(x: Float): Float = when {
        x <= minX -> 0f
        x >= maxX -> 1f
        else -> (x - padding) / viewWidth
    }

    private fun toRatioY(y: Float): Float = when {
        y <= minY -> 0f
        y >= maxY -> 1f
        else -> (y - padding) / viewHeight
    }

    private fun withCorner(left: Boolean, top: Boolean, x: Float, y: Float): MaskCoreParams {
        val rx = toRatioX(x)
        val ry = toRatioY(y)
        return MaskCoreParams(
            rsx = if (left) rx else params.rsx,
            rsy = if (top) ry else params.rsy,
            rex = if (left) params.rex else rx,
            rey = if (top) params.rey else ry,
        )
    }

    /**
     * 四隅のどれかを (x, y) に動かす。対角の隅は動かさない。
     *
     * @param aspect 縦横比（幅/高さ）。null なら制約なし。
     *   制約があるときは、幅を基準に高さを決め、高さがはみ出すときだけ高さを基準に幅を決める。
     *   （変化量の大きい方を基準にすると、操作中に基準が頻繁に切り替わって表示が安定しないため、幅を優先する）
     */
    private fun moveCorner(left: Boolean, top: Boolean, x: Float, y: Float, aspect: Float?): MaskCoreParams {
        val nx = clampX(left, x)
        if (aspect == null) {
            return withCorner(left, top, nx, clampY(top, y))
        }
        val height = (if (left) ex - nx else nx - sx) / aspect
        val ny = if (top) ey - height else sy + height
        if (ny in minY..maxY) {
            return withCorner(left, top, nx, clampY(top, ny))
        }
        val width = (if (top) ey - minY else maxY - sy) * aspect
        return withCorner(left, top, clampX(left, if (left) ex - width else sx + width), if (top) minY else maxY)
    }

    fun moveLeftTop(x: Float, y: Float, aspect: Float?): MaskCoreParams = moveCorner(left = true, top = true, x, y, aspect)
    fun moveRightTop(x: Float, y: Float, aspect: Float?): MaskCoreParams = moveCorner(left = false, top = true, x, y, aspect)
    fun moveLeftBottom(x: Float, y: Float, aspect: Float?): MaskCoreParams = moveCorner(left = true, top = false, x, y, aspect)
    fun moveRightBottom(x: Float, y: Float, aspect: Float?): MaskCoreParams = moveCorner(left = false, top = false, x, y, aspect)

    /**
     * マスクの大きさを変えずに、左上が (x, y) に来るように動かす。画面からはみ出すときは、端に揃える。
     */
    fun moveTo(x: Float, y: Float): MaskCoreParams {
        val rw = params.rex - params.rsx
        val rh = params.rey - params.rsy
        val rsx = ((x - padding) / viewWidth).coerceAtMost(1f - rw).coerceAtLeast(0f)
        val rsy = ((y - padding) / viewHeight).coerceAtMost(1f - rh).coerceAtLeast(0f)
        return MaskCoreParams(rsx, rsy, (rsx + rw).coerceAtMost(1f), (rsy + rh).coerceAtMost(1f))
    }

    /**
     * 右下の隅を動かして、縦横比を [aspect] に合わせる。
     */
    fun adjustAspect(aspect: Float?): MaskCoreParams =
        if (aspect == null) params else moveRightBottom(ex, ey, aspect)

    /**
     * (x, y) がマスクのどこに当たるかを調べる。
     * @param minHandleSize ハンドルの当たり判定の最小値（中心からの距離）
     */
    fun hitTest(x: Float, y: Float, minHandleSize: Float): CropMaskHit {
        val r = max(padding * 2, minHandleSize)
        fun near(hx: Float, hy: Float) = x in (hx - r)..(hx + r) && y in (hy - r)..(hy + r)
        return when {
            near(sx, sy) -> CropMaskHit.LeftTop
            near(ex, sy) -> CropMaskHit.RightTop
            near(sx, ey) -> CropMaskHit.LeftBottom
            near(ex, ey) -> CropMaskHit.RightBottom
            x in sx..ex && y in sy..ey -> CropMaskHit.Move
            else -> CropMaskHit.None
        }
    }
}
