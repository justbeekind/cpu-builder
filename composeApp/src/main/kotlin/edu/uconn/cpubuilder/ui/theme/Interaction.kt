package edu.uconn.cpubuilder.ui.theme

import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Which accent a control's hover and pressed fills come from. */
enum class Tone { Neutral, Primary, Danger }

private const val PRIMARY_HOVER_LIGHTEN = 0.12f
private const val PRESSED_DARKEN = 0.14f
private val RING_WIDTH = 1.5.dp
private val RING_GAP = 2.dp

/** How far the hover and press colours have faded in, 0 to 1; only written while motion is on. */
internal class ControlBlend {
    var hover by mutableFloatStateOf(0f)
    var press by mutableFloatStateOf(0f)
}

/**
 * What a clickable looks like right now. Every clickable in the app reads its colours from here, so a transition added to
 * [fill] or [border] reaches all of them. Disabled controls report no hover, press or focus.
 * With motion on, hover fades in and out over [Motion.HOVER], a press shows at once and fades out over [Motion.PRESS_RELEASE].
 */
@Stable
class InteractionState internal constructor(
    val source: MutableInteractionSource,
    val enabled: Boolean,
    private val hoveredState: State<Boolean>,
    private val pressedState: State<Boolean>,
    private val focusedState: State<Boolean>,
    private val blend: ControlBlend? = null,
    /** Names this control's focus target, so focus can be sent back to it. */
    val requester: FocusRequester = FocusRequester(),
    private val ringGate: FocusRingGate? = null,
) {
    val hovered get() = enabled && hoveredState.value
    val pressed get() = enabled && pressedState.value

    /** Keyboard focus. Compose clickables take focus only from Tab, never from a pointer press, so this is the ring's condition; a [FocusRingGate] can hold it back. */
    val focused get() = enabled && focusedState.value && ringGate?.hidden != true

    private fun hoverAmount() = if (blend == null) (if (hovered) 1f else 0f) else blend.hover

    /** 1 while pressed, then back to 0 over the release; read it inside a graphics layer. */
    fun pressAmount(): Float = if (pressed) 1f else blend?.press ?: 0f

    private fun pressedColor(tone: Tone) = when (tone) {
        Tone.Neutral -> Palette.bgReadout
        Tone.Primary -> lerp(Palette.data, Color.Black, PRESSED_DARKEN)
        Tone.Danger -> lerp(Palette.invalid, Color.Black, PRESSED_DARKEN)
    }

    private fun hoverColor(tone: Tone) = when (tone) {
        Tone.Neutral -> Palette.bgControlHover
        Tone.Primary -> lerp(Palette.data, Color.White, PRIMARY_HOVER_LIGHTEN)
        Tone.Danger -> Palette.invalid
    }

    /** The fill for [base] in the current state: pressed beats hover. */
    fun fill(base: Color, tone: Tone = Tone.Neutral): Color {
        val press = pressAmount()
        val hover = hoverAmount()
        if (press == 0f && hover == 0f) return base
        if (press == 1f) return pressedColor(tone)
        val resting = if (hover == 1f) hoverColor(tone) else lerp(base, hoverColor(tone), hover)
        return if (press == 0f) resting else lerp(resting, pressedColor(tone), press)
    }

    /** The border for [base]: the frame colour while the pointer is over the control. */
    fun border(base: Color): Color = when (val hover = hoverAmount()) {
        0f -> base
        1f -> Palette.lineFrame
        else -> lerp(base, Palette.lineFrame, hover)
    }

    /** Reports a pointer press that a control's own gesture handling consumed, so [pressed] still follows it. */
    fun press(at: Offset): PressInteraction.Press = PressInteraction.Press(at).also { source.tryEmit(it) }

    fun release(press: PressInteraction.Press) {
        source.tryEmit(PressInteraction.Release(press))
    }

    fun cancel(press: PressInteraction.Press) {
        source.tryEmit(PressInteraction.Cancel(press))
    }
}

@Composable
fun rememberInteractionState(enabled: Boolean = true): InteractionState {
    val source = remember { MutableInteractionSource() }
    val hoveredState = source.collectIsHoveredAsState()
    val pressedState = source.collectIsPressedAsState()
    val level = LocalMotion.current
    val blend = if (level == MotionLevel.Off) null else remember { ControlBlend() }
    if (blend != null) {
        val hovered = enabled && hoveredState.value
        val pressed = enabled && pressedState.value
        LaunchedEffect(hovered) {
            val target = if (hovered) 1f else 0f
            if (blend.hover != target) animate(blend.hover, target, animationSpec = tween(Motion.HOVER, easing = Motion.EaseHover)) { v, _ -> blend.hover = v }
        }
        LaunchedEffect(pressed) {
            if (pressed) {
                blend.press = 1f
            } else if (blend.press != 0f) {
                animate(blend.press, 0f, animationSpec = tween(Motion.PRESS_RELEASE, easing = Motion.EaseOut)) { v, _ -> blend.press = v }
            }
        }
    }
    val requester = remember { FocusRequester() }
    val memory = LocalFocusMemory.current
    if (memory != null) {
        LaunchedEffect(source, memory) {
            source.interactions.collect {
                if (it is FocusInteraction.Focus) memory.current = requester else if (it is FocusInteraction.Unfocus && memory.current === requester) memory.current = null
            }
        }
    }
    return InteractionState(source, enabled, hoveredState, pressedState, source.collectIsFocusedAsState(), blend, requester, LocalFocusRingGate.current)
}

/** Scales the control down to [target] while it is pressed and back over the release. Only at full motion, and only for standalone controls. */
@Composable
fun Modifier.pressScale(state: InteractionState, target: Float = Motion.PRESS_SCALE): Modifier {
    if (LocalMotion.current != MotionLevel.Full) return this
    return graphicsLayer {
        val scale = 1f - (1f - target) * state.pressAmount()
        scaleX = scale
        scaleY = scale
    }
}

/** Draws the keyboard focus ring: 1.5 dp in [Palette.data], 2 dp outside the bounds (inside when [inset]), concentric with [radius]. */
fun Modifier.focusRing(state: InteractionState, radius: Dp, inset: Boolean = false): Modifier = drawWithContent {
    drawContent()
    if (!state.focused) return@drawWithContent
    val stroke = RING_WIDTH.toPx()
    val grow = (RING_GAP.toPx() + stroke / 2) * if (inset) -1f else 1f
    val corner = (radius.toPx() + grow).coerceAtLeast(0f)
    drawRoundRect(
        Palette.data,
        topLeft = Offset(-grow, -grow),
        size = Size(size.width + 2 * grow, size.height + 2 * grow),
        cornerRadius = CornerRadius(corner),
        style = Stroke(stroke),
    )
}

/** Hover, hand cursor and focus ring without a click handler, for controls that run their own pointer gesture. */
fun Modifier.pressable(
    state: InteractionState,
    radius: Dp = Corner.Control.radius,
    insetRing: Boolean = false,
): Modifier = this
    .focusRequester(state.requester)
    .focusRing(state, radius, insetRing)
    .then(if (state.enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
    .hoverable(state.source, state.enabled)

/**
 * Makes a region a button: hover and press fills come from [state], a hand cursor and a keyboard focus ring show when it is enabled,
 * and Tab, Enter and Space work. Apply it before any `clip` so the ring is never cut off. [description] names an icon-only control;
 * [selected] marks a tab.
 */
fun Modifier.interactive(
    state: InteractionState,
    onClick: () -> Unit,
    radius: Dp = Corner.Control.radius,
    role: Role = Role.Button,
    description: String? = null,
    selected: Boolean? = null,
    insetRing: Boolean = false,
): Modifier = this
    .pressable(state, radius, insetRing)
    .then(
        if (description != null || selected != null) {
            Modifier.semantics {
                if (description != null) contentDescription = description
                if (selected != null) this.selected = selected
            }
        } else {
            Modifier
        },
    )
    .clickable(interactionSource = state.source, indication = null, enabled = state.enabled, role = role, onClick = onClick)
