package edu.uconn.cpubuilder.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.state.BoardEvent
import edu.uconn.cpubuilder.state.BoardState
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.ui.board.ViewTransform

/** Where a text field reports that it gained or lost focus (once per change); the workbench provides it. */
val LocalTextFocus = compositionLocalOf<(Boolean) -> Unit> { {} }

/** Marks the text field it is applied to, so board shortcuts (undo, redo, Esc) stay out of its way. */
@Composable
fun Modifier.reportsTextFocus(): Modifier {
    val report = LocalTextFocus.current
    val focused = remember { booleanArrayOf(false) }
    fun set(value: Boolean) {
        if (focused[0] == value) return
        focused[0] = value
        report(value)
    }
    DisposableEffect(Unit) { onDispose { set(false) } }
    return onFocusChanged { set(it.hasFocus) }
}

/** A part being dragged out of the parts list; [pos] is in window pixels. */
data class PartDrag(val type: String, val pos: Offset)

sealed interface Gesture {
    data object Idle : Gesture
    data class PressBlock(val id: String, val startPx: Offset, val startCell: Offset, val startOrigin: Cell) : Gesture
    data class MoveBlock(val id: String, val startCell: Offset, val startOrigin: Cell, val origin: Cell) : Gesture
    data class PressWire(val wire: Wire, val startPx: Offset) : Gesture
    data class PressEmpty(val startPx: Offset, val startPan: Offset) : Gesture
    data class Pan(val startPx: Offset, val startPan: Offset) : Gesture
    data class Wiring(val from: PortRef, val pointer: Offset) : Gesture
}

/** Transient gesture state. Nothing here is part of the board model. */
class WorkbenchUi {
    var pan by mutableStateOf(Offset.Zero)
    var zoom by mutableStateOf(1f)
    var boardBounds by mutableStateOf(Rect.Zero)
    var partDrag by mutableStateOf<PartDrag?>(null)
    var gesture by mutableStateOf<Gesture>(Gesture.Idle)
    var hover by mutableStateOf<Offset?>(null)

    /** The sandbox's "Load…" menu is showing. */
    var loadMenuOpen by mutableStateOf(false)

    private var focusedFields by mutableIntStateOf(0)

    /** A text field has keyboard focus, so board shortcuts must leave the keys alone. */
    val textFocused: Boolean get() = focusedFields > 0

    fun textFocusChanged(focused: Boolean) {
        focusedFields += if (focused) 1 else -1
    }

    /** A short note on the board, such as why a drag did nothing; cleared by the next press. */
    var message by mutableStateOf<String?>(null)

    fun transform(unit: Float) = ViewTransform(pan, zoom, unit)

    fun apply(view: ViewTransform) {
        pan = view.pan
        zoom = view.zoom
    }

    fun cancel() {
        gesture = Gesture.Idle
        partDrag = null
    }

    /** [gesture] if everything it refers to is still on [state]'s board, otherwise Idle. */
    fun live(state: BoardState): Gesture {
        val g = gesture
        val valid = when (g) {
            Gesture.Idle, is Gesture.PressEmpty, is Gesture.Pan -> true
            is Gesture.PressBlock -> g.id in state.placements
            is Gesture.MoveBlock -> g.id in state.placements
            is Gesture.PressWire -> g.wire in state.wires
            is Gesture.Wiring -> state.placements[g.from.component]?.component?.outputs?.any { it.name == g.from.port } == true
        }
        return if (valid) g else Gesture.Idle
    }

    /** Drops [gesture] if the board no longer has what it refers to. */
    fun reconcile(state: BoardState) {
        if (live(state) == Gesture.Idle) gesture = Gesture.Idle
    }

    fun undo(holder: BoardStateHolder) {
        cancel()
        holder.send(BoardEvent.Undo)
    }

    fun redo(holder: BoardStateHolder) {
        cancel()
        holder.send(BoardEvent.Redo)
    }
}
