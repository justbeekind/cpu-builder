package edu.uconn.cpubuilder.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import edu.uconn.cpubuilder.App
import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.game.level.LevelLoader
import edu.uconn.cpubuilder.game.progress.LevelProgress
import edu.uconn.cpubuilder.game.progress.SaveFile
import edu.uconn.cpubuilder.game.progress.SaveStore
import edu.uconn.cpubuilder.state.AppStateHolder
import edu.uconn.cpubuilder.state.BoardEvent
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.RunEvent
import edu.uconn.cpubuilder.state.RunStateHolder
import edu.uconn.cpubuilder.state.Screen
import edu.uconn.cpubuilder.state.SessionEvent
import edu.uconn.cpubuilder.ui.frame.WindowChrome
import edu.uconn.cpubuilder.ui.levels.LevelSelectLayout
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.EncodedImageFormat

private const val W = 1400
private const val H = 900
private val BAR_Y = WorkbenchLayout.topBarHeight.value / 2

private class Pointer(val scene: ImageComposeScene) {
    var clock = 0L

    fun frame() = scene.render(clock.also { clock += 16_000_000 }).let { scene.render(clock) }

    fun screenshot(name: String) {
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").writeBytes(frame().encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    fun click(at: Offset) {
        scene.sendPointerEvent(PointerEventType.Move, at)
        frame()
        for (type in listOf(PointerEventType.Press, PointerEventType.Release)) {
            scene.sendPointerEvent(type, at, buttons = PointerButtons(isPrimaryPressed = type == PointerEventType.Press), button = PointerButton.Primary)
            frame()
        }
    }

    fun bar(label: String, level: Boolean = false) = click(Offset(WorkbenchLayout.buttonCenterX(label, level, W.toFloat()), BAR_Y))
}

class ToolbarTest {
    private val holder = BoardStateHolder()
    private val ui = WorkbenchUi()
    private val run = RunStateHolder(holder.state, CoroutineScope(Dispatchers.Unconfined))
    private val pointer = Pointer(ImageComposeScene(W, H, Density(1f)) { App(holder, ui, run, start = Screen.Sandbox) })
    private val runState get() = run.state.value

    @AfterTest
    fun close() = pointer.scene.close()

    private fun loadLecture() {
        pointer.bar(WorkbenchLayout.LOAD)
        pointer.click(Offset(W - WorkbenchLayout.loadMenuRowCenterFromRight(), WorkbenchLayout.loadMenuRowCenterY(0)))
        assertEquals(15, holder.state.value.placements.size)
    }

    @Test
    fun `undo and redo`() {
        holder.send(BoardEvent.PlaceComponent("Alu", Cell(10, 10)))
        pointer.bar("Undo")
        assertTrue(holder.state.value.placements.isEmpty())
        pointer.bar("Redo")
        assertEquals(1, holder.state.value.placements.size)
        pointer.screenshot("toolbar-sandbox")
    }

    @Test
    fun `step moves the program counter and the status strip follows`() {
        loadLecture()
        assertEquals(0, runState.machine.pc)
        pointer.bar("Step")
        assertEquals(1, runState.cycle)
        assertEquals(4, runState.machine.pc)
        pointer.screenshot("status-strip-after-step")
        pointer.bar("Step back")
        assertEquals(0, runState.cycle)
        assertEquals(0, runState.machine.pc)
    }

    @Test
    fun `reset returns to cycle zero`() {
        loadLecture()
        pointer.bar("Step")
        pointer.bar("Step")
        assertEquals(2, runState.cycle)
        pointer.bar(WorkbenchLayout.RESTART)
        assertEquals(0, runState.cycle)
    }

    @Test
    fun `speed cycles`() {
        val before = runState.speed
        pointer.bar(WorkbenchLayout.SPEED)
        assertNotEquals(before, runState.speed)
    }

    @Test
    fun `run becomes pause`() {
        loadLecture()
        pointer.bar(WorkbenchLayout.RUN)
        assertTrue(runState.running)
        pointer.screenshot("toolbar-running")
        pointer.bar(WorkbenchLayout.RUN)
        assertFalse(runState.running)
    }

    @Test
    fun `halted program shows the halted readout`() {
        loadLecture()
        run.send(RunEvent.LoadProgram("add x1, x1, x1"))
        repeat(10) { if (!runState.halted) pointer.bar("Step") }
        assertTrue(runState.halted)
        pointer.screenshot("toolbar-halted")
    }

    @Test
    fun `clear board`() {
        loadLecture()
        pointer.bar(WorkbenchLayout.CLEAR_BOARD)
        assertTrue(holder.state.value.placements.isEmpty())
    }
}

class FramedToolbarTest {
    private val holder = BoardStateHolder()
    private val run = RunStateHolder(holder.state, CoroutineScope(Dispatchers.Unconfined))
    private val chrome = WindowChrome({}, {}, {}, { false }, { content -> Box { content() } })
    private val pointer = Pointer(ImageComposeScene(W, H, Density(1f)) { App(holder, WorkbenchUi(), run, start = Screen.Sandbox, chrome = chrome) })

    @AfterTest
    fun close() = pointer.scene.close()

    @Test
    fun `framed toolbar`() {
        holder.send(BoardEvent.Load(edu.uconn.cpubuilder.board.lectureDatapathLayout()))
        pointer.screenshot("toolbar-framed")
        assertEquals(15, holder.state.value.placements.size)
    }
}

class LevelToolbarTest {
    private val all = LevelLoader.loadAll()
    private val store = SaveStore(Files.createTempDirectory("cpu-builder-toolbar").resolve("save.json"))
    private val current = CurrentWorkspace()
    private val app = AppStateHolder(all, store.also { it.save(SaveFile(all.associate { l -> l.id to LevelProgress(completed = true) })) })
    private val pointer = Pointer(ImageComposeScene(W, H, Density(1f)) {
        App(app = app, scope = CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined, tick = { }, current = current)
    })

    @AfterTest
    fun close() = pointer.scene.close()

    private fun open(id: String): Workspace {
        val level = all.first { it.id == id }
        pointer.frame()
        pointer.click(LevelSelectLayout.cardCenter(level.era, all.filter { it.era == level.era }.indexOf(level), all.groupingBy { it.era }.eachCount(), W).let { Offset(it.x, it.y) })
        val ws = checkNotNull(current.value)
        ws.session!!.send(SessionEvent.StartWork)
        pointer.frame()
        return ws
    }

    @Test
    fun `reset level and run`() {
        val ws = open("3-4-sum-array")
        pointer.screenshot("toolbar-level")
        val start = ws.board.state.value
        ws.board.send(BoardEvent.RemoveWire(start.wires.first()))
        pointer.frame()
        pointer.bar(WorkbenchLayout.RESET_LEVEL, level = true)
        assertEquals(start.wires, ws.board.state.value.wires)
        ws.run.send(RunEvent.LoadProgram("add x1, x1, x1"))
        pointer.bar(WorkbenchLayout.RUN, level = true)
        assertTrue(ws.run.state.value.cycle > 0)
    }

    @Test
    fun `levels button leaves the level`() {
        open("3-4-sum-array")
        pointer.bar(WorkbenchLayout.LEVELS, level = true)
        assertEquals(Screen.LevelSelect, app.state.value.screen)
    }
}
