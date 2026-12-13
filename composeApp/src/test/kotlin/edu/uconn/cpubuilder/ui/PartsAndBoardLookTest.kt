package edu.uconn.cpubuilder.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import edu.uconn.cpubuilder.App
import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.board.Shapes
import edu.uconn.cpubuilder.board.junctions
import edu.uconn.cpubuilder.board.lectureDatapathLayout
import edu.uconn.cpubuilder.board.portCell
import edu.uconn.cpubuilder.board.wirePaths
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.components.Alu
import edu.uconn.cpubuilder.core.components.Catalog
import edu.uconn.cpubuilder.game.level.LevelLoader
import edu.uconn.cpubuilder.game.progress.SaveStore
import edu.uconn.cpubuilder.state.AppStateHolder
import edu.uconn.cpubuilder.state.BoardEvent
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.RunEvent
import edu.uconn.cpubuilder.state.RunStateHolder
import edu.uconn.cpubuilder.state.Screen
import edu.uconn.cpubuilder.state.Selection
import edu.uconn.cpubuilder.ui.levels.ContractCardLayout
import edu.uconn.cpubuilder.ui.levels.LevelSelectLayout
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat

private const val W = 1400
private const val H = 900
private val origin = Offset(WorkbenchLayout.partsWidth.value, WorkbenchLayout.topBarHeight.value)

private fun boardPx(x: Float, y: Float) = Offset(origin.x + 16 * x, origin.y + 16 * y)

private fun red(c: Int) = (c shr 16) and 0xFF

private fun blue(c: Int) = c and 0xFF

class PartsAndBoardLookTest {
    private val holder = BoardStateHolder()
    private val ui = WorkbenchUi()
    private val run = RunStateHolder(holder.state, CoroutineScope(Dispatchers.Unconfined))
    private val scene = ImageComposeScene(W, H, Density(1f)) { App(holder, ui, run, start = Screen.Sandbox) }
    private var clock = 0L
    private var pressed = false

    @AfterTest
    fun close() = scene.close()

    private fun frame() = scene.render(clock.also { clock += 16_000_000 }).let { scene.render(clock) }

    private fun screenshot(name: String) {
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").writeBytes(frame().encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    private fun pointer(type: PointerEventType, at: Offset, scroll: Float = 0f) {
        val down = type == PointerEventType.Press || (type == PointerEventType.Move && pressed)
        scene.sendPointerEvent(
            type, at, Offset(0f, scroll),
            buttons = PointerButtons(isPrimaryPressed = down),
            button = if (type == PointerEventType.Press || type == PointerEventType.Release) PointerButton.Primary else null,
        )
        frame()
    }

    private fun click(at: Offset) {
        pointer(PointerEventType.Move, at)
        pressed = true
        pointer(PointerEventType.Press, at)
        pressed = false
        pointer(PointerEventType.Release, at)
    }

    private fun drag(from: Offset, to: Offset, steps: Int = 8) {
        pointer(PointerEventType.Move, from)
        pressed = true
        pointer(PointerEventType.Press, from)
        for (i in 1..steps) pointer(PointerEventType.Move, from + (to - from) * (i.toFloat() / steps))
        pressed = false
        pointer(PointerEventType.Release, to)
    }

    private fun pixel(at: Offset) = Bitmap.makeFromImage(frame()).getColor(at.x.toInt(), at.y.toInt())

    private fun rowCenter(part: String): Offset {
        frame()
        var scrolls = 0
        while (ui.partRowCenters.getValue(part).y > 600f && scrolls++ < 30) {
            pointer(PointerEventType.Scroll, Offset(100f, 300f), scroll = 3f)
        }
        return ui.partRowCenters.getValue(part)
    }

    @Test
    fun `sandbox parts list screenshot`() {
        screenshot("parts-sandbox")
        assertEquals(Catalog.parts.size, ui.partRowCenters.size)
    }

    @Test
    fun `lecture board after one step`() {
        holder.send(BoardEvent.Load(lectureDatapathLayout()))
        run.send(RunEvent.Step)
        screenshot("board-lecture")
    }

    @Test
    fun `selected block shows its card`() {
        holder.send(BoardEvent.Load(lectureDatapathLayout()))
        run.send(RunEvent.Step)
        val alu = holder.state.value.placements.values.first { it.component is Alu }
        val shape = Shapes.of(alu.component)
        click(boardPx(alu.origin.x + shape.width / 2f, alu.origin.y + shape.height / 2f))
        assertEquals(Selection.Block(alu.id), holder.state.value.selection)
        screenshot("board-selected")
    }

    @Test
    fun `a pipeline part can be scrolled to and dragged onto the board`() {
        val from = rowCenter("HazardUnit")
        assertTrue(from.y < (H - WorkbenchLayout.dockHeight.value - WorkbenchLayout.statusStripHeight.value))
        drag(from, boardPx(20f, 10f))
        val placed = holder.state.value.placements.values.single()
        assertEquals(Catalog.create("HazardUnit")!!.type, placed.component.type)
    }

    @Test
    fun `a branching output has a junction dot and connected inputs have none`() {
        holder.send(BoardEvent.PlaceComponent("Pc", Cell(3, 10)))
        holder.send(BoardEvent.PlaceComponent("Adder", Cell(16, 4)))
        holder.send(BoardEvent.PlaceComponent("Adder", Cell(16, 18)))
        fun connect(from: String, to: String) = holder.send(
            BoardEvent.ConnectPorts(
                PortRef(from.substringBefore('.'), from.substringAfter('.')),
                PortRef(to.substringBefore('.'), to.substringAfter('.')),
            ),
        )
        connect("pc1.Out", "adder1.A")
        connect("pc1.Out", "adder2.A")
        connect("adder1.Sum", "adder1.B")
        frame()
        val state = holder.state.value
        assertTrue(run.state.value.wiringErrors.isNotEmpty())
        val branches = junctions(wirePaths(state.placements, state.wires)).getValue(PortRef("pc1", "Out"))
        assertTrue(branches.isNotEmpty())
        for (branch in branches) {
            val dot = pixel(boardPx(branch.x.toFloat(), branch.y.toFloat()) + Offset(1f, 1f))
            assertTrue(red(dot) in 0x30..0x50 && blue(dot) in 0x50..0x68, "junction dot expected, got ${dot.toString(16)}")
        }

        val input = portCell(state.placements.getValue("adder2"), "A")
        val inputPixel = pixel(boardPx(input.x.toFloat(), input.y.toFloat()) + Offset(1f, 1f))
        assertTrue(red(inputPixel) < 0x30, "no dot on a connected input, got ${inputPixel.toString(16)}")
    }

    @Test
    fun `an unconnected port keeps its dot`() {
        holder.send(BoardEvent.PlaceComponent("Alu", Cell(10, 8)))
        val port = portCell(holder.state.value.placements.getValue("alu1"), "A")
        val at = boardPx(port.x.toFloat(), port.y.toFloat()) + ui.pan
        assertTrue(blue(pixel(at + Offset(1f, 0f))) > 0x90)
    }
}

class PartsLevelLookTest {
    private val store = SaveStore(Files.createTempDirectory("cpu-builder-look").resolve("save.json"))
    private val levels = LevelLoader.loadAll().filter { it.id == "1-1-fetch" }
    private val app = AppStateHolder(levels, store)
    private val current = CurrentWorkspace()
    private val scene = ImageComposeScene(W, H, Density(1f)) {
        App(app = app, scope = CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined, current = current)
    }
    private var clock = 0L

    @AfterTest
    fun close() = scene.close()

    private fun frame() = scene.render(clock.also { clock += 16_000_000 }).let { scene.render(clock) }

    private fun click(at: Offset) {
        scene.sendPointerEvent(PointerEventType.Move, at)
        frame()
        for (type in listOf(PointerEventType.Press, PointerEventType.Release)) {
            scene.sendPointerEvent(
                type, at, buttons = PointerButtons(isPrimaryPressed = type == PointerEventType.Press), button = PointerButton.Primary,
            )
            frame()
        }
    }

    @Test
    fun `wire level parts list shows counts`() {
        click(LevelSelectLayout.cardCenter(1, 0))
        click(ContractCardLayout.startWork(Offset(W.toFloat(), H.toFloat())))
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "parts-level.png").writeBytes(frame().encodeToData(EncodedImageFormat.PNG)!!.bytes)
        assertEquals(setOf("Adder", "Constant"), checkNotNull(current.value).ui.partRowCenters.keys)
    }
}
