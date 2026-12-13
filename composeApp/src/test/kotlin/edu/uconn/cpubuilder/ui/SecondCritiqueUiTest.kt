package edu.uconn.cpubuilder.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import edu.uconn.cpubuilder.App
import edu.uconn.cpubuilder.board.Shapes
import edu.uconn.cpubuilder.board.lectureDatapathLayout
import edu.uconn.cpubuilder.board.pipelinedDatapathLayout
import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.core.components.Catalog
import edu.uconn.cpubuilder.encodeLevel
import edu.uconn.cpubuilder.game.bench.Verdict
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
import edu.uconn.cpubuilder.state.Screen
import edu.uconn.cpubuilder.state.Selection
import edu.uconn.cpubuilder.state.SessionEvent
import edu.uconn.cpubuilder.ui.dock.memoryRows
import edu.uconn.cpubuilder.ui.levels.LevelSelectLayout
import edu.uconn.cpubuilder.ui.scale.MemoryScalePreference
import edu.uconn.cpubuilder.ui.scale.SCALE_STEPS
import edu.uconn.cpubuilder.ui.scale.ScaledContent
import edu.uconn.cpubuilder.ui.scale.UiScaleState
import edu.uconn.cpubuilder.ui.theme.Palette
import edu.uconn.cpubuilder.ui.theme.ScrollColumn
import edu.uconn.cpubuilder.ui.theme.ScrollFadeHeight
import edu.uconn.cpubuilder.ui.theme.TooltipHost
import java.io.File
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
import kotlinx.coroutines.awaitCancellation
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat

/** The second design critique, item by item, driven through the real UI and found through semantics. */
@OptIn(InternalComposeUiApi::class)
class SecondCritiqueUiTest {
    private var scene: ImageComposeScene? = null
    private var clock = 0L
    private var width = 960
    private var height = 540
    private val current = CurrentWorkspace()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val all = LevelLoader.loadAll()
    private val store = SaveStore(Files.createTempDirectory("cpu-builder-critique2").resolve("save.json"))
    private lateinit var holder: BoardStateHolder
    private lateinit var run: RunStateHolder
    private lateinit var ui: WorkbenchUi
    private lateinit var app: AppStateHolder
    private val scale = UiScaleState(MemoryScalePreference(), "100", SCALE_STEPS)
    private val ws get() = checkNotNull(current.value)

    @AfterTest
    fun close() {
        scene?.close()
        scene = null
    }

    private fun frame() = checkNotNull(scene).let { it.render(clock.also { clock += 16_000_000 }).let { _ -> it.render(clock) } }

    private fun frames(count: Int) = repeat(count) { frame() }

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

    private fun hover(at: Offset) = send(PointerEventType.Move, at)

    private fun wheel(at: Offset, delta: Float) {
        send(PointerEventType.Move, at)
        checkNotNull(scene).sendPointerEvent(PointerEventType.Scroll, at, scrollDelta = Offset(0f, delta))
        frame()
    }

    private fun tab() {
        checkNotNull(scene).sendKeyEvent(KeyEvent(Key.Tab, KeyEventType.KeyDown))
        checkNotNull(scene).sendKeyEvent(KeyEvent(Key.Tab, KeyEventType.KeyUp))
        frame()
    }

    private fun nodes(): List<SemanticsNode> {
        fun walk(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::walk)
        return checkNotNull(scene).semanticsOwners.flatMap { walk(it.rootSemanticsNode) }
    }

    private fun SemanticsNode.texts() = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    private fun SemanticsNode.descriptions() = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    private val SemanticsNode.disabled get() = config.contains(SemanticsProperties.Disabled)

    private fun SemanticsNode.layout(): TextLayoutResult? {
        val out = mutableListOf<TextLayoutResult>()
        config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(out)
        return out.firstOrNull()
    }

    private fun text(label: String) = nodes().firstOrNull { label in it.texts() }
    private fun textContaining(part: String) = nodes().firstOrNull { node -> node.texts().any { part in it } }

    private fun control(label: String) = nodes().firstOrNull { node ->
        node.config.getOrNull(SemanticsProperties.Role) in listOf(Role.Button, Role.Tab) &&
            (label in node.texts() || node.descriptions().any { label == it })
    }

    private fun described(part: String) = nodes().firstOrNull { node -> node.descriptions().any { part in it } }
    private fun clickOn(label: String) = click(checkNotNull(control(label)) { "no control $label" }.boundsInWindow.center)

    private fun scene(content: @androidx.compose.runtime.Composable () -> Unit) {
        scene = ImageComposeScene(width, height, Density(1f)) { ScaledContent(scale) { content() } }
        frame()
    }

    private fun sandbox(w: Int = 960, h: Int = 540, program: String? = null, layout: edu.uconn.cpubuilder.board.BoardLayout? = lectureDatapathLayout()) {
        width = w
        height = h
        holder = BoardStateHolder()
        ui = WorkbenchUi()
        run = if (program != null) RunStateHolder(holder.state, scope, program, tick = { awaitCancellation() }) else RunStateHolder(holder.state, scope, tick = { awaitCancellation() })
        scene { App(holder, ui, run, start = Screen.Sandbox, current = current) }
        if (layout != null) holder.send(BoardEvent.Load(layout))
        frame()
    }

    private fun openLevel(level: Level, w: Int = 960, h: Int = 540, levels: List<Level> = listOf(level)) {
        width = w
        height = h
        store.save(SaveFile(levels.associate { it.id to LevelProgress(completed = true) }))
        app = AppStateHolder(levels, store)
        scene { App(app = app, scope = scope, io = Dispatchers.Unconfined, tick = { }, current = current) }
        app.send(AppEvent.OpenLevel(level.id))
        frame()
        ui = ws.ui
        ws.session!!.send(SessionEvent.StartWork)
        frame()
        frame()
    }

    private fun levelSelect(w: Int, h: Int, done: Boolean = true): AppStateHolder {
        width = w
        height = h
        store.save(SaveFile(if (done) all.associate { it.id to LevelProgress(completed = true) } else emptyMap()))
        app = AppStateHolder(all, store)
        scene { App(app = app, scope = scope, io = Dispatchers.Unconfined, tick = { }, current = current) }
        return app
    }

    private fun level(id: String) = all.first { it.id == id }

    // 2. Selected block

    @Test
    fun `a selected block has a 2 dp outline in the selection colour`() {
        sandbox(1400, 900)
        val pc = holder.state.value.placements.values.first { it.part == "Pc" }
        holder.send(BoardEvent.Select(Selection.Block(pc.id)))
        frame()
        val view = ui.transform(16f)
        val top = ui.boardBounds.top + view.toPx(pc.origin.x + 1.5f, pc.origin.y.toFloat()).y
        val x = (ui.boardBounds.left + view.toPx(pc.origin.x + 1.5f, 0f).x).toInt()
        val image = pixels()
        val rows = (top.toInt() - 4..top.toInt() + 4).count { image.getColor(x, it) == Palette.selected.toArgb() }
        assertTrue(rows >= 2, "the top edge is $rows px of the selection colour, expected at least 2")
        screenshot("board-selected")
    }

    // 3. Level entry zoom

    @Test
    fun `a level with fewer than 6 blocks opens no larger than 125 percent`() {
        openLevel(level("1-1-fetch"), 1400, 900, all)
        frame()
        assertTrue(ws.board.state.value.placements.size < 6)
        assertTrue(ui.zoom <= 1.25f + 0.001f, "zoom ${ui.zoom}")
        screenshot("parts-level")
    }

    // 4. Notice goes with the next board edit

    @Test
    fun `the undo notice goes as soon as the player edits the board again`() {
        sandbox(1400, 900)
        val pc = holder.state.value.placements.values.first { it.part == "Pc" }
        holder.send(BoardEvent.RemoveComponent(pc.id))
        frame()
        assertNotNull(text("PC removed"))
        assertNotNull(control("Undo"))
        val free = Cell(70, 70)
        holder.send(BoardEvent.PlaceComponent("Adder", free))
        frame()
        assertNull(text("PC removed"), "placing a part dismisses the chip")
        val adder = holder.state.value.placements.values.last()
        holder.send(BoardEvent.RemoveComponent(adder.id))
        frame()
        assertNotNull(text("Add removed"))
        holder.send(BoardEvent.PlaceComponent("Adder", free))
        holder.send(BoardEvent.MoveComponent(holder.state.value.placements.values.last().id, Cell(80, 70)))
        frame()
        assertNull(textContaining("removed"), "moving a part does too")
    }

    // 5 to 7. Inspector

    private fun card() = checkNotNull(nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.PaneTitle) == "Block details" }).boundsInWindow

    @Test
    fun `the inspector lives at the bottom right of the board and never at a top corner`() {
        sandbox(1400, 900)
        val margin = InspectorLayout.margin.value
        for (placement in holder.state.value.placements.values) {
            holder.send(BoardEvent.Select(Selection.Block(placement.id)))
            frame()
            val card = card()
            val board = ui.boardBounds
            assertTrue(card.bottom > board.bottom - margin - 2f, "${placement.id}: card $card is on the bottom edge of $board")
            val atEnd = card.right > board.right - margin - 2f
            val atStart = card.left < board.left + margin + 2f
            assertTrue(atEnd || atStart, "${placement.id}: a bottom corner")
            if (atStart) {
                val view = ui.transform(16f)
                val shape = Shapes.of(placement.component)
                val block = Rect(
                    board.topLeft + view.toPx(placement.origin.x.toFloat(), placement.origin.y.toFloat()),
                    board.topLeft + view.toPx((placement.origin.x + shape.width).toFloat(), (placement.origin.y + shape.height).toFloat()),
                )
                val home = Rect(board.right - margin - 320f, board.bottom - margin - card.height, board.right - margin, board.bottom - margin)
                assertTrue(home.overlaps(block), "${placement.id} stepped aside to the left although the home corner was free")
            }
        }
    }

    @Test
    fun `the corner is the bottom right unless the block would be covered there`() {
        val board = Size(1000f, 600f)
        val card = Size(320f, 270f)
        assertEquals(InspectorCorner.BottomEnd, inspectorCorner(Rect(100f, 100f, 200f, 200f), board, card, 12f))
        assertEquals(InspectorCorner.BottomEnd, inspectorCorner(Rect(700f, 20f, 800f, 80f), board, card, 12f))
        assertEquals(InspectorCorner.BottomStart, inspectorCorner(Rect(800f, 400f, 900f, 500f), board, card, 12f))
        assertEquals(InspectorCorner.BottomEnd, inspectorCorner(Rect(0f, 0f, 1000f, 600f), board, card, 12f), "covered everywhere: the home corner")
        assertTrue(InspectorCorner.entries.all { it.name.startsWith("Bottom") })
    }

    @Test
    fun `the inspector says what the block does, in two groups of ports with long names wrapping`() {
        sandbox(1400, 900)
        val adder = holder.state.value.placements.values.first { it.part == "Adder" }
        holder.send(BoardEvent.Select(Selection.Block(adder.id)))
        frame()
        assertNotNull(text("Adds its two inputs."))
        assertNotNull(text("IN"))
        assertNotNull(text("OUT"))
        val header = checkNotNull(text("PORT")).boundsInWindow
        assertEquals(header.left, checkNotNull(text("A")).boundsInWindow.left, 0.5f)
        close()
        sandbox(1400, 900, layout = pipelinedDatapathLayout())
        val register = holder.state.value.placements.values.first { it.component.inputs.any { p -> p.name == "Instruction[30,14-12] in" } }
        holder.send(BoardEvent.Select(Selection.Block(register.id)))
        frame()
        val long = checkNotNull(nodes().firstOrNull { "Instruction[30,14-12] in" in it.texts() })
        assertEquals("Instruction[30,14-12] in", long.texts().single(), "the whole name is there, not cut")
        assertTrue(long.layout()!!.lineCount >= 2, "the name wraps to a second line")
        assertFalse(long.layout()!!.hasVisualOverflow)
        screenshot("inspector-pipeline-register")
    }

    @Test
    fun `every part in the catalog has a description of its own`() {
        val seen = mutableSetOf<String>()
        for (part in Catalog.parts) {
            val description = Shapes.of(part.create()).description
            assertTrue(description.isNotBlank() && description.endsWith("."), "${part.name} has a sentence")
            seen += description
        }
        assertTrue(seen.size >= 15)
    }

    // 8 and 9. Toolbar readout and speed

    @Test
    fun `the cycle readout always shows a state after the value and keeps its width`() {
        sandbox(1400, 900, program = "add x1, x1, x1")
        fun readout() = checkNotNull(nodes().firstOrNull { "Cycle" in it.descriptions() || "CYCLE" in it.texts() || it.texts().any { t -> t.startsWith("CYCLE") } }).boundsInWindow
        assertNotNull(text("READY"))
        val width = readout().width
        assertTrue(width < 230f && width > 150f, "sized to its content: $width")
        clickOn("Step")
        assertNotNull(text("HALTED"))
        assertEquals(width, readout().width, 0.5f)
        run.send(RunEvent.LoadProgram("add x1, x1, x32"))
        frame()
        assertNotNull(text("NOT ASSEMBLED"))
        assertEquals(width, readout().width, 0.5f)
        run.send(RunEvent.LoadProgram(""))
        frame()
        assertNotNull(text("NO PROGRAM"))
        assertEquals(width, readout().width, 0.5f)
        run.send(RunEvent.LoadProgram("loop: beq x0, x0, loop"))
        run.send(RunEvent.Run(true))
        frame()
        assertNotNull(text("RUNNING"))
        assertEquals(width, readout().width, 0.5f)
        run.send(RunEvent.Run(false))
        screenshot("toolbar-sandbox")
    }

    @Test
    fun `the longest tag fits the column the readout reserves for it`() {
        var widest = 0f
        val scene = ImageComposeScene(100, 100, Density(1f)) {
            val measurer = androidx.compose.ui.text.rememberTextMeasurer()
            widest = RunTag.entries.maxOf { measurer.measure(it.label, edu.uconn.cpubuilder.ui.theme.Type.label, softWrap = false).size.width.toFloat() }
        }
        scene.render(0)
        scene.close()
        assertTrue(widest <= edu.uconn.cpubuilder.ui.ToolbarLayout.TAG_WIDTH, "$widest dp of text in ${edu.uconn.cpubuilder.ui.ToolbarLayout.TAG_WIDTH}")
        assertTrue(widest > edu.uconn.cpubuilder.ui.ToolbarLayout.TAG_WIDTH - 8, "and the column is not wasteful: $widest")
        assertEquals(RunTag.NotAssembled.label.length, RunTag.entries.maxOf { it.label.length })
    }

    @Test
    fun `speed is a button that reads Speed and the value, and just the value on the narrow form`() {
        sandbox(1400, 900)
        val speed = checkNotNull(control("Speed 4×"))
        assertEquals(Role.Button, speed.config.getOrNull(SemanticsProperties.Role))
        assertTrue("Speed 4×, change" in speed.descriptions())
        clickOn("Speed 4×")
        assertEquals(16, run.state.value.speed)
        assertNotNull(control("Speed 16×"))
        close()
        sandbox(960, 540)
        val narrow = checkNotNull(control("Speed 4×, change"))
        assertEquals(listOf("4×"), narrow.texts())
    }

    // 10. Tooltip

    private fun tipShown(name: String) = nodes().any { name in it.texts() && it.config.getOrNull(SemanticsProperties.Role) == null }

    @Test
    fun `an icon only control gets a tooltip after 600 ms of hover, at once after another, and on keyboard focus`() {
        sandbox(960, 540)
        val undo = checkNotNull(control("Undo")).boundsInWindow
        val redo = checkNotNull(control("Redo")).boundsInWindow
        hover(undo.center)
        frames(30)
        assertFalse(tipShown("Ctrl+Z"), "nothing before the delay")
        frames(12)
        assertTrue(tipShown("Ctrl+Z"), "name and key after 600 ms")
        assertTrue(tipShown("Undo") || nodes().any { "Undo" in it.texts() })
        screenshot("tooltip")
        hover(redo.center)
        frames(2)
        assertFalse(tipShown("Ctrl+Z"), "the first one leaves at once")
        assertTrue(tipShown("Ctrl+Y"), "the next one comes at once")
        hover(Offset(500f, 300f))
        frame()
        assertFalse(tipShown("Ctrl+Y"))
        Thread.sleep(350)
        hover(undo.center)
        frames(20)
        assertFalse(tipShown("Ctrl+Z"), "after a pause the delay applies again")
        hover(Offset(500f, 300f))
        frame()
        var tries = 0
        while (!tipShown("Ctrl+R") && tries++ < 8) tab()
        assertTrue(tipShown("Ctrl+R"), "keyboard focus on Restart shows its tooltip without a delay")
    }

    @Test
    fun `the speed, zoom, UI, chevron and help buttons have tooltips`() {
        sandbox(1400, 900)
        for ((control, tip) in listOf(
            "Speed 4×, change" to "Change speed", "Fit the circuit in the board" to "Fit the circuit in the board",
            "Collapse panel" to "Collapse panel", "Help (F1)" to "Help",
        )) {
            hover(Offset(5f, 5f))
            frames(3)
            hover(checkNotNull(described(control)) { control }.boundsInWindow.center)
            frames(40)
            assertTrue(nodes().any { tip in it.texts() && it.config.getOrNull(SemanticsProperties.Role) == null }, "tooltip for $control")
        }
    }

    // 11. Dock chevron

    @Test
    fun `the dock has a chevron that collapses and expands it, and clicking the active tab still collapses`() {
        sandbox(1400, 900)
        val open = ui.dockHeightIn(900.dp)
        assertNotNull(control("Collapse panel"))
        screenshot("dock-chevron")
        clickOn("Collapse panel")
        assertTrue(ui.dockCollapsed)
        assertNull(control("Collapse panel"))
        clickOn("Expand panel")
        assertFalse(ui.dockCollapsed)
        assertEquals(open, ui.dockHeightIn(900.dp))
        clickOn("Program")
        assertTrue(ui.dockCollapsed, "the active tab still collapses")
        assertNotNull(control("Expand panel"))
        val chevron = checkNotNull(control("Expand panel")).boundsInWindow
        assertTrue(chevron.right > 1400f - 40f, "at the right end of the tab row: $chevron")
    }

    // 12. Status strip

    @Test
    fun `a strip notice is never cut before the next instruction is, and the pipeline notice is not repeated on the pipeline tab`() {
        sandbox(1400, 900, program = "loop: beq x0, x0, loop")
        holder.send(BoardEvent.Load(pipelinedDatapathLayout()))
        frame()
        val missing = holder.state.value.placements.values.first { it.part == "MemWb" || it.component.type == "MemWb" }
        holder.send(BoardEvent.RemoveComponent(missing.id))
        frame()
        val notice = checkNotNull(textContaining("The pipeline needs exactly one"))
        assertTrue(notice.boundsInWindow.top >= 900f - 24f, "in the strip while the Pipeline tab is not open")
        assertFalse(notice.layout()!!.isLineEllipsized(0), "the strip notice is whole")
        assertTrue(notice.boundsInWindow.right <= checkNotNull(described("Fit the circuit")).boundsInWindow.left)
        clickOn("Pipeline")
        val inTab = nodes().filter { n -> n.texts().any { it.startsWith("The pipeline needs exactly one") } }
        assertEquals(1, inTab.size, "shown once, in the tab")
        assertTrue(inTab.single().boundsInWindow.top < 900f - 24f - 30f)
        clickOn("Program")
        assertEquals(1, nodes().count { n -> n.texts().any { it.startsWith("The pipeline needs exactly one") } })
        assertTrue(checkNotNull(textContaining("The pipeline needs exactly one")).boundsInWindow.top >= 900f - 24f)
        close()
        sandbox(960, 540, program = "loop: beq x0, x0, loop")
        holder.send(BoardEvent.Load(pipelinedDatapathLayout()))
        holder.send(BoardEvent.RemoveComponent(holder.state.value.placements.values.first { it.component.type == "MemWb" }.id))
        frame()
        assertNotNull(text("PC"))
        assertNull(text("Next"), "Next gives way first: ${text("Next")?.boundsInWindow} ${textContaining("The pipeline needs exactly one")?.boundsInWindow} ${text("PC")?.boundsInWindow}")
        assertNotNull(textContaining("The pipeline needs exactly one"))
    }

    // 13. Memory tab

    @Test
    fun `lw and sw levels get a Memory tab with the words the program wrote`() {
        sandbox(1400, 900, program = "add x1, x5, x18\nsw x1, 0(x0)\nlw x2, 0(x0)")
        assertNotNull(control("Memory"), "the board has a data memory")
        clickOn("Memory")
        assertNotNull(text("Nothing in data memory yet."))
        repeat(3) { clickOn("Step") }
        assertNull(text("Nothing in data memory yet."))
        assertNotNull(text("0x00000000"))
        assertNotNull(text("0x0000000B"))
        screenshot("memory-tab")
        close()
        sandbox(1400, 900, layout = null)
        assertNull(control("Memory"), "no data memory block, no tab: ${control("Memory")?.let { it.texts() to it.descriptions() to it.boundsInWindow }}")
    }

    @Test
    fun `memory rows list written words by address, the changed ones marked, a zero written still shown`() {
        val before = edu.uconn.cpubuilder.core.cpu.Memory.ofWords(mapOf(0x10 to 7, 0x4 to 3))
        val rows = memoryRows(before, null)
        assertEquals(listOf(0x4, 0x10), rows.map { it.address })
        assertTrue(rows.none { it.changed })
        val after = before.storeWord(0x10, 0).storeWord(0x20, 9)
        val next = memoryRows(after, before)
        assertEquals(listOf(0x4, 0x10, 0x20), next.map { it.address })
        assertEquals(listOf(false, true, true), next.map { it.changed })
        assertEquals(0, next[1].word)
    }

    // 14. Level panel

    @Test
    fun `a verdict scrolls into view, and on a short window the brief is cut to 4 lines with Show all`() {
        val long = level("3-4-sum-array").copy(brief = List(14) { "A sentence of the contract brief." }.joinToString(" "))
        openLevel(long, 960, 540)
        fun briefHeight() = checkNotNull(textContaining("A sentence of the contract brief.")).boundsInWindow.height
        assertTrue(briefHeight() in 60f..80f, "four lines: ${briefHeight()}")
        clickOn("Show all")
        assertTrue(briefHeight() > 8 * 19f, "expanded ${briefHeight()}")
        assertNotNull(control("Show less"))
        wheel(Offset(width - 100f, 200f), 400f)
        clickOn("Show less")
        wheel(Offset(width - 100f, 200f), -2000f)
        assertTrue(briefHeight() in 60f..80f, "after Show less ${briefHeight()}")
        assertTrue(briefHeight() in 60f..80f, "back to ${briefHeight()}")
        clickOn("Show all")
        ws.session!!.send(SessionEvent.RunTests)
        frames(40)
        val shownVerdict = checkNotNull(ws.session!!.state.value.result).text
        val verdict = checkNotNull(textContaining(shownVerdict.take(24)) ) { "no verdict text '$shownVerdict'" }.boundsInWindow
        val buttons = checkNotNull(control("Run tests")).boundsInWindow
        assertTrue(verdict.bottom <= buttons.top && verdict.top >= 44f, "the verdict is fully in view: $verdict above $buttons")
        screenshot("small-window-960x540")
    }

    @Test
    fun `on a tall window the brief is shown whole with no toggle`() {
        openLevel(level("3-4-sum-array"), 1400, 900)
        assertNull(control("Show all"))
    }

    // 15. Reset program

    @Test
    fun `Reset program raises a notice with Undo that brings the player's program back`() {
        val sum = level("3-4-sum-array")
        openLevel(sum, 1400, 900)
        val mine = "add x1, x2, x3 # mine"
        ws.run.send(RunEvent.EditProgram(mine))
        frame()
        clickOn("Reset program")
        assertEquals(sum.program!!.starter, ws.run.state.value.source)
        assertNotNull(text("Program reset"))
        assertEquals(mine, ws.run.state.value.programReset)
        click(checkNotNull(nodes().first { "Undo" in it.texts() && "Program reset" !in it.texts() && it.boundsInWindow.top > 44f && it.boundsInWindow.top < 300f }).boundsInWindow.center)
        assertEquals(mine, ws.run.state.value.source)
        assertNull(text("Program reset"))
    }

    // 16. Results

    @Test
    fun `the encode results card is as tall as its content with no stats band`() {
        openLevel(encodeLevel(), 1400, 900)
        ws.session!!.send(SessionEvent.EditAnswer(0, "0x003100B3"))
        ws.session!!.send(SessionEvent.CheckAnswer(0))
        ws.session!!.send(SessionEvent.EditAnswer(1, "add x1, x2, x3"))
        ws.session!!.send(SessionEvent.CheckAnswer(1))
        ws.session!!.send(SessionEvent.EditAnswer(2, "8"))
        ws.session!!.send(SessionEvent.CheckAnswer(2))
        frames(2)
        val next = checkNotNull(control("Next level")).boundsInWindow
        val title = checkNotNull(text("Contract complete")).boundsInWindow
        assertTrue(next.bottom - title.top < 190f, "no blank band: ${next.bottom - title.top}")
    }

    // 17. Hints

    @Test
    fun `the hint button counts the hints and ends as All hints shown, disabled`() {
        val fetch = level("1-1-fetch")
        openLevel(fetch, 1400, 900)
        val total = fetch.hints.size
        assertNotNull(control("Show a hint (1 of $total)"))
        clickOn("Show a hint (1 of $total)")
        assertNotNull(control("Show a hint (2 of $total)"))
        repeat(total - 1) { ws.session!!.send(SessionEvent.ShowHint) }
        frame()
        assertTrue(checkNotNull(control("All hints shown")).disabled)
    }

    // 18. Encode

    @Test
    fun `the encode panel counts the correct answers and its reference cells keep their text off the borders`() {
        openLevel(encodeLevel(), 1400, 900)
        assertNotNull(text("0 of 3 correct"))
        ws.session!!.send(SessionEvent.EditAnswer(0, "0x003100B3"))
        ws.session!!.send(SessionEvent.CheckAnswer(0))
        frame()
        assertNotNull(text("1 of 3 correct"))
        assertTrue(checkNotNull(text("imm[4:1|11]")).boundsInWindow.width > 0f)
        screenshot("encode-wide")
        for (total in listOf(300, 480, 560, 600)) {
            val bits = listOf(7, 5, 5, 3, 5, 7)
            val mins = listOf(60, 40, 40, 53, 40, 53)
            val widths = edu.uconn.cpubuilder.ui.levels.fieldWidths(total, bits, mins)
            assertTrue(widths.zip(mins).all { (w, m) -> w >= m }, "at $total: $widths")
            assertTrue(widths.sum() <= total || widths.sum() == mins.sum(), "at $total: $widths")
        }
        assertEquals(listOf(70, 50, 50, 30, 50, 70), edu.uconn.cpubuilder.ui.levels.fieldWidths(320, listOf(7, 5, 5, 3, 5, 7), listOf(10, 10, 10, 10, 10, 10)))
    }

    // 19 to 22. Level select

    @Test
    fun `the next card is outlined in the interface blue and a locked card says what to finish first`() {
        levelSelect(1400, 900, done = false)
        val first = LevelSelectLayout.cardCenter(1, 0, all.groupingBy { it.era }.eachCount(), 1400)
        val edge = pixels().getColor(first.x.toInt(), (first.y - LevelSelectLayout.CARD_HEIGHT / 2f).toInt())
        assertEquals(Palette.data.toArgb(), edge, "the NEXT card's border")
        assertNotNull(text("NEXT"))
        assertNotNull(text("Finish ${all[0].title} first"))
        screenshot("level-select")
    }

    @Test
    fun `all 20 levels fit at 1400 by 900 with no scrolling and the scale button sits beside help`() {
        levelSelect(1400, 900)
        val perEra = all.groupingBy { it.era }.eachCount()
        val content = (1..6).sumOf { LevelSelectLayout.eraHeight(perEra[it] ?: 0, 1400) } + 1
        assertTrue(content <= 900 - LevelSelectLayout.HEADER, "content $content in ${900 - LevelSelectLayout.HEADER}")
        val before = checkNotNull(text(all.last().title)).boundsInWindow
        wheel(Offset(700f, 500f), 1000f)
        assertEquals(before, checkNotNull(text(all.last().title)).boundsInWindow, "nothing scrolled")
        close()
        width = 1400
        height = 900
        store.save(SaveFile(emptyMap()))
        app = AppStateHolder(all, store)
        scene { App(app = app, scope = scope, io = Dispatchers.Unconfined, tick = { }, current = current) }
        val scaleButton = checkNotNull(described("Change the UI scale")).boundsInWindow
        val help = checkNotNull(described("Help (F1)")).boundsInWindow
        assertTrue(scaleButton.right < help.left && help.left - scaleButton.right <= 16f, "beside help: $scaleButton $help")
        assertEquals(help.center.y, scaleButton.center.y, 1f)
    }

    @Test
    fun `a hairline sits under the level select header while the list is scrolled`() {
        levelSelect(1400, 600)
        wheel(Offset(700f, 400f), 300f)
        val image = pixels()
        assertEquals(Palette.line.toArgb(), image.getColor(10, LevelSelectLayout.HEADER), "hairline under the header")
    }

    // 23. 24. Help

    @Test
    fun `the help sheet is as tall as its content up to the window less 96 dp and lists the panels`() {
        sandbox(1400, 1400)
        ui.helpOpen = true
        frames(2)
        val sheet = checkNotNull(nodes().firstOrNull { "Close help" in it.texts() })
        val title = checkNotNull(text("Help")).boundsInWindow
        val last = checkNotNull(textContaining("Ctrl is Cmd")).boundsInWindow
        assertNotNull(text("PANELS"))
        for (phrase in listOf("Drag its top edge", "empty, 0, 1, X", "Click a test to load its program", "Click Speed", "zoom fits the circuit")) {
            assertNotNull(textContaining(phrase), phrase)
        }
        assertTrue(sheet.boundsInWindow.bottom > 0f && last.bottom < 1400f - 96f)
        val tall = title.top
        assertTrue(tall > 150f, "a tall window leaves room around the sheet: $tall")
        close()
        sandbox(960, 540)
        ui.helpOpen = true
        frames(2)
        val small = checkNotNull(text("Help")).boundsInWindow
        assertTrue(small.top >= 24f, "the sheet stays inside the window less 96 dp: $small")
        screenshot("help-sheet")
    }

    // 25. Scroll fades

    @Test
    fun `a scrolling region fades into its background at the edge that has more content`() {
        width = 200
        height = 200
        scene {
            Box(Modifier.size(200.dp).background(Color.Black)) {
                val state = androidx.compose.foundation.rememberScrollState()
                fadeState = state
                ScrollColumn(Modifier.fillMaxSize(), state = state, fade = Color.Black) {
                    Box(Modifier.fillMaxSize().height(800.dp).background(Color.White))
                }
            }
        }
        frame()
        val top = pixels()
        assertEquals(Color.White.toArgb(), top.getColor(50, 2), "no fade at the top edge of content at the start")
        val bottomRow = (200 - ScrollFadeHeight.value.toInt() / 2)
        assertTrue(top.getColor(50, bottomRow) != Color.White.toArgb(), "a fade at the bottom while more content is below")
        runBlockingScroll(fadeState!!, 300)
        frame()
        val middle = pixels()
        assertTrue(middle.getColor(50, 2) != Color.White.toArgb() && middle.getColor(50, 197) != Color.White.toArgb(), "both edges fade mid-way")
        runBlockingScroll(fadeState!!, 100000)
        frame()
        val end = pixels()
        assertEquals(Color.White.toArgb(), end.getColor(50, 197), "no fade at the bottom at the end")
        assertTrue(end.getColor(50, 2) != Color.White.toArgb())
    }

    private var fadeState: androidx.compose.foundation.ScrollState? = null

    private fun runBlockingScroll(state: androidx.compose.foundation.ScrollState, to: Int) {
        kotlinx.coroutines.runBlocking { state.scrollTo(to) }
    }

    // 27. Pipeline summary

    @Test
    fun `the stage summary above the pipeline grid starts at the left edge and is not spread across the window`() {
        sandbox(1400, 900, layout = pipelinedDatapathLayout())
        clickOn("Pipeline")
        repeat(2) { clickOn("Step") }
        val lines = nodes().filter { n -> n.texts().any { it.startsWith("IF: ") || it.startsWith("ID: ") || it.startsWith("EX: ") || it.startsWith("MEM: ") || it.startsWith("WB: ") } }
            .sortedBy { it.boundsInWindow.left }
        assertEquals(5, lines.size)
        assertEquals(14f, lines.first().boundsInWindow.left, 1f)
        for ((a, b) in lines.zipWithNext()) assertEquals(16f, b.boundsInWindow.left - a.boundsInWindow.right, 1f, "neighbours sit together")
        assertTrue(lines.last().boundsInWindow.right < 1400f - 150f, "the line does not reach the right edge")
    }
}
