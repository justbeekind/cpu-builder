package edu.uconn.cpubuilder.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import edu.uconn.cpubuilder.App
import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.board.lectureDatapathLayout
import edu.uconn.cpubuilder.board.pipelinedDatapathLayout
import edu.uconn.cpubuilder.encodeLevel
import edu.uconn.cpubuilder.game.level.Level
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
import edu.uconn.cpubuilder.state.Selection
import edu.uconn.cpubuilder.state.SessionEvent
import edu.uconn.cpubuilder.state.describe
import edu.uconn.cpubuilder.core.machine.PipelineStatus
import edu.uconn.cpubuilder.tableLevel
import edu.uconn.cpubuilder.MAIN_BLANK
import edu.uconn.cpubuilder.board.Shapes
import edu.uconn.cpubuilder.state.Screen
import edu.uconn.cpubuilder.ui.levels.ContractPanelLayout
import edu.uconn.cpubuilder.ui.levels.LevelSelectLayout
import edu.uconn.cpubuilder.ui.scale.MemoryScalePreference
import edu.uconn.cpubuilder.ui.scale.SCALE_STEPS
import edu.uconn.cpubuilder.ui.scale.ScaledContent
import edu.uconn.cpubuilder.ui.scale.UiScaleState
import edu.uconn.cpubuilder.ui.theme.Palette
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat

private const val SMALL_W = 960
private const val SMALL_H = 540
private val STRIP = WorkbenchLayout.statusStripHeight.value
private val BAR = WorkbenchLayout.topBarHeight.value

/** The panels around the board at the smallest window (960 x 540 dp) and at the largest. Controls are found through semantics. */
@OptIn(InternalComposeUiApi::class)
class ResponsiveLayoutUiTest {
    private var scene: ImageComposeScene? = null
    private var clock = 0L
    private var width = SMALL_W
    private var height = SMALL_H
    private val current = CurrentWorkspace()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val all = LevelLoader.loadAll()
    private val store = SaveStore(Files.createTempDirectory("cpu-builder-responsive").resolve("save.json"))
    private lateinit var holder: BoardStateHolder
    private lateinit var run: RunStateHolder
    private lateinit var ui: WorkbenchUi
    private lateinit var app: AppStateHolder
    private val scale = UiScaleState(MemoryScalePreference(), "100", SCALE_STEPS)

    @AfterTest
    fun close() {
        scene?.close()
        scene = null
    }

    private fun frame() = checkNotNull(scene).let { it.render(clock.also { clock += 16_000_000 }).let { _ -> it.render(clock) } }

    private fun screenshot(name: String) {
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").writeBytes(frame().encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    private fun pixels() = Bitmap.makeFromImage(frame())

    private fun send(type: PointerEventType, at: Offset, down: Boolean = false) {
        val button = if (type == PointerEventType.Press || type == PointerEventType.Release) PointerButton.Primary else null
        checkNotNull(scene).sendPointerEvent(type, at, timeMillis = clock / 1_000_000, buttons = PointerButtons(isPrimaryPressed = down), button = button)
        frame()
    }

    private fun click(at: Offset) {
        send(PointerEventType.Move, at)
        send(PointerEventType.Press, at, down = true)
        send(PointerEventType.Release, at)
    }

    /** Two clicks with no rendering between them, so they fall inside the double click time on any machine. */
    private fun doubleClick(at: Offset) {
        send(PointerEventType.Move, at)
        val scene = checkNotNull(scene)
        val start = clock / 1_000_000
        for (offset in listOf(0L, 120L)) {
            scene.sendPointerEvent(PointerEventType.Press, at, timeMillis = start + offset, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, at, timeMillis = start + offset + 20, button = PointerButton.Primary)
        }
        frame()
    }

    private fun drag(from: Offset, to: Offset) {
        send(PointerEventType.Move, from)
        send(PointerEventType.Press, from, down = true)
        val steps = 12
        for (i in 1..steps) send(PointerEventType.Move, from + (to - from) * (i / steps.toFloat()), down = true)
        send(PointerEventType.Release, to)
    }

    private fun wheel(at: Offset, delta: Float) {
        send(PointerEventType.Move, at)
        checkNotNull(scene).sendPointerEvent(PointerEventType.Scroll, at, scrollDelta = Offset(0f, delta))
        frame()
    }

    private fun nodes(): List<SemanticsNode> {
        fun walk(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::walk)
        return checkNotNull(scene).semanticsOwners.flatMap { walk(it.rootSemanticsNode) }
    }

    private fun SemanticsNode.texts() = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }

    private fun SemanticsNode.description() = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()

    private fun text(label: String) = nodes().firstOrNull { label in it.texts() }

    /** The button, tab or readout named [label], by its text or its description. */
    private fun control(label: String) = nodes().firstOrNull { node ->
        node.config.getOrNull(SemanticsProperties.Role) in listOf(Role.Button, Role.Tab) &&
            (label in node.texts() || node.description().any { label == it })
    }

    private fun described(description: String) = nodes().firstOrNull { node -> node.description().any { description in it } }

    private fun clickTab(label: String) = click(checkNotNull(nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.Role) == Role.Tab && label in it.texts() }).boundsInWindow.center)

    private fun clickOn(label: String) = click(checkNotNull(control(label)) { "no control $label" }.boundsInWindow.center)

    private fun scene(content: @androidx.compose.runtime.Composable () -> Unit) {
        scene = ImageComposeScene(width, height, Density(1f)) { ScaledContent(scale) { content() } }
        frame()
    }

    private fun sandbox(w: Int = SMALL_W, h: Int = SMALL_H, program: String? = null, tick: suspend (Long) -> Unit = { }) {
        width = w
        height = h
        holder = BoardStateHolder()
        ui = WorkbenchUi()
        run = if (program != null) RunStateHolder(holder.state, scope, program, tick = tick) else RunStateHolder(holder.state, scope, tick = tick)
        scene { App(holder, ui, run, start = Screen.Sandbox, current = current) }
        holder.send(BoardEvent.Load(lectureDatapathLayout()))
        frame()
    }

    private fun openLevel(level: Level, levels: List<Level> = listOf(level), w: Int = SMALL_W, h: Int = SMALL_H, done: Set<String> = emptySet()) {
        width = w
        height = h
        store.save(SaveFile(done.associateWith { LevelProgress(completed = true) }))
        app = AppStateHolder(levels, store)
        scene { App(app = app, scope = scope, io = Dispatchers.Unconfined, tick = { }, current = current) }
        app.send(AppEvent.OpenLevel(level.id))
        frame()
        val ws = checkNotNull(current.value)
        ui = ws.ui
        ws.session!!.send(SessionEvent.StartWork)
        frame()
        frame()
    }

    private val ws get() = checkNotNull(current.value)

    private val sandboxButtons = listOf("Levels", "Undo", "Redo", "Step back", "Step", "Run", "Restart", "Speed 4×, change", "Load…", "Clear board")
    private val levelButtons = listOf("Levels", "Undo", "Redo", "Step back", "Step", "Run", "Restart", "Speed 4×, change", "Reset level")

    private fun assertToolbarUsable(buttons: List<String>) {
        val bounds = buttons.map { it to checkNotNull(control(it)) { "no control $it" }.boundsInWindow }
        for ((label, rect) in bounds) {
            assertTrue(rect.left >= 0f && rect.right <= width && rect.top >= 0f && rect.bottom <= BAR, "$label is on screen: $rect")
            assertTrue(rect.width >= 24f && rect.height >= 24f, "$label has a usable hit area: $rect")
        }
        val sorted = bounds.sortedBy { it.second.left }
        for ((a, b) in sorted.zipWithNext()) assertTrue(a.second.right <= b.second.left + 0.5f, "${a.first} and ${b.first} do not overlap")
        assertNotNull(text("CYCLE") ?: described("Cycle"), "the cycle readout is there")
    }

    private fun assertStripButtonsVisible() {
        val zoom = checkNotNull(described("Fit the circuit in the board")).boundsInWindow
        val ui = checkNotNull(described("Change the UI scale")).boundsInWindow
        assertTrue(zoom.left >= 0f && ui.right <= width && zoom.right <= ui.left + 0.5f, "zoom $zoom and UI $ui are on screen")
        assertTrue(ui.top >= height - STRIP && ui.bottom <= height, "UI button sits in the status strip: $ui")
    }

    @Test
    fun `at 960 by 540 every sandbox toolbar control is on screen and clickable`() {
        sandbox()
        assertToolbarUsable(sandboxButtons)
        assertStripButtonsVisible()
        screenshot("small-sandbox-960x540")
        val before = ws.run.state.value.speed
        clickOn("Speed 4×, change")
        assertTrue(ws.run.state.value.speed != before)
        clickOn("Step")
        assertEquals(1, ws.run.state.value.cycle)
        clickOn("Restart")
        assertEquals(0, ws.run.state.value.cycle)
        clickOn("Load…")
        assertTrue(ui.loadMenuOpen)
        clickOn("Load…")
        clickOn("Clear board")
        assertTrue(holder.state.value.placements.isEmpty())
    }

    @Test
    fun `at 960 by 540 every level toolbar control and the title are on screen and clickable`() {
        openLevel(all.first { it.id == "3-4-sum-array" }, all, done = all.map { it.id }.toSet())
        assertToolbarUsable(levelButtons)
        val title = checkNotNull(text("Sum an array")) { "the level title is on the toolbar" }.boundsInWindow
        assertTrue(title.width > 0f && title.right <= width && title.bottom <= BAR, "title at $title")
        clickOn("Speed 4×, change")
        assertTrue(ws.run.state.value.speed != 4)
        clickOn("Restart")
        clickOn("Levels")
        assertEquals(Screen.LevelSelect, app.state.value.screen)
    }

    @Test
    fun `the toolbar drops the load label and then shows icons at narrower windows, keeping names for assistive tools`() {
        sandbox(1400, 900)
        assertNotNull(text("LOAD DATAPATH"))
        assertEquals(listOf("Undo"), control("Undo")?.texts())
        close()
        sandbox(1100, 700)
        assertNull(text("LOAD DATAPATH"))
        assertTrue(checkNotNull(control("Undo")).texts().isEmpty(), "Undo shows only its icon")
        assertTrue(checkNotNull(control("Step back")).texts().isEmpty())
        assertEquals("Step", control("Step")?.texts()?.single(), "Step keeps its label")
    }

    @Test
    fun `the readout tag says no program, then nothing, then running and halted`() {
        sandbox(1400, 900, program = "", tick = { awaitCancellation() })
        assertNotNull(text("NO PROGRAM"))
        run.send(RunEvent.LoadProgram("add x1, x1, x1"))
        frame()
        assertNull(text("NO PROGRAM"))
        repeat(5) { if (!run.state.value.halted) clickOn("Step") }
        assertNotNull(text("HALTED"))
        run.send(RunEvent.LoadProgram("loop: beq x0, x0, loop"))
        run.send(RunEvent.Run(true))
        frame()
        assertNotNull(text("RUNNING"))
        run.send(RunEvent.Run(false))
    }

    @Test
    fun `the toolbar run button is an outline in level mode and filled in the sandbox`() {
        sandbox(1400, 900)
        val filled = checkNotNull(control("Run")).boundsInWindow
        val image = pixels()
        assertEquals(Palette.data.toArgb(), image.getColor(filled.left.toInt() + 3, filled.center.y.toInt()))
        close()
        openLevel(all.first { it.id == "3-4-sum-array" }, all, w = 1400, h = 900, done = all.map { it.id }.toSet())
        val outline = checkNotNull(control("Run")).boundsInWindow
        assertTrue(pixels().getColor(outline.left.toInt() + 3, outline.center.y.toInt()) != Palette.data.toArgb())
    }

    @Test
    fun `no parts list on a table level and the board takes the width`() {
        openLevel(tableLevel("control", MAIN_BLANK))
        assertTrue(ui.partRowCenters.isEmpty())
        assertEquals(0f, ui.boardBounds.left)
        screenshot("small-table-level-960x540")
        close()
        sandbox()
        assertTrue(ui.partRowCenters.isNotEmpty())
        assertEquals(WorkbenchLayout.partsWidth.value, ui.boardBounds.left)
    }

    @Test
    fun `variant parts are short indented lines under their parent and keep their full name`() {
        sandbox(1400, 900)
        for (label in listOf("with Write", "write first", "extended (bne)")) {
            val row = checkNotNull(text(label)) { "no row $label" }.boundsInWindow
            assertTrue(row.height <= 30f, "$label is one line: $row")
        }
        val control = checkNotNull(text("extended (addi, lui, jal, jalr)")) { "the control variant names what it adds" }.boundsInWindow
        assertTrue(control.height <= 40f, "it may take two lines: $control")
        val parent = checkNotNull(control("Instruction memory")).boundsInWindow
        val variant = checkNotNull(control("Instruction memory (extended)")).boundsInWindow
        assertTrue(variant.height <= 30f && variant.top > parent.top)
        assertNotNull(control("Registers (write first)"))
        assertNotNull(control("PC (with Write)"))
        screenshot("parts-sandbox")
    }

    @Test
    fun `the parts list scrolls with a visible bar when it overflows`() {
        sandbox()
        val list = Rect(0f, BAR, WorkbenchLayout.partsWidth.value, height - STRIP - 100f)
        val image = pixels()
        val thumb = (list.top.toInt() until list.bottom.toInt()).any { y ->
            (list.right.toInt() - 10 until list.right.toInt() - 1).any { x -> image.getColor(x, y) == Palette.lineStrong.toArgb() }
        }
        assertTrue(thumb, "the thumb shows")
    }

    private fun dockEdge() = checkNotNull(described("Resize the bottom panel")).boundsInWindow

    @Test
    fun `the dock is dragged by its top edge, collapses on its active tab, reopens and resets on a double click`() {
        sandbox(1400, 900)
        ui.fitView()
        frame()
        assertEquals(210.dp, ui.dockHeightIn(900.dp))
        assertEquals(900f - STRIP - 210f, dockEdge().top)
        val edge = dockEdge().center
        drag(edge, edge + Offset(0f, -100f))
        val dragged = ui.dockHeightIn(900.dp)
        assertEquals(310f, dragged.value, 1f, "the edge follows the pointer, less the touch slop")
        assertEquals(900f - STRIP - dragged.value, dockEdge().top, 0.5f)
        drag(dockEdge().center, Offset(700f, 20f))
        assertEquals(540.dp, ui.dockHeightIn(900.dp))
        drag(dockEdge().center, Offset(700f, 880f))
        assertEquals(WorkbenchLayout.dockTabHeight, ui.dockHeightIn(900.dp))
        doubleClick(dockEdge().center)
        assertEquals(210.dp, ui.dockHeightIn(900.dp))
        assertNull(ui.dockHeight)

        drag(dockEdge().center, dockEdge().center + Offset(0f, -100f))
        val remembered = ui.dockHeightIn(900.dp)
        val boardBefore = ui.boardBounds
        clickTab("Program")
        assertTrue(ui.dockCollapsed)
        assertEquals(WorkbenchLayout.dockTabHeight, ui.dockHeightIn(900.dp))
        assertEquals(boardBefore.height + remembered.value - 30f, ui.boardBounds.height, 0.5f)
        assertEquals(ui.boardBounds.size, ui.fittedSize, "the circuit was refitted to the taller board")
        assertNull(text("ADDR"), "the dock body is gone")
        screenshot("dock-collapsed")
        clickTab("Registers")
        assertFalse(ui.dockCollapsed)
        assertEquals(remembered, ui.dockHeightIn(900.dp))
        assertEquals(boardBefore.height, ui.boardBounds.height, 0.5f)
        clickTab("Registers")
        assertTrue(ui.dockCollapsed)
        clickTab("Registers")
        assertFalse(ui.dockCollapsed)
    }

    private fun tabBounds(label: String) =
        checkNotNull(nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.Role) == Role.Tab && label in it.texts() }).boundsInWindow

    @Test
    fun `the whole height of a dock tab is clickable, and the edge beside it still drags`() {
        sandbox(1400, 900)
        click(Offset(tabBounds("Program").center.x, tabBounds("Program").top + 1f))
        assertTrue(ui.dockCollapsed, "a click 1 dp below the top of the tab reached the tab")
        click(Offset(tabBounds("Program").center.x, tabBounds("Program").top + 1f))
        assertFalse(ui.dockCollapsed)
        val tab = tabBounds("Program")
        assertEquals(dockEdge().top, tab.top, 0.5f, "the strip starts at the top of the tabs")
        val grab = Offset(1000f, tab.top + 1f)
        drag(grab, grab + Offset(0f, -100f))
        assertEquals(310f, ui.dockHeightIn(900.dp).value, 1f)
    }

    @Test
    fun `on a short window the dock is at most 26 percent of the height`() {
        sandbox()
        assertEquals(540.dp * 0.26f, ui.dockHeightIn(540.dp))
        assertEquals(height - STRIP - 540f * 0.26f, dockEdge().top, 0.5f)
    }

    private fun key(key: Key) {
        val scene = checkNotNull(scene)
        scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
        scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
        frame()
    }

    private fun tabTo(found: () -> SemanticsNode?): SemanticsNode {
        repeat(120) {
            found()?.let { return it }
            key(Key.Tab)
        }
        error("focus never reached the control")
    }

    private fun focused(node: SemanticsNode?) = node?.config?.getOrNull(SemanticsProperties.Focused) == true

    @Test
    fun `the dock edge moves with the arrow keys once it has focus`() {
        sandbox(1400, 900)
        tabTo { described("Resize the bottom panel")?.takeIf { focused(it) } }
        key(Key.DirectionUp)
        assertEquals(234.dp, ui.dockHeightIn(900.dp))
        key(Key.DirectionDown)
        key(Key.DirectionDown)
        assertEquals(186.dp, ui.dockHeightIn(900.dp))
    }

    @Test
    fun `the focused dock tab toggles with enter and space like any button`() {
        sandbox(1400, 900)
        tabTo { nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.Role) == Role.Tab && "Program" in it.texts() && focused(it) } }
        key(Key.Enter)
        assertTrue(ui.dockCollapsed)
        key(Key.Spacebar)
        assertFalse(ui.dockCollapsed)
    }

    @Test
    fun `the registers tab scrolls with a bar when the dock is short`() {
        sandbox()
        ui.dockHeight = 110.dp
        clickTab("Registers")
        screenshot("small-registers-960x540")
        val image = pixels()
        val top = height - STRIP - 110f + 30f
        val thumb = (top.toInt() until (height - STRIP).toInt()).any { y ->
            (width - 10 until width - 1).any { x -> image.getColor(x, y) == Palette.lineStrong.toArgb() }
        }
        assertTrue(thumb, "the register list shows a scrollbar")
    }

    @Test
    fun `at 960 by 540 the panel scrolls to the tests and run tests stays in view`() {
        val level = all.first { it.id == "3-4-sum-array" }
        openLevel(level, all, done = all.map { it.id }.toSet())
        screenshot("small-window-960x540")
        val runTests = checkNotNull(control("Run tests")).boundsInWindow
        assertTrue(runTests.bottom <= height - STRIP - 100f && runTests.top > BAR)
        val last = level.tests.last().name
        val panelPoint = Offset(width - 100f, BAR + 100f)
        repeat(8) { wheel(panelPoint, 400f) }
        val row = checkNotNull(text(last)) { "no test row $last" }.boundsInWindow
        assertTrue(row.bottom <= runTests.top && row.top >= BAR, "the last test is in view above Run tests: $row vs $runTests")
        assertEquals(runTests, checkNotNull(control("Run tests")).boundsInWindow, "Run tests did not move")
        val image = pixels()
        val thumb = (BAR.toInt() until runTests.top.toInt()).any { y ->
            (width - 10 until width - 1).any { x -> image.getColor(x, y) == Palette.lineStrong.toArgb() }
        }
        assertTrue(thumb, "the panel shows a scrollbar")
        clickOn("Run tests")
        assertNotNull(ws.session!!.state.value.result)
    }

    @Test
    fun `the panel is 260 wide below 1100 and 300 wide above`() {
        openLevel(all.first { it.id == "3-4-sum-array" }, all, done = all.map { it.id }.toSet())
        assertEquals(ContractPanelLayout.NARROW_WIDTH.toFloat(), width - ui.boardBounds.right)
        close()
        openLevel(all.first { it.id == "3-4-sum-array" }, all, w = 1400, h = 900, done = all.map { it.id }.toSet())
        assertEquals(300f, width - ui.boardBounds.right)
    }

    @Test
    fun `the contract card scrolls its text and stays inside the window`() {
        val long = tableLevel("control", MAIN_BLANK).copy(brief = List(60) { "A long sentence of the contract brief." }.joinToString(" "))
        width = SMALL_W
        height = SMALL_H
        app = AppStateHolder(listOf(long), store)
        scene { App(app = app, scope = scope, io = Dispatchers.Unconfined, tick = { }, current = current) }
        app.send(AppEvent.OpenLevel(long.id))
        frame()
        val start = checkNotNull(control("Start work")).boundsInWindow
        assertTrue(start.bottom <= height - 24f && start.right <= width - 24f && start.left >= 24f)
        val image = pixels()
        val thumb = (0 until height).any { y -> (0 until width).any { x -> image.getColor(x, y) == Palette.lineStrong.toArgb() && x > width / 2 + 200 && x < width / 2 + 290 } }
        assertTrue(thumb, "the card text shows a scrollbar")
        screenshot("contract-card-long")
    }

    @Test
    fun `an encode level puts the formats beside the tasks when wide and above them when narrow`() {
        openLevel(encodeLevel(), w = 1400, h = 900)
        val formats = checkNotNull(text("INSTRUCTION FORMATS")).boundsInWindow
        val check = checkNotNull(control("Check")).boundsInWindow
        assertTrue(formats.left > check.right, "the reference is on the right: $formats vs $check")
        screenshot("encode-wide")
        close()

        openLevel(encodeLevel())
        assertNull(text("INSTRUCTION FORMATS"), "the reference starts folded on a short window")
        assertTrue(checkNotNull(control("Check")).boundsInWindow.bottom <= height - STRIP, "with the reference folded the first task is in view")
        screenshot("small-encode-960x540")
        clickOn("Formats")
        val pinned = checkNotNull(text("INSTRUCTION FORMATS")).boundsInWindow
        val brief = checkNotNull(text("Turn instructions into machine words and back.")).boundsInWindow
        assertTrue(pinned.bottom < brief.top, "the reference is above the tasks")
        screenshot("small-encode-formats-960x540")
        wheel(Offset(width / 2f, height - 80f), 500f)
        assertEquals(pinned, checkNotNull(text("INSTRUCTION FORMATS")).boundsInWindow, "the reference does not scroll away")
        clickOn("Formats")
        assertNull(text("INSTRUCTION FORMATS"))
    }

    @Test
    fun `encode check buttons are outline and the status strip drops the board counters`() {
        openLevel(encodeLevel(), w = 1400, h = 900)
        val check = checkNotNull(control("Check")).boundsInWindow
        assertTrue(pixels().getColor(check.left.toInt() + 3, check.center.y.toInt()) != Palette.data.toArgb())
        assertNull(described("Fit the circuit in the board"))
        assertTrue(nodes().none { node -> node.texts().any { "blocks" in it } })
        assertNull(text("PC"))
    }

    private fun selectLevelScreen(w: Int, h: Int, done: Set<String>) {
        width = w
        height = h
        store.save(SaveFile(done.associateWith { LevelProgress(completed = true) }))
        app = AppStateHolder(all, store)
        scene { App(app = app, scope = scope, io = Dispatchers.Unconfined, tick = { }, current = current) }
    }

    @Test
    fun `the next level to play has a NEXT tag and every era shows its progress`() {
        val firstEra = all.filter { it.era == 1 }
        selectLevelScreen(1400, 900, done = firstEra.take(2).map { it.id }.toSet())
        val tags = nodes().filter { "NEXT" in it.texts() }
        assertEquals(1, tags.size)
        val nextIndex = all.indexOf(firstEra[2])
        val center = LevelSelectLayout.cardCenter(1, 2, all.groupingBy { it.era }.eachCount(), 1400)
        assertTrue(tags.single().boundsInWindow.let { it.center.x in center.x - 140..center.x + 140 && it.center.y in center.y - 48..center.y + 48 }, "NEXT sits on card $nextIndex")
        assertNotNull(text("2 / ${firstEra.size}"))
        for ((era, levels) in all.groupBy { it.era }) {
            if (era != 1) assertNotNull(text("0 / ${levels.size}"), "era $era progress")
        }
        assertEquals("Sandbox: free build", control("Sandbox: free build")?.texts()?.first())
        screenshot("level-select")
    }

    @Test
    fun `with every level done no card is marked next`() {
        selectLevelScreen(1400, 900, done = all.map { it.id }.toSet())
        assertTrue(nodes().none { "NEXT" in it.texts() })
        assertNotNull(text("${all.count { it.era == 1 }} / ${all.count { it.era == 1 }}"))
    }

    @Test
    fun `cards fill the row up to 320 dp wide and 230 at least`() {
        selectLevelScreen(2560, 1440, done = all.take(3).map { it.id }.toSet())
        val card = LevelSelectLayout.cardWidth(2560)
        assertTrue(card in 230..320, "card width $card")
        val first = checkNotNull(control(all.first().title)).boundsInWindow
        assertEquals(card.toFloat(), first.width, 0.5f)
        screenshot("level-select-wide-2560")
        close()
        assertTrue(LevelSelectLayout.cardWidth(960) in 230..320)
        assertEquals(230, LevelSelectLayout.cardWidth(300), "a window too narrow for one card still gets the minimum")
    }

    @Test
    fun `the inspector sits clear of a pipeline register, caps its size and scrolls`() {
        sandbox(1400, 900)
        holder.send(BoardEvent.Load(pipelinedDatapathLayout()))
        frame()
        ui.fitView()
        frame()
        val register = holder.state.value.placements.values.maxBy { it.component.inputs.size + it.component.outputs.size }
        holder.send(BoardEvent.Select(Selection.Block(register.id)))
        frame()
        val card = checkNotNull(nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.PaneTitle) == "Block details" }).boundsInWindow
        val view = ui.transform(16f)
        val shape = Shapes.of(register.component)
        val origin = Offset(ui.boardBounds.left, ui.boardBounds.top)
        val block = Rect(
            origin + view.toPx(register.origin.x.toFloat(), register.origin.y.toFloat()),
            origin + view.toPx((register.origin.x + shape.width).toFloat(), (register.origin.y + shape.height).toFloat()),
        )
        assertFalse(card.overlaps(block), "inspector $card overlaps the block $block")
        assertTrue(card.width <= 320f + 0.5f)
        assertEquals(ui.boardBounds.height * 0.45f, card.height, 1f, "a long port list is cut at 45 percent of the board")
        assertTrue(card.left >= ui.boardBounds.left && card.right <= ui.boardBounds.right && card.bottom <= ui.boardBounds.bottom)
        val image = pixels()
        assertTrue(
            (card.top.toInt() until card.bottom.toInt()).any { y -> (card.right.toInt() - 12 until card.right.toInt()).any { x -> image.getColor(x, y) == Palette.lineStrong.toArgb() } },
            "the card shows a scrollbar",
        )
        screenshot("inspector-pipeline-register")
        wheel(card.center, 3000f)
        assertEquals(card, checkNotNull(nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.PaneTitle) == "Block details" }).boundsInWindow)
    }

    @Test
    fun `the inspector is a three column table without the type id`() {
        sandbox(1400, 900)
        val adder = holder.state.value.placements.values.first { it.component.type == "ADDER" || it.part == "Adder" }
        holder.send(BoardEvent.Select(Selection.Block(adder.id)))
        frame()
        assertNotNull(text("PORT"))
        assertNotNull(text("WIDTH"))
        assertNotNull(text("VALUE"))
        assertNull(text(adder.component.type), "the internal type id is not printed")
        val port = checkNotNull(text(adder.component.inputs.first().name)).boundsInWindow
        val header = checkNotNull(text("PORT")).boundsInWindow
        assertEquals(header.left, port.left, 0.5f, "the port names line up under their header")
    }

    @Test
    fun `the run limit notice shows in the status strip and can be dismissed`() {
        openLevel(all.first { it.id == "3-4-sum-array" }, all, done = all.map { it.id }.toSet())
        ws.run.send(RunEvent.LoadProgram("loop: beq x0, x0, loop"))
        clickOn("Run")
        assertEquals(RUN_LIMIT_NOTICE, ws.run.state.value.notice)
        val notice = checkNotNull(text(RUN_LIMIT_NOTICE)).boundsInWindow
        assertTrue(notice.top >= height - STRIP, "the notice is in the status strip: $notice")
        screenshot("notices-stacked")
        click(checkNotNull(described("Dismiss notice")).boundsInWindow.center)
        assertNull(text(RUN_LIMIT_NOTICE))
        assertFalse(ui.noticeVisible(RUN_LIMIT_NOTICE))
    }

    @Test
    fun `the pipeline incomplete notice shows in the status strip and can be dismissed`() {
        sandbox(1400, 900)
        holder.send(BoardEvent.Load(pipelinedDatapathLayout()))
        holder.send(BoardEvent.PlaceComponent("IfId", Cell(100, 100)))
        frame()
        val sentence = describe(run.state.value.pipeline as PipelineStatus.Incomplete)
        val notice = checkNotNull(nodes().firstOrNull { node -> node.texts().any { it == sentence } }).boundsInWindow
        assertTrue(notice.top >= height - STRIP, "the notice is in the status strip: $notice")
        click(checkNotNull(described("Dismiss notice")).boundsInWindow.center)
        assertTrue(nodes().none { node -> node.texts().any { it == sentence } })
    }
}
