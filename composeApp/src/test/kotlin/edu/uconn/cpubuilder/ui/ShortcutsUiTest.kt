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
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import edu.uconn.cpubuilder.App
import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.board.lectureDatapathLayout
import edu.uconn.cpubuilder.board.pipelinedDatapathLayout
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.encodeLevel
import edu.uconn.cpubuilder.game.level.LevelLoader
import edu.uconn.cpubuilder.game.progress.LevelProgress
import edu.uconn.cpubuilder.game.progress.SaveFile
import edu.uconn.cpubuilder.game.progress.SaveStore
import edu.uconn.cpubuilder.state.AppEvent
import edu.uconn.cpubuilder.state.AppStateHolder
import edu.uconn.cpubuilder.state.BoardEvent
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.RUN_LIMIT_NOTICE
import edu.uconn.cpubuilder.state.RunEvent
import edu.uconn.cpubuilder.state.RunStateHolder
import edu.uconn.cpubuilder.state.SAVE_FAILED_NOTICE
import edu.uconn.cpubuilder.state.Screen
import edu.uconn.cpubuilder.state.Selection
import edu.uconn.cpubuilder.state.toBoardLayout
import edu.uconn.cpubuilder.state.SessionEvent
import edu.uconn.cpubuilder.ui.board.FIXED_PART_MESSAGE
import edu.uconn.cpubuilder.ui.levels.LevelSelectLayout
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

private const val WIDTH = 1400
private const val HEIGHT = 900
private val DOCK_FROM_BOTTOM = WorkbenchLayout.dockHeight.value + WorkbenchLayout.statusStripHeight.value
private const val LOOP = "loop: beq x0, x0, loop"

@OptIn(InternalComposeUiApi::class)
class ShortcutsUiTest {
    private var scene: ImageComposeScene? = null
    private var clock = 0L
    private val current = CurrentWorkspace()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val store = SaveStore(Files.createTempDirectory("cpu-builder-shortcuts").resolve("save.json"))
    private val window = Offset(WIDTH.toFloat(), HEIGHT.toFloat())
    private val bundled = LevelLoader.loadAll()

    @AfterTest
    fun close() = scene?.close() ?: Unit

    private fun frame() = checkNotNull(scene).let { it.render(clock.also { clock += 16_000_000 }).let { _ -> it.render(clock) } }

    private fun click(at: Offset) {
        val scene = checkNotNull(scene)
        scene.sendPointerEvent(PointerEventType.Move, at)
        frame()
        for (type in listOf(PointerEventType.Press, PointerEventType.Release)) {
            scene.sendPointerEvent(type, at, buttons = PointerButtons(isPrimaryPressed = type == PointerEventType.Press), button = PointerButton.Primary)
            frame()
        }
    }

    // Mirrors Window(onPreviewKeyEvent, onKeyEvent): the preview handler sees every event first, the shortcut handler only those no focused node consumed.
    private fun send(
        key: Key,
        ctrl: Boolean = false,
        shift: Boolean = false,
    ): Boolean {
        val event = KeyEvent(key, KeyEventType.KeyDown, isCtrlPressed = ctrl, isShiftPressed = shift)
        val preview = current.value?.let { handlePreviewShortcut(event, it) } ?: false
        val used = preview || checkNotNull(scene).sendKeyEvent(event) || (current.value?.let { handleShortcut(event, it) } ?: false)
        checkNotNull(scene).sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp, isCtrlPressed = ctrl, isShiftPressed = shift))
        return used.also { frame() }
    }

    private val ws get() = checkNotNull(current.value)
    private val ui get() = ws.ui
    private val board get() = ws.board.state.value
    private val run get() = ws.run.state.value
    private val session get() = ws.session!!.state.value

    private fun sandbox(source: String? = null, layout: Boolean = false) {
        val holder = BoardStateHolder()
        val run = if (source != null) RunStateHolder(holder.state, scope, source, tick = { }) else RunStateHolder(holder.state, scope, tick = { })
        scene = ImageComposeScene(WIDTH, HEIGHT, Density(1f)) { App(holder, WorkbenchUi(), run, start = Screen.Sandbox, current = current) }
        frame()
        if (layout) {
            ws.board.send(BoardEvent.Load(lectureDatapathLayout()))
            frame()
        }
    }

    private fun levels(vararg levels: edu.uconn.cpubuilder.game.level.Level, saves: SaveStore = store): AppStateHolder {
        val app = AppStateHolder(levels.toList(), saves)
        scene = ImageComposeScene(WIDTH, HEIGHT, Density(1f)) {
            App(app = app, scope = scope, io = Dispatchers.Unconfined, tick = { }, current = current)
        }
        frame()
        return app
    }

    private fun bundledLevel(id: String, started: Boolean = true, saves: SaveStore = store): AppStateHolder {
        store.save(SaveFile(bundled.associate { it.id to LevelProgress(completed = true) }))
        val app = levels(*bundled.toTypedArray(), saves = saves)
        app.send(AppEvent.OpenLevel(id))
        frame()
        if (started) ws.session!!.send(SessionEvent.StartWork)
        frame()
        return app
    }

    private fun twoEncodeLevels(): AppStateHolder {
        val app = levels(encodeLevel(), encodeLevel().copy(id = "test-encode-2"))
        click(LevelSelectLayout.cardCenter(1, 0))
        assertEquals(Screen.Playing("test-encode"), app.state.value.screen)
        return app
    }

    private fun solveEncode() {
        for ((i, answer) in listOf("0x003100B3", "add x1, x2, x3", "8").withIndex()) {
            ws.session!!.send(SessionEvent.EditAnswer(i, answer))
            ws.session!!.send(SessionEvent.CheckAnswer(i))
        }
        frame()
    }

    private fun dismissMarks(): List<SemanticsNode> {
        fun walk(node: SemanticsNode): List<SemanticsNode> =
            (if (node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Dismiss notice") == true) listOf(node) else emptyList()) +
                node.children.flatMap(::walk)
        return checkNotNull(scene).semanticsOwners.flatMap { walk(it.rootSemanticsNode) }.sortedBy { it.boundsInWindow.top }
    }

    private fun clickDismiss(index: Int = 0) {
        val mark = dismissMarks()[index].boundsInWindow
        assertTrue(mark.width >= 24f && mark.height >= 24f, "dismiss target is $mark")
        click(mark.center)
    }

    private val editor = Offset(300f, HEIGHT - DOCK_FROM_BOTTOM + WorkbenchLayout.dockTabHeight.value + 12f + 7f)

    private fun focusEditor() {
        click(editor)
        assertTrue(ui.textFocused)
    }

    private fun placeTwoAluAndRemoveFirst() {
        ws.board.send(BoardEvent.PlaceComponent("Alu", Cell(10, 10)))
        ws.board.send(BoardEvent.PlaceComponent("Alu", Cell(40, 10)))
        ws.board.send(BoardEvent.RemoveComponent("alu1"))
        frame()
        assertEquals("ALU removed", board.notice)
        assertEquals(Selection.Block("alu2"), board.selection)
    }

    // Load menu focus

    private fun focusedButtons(): List<String> {
        fun walk(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::walk)
        return checkNotNull(scene).semanticsOwners.flatMap { walk(it.rootSemanticsNode) }
            .filter { it.config.getOrNull(SemanticsProperties.Focused) == true }
            .map { it.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString { text -> text.text } }
    }

    private fun tabUntilFocused(label: String) {
        repeat(60) {
            if (focusedButtons() == listOf(label)) return
            send(Key.Tab)
        }
        error("focus never reached $label, it is on ${focusedButtons()}")
    }

    @Test
    fun `a load menu opened from the keyboard focuses its first row, the arrows move between rows and esc returns to Load`() {
        sandbox()
        tabUntilFocused("Load…")
        send(Key.Enter)
        assertTrue(ui.loadMenuOpen)
        frame()
        assertEquals(listOf(LOAD_OPTIONS[0].first), focusedButtons())
        send(Key.DirectionDown)
        assertEquals(listOf(LOAD_OPTIONS[1].first), focusedButtons())
        send(Key.DirectionUp)
        send(Key.DirectionUp)
        assertEquals(listOf(LOAD_OPTIONS.last().first), focusedButtons(), "up from the first row wraps to the last")
        send(Key.DirectionDown)
        assertEquals(listOf(LOAD_OPTIONS[0].first), focusedButtons())
        assertTrue(send(Key.Escape))
        assertFalse(ui.loadMenuOpen)
        frame()
        assertEquals(listOf("Load…"), focusedButtons())
    }

    @Test
    fun `a load menu opened with the pointer keeps focus where it was`() {
        sandbox()
        ui.loadMenuOpen = true
        frame()
        frame()
        assertEquals(emptyList(), focusedButtons())
    }

    @Test
    fun `a load menu row still picks its layout after a 2 px move between press and release`() {
        sandbox()
        ui.loadMenuOpen = true
        frame()
        val row = Offset(WIDTH - WorkbenchLayout.loadMenuRowCenterFromRight(), WorkbenchLayout.loadMenuRowCenterY(1))
        val scene = checkNotNull(scene)
        scene.sendPointerEvent(PointerEventType.Move, row)
        frame()
        scene.sendPointerEvent(PointerEventType.Press, row, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
        frame()
        scene.sendPointerEvent(PointerEventType.Move, row + Offset(2f, 1f), buttons = PointerButtons(isPrimaryPressed = true))
        frame()
        scene.sendPointerEvent(PointerEventType.Release, row + Offset(2f, 1f), button = PointerButton.Primary)
        frame()
        assertFalse(ui.loadMenuOpen)
        assertTrue(board.placements.isNotEmpty(), "the second layout was loaded")
    }

    // Esc chain

    @Test
    fun `esc cancels a gesture first and leaves everything else`() {
        sandbox()
        placeTwoAluAndRemoveFirst()
        ui.message = "note"
        ui.loadMenuOpen = true
        ui.gesture = Gesture.Pan(Offset.Zero, Offset.Zero)
        assertTrue(send(Key.Escape))
        assertEquals(Gesture.Idle, ui.gesture)
        assertTrue(ui.loadMenuOpen)
        assertEquals("note", ui.message)
        assertNotNull(board.notice)
        assertNotNull(board.selection)
    }

    @Test
    fun `esc cancels a part drag`() {
        sandbox()
        ui.partDrag = PartDrag("Alu", Offset(300f, 300f))
        assertTrue(send(Key.Escape))
        assertNull(ui.partDrag)
    }

    @Test
    fun `esc closes the load menu before touching notices or the selection`() {
        sandbox()
        placeTwoAluAndRemoveFirst()
        ui.loadMenuOpen = true
        assertTrue(send(Key.Escape))
        assertFalse(ui.loadMenuOpen)
        assertNotNull(board.notice)
        assertNotNull(board.selection)
    }

    @Test
    fun `esc dismisses the results card before the text focus`() {
        twoEncodeLevels()
        ws.session!!.send(SessionEvent.StartWork)
        solveEncode()
        assertTrue(session.solved && !ui.resultsDismissed)
        assertTrue(send(Key.Escape))
        assertTrue(ui.resultsDismissed)
    }

    @Test
    fun `esc closes the contract card`() {
        twoEncodeLevels()
        assertTrue(session.contractOpen)
        assertTrue(send(Key.Escape))
        assertFalse(session.contractOpen)
    }

    @Test
    fun `esc with the results card over the contract card closes only the results`() {
        twoEncodeLevels()
        solveEncode()
        assertTrue(session.contractOpen)
        assertTrue(send(Key.Escape))
        assertTrue(ui.resultsDismissed)
        assertTrue(session.contractOpen)
        assertTrue(send(Key.Escape))
        assertFalse(session.contractOpen)
    }

    @Test
    fun `esc while typing in the editor clears the focus and keeps notices and selection`() {
        sandbox()
        placeTwoAluAndRemoveFirst()
        ui.message = "note"
        focusEditor()
        assertTrue(send(Key.Escape))
        assertFalse(ui.textFocused)
        assertEquals("note", ui.message)
        assertNotNull(board.notice)
        assertNotNull(board.selection)
    }

    @Test
    fun `esc dismisses the notices and keeps the selection`() {
        sandbox()
        placeTwoAluAndRemoveFirst()
        ui.message = "note"
        assertTrue(send(Key.Escape))
        assertNull(ui.message)
        assertNull(board.notice)
        assertEquals(Selection.Block("alu2"), board.selection)
    }

    @Test
    fun `esc clears the selection last and then does nothing`() {
        sandbox()
        ws.board.send(BoardEvent.PlaceComponent("Alu", Cell(10, 10)))
        frame()
        assertTrue(send(Key.Escape))
        assertNull(board.selection)
        assertFalse(send(Key.Escape))
    }

    // Enter and scrim

    @Test
    fun `enter on the contract card starts work`() {
        twoEncodeLevels()
        assertTrue(send(Key.Enter))
        assertFalse(session.contractOpen)
    }

    @Test
    fun `enter on the results goes to the next level`() {
        val app = twoEncodeLevels()
        ws.session!!.send(SessionEvent.StartWork)
        solveEncode()
        assertTrue(send(Key.Enter))
        assertEquals(Screen.Playing("test-encode-2"), app.state.value.screen)
    }

    @Test
    fun `enter on the results of the last level presses the focused Next level, which goes back to the levels`() {
        val app = levels(encodeLevel())
        click(LevelSelectLayout.cardCenter(1, 0))
        ws.session!!.send(SessionEvent.StartWork)
        solveEncode()
        assertTrue(send(Key.Enter))
        assertEquals(Screen.LevelSelect, app.state.value.screen)
    }

    @Test
    fun `esc on the results of the last level keeps building`() {
        val app = levels(encodeLevel())
        click(LevelSelectLayout.cardCenter(1, 0))
        ws.session!!.send(SessionEvent.StartWork)
        solveEncode()
        assertTrue(send(Key.Escape))
        assertEquals(Screen.Playing("test-encode"), app.state.value.screen)
        assertTrue(ui.resultsDismissed)
    }

    @Test
    fun `clicking the scrim closes the contract card but clicking the card does not`() {
        twoEncodeLevels()
        click(window / 2f)
        assertTrue(session.contractOpen)
        click(Offset(30f, 30f))
        assertFalse(session.contractOpen)
    }

    @Test
    fun `clicking the scrim closes the results card but clicking the card does not`() {
        twoEncodeLevels()
        ws.session!!.send(SessionEvent.StartWork)
        solveEncode()
        click(window / 2f)
        assertFalse(ui.resultsDismissed)
        click(Offset(30f, 30f))
        assertTrue(ui.resultsDismissed)
    }

    @Test
    fun `a new verdict shows the dismissed results again`() {
        twoEncodeLevels()
        ws.session!!.send(SessionEvent.StartWork)
        solveEncode()
        send(Key.Escape)
        assertTrue(ui.resultsDismissed)
        ws.session!!.send(SessionEvent.EditAnswer(0, "0x0"))
        frame()
        solveEncode()
        assertFalse(ui.resultsDismissed)
    }

    // Delete

    @Test
    fun `delete and backspace remove the selected block`() {
        sandbox()
        ws.board.send(BoardEvent.PlaceComponent("Alu", Cell(10, 10)))
        frame()
        assertTrue(send(Key.Delete))
        assertTrue(board.placements.isEmpty())
        ws.board.send(BoardEvent.PlaceComponent("Alu", Cell(10, 10)))
        assertTrue(send(Key.Backspace))
        assertTrue(board.placements.isEmpty())
    }

    @Test
    fun `delete removes the selected wire`() {
        sandbox()
        ws.board.send(BoardEvent.PlaceComponent("RegisterFile", Cell(5, 5)))
        ws.board.send(BoardEvent.PlaceComponent("Alu", Cell(25, 5)))
        ws.board.send(BoardEvent.ConnectPorts(PortRef("registerFile1", "Read data 1"), PortRef("alu1", "A")))
        val wire = board.wires.single()
        ws.board.send(BoardEvent.Select(Selection.Connection(wire)))
        frame()
        assertTrue(send(Key.Delete))
        assertTrue(board.wires.isEmpty())
        assertEquals(2, board.placements.size)
    }

    @Test
    fun `delete on a locked block shows the fixed part message and removes nothing`() {
        bundledLevel("1-1-fetch")
        val count = board.placements.size
        ws.board.send(BoardEvent.Select(Selection.Block("pc")))
        frame()
        assertTrue(send(Key.Delete))
        assertEquals(count, board.placements.size)
        assertEquals(FIXED_PART_MESSAGE, ui.message)
    }

    @Test
    fun `L toggles the lock of the selected locked block`() {
        bundledLevel("1-1-fetch")
        ws.board.send(BoardEvent.Select(Selection.Block("pc")))
        frame()
        assertTrue(send(Key.L))
        assertTrue(board.placements.getValue("pc").lockOpen)
        assertTrue(send(Key.L))
        assertFalse(board.placements.getValue("pc").lockOpen)
    }

    @Test
    fun `L does nothing for an unlocked block no selection or the sandbox`() {
        bundledLevel("1-1-fetch")
        assertFalse(send(Key.L))
        ws.board.send(BoardEvent.PlaceComponent("Adder", Cell(60, 40)))
        frame()
        assertFalse(send(Key.L))
        assertFalse(board.placements.getValue("adder1").lockOpen)
        sandbox()
        ws.board.send(BoardEvent.PlaceComponent("Alu", Cell(10, 10)))
        frame()
        assertFalse(send(Key.L))
        assertFalse(board.placements.getValue("alu1").lockOpen)
    }

    @Test
    fun `L does nothing while a text field has focus`() {
        sandbox()
        ws.board.send(BoardEvent.Open(bundled.first { it.id == "1-1-fetch" }.toBoardLayout(), null))
        ws.board.send(BoardEvent.Select(Selection.Block("pc")))
        focusEditor()
        send(Key.L)
        assertFalse(board.placements.getValue("pc").lockOpen)
    }

    @Test
    fun `delete while the editor has focus leaves the board alone`() {
        sandbox()
        ws.board.send(BoardEvent.PlaceComponent("Alu", Cell(10, 10)))
        focusEditor()
        send(Key.Delete)
        assertEquals(setOf("alu1"), board.placements.keys)
    }

    // Run keys

    @Test
    fun `right arrow and F10 step, left arrow and shift F10 step back`() {
        sandbox(layout = true)
        assertTrue(send(Key.DirectionRight))
        assertEquals(1, run.cycle)
        assertTrue(send(Key.F10))
        assertEquals(2, run.cycle)
        assertTrue(send(Key.DirectionLeft))
        assertEquals(1, run.cycle)
        assertTrue(send(Key.F10, shift = true))
        assertEquals(0, run.cycle)
        assertFalse(send(Key.DirectionLeft))
    }

    @Test
    fun `space runs and ctrl r restarts the run`() {
        sandbox(LOOP, layout = true)
        assertTrue(send(Key.Spacebar))
        assertTrue(run.cycle > 0)
        assertTrue(send(Key.R, ctrl = true))
        assertEquals(0, run.cycle)
    }

    @Test
    fun `run keys do nothing when the toolbar buttons are disabled`() {
        sandbox("not an instruction")
        assertFalse(send(Key.DirectionRight))
        assertFalse(send(Key.F10))
        assertFalse(send(Key.Spacebar))
        assertFalse(send(Key.DirectionLeft))
        assertEquals(0, run.cycle)
    }

    @Test
    fun `run keys do nothing while the editor has focus`() {
        sandbox(layout = true)
        focusEditor()
        send(Key.DirectionRight)
        send(Key.F10)
        send(Key.R, ctrl = true)
        assertEquals(0, run.cycle)
        assertFalse(run.running)
    }

    @Test
    fun `ctrl enter runs the tests even while the editor has focus`() {
        bundledLevel("3-4-sum-array")
        click(Offset(300f, HEIGHT - DOCK_FROM_BOTTOM + 90f))
        assertTrue(ui.textFocused)
        assertNull(session.result)
        assertTrue(send(Key.Enter, ctrl = true))
        assertNotNull(session.result)
    }

    @Test
    fun `ctrl enter does nothing in the sandbox`() {
        sandbox()
        assertFalse(send(Key.Enter, ctrl = true))
    }

    // Focus

    @Test
    fun `clicking a dock tab clears the editor focus`() {
        sandbox()
        focusEditor()
        click(Offset(WorkbenchLayout.dockTabCenterX("Registers"), HEIGHT - DOCK_FROM_BOTTOM + 16f))
        assertFalse(ui.textFocused)
    }

    @Test
    fun `clicking the status strip clears the editor focus`() {
        sandbox()
        focusEditor()
        click(Offset(700f, HEIGHT - 8f))
        assertFalse(ui.textFocused)
    }

    @Test
    fun `clicking inside the editor keeps its focus`() {
        sandbox()
        focusEditor()
        click(editor + Offset(20f, 0f))
        assertTrue(ui.textFocused)
    }

    // Undo chips

    @Test
    fun `clear board shows an undo chip and undo brings the blocks back`() {
        sandbox()
        ws.board.send(BoardEvent.PlaceComponent("Alu", Cell(10, 10)))
        ws.board.send(BoardEvent.Clear)
        frame()
        assertEquals("Board cleared", board.notice)
        send(Key.Z, ctrl = true)
        assertEquals(setOf("alu1"), board.placements.keys)
    }

    @Test
    fun `load shows an undo chip and undo brings the old board back`() {
        sandbox()
        ws.board.send(BoardEvent.PlaceComponent("Alu", Cell(10, 10)))
        ws.board.send(BoardEvent.Load(pipelinedDatapathLayout()))
        frame()
        assertEquals("Board replaced", board.notice)
        send(Key.Z, ctrl = true)
        assertEquals(setOf("alu1"), board.placements.keys)
    }

    @Test
    fun `reset level shows an undo chip and undo brings the edit back`() {
        bundledLevel("3-4-sum-array")
        val start = board.wires
        ws.board.send(BoardEvent.RemoveWire(start.first()))
        ws.board.send(BoardEvent.ResetLevel)
        frame()
        assertEquals("Level reset", board.notice)
        assertEquals(start, board.wires)
        send(Key.Z, ctrl = true)
        assertEquals(start.size - 1, board.wires.size)
    }

    // Dismissing notices

    @Test
    fun `the removed notice is dismissed with its mark`() {
        sandbox()
        ws.board.send(BoardEvent.PlaceComponent("Alu", Cell(10, 10)))
        ws.board.send(BoardEvent.RemoveComponent("alu1"))
        frame()
        clickDismiss()
        assertNull(board.notice)
    }

    @Test
    fun `the board message is dismissed with its mark`() {
        sandbox()
        ui.message = "note"
        frame()
        clickDismiss()
        assertNull(ui.message)
    }

    @Test
    fun `the run limit notice is dismissed and comes back when raised again`() {
        sandbox(LOOP, layout = true)
        ws.board.send(BoardEvent.DismissNotice)
        send(Key.Spacebar)
        assertEquals(RUN_LIMIT_NOTICE, run.notice)
        assertTrue(ui.noticeVisible(RUN_LIMIT_NOTICE))
        clickDismiss()
        assertFalse(ui.noticeVisible(RUN_LIMIT_NOTICE))
        ws.run.send(RunEvent.Reset)
        frame()
        send(Key.Spacebar)
        assertEquals(RUN_LIMIT_NOTICE, run.notice)
        assertTrue(ui.noticeVisible(RUN_LIMIT_NOTICE))
        assertEquals(1, dismissMarks().size)
    }

    @Test
    fun `the pipeline notice is dismissed and comes back when raised again`() {
        sandbox()
        ws.board.send(BoardEvent.Load(pipelinedDatapathLayout()))
        ws.board.send(BoardEvent.PlaceComponent("IfId", Cell(100, 100)))
        frame()
        val sentence = edu.uconn.cpubuilder.state.describe(run.pipeline as edu.uconn.cpubuilder.core.machine.PipelineStatus.Incomplete)
        assertTrue(dismissMarks().size >= 1)
        ws.board.send(BoardEvent.DismissNotice)
        frame()
        clickDismiss()
        assertFalse(ui.noticeVisible(sentence))
        assertTrue(dismissMarks().isEmpty())
        ws.board.send(BoardEvent.Undo)
        frame()
        ws.board.send(BoardEvent.Redo)
        frame()
        assertTrue(ui.noticeVisible(sentence))
        assertEquals(1, dismissMarks().size)
    }

    @Test
    fun `the save failed notice is dismissed with its mark`() {
        val blocker = Files.createTempFile("cpu-builder-blocker", "")
        bundledLevel("1-1-fetch", saves = SaveStore(blocker.resolve("save.json")))
        ws.session!!.send(SessionEvent.Leave)
        frame()
        assertEquals(SAVE_FAILED_NOTICE, session.saveNotice)
        clickDismiss()
        assertFalse(ui.noticeVisible(SAVE_FAILED_NOTICE))
        assertTrue(dismissMarks().isEmpty())
    }
}
