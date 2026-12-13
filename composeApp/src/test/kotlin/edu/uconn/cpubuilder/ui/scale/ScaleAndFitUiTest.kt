package edu.uconn.cpubuilder.ui.scale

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
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import edu.uconn.cpubuilder.App
import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.board.lectureDatapathLayout
import edu.uconn.cpubuilder.board.pipelinedDatapathLayout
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
import edu.uconn.cpubuilder.state.SessionEvent
import edu.uconn.cpubuilder.ui.CurrentWorkspace
import edu.uconn.cpubuilder.ui.WorkbenchLayout
import edu.uconn.cpubuilder.ui.WorkbenchUi
import edu.uconn.cpubuilder.ui.board.FIT_MAX_ZOOM
import edu.uconn.cpubuilder.ui.board.ViewTransform
import edu.uconn.cpubuilder.ui.board.fitPlacements
import edu.uconn.cpubuilder.ui.board.tagReserve
import edu.uconn.cpubuilder.ui.handleScaleShortcut
import edu.uconn.cpubuilder.ui.handleShortcut
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.EncodedImageFormat

@OptIn(InternalComposeUiApi::class)
class ScaleAndFitUiTest {
    private var scene: ImageComposeScene? = null
    private var clock = 0L
    private val current = CurrentWorkspace()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val store = SaveStore(Files.createTempDirectory("cpu-builder-scale").resolve("save.json"))
    private val bundled = LevelLoader.loadAll()
    private val preference = MemoryScalePreference()
    private var window by mutableStateOf(DpSize(1400.dp, 900.dp))
    private var scale = UiScaleState(preference, null, SCALE_STEPS)

    @AfterTest
    fun close() = scene?.close() ?: Unit

    private val ws get() = checkNotNull(current.value)
    private val ui get() = ws.ui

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

    private fun key(key: Key, shift: Boolean = false): Boolean {
        val event = KeyEvent(key, KeyEventType.KeyDown, isCtrlPressed = true, isShiftPressed = shift)
        return (handleScaleShortcut(event, scale) || current.value?.let { handleShortcut(event, it) } == true).also { frame() }
    }

    private fun described(text: String): Rect {
        fun walk(node: SemanticsNode): List<SemanticsNode> =
            (if (node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(text) == true) listOf(node) else emptyList()) + node.children.flatMap(::walk)
        return checkNotNull(scene).semanticsOwners.flatMap { walk(it.rootSemanticsNode) }.first().boundsInWindow
    }

    private fun sandbox(width: Int, height: Int, factor: Int = 100, holder: BoardStateHolder = BoardStateHolder(), source: String? = null, canvas: Pair<Int, Int> = width to height): BoardStateHolder {
        scale = UiScaleState(preference, factor.toString(), SCALE_STEPS)
        window = DpSize(width.dp, height.dp)
        val run = if (source != null) RunStateHolder(holder.state, scope, source, tick = { }) else RunStateHolder(holder.state, scope, tick = { })
        scene = ImageComposeScene(canvas.first, canvas.second, Density(1f)) {
            ScaledContent(scale) { Box(Modifier.size(window.width, window.height)) { App(holder, WorkbenchUi(), run, start = Screen.Sandbox, current = current) } }
        }
        frame()
        return holder
    }

    private fun levelScene(id: String, width: Int, height: Int, factor: Int = 100) {
        store.save(SaveFile(bundled.associate { it.id to LevelProgress(completed = true) }))
        val app = AppStateHolder(bundled, store)
        scale = UiScaleState(preference, factor.toString(), SCALE_STEPS)
        scene = ImageComposeScene(width, height, Density(1f)) {
            ScaledContent(scale) { App(app = app, scope = scope, io = Dispatchers.Unconfined, tick = { }, current = current) }
        }
        frame()
        app.send(AppEvent.OpenLevel(id))
        frame()
        ws.session!!.send(SessionEvent.StartWork)
        frame()
        frame()
    }

    @Test
    fun `at 150 percent every control sits at one and a half times its 100 percent position`() {
        sandbox(1400, 900)
        val boardOne = ui.boardBounds
        val rowOne = ui.partRowCenters.getValue("Alu")
        val buttonOne = described("Change the UI scale")
        close()
        sandbox(2100, 1350, factor = 150)
        ws.board.send(BoardEvent.Load(lectureDatapathLayout()))
        frame()
        ui.fitView()
        frame()
        assertEquals(boardOne.left * 1.5f, ui.boardBounds.left, 1f)
        assertEquals(boardOne.top * 1.5f, ui.boardBounds.top, 1f)
        assertEquals(boardOne.right * 1.5f, ui.boardBounds.right, 1.5f)
        assertEquals(boardOne.bottom * 1.5f, ui.boardBounds.bottom, 1.5f)
        assertEquals(rowOne.x * 1.5f, ui.partRowCenters.getValue("Alu").x, 1.5f)
        // A 27 dp row is 40.5 px at 150 percent and layout rounds each row, so the drift grows by half a pixel per row above this one.
        assertEquals(rowOne.y * 1.5f, ui.partRowCenters.getValue("Alu").y, 3f)
        val buttonOneAndHalf = described("Change the UI scale")
        assertEquals(buttonOne.center.x * 1.5f, buttonOneAndHalf.center.x, 1.5f)
        assertEquals(buttonOne.center.y * 1.5f, buttonOneAndHalf.center.y, 1.5f)
        assertEquals(buttonOne.width * 1.5f, buttonOneAndHalf.width, 1.5f)
        screenshot("scale-150")
    }

    @Test
    fun `clicking the UI button cycles the scale and leaves the board and run alone`() {
        val holder = sandbox(1400, 900)
        holder.send(BoardEvent.PlaceComponent("Alu", Cell(10, 10)))
        frame()
        val before = holder.state.value
        val runBefore = ws.run.state.value
        click(described("Change the UI scale").center)
        assertEquals(125, scale.percent)
        assertEquals(125, preference.load())
        assertTrue(before === holder.state.value)
        assertTrue(runBefore === ws.run.state.value)
        assertEquals(setOf("alu1"), holder.state.value.placements.keys)
        click(described("Change the UI scale").center)
        assertEquals(150, scale.percent)
        click(described("Change the UI scale").center)
        click(described("Change the UI scale").center)
        assertEquals(100, scale.percent)
    }

    @Test
    fun `ctrl equals ctrl plus and ctrl minus change the scale on the level select screen`() {
        scale = UiScaleState(preference, null, SCALE_STEPS)
        scene = ImageComposeScene(1400, 900, Density(1f)) { ScaledContent(scale) { App(current = current) } }
        frame()
        assertEquals(null, current.value)
        assertTrue(key(Key.Equals))
        assertEquals(125, scale.percent)
        assertTrue(key(Key.Equals, shift = true))
        assertEquals(150, scale.percent)
        assertTrue(key(Key.Plus))
        assertEquals(200, scale.percent)
        assertTrue(key(Key.Minus))
        assertEquals(150, scale.percent)
        assertTrue(key(Key.NumPadSubtract))
        assertEquals(125, scale.percent)
        assertEquals(125, preference.load())
    }

    @Test
    fun `the zoom button and ctrl 0 fit the circuit and ctrl 1 shows it at 100 percent`() {
        val holder = sandbox(1400, 900)
        holder.send(BoardEvent.Load(lectureDatapathLayout()))
        frame()
        val expected = fitPlacements(holder.state.value.placements.values, ui.boardBounds.size, 16f, tagReserve(Density(1f)))!!
        assertEquals(1f, ui.zoom)
        click(described("Fit the circuit in the board").center)
        assertEquals(expected.zoom, ui.zoom, 0.0001f)
        assertEquals(expected.pan.x, ui.pan.x, 0.01f)
        assertTrue(ui.zoom <= FIT_MAX_ZOOM)
        ui.apply(ViewTransform(Offset(50f, 50f), 1.7f))
        assertTrue(key(Key.Zero))
        assertEquals(expected.zoom, ui.zoom, 0.0001f)
        assertTrue(key(Key.One))
        assertEquals(1f, ui.zoom)
        ui.textFocusChanged(true)
        ui.apply(ViewTransform(Offset(50f, 50f), 1.7f))
        key(Key.Zero)
        assertEquals(1.7f, ui.zoom)
        ui.textFocusChanged(false)
    }

    @Test
    fun `a resize refits only when the view was not moved by hand`() {
        val holder = sandbox(1400, 900, canvas = 1800 to 1100)
        holder.send(BoardEvent.Load(lectureDatapathLayout()))
        frame()
        ui.fitView()
        frame()
        val fitted = ui.zoom
        window = DpSize(1800.dp, 1100.dp)
        frame()
        frame()
        assertNotEquals(fitted, ui.zoom)
        val grown = fitPlacements(holder.state.value.placements.values, ui.boardBounds.size, 16f, tagReserve(Density(1f)))!!
        assertEquals(grown.zoom, ui.zoom, 0.0001f)

        val scene = checkNotNull(scene)
        val over = ui.boardBounds.center
        scene.sendPointerEvent(PointerEventType.Move, over)
        scene.sendPointerEvent(PointerEventType.Scroll, over, scrollDelta = Offset(0f, -2f))
        frame()
        val touched = ui.zoom
        val pan = ui.pan
        window = DpSize(1400.dp, 900.dp)
        frame()
        frame()
        assertEquals(touched, ui.zoom)
        assertEquals(pan, ui.pan)
        key(Key.Zero)
        assertNotEquals(touched, ui.zoom)
    }

    @Test
    fun `raising the scale keeps the loaded circuit and a fitted view stays fitted`() {
        val holder = sandbox(2100, 1350)
        holder.send(BoardEvent.Load(lectureDatapathLayout()))
        frame()
        ui.fitView()
        frame()
        val before = holder.state.value
        scale.set(150)
        frame()
        frame()
        assertTrue(before === holder.state.value)
        val expected = fitPlacements(before.placements.values, ui.boardBounds.size, 24f, tagReserve(Density(1.5f)))!!
        assertEquals(expected.zoom, ui.zoom, 0.001f)
        assertEquals(expected.pan.x, ui.pan.x, 1f)
    }

    @Test
    fun `screenshots of the datapath levels at a small and a large window`() {
        levelScene("3-4-sum-array", 960, 540)
        stepAFewCycles()
        screenshot("small-window-960x540")
        close()
        levelScene("3-4-sum-array", 2560, 1440)
        stepAFewCycles()
        screenshot("large-window-2560x1440")
        close()
        levelScene("5-1-forward-to-alu", 1920, 1080)
        stepAFewCycles()
        screenshot("pipeline-fitted")
    }

    private fun stepAFewCycles() {
        repeat(4) { ws.run.send(RunEvent.Step) }
        frame()
    }
}
