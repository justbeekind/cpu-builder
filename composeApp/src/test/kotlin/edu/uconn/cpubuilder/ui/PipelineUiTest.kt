package edu.uconn.cpubuilder.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import edu.uconn.cpubuilder.App
import edu.uconn.cpubuilder.board.Shapes
import edu.uconn.cpubuilder.core.components.Pipelined
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.RunStateHolder
import edu.uconn.cpubuilder.state.Screen
import edu.uconn.cpubuilder.state.Selection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val WINDOW_WIDTH = 1400
private const val WINDOW_HEIGHT = 900
private val DOCK_FROM_BOTTOM = WorkbenchLayout.dockHeight.value + WorkbenchLayout.statusStripHeight.value
private val BAR_Y = WorkbenchLayout.topBarHeight.value / 2
private val boardOrigin = Offset(WorkbenchLayout.partsWidth.value, WorkbenchLayout.topBarHeight.value)

class PipelineUiTest {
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
            scene.sendPointerEvent(
                type, at,
                buttons = PointerButtons(isPrimaryPressed = type == PointerEventType.Press),
                button = PointerButton.Primary,
            )
            frame()
        }
    }

    private fun fromRight(label: String) = Offset(WorkbenchLayout.buttonCenterX(label, false, WINDOW_WIDTH.toFloat()), BAR_Y)

    private val loadButton get() = fromRight(WorkbenchLayout.LOAD)
    private val stepButton get() = fromRight("Step")
    private val pipelineTab = Offset(WorkbenchLayout.dockTabCenterX("Pipeline"), WINDOW_HEIGHT - DOCK_FROM_BOTTOM + 16f)
    private val registersTab = Offset(WorkbenchLayout.dockTabCenterX("Registers"), WINDOW_HEIGHT - DOCK_FROM_BOTTOM + 16f)

    private fun menuRow(row: Int) =
        Offset(WINDOW_WIDTH - WorkbenchLayout.loadMenuRowCenterFromRight(), WorkbenchLayout.loadMenuRowCenterY(row))

    private fun loadFromMenu(row: Int) {
        click(loadButton)
        click(menuRow(row))
    }

    private fun boardPx(x: Float, y: Float) = boardOrigin + ui.transform(16f).toPx(x, y)

    @Test
    fun `the load menu lists the four boards and closes on a click elsewhere`() {
        assertEquals(
            listOf("Lecture datapath", "Extended datapath", "Pipeline (no hazard logic)", "Pipeline with forwarding"),
            LOAD_OPTIONS.map { it.first },
        )
        click(loadButton)
        assertTrue(ui.loadMenuOpen)
        screenshot("load-menu")
        click(Offset(600f, 400f))
        assertFalse(ui.loadMenuOpen)
        assertTrue(holder.state.value.placements.isEmpty())
    }

    @Test
    fun `loading the pipeline from the menu zooms out to fit the board area`() {
        loadFromMenu(2)
        assertEquals(19, holder.state.value.placements.size)
        assertTrue(ui.zoom < 1f)
        assertAllBlocksInView()

        loadFromMenu(3)
        assertEquals(26, holder.state.value.placements.size)
        assertTrue(holder.state.value.wires.size > 100)
        assertTrue(ui.zoom < 1f)
        assertAllBlocksInView()

        loadFromMenu(0)
        assertEquals(15, holder.state.value.placements.size)
        assertTrue(ui.zoom > 0.9f)
    }

    private fun assertAllBlocksInView() {
        val bounds = ui.boardBounds
        for (placement in holder.state.value.placements.values) {
            val shape = Shapes.of(placement.component)
            val topLeft = boardPx(placement.origin.x.toFloat(), placement.origin.y.toFloat())
            val bottomRight = boardPx((placement.origin.x + shape.width).toFloat(), (placement.origin.y + shape.height).toFloat())
            assertTrue(topLeft.x >= bounds.left && topLeft.y >= bounds.top, "${placement.id} starts outside the board area")
            assertTrue(bottomRight.x <= bounds.right && bottomRight.y <= bounds.bottom, "${placement.id} ends outside the board area")
        }
    }

    @Test
    fun `stepping the forwarding pipeline fills in the pipeline tab`() {
        loadFromMenu(3)
        click(registersTab)
        assertTrue(runState.stages.isEmpty() || runState.cycle == 0)
        repeat(6) { click(stepButton) }
        assertEquals(6, runState.cycle)
        assertEquals(7, runState.stages.size)
        click(pipelineTab)
        screenshot("pipeline-diagram")
    }

    @Test
    fun `a selected pipeline register shows its value chips`() {
        loadFromMenu(3)
        repeat(4) { click(stepButton) }
        assertEquals(4, runState.cycle)
        val bar = holder.state.value.placements.getValue(Pipelined.ID_EX)
        val inside = boardPx(bar.origin.x + 1.5f, bar.origin.y + 8.5f)
        click(inside)
        assertEquals(Selection.Block(Pipelined.ID_EX), holder.state.value.selection)
        screenshot("pipeline-board")
    }
}
