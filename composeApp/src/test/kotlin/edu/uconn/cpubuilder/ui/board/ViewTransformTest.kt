package edu.uconn.cpubuilder.ui.board

import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.board.Shapes
import androidx.compose.ui.geometry.Offset
import kotlin.test.Test
import kotlin.test.assertEquals

class ViewTransformTest {
    private fun assertClose(expected: Offset, actual: Offset) {
        assertEquals(expected.x, actual.x, 0.001f)
        assertEquals(expected.y, actual.y, 0.001f)
    }

    @Test
    fun `px to cell and back round trips under pan and zoom`() {
        val view = ViewTransform(Offset(37f, -12f), 1.7f, 16f)
        val px = Offset(400f, 250f)
        assertClose(px, view.toPx(view.toCell(px).x, view.toCell(px).y))
    }

    @Test
    fun `cell size is unit times zoom`() {
        val view = ViewTransform(Offset(10f, 20f), 2f, 16f)
        assertEquals(32f, view.cellPx)
        assertClose(Offset(10f + 3 * 32f, 20f + 2 * 32f), view.toPx(Cell(3, 2)))
        assertClose(Offset(3f, 2f), view.toCell(Offset(106f, 84f)))
    }

    @Test
    fun `zooming about a point keeps the cell under it fixed`() {
        val view = ViewTransform(Offset(50f, 30f), 1f, 16f)
        val point = Offset(300f, 200f)
        val cell = view.toCell(point)
        for (zoom in listOf(0.5f, 1.8f, 2.4f)) {
            assertClose(cell, view.zoomAbout(point, zoom).toCell(point))
        }
    }

    @Test
    fun `zoom is clamped to its range`() {
        val view = ViewTransform()
        assertEquals(ViewTransform.MAX_ZOOM, view.zoomAbout(Offset.Zero, 10f).zoom)
        assertEquals(ViewTransform.MIN_ZOOM, view.zoomAbout(Offset.Zero, 0.01f).zoom)
    }

    @Test
    fun `port stubs reach the outline`() {
        val alu = Shapes.of(edu.uconn.cpubuilder.core.components.Alu())
        assertEquals(1.125f, stubLength(alu, alu.anchor("ALU operation")), 0.001f)
        assertEquals(0f, stubLength(alu, alu.anchor("A")))
        assertEquals(0f, stubLength(alu, alu.anchor("ALU result")))
        val mux = Shapes.of(edu.uconn.cpubuilder.core.components.Mux())
        assertEquals(0f, stubLength(mux, mux.anchor("Select")))
        val control = Shapes.of(edu.uconn.cpubuilder.core.components.MainControl())
        assert(stubLength(control, control.anchor("Branch")) > 0f)
    }

    private val viewport = androidx.compose.ui.geometry.Size(900f, 600f)

    private val alu = edu.uconn.cpubuilder.core.components.Alu()

    private fun at(x: Int, y: Int, id: String = "a") = edu.uconn.cpubuilder.board.Placement(id, edu.uconn.cpubuilder.core.components.Alu(), Cell(x, y))

    @Test
    fun `a small board is zoomed in up to 2 and centred with nothing to fit being null`() {
        val placements = listOf(at(3, 3)) + (1 until SMALL_BOARD_BLOCKS).map { at(3, 3, "p$it") }
        val placement = placements.first()
        val view = fitPlacements(placements, viewport, 16f)!!
        assertEquals(FIT_MAX_ZOOM, view.zoom)
        val shape = Shapes.of(alu)
        val centre = view.toPx(3 + shape.width / 2f, 3 + shape.height / 2f)
        assertEquals(viewport.width / 2, centre.x, 0.01f)
        assertEquals(viewport.height / 2, centre.y, 0.01f)
        assertEquals(null, fitPlacements(emptyList(), viewport, 16f))
    }

    @Test
    fun `a board of fewer than 6 blocks opens no larger than 125 percent`() {
        val one = fitPlacements(listOf(at(3, 3)), viewport, 16f)!!
        assertEquals(SMALL_BOARD_FIT_MAX_ZOOM, one.zoom)
        val five = fitPlacements((1 until SMALL_BOARD_BLOCKS).map { at(3, 3, "p$it") }, viewport, 16f)!!
        assertEquals(SMALL_BOARD_FIT_MAX_ZOOM, five.zoom)
        val six = fitPlacements((0 until SMALL_BOARD_BLOCKS).map { at(3, 3, "p$it") }, viewport, 16f)!!
        assertEquals(FIT_MAX_ZOOM, six.zoom)
        val large = fitPlacements(listOf(at(0, 0), at(300, 120, "b")), viewport, 16f)!!
        assertEquals(ViewTransform.MIN_ZOOM, large.zoom, "a large board is still zoomed out as far as it needs")
    }

    @Test
    fun `a board that fills the viewport is zoomed in only until its 2 cell margin touches the edges`() {
        val shape = Shapes.of(alu)
        val placements = listOf(at(0, 0), at(30, 12, "b")) + (1..4).map { at(4 * it + 4, 2, "c$it") }
        val view = fitPlacements(placements, viewport, 16f)!!
        val width = 30 + shape.width + 4
        val height = 12 + shape.height + 4
        assertEquals(minOf(viewport.width / (width * 16f), viewport.height / (height * 16f), FIT_MAX_ZOOM), view.zoom, 0.0001f)
        val left = view.toPx(-2f, -2f)
        val right = view.toPx(30f + shape.width + 2, 12f + shape.height + 2)
        assertEquals(true, left.x >= -0.01f && left.y >= -0.01f && right.x <= viewport.width + 0.01f && right.y <= viewport.height + 0.01f)
        assertEquals(left.x, viewport.width - right.x, 0.01f)
        assertEquals(left.y, viewport.height - right.y, 0.01f)
    }

    @Test
    fun `the fit scales with the pixel size of a cell`() {
        val placements = listOf(at(3, 3))
        val one = fitPlacements(placements, viewport, 16f)!!
        val two = fitPlacements(placements, androidx.compose.ui.geometry.Size(viewport.width * 2, viewport.height * 2), 32f)!!
        assertEquals(one.zoom, two.zoom, 0.0001f)
        assertEquals(one.pan.x * 2, two.pan.x, 0.01f)
    }

    @Test
    fun `actual size is zoom 1 centred on the circuit`() {
        val view = actualSizeView(listOf(at(3, 3)), viewport, 16f)
        val shape = Shapes.of(alu)
        assertEquals(1f, view.zoom)
        val centre = view.toPx(3 + shape.width / 2f, 3 + shape.height / 2f)
        assertEquals(viewport.width / 2, centre.x, 0.01f)
        assertEquals(viewport.height / 2, centre.y, 0.01f)
        assertEquals(androidx.compose.ui.geometry.Offset(viewport.width / 2, viewport.height / 2), actualSizeView(emptyList(), viewport, 16f).pan)
    }

    @Test
    fun `refitting needs a fit, an untouched view and a change of more than the threshold`() {
        val fitted = androidx.compose.ui.geometry.Size(900f, 600f)
        fun refit(now: androidx.compose.ui.geometry.Size, touched: Boolean = false, from: androidx.compose.ui.geometry.Size? = fitted) = shouldRefit(from, now, touched, 8f)
        assertEquals(true, refit(androidx.compose.ui.geometry.Size(1000f, 600f)))
        assertEquals(true, refit(androidx.compose.ui.geometry.Size(900f, 580f)))
        assertEquals(false, refit(androidx.compose.ui.geometry.Size(905f, 604f)))
        assertEquals(false, refit(androidx.compose.ui.geometry.Size(1000f, 600f), touched = true))
        assertEquals(false, refit(androidx.compose.ui.geometry.Size(1000f, 600f), from = null))
        assertEquals(false, refit(androidx.compose.ui.geometry.Size.Zero))
    }

    @Test
    fun `a wide board is zoomed out until it fits`() {
        val placements = listOf(
            edu.uconn.cpubuilder.board.Placement("a", edu.uconn.cpubuilder.core.components.Alu(), Cell(3, 3)),
            edu.uconn.cpubuilder.board.Placement("b", edu.uconn.cpubuilder.core.components.Alu(), Cell(100, 20)),
        )
        val view = fitPlacements(placements, viewport, 16f)!!
        assertEquals(true, view.zoom < 1f)
        for (placement in placements) {
            val shape = Shapes.of(placement.component)
            val topLeft = view.toPx(placement.origin)
            val bottomRight = view.toPx(placement.origin.x + shape.width.toFloat(), placement.origin.y + shape.height.toFloat())
            assertEquals(true, topLeft.x >= 0f && topLeft.y >= 0f && bottomRight.x <= viewport.width && bottomRight.y <= viewport.height)
        }
    }
}
