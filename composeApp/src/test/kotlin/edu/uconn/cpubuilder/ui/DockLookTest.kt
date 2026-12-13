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
import edu.uconn.cpubuilder.MAIN_BLANK
import edu.uconn.cpubuilder.game.level.Level
import edu.uconn.cpubuilder.game.progress.SaveStore
import edu.uconn.cpubuilder.state.AppStateHolder
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.RunEvent
import edu.uconn.cpubuilder.state.RunStateHolder
import edu.uconn.cpubuilder.state.Screen
import edu.uconn.cpubuilder.tableLevel
import edu.uconn.cpubuilder.ui.levels.ContractCardLayout
import edu.uconn.cpubuilder.ui.levels.LevelSelectLayout
import edu.uconn.cpubuilder.ui.theme.Palette
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat

private const val WIDTH = 1400
private const val HEIGHT = 900
private val DOCK_TOP = HEIGHT - WorkbenchLayout.dockHeight.value - WorkbenchLayout.statusStripHeight.value
private val TAB_Y = DOCK_TOP + WorkbenchLayout.dockTabHeight.value / 2
private val UNDERLINE_Y = DOCK_TOP + WorkbenchLayout.dockTabHeight.value - 1
private val CONTENT_TOP = DOCK_TOP + WorkbenchLayout.dockTabHeight.value
private const val LISTING_FIRST_ROW = 8 + 18 + 1
private const val LISTING_ROW = 22
private const val EDITOR_PAD = 12
private const val EDITOR_LINE = 19

@OptIn(InternalComposeUiApi::class)
private abstract class DockScene {
    var scene: ImageComposeScene? = null
    var clock = 0L

    fun frame() = checkNotNull(scene).let { it.render(clock.also { clock += 16_000_000 }); it.render(clock) }

    fun screenshot(name: String) {
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").writeBytes(frame().encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    fun click(at: Offset) {
        val s = checkNotNull(scene)
        s.sendPointerEvent(PointerEventType.Move, at)
        frame()
        for (type in listOf(PointerEventType.Press, PointerEventType.Release)) {
            s.sendPointerEvent(type, at, buttons = PointerButtons(isPrimaryPressed = type == PointerEventType.Press), button = PointerButton.Primary)
            frame()
        }
    }

    fun type(text: String) {
        val source = javax.swing.JPanel()
        for (ch in text) {
            val typed = java.awt.event.KeyEvent(source, java.awt.event.KeyEvent.KEY_TYPED, 0L, 0, java.awt.event.KeyEvent.VK_UNDEFINED, ch)
            checkNotNull(scene).sendKeyEvent(KeyEvent(Key.Unknown, KeyEventType.Unknown, codePoint = ch.code, nativeEvent = typed))
            frame()
        }
    }

    fun rgb(x: Float, y: Float): Int = Bitmap.makeFromImage(frame()).getColor(x.toInt(), y.toInt()) and 0xFFFFFF

    fun underlined(centerX: Float) = rgb(centerX, UNDERLINE_Y) == Palette.data.toRgb()

    fun close() = scene?.close()
}

private fun androidx.compose.ui.graphics.Color.toRgb() =
    ((red * 255).toInt() shl 16) or ((green * 255).toInt() shl 8) or (blue * 255).toInt()

@OptIn(InternalComposeUiApi::class)
class DockLookTest {
    private val dock = object : DockScene() {}
    private val holder = BoardStateHolder()
    private val ui = WorkbenchUi()
    private val run = RunStateHolder(holder.state, CoroutineScope(Dispatchers.Unconfined))

    init {
        dock.scene = ImageComposeScene(WIDTH, HEIGHT, Density(1f)) { App(holder, ui, run, start = Screen.Sandbox) }
        dock.frame()
    }

    @AfterTest
    fun close() {
        dock.close()
    }

    private val runState get() = run.state.value
    private val barY = WorkbenchLayout.topBarHeight.value / 2
    private fun fromRight(label: String) = Offset(WorkbenchLayout.buttonCenterX(label, false, WIDTH.toFloat()), barY)
    private fun tab(title: String) = Offset(WorkbenchLayout.dockTabCenterX(title), TAB_Y)

    private fun loadFromMenu(row: Int) {
        dock.click(fromRight(WorkbenchLayout.LOAD))
        dock.click(Offset(WIDTH - WorkbenchLayout.loadMenuRowCenterFromRight(), WorkbenchLayout.loadMenuRowCenterY(row)))
    }

    private fun step(times: Int) = repeat(times) { dock.click(fromRight("Step")) }

    @Test
    fun `program tab highlights the current disassembly row and the current source line`() {
        loadFromMenu(0)
        step(2)
        val pc = runState.machine.pc!!
        assertNotEquals(0, pc)
        val row = pc / 4
        val rowY = CONTENT_TOP + LISTING_FIRST_ROW + row * LISTING_ROW + LISTING_ROW / 2f
        assertEquals(Palette.bgCurrent.toRgb(), dock.rgb(WIDTH - 20f, rowY))
        assertEquals(Palette.bgWell.toRgb(), dock.rgb(WIDTH - 20f, rowY + LISTING_ROW))
        assertEquals(Palette.bgWell.toRgb(), dock.rgb(WIDTH - 20f, rowY - LISTING_ROW))

        val line = runState.program!!.words.first { it.address == pc }.line
        val lineY = CONTENT_TOP + EDITOR_PAD + (line - 1) * EDITOR_LINE + EDITOR_LINE / 2f
        assertEquals(Palette.bgCurrent.toRgb(), dock.rgb(WIDTH / 2f - 20f, lineY))
        assertEquals(Palette.bgWell.toRgb(), dock.rgb(WIDTH / 2f - 20f, lineY + EDITOR_LINE))
        dock.screenshot("dock-program")
    }

    @Test
    fun `clicking a tab switches to it`() {
        loadFromMenu(3)
        step(6)
        assertTrue(dock.underlined(tab("Program").x))
        dock.click(tab("Registers"))
        assertTrue(dock.underlined(tab("Registers").x))
        assertTrue(!dock.underlined(tab("Program").x))
        dock.screenshot("dock-registers")
        dock.click(tab("Pipeline"))
        assertTrue(dock.underlined(tab("Pipeline").x))
        dock.screenshot("dock-pipeline")
        dock.click(tab("Program"))
        assertTrue(dock.underlined(tab("Program").x))
    }

    @Test
    fun `typing in the editor sends the edit`() {
        dock.click(Offset(300f, CONTENT_TOP + EDITOR_PAD + 7f))
        val before = runState.source
        dock.type("x")
        assertNotEquals(before, runState.source)
        assertEquals(before.length + 1, runState.source.length)
    }

    @Test
    fun `assembly errors show under the editor`() {
        run.send(RunEvent.LoadProgram("add t0, t0, t0\nbogus x1, x2\n"))
        dock.frame()
        assertTrue(runState.assemblyErrors.isNotEmpty())
        dock.screenshot("dock-errors")
    }
}

@OptIn(InternalComposeUiApi::class)
class DockTableLookTest {
    private val dock = object : DockScene() {}
    private val store = SaveStore(Files.createTempDirectory("cpu-builder-dock").resolve("save.json"))
    private val current = CurrentWorkspace()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val window = Offset(WIDTH.toFloat(), HEIGHT.toFloat())

    private fun start(level: Level) {
        val app = AppStateHolder(listOf(level), store)
        dock.scene = ImageComposeScene(WIDTH, HEIGHT, Density(1f)) {
            App(app = app, scope = scope, io = Dispatchers.Unconfined, current = current)
        }
        dock.frame()
        dock.click(LevelSelectLayout.cardCenter(1, 0))
        dock.click(ContractCardLayout.startWork(window))
    }

    @AfterTest
    fun close() {
        dock.close()
    }

    @Test
    fun `table level opens on the control table tab`() {
        start(tableLevel("control", MAIN_BLANK))
        val tabs = listOf("Control table", "Program", "Registers")
        fun tab(title: String) = Offset(WorkbenchLayout.dockTabCenterX(title, tabs), TAB_Y)
        assertTrue(dock.underlined(tab("Control table").x))
        dock.screenshot("dock-table")
        dock.click(tab("Program"))
        assertTrue(dock.underlined(tab("Program").x))
        assertTrue(!dock.underlined(tab("Control table").x))
    }
}
