package edu.uconn.cpubuilder.ui.levels

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import edu.uconn.cpubuilder.board.Shapes
import edu.uconn.cpubuilder.core.components.Catalog
import edu.uconn.cpubuilder.ui.theme.BarIcon
import edu.uconn.cpubuilder.ui.theme.BarIconGlyph
import edu.uconn.cpubuilder.ui.theme.Corner
import edu.uconn.cpubuilder.ui.theme.FocusRingGate
import edu.uconn.cpubuilder.ui.theme.LocalActionOrigin
import edu.uconn.cpubuilder.ui.theme.LocalFocusRingGate
import edu.uconn.cpubuilder.ui.theme.LocalPresence
import edu.uconn.cpubuilder.ui.theme.Motion
import edu.uconn.cpubuilder.ui.theme.presenceMotion
import edu.uconn.cpubuilder.ui.theme.Palette
import edu.uconn.cpubuilder.ui.theme.cornerMarks
import edu.uconn.cpubuilder.ui.theme.rememberFocusReturn

/**
 * Takes every press and release so nothing underneath can be clicked; a click whose press and release both land outside [card] and
 * that no child consumed calls [onDismiss]. Moves, hovers and scrolls are left alone: a consumed move cancels the click of a button inside the card.
 */
private fun Modifier.absorbsPointer(card: () -> Rect?, onDismiss: (() -> Unit)?) = pointerInput(onDismiss) {
    awaitPointerEventScope {
        var pressedOnScrim = false
        while (true) {
            val event = awaitPointerEvent()
            if (event.type != PointerEventType.Press && event.type != PointerEventType.Release) continue
            for (change in event.changes) {
                val onScrim = !change.isConsumed && card()?.contains(change.position) != true
                if (event.type == PointerEventType.Press) pressedOnScrim = onScrim
                if (event.type == PointerEventType.Release) {
                    if (pressedOnScrim && onScrim) onDismiss?.invoke()
                    pressedOnScrim = false
                }
                change.consume()
            }
        }
    }
}

/** A full-window dim layer; clicking the dim area outside [card] (the part of [content] that is not dim) calls [onDismiss]. */
@Composable
fun Scrim(onDismiss: (() -> Unit)? = null, card: () -> Rect? = { null }, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val leaving = LocalPresence.current?.exiting == true
    Box(
        modifier.fillMaxSize().absorbsPointer(card, if (leaving) null else onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.matchParentSize().presenceMotion().background(Palette.bgScrim))
        content()
    }
}

private const val WINDOW_MARGIN = 48

/** The control a card focuses when it opens; one per card, which [Modifier.opensFocused] marks. */
private val LocalOpeningFocus = compositionLocalOf<FocusRequester?> { null }

/** Marks the card's primary button as the one that takes focus when the card opens. */
@Composable
fun Modifier.opensFocused(): Modifier = LocalOpeningFocus.current?.let { focusRequester(it) } ?: this

/**
 * The panel shared by the contract card, the results and the help sheet: hairline frame, corner marks, a scrim behind it. It is [width] x [height] dp,
 * or the window minus [margin] dp when that is smaller. A null [height] sizes the card to its content, up to the window minus [margin]. It also owns the keyboard: focus moves to the button marked [opensFocused] when the card opens
 * (the ring shows only if it was opened from the keyboard), Tab and Shift+Tab cycle through the card alone, and focus goes back to the control
 * that had it when the card closes.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ModalCard(width: Int, height: Int?, pad: Int, onDismiss: () -> Unit, margin: Int = WINDOW_MARGIN, content: @Composable ColumnScope.() -> Unit) {
    val shape = Corner.Control.shape
    var bounds by remember { mutableStateOf<Rect?>(null) }
    val focus = LocalFocusManager.current
    val opening = remember { FocusRequester() }
    val group = remember { FocusRequester() }
    val origin = LocalActionOrigin.current
    val gate = remember { FocusRingGate(hidden = !origin.keyboard) }
    var inside by remember { mutableStateOf(false) }
    val leaving = LocalPresence.current?.exiting == true
    rememberFocusReturn()
    LaunchedEffect(inside, leaving) {
        if (!inside && !leaving) {
            withFrameNanos { }
            opening.requestFocus()
        }
    }
    val trap = Modifier
        .onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            gate.reveal()
            if (event.key != Key.Tab) return@onPreviewKeyEvent false
            val direction = if (event.isShiftPressed) FocusDirection.Previous else FocusDirection.Next
            if (!focus.moveFocus(direction)) {
                group.requestFocus()
                if (direction == FocusDirection.Previous) while (focus.moveFocus(FocusDirection.Next)) Unit
            }
            true
        }
        .focusRequester(group)
        .onFocusChanged { inside = it.hasFocus }
        .focusProperties { exit = { FocusRequester.Cancel } }
        .focusGroup()
    CompositionLocalProvider(LocalOpeningFocus provides opening, LocalFocusRingGate provides gate) {
        Scrim(onDismiss, card = { bounds }, modifier = trap) {
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.width(minOf(width.dp, maxWidth - margin.dp))
                        .then(if (height != null) Modifier.height(minOf(height.dp, maxHeight - margin.dp)) else Modifier.heightIn(max = maxHeight - margin.dp))
                        .onGloballyPositioned { bounds = it.boundsInParent() }
                        .presenceMotion(scaleFrom = Motion.ENTER_SCALE)
                        .background(Palette.bgPanel, shape)
                        .border(1.dp, Palette.lineFrame, shape)
                        .cornerMarks()
                        .padding(pad.dp),
                    content = content,
                )
            }
        }
    }
}

/** Pass, fail or not yet run: a check, a cross or a hollow dot, so the result never rests on colour alone. */
@Composable
fun ResultMark(passed: Boolean?, modifier: Modifier = Modifier) {
    Box(modifier.size(12.dp), contentAlignment = Alignment.Center) {
        when (passed) {
            true -> BarIconGlyph(BarIcon.Check, Palette.valid)
            false -> BarIconGlyph(BarIcon.Cross, Palette.invalid)
            null -> Box(Modifier.size(8.dp).border(1.2.dp, Palette.glyphStroke, CircleShape))
        }
    }
}

fun partLabel(part: String): String {
    val type = Catalog.parts.first { it.name == part }
    return type.displayName ?: Shapes.of(type.create()).name
}

fun lectureLabel(lecture: String) = if (lecture.isEmpty()) "" else "Lecture $lecture"
