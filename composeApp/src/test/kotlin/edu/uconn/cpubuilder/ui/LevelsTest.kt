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
import edu.uconn.cpubuilder.board.portCell
import edu.uconn.cpubuilder.board.lectureDatapathLayout
import edu.uconn.cpubuilder.game.bench.Verdict
import edu.uconn.cpubuilder.game.level.LevelLoader
import edu.uconn.cpubuilder.game.progress.LevelProgress
import edu.uconn.cpubuilder.game.progress.SaveFile
import edu.uconn.cpubuilder.game.progress.SaveStore
import edu.uconn.cpubuilder.state.AppEvent
import edu.uconn.cpubuilder.state.AppStateHolder
import edu.uconn.cpubuilder.state.BoardEvent
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.RunEvent
import edu.uconn.cpubuilder.state.RunStateHolder
import edu.uconn.cpubuilder.state.Screen
import edu.uconn.cpubuilder.state.remaining
import edu.uconn.cpubuilder.ui.board.FIXED_PART_MESSAGE
import edu.uconn.cpubuilder.ui.board.LOCKED_PART_MESSAGE
import edu.uconn.cpubuilder.ui.board.ViewTransform
import edu.uconn.cpubuilder.ui.levels.ContractCardLayout
import edu.uconn.cpubuilder.ui.levels.ContractPanelLayout
import edu.uconn.cpubuilder.ui.levels.LevelSelectLayout
import edu.uconn.cpubuilder.ui.levels.ResultsLayout
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat

private const val WIDTH = 1400
private const val HEIGHT = 900
private val DOCK_FROM_BOTTOM = WorkbenchLayout.dockHeight.value + WorkbenchLayout.statusStripHeight.value
private val BAR_Y = WorkbenchLayout.topBarHeight.value / 2
private val boardOrigin = Offset(WorkbenchLayout.partsWidth.value, WorkbenchLayout.topBarHeight.value)

class LevelsTest {
    private val store = SaveStore(Files.createTempDirectory("cpu-builder-ui").resolve("save.json"))
    private val bundled = LevelLoader.loadAll()
    private val levels = bundled.filter { it.id == "1-1-fetch" || it.id == "3-4-sum-array" }
    private val window = Offset(WIDTH.toFloat(), HEIGHT.toFloat())
    private val current = CurrentWorkspace()
    private var app = AppStateHolder(levels, store)
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private var scene = newScene()
    private var clock = 0L
    private var pressed = false

    private fun newScene() = ImageComposeScene(WIDTH, HEIGHT, Density(1f)) {
        App(app = app, scope = scope, io = Dispatchers.Unconfined, current = current)
    }

    @AfterTest
    fun close() = scene.close()

    private val ws get() = checkNotNull(current.value)
    private val board get() = ws.board.state.value
    private val session get() = ws.session!!.state.value
    private val run get() = ws.run.state.value

    /** The pixel tables here assume 16 px per cell with no pan, which is not where a level opens (fitted). */
    private fun defaultView() {
        ws.ui.apply(ViewTransform())
        frame()
    }

    private fun frame() = scene.render(clock.also { clock += 16_000_000 }).let { scene.render(clock) }

    private fun screenshot(name: String) {
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").writeBytes(frame().encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    private fun pointer(type: PointerEventType, at: Offset, secondary: Boolean = false) {
        val down = type == PointerEventType.Press || (type == PointerEventType.Move && pressed)
        scene.sendPointerEvent(
            type, at,
            buttons = PointerButtons(isPrimaryPressed = down && !secondary, isSecondaryPressed = down && secondary),
            button = if (type == PointerEventType.Press || type == PointerEventType.Release) {
                if (secondary) PointerButton.Secondary else PointerButton.Primary
            } else {
                null
            },
        )
        frame()
    }

    private fun click(at: Offset, secondary: Boolean = false) {
        pointer(PointerEventType.Move, at)
        pressed = true
        pointer(PointerEventType.Press, at, secondary)
        pressed = false
        pointer(PointerEventType.Release, at, secondary)
    }

    private fun drag(from: Offset, to: Offset, steps: Int = 8) {
        pointer(PointerEventType.Move, from)
        pressed = true
        pointer(PointerEventType.Press, from)
        for (i in 1..steps) pointer(PointerEventType.Move, from + (to - from) * (i.toFloat() / steps))
        pressed = false
        pointer(PointerEventType.Release, to)
    }

    private fun boardPx(x: Float, y: Float) = Offset(boardOrigin.x + 16 * x, boardOrigin.y + 16 * y)

    private fun partRow(type: String): Offset {
        frame()
        return ws.ui.partRowCenters.getValue(type)
    }

    private fun portPx(id: String, port: String): Offset {
        val cell = portCell(board.placements.getValue(id), port)
        return boardPx(cell.x.toFloat(), cell.y.toFloat())
    }

    private fun wire(from: String, to: String) =
        drag(portPx(from.substringBefore('.'), from.substringAfter('.')), portPx(to.substringBefore('.'), to.substringAfter('.')))

    private val firstCard = LevelSelectLayout.cardCenter(1, 0)
    private val sumCard = LevelSelectLayout.cardCenter(3, 0, bundled.groupingBy { it.era }.eachCount())
    private val startWork get() = ContractCardLayout.startWork(window)
    private val runTests = Offset(
        WIDTH - ContractPanelLayout.WIDTH + ContractPanelLayout.RUN_TESTS_X,
        HEIGHT - DOCK_FROM_BOTTOM - ContractPanelLayout.RUN_TESTS_FROM_BOTTOM,
    )

    private fun openFetch() {
        click(firstCard)
        assertEquals(Screen.Playing("1-1-fetch"), app.state.value.screen)
    }

    private fun startFetchWork() {
        openFetch()
        click(startWork)
        defaultView()
        assertFalse(session.contractOpen)
    }

    private fun solveFetchByHand() {
        drag(partRow("Adder"), boardPx(34f, 6f))
        drag(partRow("Constant"), boardPx(34f, 16f))
        assertEquals(setOf("pc", "instructionMemory", "adder1", "constant1"), board.placements.keys)
        wire("pc.Out", "instructionMemory.Read address")
        wire("pc.Out", "adder1.A")
        wire("constant1.Out", "adder1.B")
        wire("adder1.Sum", "pc.In")
        assertEquals(4, board.wires.size)
    }

    @Test
    fun `level select shows both levels and the second is locked`() {
        frame()
        assertEquals(Screen.LevelSelect, app.state.value.screen)
        click(sumCard)
        assertEquals(Screen.LevelSelect, app.state.value.screen)
        click(firstCard)
        assertEquals(Screen.Playing("1-1-fetch"), app.state.value.screen)
        assertTrue(session.contractOpen)
        screenshot("contract-card")
    }

    @Test
    fun `level select fits the cards of all three eras`() {
        app = AppStateHolder(bundled, store)
        scene.close()
        scene = newScene()
        frame()
        assertEquals(Screen.LevelSelect, app.state.value.screen)
        screenshot("level-select")
    }

    @Test
    fun `the sandbox button opens the free board`() {
        click(LevelSelectLayout.sandboxCenter(WIDTH))
        assertEquals(Screen.Sandbox, app.state.value.screen)
        assertEquals(null, current.value?.session)
    }

    @Test
    fun `fetch level fails on the untouched board and rings the pc`() {
        startFetchWork()
        click(runTests)
        val verdict = assertIs<Verdict.Fail>(session.result?.verdict)
        assertEquals(setOf("pc"), session.result?.failedBlocks)
        assertEquals(verdict.cycle, run.cycle)
        screenshot("level-fail")
        val pc = board.placements.getValue("pc")
        val ring = frame().let { Bitmap.makeFromImage(it) }.getColor(
            (boardOrigin.x + 16 * (pc.origin.x - 0.5f)).toInt(),
            (boardOrigin.y + 16 * (pc.origin.y + Shapes.of(pc.component).height / 2f)).toInt(),
        )
        assertEquals(0xF2, (ring shr 16) and 0xFF)
        assertEquals(0x6D, (ring shr 8) and 0xFF)
    }

    @Test
    fun `fetch level passes with real drags and leads to the next level`() {
        startFetchWork()
        solveFetchByHand()
        click(runTests)
        assertIs<Verdict.Pass>(session.result?.verdict)
        assertTrue(session.completed)
        screenshot("level-pass")
        click(ResultsLayout.nextLevel(window))
        frame()
        assertEquals(Screen.Playing("3-4-sum-array"), app.state.value.screen)
        assertTrue(store.load().levels.getValue("1-1-fetch").completed)
        assertTrue(session.contractOpen)
    }

    @Test
    fun `keep building closes the results`() {
        startFetchWork()
        solveFetchByHand()
        click(runTests)
        click(ResultsLayout.keepBuilding(window))
        assertEquals(Screen.Playing("1-1-fetch"), app.state.value.screen)
        screenshot("level-keep-building")
        click(boardPx(10f, 3f))
        assertTrue(ws.board.state.value.selection == null)
    }

    @Test
    fun `a locked block ignores right click and a drag while its lock is closed`() {
        startFetchWork()
        val pc = board.placements.getValue("pc")
        val middle = boardPx(pc.origin.x + Shapes.of(pc.component).width / 2f, pc.origin.y + Shapes.of(pc.component).height / 2f)
        click(middle, secondary = true)
        assertEquals(setOf("pc", "instructionMemory"), board.placements.keys)
        assertEquals(FIXED_PART_MESSAGE, ws.ui.message)
        ws.ui.message = null
        drag(middle, middle + Offset(0f, 96f))
        assertEquals(Cell(3, 15), board.placements.getValue("pc").origin)
        assertEquals(LOCKED_PART_MESSAGE, ws.ui.message)
        assertFalse(board.canUndo)
        screenshot("locked-block")
    }

    @Test
    fun `a block with an open lock drags like any other and right click still cannot remove it`() {
        startFetchWork()
        ws.board.send(BoardEvent.ToggleLock("pc"))
        val pc = board.placements.getValue("pc")
        val middle = boardPx(pc.origin.x + Shapes.of(pc.component).width / 2f, pc.origin.y + Shapes.of(pc.component).height / 2f)
        ws.ui.message = null
        drag(middle, middle + Offset(0f, 96f))
        assertEquals(Cell(3, 21), board.placements.getValue("pc").origin)
        assertNull(ws.ui.message)
        click(middle + Offset(0f, 96f), secondary = true)
        assertTrue("pc" in board.placements)
        assertEquals(FIXED_PART_MESSAGE, ws.ui.message)
    }

    private fun rowBrightness(type: String): Long {
        val bitmap = Bitmap.makeFromImage(frame())
        var sum = 0L
        val centre = partRow(type).y.toInt()
        for (y in centre - 13..centre + 13) for (x in 0 until WorkbenchLayout.partsWidth.value.toInt()) {
            val c = bitmap.getColor(x, y)
            sum += ((c shr 16) and 0xFF) + ((c shr 8) and 0xFF) + (c and 0xFF)
        }
        return sum
    }

    @Test
    fun `the parts budget stops a second adder`() {
        startFetchWork()
        val before = rowBrightness("Adder")
        drag(partRow("Adder"), boardPx(34f, 6f))
        assertEquals(0, board.remaining("Adder"))
        assertTrue(rowBrightness("Adder") < before)
        drag(partRow("Adder"), boardPx(34f, 24f))
        assertEquals(setOf("pc", "instructionMemory", "adder1"), board.placements.keys)
        assertEquals(1, board.remaining("Constant"))
    }

    @Test
    fun `a program level passes with the solution`() {
        store.save(SaveFile(mapOf("1-1-fetch" to LevelProgress(completed = true))))
        app = AppStateHolder(levels, store)
        scene.close()
        scene = newScene()
        frame()
        click(sumCard)
        assertEquals(Screen.Playing("3-4-sum-array"), app.state.value.screen)
        click(startWork)
        defaultView()
        ws.run.send(RunEvent.LoadProgram(levels.first { it.id == "3-4-sum-array" }.program!!.solution))
        click(runTests)
        assertIs<Verdict.Pass>(session.result?.verdict)
        screenshot("program-level")
    }

    @Test
    fun `run button runs the sandbox program to the halt`() {
        val holder = BoardStateHolder()
        val run = RunStateHolder(holder.state, CoroutineScope(Dispatchers.Unconfined), tick = {})
        scene.close()
        scene = ImageComposeScene(WIDTH, HEIGHT, Density(1f)) { App(holder, WorkbenchUi(), run, start = Screen.Sandbox) }
        holder.send(BoardEvent.Load(lectureDatapathLayout()))
        frame()
        click(Offset(WorkbenchLayout.buttonCenterX(WorkbenchLayout.RUN, false, WIDTH.toFloat()), BAR_Y))
        assertTrue(run.state.value.halted)
        assertFalse(run.state.value.running)
        assertEquals(45, run.state.value.machine.registers!![9])
    }

    @Test
    fun `leaving a level saves the board`() {
        startFetchWork()
        drag(partRow("Adder"), boardPx(34f, 6f))
        click(Offset(WorkbenchLayout.buttonCenterX(WorkbenchLayout.LEVELS, true, WIDTH.toFloat()), BAR_Y))
        assertEquals(Screen.LevelSelect, app.state.value.screen)
        openFetch()
        assertTrue("adder1" in board.placements)
        assertNotNull(store.load().levels["1-1-fetch"]?.board)
    }

    @Test
    fun `back to levels reloads progress`() {
        app.send(AppEvent.OpenSandbox)
        frame()
        click(Offset(WorkbenchLayout.buttonCenterX(WorkbenchLayout.LEVELS, false, WIDTH.toFloat()), BAR_Y))
        assertEquals(Screen.LevelSelect, app.state.value.screen)
    }
}
