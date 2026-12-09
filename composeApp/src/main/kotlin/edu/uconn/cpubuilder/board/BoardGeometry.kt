package edu.uconn.cpubuilder.board

import edu.uconn.cpubuilder.core.circuit.Component
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

const val BLOCK_GAP = 2

/** True if a block at [origin] overlaps no other block and leaves at least two free cells around it. */
fun footprintFits(placements: Collection<Placement>, component: Component<*>, origin: Cell, ignoreId: String? = null): Boolean {
    val shape = Shapes.of(component)
    return placements.none { other ->
        if (other.id == ignoreId) return@none false
        val otherShape = Shapes.of(other.component)
        origin.x < other.origin.x + otherShape.width + BLOCK_GAP &&
            other.origin.x < origin.x + shape.width + BLOCK_GAP &&
            origin.y < other.origin.y + otherShape.height + BLOCK_GAP &&
            other.origin.y < origin.y + shape.height + BLOCK_GAP
    }
}

fun portCell(placement: Placement, port: String): Cell {
    val anchor = Shapes.of(placement.component).anchor(port)
    return Cell(placement.origin.x + anchor.dx, placement.origin.y + anchor.dy)
}

fun portSide(placement: Placement, port: String): Side = Shapes.of(placement.component).anchor(port).side

data class PortHit(val ref: PortRef, val isOutput: Boolean)

fun portAt(placements: Collection<Placement>, x: Float, y: Float, radius: Float = 0.6f): PortHit? {
    var best: PortHit? = null
    var bestDistance = Float.MAX_VALUE
    for (placement in placements) {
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

fun blockAt(placements: Collection<Placement>, x: Float, y: Float): String? =
    placements.lastOrNull { placement ->
        val shape = Shapes.of(placement.component)
        x >= placement.origin.x && x <= placement.origin.x + shape.width &&
            y >= placement.origin.y && y <= placement.origin.y + shape.height
    }?.id

fun obstacles(placements: Collection<Placement>): List<Obstacle> = placements.map { placement ->
    val shape = Shapes.of(placement.component)
    Obstacle(placement.origin.x, placement.origin.y, placement.origin.x + shape.width, placement.origin.y + shape.height)
}

private fun routeWire(placements: Map<String, Placement>, wire: Wire, obstacles: List<Obstacle>): List<Cell> {
    val from = placements.getValue(wire.from.component)
    val to = placements.getValue(wire.to.component)
    return route(
        portCell(from, wire.from.port),
        portSide(from, wire.from.port),
        portCell(to, wire.to.port),
        portSide(to, wire.to.port),
        obstacles,
    )
}

fun wirePath(placements: Map<String, Placement>, wire: Wire): List<Cell> =
    routeWire(placements, wire, obstacles(placements.values))

fun wirePaths(placements: Map<String, Placement>, wires: List<Wire>): Map<Wire, List<Cell>> {
    val obstacles = obstacles(placements.values)
    return wires.associateWith { routeWire(placements, it, obstacles) }
}

private fun distanceToSegment(x: Float, y: Float, a: Cell, b: Cell): Float {
    val nearestX = x.coerceIn(min(a.x, b.x).toFloat(), max(a.x, b.x).toFloat())
    val nearestY = y.coerceIn(min(a.y, b.y).toFloat(), max(a.y, b.y).toFloat())
    return hypot(x - nearestX, y - nearestY)
}

fun wireAt(paths: Map<Wire, List<Cell>>, x: Float, y: Float, tolerance: Float = 0.4f): Wire? =
    paths
        .map { (wire, path) -> wire to path.zipWithNext().minOf { (a, b) -> distanceToSegment(x, y, a, b) } }
        .filter { it.second <= tolerance }
        .minByOrNull { it.second }
        ?.first

/** About how tall a value chip is, in cells. */
const val CHIP_HEIGHT_CELLS = 1.1f

/**
 * True when two neighbouring output ports of [component] sit closer than a value chip is tall, so their
 * chips would cover each other. Such a block shows its chips only while it is selected or hovered.
 */
fun hasCrowdedOutputs(component: Component<*>): Boolean {
    val shape = Shapes.of(component)
    val outputs = component.outputs.map { it.name }.toSet()
    return shape.anchors.filter { it.port in outputs }
        .groupBy { it.side }
        .any { (side, anchors) ->
            val along = anchors.map { if (side == Side.LEFT || side == Side.RIGHT) it.dy else it.dx }.sorted()
            along.zipWithNext().any { (a, b) -> b - a < CHIP_HEIGHT_CELLS }
        }
}
