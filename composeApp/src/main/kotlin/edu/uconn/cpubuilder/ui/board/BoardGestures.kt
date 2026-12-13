package edu.uconn.cpubuilder.ui.board

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.board.Shapes
import edu.uconn.cpubuilder.board.Side
import edu.uconn.cpubuilder.board.blockAt
import edu.uconn.cpubuilder.board.portAt
import edu.uconn.cpubuilder.board.portCell
import edu.uconn.cpubuilder.board.portSide
import edu.uconn.cpubuilder.board.wireAt
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.core.components.Catalog
import edu.uconn.cpubuilder.state.BoardEvent
import edu.uconn.cpubuilder.state.BoardState
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.Selection
import edu.uconn.cpubuilder.ui.Gesture
import edu.uconn.cpubuilder.ui.WorkbenchUi
import kotlin.math.floor
import kotlin.math.pow

private const val ZOOM_STEP = 1.1f
const val FIXED_PART_MESSAGE = "This part belongs to the level and cannot be removed"
const val LOCKED_PART_MESSAGE = "This part is locked. Press L to unlock and move it."

/** Removes the block [id], or says why not when the level fixes it in place. */
fun removeBlock(holder: BoardStateHolder, ui: WorkbenchUi, id: String) {
    if (holder.state.value.placements.getValue(id).locked) ui.message = FIXED_PART_MESSAGE else holder.send(BoardEvent.RemoveComponent(id))
}

private fun snap(value: Float) = floor(value + 0.5f).toInt()

data class WireTarget(val end: Cell, val endSide: Side, val to: PortRef?, val wrongWidth: PortRef?)

fun wireTarget(state: BoardState, from: PortRef, pointer: Offset): WireTarget {
    val source = state.placements.getValue(from.component)
    val width = source.component.outputs.first { it.name == from.port }.width
    val free = WireTarget(Cell(snap(pointer.x), snap(pointer.y)), opposite(portSide(source, from.port)), null, null)
    val hit = portAt(state.placements.values, pointer.x, pointer.y)?.takeIf { !it.isOutput } ?: return free
    val target = state.placements.getValue(hit.ref.component)
    val cell = portCell(target, hit.ref.port)
    return if (target.component.inputs.first { it.name == hit.ref.port }.width == width) {
        WireTarget(cell, portSide(target, hit.ref.port), hit.ref, null)
    } else {
        free.copy(wrongWidth = hit.ref)
    }
}

/** Where a block of [type] dragged to [windowPos] would land, or null when the pointer is off the board. */
fun placementOrigin(type: String, windowPos: Offset, bounds: Rect, view: ViewTransform): Cell? {
    if (!bounds.contains(windowPos)) return null
    val shape = Shapes.of(Catalog.create(type) ?: return null)
    val cell = view.toCell(windowPos - bounds.topLeft)
    return Cell(snap(cell.x - shape.width / 2f), snap(cell.y - shape.height / 2f))
}

class BoardGestures(
    private val holder: BoardStateHolder,
    private val ui: WorkbenchUi,
    private val unit: Float,
    private val paths: () -> Map<Wire, List<Cell>>,
) {
    private val state get() = holder.state.value
    private val view get() = ui.transform(unit)
    private val dragSlop = unit / 4f

    fun hover(pos: Offset?) {
        ui.pointer = pos
        refreshHover()
    }

    /** Recomputes the hover target from the last pointer position, for when the board or the view moved under a still pointer. */
    fun refreshHover() {
        ui.hover = ui.pointer?.let { view.toCell(it) }?.let { hoverTarget(state.placements.values, it.x, it.y) }
    }

    fun down(pos: Offset, secondary: Boolean) {
        ui.message = null
        val cell = view.toCell(pos)
        if (secondary && ui.live(state) != Gesture.Idle) {
            ui.gesture = Gesture.Idle
            return
        }
        val port = portAt(state.placements.values, cell.x, cell.y)
        val block = port?.ref?.component ?: blockAt(state.placements.values, cell.x, cell.y)
        val wire = if (block == null) wireAt(paths(), cell.x, cell.y) else null
        if (secondary) {
            when {
                block != null -> removeBlock(holder, ui, block)
                wire != null -> holder.send(BoardEvent.RemoveWire(wire))
            }
            return
        }
        ui.gesture = when {
            port != null && port.isOutput -> Gesture.Wiring(port.ref, wireTarget(state, port.ref, cell))
            block != null -> Gesture.PressBlock(block, pos, cell, state.placements.getValue(block).origin)
            wire != null -> Gesture.PressWire(wire, pos)
            else -> Gesture.PressEmpty(pos, ui.pan)
        }
    }

    fun move(pos: Offset) {
        val cell = view.toCell(pos)
        ui.gesture = when (val g = ui.live(state)) {
            Gesture.Idle -> g
            is Gesture.PressBlock -> when {
                (pos - g.startPx).getDistance() <= dragSlop -> g
                !state.placements.getValue(g.id).canMove -> {
                    ui.message = LOCKED_PART_MESSAGE
                    Gesture.Idle
                }
                else -> moveBlock(g.id, g.startCell, g.startOrigin, cell)
            }
            is Gesture.MoveBlock -> moveBlock(g.id, g.startCell, g.startOrigin, cell)
            is Gesture.PressWire -> if ((pos - g.startPx).getDistance() > dragSlop) Gesture.Idle else g
            is Gesture.PressEmpty ->
                if ((pos - g.startPx).getDistance() > dragSlop) pan(g.startPx, g.startPan, pos) else g
            is Gesture.Pan -> pan(g.startPx, g.startPan, pos)
            is Gesture.Wiring -> wireTarget(state, g.from, cell).let { if (it == g.target) g else g.copy(target = it) }
        }
    }

    fun up(pos: Offset) {
        when (val g = ui.live(state)) {
            is Gesture.PressBlock -> holder.send(BoardEvent.Select(Selection.Block(g.id)))
            is Gesture.MoveBlock -> {
                holder.send(BoardEvent.Select(Selection.Block(g.id)))
                holder.send(BoardEvent.MoveComponent(g.id, g.origin))
            }
            is Gesture.PressWire -> holder.send(BoardEvent.Select(Selection.Connection(g.wire)))
            is Gesture.PressEmpty -> holder.send(BoardEvent.Select(null))
            is Gesture.Wiring -> wireTarget(state, g.from, view.toCell(pos)).to?.let {
                holder.send(BoardEvent.ConnectPorts(g.from, it))
            }
            is Gesture.Pan, Gesture.Idle -> Unit
        }
        ui.gesture = Gesture.Idle
    }

    fun scroll(pos: Offset, deltaY: Float) {
        ui.viewTouched = true
        ui.apply(view.zoomAbout(pos, ui.zoom * ZOOM_STEP.pow(-deltaY)))
    }

    private fun moveBlock(id: String, startCell: Offset, startOrigin: Cell, cell: Offset) = Gesture.MoveBlock(
        id, startCell, startOrigin,
        Cell(snap(startOrigin.x + cell.x - startCell.x), snap(startOrigin.y + cell.y - startCell.y)),
    )

    private fun pan(startPx: Offset, startPan: Offset, pos: Offset): Gesture {
        ui.viewTouched = true
        ui.pan = startPan + (pos - startPx)
        return Gesture.Pan(startPx, startPan)
    }
}
