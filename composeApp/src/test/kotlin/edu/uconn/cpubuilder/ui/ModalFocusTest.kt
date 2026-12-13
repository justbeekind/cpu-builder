package edu.uconn.cpubuilder.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import edu.uconn.cpubuilder.encodeLevel
import edu.uconn.cpubuilder.game.bench.Score
import edu.uconn.cpubuilder.ui.levels.ContractCard
import edu.uconn.cpubuilder.ui.levels.Results
import edu.uconn.cpubuilder.ui.theme.ActionOrigin
import edu.uconn.cpubuilder.ui.theme.ControlButton
import edu.uconn.cpubuilder.ui.theme.FocusMemory
import edu.uconn.cpubuilder.ui.theme.LocalActionOrigin
import edu.uconn.cpubuilder.ui.theme.LocalFocusMemory
import edu.uconn.cpubuilder.ui.theme.Palette
import edu.uconn.cpubuilder.ui.theme.Presence
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class ModalFocusTest {
    private var scene: ImageComposeScene? = null
    private var clock = 0L
    private val open = mutableStateOf(false)
    private val showOpener = mutableStateOf(true)
    private val origin = ActionOrigin()
    private val memory = FocusMemory()
    private var actions = 0

    @AfterTest
    fun close() {
        scene?.close()
        scene = null
    }

    private enum class Kind(val primary: String, val others: Set<String>) {
        Contract("Start work", setOf("Back to levels")),
        Results("Next level", setOf("Stay here")),
        Help("Close help", emptySet()),
    }

    @Composable
    private fun modal(kind: Kind) {
        val level = encodeLevel()
        when (kind) {
            Kind.Contract -> ContractCard(level, onStart = { open.value = false }, onBack = { open.value = false })
            Kind.Results -> Results(level, Score(10, 1.0, 3), null, onNext = { open.value = false }, onStay = { open.value = false })
            Kind.Help -> HelpSheet(onClose = { open.value = false })
        }
    }

    /** What the workbench does: a press anywhere takes focus off whatever had it, after the controls have run. */
    @Composable
    private fun Modifier.clearsFocusAfterPress(): Modifier {
        val focus = LocalFocusManager.current
        return pointerInput(focus) {
            awaitPointerEventScope {
                while (true) if (awaitPointerEvent(PointerEventPass.Final).type == PointerEventType.Press) focus.clearFocus()
            }
        }
    }

    private fun show(kind: Kind) {
        scene = ImageComposeScene(1000, 700, Density(1f)) {
            CompositionLocalProvider(LocalActionOrigin provides origin, LocalFocusMemory provides memory) {
                Box(Modifier.fillMaxSize().clearsFocusAfterPress()) {
                    Row {
                        if (showOpener.value) ControlButton("Opener", true, { open.value = true })
                        ControlButton("Behind", true, { actions++ })
                    }
                    Presence(open.value) { modal(kind) }
                }
            }
        }
        frame()
    }

    private fun frame(times: Int = 3) = repeat(times) { checkNotNull(scene).render(clock); clock += 16_000_000 }

    private fun nodes(): List<SemanticsNode> {
        fun walk(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::walk)
        return checkNotNull(scene).semanticsOwners.flatMap { walk(it.rootSemanticsNode) }
    }

    private fun buttons() = nodes().filter { it.config.getOrNull(SemanticsProperties.Role) == Role.Button }

    private fun label(node: SemanticsNode) = node.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString { it.text }

    private fun button(label: String) = buttons().first { label(it) == label }

    private fun focused(): List<String> = buttons().filter { it.config.getOrNull(SemanticsProperties.Focused) == true }.map(::label)

    private fun key(key: Key, shift: Boolean = false) {
        origin.keyboard = true
        checkNotNull(scene).sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown, isShiftPressed = shift))
        checkNotNull(scene).sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp, isShiftPressed = shift))
        frame()
    }

    private fun click(label: String) {
        val at = button(label).boundsInWindow.center
        origin.keyboard = false
        val s = checkNotNull(scene)
        s.sendPointerEvent(PointerEventType.Move, at)
        frame()
        s.sendPointerEvent(PointerEventType.Press, at, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
        frame()
        s.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
        frame()
    }

    private fun ringShows(label: String): Boolean {
        val bounds = button(label).boundsInWindow
        val image = org.jetbrains.skia.Bitmap.makeFromImage(checkNotNull(scene).render(clock))
        return image.getColor((bounds.left - 3f).toInt(), bounds.center.y.toInt()) == Palette.data.toArgb()
    }

    @Test
    fun `a card opened with the pointer puts focus on its primary button without a ring`() {
        for (kind in Kind.entries) {
            open.value = false
            show(kind)
            click("Opener")
            assertTrue(open.value)
            assertEquals(listOf(kind.primary), focused(), "$kind")
            assertFalse(ringShows(kind.primary), "$kind: no ring after a pointer open")
            key(Key.Tab)
            assertTrue(ringShows(focused().single()), "$kind: the ring shows once the keyboard is used")
            close()
        }
    }

    @Test
    fun `a card opened from the keyboard shows the ring on its primary button`() {
        for (kind in Kind.entries) {
            open.value = false
            show(kind)
            key(Key.Tab)
            assertEquals(listOf("Opener"), focused())
            key(Key.Enter)
            assertTrue(open.value)
            assertEquals(listOf(kind.primary), focused(), "$kind")
            assertTrue(ringShows(kind.primary), "$kind: ring after a keyboard open")
            close()
        }
    }

    @Test
    fun `tab and shift tab cycle through the card's controls and never reach what is behind it`() {
        for (kind in Kind.entries) {
            open.value = false
            show(kind)
            click("Opener")
            val inside = kind.others + kind.primary
            val seen = mutableSetOf<String>()
            repeat(6) {
                key(Key.Tab)
                seen += focused().single()
            }
            repeat(6) {
                key(Key.Tab, shift = true)
                seen += focused().single()
            }
            assertTrue(seen.all { it in inside }, "$kind: focus stayed in $inside but visited $seen")
            assertEquals(inside, seen, "$kind: every control was reached")
            assertEquals(0, actions)
            close()
        }
    }

    @Test
    fun `tab after a click on the card's text stays in the card`() {
        show(Kind.Contract)
        click("Opener")
        val card = Offset(500f, 250f)
        val s = checkNotNull(scene)
        s.sendPointerEvent(PointerEventType.Press, card, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
        s.sendPointerEvent(PointerEventType.Release, card, button = PointerButton.Primary)
        frame()
        key(Key.Tab)
        assertTrue(focused().single() in Kind.Contract.others + Kind.Contract.primary, "${focused()}")
    }

    @Test
    fun `closing a card from the keyboard returns focus to the control that opened it`() {
        for (kind in Kind.entries) {
            open.value = false
            show(kind)
            key(Key.Tab)
            key(Key.Enter)
            assertTrue(open.value)
            open.value = false
            frame()
            assertEquals(listOf("Opener"), focused(), "$kind")
            close()
        }
    }

    @Test
    fun `closing a card clears focus when the control that opened it is gone`() {
        for (kind in Kind.entries) {
            open.value = false
            showOpener.value = true
            show(kind)
            key(Key.Tab)
            key(Key.Enter)
            showOpener.value = false
            frame()
            open.value = false
            frame()
            assertEquals(emptyList(), focused(), "$kind")
            close()
        }
    }

    @Test
    fun `a card opened by the pointer and closed leaves nothing focused`() {
        show(Kind.Contract)
        click("Opener")
        click("Start work")
        assertFalse(open.value)
        frame(40)
        assertEquals(emptyList(), focused())
    }
}
