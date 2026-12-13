package edu.uconn.cpubuilder.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import edu.uconn.cpubuilder.App
import edu.uconn.cpubuilder.core.circuit.CircuitError
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.state.BoardEvent
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.Screen
import edu.uconn.cpubuilder.state.RunEvent
import edu.uconn.cpubuilder.state.RunStateHolder
import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.board.lectureDatapathLayout
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat

private const val WINDOW_WIDTH = 1400
private const val WINDOW_HEIGHT = 900
private val DOCK_FROM_BOTTOM = WorkbenchLayout.dockHeight.value + WorkbenchLayout.statusStripHeight.value
private val BAR_Y = WorkbenchLayout.topBarHeight.value / 2

class RunWorkbenchTest {
    private val holder = BoardStateHolder()
    private val ui = WorkbenchUi()
    private val run = RunStateHolder(holder.state, CoroutineScope(Dispatchers.Unconfined))
    private val scene = ImageComposeScene(WINDOW_WIDTH, WINDOW_HEIGHT, Density(1f)) { App(holder, ui, run, start = Screen.Sandbox) }
    private var clock = 0L

    @AfterTest
    fun close() = scene.close()

    private val runState get() = run.state.value

    private fun frame() = scene.render(clock.also { clock += 16_000_000 }).let { scene.render(clock) }

    private fun screenshot(name: String) {
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").writeBytes(frame().encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    private fun click(at: Offset) {
        scene.sendPointerEvent(PointerEventType.Move, at)
        frame()
        for (type in listOf(PointerEventType.Press, PointerEventType.Release)) {
            val pressed = type == PointerEventType.Press
            scene.sendPointerEvent(
                type, at,
                buttons = PointerButtons(isPrimaryPressed = pressed),
                button = PointerButton.Primary,
            )
            frame()
        }
    }

    private fun fromRight(label: String) = Offset(WorkbenchLayout.buttonCenterX(label, false, WINDOW_WIDTH.toFloat()), BAR_Y)

    private val loadButton get() = fromRight(WorkbenchLayout.LOAD)

    private fun loadFromMenu(row: Int) {
        click(loadButton)
        click(Offset(WINDOW_WIDTH - WorkbenchLayout.loadMenuRowCenterFromRight(), WorkbenchLayout.loadMenuRowCenterY(row)))
    }

    private fun loadLecture() = loadFromMenu(0)

    private fun loadExtended() = loadFromMenu(1)

    private val clearButton get() = fromRight("Clear board")
    private val stepButton get() = fromRight("Step")
    private val stepBackButton get() = fromRight("Step back")
    private val resetButton get() = fromRight(WorkbenchLayout.RESTART)
    private val undoButton = Offset(WorkbenchLayout.buttonCenterX("Undo", false, WINDOW_WIDTH.toFloat()), BAR_Y)
    private val registersTab = Offset(
        WorkbenchLayout.dockTabCenterX("Registers"),
        WINDOW_HEIGHT - DOCK_FROM_BOTTOM + 16f,
    )

    private fun place(type: String, x: Int, y: Int) = holder.send(BoardEvent.PlaceComponent(type, Cell(x, y)))

    private fun connect(from: String, to: String) = holder.send(
        BoardEvent.ConnectPorts(
            PortRef(from.substringBefore('.'), from.substringAfter('.')),
            PortRef(to.substringBefore('.'), to.substringAfter('.')),
        ),
    )

    @Test
    fun `load lecture datapath button`() {
        loadLecture()
        assertEquals(15, holder.state.value.placements.size)
        assertEquals(33, holder.state.value.wires.size)
        click(undoButton)
        assertTrue(holder.state.value.placements.isEmpty())
        assertTrue(holder.state.value.wires.isEmpty())
    }

    @Test
    fun `running lecture datapath`() {
        loadLecture()
        repeat(3) { click(stepButton) }
        assertEquals(3, runState.cycle)
        assertTrue(runState.values.isNotEmpty())
        screenshot("running-lecture-datapath")
    }

    @Test
    fun `run to end`() {
        loadLecture()
        val end = 4 * runState.program!!.words.size
        var clicks = 0
        while (runState.machine.pc != end && clicks++ < 100) click(stepButton)
        assertEquals(end, runState.machine.pc)
        assertEquals(45, runState.machine.registers!![9])
        assertEquals(45, runState.machine.memory!!.loadWord(0))

        val last = runState.cycle
        assertTrue(runState.halted)
        repeat(3) { click(stepButton) }
        assertEquals(last, runState.cycle)
        assertEquals(45, runState.machine.registers!![9])
        click(stepBackButton)
        assertEquals(last - 1, runState.cycle)
        click(resetButton)
        assertEquals(0, runState.cycle)
    }

    @Test
    fun `extended datapath runs addi loop`() {
        loadExtended()
        assertEquals(18, holder.state.value.placements.size)
        assertEquals(42, holder.state.value.wires.size)
        run.send(
            RunEvent.LoadProgram(
                """
                addi s2, x0, 10
                loop: add  s1, s1, s0
                      addi s0, s0, 1
                      bne  s0, s2, loop
                """.trimIndent(),
            ),
        )
        assertTrue(runState.wiringErrors.isEmpty())
        repeat(3) { click(stepButton) }
        assertEquals(3, runState.cycle)
        screenshot("extended-datapath")
        var clicks = 0
        while (!runState.halted && clicks++ < 100) click(stepButton)
        assertTrue(runState.halted)
        assertEquals(45, runState.machine.registers!![9])
    }

    @Test
    fun `registers tab`() {
        loadLecture()
        repeat(4) { click(stepButton) }
        click(registersTab)
        assertNotNull(runState.machine.registers)
        screenshot("registers-tab")
    }

    @Test
    fun `program error`() {
        loadLecture()
        val before = editorPixels()
        run.send(RunEvent.LoadProgram("add x1, x2, x32"))
        assertEquals(1, runState.assemblyErrors.single().line)
        assertNotEquals(before.toList(), editorPixels().toList())
        screenshot("program-error")
    }

    @Test
    fun `editor follows program text set from outside`() {
        loadLecture()
        run.send(RunEvent.LoadProgram("add x1, x2, x3"))
        val short = editorPixels()
        run.send(RunEvent.LoadProgram("add x1, x2, x3\nadd x4, x5, x6\nadd x7, x8, x9"))
        assertNotEquals(short.toList(), editorPixels().toList())
        run.send(RunEvent.LoadProgram("add x1, x2, x3"))
        assertEquals(short.toList(), editorPixels().toList())
    }

    private fun editorPixels(): IntArray {
        val bitmap = Bitmap.makeFromImage(frame())
        val x0 = 12
        val y0 = (WINDOW_HEIGHT - DOCK_FROM_BOTTOM + 44).toInt()
        return IntArray(600 * 60) { bitmap.getColor(x0 + it % 600, y0 + it / 600) }
    }

    @Test
    fun `unconnected shows question mark`() {
        place("RegisterFile", 5, 5)
        place("Alu", 25, 5)
        connect("registerFile1.Read data 1", "alu1.A")
        holder.send(BoardEvent.Select(edu.uconn.cpubuilder.state.Selection.Block("alu1")))
        click(stepButton)
        assertTrue(runState.values.keys.none { it.component == "alu1" })
        assertNull(runState.values[PortRef("registerFile1", "Read data 1")])
        screenshot("undefined-values")
    }

    @Test
    fun `wiring loop banner`() {
        place("Adder", 5, 5)
        place("Adder", 30, 5)
        connect("adder1.Sum", "adder2.A")
        connect("adder2.Sum", "adder1.A")
        assertTrue(runState.wiringErrors.single() is CircuitError.CombinationalLoop)
        click(stepButton)
        assertEquals(0, runState.cycle)
        val bitmap = Bitmap.makeFromImage(frame())
        val banner = bitmap.getColor(1000, WorkbenchLayout.topBarHeight.value.toInt())
        assertEquals(0xF2, (banner shr 16) and 0xFF)
        assertEquals(0x6D, (banner shr 8) and 0xFF)
        screenshot("wiring-error")
    }

    @Test
    fun `clear board`() {
        loadLecture()
        click(clearButton)
        assertTrue(holder.state.value.placements.isEmpty())
        assertFalse(holder.state.value.wires.isNotEmpty())
        click(undoButton)
        assertEquals(15, holder.state.value.placements.size)
        assertEquals(33, holder.state.value.wires.size)
    }
}
