package io.github.toyota32k.lib.media.editor.view

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.toyota32k.lib.media.editor.model.AspectMode
import io.github.toyota32k.lib.media.editor.model.CropMaskGeometry
import io.github.toyota32k.lib.media.editor.model.CropMaskHit
import io.github.toyota32k.lib.media.editor.model.CropMaskViewModel
import io.github.toyota32k.lib.media.editor.model.MaskCoreParams
import kotlin.math.roundToInt

/**
 * CropMaskView の色
 * @param mask 切り抜かれる範囲の外側を覆う色
 * @param frame 切り抜かれる範囲の枠
 */
@Immutable
data class CropMaskColors(
    val mask: Color,
    val frame: Color,
    val handleFill: Color,
    val handleStroke: Color,
)

object CropMaskDefaults {
    /** 四隅のハンドルの半径。マスクの周囲に、この余白を取る */
    val handleRadius: Dp = 16.dp

    @Composable
    fun colors(
        mask: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0xB0 / 255f),
        frame: Color = MaterialTheme.colorScheme.onSurface,
        handleFill: Color = MaterialTheme.colorScheme.primary,
        handleStroke: Color = MaterialTheme.colorScheme.primaryContainer,
    ) = CropMaskColors(mask, frame, handleFill, handleStroke)
}

private val MIN_TOUCH_SIZE = 36.dp
private val HANDLE_STROKE_WIDTH = 4.dp
private val HANDLE_EXCLUSION_SIZE = 48.dp

/**
 * 画像切り抜き用の矩形マスク。画像と同じ大きさ・位置に重ねて使う。
 *
 * @param padding 周囲の余白（＝四隅のハンドルの半径）。重ねる画像にも同じ余白を付けること。
 * @param editable true なら四隅にハンドルを表示し、ドラッグで範囲を変えられる。false ならマスクを表示するだけ。
 */
@Composable
fun CropMaskView(
    viewModel: CropMaskViewModel,
    modifier: Modifier = Modifier,
    editable: Boolean = true,
    padding: Dp = CropMaskDefaults.handleRadius,
    colors: CropMaskColors = CropMaskDefaults.colors(),
) {
    val params by viewModel.maskParams.collectAsStateWithLifecycle()
    val aspectMode by viewModel.aspectMode.collectAsStateWithLifecycle()

    // 縦横比が選ばれたら、いまのマスクをその縦横比に合わせる
    val requiredAspect = if (editable) aspectMode else AspectMode.FREE
    LaunchedEffect(viewModel, requiredAspect) {
        if (requiredAspect != AspectMode.FREE) viewModel.adjustAspect()
    }

    Box(
        modifier.pointerInput(viewModel, editable, padding) {
            if (!editable) return@pointerInput
            val pad = padding.toPx()
            val minTouchSize = MIN_TOUCH_SIZE.toPx()
            fun geometry() = CropMaskGeometry(viewModel.getParams(), size.width.toFloat(), size.height.toFloat(), pad)
            awaitEachGesture {
                val down = awaitFirstDown()
                val start = geometry()
                val hit = start.hitTest(down.position.x, down.position.y, minTouchSize)
                if (hit == CropMaskHit.None) return@awaitEachGesture
                down.consume()
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    if (change.positionChanged()) {
                        val (x, y) = change.position
                        val aspect = viewModel.aspectRatio
                        viewModel.setParams(
                            when (hit) {
                                CropMaskHit.LeftTop -> geometry().moveLeftTop(x, y, aspect)
                                CropMaskHit.RightTop -> geometry().moveRightTop(x, y, aspect)
                                CropMaskHit.LeftBottom -> geometry().moveLeftBottom(x, y, aspect)
                                CropMaskHit.RightBottom -> geometry().moveRightBottom(x, y, aspect)
                                else -> start.moveTo(start.sx + x - down.position.x, start.sy + y - down.position.y)
                            }
                        )
                    }
                    change.consume()
                }
            }
        }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val g = CropMaskGeometry(params, size.width, size.height, padding.toPx())
            // 切り抜かれる範囲の外側
            clipRect(g.sx, g.sy, g.ex, g.ey, ClipOp.Difference) {
                drawRect(colors.mask, Offset(g.minX, g.minY), Size(g.viewWidth, g.viewHeight))
            }
            // 枠
            drawRect(colors.frame, Offset(g.sx, g.sy), Size(g.ex - g.sx, g.ey - g.sy), style = Stroke(1.dp.toPx()))
            // 四隅のハンドル
            if (editable && g.padding > 0f) {
                val strokeWidth = HANDLE_STROKE_WIDTH.toPx()
                for (center in listOf(Offset(g.sx, g.sy), Offset(g.ex, g.sy), Offset(g.sx, g.ey), Offset(g.ex, g.ey))) {
                    drawCircle(colors.handleFill, g.padding, center)
                    drawCircle(colors.handleStroke, g.padding - strokeWidth / 2, center, style = Stroke(strokeWidth))
                }
            }
        }
        if (editable) {
            for (right in listOf(false, true)) for (bottom in listOf(false, true)) {
                HandleGestureExclusion(params, padding, right, bottom)
            }
        }
    }
}

/**
 * 画面端のハンドルのドラッグが、システムの「戻る」ジェスチャーにならないようにする。
 * 除外できる高さは画面の片側につき 200dp までなので、ハンドルの周囲だけを除外する。
 */
@Composable
private fun HandleGestureExclusion(params: MaskCoreParams, padding: Dp, right: Boolean, bottom: Boolean) {
    Box(
        Modifier
            .layout { measurable, constraints ->
                val g = CropMaskGeometry(params, constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), padding.toPx())
                val size = HANDLE_EXCLUSION_SIZE.roundToPx()
                val placeable = measurable.measure(Constraints.fixed(size, size))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    val x = if (right) g.ex else g.sx
                    val y = if (bottom) g.ey else g.sy
                    placeable.place((x - size / 2f).roundToInt(), (y - size / 2f).roundToInt())
                }
            }
            .systemGestureExclusion()
    )
}
