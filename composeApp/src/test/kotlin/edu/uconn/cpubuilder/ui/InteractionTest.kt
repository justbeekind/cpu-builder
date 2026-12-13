package edu.uconn.cpubuilder.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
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
import edu.uconn.cpubuilder.App
import edu.uconn.cpubuilder.board.lectureDatapathLayout
import edu.uconn.cpubuilder.game.level.LevelLoader
import edu.uconn.cpubuilder.game.progress.LevelProgress
import edu.uconn.cpubuilder.game.progress.SaveFile
import edu.uconn.cpubuilder.game.progress.SaveStore
import edu.uconn.cpubuilder.state.AppStateHolder
import edu.uconn.cpubuilder.state.BoardEvent
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.RunStateHolder
import edu.uconn.cpubuilder.state.Screen
import edu.uconn.cpubuilder.ui.frame.WindowChrome
import edu.uconn.cpubuilder.ui.levels.LevelSelectLayout
import edu.uconn.cpubuilder.ui.theme.Palette
import edu.uconn.cpubuilder.ui.theme.SectionLabel
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap

private const val W = 1400
private const val H = 900
private const val LOOP = "loop: beq x0, x0, loop"

/** One clickable to probe: where its fill shows, where its focus ring would be, and the fill it has at rest. */
private class Probe(val center: Offset, val inside: Offset, val ring: Offset, val rest: Int)

@OptIn(InternalComposeUiApi::class)
class InteractionTest {
    private var scene: ImageComposeScene? = null
    private var clock = 0L
    private val current = CurrentWorkspace()
    private val scope = CoroutineScope(Dispatchers.Unconfined)

    @AfterTest
    fun close() = scene?.close() ?: Unit

    private fun frame() = checkNotNull(scene).let { it.render(clock.also { clock += 16_000_000 }).let { _ -> it.render(clock) } }

    private fun pixel(at: Offset) = Bitmap.makeFromImage(frame()).getColor(at.x.toInt(), at.y.toInt())

    private fun move(to: Offset) {
        checkNotNull(scene).sendPointerEvent(PointerEventType.Move, to)
        frame()
    }

    private fun press(at: Offset) {
        move(at)
        checkNotNull(scene).sendPointerEvent(PointerEventType.Press, at, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
        frame()
    }

    private fun release(at: Offset) {
        checkNotNull(scene).sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
        frame()
    }

    private fun click(at: Offset) {
        press(at)
        release(at)
    }

    private fun tab() {
        checkNotNull(scene).sendKeyEvent(KeyEvent(Key.Tab, KeyEventType.KeyDown))
        checkNotNull(scene).sendKeyEvent(KeyEvent(Key.Tab, KeyEventType.KeyUp))
        frame()
    }

    // Mirrors Window(onPreviewKeyEvent, onKeyEvent): the focused node sees the key first, the window shortcut handler only gets what it left.
    private fun send(key: Key): Boolean {
        val event = KeyEvent(key, KeyEventType.KeyDown)
        return (checkNotNull(scene).sendKeyEvent(event) || (current.value?.let { handleShortcut(event, it) } ?: false)).also { frame() }
    }

    private val ws get() = checkNotNull(current.value)
    private val run get() = ws.run.state.value

    private fun sandbox(source: String = LOOP) {
        val holder = BoardStateHolder()
        val runHolder = RunStateHolder(holder.state, scope, source, tick = { })
        scene = ImageComposeScene(W, H, Density(1f)) { App(holder, WorkbenchUi(), runHolder, start = Screen.Sandbox, current = current) }
        frame()
        holder.send(BoardEvent.Load(lectureDatapathLayout()))
        frame()
    }

    private fun levelSelect() {
        val levels = LevelLoader.loadAll()
        val store = SaveStore(Files.createTempDirectory("cpu-builder-interaction").resolve("save.json"))
        store.save(SaveFile(levels.associate { it.id to LevelProgress(completed = true) }))
        scene = ImageComposeScene(W, H, Density(1f)) { App(app = AppStateHolder(levels, store), scope = scope, tick = { }, current = current) }
        frame()
    }

    private fun nodes(): List<SemanticsNode> {
        fun walk(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::walk)
        return checkNotNull(scene).semanticsOwners.flatMap { walk(it.rootSemanticsNode) }
    }

    /** Where the button or tab labelled [label] is, found by its semantics so the test does not share the layout's own arithmetic. */
    private fun bounds(label: String) = nodes().first { node ->
        node.config.getOrNull(SemanticsProperties.Role) in listOf(Role.Button, Role.Tab) &&
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label }
    }.boundsInWindow

    private fun bar(label: String) = bounds(label).center

    private fun probe(center: Offset, width: Float, rest: Int) =
        Probe(center, Offset(center.x - width / 2 + 4f, center.y), Offset(center.x - width / 2 - 3f, center.y), rest)

    private fun resetButton() = bounds("Restart").let { probe(it.center, it.width, Palette.bgControl.toArgb()) }

    private fun dockTab(): Probe {
        val tab = bounds("Registers")
        return probe(tab.center, tab.width, Palette.bgPanel.toArgb())
    }

    private fun partRow(): Probe {
        val center = ws.ui.partRowCenters.values.minBy { it.y }
        return Probe(center, Offset(8f, center.y), Offset(1f, center.y), Palette.bgPanel.toArgb())
    }

    private fun levelCard(): Probe {
        val center = LevelSelectLayout.cardCenter(1, 0)
        return probe(center, LevelSelectLayout.cardWidth(W).toFloat(), Palette.bgPanel.toArgb())
    }

    private fun assertStatesChangePixels(probe: Probe) {
        move(Offset(2f, H - 2f))
        assertEquals(probe.rest, pixel(probe.inside), "rest fill")
        assertNotEquals(Palette.data.toArgb(), pixel(probe.ring), "no ring at rest")

        move(probe.center)
        assertEquals(Palette.bgControlHover.toArgb(), pixel(probe.inside), "hover fill")

        press(probe.center)
        assertEquals(Palette.bgReadout.toArgb(), pixel(probe.inside), "pressed fill beats hover")
        release(probe.center)
    }

    private fun assertTabShowsRing(probe: Probe, limit: Int = 60) {
        move(Offset(2f, H - 2f))
        var tabs = 0
        while (pixel(probe.ring) != Palette.data.toArgb() && tabs < limit) {
            tab()
            tabs++
        }
        assertEquals(Palette.data.toArgb(), pixel(probe.ring), "keyboard focus ring after $tabs tabs")
    }

    @Test
    fun `a control button changes its pixels on hover, press and keyboard focus`() {
        sandbox()
        assertStatesChangePixels(resetButton())
        sandbox()
        assertTabShowsRing(resetButton())
    }

    @Test
    fun `a dock tab changes its pixels on hover, press and keyboard focus`() {
        sandbox()
        assertStatesChangePixels(dockTab())
        sandbox()
        assertTabShowsRing(dockTab())
    }

    @Test
    fun `a part row changes its pixels on hover, press and keyboard focus`() {
        sandbox()
        assertStatesChangePixels(partRow())
        sandbox()
        assertTabShowsRing(partRow())
    }

    @Test
    fun `a level card changes its pixels on hover, press and keyboard focus`() {
        levelSelect()
        assertStatesChangePixels(levelCard())
        levelSelect()
        assertTabShowsRing(levelCard())
    }

    @Test
    fun `hovering a disabled button changes nothing`() {
        sandbox()
        val stepBack = bar("Step back")
        move(Offset(2f, H - 2f))
        val rest = pixel(Offset(stepBack.x - 40f, stepBack.y))
        move(stepBack)
        assertEquals(rest, pixel(Offset(stepBack.x - 40f, stepBack.y)))
    }

    @Test
    fun `the first tab lands on the Levels button and draws the ring 2 dp outside it`() {
        sandbox()
        val levels = bounds("Levels")
        val left = levels.left
        val ringLeft = Offset(left - 3f, levels.center.y)
        assertNotEquals(Palette.data.toArgb(), pixel(ringLeft))
        tab()
        assertEquals(Palette.data.toArgb(), pixel(ringLeft))
        assertNotEquals(Palette.data.toArgb(), pixel(Offset(left - 6f, levels.center.y)), "nothing beyond the ring")
        tab()
        assertNotEquals(Palette.data.toArgb(), pixel(ringLeft), "the ring moves on with focus")
    }

    @Test
    fun `tab walks the toolbar left to right, skipping disabled buttons`() {
        sandbox()
        val order = listOf("Levels", "Undo", "Step", "Run", "Restart", "Speed 4×")
        val seen = mutableListOf<String>()
        repeat(order.size) {
            tab()
            val focused = order.firstOrNull { label ->
                val b = bounds(label)
                pixel(Offset(b.center.x, b.top - 3f)) == Palette.data.toArgb()
            }
            if (focused != null) seen.add(focused)
        }
        assertEquals(order, seen)
    }

    @Test
    fun `a mouse click draws no focus ring`() {
        sandbox()
        val reset = resetButton()
        click(reset.center)
        assertNotEquals(Palette.data.toArgb(), pixel(reset.ring))
    }

    @Test
    fun `clicking Step with the mouse then pressing Space runs instead of stepping again`() {
        sandbox()
        click(bar("Step"))
        assertEquals(1, run.cycle)
        assertTrue(send(Key.Spacebar))
        assertTrue(run.cycle > 1, "Space reached the window shortcut and ran: cycle ${run.cycle}")
    }

    @Test
    fun `after tabbing to Step, Space presses that button instead of running`() {
        sandbox()
        repeat(3) { tab() }
        assertEquals(0, run.cycle)
        assertTrue(send(Key.Spacebar))
        checkNotNull(scene).sendKeyEvent(KeyEvent(Key.Spacebar, KeyEventType.KeyUp))
        frame()
        assertEquals(1, run.cycle)
    }

    private fun texts(): List<String> {
        fun walk(node: SemanticsNode): List<String> =
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + node.children.flatMap(::walk)
        return checkNotNull(scene).semanticsOwners.flatMap { walk(it.rootSemanticsNode) }
    }

    @Test
    fun `a verbatim section label keeps its case and the others are uppercased`() {
        scene = ImageComposeScene(300, 100, Density(1f)) {
            Column {
                SectionLabel("ALUSrc", verbatim = true)
                SectionLabel("MemtoReg", verbatim = true)
                SectionLabel("funct7", verbatim = true)
                SectionLabel("Cycle")
            }
        }
        frame()
        assertEquals(listOf("ALUSrc", "MemtoReg", "funct7", "CYCLE"), texts())
    }

    @Test
    fun `dock tabs are tabs and exactly one is selected`() {
        sandbox()
        val tabs = nodes().filter { it.config.getOrNull(SemanticsProperties.Role) == Role.Tab }
        assertTrue(tabs.size >= 2, "tabs: ${tabs.size}")
        assertEquals(1, tabs.count { it.config.getOrNull(SemanticsProperties.Selected) == true })
    }

    @Test
    fun `the window buttons are named`() {
        val chrome = WindowChrome(minimize = {}, toggleMaximize = {}, close = {}, maximized = { false }, dragArea = { it() })
        scene = ImageComposeScene(W, H, Density(1f)) { App(start = Screen.Sandbox, chrome = chrome, current = current) }
        frame()
        val names = nodes().flatMap { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
        assertTrue(listOf("Minimize", "Maximize", "Close").all { it in names }, "descriptions: $names")
    }
}
