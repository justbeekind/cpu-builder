package edu.uconn.cpubuilder.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.ui.board.Cell
import edu.uconn.cpubuilder.ui.board.ViewTransform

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

    fun transform(unit: Float) = ViewTransform(pan, zoom, unit)

    fun apply(view: ViewTransform) {
        pan = view.pan
        zoom = view.zoom
    }

    fun cancel() {
        gesture = Gesture.Idle
        partDrag = null
    }
}
