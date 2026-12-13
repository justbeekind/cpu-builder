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
import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.board.pipelinedDatapathLayout
import edu.uconn.cpubuilder.core.machine.PipelineStatus
import edu.uconn.cpubuilder.game.level.LevelLoader
import edu.uconn.cpubuilder.game.progress.LevelProgress
import edu.uconn.cpubuilder.game.progress.SaveFile
import edu.uconn.cpubuilder.game.progress.SaveStore
import edu.uconn.cpubuilder.state.AppStateHolder
import edu.uconn.cpubuilder.state.BoardEvent
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.RUN_LIMIT
import edu.uconn.cpubuilder.state.RUN_LIMIT_NOTICE
import edu.uconn.cpubuilder.state.RunEvent
import edu.uconn.cpubuilder.state.RunStateHolder
import edu.uconn.cpubuilder.state.Screen
import edu.uconn.cpubuilder.state.SessionEvent
import edu.uconn.cpubuilder.ui.board.FIXED_PART_MESSAGE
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

private const val WIDTH = 1400
private const val HEIGHT = 900
private val DOCK_FROM_BOTTOM = WorkbenchLayout.dockHeight.value + WorkbenchLayout.statusStripHeight.value
private val BAR_Y = WorkbenchLayout.topBarHeight.value / 2

@OptIn(InternalComposeUiApi::class)
class ReviewFixesUiTest {
    private var scene: ImageComposeScene? = null
    private var clock = 0L
    private val current = CurrentWorkspace()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val store = SaveStore(Files.createTempDirectory("cpu-builder-review").resolve("save.json"))

    @AfterTest
    fun close() = scene?.close() ?: Unit

    private fun frame() = checkNotNull(scene).let { it.render(clock.also { clock += 16_000_000 }).let { _ -> it.render(clock) } }

    private fun screenshot(name: String) {
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").writeBytes(frame().encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    private fun click(at: Offset) {
        val scene = checkNotNull(scene)
        scene.sendPointerEvent(PointerEventType.Move, at)
        frame()
        for (type in listOf(PointerEventType.Press, PointerEventType.Release)) {
            scene.sendPointerEvent(type, at, buttons = PointerButtons(isPrimaryPressed = type == PointerEventType.Press), button = PointerButton.Primary)
            frame()
        }
    }

    // Mirrors Window(onKeyEvent): the shortcut handler sees only events that no focused node consumed.
    private fun send(event: KeyEvent) =
        (checkNotNull(scene).sendKeyEvent(event) || (current.value?.let { handleShortcut(event, it) } ?: false)).also { frame() }

    private fun ctrlZ() = KeyEvent(Key.Z, KeyEventType.KeyDown, isCtrlPressed = true)

    private fun type(text: String) {
        val source = javax.swing.JPanel()
        for (ch in text) {
            val typed = java.awt.event.KeyEvent(source, java.awt.event.KeyEvent.KEY_TYPED, 0L, 0, java.awt.event.KeyEvent.VK_UNDEFINED, ch)
            send(KeyEvent(Key.Unknown, KeyEventType.Unknown, codePoint = ch.code, nativeEvent = typed))
        }
    }

    private fun fromRight(label: String, level: Boolean = false) =
        Offset(WorkbenchLayout.buttonCenterX(label, level, WIDTH.toFloat()), BAR_Y)

    private val editor = Offset(300f, HEIGHT - DOCK_FROM_BOTTOM + WorkbenchLayout.dockTabHeight.value + 12f + 7f)

    private class Sandbox(val holder: BoardStateHolder, val run: RunStateHolder, val ui: WorkbenchUi)

    private fun sandbox(source: String? = null): Sandbox {
        val holder = BoardStateHolder()
        val ui = WorkbenchUi()
        val run = if (source != null) RunStateHolder(holder.state, scope, source, tick = { }) else RunStateHolder(holder.state, scope)
        scene = ImageComposeScene(WIDTH, HEIGHT, Density(1f)) { App(holder, ui, run, start = Screen.Sandbox, current = current) }
        frame()
        return Sandbox(holder, run, ui)
    }

    private fun focusEditor(ui: WorkbenchUi) {
        click(editor)
        assertTrue(ui.textFocused)
    }

    private val emptyBoard = Offset(700f, 200f)

    @Test
    fun `ctrl z while typing in the program editor leaves the board alone`() {
        val box = sandbox()
        box.holder.send(BoardEvent.PlaceComponent("Alu", Cell(10, 10)))
        focusEditor(box.ui)
        val before = box.run.state.value.source
        type("x")
        assertNotEquals(before, box.run.state.value.source)
        send(ctrlZ())
        assertEquals(setOf("alu1"), box.holder.state.value.placements.keys)
    }

    @Test
    fun `ctrl z with nothing focused still undoes the board`() {
        val box = sandbox()
        box.holder.send(BoardEvent.PlaceComponent("Alu", Cell(10, 10)))
        frame()
        assertFalse(box.ui.textFocused)
        send(ctrlZ())
        assertTrue(box.holder.state.value.placements.isEmpty())
    }

    @Test
    fun `ctrl z acts on the board again after the editor loses focus`() {
        val box = sandbox()
        box.holder.send(BoardEvent.PlaceComponent("Alu", Cell(10, 10)))
        focusEditor(box.ui)
        click(emptyBoard)
        assertFalse(box.ui.textFocused)
        send(ctrlZ())
        assertTrue(box.holder.state.value.placements.isEmpty())
    }

    @Test
    fun `a second add in the sandbox pipeline shows the sentence and stepping keeps working`() {
        val box = sandbox()
        box.holder.send(BoardEvent.Load(pipelinedDatapathLayout()))
        box.holder.send(BoardEvent.PlaceComponent("IfId", Cell(100, 100)))
        frame()
        val status = box.run.state.value.pipeline
        assertTrue(status is PipelineStatus.Incomplete)
        assertEquals(listOf("IF/ID"), status.duplicated.map { it.label })
        click(Offset(WorkbenchLayout.dockTabCenterX("Pipeline"), HEIGHT - DOCK_FROM_BOTTOM + 16f))
        click(fromRight("Step"))
        click(fromRight("Step"))
        assertEquals(2, box.run.state.value.cycle)
        assertFalse(box.run.state.value.halted)
        screenshot("pipeline-incomplete")
    }

    private val all = LevelLoader.loadAll()

    private fun levelSelect(problems: List<String> = emptyList(), height: Int = HEIGHT): AppStateHolder {
        store.save(SaveFile(all.associate { it.id to LevelProgress(completed = true) }))
        val app = AppStateHolder(all, store, problems = problems)
        scene = ImageComposeScene(WIDTH, height, Density(1f)) {
            App(app = app, scope = scope, io = Dispatchers.Unconfined, tick = { }, current = current)
        }
        frame()
        return app
    }

    private fun scrollDown() {
        val scene = checkNotNull(scene)
        scene.sendPointerEvent(PointerEventType.Move, Offset(700f, 500f))
        repeat(5) { scene.sendPointerEvent(PointerEventType.Scroll, Offset(700f, 500f), scrollDelta = Offset(0f, 1000f)) }
        frame()
    }

    @Test
    fun `scrolling the level list reaches the last era and opens its level`() {
        val short = 700
        val app = levelSelect(height = short)
        val perEra = all.groupingBy { it.era }.eachCount()
        val content = (1..6).sumOf { LevelSelectLayout.eraHeight(perEra[it] ?: 0, WIDTH) }
        val viewport = short - LevelSelectLayout.HEADER
        assertTrue(content > viewport)
        scrollDown()
        screenshot("level-select-bottom")
        val last = all.last { it.era == 6 }
        val index = all.filter { it.era == 6 }.indexOf(last)
        val center = LevelSelectLayout.cardCenter(6, index, perEra, WIDTH)
        click(Offset(center.x, center.y - (content - viewport)))
        assertEquals(Screen.Playing(last.id), app.state.value.screen)
    }

    @Test
    fun `level files that failed to load are listed at the bottom of the level select`() {
        levelSelect()
        scrollDown()
        val without = frame().encodeToData(EncodedImageFormat.PNG)!!.bytes.toList()
        scene!!.close()
        levelSelect(listOf("bad-level.json: the field `era` is missing"))
        scrollDown()
        val with = frame().encodeToData(EncodedImageFormat.PNG)!!.bytes.toList()
        assertNotEquals(without, with)
        screenshot("level-select-problems")
    }

    @Test
    fun `reset level in a level restores the prewiring and an endless loop stops at the run limit`() {
        val sum = all.first { it.id == "3-4-sum-array" }
        val app = levelSelect()
        click(LevelSelectLayout.cardCenter(3, all.filter { it.era == 3 }.indexOf(sum), all.groupingBy { it.era }.eachCount(), WIDTH).let { Offset(it.x, it.y) })
        assertEquals(Screen.Playing(sum.id), app.state.value.screen)
        val ws = checkNotNull(current.value)
        ws.session!!.send(edu.uconn.cpubuilder.state.SessionEvent.StartWork)
        frame()
        val start = ws.board.state.value
        assertEquals(42, start.wires.size)
        ws.board.send(BoardEvent.RemoveWire(start.wires.first()))
        frame()
        click(fromRight(WorkbenchLayout.RESET_LEVEL, level = true))
        assertEquals(start.wires, ws.board.state.value.wires)
        ws.run.send(RunEvent.LoadProgram("loop: beq x0, x0, loop"))
        click(fromRight(WorkbenchLayout.RUN, level = true))
        assertEquals(RUN_LIMIT, ws.run.state.value.cycle)
        assertEquals("Stopped after 2000 cycles. The program has not finished.", ws.run.state.value.notice)
        screenshot("reset-level-and-run-limit")
    }

    private fun openLevel(id: String): Pair<AppStateHolder, Workspace> {
        val level = all.first { it.id == id }
        val app = levelSelect()
        val index = all.filter { it.era == level.era }.indexOf(level)
        click(LevelSelectLayout.cardCenter(level.era, index, all.groupingBy { it.era }.eachCount(), WIDTH).let { Offset(it.x, it.y) })
        assertEquals(Screen.Playing(id), app.state.value.screen)
        val ws = checkNotNull(current.value)
        ws.session!!.send(SessionEvent.StartWork)
        frame()
        return app to ws
    }

    @Test
    fun `going back to the level select leaves no workspace for shortcuts or closing`() {
        val (app, ws) = openLevel("3-4-sum-array")
        assertTrue(current.value === ws)
        click(Offset(WorkbenchLayout.buttonCenterX(WorkbenchLayout.LEVELS, true, WIDTH.toFloat()), BAR_Y))
        assertEquals(Screen.LevelSelect, app.state.value.screen)
        assertEquals(null, current.value)
    }

    @Test
    fun `ctrl z works after a top bar click that follows typing in the program editor`() {
        val (_, ws) = openLevel("3-4-sum-array")
        click(Offset(300f, HEIGHT - DOCK_FROM_BOTTOM + 90f))
        assertTrue(ws.ui.textFocused)
        val start = ws.board.state.value
        ws.board.send(BoardEvent.RemoveWire(start.wires.first()))
        frame()
        click(fromRight(WorkbenchLayout.RESET_LEVEL, level = true))
        assertEquals(start.wires, ws.board.state.value.wires)
        assertFalse(ws.ui.textFocused)
        send(ctrlZ())
        assertEquals(start.wires.size - 1, ws.board.state.value.wires.size)
    }

    @Test
    fun `the board message stays on the board while the run notice moves to the status strip`() {
        val (_, ws) = openLevel("3-4-sum-array")
        ws.run.send(RunEvent.LoadProgram("loop: beq x0, x0, loop"))
        click(fromRight(WorkbenchLayout.RUN, level = true))
        assertEquals(RUN_LIMIT_NOTICE, ws.run.state.value.notice)
        ws.ui.message = FIXED_PART_MESSAGE
        screenshot("notices-stacked")
    }
}
