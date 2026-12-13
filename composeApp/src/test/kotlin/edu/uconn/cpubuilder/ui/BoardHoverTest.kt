package edu.uconn.cpubuilder.ui

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import edu.uconn.cpubuilder.App
import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.board.Placement
import edu.uconn.cpubuilder.board.portCell
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.state.BoardEvent
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.Screen
import edu.uconn.cpubuilder.ui.board.HoverTarget
import edu.uconn.cpubuilder.ui.board.hoverTarget
import edu.uconn.cpubuilder.ui.theme.Palette
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap

private val boardOrigin = Offset(WorkbenchLayout.partsWidth.value, WorkbenchLayout.topBarHeight.value)

private fun boardPx(x: Float, y: Float) = Offset(boardOrigin.x + 16 * x, boardOrigin.y + 16 * y)

class BoardHoverTest {
    private val holder = BoardStateHolder()
    private val ui = WorkbenchUi()
    private val scene = ImageComposeScene(1400, 900, Density(1f)) { App(holder, ui, start = Screen.Sandbox) }
    private var clock = 0L
    private var writes = 0
    private val observer = Snapshot.registerApplyObserver { changed, _ ->
        writes += changed.count { it !is SnapshotStateMap<*, *> }
    }

    @AfterTest
    fun close() {
        observer.dispose()
        scene.close()
    }

    private fun frame() = scene.render(clock.also { clock += 16_000_000 }).let { scene.render(clock) }

    private fun move(at: Offset, pressed: Boolean = false) {
        scene.sendPointerEvent(PointerEventType.Move, at, buttons = PointerButtons(isPrimaryPressed = pressed))
        frame()
    }

    private fun place(type: String, x: Int, y: Int) = holder.send(BoardEvent.PlaceComponent(type, Cell(x, y)))

    private fun placement(id: String): Placement = holder.state.value.placements.getValue(id)

    @Test
    fun `moving within one empty cell or between empty cells writes no state`() {
        place("Alu", 30, 20)
        move(boardPx(3.1f, 3.2f))
        val settled = writes
        move(boardPx(3.3f, 3.4f))
        move(boardPx(8f, 5f))
        move(boardPx(12.5f, 9.5f))
        assertEquals(settled, writes)
        assertNull(ui.hover)
    }

    @Test
    fun `moving inside a block away from its ports keeps the same hover target`() {
        place("Alu", 10, 10)
        move(boardPx(12.2f, 13.5f))
        val target = ui.hover
        assertEquals(HoverTarget("alu1", null), target)
        val settled = writes
        move(boardPx(12.6f, 13.9f))
        move(boardPx(13.1f, 14.2f))
        assertEquals(settled, writes)
        assertEquals(target, ui.hover)
    }

    @Test
    fun `hovering a port shows its tooltip anchored to the port`() {
        place("Alu", 10, 10)
        val port = portCell(placement("alu1"), "A")
        move(boardPx(port.x + 0.2f, port.y - 0.1f))
        assertEquals(PortRef("alu1", "A"), ui.hover?.port)
        val anchor = boardPx(port.x.toFloat(), port.y.toFloat()) + Offset(12f, 14f)
        val bitmap = Bitmap.makeFromImage(frame())
        val inside = anchor + Offset(2f, 3f)
        assertEquals(Palette.bgPanel.toArgb(), bitmap.getColor(inside.x.toInt(), inside.y.toInt()))
    }

    @Test
    fun `the wiring preview follows the pointer to a new cell`() {
        place("RegisterFile", 5, 5)
        val out = portCell(placement("registerFile1"), "Read data 1")
        val start = boardPx(out.x.toFloat(), out.y.toFloat())
        move(start)
        scene.sendPointerEvent(PointerEventType.Press, start, buttons = PointerButtons(isPrimaryPressed = true), button = androidx.compose.ui.input.pointer.PointerButton.Primary)
        frame()
        move(boardPx(out.x + 6.2f, out.y + 2.1f), pressed = true)
        val first = (ui.gesture as Gesture.Wiring).target
        assertEquals(Cell(out.x + 6, out.y + 2), first.end)
        val settled = writes
        move(boardPx(out.x + 6.3f, out.y + 2.2f), pressed = true)
        assertEquals(first, (ui.gesture as Gesture.Wiring).target)
        move(boardPx(out.x + 10f, out.y + 4f), pressed = true)
        assertEquals(Cell(out.x + 10, out.y + 4), (ui.gesture as Gesture.Wiring).target.end)
        assertTrue(writes > settled)
    }

    @Test
    fun `hoverTarget reports the block and port under a position`() {
        place("Alu", 10, 10)
        val placements = holder.state.value.placements.values
        val port = portCell(placement("alu1"), "A")
        assertNull(hoverTarget(placements, 2f, 2f))
        assertEquals(HoverTarget("alu1", null), hoverTarget(placements, 12f, 13f))
        assertEquals(PortRef("alu1", "A"), hoverTarget(placements, port.x.toFloat(), port.y.toFloat())?.port)
    }
}
