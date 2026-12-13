package edu.uconn.cpubuilder.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import edu.uconn.cpubuilder.App
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.core.components.Alu
import edu.uconn.cpubuilder.core.components.Catalog
import edu.uconn.cpubuilder.state.BoardEvent
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.Screen
import edu.uconn.cpubuilder.state.Selection
import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.board.lectureDatapathLayout
import edu.uconn.cpubuilder.board.wirePath
import java.io.File
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

private val boardOrigin = Offset(WorkbenchLayout.partsWidth.value, WorkbenchLayout.topBarHeight.value)

private fun boardPx(x: Float, y: Float) = Offset(boardOrigin.x + 16 * x, boardOrigin.y + 16 * y)

class WorkbenchTest {
    private val holder = BoardStateHolder()
    private val ui = WorkbenchUi()
    private val current = CurrentWorkspace()
    private val scene = ImageComposeScene(1400, 900, Density(1f)) { App(holder, ui, start = Screen.Sandbox, current = current) }
    private var clock = 0L

    @AfterTest
    fun close() = scene.close()

    private fun partRowPx(type: String): Offset {
        frame()
        return ui.partRowCenters.getValue(type)
    }

    private fun frame() = scene.render(clock.also { clock += 16_000_000 }).let { scene.render(clock) }

    private fun screenshot(name: String) {
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").writeBytes(frame().encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    private fun pointer(type: PointerEventType, at: Offset, secondary: Boolean = false, scroll: Float = 0f) {
        val down = type == PointerEventType.Press || (type == PointerEventType.Move && pressedNow)
        scene.sendPointerEvent(
            type, at, Offset(0f, scroll),
            buttons = PointerButtons(isPrimaryPressed = down && !secondary, isSecondaryPressed = down && secondary),
            button = if (type == PointerEventType.Press || type == PointerEventType.Release) {
                if (secondary) PointerButton.Secondary else PointerButton.Primary
            } else {
                null
            },
        )
        frame()
    }

    private var pressedNow = false

    private fun press(at: Offset, secondary: Boolean = false) {
        pointer(PointerEventType.Move, at)
        pressedNow = true
        pointer(PointerEventType.Press, at, secondary)
    }

    private fun moveTo(at: Offset, secondary: Boolean = false) = pointer(PointerEventType.Move, at, secondary)

    private fun release(at: Offset, secondary: Boolean = false) {
        pressedNow = false
        pointer(PointerEventType.Release, at, secondary)
    }

    private fun dragSteps(from: Offset, to: Offset, steps: Int = 8, midpoint: (() -> Unit)? = null) {
        press(from)
        for (i in 1..steps) {
            moveTo(from + (to - from) * (i.toFloat() / steps))
            if (i == steps / 2) midpoint?.invoke()
        }
    }

    private fun click(at: Offset, secondary: Boolean = false) {
        press(at, secondary)
        release(at, secondary)
    }

    private fun place(type: String, x: Int, y: Int) = holder.send(BoardEvent.PlaceComponent(type, Cell(x, y)))

    @Test
    fun `empty workbench`() {
        screenshot("empty-workbench")
        assertTrue(holder.state.value.placements.isEmpty())
    }

    @Test
    fun `lecture datapath`() {
        holder.send(BoardEvent.Load(lectureDatapathLayout()))
        ui.pan = Offset(10f, 10f)
        assertEquals(15, holder.state.value.placements.size)
        assertEquals(33, holder.state.value.wires.size)
        screenshot("lecture-datapath")
    }

    @Test
    fun `drag part onto board`() {
        val target = boardPx(20f, 14.5f)
        dragSteps(partRowPx("Alu"), target, midpoint = { screenshot("drag-part-onto-board") })
        assertTrue(holder.state.value.placements.isEmpty())
        release(target)
        val placed = holder.state.value.placements.values.single()
        assertTrue(placed.component is Alu)
        assertEquals(Cell(17, 10), placed.origin)
        assertEquals(Selection.Block(placed.id), holder.state.value.selection)
    }

    @Test
    fun `releasing a part off the board or on a block places nothing`() {
        place("Alu", 10, 10)
        dragSteps(partRowPx("Pc"), boardPx(12f, 14f))
        release(boardPx(12f, 14f))
        dragSteps(partRowPx("Pc"), Offset(100f, 700f))
        release(Offset(100f, 700f))
        assertEquals(1, holder.state.value.placements.size)
    }

    @Test
    fun `drag wire`() {
        place("RegisterFile", 5, 5)
        place("Alu", 25, 5)
        val from = boardPx(13f, 7f)
        val aluA = boardPx(25f, 7f)
        dragSteps(from, aluA, midpoint = { screenshot("drag-wire") })
        release(aluA)
        val wire = Wire(PortRef("registerFile1", "Read data 1"), PortRef("alu1", "A"))
        assertEquals(listOf(wire), holder.state.value.wires)

        dragSteps(boardPx(13f, 7f), boardPx(40f, 25f))
        release(boardPx(40f, 25f))
        assertEquals(1, holder.state.value.wires.size)

        dragSteps(boardPx(13f, 7f), boardPx(28f, 14f))
        release(boardPx(28f, 14f))
        assertEquals(1, holder.state.value.wires.size)
    }

    @Test
    fun `move block`() {
        place("Alu", 10, 10)
        dragSteps(boardPx(13f, 14f), boardPx(18f, 16f))
        screenshot("move-block")
        release(boardPx(18f, 16f))
        assertEquals(Cell(15, 12), holder.state.value.placements.getValue("alu1").origin)
        assertEquals(Selection.Block("alu1"), holder.state.value.selection)
    }

    @Test
    fun `escape cancels a drag in progress`() {
        place("Alu", 10, 10)
        dragSteps(boardPx(13f, 14f), boardPx(18f, 16f))
        ui.cancel()
        release(boardPx(18f, 16f))
        assertEquals(Cell(10, 10), holder.state.value.placements.getValue("alu1").origin)
    }

    private fun connectedPair() {
        place("RegisterFile", 5, 5)
        place("Alu", 25, 5)
        holder.send(BoardEvent.ConnectPorts(PortRef("registerFile1", "Read data 1"), PortRef("alu1", "A")))
    }

    @Test
    fun `right click deletes block`() {
        connectedPair()
        click(boardPx(9f, 12f), secondary = true)
        val state = holder.state.value
        assertNull(state.placements["registerFile1"])
        assertTrue(state.wires.isEmpty())
        assertNotNull(state.notice)
        screenshot("right-click-deletes-block")
    }

    @Test
    fun `right click deletes wire`() {
        connectedPair()
        val wire = holder.state.value.wires.single()
        val (a, b) = wirePath(holder.state.value.placements, wire).zipWithNext().maxBy { (p, q) -> abs(q.x - p.x) + abs(q.y - p.y) }
        click(boardPx((a.x + b.x) / 2f, (a.y + b.y) / 2f), secondary = true)
        assertTrue(holder.state.value.wires.isEmpty())
        assertEquals(2, holder.state.value.placements.size)
    }

    @Test
    fun `click selects and empty click deselects`() {
        connectedPair()
        click(boardPx(29f, 9f))
        assertEquals(Selection.Block("alu1"), holder.state.value.selection)
        screenshot("click-selects")
        val wire = holder.state.value.wires.single()
        val (a, b) = wirePath(holder.state.value.placements, wire).zipWithNext().maxBy { (p, q) -> abs(q.x - p.x) + abs(q.y - p.y) }
        click(boardPx((a.x + b.x) / 2f, (a.y + b.y) / 2f))
        assertEquals(Selection.Connection(wire), holder.state.value.selection)
        click(boardPx(50f, 30f))
        assertNull(holder.state.value.selection)
    }

    @Test
    fun `undo button restores a deleted block`() {
        place("Alu", 10, 10)
        click(boardPx(13f, 14f), secondary = true)
        assertTrue(holder.state.value.placements.isEmpty())
        click(Offset(WorkbenchLayout.buttonCenterX("Undo", false, 1400f), WorkbenchLayout.topBarHeight.value / 2))
        assertEquals(setOf("alu1"), holder.state.value.placements.keys)
    }

    @OptIn(InternalComposeUiApi::class)
    private fun ctrlZ() = KeyEvent(Key.Z, KeyEventType.KeyDown, isCtrlPressed = true)

    @Test
    fun `right press during a drag cancels it and deletes nothing`() {
        place("Alu", 10, 10)
        dragSteps(boardPx(13f, 14f), boardPx(18f, 16f))
        assertTrue(ui.gesture is Gesture.MoveBlock)
        press(boardPx(13f, 14f), secondary = true)
        assertEquals(setOf("alu1"), holder.state.value.placements.keys)
        assertEquals(Gesture.Idle, ui.gesture)
        release(boardPx(13f, 14f), secondary = true)
        assertEquals(Cell(10, 10), holder.state.value.placements.getValue("alu1").origin)
    }

    @Test
    fun `undo while dragging a just placed block removes it and survives the next frame`() {
        place("Alu", 10, 10)
        dragSteps(boardPx(13f, 14f), boardPx(18f, 16f))
        assertTrue(handleShortcut(ctrlZ(), checkNotNull(current.value)))
        assertTrue(holder.state.value.placements.isEmpty())
        assertEquals(Gesture.Idle, ui.gesture)
        frame()
        moveTo(boardPx(20f, 18f))
        release(boardPx(20f, 18f))
        assertTrue(holder.state.value.placements.isEmpty())
    }

    @Test
    fun `removing the source block mid wire drag cancels the drag`() {
        place("RegisterFile", 5, 5)
        place("Alu", 25, 5)
        dragSteps(boardPx(13f, 7f), boardPx(20f, 9f))
        assertTrue(ui.gesture is Gesture.Wiring)
        holder.send(BoardEvent.RemoveComponent("registerFile1"))
        frame()
        assertEquals(Gesture.Idle, ui.gesture)
        moveTo(boardPx(25f, 7f))
        release(boardPx(25f, 7f))
        assertTrue(holder.state.value.wires.isEmpty())
        assertEquals(setOf("alu1"), holder.state.value.placements.keys)
    }

    @Test
    fun `a gesture whose block vanished is not drawn even before it is cancelled`() {
        place("Alu", 10, 10)
        dragSteps(boardPx(13f, 14f), boardPx(18f, 16f))
        holder.send(BoardEvent.RemoveComponent("alu1"))
        assertEquals(Gesture.Idle, ui.live(holder.state.value))
        frame()
    }

    @Test
    fun `wheel zooms about the pointer`() {
        val at = boardPx(20f, 10f)
        val before = ui.transform(16f).toCell(at - boardOrigin)
        pointer(PointerEventType.Move, at)
        pointer(PointerEventType.Scroll, at, scroll = -3f)
        assertTrue(ui.zoom > 1f)
        val after = ui.transform(16f).toCell(at - boardOrigin)
        assertEquals(before.x, after.x, 0.01f)
        assertEquals(before.y, after.y, 0.01f)
    }
}
