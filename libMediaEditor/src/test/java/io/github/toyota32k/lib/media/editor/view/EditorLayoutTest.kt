package io.github.toyota32k.lib.media.editor.view

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import io.github.toyota32k.utils.gesture.Direction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EditorLayoutTest {
    private fun assertSize(w: Float, h: Float, actual: Size) {
        assertEquals("width of $actual", w, actual.width, 0.01f)
        assertEquals("height of $actual", h, actual.height, 0.01f)
    }

    private fun assertOffset(x: Float, y: Float, actual: Offset) {
        assertEquals("x of $actual", x, actual.x, 0.01f)
        assertEquals("y of $actual", y, actual.y, 0.01f)
    }

    // 縦長の画面
    private val viewport = Size(1000f, 2000f)

    @Test
    fun fitWithoutRotation() {
        val r = fitContent(viewport, Size(1920f, 1080f), 0, 0f)
        assertSize(1000f, 562.5f, r.size)
        assertSize(1000f, 562.5f, r.visualSize)
        assertEquals(r, fitContent(viewport, Size(1920f, 1080f), 180, 0f))
    }

    @Test
    fun fitWithQuarterTurn() {
        // 回転後の見た目が画面に収まる。回転前の幅は画面の幅を超えてよい
        for (rotation in listOf(90, 270, -90)) {
            val r = fitContent(viewport, Size(1920f, 1080f), rotation, 0f)
            assertSize(1000f, 1777.78f, r.visualSize)
            assertSize(1777.78f, 1000f, r.size)
        }
    }

    @Test
    fun fitWithMargin() {
        // 余白を除いた部分が、元の縦横比になる
        val r = fitContent(viewport, Size(1920f, 1080f), 0, 50f)
        assertSize(1000f, 900f * 1080f / 1920f + 100f, r.size)
        val q = fitContent(viewport, Size(1920f, 1080f), 90, 50f)
        assertSize(1000f, 900f * 1920f / 1080f + 100f, q.visualSize)
    }

    @Test
    fun fitWithoutSource() {
        assertSize(1000f, 2000f, fitContent(viewport, null, 0, 0f).size)
        assertSize(2000f, 1000f, fitContent(viewport, null, 90, 0f).size)
        assertSize(0f, 0f, fitContent(Size.Zero, Size(10f, 10f), 0, 0f).size)
    }

    private val zoom = EditorZoomGeometry(Size(1000f, 1000f), Size(1000f, 500f), Offset.Zero)

    @Test
    fun cannotScrollWithoutZoom() {
        assertEquals(Offset.Zero, zoom.transform(Offset.Zero, 1f, 1f, Offset(300f, 300f), Offset(-50f, -50f)))
        // 誤差でわずかに大きくなっていても動かない
        val g = EditorZoomGeometry(Size(1000f, 1000f), Size(1000.0001f, 500f), Offset.Zero)
        assertEquals(Offset.Zero, g.transform(Offset.Zero, 1f, 1f, Offset(300f, 300f), Offset(-50f, -50f)))
    }

    @Test
    fun scrollIsLimitedToContent() {
        // 2 倍：横は 2000 で ±500 動かせる。縦は 1000 でちょうど収まるので動かせない
        assertOffset(500f, 0f, zoom.clampOffset(Offset(900f, 900f), 2f))
        assertOffset(-500f, 0f, zoom.clampOffset(Offset(-900f, -900f), 2f))
        // 3 倍：縦は 1500 で ±250
        assertOffset(0f, 250f, zoom.clampOffset(Offset(0f, 900f), 3f))
    }

    @Test
    fun zoomAroundCentroid() {
        // 画面の中心を拡大すれば動かない
        assertEquals(Offset.Zero, zoom.transform(Offset.Zero, 1f, 2f, Offset(500f, 500f), Offset.Zero))
        // 左端を中心に拡大すると、左端が見えたままになる
        assertOffset(500f, 0f, zoom.transform(Offset.Zero, 1f, 2f, Offset(0f, 500f), Offset.Zero))
        // centroid の下の点は動かない
        val centroid = Offset(700f, 500f)
        val o = zoom.transform(Offset.Zero, 1f, 2f, centroid, Offset.Zero)
        assertEquals(700f - 500f, (700f - 500f) * 2f + o.x, 0.01f)
    }

    @Test
    fun topAlignedContentStaysInViewport() {
        // 上寄せ（中心は 250 上）
        val g = EditorZoomGeometry(Size(1000f, 1000f), Size(1000f, 500f), Offset(0f, -250f))
        assertEquals(Offset.Zero, g.clampOffset(Offset(10f, 10f), 1f))
        // 1.5 倍（高さ 750）にすると上が 125 はみ出すので、その分だけ下げる
        assertOffset(0f, 125f, g.clampOffset(Offset.Zero, 1.5f))
    }

    @Test
    fun flick() {
        assertEquals(EditorFlick(false, Direction.End), classifyFlick(Offset(200f, 50f), Offset(3000f, 0f), 100f, 2000f))
        assertEquals(EditorFlick(false, Direction.Start), classifyFlick(Offset(-200f, 50f), Offset(-3000f, 0f), 100f, 2000f))
        assertEquals(EditorFlick(true, Direction.End), classifyFlick(Offset(50f, 200f), Offset(0f, 3000f), 100f, 2000f))
        assertEquals(EditorFlick(true, Direction.Start), classifyFlick(Offset(50f, -200f), Offset(0f, -3000f), 100f, 2000f))
        assertNull(classifyFlick(Offset(90f, 0f), Offset(3000f, 0f), 100f, 2000f))
        assertNull(classifyFlick(Offset(200f, 0f), Offset(1000f, 0f), 100f, 2000f))
    }
}
