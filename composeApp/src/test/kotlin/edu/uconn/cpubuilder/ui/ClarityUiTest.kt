package edu.uconn.cpubuilder.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.positionInRoot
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
import edu.uconn.cpubuilder.MAIN_BLANK
import edu.uconn.cpubuilder.ALU_BLANK
import edu.uconn.cpubuilder.board.Shapes
import edu.uconn.cpubuilder.board.lectureDatapathLayout
import edu.uconn.cpubuilder.core.components.MainControl
import edu.uconn.cpubuilder.encodeLevel
import edu.uconn.cpubuilder.game.bench.Verdict
import edu.uconn.cpubuilder.game.level.Level
import edu.uconn.cpubuilder.game.level.LevelLoader
import edu.uconn.cpubuilder.game.level.Limits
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
import edu.uconn.cpubuilder.state.Selection
import edu.uconn.cpubuilder.state.SessionEvent
import edu.uconn.cpubuilder.tableLevel
import edu.uconn.cpubuilder.ui.scale.MemoryScalePreference
import edu.uconn.cpubuilder.ui.scale.SCALE_STEPS
import edu.uconn.cpubuilder.ui.scale.ScaledContent
import edu.uconn.cpubuilder.ui.scale.UiScaleState
import edu.uconn.cpubuilder.ui.theme.Palette
import edu.uconn.cpubuilder.ui.theme.ScrollFadeHeight
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat

/** The wording, error feedback, hints and help: each is checked through what the player can see and click. */
@OptIn(InternalComposeUiApi::class)
class ClarityUiTest {
    private var scene: ImageComposeScene? = null
    private var clock = 0L
    private var width = 1400
    private var height = 900
    private val current = CurrentWorkspace()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val store = SaveStore(Files.createTempDirectory("cpu-builder-clarity").resolve("save.json"))
    private val bundled = LevelLoader.loadAll()
    private lateinit var app: AppStateHolder

    @AfterTest
    fun close() {
        scene?.close()
        scene = null
    }

    private val ws get() = checkNotNull(current.value)
    private val session get() = ws.session!!.state.value
    private val run get() = ws.run.state.value
    private val board get() = ws.board.state.value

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

    private fun nodes(): List<SemanticsNode> {
        fun walk(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::walk)
        return checkNotNull(scene).semanticsOwners.flatMap { walk(it.rootSemanticsNode) }
    }

    private fun SemanticsNode.texts() = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    private fun SemanticsNode.descriptions() = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    private val SemanticsNode.disabled get() = config.contains(SemanticsProperties.Disabled)

    private fun text(label: String) = nodes().firstOrNull { label in it.texts() }
    private fun textContaining(part: String) = nodes().firstOrNull { node -> node.texts().any { part in it } }
    private fun shown(part: String) = textContaining(part) != null

    private fun control(label: String) = nodes().firstOrNull { node ->
        node.config.getOrNull(SemanticsProperties.Role) in listOf(Role.Button, Role.Tab) &&
            (label in node.texts() || node.descriptions().any { label == it })
    }

    private fun described(part: String) = nodes().firstOrNull { node -> node.descriptions().any { part in it } }
    private fun clickOn(label: String) = click(checkNotNull(control(label)) { "no control $label" }.boundsInWindow.center)

    private val scale = UiScaleState(MemoryScalePreference(), "100", SCALE_STEPS)

    private fun key(key: Key, ctrl: Boolean = false, shift: Boolean = false): Boolean {
        val event = KeyEvent(key, KeyEventType.KeyDown, isCtrlPressed = ctrl, isShiftPressed = shift)
        val preview = handleScaleShortcut(event, scale) || current.value?.let { handlePreviewShortcut(event, it) } ?: false
        val used = preview || checkNotNull(scene).sendKeyEvent(event) || handleAnyShortcut(event)
        checkNotNull(scene).sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp, isCtrlPressed = ctrl, isShiftPressed = shift))
        return used.also { frame() }
    }

    private fun type(text: String) {
        val source = javax.swing.JPanel()
        for (ch in text) {
            val typed = java.awt.event.KeyEvent(source, java.awt.event.KeyEvent.KEY_TYPED, 0L, 0, java.awt.event.KeyEvent.VK_UNDEFINED, ch)
            checkNotNull(scene).sendKeyEvent(KeyEvent(Key.Unknown, KeyEventType.Unknown, codePoint = ch.code, nativeEvent = typed))
            frame()
        }
    }

    private fun press(key: Key) {
        checkNotNull(scene).sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
        checkNotNull(scene).sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
        frame()
    }

    private fun handleAnyShortcut(event: KeyEvent) =
        current.value?.let { handleShortcut(event, it) } ?: handleLevelSelectShortcut(event, current) { app.send(AppEvent.ToggleUnlockAll) }

    private fun sandbox(w: Int = 1400, h: Int = 900, source: String? = null, scaled: Boolean = false): BoardStateHolder {
        width = w
        height = h
        val holder = BoardStateHolder()
        val run = if (source != null) RunStateHolder(holder.state, scope, source, tick = { }) else RunStateHolder(holder.state, scope, tick = { })
        scene = ImageComposeScene(w, h, Density(1f)) {
            val content = @androidx.compose.runtime.Composable { App(holder, WorkbenchUi(), run, start = Screen.Sandbox, current = current) }
            if (scaled) ScaledContent(scale) { Box(Modifier.size(w.dp, h.dp)) { content() } } else content()
        }
        frame()
        return holder
    }

    private fun levels(vararg levels: Level, w: Int = 1400, h: Int = 900, done: Boolean = false, scaled: Boolean = false): AppStateHolder {
        width = w
        height = h
        store.save(SaveFile(if (done) levels.associate { it.id to LevelProgress(completed = true) } else emptyMap()))
        app = AppStateHolder(levels.toList(), store)
        scene = ImageComposeScene(w, h, Density(1f)) {
            val content = @androidx.compose.runtime.Composable { App(app = app, scope = scope, io = Dispatchers.Unconfined, tick = { }, current = current) }
            if (scaled) ScaledContent(scale) { content() } else content()
        }
        frame()
        return app
    }

    private fun open(level: Level, w: Int = 1400, h: Int = 900, done: Boolean = false, scaled: Boolean = false) {
        levels(level, w = w, h = h, done = done, scaled = scaled)
        app.send(AppEvent.OpenLevel(level.id))
        frame()
        ws.session!!.send(SessionEvent.StartWork)
        frame()
        frame()
    }

    private fun bundledLevel(id: String) = bundled.first { it.id == id }

    // A. control tables

    private fun cellDescriptions() = nodes().flatMap { it.descriptions() }.filter { it.endsWith("change value") }

    @Test
    fun `an unfilled control table cell is empty and x appears only when the player chooses it`() {
        open(tableLevel("control", MAIN_BLANK))
        assertEquals(28, cellDescriptions().count { it == "empty, change value" })
        assertTrue(shown("Click a cell to change it."))
        click(ControlTableCenter.of(session.table!!.view, 0, 0, height - WorkbenchLayout.statusStripHeight.value.toInt()))
        assertEquals("0", session.table!!.view.rows[0].cells[0])
        assertEquals(27, cellDescriptions().count { it == "empty, change value" })
        repeat(2) { ws.session!!.send(SessionEvent.CycleCell(0, 0)) }
        frame()
        assertEquals("X", session.table!!.view.rows[0].cells[0])
        assertTrue(cellDescriptions().any { it == "X, change value" })
        ws.session!!.send(SessionEvent.CycleCell(0, 0))
        frame()
        assertEquals(28, cellDescriptions().count { it == "empty, change value" })
        screenshot("dock-table")
    }

    @Test
    fun `the instruction above the table goes away once every cell is filled`() {
        open(tableLevel("control", MAIN_BLANK))
        for (row in 0 until 4) for (column in 0 until 7) ws.session!!.send(SessionEvent.CycleCell(row, column))
        frame()
        assertEquals(0, cellDescriptions().count { it == "empty, change value" })
        assertFalse(shown("Click a cell to change it."))
    }

    @Test
    fun `the alu table has one unbroken divider line and dashed empty cells`() {
        open(tableLevel("aluControl", ALU_BLANK))
        screenshot("alu-control-table")
        val view = session.table!!.view
        val first = ControlTableCenter.of(view, 0, 0, height - WorkbenchLayout.statusStripHeight.value.toInt())
        val last = ControlTableCenter.of(view, view.rows.size - 1, 0, height - WorkbenchLayout.statusStripHeight.value.toInt())
        val x = (first.x - 50f + 6 * 100 + 8).toInt()
        val bitmap = Bitmap.makeFromImage(frame())
        val fadeTop = height - WorkbenchLayout.statusStripHeight.value.toInt() - ScrollFadeHeight.value.toInt()
        for (y in (first.y - 10).toInt()..minOf((last.y + 4).toInt(), fadeTop - 1)) {
            assertEquals(Palette.lineStrong.toArgb(), bitmap.getColor(x, y), "divider pixel at y=$y")
        }
        assertTrue(nodes().none { "|" in it.texts() })
    }

    // B. program errors

    private val twoLines = "add x1, x2, x3\nadd x4, x5, x32"

    @Test
    fun `after an assembly error the listing is marked stale and nothing can run until it is fixed`() {
        sandbox(source = "add x1, x2, x3\nadd x4, x5, x6")
        assertTrue(shown("ADDR") || nodes().any { "ADDR" in it.texts() })
        assertNotNull(control("Step"))
        ws.run.send(RunEvent.LoadProgram(twoLines))
        frame()
        assertEquals(2, run.assemblyErrors.single().line)
        assertTrue(shown("NOT ASSEMBLED: showing the last program that assembled"))
        assertTrue(nodes().any { "NOT ASSEMBLED" in it.texts() }, "the toolbar tag")
        assertTrue(checkNotNull(control("Step")).disabled)
        assertTrue(checkNotNull(control("Run")).disabled)
        assertFalse(run.canStep)
        ws.run.send(RunEvent.Run(true))
        ws.run.send(RunEvent.Step)
        assertEquals(0, run.cycle)
        screenshot("program-error")

        ws.run.send(RunEvent.LoadProgram("add x1, x2, x3\nadd x4, x5, x6"))
        frame()
        assertFalse(shown("NOT ASSEMBLED: showing"))
        assertFalse(checkNotNull(control("Step")).disabled)
        assertFalse(checkNotNull(control("Run")).disabled)
    }

    @Test
    fun `the error text sits under its line and the gutter keeps a blank row for it`() {
        sandbox(source = "add x1, x2, x3\nadd x4, x5, x6")
        ws.run.send(RunEvent.LoadProgram(twoLines))
        frame()
        val message = run.assemblyErrors.single().message
        val gutter = nodes().flatMap { it.texts() }.first { it.startsWith(" ") && it.contains("  2") }
        assertEquals("   1\n   2\n", gutter)
        val editor = nodes().firstNotNullOf { node -> node.config.getOrNull(SemanticsProperties.EditableText)?.text }
        val lines = editor.lines()
        assertEquals("add x1, x2, x3", lines[0])
        assertEquals("add x4, x5, x32", lines[1])
        assertTrue(lines[2].trim() == message, "the message comes right after line 2: ${lines[2]}")
    }

    @Test
    fun `a failing test marks its instruction in the listing with a dot`() {
        open(tableLevel("control", MAIN_BLANK))
        ws.session!!.send(SessionEvent.RunTests)
        frame()
        val failure = checkNotNull(session.result?.failure)
        assertNotNull(failure.address)
        clickOn("Program")
        assertNotNull(described("Failing instruction"))
        assertTrue(nodes().flatMap { it.texts() }.any { it.contains("●") }, "the gutter dot")
    }

    // C. wiring errors

    private fun wire(from: String, to: String) {
        val a = edu.uconn.cpubuilder.core.circuit.PortRef(from.substringBefore('.'), from.substringAfter('.'))
        val b = edu.uconn.cpubuilder.core.circuit.PortRef(to.substringBefore('.'), to.substringAfter('.'))
        ws.board.send(BoardEvent.ConnectPorts(a, b))
        frame()
    }

    private fun place(part: String, x: Int, y: Int) {
        ws.board.send(BoardEvent.PlaceComponent(part, edu.uconn.cpubuilder.board.Cell(x, y)))
        frame()
    }

    @Test
    fun `the wiring banner names blocks as the board does, counts the rest and selects the first block`() {
        sandbox()
        place("Adder", 5, 5)
        place("Adder", 30, 25)
        wire("adder1.Sum", "adder2.A")
        wire("adder2.Sum", "adder1.A")
        val banner = checkNotNull(textContaining("Wiring error")).texts().first()
        assertEquals("Wiring error: These blocks feed each other with no register in between: Add (top left) → Add (bottom right) → Add (top left). Remove a wire in the loop or add a register.", banner)
        assertFalse("adder1" in banner)
        assertNull(textContaining("more"))

        click(checkNotNull(textContaining("Wiring error")).boundsInWindow.center)
        assertEquals(Selection.Block("adder1"), board.selection)
        screenshot("wiring-error")
    }

    @Test
    fun `the banner says how many more problems there are`() {
        sandbox()
        val problem = edu.uconn.cpubuilder.state.WiringProblem("Add.Sum is 32 bits wide but Mux.Select takes 1 bit.", listOf("adder1"), emptySet())
        scene = ImageComposeScene(600, 80, Density(1f)) { WiringBanner(problem, 2, { }) }
        frame()
        assertTrue(shown("+2 more"))
        scene = ImageComposeScene(600, 80, Density(1f)) { WiringBanner(problem, 0, { }) }
        frame()
        assertFalse(shown("more"))
    }

    // D. failures point at the program

    private fun failTable(): Verdict.Fail {
        open(tableLevel("control", MAIN_BLANK))
        ws.session!!.send(SessionEvent.RunTests)
        frame()
        return assertIs<Verdict.Fail>(session.result?.verdict)
    }

    @Test
    fun `clicking the failed verdict steps the run to its cycle`() {
        val fail = failTable()
        assertEquals(fail.cycle, run.cycle)
        ws.run.send(RunEvent.Reset)
        frame()
        assertEquals(0, run.cycle)
        click(checkNotNull(textContaining("Click to go to cycle")).boundsInWindow.center)
        assertEquals(fail.cycle, run.cycle)
        screenshot("level-fail")
    }

    @Test
    fun `after keep building the panel offers next level as the main button and run tests as an outline`() {
        open(bundledLevel("1-1-fetch"), done = false)
        assertFalse(control("Run tests")!!.disabled)
        assertNull(control("Next level"))
        solveByLevelState()
        assertIs<Verdict.Pass>(session.result?.verdict)
        clickOn("Keep building")
        assertNotNull(control("Next level"))
        val next = checkNotNull(control("Next level")).boundsInWindow
        val tests = checkNotNull(control("Run tests")).boundsInWindow
        assertEquals(Palette.data.toArgb(), pixel(next))
        assertEquals(Palette.bgControl.toArgb(), pixel(tests))
        screenshot("level-keep-building")
        clickOn("Next level")
        assertTrue(app.state.value.screen != Screen.Playing("1-1-fetch"))
    }

    private fun pixel(box: Rect) = Bitmap.makeFromImage(frame()).getColor(box.left.toInt() + 6, box.top.toInt() + 6)

    private fun solveByLevelState() {
        place("Adder", 34, 6)
        place("Constant", 34, 16)
        wire("pc.Out", "instructionMemory.Read address")
        wire("pc.Out", "adder1.A")
        wire("constant1.Out", "adder1.B")
        wire("adder1.Sum", "pc.In")
        ws.session!!.send(SessionEvent.RunTests)
        frame()
    }

    // E. encode feedback

    @Test
    fun `a wrong machine word names the first field that differs and marks it`() {
        open(encodeLevel())
        repeat(5) { press(Key.Tab) }
        type("0x003110B3")
        press(Key.Enter)
        assertEquals(listOf<Boolean?>(false, null, null), session.answerMarks)
        assertTrue(shown("funct3 does not match."))
        assertTrue(nodes().any { "incorrect" in it.texts() })
        screenshot("encode-feedback")
    }

    @Test
    fun `a wrong assembly answer names the part and a broken one shows the assembler's error`() {
        open(encodeLevel())
        ws.session!!.send(SessionEvent.EditAnswer(1, "sub x1, x2, x3"))
        ws.session!!.send(SessionEvent.CheckAnswer(1))
        frame()
        assertTrue(shown("The mnemonic does not match."))
        ws.session!!.send(SessionEvent.EditAnswer(1, "add x1, x2, x32"))
        ws.session!!.send(SessionEvent.CheckAnswer(1))
        frame()
        assertTrue(shown("Does not assemble:"))
    }

    // F. limits

    private fun limited(): Level {
        val level = bundledLevel("3-4-sum-array")
        return level.copy(
            program = level.program!!.copy(maxInstructions = 7, maxCycles = 200),
            limits = Limits(maxParts = 30),
        )
    }

    @Test
    fun `the contract panel lists only the limits the level has, with live counts`() {
        open(limited())
        assertTrue(shown("Allowed "))
        assertTrue(shown("Instructions 0 / 7"))
        assertTrue(shown("Cycles at most 200"))
        assertTrue(shown("Parts ") && nodes().any { n -> n.texts().any { it.startsWith("Parts ") && it.endsWith(" / 30") } })
        ws.run.send(RunEvent.LoadProgram("addi t0, x0, 1\naddi t0, x0, 2\naddi t0, x0, 3\naddi t0, x0, 4\naddi t0, x0, 5\naddi t0, x0, 6\naddi t0, x0, 7\naddi t0, x0, 8"))
        frame()
        assertTrue(shown("Instructions 8 / 7"))
        screenshot("limits-panel")
        open(bundledLevel("1-1-fetch"))
        assertFalse(shown("LIMITS"))
        assertFalse(nodes().any { n -> n.texts().any { it.startsWith("Instructions ") } })
    }

    @Test
    fun `the status strip in a level has no allowed list and no counts and in the sandbox it has the counts`() {
        open(bundledLevel("3-4-sum-array"))
        assertFalse(nodes().any { n -> n.texts().any { it.startsWith("Allowed:") } }, "the allowed list stays in the panel's limits block")
        assertFalse(nodes().any { n -> n.texts().any { " blocks · " in it } })
        close()
        sandbox()
        assertTrue(nodes().any { n -> n.texts().any { " blocks · " in it } })
    }

    @Test
    fun `at 960 wide the zoom and UI buttons stay on screen in the sandbox and in a level`() {
        sandbox(960, 540, scaled = true)
        assertStripButtonsVisible(960)
        close()
        open(bundledLevel("3-4-sum-array"), w = 960, h = 540, scaled = true)
        assertStripButtonsVisible(960)
        assertFalse(nodes().any { n -> n.texts().any { it.startsWith("Allowed:") } })
    }

    private fun assertStripButtonsVisible(wide: Int) {
        val zoom = checkNotNull(described("Fit the circuit in the board")).boundsInWindow
        val scale = checkNotNull(described("Change the UI scale")).boundsInWindow
        assertTrue(zoom.right <= wide && scale.right <= wide, "zoom $zoom and UI $scale are inside $wide dp")
        assertTrue(zoom.left >= 0 && scale.left > zoom.right - 1)
    }

    // G. teaching the mechanics

    @Test
    fun `the empty board says how to build until the first wire is placed`() {
        open(bundledLevel("1-1-fetch"))
        assertTrue(shown("Drag a part from the list onto the board. Drag from an output dot to an input to wire it. Right-click removes a part or wire."))
        screenshot("parts-level")
        assertTrue(shown("Drag a part from the list"), "parts alone do not hide it")
        place("Adder", 34, 6)
        place("Constant", 34, 16)
        wire("constant1.Out", "adder1.B")
        assertEquals(1, board.wires.size)
        assertFalse(shown("Drag a part from the list"))
        assertFalse(shown("Drag from an output dot"))
    }

    @Test
    fun `a level without a parts list leaves out the sentence about the list`() {
        open(bundledLevel("3-4-sum-array").copy(wires = emptyList(), preplaced = emptyList()))
        assertTrue(shown("Drag from an output dot to an input to wire it. Right-click removes a part or wire."))
        assertFalse(shown("Drag a part from the list"))
    }

    @Test
    fun `the hint does not take pointer events from the board`() {
        sandbox()
        assertTrue(shown("Drag a part from the list"))
        click(ws.ui.boardBounds.center)
        assertNull(board.selection)
        assertTrue(shown("Drag a part from the list"))
    }

    @Test
    fun `the question mark button and F1 open the help sheet and Esc closes it`() {
        sandbox()
        assertFalse(shown("Mouse") || nodes().any { "MOUSE" in it.texts() })
        clickOn("Help (F1)")
        assertTrue(nodes().any { "MOUSE" in it.texts() })
        assertTrue(key(Key.Escape))
        assertFalse(nodes().any { "MOUSE" in it.texts() })
        assertTrue(key(Key.F1))
        assertTrue(nodes().any { "KEYS" in it.texts() } && nodes().any { "ON THE BOARD" in it.texts() })
        screenshot("help-sheet")
        assertTrue(key(Key.Enter))
        assertFalse(nodes().any { "MOUSE" in it.texts() })
    }

    @Test
    fun `the help sheet fits a 960 by 540 window and opens from level select`() {
        sandbox(960, 540)
        key(Key.F1)
        assertTrue(nodes().any { "ON THE BOARD" in it.texts() })
        screenshot("help-sheet-960x540")
        close()
        levels(bundled[0])
        clickOn("Help (F1)")
        assertTrue(nodes().any { "KEYS" in it.texts() })
        key(Key.Escape)
        assertFalse(nodes().any { "KEYS" in it.texts() })
        key(Key.F1)
        assertTrue(nodes().any { "KEYS" in it.texts() })
    }

    @Test
    fun `every shortcut the help lists does something, and every key the handlers use is listed`() {
        open(bundledLevel("1-1-fetch"))
        place("Adder", 34, 6)
        fun again() {
            if (board.placements["adder1"] == null) place("Adder", 34, 6)
            ws.board.send(BoardEvent.Select(Selection.Block("adder1")))
            ws.ui.helpOpen = false
        }
        val listed = SHORTCUT_DOCS.filterNot { it.levelSelectOnly }.flatMap { it.presses }
        for (press in listed) {
            again()
            if (press.key == Key.L) ws.board.send(BoardEvent.Select(Selection.Block("pc")))
            if (press.key == Key.Escape || press.key == Key.Enter && !press.ctrl) ws.ui.helpOpen = true
            assertTrue(key(press.key, press.ctrl, press.shift), "${press.key} ctrl=${press.ctrl} shift=${press.shift} is handled")
        }
        val candidates = (0 until 26).map { Key(java.awt.event.KeyEvent.VK_A + it) } + listOf(
            Key.Zero, Key.One, Key.Two, Key.Spacebar, Key.Enter, Key.Escape, Key.Delete, Key.Backspace, Key.F1, Key.F2, Key.F5, Key.F10,
            Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown, Key.Minus, Key.Equals, Key.Plus,
        )
        val unlisted = mutableListOf<String>()
        for (candidate in candidates) for (ctrl in listOf(false, true)) for (shift in listOf(false, true)) {
            again()
            if (key(candidate, ctrl, shift)) {
                val known = candidate == Key.Escape || listed.any { it.key == candidate && it.ctrl == ctrl && (it.shift == shift || candidate !in setOf(Key.F10, Key.Z)) }
                if (!known) unlisted += "$candidate ctrl=$ctrl shift=$shift"
            }
        }
        assertEquals(emptyList(), unlisted, "keys the handlers use that the help sheet does not list")
    }

    @Test
    fun `the help text lists the keys the handlers act on`() {
        sandbox()
        key(Key.F1)
        val text = nodes().flatMap { it.texts() }
        for (doc in SHORTCUT_DOCS) {
            assertTrue(text.contains(doc.keys), "the help lists ${doc.keys}")
            assertTrue(text.contains(doc.does), "the help explains ${doc.keys}")
        }
        assertTrue(text.any { "Esc to leave the editor" in it || "press Esc to leave the editor" in it })
    }

    // H. results and smaller wording

    @Test
    fun `results on a build level name the level and the parts on the board and offer keep building`() {
        open(bundledLevel("1-1-fetch"))
        solveByLevelState()
        assertIs<Verdict.Pass>(session.result?.verdict)
        assertTrue(shown("Fetch: all tests pass.") || nodes().any { n -> n.texts().any { it.endsWith(": all tests pass.") } })
        assertNotNull(control("Keep building"))
        assertTrue(nodes().any { "PARTS ON BOARD" in it.texts() })
        assertTrue(nodes().any { n -> n.texts().any { it.contains("· best ") } })
        screenshot("look-results")
    }

    @Test
    fun `results on a table level say stay here and have no parts stat`() {
        open(tableLevel("control", MAIN_BLANK))
        val goal = edu.uconn.cpubuilder.state.openTable(MainControl(), emptyList(), null)!!.view
        for ((row, cells) in goal.rows.withIndex()) for ((column, goalText) in cells.cells.withIndex()) {
            repeat(5) { if (session.table!!.view.rows[row].cells[column] != goalText) ws.session!!.send(SessionEvent.CycleCell(row, column)) }
        }
        ws.session!!.send(SessionEvent.RunTests)
        frame()
        assertIs<Verdict.Pass>(session.result?.verdict)
        assertNotNull(control("Stay here"))
        assertNull(control("Keep building"))
        assertFalse(nodes().any { "PARTS ON BOARD" in it.texts() })
    }

    @Test
    fun `an encode level says every answer is correct`() {
        open(encodeLevel())
        for ((i, answer) in listOf("0x003100B3", "add x1, x2, x3", "8").withIndex()) {
            ws.session!!.send(SessionEvent.EditAnswer(i, answer))
            ws.session!!.send(SessionEvent.CheckAnswer(i))
        }
        frame()
        assertTrue(shown("Encode by hand: every answer is correct."))
        assertNotNull(control("Stay here"))
    }

    @Test
    fun `Ctrl+Shift+U on level select opens every level and shows it, and does nothing on a workbench`() {
        levels(bundledLevel("1-1-fetch"), bundledLevel("3-4-sum-array"))
        assertFalse(shown("All levels open"))
        assertFalse(app.state.value.isUnlocked(1))
        assertTrue(key(Key.U, ctrl = true, shift = true))
        assertTrue(app.state.value.allUnlocked)
        assertTrue(shown("All levels open"))
        assertTrue(app.state.value.isUnlocked(1))
        assertTrue(key(Key.U, ctrl = true, shift = true))
        assertFalse(app.state.value.allUnlocked)
        assertFalse(shown("All levels open"))
        assertFalse(key(Key.U))
        assertFalse(key(Key.U, ctrl = true))
        assertFalse(app.state.value.allUnlocked)
        app.send(AppEvent.OpenLevel("1-1-fetch"))
        frame()
        assertFalse(key(Key.U, ctrl = true, shift = true))
        assertFalse(app.state.value.allUnlocked)
    }

    @Test
    fun `every level select shortcut the help lists does something on level select`() {
        levels(bundledLevel("1-1-fetch"), bundledLevel("3-4-sum-array"))
        for (press in SHORTCUT_DOCS.filter { it.levelSelectOnly }.flatMap { it.presses }) {
            val before = app.state.value
            assertTrue(key(press.key, press.ctrl, press.shift), "${press.key} is handled on level select")
            assertTrue(app.state.value != before)
        }
    }

    @Test
    fun `the level select line about load problems counts them and scrolls to the list`() {
        val app = AppStateHolder(bundled, store, problems = listOf("a.json: bad", "b.json: worse"))
        scene = ImageComposeScene(1100, 540, Density(1f)) {
            App(app = app, scope = scope, io = Dispatchers.Unconfined, tick = { }, current = current)
        }
        frame()
        fun visible() = nodes().firstOrNull { "b.json: worse" in it.texts() }?.let { it.positionInRoot.y >= 0f && it.positionInRoot.y + it.size.height <= 540f } == true
        assertTrue(shown("2 levels could not be loaded"))
        assertFalse(visible(), "the list is below the fold")
        clickOn("2 levels could not be loaded")
        repeat(40) { frame() }
        assertTrue(visible(), "the list is in view after the click")
        screenshot("level-select-problems")
    }
}

/** The table's cell centres for the test window. */
private object ControlTableCenter {
    fun of(view: edu.uconn.cpubuilder.state.TableView, row: Int, column: Int, windowHeight: Int) =
        edu.uconn.cpubuilder.ui.dock.ControlTableLayout.cellCenter(view, row, column, windowHeight)
}
