package io.github.toyota32k.lib.media.editor.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CropMaskGeometryTest {
    // 余白 16 を除いて 200 x 100
    private fun geometry(sx: Float = 0f, sy: Float = 0f, ex: Float = 1f, ey: Float = 1f, padding: Float = 16f) =
        CropMaskGeometry(MaskCoreParams(sx, sy, ex, ey), 200f + padding * 2, 100f + padding * 2, padding)

    private fun assertParams(sx: Float, sy: Float, ex: Float, ey: Float, actual: MaskCoreParams) {
        val message = "expected ($sx, $sy, $ex, $ey) but $actual"
        assertEquals(message, sx, actual.rsx, 1e-4f)
        assertEquals(message, sy, actual.rsy, 1e-4f)
        assertEquals(message, ex, actual.rex, 1e-4f)
        assertEquals(message, ey, actual.rey, 1e-4f)
    }

    /** 見た目の縦横比（幅/高さ） */
    private fun aspectOf(p: MaskCoreParams) = (p.rex - p.rsx) * 200f / ((p.rey - p.rsy) * 100f)

    @Test
    fun maskPosition() {
        val g = geometry(0.25f, 0.5f, 0.75f, 1f)
        assertEquals(66f, g.sx, 1e-4f)
        assertEquals(66f, g.sy, 1e-4f)
        assertEquals(166f, g.ex, 1e-4f)
        assertEquals(116f, g.ey, 1e-4f)
    }

    @Test
    fun moveCorners() {
        assertParams(0.25f, 0.2f, 1f, 1f, geometry().moveLeftTop(66f, 36f, null))
        assertParams(0f, 0.2f, 0.75f, 1f, geometry().moveRightTop(166f, 36f, null))
        assertParams(0.25f, 0f, 1f, 0.6f, geometry().moveLeftBottom(66f, 76f, null))
        assertParams(0f, 0f, 0.75f, 0.6f, geometry().moveRightBottom(166f, 76f, null))
    }

    @Test
    fun outsideIsClampedToExactEdge() {
        // 端まで広げたら、誤差なく IDENTITY に戻る（切り抜きなしと判定される）
        val p = geometry(0.3f, 0.3f, 0.7f, 0.7f).moveLeftTop(-100f, -100f, null)
        val q = geometry(p.rsx, p.rsy, p.rex, p.rey).moveRightBottom(1000f, 1000f, null)
        assertTrue(q.isIdentity)
    }

    @Test
    fun maskIsNotSmallerThanMinimum() {
        // 最小サイズは 32px（幅 0.16、高さ 0.32）
        assertParams(0.84f, 0.68f, 1f, 1f, geometry().moveLeftTop(1000f, 1000f, null))
        assertParams(0f, 0f, 0.16f, 0.32f, geometry().moveRightBottom(-100f, -100f, null))
    }

    @Test
    fun smallMaskAtEdgeDoesNotThrow() {
        // 右下の端にある小さいマスクの右下を動かしても、例外にならず、画面の外にも出ない
        val g = geometry(0.95f, 0.95f, 1f, 1f)
        assertParams(0.95f, 0.95f, 1f, 1f, g.moveRightBottom(0f, 0f, null))
        assertParams(0f, 0f, 0.05f, 0.05f, geometry(0f, 0f, 0.05f, 0.05f).moveLeftTop(500f, 500f, null))
    }

    @Test
    fun aspectIsKeptForAllCorners() {
        for (aspect in listOf(4f / 3f, 16f / 9f, 3f / 4f, 9f / 16f)) {
            val g = geometry(0.1f, 0.1f, 0.9f, 0.9f)
            for (p in listOf(
                g.moveLeftTop(60f, 50f, aspect),
                g.moveRightTop(150f, 50f, aspect),
                g.moveLeftBottom(60f, 90f, aspect),
                g.moveRightBottom(150f, 90f, aspect),
            )) {
                assertEquals("$aspect $p", aspect, aspectOf(p), 0.01f)
                assertTrue("$p", p.rsx >= 0f && p.rsy >= 0f && p.rex <= 1f && p.rey <= 1f)
            }
        }
    }

    @Test
    fun aspectIsBasedOnWidth() {
        // 幅 100 に対して高さ 75（y の指定は使わない）
        assertParams(0f, 0f, 0.5f, 0.75f, geometry().moveRightBottom(116f, 20f, 4f / 3f))
    }

    @Test
    fun aspectIsBasedOnHeightWhenOverflow() {
        // 幅 200 に対する高さ 150 ははみ出すので、高さ 100 に対する幅 133.3 にする
        val p = geometry().moveRightBottom(216f, 116f, 4f / 3f)
        assertParams(0f, 0f, 0.66667f, 1f, p)
        // 左上を動かすときは、右下を固定する
        assertParams(0.33333f, 0f, 1f, 1f, geometry().moveLeftTop(16f, 16f, 4f / 3f))
    }

    @Test
    fun adjustAspect() {
        assertEquals(1f, aspectOf(geometry().adjustAspect(1f)), 0.001f)
        // 制約なしなら変わらない
        assertParams(0.1f, 0.2f, 0.3f, 0.4f, geometry(0.1f, 0.2f, 0.3f, 0.4f).adjustAspect(null))
        // 余白がなくても（画像のサイズで計算するとき）同じ結果になる
        assertParams(0f, 0f, 0.5f, 1f, geometry(padding = 0f).adjustAspect(1f))
    }

    @Test
    fun moveToKeepsSize() {
        val g = geometry(0.25f, 0.25f, 0.75f, 0.75f)
        assertParams(0.35f, 0.35f, 0.85f, 0.85f, g.moveTo(g.sx + 20f, g.sy + 10f))
        // はみ出すときは端に揃える
        assertParams(0f, 0f, 0.5f, 0.5f, g.moveTo(-100f, -100f))
        assertParams(0.5f, 0.5f, 1f, 1f, g.moveTo(1000f, 1000f))
        // 全体を選択しているときは動かない
        assertTrue(geometry().moveTo(50f, 50f).isIdentity)
    }

    @Test
    fun hitTest() {
        // マスクは (66, 66) - (166, 116)
        val g = geometry(0.25f, 0.5f, 0.75f, 1f)
        val min = 10f
        assertEquals(CropMaskHit.LeftTop, g.hitTest(60f, 60f, min))
        assertEquals(CropMaskHit.RightTop, g.hitTest(170f, 60f, min))
        assertEquals(CropMaskHit.LeftBottom, g.hitTest(60f, 120f, min))
        assertEquals(CropMaskHit.RightBottom, g.hitTest(170f, 120f, min))
        assertEquals(CropMaskHit.Move, g.hitTest(116f, 90f, min))
        assertEquals(CropMaskHit.None, g.hitTest(116f, 40f, min))
        // ハンドルの当たり判定の最小値
        assertEquals(CropMaskHit.None, g.hitTest(20f, 66f, min))
        assertEquals(CropMaskHit.LeftTop, g.hitTest(20f, 66f, 50f))
    }
}
