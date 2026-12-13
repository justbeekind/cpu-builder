package edu.uconn.cpubuilder.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import edu.uconn.cpubuilder.encodeLevel
import edu.uconn.cpubuilder.game.bench.Score
import edu.uconn.cpubuilder.ui.levels.ContractCard
import edu.uconn.cpubuilder.ui.levels.Results
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(InternalComposeUiApi::class)
class ModalPointerTest {
    private var scene: ImageComposeScene? = null
    private var clock = 0L
    private var started = 0
    private var next = 0
    private var closed = 0
    private var dismissed = 0

    @AfterTest
    fun close() = scene?.close() ?: Unit

    private fun show(content: @Composable () -> Unit) {
        scene = ImageComposeScene(1000, 700, Density(1f), content = content)
        frame()
    }

    private fun frame() = checkNotNull(scene).let { it.render(clock.also { clock += 16_000_000 }); it.render(clock) }

    private fun nodes(): List<SemanticsNode> {
        fun walk(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::walk)
        return checkNotNull(scene).semanticsOwners.flatMap { walk(it.rootSemanticsNode) }
    }

    private fun button(label: String): Rect = nodes().first { node ->
        node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label }
    }.boundsInWindow

    private fun send(type: PointerEventType, at: Offset) {
        checkNotNull(scene).sendPointerEvent(type, at, buttons = PointerButtons(isPrimaryPressed = type == PointerEventType.Press), button = PointerButton.Primary)
        frame()
    }

    private fun jitterClick(label: String) {
        val at = button(label).center
        checkNotNull(scene).sendPointerEvent(PointerEventType.Move, at)
        frame()
        send(PointerEventType.Press, at)
        checkNotNull(scene).sendPointerEvent(PointerEventType.Move, at + Offset(2f, 0f), buttons = PointerButtons(isPrimaryPressed = true))
        frame()
        send(PointerEventType.Release, at + Offset(2f, 0f))
    }

    @Test
    fun `the contract card's buttons still click after a 2 px move`() {
        show { ContractCard(encodeLevel(), onStart = { started++ }, onBack = { closed++ }) }
        jitterClick("Start work")
        assertEquals(1, started)
        jitterClick("Back to levels")
        assertEquals(1, closed)
        assertEquals(1, started, "a button click is not a scrim click")
    }

    @Test
    fun `the results card's buttons still click after a 2 px move`() {
        show { Results(encodeLevel(), Score(10, 1.0, 3), null, onNext = { next++ }, onStay = { closed++ }) }
        jitterClick("Next level")
        assertEquals(1, next)
        jitterClick("Stay here")
        assertEquals(1, closed)
    }

    @Test
    fun `the help sheet's close button still clicks after a 2 px move`() {
        show { HelpSheet(onClose = { closed++ }) }
        jitterClick("Close help")
        assertEquals(1, closed)
    }

    @Test
    fun `a press on the scrim released on the card does not dismiss, and the reverse`() {
        show { ContractCard(encodeLevel(), onStart = { started++ }, onBack = { closed++ }) }
        val inside = Offset(500f, 300f)
        val outside = Offset(20f, 20f)
        send(PointerEventType.Press, outside)
        send(PointerEventType.Release, inside)
        send(PointerEventType.Press, inside)
        send(PointerEventType.Release, outside)
        assertEquals(0, started)
        send(PointerEventType.Press, outside)
        checkNotNull(scene).sendPointerEvent(PointerEventType.Move, outside + Offset(2f, 1f), buttons = PointerButtons(isPrimaryPressed = true))
        frame()
        send(PointerEventType.Release, outside + Offset(2f, 1f))
        assertEquals(1, started, "a press and release both on the scrim dismiss, even with jitter")
    }
}
