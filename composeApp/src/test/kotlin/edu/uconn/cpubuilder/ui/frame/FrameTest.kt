package edu.uconn.cpubuilder.ui.frame

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import edu.uconn.cpubuilder.App
import edu.uconn.cpubuilder.core.components.Catalog
import edu.uconn.cpubuilder.game.level.LevelLoader
import edu.uconn.cpubuilder.state.AppEvent
import edu.uconn.cpubuilder.state.AppStateHolder
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.Screen
import edu.uconn.cpubuilder.game.progress.SaveStore
import edu.uconn.cpubuilder.ui.WorkbenchLayout
import edu.uconn.cpubuilder.ui.WorkbenchUi
import edu.uconn.cpubuilder.ui.theme.Palette
import java.awt.Dimension
import java.awt.Rectangle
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

private class Counts {
    var minimize = 0
    var toggle = 0
    var close = 0
    var dragStarts = 0
    val maximized = mutableStateOf(false)

    fun chrome() = WindowChrome(
        minimize = { minimize++ },
        toggleMaximize = { toggle++ },
        close = { close++ },
        maximized = { maximized.value },
        dragArea = { content ->
            Box(Modifier.pointerInput(Unit) { awaitEachGesture { awaitFirstDown(); dragStarts++ } }, propagateMinConstraints = true) { content() }
        },
    )
}

class FrameTest {
    private val counts = Counts()
    private val holder = BoardStateHolder()
    private val ui = WorkbenchUi()
    private var scene = ImageComposeScene(WIDTH, HEIGHT, Density(1f)) {
        App(holder, ui, start = Screen.Sandbox, chrome = counts.chrome())
    }
    private var clock = 0L
    private var pressed = false

    @AfterTest
    fun close() = scene.close()

    private fun frame() = scene.render(clock.also { clock += 16_000_000 }).let { scene.render(clock) }

    private fun screenshot(name: String) {
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").writeBytes(frame().encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    private fun pointer(type: PointerEventType, at: Offset) {
        val down = type == PointerEventType.Press || (type == PointerEventType.Move && pressed)
        scene.sendPointerEvent(
            type, at,
            timeMillis = clock / 1_000_000,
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

    private fun windowButton(index: Int) = Offset(WIDTH - FrameLayout.windowButtonCenterFromRight(index), FrameLayout.WINDOW_BUTTON_CENTER_Y)

    private fun pixel(x: Int, y: Int) = Bitmap.makeFromImage(frame()).getColor(x, y)

    @Test
    fun `window buttons fire once each`() {
        screenshot("frame-sandbox")
        click(windowButton(0))
        assertEquals(listOf(1, 0, 0), listOf(counts.minimize, counts.toggle, counts.close))
        click(windowButton(1))
        assertEquals(listOf(1, 1, 0), listOf(counts.minimize, counts.toggle, counts.close))
        click(windowButton(2))
        assertEquals(listOf(1, 1, 1), listOf(counts.minimize, counts.toggle, counts.close))
    }

    private val title = Offset(WIDTH / 2f - 20f, FrameLayout.WINDOW_BUTTON_CENTER_Y)
    private val grip = Offset(300f, FrameLayout.WINDOW_BUTTON_CENTER_Y)

    @Test
    fun `pressing the title or a grip starts a window drag`() {
        click(title)
        assertEquals(1, counts.dragStarts)
        click(grip)
        assertEquals(2, counts.dragStarts)
    }

    @Test
    fun `double click on the title toggles maximize and each press starts a drag`() {
        click(title)
        assertEquals(0, counts.toggle)
        repeat(4) { frame() }
        click(title)
        assertEquals(1, counts.toggle)
        assertEquals(2, counts.dragStarts)
    }

    @Test
    fun `maximized title bar is not a drag area but still restores on double click`() {
        counts.maximized.value = true
        frame()
        click(title)
        repeat(4) { frame() }
        click(title)
        assertEquals(0, counts.dragStarts)
        assertEquals(1, counts.toggle)
    }

    @Test
    fun `custom frame is used unless the property or env says native`() {
        assertTrue(useCustomFrame(null, null))
        assertTrue(!useCustomFrame("native", null))
        assertTrue(!useCustomFrame(null, "NATIVE"))
        assertTrue(!useCustomFrame("Native", "custom"))
        assertTrue(useCustomFrame("custom", ""))
    }

    @Test
    fun `border and corner marks are drawn`() {
        assertEquals(Palette.cornerMark.toArgb(), pixel(0, 0))
        assertEquals(Palette.cornerMark.toArgb(), pixel(WIDTH - 1, HEIGHT - 1))
        assertEquals(Palette.lineFrame.toArgb(), pixel(0, 450))
    }

    @Test
    fun `maximized frame has no border`() {
        counts.maximized.value = true
        assertNotEquals(Palette.lineFrame.toArgb(), pixel(0, 450))
        assertNotEquals(Palette.cornerMark.toArgb(), pixel(0, 0))
    }

    @Test
    fun `workbench still places a part below the title bar`() {
        frame()
        val bounds = ui.boardBounds
        val from = ui.partRowCenters.getValue("Alu")
        val to = Offset(bounds.center.x, bounds.center.y)
        pointer(PointerEventType.Move, from)
        pressed = true
        pointer(PointerEventType.Press, from)
        for (i in 1..8) pointer(PointerEventType.Move, from + (to - from) * (i / 8f))
        pressed = false
        pointer(PointerEventType.Release, to)
        assertEquals(1, holder.state.value.placements.size)
    }

    @Test
    fun `resized bounds move the right sides`() {
        val start = Rectangle(100, 100, 1200, 800)
        val min = Dimension(1000, 640)
        assertEquals(Rectangle(100, 100, 1210, 800), resizedBounds(start, ResizeEdge.E, 10, 5, min))
        assertEquals(Rectangle(100, 100, 1200, 805), resizedBounds(start, ResizeEdge.S, 10, 5, min))
        assertEquals(Rectangle(110, 100, 1190, 800), resizedBounds(start, ResizeEdge.W, 10, 5, min))
        assertEquals(Rectangle(100, 105, 1200, 795), resizedBounds(start, ResizeEdge.N, 10, 5, min))
        assertEquals(Rectangle(100, 105, 1210, 795), resizedBounds(start, ResizeEdge.NE, 10, 5, min))
        assertEquals(Rectangle(110, 105, 1190, 795), resizedBounds(start, ResizeEdge.NW, 10, 5, min))
        assertEquals(Rectangle(100, 100, 1210, 805), resizedBounds(start, ResizeEdge.SE, 10, 5, min))
        assertEquals(Rectangle(110, 100, 1190, 805), resizedBounds(start, ResizeEdge.SW, 10, 5, min))
    }

    @Test
    fun `resizing clamps to the minimum and keeps the far edge fixed`() {
        val start = Rectangle(100, 100, 1200, 800)
        val min = Dimension(1000, 640)
        assertEquals(Rectangle(100, 100, 1000, 640), resizedBounds(start, ResizeEdge.SE, -500, -500, min))
        val west = resizedBounds(start, ResizeEdge.W, 500, 0, min)
        assertEquals(1000, west.width)
        assertEquals(start.x + start.width, west.x + west.width)
        val north = resizedBounds(start, ResizeEdge.N, 0, 500, min)
        assertEquals(640, north.height)
        assertEquals(start.y + start.height, north.y + north.height)
    }
}

class FrameLevelsTest {
    private val counts = Counts()
    private val store = SaveStore(Files.createTempDirectory("cpu-builder-frame").resolve("save.json"))
    private val app = AppStateHolder(LevelLoader.loadAll().take(2), store)
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val scene = ImageComposeScene(WIDTH, HEIGHT, Density(1f)) {
        App(app = app, scope = scope, io = Dispatchers.Unconfined, chrome = counts.chrome())
    }
    private var clock = 0L

    @AfterTest
    fun close() = scene.close()

    private fun screenshot(name: String) {
        scene.render(clock)
        clock += 16_000_000
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").writeBytes(scene.render(clock).encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    @Test
    fun `level select and a level show inside the frame`() {
        screenshot("frame-levels")
        app.send(AppEvent.OpenLevel(app.state.value.levels.first().id))
        screenshot("frame-level")
        assertTrue(app.state.value.screen is Screen.Playing)
    }
}
