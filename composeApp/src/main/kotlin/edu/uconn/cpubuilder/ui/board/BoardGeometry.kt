package edu.uconn.cpubuilder.ui.board

import edu.uconn.cpubuilder.core.circuit.Component
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.state.BoardState
import edu.uconn.cpubuilder.state.Placement
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** True if a block at [origin] overlaps no other block and leaves at least one free cell around it. */
fun footprintFits(state: BoardState, component: Component<*>, origin: Cell, ignoreId: String? = null): Boolean {
    val shape = Shapes.of(component)
    return state.placements.values.none { other ->
        if (other.id == ignoreId) return@none false
        val otherShape = Shapes.of(other.component)
        origin.x < other.origin.x + otherShape.width + 1 &&
            other.origin.x < origin.x + shape.width + 1 &&
            origin.y < other.origin.y + otherShape.height + 1 &&
            other.origin.y < origin.y + shape.height + 1
    }
}

fun portCell(placement: Placement, port: String): Cell {
    val anchor = Shapes.of(placement.component).anchor(port)
    return Cell(placement.origin.x + anchor.dx, placement.origin.y + anchor.dy)
}

fun portSide(placement: Placement, port: String): Side = Shapes.of(placement.component).anchor(port).side

data class PortHit(val ref: PortRef, val isOutput: Boolean)

fun portAt(state: BoardState, x: Float, y: Float, radius: Float = 0.6f): PortHit? {
    var best: PortHit? = null
    var bestDistance = Float.MAX_VALUE
    for (placement in state.placements.values) {
        val ports = placement.component.inputs.map { it.name to false } + placement.component.outputs.map { it.name to true }
        for ((name, isOutput) in ports) {
            val cell = portCell(placement, name)
            val distance = hypot(x - cell.x, y - cell.y)
            if (distance <= radius && distance < bestDistance) {
                best = PortHit(PortRef(placement.id, name), isOutput)
                bestDistance = distance
            }
        }
    }
    return best
}

fun blockAt(state: BoardState, x: Float, y: Float): String? =
    state.placements.values.lastOrNull { placement ->
        val shape = Shapes.of(placement.component)
        x >= placement.origin.x && x <= placement.origin.x + shape.width &&
            y >= placement.origin.y && y <= placement.origin.y + shape.height
    }?.id

fun wirePath(state: BoardState, wire: Wire): List<Cell> {
    val from = state.placements.getValue(wire.from.component)
    val to = state.placements.getValue(wire.to.component)
    return route(
        portCell(from, wire.from.port),
        portSide(from, wire.from.port),
        portCell(to, wire.to.port),
        portSide(to, wire.to.port),
    )
}

private fun distanceToSegment(x: Float, y: Float, a: Cell, b: Cell): Float {
    val nearestX = x.coerceIn(min(a.x, b.x).toFloat(), max(a.x, b.x).toFloat())
    val nearestY = y.coerceIn(min(a.y, b.y).toFloat(), max(a.y, b.y).toFloat())
    return hypot(x - nearestX, y - nearestY)
}

fun wireAt(state: BoardState, x: Float, y: Float, tolerance: Float = 0.4f): Wire? =
    state.wires
        .map { wire -> wire to wirePath(state, wire).zipWithNext().minOf { (a, b) -> distanceToSegment(x, y, a, b) } }
        .filter { it.second <= tolerance }
        .minByOrNull { it.second }
        ?.first
