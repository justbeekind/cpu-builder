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

    @Test
    fun `a small board needs no fitting`() {
        val placements = listOf(edu.uconn.cpubuilder.board.Placement("a", edu.uconn.cpubuilder.core.components.Alu(), Cell(3, 3)))
        assertEquals(null, fitPlacements(placements, viewport, 16f))
        assertEquals(null, fitPlacements(emptyList(), viewport, 16f))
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
