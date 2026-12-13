package edu.uconn.cpubuilder.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import edu.uconn.cpubuilder.App
import edu.uconn.cpubuilder.ui.board.ViewTransform
import edu.uconn.cpubuilder.board.portCell
import edu.uconn.cpubuilder.encodeLevel
import edu.uconn.cpubuilder.game.bench.Score
import edu.uconn.cpubuilder.game.bench.Verdict
import edu.uconn.cpubuilder.game.level.Level
import edu.uconn.cpubuilder.game.level.LevelLoader
import edu.uconn.cpubuilder.game.progress.LevelProgress
import edu.uconn.cpubuilder.game.progress.SaveFile
import edu.uconn.cpubuilder.game.progress.SaveStore
import edu.uconn.cpubuilder.state.AppStateHolder
import edu.uconn.cpubuilder.state.Screen
import edu.uconn.cpubuilder.state.SessionEvent
import edu.uconn.cpubuilder.ui.frame.WindowChrome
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
import kotlin.test.assertIs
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

private val fakeChrome = WindowChrome(
    minimize = {}, toggleMaximize = {}, close = {}, maximized = { false },
    dragArea = { content -> Box { content() } },
)

class LevelsLookTest {
    private val store = SaveStore(Files.createTempDirectory("cpu-builder-levels-look").resolve("save.json"))
    private val all = LevelLoader.loadAll()
    private val window = Offset(WIDTH.toFloat(), HEIGHT.toFloat())
    private val current = CurrentWorkspace()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private var scene: ImageComposeScene? = null
    private var app = AppStateHolder(emptyList(), store)
    private var clock = 0L
    private var pressed = false

    private fun launch(levels: List<Level>, done: Int = 0, chrome: WindowChrome? = null) {
        store.save(
            SaveFile(
                levels.take(done).associate { it.id to LevelProgress(completed = true, best = Score(12 + 3 * it.era, 1.0 + it.era / 10.0, 2 + it.era)) },
            ),
        )
        app = AppStateHolder(levels, store)
        scene = ImageComposeScene(WIDTH, HEIGHT, Density(1f)) {
            App(app = app, scope = scope, io = Dispatchers.Unconfined, tick = { }, current = current, chrome = chrome)
        }
        frame()
    }

    @AfterTest
    fun close() {
        scene?.close()
    }

    private val ws get() = checkNotNull(current.value)
    private val board get() = ws.board.state.value
    private val session get() = ws.session!!.state.value

    /** The pixel tables here assume 16 px per cell with no pan, which is not where a level opens (fitted). */
    private fun defaultView() {
        ws.ui.apply(ViewTransform())
        frame()
    }

    private fun frame() = checkNotNull(scene).let { it.render(clock.also { clock += 16_000_000 }); it.render(clock) }

    private fun screenshot(name: String) {
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").writeBytes(frame().encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    private fun pointer(type: PointerEventType, at: Offset) {
        val down = type == PointerEventType.Press || (type == PointerEventType.Move && pressed)
        checkNotNull(scene).sendPointerEvent(
            type, at,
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

    private fun boardPx(x: Float, y: Float) = Offset(boardOrigin.x + 16 * x, boardOrigin.y + 16 * y)

    private fun portPx(id: String, port: String): Offset {
        val cell = portCell(board.placements.getValue(id), port)
        return boardPx(cell.x.toFloat(), cell.y.toFloat())
    }

    private fun wire(from: String, to: String) =
        drag(portPx(from.substringBefore('.'), from.substringAfter('.')), portPx(to.substringBefore('.'), to.substringAfter('.')))

    private fun partRow(type: String): Offset {
        frame()
        return ws.ui.partRowCenters.getValue(type)
    }

    private val firstCard = LevelSelectLayout.cardCenter(1, 0)
    private val startWork get() = ContractCardLayout.startWork(window)
    private val runTests = Offset(
        WIDTH - ContractPanelLayout.WIDTH + ContractPanelLayout.RUN_TESTS_X,
        HEIGHT - DOCK_FROM_BOTTOM - ContractPanelLayout.RUN_TESTS_FROM_BOTTOM,
    )
    private val showHint = Offset(
        WIDTH - ContractPanelLayout.WIDTH + ContractPanelLayout.HINT_X,
        HEIGHT - DOCK_FROM_BOTTOM - ContractPanelLayout.SMALL_FROM_BOTTOM,
    )
    private val levelsButton get() = Offset(WorkbenchLayout.buttonCenterX(WorkbenchLayout.LEVELS, true, WIDTH.toFloat()), BAR_Y)

    private fun startFetch() {
        click(firstCard)
        assertEquals(Screen.Playing("1-1-fetch"), app.state.value.screen)
        click(startWork)
        defaultView()
        assertFalse(session.contractOpen)
    }

    @Test
    fun `level select look`() {
        launch(all, done = 8)
        assertEquals(Screen.LevelSelect, app.state.value.screen)
        screenshot("look-level-select")
    }

    @Test
    fun `level select look inside the window frame`() {
        launch(all, done = 8, chrome = fakeChrome)
        screenshot("look-level-select-framed")
    }

    @Test
    fun `contract card look`() {
        launch(all)
        click(firstCard)
        assertTrue(session.contractOpen)
        screenshot("look-contract-card")
    }

    @Test
    fun `contract panel look after a failed run with a hint`() {
        launch(all)
        startFetch()
        click(runTests)
        assertIs<Verdict.Fail>(session.result?.verdict)
        click(showHint)
        assertEquals(1, session.hintsShown)
        screenshot("look-contract-panel-fail")
    }

    @Test
    fun `results look for a solved level`() {
        launch(all)
        startFetch()
        drag(partRow("Adder"), boardPx(34f, 6f))
        drag(partRow("Constant"), boardPx(34f, 16f))
        wire("pc.Out", "instructionMemory.Read address")
        wire("pc.Out", "adder1.A")
        wire("constant1.Out", "adder1.B")
        wire("adder1.Sum", "pc.In")
        click(runTests)
        assertIs<Verdict.Pass>(session.result?.verdict)
        assertTrue(session.completed)
        screenshot("look-results")
    }

    @Test
    fun `encode panel look`() {
        launch(listOf(encodeLevel()))
        click(firstCard)
        click(startWork)
        defaultView()
        ws.session!!.send(SessionEvent.EditAnswer(0, "0x003100B3"))
        ws.session!!.send(SessionEvent.CheckAnswer(0))
        ws.session!!.send(SessionEvent.EditAnswer(1, "sub x1, x2"))
        ws.session!!.send(SessionEvent.CheckAnswer(1))
        ws.session!!.send(SessionEvent.ShowHint)
        screenshot("look-encode")
    }

    @Test
    fun `a hovered primary segment is filled to the full height of the group`() {
        launch(all)
        startFetch()
        val run = Offset(WorkbenchLayout.buttonCenterX(WorkbenchLayout.RUN, true, WIDTH.toFloat()), BAR_Y)
        pointer(PointerEventType.Move, run)
        val bitmap = Bitmap.makeFromImage(frame())
        val x = (run.x - 38).toInt()
        val top = bitmap.getColor(x, (BAR_Y - 12).toInt())
        assertEquals(top, bitmap.getColor(x, BAR_Y.toInt()))
        assertEquals(top, bitmap.getColor(x, (BAR_Y + 12).toInt()))
    }

    @Test
    fun `journey from level select through a failed run and back`() {
        launch(all)
        assertEquals(Screen.LevelSelect, app.state.value.screen)
        click(firstCard)
        assertEquals(Screen.Playing("1-1-fetch"), app.state.value.screen)
        assertTrue(session.contractOpen)
        click(startWork)
        defaultView()
        assertFalse(session.contractOpen)
        click(runTests)
        assertIs<Verdict.Fail>(session.result?.verdict)
        assertEquals(Screen.Playing("1-1-fetch"), app.state.value.screen)
        click(levelsButton)
        assertEquals(Screen.LevelSelect, app.state.value.screen)
        assertFalse(store.load().levels.containsKey("1-1-fetch") && store.load().levels.getValue("1-1-fetch").completed)
    }
}
