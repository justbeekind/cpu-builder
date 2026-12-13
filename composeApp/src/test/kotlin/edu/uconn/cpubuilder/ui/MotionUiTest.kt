package edu.uconn.cpubuilder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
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
import androidx.compose.ui.unit.dp
import edu.uconn.cpubuilder.App
import edu.uconn.cpubuilder.board.lectureDatapathLayout
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.game.bench.Score
import edu.uconn.cpubuilder.game.level.Level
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
import edu.uconn.cpubuilder.ui.board.ValueFlash
import edu.uconn.cpubuilder.ui.levels.ModalCard
import edu.uconn.cpubuilder.ui.levels.Results
import edu.uconn.cpubuilder.ui.levels.ResultsLayout
import edu.uconn.cpubuilder.ui.theme.ActionOrigin
import edu.uconn.cpubuilder.ui.theme.ControlButton
import edu.uconn.cpubuilder.ui.theme.LocalActionOrigin
import edu.uconn.cpubuilder.ui.theme.LocalMotion
import edu.uconn.cpubuilder.ui.theme.Motion
import edu.uconn.cpubuilder.ui.theme.MemoryMotionPreference
import edu.uconn.cpubuilder.ui.theme.MotionLevel
import edu.uconn.cpubuilder.ui.theme.MotionState
import edu.uconn.cpubuilder.ui.theme.Palette
import edu.uconn.cpubuilder.ui.theme.Presence
import edu.uconn.cpubuilder.ui.theme.ProvidesMotion
import edu.uconn.cpubuilder.ui.theme.SegmentedGroup
import edu.uconn.cpubuilder.ui.theme.tracksActionOrigin
import java.io.File
import java.nio.file.Files
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

private const val MS = 1_000_000L

/** A scene whose clock only moves when the test says so, so a test can sample an animation at an exact time. */
private class Stage(val width: Int, val height: Int, content: @Composable () -> Unit) {
    val scene = ImageComposeScene(width, height, Density(1f), content = content)
    private var nanos = 0L

    fun advance(ms: Int, step: Int = 4) {
        var left = ms
        while (left > 0) {
            val dt = minOf(step, left)
            nanos += dt * MS
            scene.render(nanos)
            left -= dt
        }
    }

    fun bitmap(): Bitmap = Bitmap.makeFromImage(scene.render(nanos))

    fun pixel(x: Int, y: Int) = bitmap().getColor(x, y)

    fun move(to: Offset) = scene.sendPointerEvent(PointerEventType.Move, to)

    fun press(at: Offset) = scene.sendPointerEvent(PointerEventType.Press, at, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)

    fun release(at: Offset) = scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)

    fun click(at: Offset) {
        move(at)
        advance(4)
        press(at)
        release(at)
        advance(4)
    }

    @OptIn(InternalComposeUiApi::class)
    fun nodes(): List<SemanticsNode> {
        fun walk(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::walk)
        return scene.semanticsOwners.flatMap { walk(it.rootSemanticsNode) }
    }

    fun button(label: String) = nodes().first { node ->
        node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label }
    }.boundsInWindow

    fun described(description: String) = nodes().first { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().contains(description)
    }.boundsInWindow

    fun hasText(part: String) = nodes().any { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text.contains(part) } }

    fun screenshot(name: String) = save(name, bitmap())

    fun save(name: String, bitmap: Bitmap) {
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").writeBytes(Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    fun close() = scene.close()
}

private fun channels(color: Int) = listOf(color shr 16 and 255, color shr 8 and 255, color and 255)

/** [actual] lies strictly between [from] and [to] in every channel that differs, and is neither of them. */
private fun isBetween(from: Int, to: Int, actual: Int): Boolean {
    if (actual == from || actual == to) return false
    return channels(from).indices.all { i ->
        val a = channels(from)[i]
        val b = channels(to)[i]
        channels(actual)[i] in minOf(a, b)..maxOf(a, b)
    }
}

private fun distance(a: Int, b: Int) = channels(a).zip(channels(b)).sumOf { (x, y) -> abs(x - y) }

/** How much of [rect] differs from [background]: the sum of channel differences, so a fading element's ink grows with its alpha. */
private fun Bitmap.ink(rect: Rect, background: Int): Long {
    var total = 0L
    for (y in rect.top.toInt()..rect.bottom.toInt()) for (x in rect.left.toInt()..rect.right.toInt()) {
        total += distance(getColor(x, y), background)
    }
    return total
}

private fun Bitmap.differing(other: Bitmap): Set<Pair<Int, Int>> {
    val out = HashSet<Pair<Int, Int>>()
    for (y in 0 until height) for (x in 0 until width) if (getColor(x, y) != other.getColor(x, y)) out += x to y
    return out
}

class ControlMotionTest {
    private var stage: Stage? = null

    @AfterTest
    fun close() {
        stage?.close()
    }

    private fun controls(level: MotionLevel?): Stage = Stage(220, 140) {
        val inner = @Composable {
            Box(Modifier.fillMaxSize().background(Palette.bgWindow)) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    ControlButton("Go", true, {}, width = 100.dp)
                    SegmentedGroup { segment("Seg", true, {}, width = 100.dp) }
                }
            }
        }
        if (level == null) inner() else CompositionLocalProvider(LocalMotion provides level) { inner() }
    }.also { stage = it }

    private val inside = Offset(26f, 34f)
    private val center = Offset(70f, 34f)

    @Test
    fun `hover fades between rest and hover over 120 ms`() {
        val s = controls(MotionLevel.Full)
        s.advance(32)
        assertEquals(Palette.bgControl.toArgb(), s.pixel(26, 34))
        s.move(center)
        s.advance(16)
        s.advance(44)
        assertTrue(isBetween(Palette.bgControl.toArgb(), Palette.bgControlHover.toArgb(), s.pixel(26, 34)), "60 ms in: ${Integer.toHexString(s.pixel(26, 34))}")
        s.advance(150)
        assertEquals(Palette.bgControlHover.toArgb(), s.pixel(26, 34))
        s.move(Offset(200f, 120f))
        s.advance(16)
        s.advance(44)
        assertTrue(isBetween(Palette.bgControlHover.toArgb(), Palette.bgControl.toArgb(), s.pixel(26, 34)), "leaving fades too")
        s.advance(200)
        assertEquals(Palette.bgControl.toArgb(), s.pixel(26, 34))
    }

    @Test
    fun `a press shows at once and the release takes time`() {
        val s = controls(MotionLevel.Full)
        s.move(center)
        s.advance(300)
        s.press(center)
        s.advance(4)
        assertEquals(Palette.bgReadout.toArgb(), s.pixel(26, 34), "pressed on the first frame")
        s.advance(8)
        s.screenshot("motion-button-pressed")
        s.release(center)
        s.advance(4)
        s.advance(40)
        val during = s.pixel(26, 34)
        assertTrue(isBetween(Palette.bgReadout.toArgb(), Palette.bgControlHover.toArgb(), during), "release still fading: ${Integer.toHexString(during)}")
        s.advance(300)
        assertEquals(Palette.bgControlHover.toArgb(), s.pixel(26, 34))
    }

    /** The widest run of [color] on row [y]. */
    private fun Stage.span(y: Int, color: Int): Int {
        val bitmap = bitmap()
        val xs = (0 until width).filter { bitmap.getColor(it, y) == color }
        return if (xs.isEmpty()) 0 else xs.max() - xs.min() + 1
    }

    private fun pressedSpans(level: MotionLevel): Pair<Int, Int> {
        val s = controls(level)
        s.advance(32)
        s.move(center)
        s.advance(200)
        s.press(center)
        s.advance(8)
        val button = s.span(34, Palette.bgReadout.toArgb())
        s.release(center)
        s.advance(300)
        val segmentCenter = Offset(70f, 86f)
        s.move(segmentCenter)
        s.advance(200)
        s.press(segmentCenter)
        s.advance(8)
        val segment = s.span(86, Palette.bgReadout.toArgb())
        s.close()
        stage = null
        return button to segment
    }

    @Test
    fun `a standalone button shrinks while pressed and a segment does not`() {
        val (fullButton, fullSegment) = pressedSpans(MotionLevel.Full)
        val (reducedButton, reducedSegment) = pressedSpans(MotionLevel.Reduced)
        assertTrue(fullButton in 1 until reducedButton, "button $fullButton of $reducedButton")
        assertEquals(reducedSegment, fullSegment, "segment keeps its width")
    }

    @Test
    fun `reduced motion keeps the colour fade`() {
        val s = controls(MotionLevel.Reduced)
        s.advance(32)
        s.move(center)
        s.advance(16)
        s.advance(44)
        assertTrue(isBetween(Palette.bgControl.toArgb(), Palette.bgControlHover.toArgb(), s.pixel(26, 34)))
    }

    @Test
    fun `with motion off hover is on the first frame`() {
        for (level in listOf(MotionLevel.Off, null)) {
            val s = controls(level)
            s.advance(32)
            s.move(center)
            s.advance(4)
            assertEquals(Palette.bgControlHover.toArgb(), s.pixel(26, 34), "level $level")
            s.press(center)
            s.advance(4)
            assertEquals(Palette.bgReadout.toArgb(), s.pixel(26, 34))
            s.release(center)
            s.advance(4)
            assertEquals(Palette.bgControlHover.toArgb(), s.pixel(26, 34), "release is immediate too")
            s.close()
            stage = null
        }
    }
}

@OptIn(InternalComposeUiApi::class)
class ModalMotionTest {
    private val origin = ActionOrigin()
    private val open = mutableStateOf(true)
    private var stage: Stage? = null

    @AfterTest
    fun close() {
        stage?.close()
    }

    private fun modal(level: MotionLevel?): Stage = Stage(800, 500) {
        val inner = @Composable {
            CompositionLocalProvider(LocalActionOrigin provides origin) {
                Box(Modifier.fillMaxSize().background(Palette.bgWindow).tracksActionOrigin(origin)) {
                    Presence(open.value) { ModalCard(400, 200, 16, { open.value = false }) { Text("Hello", color = Palette.text) } }
                }
            }
        }
        if (level == null) inner() else CompositionLocalProvider(LocalMotion provides level) { inner() }
    }.also { stage = it }

    private val scrimOnly = Offset(150f, 250f)
    private val cardEdge = Offset(201f, 250f)
    private val cardInside = Offset(203f, 250f)

    private fun Stage.px(at: Offset) = pixel(at.x.toInt(), at.y.toInt())

    @Test
    fun `the card fades and grows from 97 percent while the scrim fades in`() {
        val s = modal(MotionLevel.Full)
        s.advance(4)
        s.advance(16)
        val early = s.bitmap()
        assertEquals(early.getColor(150, 250), early.getColor(201, 250), "the card has not yet grown out to its edge")
        assertNotEquals(Palette.bgPanel.toArgb(), early.getColor(260, 330), "card is translucent")
        assertNotEquals(Palette.bgWindow.toArgb(), early.getColor(10, 10), "the scrim has started")
        s.advance(300)
        val done = s.bitmap()
        assertEquals(Palette.bgPanel.toArgb(), done.getColor(260, 330), "card opaque at the end")
        assertNotEquals(done.getColor(150, 250), done.getColor(201, 250), "card reaches its full size")
        assertTrue(done.getColor(10, 10) != early.getColor(10, 10), "scrim is at full strength")
    }

    @Test
    fun `a pointer close fades out over 150 ms without shrinking`() {
        val s = modal(MotionLevel.Full)
        s.advance(400)
        val full = s.px(cardInside)
        s.click(Offset(40f, 40f))
        assertFalse(open.value)
        s.advance(16)
        val mid = s.px(cardInside)
        assertNotEquals(full, mid, "fading")
        assertNotEquals(s.px(scrimOnly), mid, "not yet gone")
        assertNotEquals(s.px(scrimOnly), s.px(cardEdge), "the card has not shrunk away from its edge")
        s.advance(300)
        assertEquals(Palette.bgWindow.toArgb(), s.px(cardInside), "gone")
        assertEquals(Palette.bgWindow.toArgb(), s.px(Offset(10f, 10f)), "scrim gone")
    }

    @Test
    fun `a keyboard close is gone on the next frame`() {
        val s = modal(MotionLevel.Full)
        s.advance(400)
        origin.keyboard = true
        open.value = false
        s.advance(4)
        assertEquals(Palette.bgWindow.toArgb(), s.px(cardInside))
        assertEquals(Palette.bgWindow.toArgb(), s.px(Offset(10f, 10f)))
    }

    @Test
    fun `a pointer press after a key makes the next close animate again`() {
        val s = modal(MotionLevel.Full)
        s.advance(400)
        origin.keyboard = true
        s.click(Offset(40f, 40f))
        assertFalse(origin.keyboard, "the press cleared the key mark")
        s.advance(8)
        assertNotEquals(Palette.bgWindow.toArgb(), s.px(cardInside))
    }

    @Test
    fun `reopening in the middle of an exit continues from where the fade was`() {
        val s = modal(MotionLevel.Full)
        s.advance(400)
        val full = s.px(cardInside)
        open.value = false
        s.advance(4)
        s.advance(24)
        val during = s.px(cardInside)
        open.value = true
        s.advance(24)
        val after = s.px(cardInside)
        assertTrue(distance(after, full) < distance(during, full), "no jump back to transparent: full=${Integer.toHexString(full)} during=${Integer.toHexString(during)} after=${Integer.toHexString(after)}")
    }

    @Test
    fun `with motion off the card is complete on the first frame and leaves at once`() {
        for (level in listOf(MotionLevel.Off, null)) {
            open.value = true
            val s = modal(level)
            s.advance(4)
            assertEquals(Palette.bgPanel.toArgb(), s.px(Offset(260f, 330f)), "level $level")
            s.click(Offset(40f, 40f))
            assertEquals(Palette.bgWindow.toArgb(), s.px(cardInside), "level $level")
            s.close()
            stage = null
        }
    }

    @Test
    fun `reduced motion fades the card but never scales it`() {
        val s = modal(MotionLevel.Reduced)
        s.advance(4)
        s.advance(16)
        val early = s.bitmap()
        assertNotEquals(early.getColor(150, 250), early.getColor(201, 250), "full size from the first visible frame")
        assertTrue(early.getColor(260, 330) != Palette.bgPanel.toArgb(), "still fading")
    }
}

class ResultsMotionTest {
    private val level: Level = LevelLoader.loadAll().first { it.id == "1-1-fetch" }
    private val window = Offset(800f, 700f)
    private var stage: Stage? = null
    private var nextClicks = 0

    @AfterTest
    fun close() {
        stage?.close()
    }

    private fun results(motion: MotionLevel?): Stage = Stage(800, 700) {
        val inner = @Composable {
            Box(Modifier.fillMaxSize().background(Palette.bgWindow)) {
                Presence(true) { Results(level, Score(23, 1.0, 9), Score(25, 1.1, 9), onNext = { nextClicks++ }, onStay = {}) }
            }
        }
        if (motion == null) inner() else CompositionLocalProvider(LocalMotion provides motion) { inner() }
    }.also { stage = it }

    private val cardTop = (window.y - ResultsLayout.HEIGHT) / 2
    private val cardLeft = (window.x - ResultsLayout.WIDTH) / 2

    private val titleBand = Rect(cardLeft + 24, cardTop + 24, cardLeft + 300, cardTop + 62)
    private val buttons = ResultsLayout.nextLevel(window).let { Rect(it.x - 176f - 6f, it.y - 16f, it.x + 85f, it.y + 16f) }

    private fun Stage.firstStat(): Rect {
        val bitmap = bitmap()
        val x = (cardLeft + 24 + 2).toInt()
        val rows = (cardTop.toInt() + 80 until (cardTop + ResultsLayout.HEIGHT - 70).toInt()).filter { bitmap.getColor(x, it) == Palette.line.toArgb() }
        return Rect(cardLeft + 24, rows.min().toFloat(), cardLeft + 24 + 100, rows.max().toFloat())
    }

    private fun share(s: Stage, band: Rect, finalInk: Long) = s.bitmap().ink(band, Palette.bgPanel.toArgb()).toDouble() / finalInk

    @Test
    fun `the items enter in order after the card and are all there by the end`() {
        val reference = results(MotionLevel.Off)
        reference.advance(8)
        val bitmap = reference.bitmap()
        val stat = reference.firstStat()
        val finalTitle = bitmap.ink(titleBand, Palette.bgPanel.toArgb())
        val finalStat = bitmap.ink(stat, Palette.bgPanel.toArgb())
        val finalButtons = bitmap.ink(buttons, Palette.bgPanel.toArgb())
        reference.close()
        stage = null

        val s = results(MotionLevel.Full)
        s.advance(4)
        s.advance(100)
        val titleEarly = share(s, titleBand, finalTitle)
        val statEarly = share(s, stat, finalStat)
        val buttonsEarly = share(s, buttons, finalButtons)
        assertTrue(titleEarly > 0.3, "title is on its way at 100 ms: $titleEarly")
        assertTrue(statEarly < titleEarly, "stats trail the title: $statEarly < $titleEarly")
        assertTrue(buttonsEarly < 0.1, "buttons have barely started: $buttonsEarly")
        s.screenshot("motion-results-stagger")
        s.advance(150)
        val buttonsMid = share(s, buttons, finalButtons)
        assertTrue(share(s, titleBand, finalTitle) > 0.9)
        assertTrue(buttonsMid < share(s, stat, finalStat), "buttons are the last to arrive")
        s.advance(800)
        assertEquals(1.0, share(s, titleBand, finalTitle), 0.01)
        assertEquals(1.0, share(s, stat, finalStat), 0.01)
        assertEquals(1.0, share(s, buttons, finalButtons), 0.01)
    }

    @Test
    fun `the buttons work from the first frame`() {
        val s = results(MotionLevel.Full)
        s.advance(4)
        s.click(ResultsLayout.nextLevel(window))
        assertEquals(1, nextClicks)
    }

    @Test
    fun `reduced motion fades every item together with no rise`() {
        val reference = results(MotionLevel.Off)
        reference.advance(8)
        val stat = reference.firstStat()
        val finalTitle = reference.bitmap().ink(titleBand, Palette.bgPanel.toArgb())
        val finalStat = reference.bitmap().ink(stat, Palette.bgPanel.toArgb())
        val finalButtons = reference.bitmap().ink(buttons, Palette.bgPanel.toArgb())
        reference.close()
        stage = null

        val s = results(MotionLevel.Reduced)
        s.advance(4)
        s.advance(100)
        val shares = listOf(share(s, titleBand, finalTitle), share(s, stat, finalStat), share(s, buttons, finalButtons))
        assertTrue(shares.max() - shares.min() < 0.2, "arrive together: $shares")
        assertTrue(shares.min() > 0.5, "the buttons are already there with the title: $shares")
        s.advance(500)
        assertEquals(1.0, share(s, buttons, finalButtons), 0.01)
        assertEquals(1.0, share(s, titleBand, finalTitle), 0.01, "no offset left over")
    }

    @Test
    fun `with motion off everything is there on the first frame`() {
        val s = results(null)
        s.advance(4)
        val bitmap = s.bitmap()
        assertTrue(bitmap.ink(buttons, Palette.bgPanel.toArgb()) > 0)
        assertEquals(Palette.bgPanel.toArgb(), bitmap.getColor((cardLeft + 5).toInt(), (cardTop + 100).toInt()))
    }
}

@OptIn(InternalComposeUiApi::class)
class WorkbenchMotionTest {
    private val current = CurrentWorkspace()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val holder = BoardStateHolder()
    private val ui = WorkbenchUi()
    private var stage: Stage? = null

    @AfterTest
    fun close() {
        stage?.close()
    }

    private val ws get() = checkNotNull(current.value)

    private fun sandbox(level: MotionLevel?): Stage {
        val run = RunStateHolder(holder.state, scope, tick = { })
        return Stage(1400, 900) {
            val inner = @Composable { App(holder, ui, run, start = Screen.Sandbox, current = current) }
            if (level == null) inner() else CompositionLocalProvider(LocalMotion provides level) { inner() }
        }.also { stage = it }
    }

    private fun key(s: Stage, key: Key): Boolean {
        val event = KeyEvent(key, KeyEventType.KeyDown)
        return (s.scene.sendKeyEvent(event) || handleShortcut(event, ws)).also { s.advance(16) }
    }

    @Test
    fun `the load menu grows from its top right corner`() {
        val s = sandbox(MotionLevel.Full)
        s.advance(64, 16)
        val before = s.bitmap()
        val restLeft = before.getColor(1129, 100)
        val restRight = before.getColor(1387, 100)
        ui.loadMenuOpen = true
        s.advance(16, 4)
        s.advance(8, 4)
        val early = s.bitmap()
        assertEquals(restLeft, early.getColor(1129, 100), "left edge has not grown out yet")
        assertNotEquals(restRight, early.getColor(1387, 100), "right edge is already there")
        s.screenshot("motion-load-menu-mid-enter")
        s.advance(300, 16)
        assertNotEquals(restLeft, s.pixel(1129, 100), "menu reaches its full width")
        assertEquals(TransformOrigin(1f, 0f), LOAD_MENU_ORIGIN)
    }

    @Test
    fun `a pointer close of the load menu fades and Esc removes it at once`() {
        val s = sandbox(MotionLevel.Full)
        s.advance(64, 16)
        val rest = s.pixel(1250, 100)
        val restEdge = s.pixel(1129, 100)
        ui.loadMenuOpen = true
        s.advance(300, 16)
        assertNotEquals(restEdge, s.pixel(1129, 100))
        s.click(Offset(400f, 600f))
        assertFalse(ui.loadMenuOpen)
        s.advance(16, 4)
        assertNotEquals(restEdge, s.pixel(1129, 100), "still drawn while it fades")
        s.advance(300, 16)
        assertEquals(restEdge, s.pixel(1129, 100), "gone after the fade")

        ui.loadMenuOpen = true
        s.advance(300, 16)
        key(s, Key.Escape)
        assertFalse(ui.loadMenuOpen)
        s.advance(4)
        assertEquals(rest, s.pixel(1250, 100), "gone on the next frame")
    }

    @Test
    fun `a notice fades in with a rise, fades out for a pointer and leaves at once for the keyboard`() {
        val s = sandbox(MotionLevel.Full)
        s.advance(64, 16)
        ui.message = "Nothing to see here"
        s.advance(4)
        assertTrue(s.hasText("Nothing to see"))
        val chip = s.nodes().first { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text.startsWith("Nothing to see") } }.boundsInWindow.inflate(8f)
        val background = s.pixel(chip.left.toInt() - 2, chip.top.toInt() - 2)
        s.advance(8)
        val early = s.bitmap().ink(chip, background)
        s.advance(400, 16)
        val full = s.bitmap().ink(chip, background)
        assertTrue(early < full, "$early < $full")

        s.click(s.described("Dismiss notice").center)
        assertEquals(null, ui.message)
        s.advance(16)
        assertTrue(s.hasText("Nothing to see"), "still fading")
        s.advance(300, 16)
        assertFalse(s.hasText("Nothing to see"))

        ui.message = "Again"
        s.advance(400, 16)
        assertTrue(s.hasText("Again"))
        key(s, Key.Escape)
        s.advance(4)
        assertFalse(s.hasText("Again"), "Esc removes it on the next frame")
    }

    @Test
    fun `a notice replaced by another does not animate out`() {
        val s = sandbox(MotionLevel.Full)
        ui.message = "First"
        s.advance(400, 16)
        ui.message = "Second"
        s.advance(4)
        assertFalse(s.hasText("First"))
        assertTrue(s.hasText("Second"))
    }

    @Test
    fun `the empty board hint fades out when the first wire is placed and shows without animation`() {
        val s = sandbox(MotionLevel.Full)
        s.advance(32, 16)
        assertTrue(s.hasText("Drag from an output dot"))
        holder.send(BoardEvent.PlaceComponent("RegisterFile", edu.uconn.cpubuilder.board.Cell(5, 5)))
        holder.send(BoardEvent.PlaceComponent("Alu", edu.uconn.cpubuilder.board.Cell(20, 5)))
        s.advance(32, 16)
        holder.send(BoardEvent.ConnectPorts(PortRef("registerFile1", "Read data 1"), PortRef("alu1", "A")))
        s.advance(4)
        assertTrue(s.hasText("Drag from an output dot"), "fading")
        s.advance(300, 16)
        assertFalse(s.hasText("Drag from an output dot"))
    }

    @Test
    fun `the help sheet closes at once for Esc and F1 and fades for the Close button`() {
        val s = sandbox(MotionLevel.Full)
        s.advance(32, 16)
        key(s, Key.F1)
        s.advance(300, 16)
        assertTrue(s.hasText("Mouse") || s.nodes().any { it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { t -> t.text == "Help" } })
        key(s, Key.Escape)
        s.advance(4)
        assertFalse(s.nodes().any { it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { t -> t.text == "Help" } }, "gone on the next frame")

        key(s, Key.F1)
        s.advance(300, 16)
        s.click(s.button("Close help").center)
        s.advance(16)
        assertTrue(s.nodes().any { it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { t -> t.text == "Help" } }, "fading")
        s.advance(300, 16)
        assertFalse(s.nodes().any { it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { t -> t.text == "Help" } })
    }

    private fun changedAfterStep(s: Stage): Triple<Bitmap, Bitmap, Bitmap> {
        holder.send(BoardEvent.Load(lectureDatapathLayout()))
        s.advance(160, 16)
        ui.fitView()
        s.advance(160, 16)
        val before = s.bitmap()
        ws.run.send(RunEvent.Step)
        s.advance(12, 4)
        val during = s.bitmap()
        s.advance(400, 16)
        return Triple(before, during, s.bitmap())
    }

    /** The PC's value tag changes from 0 to 4 on the first step; the control outputs below stay 0. */
    private val changedTagFill = 310 to 324
    private val unchangedTags = listOf(677 to 123, 677 to 155, 677 to 219, 677 to 251, 1092 to 155, 1219 to 426)

    @Test
    fun `a value tag that changed brightens after Step and then settles, and a tag that kept its value does not flash`() {
        val s = sandbox(MotionLevel.Full)
        val (before, during, after) = changedAfterStep(s)
        val (x, y) = changedTagFill
        assertEquals(before.getColor(x, y), after.getColor(x, y), "the fill is the same at rest")
        assertNotEquals(after.getColor(x, y), during.getColor(x, y), "the changed tag's fill is brighter during the flash")
        val brighter = channels(during.getColor(x, y)).sum() > channels(after.getColor(x, y)).sum()
        assertTrue(brighter, "brighter, not darker")
        for ((tx, ty) in unchangedTags) {
            val rect = Rect(tx - 9f, ty - 7f, tx + 9f, ty + 7f)
            assertEquals(0L, during.ink(rect, after.getColor(tx - 9, ty - 7)) - after.ink(rect, after.getColor(tx - 9, ty - 7)), "tag at $tx,$ty does not flash")
        }
        s.advance(300, 16)
        assertTrue(after.differing(s.bitmap()).isEmpty(), "settled")
        s.save("motion-value-flash", during)
    }

    @Test
    fun `stepping with motion off does not flash`() {
        val s = sandbox(null)
        val (_, during, after) = changedAfterStep(s)
        assertTrue(during.differing(after).isEmpty())
    }

    @Test
    fun `pointer movement over the board writes no state during or after a flash`() {
        fun writes(moving: Boolean): Pair<Int, Int> {
            val s = sandbox(MotionLevel.Full)
            holder.send(BoardEvent.Load(lectureDatapathLayout()))
            s.advance(160, 16)
            var count = 0
            val observer = Snapshot.registerApplyObserver { changed, _ -> count += changed.count { it !is SnapshotStateMap<*, *> } }
            ws.run.send(RunEvent.Step)
            val spots = listOf(Offset(300f, 700f), Offset(305f, 702f), Offset(310f, 705f), Offset(1300f, 600f))
            for (i in 0 until 12) {
                if (moving) s.move(spots[i % spots.size])
                s.advance(16, 16)
            }
            val during = count
            count = 0
            s.advance(300, 16)
            count = 0
            for (i in 0 until 6) {
                s.move(spots[i % spots.size])
                s.advance(16, 16)
            }
            val after = count
            observer.dispose()
            s.close()
            stage = null
            return during to after
        }
        val (still, _) = writes(false)
        val (moved, after) = writes(true)
        assertTrue(still > 0, "the flash does write its clock")
        assertEquals(still, moved, "moving the pointer adds no writes while tags flash")
        assertEquals(0, after, "no writes at all once the flash is over")
    }
}

class FlashRestartTest {
    private val a = PortRef("a", "out")
    private val b = PortRef("b", "out")
    private val flash = ValueFlash()
    private val trigger = mutableStateOf(0)
    private val sets = listOf(emptySet(), setOf(a, b), setOf(a))
    private val stage = Stage(40, 40) {
        LaunchedEffect(trigger.value) { flash.play(sets[trigger.value]) }
    }

    @AfterTest
    fun close() = stage.close()

    @Test
    fun `a new step restarts the tags that changed again and leaves the others settling`() {
        stage.advance(8)
        trigger.value = 1
        stage.advance(8)
        stage.advance(60)
        val settling = flash.mix(a)
        assertTrue(settling > 0f && settling < Motion.FLASH_MIX, "$settling")
        assertEquals(settling, flash.mix(b), 1e-6f)
        trigger.value = 2
        stage.advance(8)
        stage.advance(8)
        assertTrue(flash.mix(a) > settling, "a was restarted: ${flash.mix(a)} > $settling")
        assertTrue(flash.mix(b) < settling, "b kept settling: ${flash.mix(b)} < $settling")
        stage.advance(400)
        assertEquals(0f, flash.mix(a))
        assertEquals(0f, flash.mix(b))
    }
}

@OptIn(InternalComposeUiApi::class)
class ScreenMotionTest {
    private val current = CurrentWorkspace()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val levels = LevelLoader.loadAll()
    private var stage: Stage? = null

    @AfterTest
    fun close() {
        stage?.close()
    }

    private fun app(level: MotionLevel?, setting: MotionState? = null): Pair<Stage, AppStateHolder> {
        val store = SaveStore(Files.createTempDirectory("cpu-builder-motion").resolve("save.json"))
        store.save(SaveFile(levels.associate { it.id to LevelProgress(completed = true) }))
        val app = AppStateHolder(levels, store)
        val stage = Stage(1400, 900) {
            val inner = @Composable { App(app = app, scope = scope, tick = { }, current = current) }
            when {
                setting != null -> ProvidesMotion(setting) { inner() }
                level == null -> inner()
                else -> CompositionLocalProvider(LocalMotion provides level) { inner() }
            }
        }
        this.stage = stage
        return stage to app
    }

    @Test
    fun `leaving the level select by pointer crossfades and by keyboard replaces at once`() {
        val (s, app) = app(MotionLevel.Full)
        s.advance(64, 16)
        val select = s.bitmap()
        app.send(AppEvent.OpenSandbox)
        s.advance(4)
        s.advance(16)
        val mid = s.bitmap()
        assertTrue(mid.differing(select).isNotEmpty())
        assertNotEquals(Screen.LevelSelect, app.state.value.screen)
        s.advance(400, 16)
        val sandbox = s.bitmap()
        assertTrue(mid.differing(sandbox).isNotEmpty(), "still fading at 20 ms")

        current.origin.keyboard = true
        app.send(AppEvent.BackToLevels)
        s.advance(4)
        assertTrue(s.bitmap().differing(select).size < select.differing(sandbox).size / 4, "the level select is back on the next frame")
    }

    @Test
    fun `the help switch changes the motion level, stores it, and applies at once`() {
        val preference = MemoryMotionPreference()
        val setting = MotionState(preference, null)
        val (s, _) = app(null, setting)
        s.advance(64, 16)
        val event = KeyEvent(Key.F1, KeyEventType.KeyDown)
        handleLevelSelectShortcut(event, current) { }
        s.advance(4)
        s.advance(8)
        s.screenshot("motion-modal-mid-enter")
        s.advance(300, 16)
        assertEquals(MotionLevel.Full, setting.level)
        s.screenshot("motion-help-sheet")
        s.click(s.button("Reduced").center)
        assertEquals(MotionLevel.Reduced, setting.level)
        assertEquals(MotionLevel.Reduced, preference.load())
        s.click(s.button("Full").center)
        assertEquals(MotionLevel.Full, setting.level)
    }
}
