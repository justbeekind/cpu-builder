package edu.uconn.cpubuilder.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.state.BoardEvent
import edu.uconn.cpubuilder.state.BoardState
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.ui.board.HoverTarget
import edu.uconn.cpubuilder.ui.board.ViewTransform
import edu.uconn.cpubuilder.ui.board.WireTarget

/** Where a text field reports that it gained or lost focus (once per change); the workbench provides it. */
val LocalTextFocus = compositionLocalOf<(Boolean) -> Unit> { {} }

/** Where a text field reports that a pointer press landed on it, so the workbench does not take focus away; the workbench provides it. */
val LocalTextPress = compositionLocalOf<() -> Unit> { {} }

/** Marks the text field it is applied to, so board shortcuts (undo, redo, Delete, the run keys) stay out of its way. */
@Composable
fun Modifier.reportsTextFocus(): Modifier {
    val report = LocalTextFocus.current
    val pressed = LocalTextPress.current
    val focused = remember { booleanArrayOf(false) }
    fun set(value: Boolean) {
        if (focused[0] == value) return
        focused[0] = value
        report(value)
    }
    DisposableEffect(Unit) { onDispose { set(false) } }
    return onFocusChanged { set(it.hasFocus) }.pointerInput(pressed) {
        awaitPointerEventScope {
            while (true) {
                if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) pressed()
            }
        }
    }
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
    data class Wiring(val from: PortRef, val target: WireTarget) : Gesture
}

/** Transient gesture state. Nothing here is part of the board model. */
class WorkbenchUi {
    var pan by mutableStateOf(Offset.Zero)
    var zoom by mutableStateOf(1f)
    var boardBounds by mutableStateOf(Rect.Zero)
    var partDrag by mutableStateOf<PartDrag?>(null)
    var gesture by mutableStateOf<Gesture>(Gesture.Idle)

    /** What the pointer is over; changes only when that does, so pointer moves within one target do not redraw the board. */
    var hover by mutableStateOf<HoverTarget?>(null)

    /** The last pointer position over the board in board pixels, kept out of snapshot state on purpose. */
    var pointer: Offset? = null

    /** Window-pixel centre of each parts-list row, by catalog name, as last laid out. */
    val partRowCenters = mutableStateMapOf<String, Offset>()

    /** The height the player dragged the dock to; null keeps the default. Kept for the session, not between launches. */
    var dockHeight by mutableStateOf<Dp?>(null)

    /** The dock is folded down to its tab row. */
    var dockCollapsed by mutableStateOf(false)

    /** The dock's height in a window [content] tall. */
    fun dockHeightIn(content: Dp): Dp = WorkbenchLayout.dockHeightFor(content, dockHeight, dockCollapsed)

    /** Moves the dock's top edge by [delta] (negative is up); dragging opens a collapsed dock. */
    fun resizeDock(content: Dp, delta: Dp) {
        val current = WorkbenchLayout.dockHeightFor(content, dockHeight, collapsed = false)
        dockHeight = (current - delta).coerceIn(WorkbenchLayout.dockTabHeight, WorkbenchLayout.dockMax(content))
        dockCollapsed = false
    }

    fun resetDockHeight() {
        dockHeight = null
        dockCollapsed = false
    }

    /** The title of the dock tab on show; null while the dock is folded down. The dock sets it. */
    var openDockTab by mutableStateOf<String?>(null)

    /** The help sheet is showing. */
    var helpOpen by mutableStateOf(false)

    /** The player has placed a wire (or the board came with some) since this workbench opened; the empty-board hint stays away after that. */
    var wired by mutableStateOf(false)

    /** The sandbox's "Load…" menu is showing. */
    var loadMenuOpen by mutableStateOf(false)

    private var focusedFields by mutableIntStateOf(0)

    /** A text field has keyboard focus, so board shortcuts must leave the keys alone. */
    val textFocused: Boolean get() = focusedFields > 0

    fun textFocusChanged(focused: Boolean) {
        focusedFields += if (focused) 1 else -1
    }

    /** Takes keyboard focus off whatever has it; the workbench sets this to the window's focus manager. */
    var clearFocus: () -> Unit = {}

    private var pressedTextField = false

    fun textFieldPressed() {
        pressedTextField = true
    }

    /** Called once per pointer press after every other handler ran; returns whether the press was not on a text field. */
    fun pressOutsideTextField(): Boolean = !pressedTextField.also { pressedTextField = false }

    /** The results card was closed with "Keep building" or Esc; a new verdict shows it again. */
    var resultsDismissed by mutableStateOf(false)

    private val dismissedNotices = mutableStateSetOf<String>()

    /** Whether the status notice [text] should show; a dismissed one stays hidden until it has gone away once. */
    fun noticeVisible(text: String) = text !in dismissedNotices

    fun dismissNotice(text: String) {
        dismissedNotices.add(text)
    }

    /** Forgets dismissals of notices that are no longer raised, so they show again when raised again. */
    fun noticesRaised(active: Set<String>) {
        dismissedNotices.retainAll(active)
    }

    /** A short note on the board, such as why a drag did nothing; cleared by the next press. */
    var message by mutableStateOf<String?>(null)

    fun transform(unit: Float) = ViewTransform(pan, zoom, unit)

    fun apply(view: ViewTransform) {
        pan = view.pan
        zoom = view.zoom
    }

    /** True once the player has panned or zoomed by hand since the last fit; automatic refitting then leaves the view alone. */
    var viewTouched = false

    /** The board size the view was last fitted to; null until the first fit. */
    var fittedSize: Size? = null

    private var viewUnit = 0f

    /** Shows [view] as a fit to a board of [boardSize] pixels. */
    fun fit(view: ViewTransform, boardSize: Size) {
        apply(view)
        viewTouched = false
        fittedSize = boardSize
    }

    /** Keeps the view's pan meaningful when the pixel size of a cell changes (the UI scale changed). */
    fun unitChanged(unit: Float) {
        if (viewUnit != 0f && viewUnit != unit) pan *= unit / viewUnit
        viewUnit = unit
    }

    /** Fits the whole circuit in the board area; the workbench on screen sets this. */
    var fitView: () -> Unit = {}

    /** Shows the board at 100% around the circuit's centre; the workbench on screen sets this. */
    var actualSize: () -> Unit = {}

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
