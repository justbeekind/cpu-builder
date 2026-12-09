package edu.uconn.cpubuilder.ui.board

import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

private fun direction(side: Side) = when (side) {
    Side.LEFT -> Cell(-1, 0)
    Side.RIGHT -> Cell(1, 0)
    Side.TOP -> Cell(0, -1)
    Side.BOTTOM -> Cell(0, 1)
}

/** Drops repeated points and merges collinear runs; null if the path doubles back on itself. */
private fun simplify(points: List<Cell>): List<Cell>? {
    val result = ArrayList<Cell>()
    for (point in points) {
        if (result.lastOrNull() == point) continue
        result += point
        while (result.size >= 3) {
            val a = result[result.size - 3]
            val b = result[result.size - 2]
            val c = result[result.size - 1]
            val abx = b.x - a.x
            val aby = b.y - a.y
            val bcx = c.x - b.x
            val bcy = c.y - b.y
            if (abx * bcy - aby * bcx != 0) break
            if (abx * bcx + aby * bcy < 0) return null
            result.removeAt(result.size - 2)
        }
    }
    return result
}

private fun leaves(path: List<Cell>, d: Cell) =
    (path[1].x - path[0].x).sign == d.x && (path[1].y - path[0].y).sign == d.y

private fun candidates(a: Int, b: Int) =
    listOf((a + b) / 2, a, b, a - 1, a + 1, b - 1, b + 1).distinct()

/** A closed rectangle of grid points, [left..right] x [top..bottom], that wires may not enter. */
data class Obstacle(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    fun contains(p: Cell) = p.x in left..right && p.y in top..bottom
}

private const val BEND_PENALTY = 3
private const val SEARCH_MARGIN = 4
private val headings = listOf(Cell(1, 0), Cell(0, 1), Cell(-1, 0), Cell(0, -1))

private class Search(
    val x: Int,
    val y: Int,
    val heading: Int,
    val cost: Int,
    val estimate: Int,
    val parent: Search?,
    val done: Boolean = false,
)

private fun searchRoute(
    from: Cell,
    leave: Cell,
    to: Cell,
    arrive: Cell,
    obstacles: List<Obstacle>,
    blocked: (Cell) -> Boolean,
): List<Cell>? {
    val fromStub = Cell(from.x + leave.x, from.y + leave.y)
    val toStub = Cell(to.x + arrive.x, to.y + arrive.y)
    if (blocked(fromStub) || blocked(toStub)) return null
    val left = min(obstacles.minOf { it.left }, min(from.x, to.x)) - SEARCH_MARGIN
    val right = max(obstacles.maxOf { it.right }, max(from.x, to.x)) + SEARCH_MARGIN
    val top = min(obstacles.minOf { it.top }, min(from.y, to.y)) - SEARCH_MARGIN
    val bottom = max(obstacles.maxOf { it.bottom }, max(from.y, to.y)) + SEARCH_MARGIN
    val width = right - left + 1
    val height = bottom - top + 1
    fun index(x: Int, y: Int, heading: Int) = ((y - top) * width + (x - left)) * 4 + heading
    fun estimate(x: Int, y: Int) = abs(x - toStub.x) + abs(y - toStub.y)

    val best = IntArray(width * height * 4) { Int.MAX_VALUE }
    val queue = PriorityQueue<Search>(compareBy { it.cost + it.estimate })
    val startHeading = headings.indexOf(leave)
    val finalHeading = headings.indexOf(Cell(-arrive.x, -arrive.y))
    queue += Search(fromStub.x, fromStub.y, startHeading, 1, estimate(fromStub.x, fromStub.y), null)
    best[index(fromStub.x, fromStub.y, startHeading)] = 1

    while (true) {
        val node = queue.poll() ?: return null
        if (node.cost > best[index(node.x, node.y, node.heading)]) continue
        if (node.done) {
            val points = ArrayList<Cell>()
            var step: Search? = node
            while (step != null) {
                points += Cell(step.x, step.y)
                step = step.parent
            }
            return simplify(listOf(from) + points.asReversed())
        }
        if (node.x == toStub.x && node.y == toStub.y) {
            if (node.heading != (finalHeading + 2) % 4) {
                val turn = if (node.heading == finalHeading) 0 else BEND_PENALTY
                queue += Search(to.x, to.y, finalHeading, node.cost + 1 + turn, 0, node, done = true)
            }
            continue
        }
        for (heading in headings.indices) {
            if (heading == (node.heading + 2) % 4) continue
            val nx = node.x + headings[heading].x
            val ny = node.y + headings[heading].y
            if (nx !in left..right || ny !in top..bottom || blocked(Cell(nx, ny))) continue
            val cost = node.cost + 1 + if (heading == node.heading) 0 else BEND_PENALTY
            val slot = index(nx, ny, heading)
            if (cost >= best[slot]) continue
            best[slot] = cost
            queue += Search(nx, ny, heading, cost, estimate(nx, ny), node)
        }
    }
}

/**
 * Corner points of an axis-aligned path from [from] to [to], leaving [from] toward [fromSide]
 * and arriving at [to] from [toSide], each with a stub of at least one cell.
 * The path avoids [obstacles] except at [from] and [to] themselves whenever such a path exists.
 */
fun route(from: Cell, fromSide: Side, to: Cell, toSide: Side, obstacles: List<Obstacle> = emptyList()): List<Cell> {
    val leave = direction(fromSide)
    val arrive = direction(toSide)
    val fromStub = Cell(from.x + leave.x, from.y + leave.y)
    val toStub = Cell(to.x + arrive.x, to.y + arrive.y)
    fun blocked(p: Cell) = p != from && p != to && obstacles.any { it.contains(p) }

    fun clear(path: List<Cell>) = path.zipWithNext().all { (p, q) ->
        val dx = (q.x - p.x).sign
        val dy = (q.y - p.y).sign
        generateSequence(p) { if (it == q) null else Cell(it.x + dx, it.y + dy) }.none(::blocked)
    }

    var best: List<Cell>? = null
    var bestCost = Int.MAX_VALUE
    var bestClear: List<Cell>? = null
    var bestClearCost = Int.MAX_VALUE
    fun consider(middle: List<Cell>) {
        val path = simplify(listOf(from) + middle + to) ?: return
        if (path.size < 2 || !leaves(path, leave) || !leaves(path.asReversed(), arrive)) return
        val length = path.zipWithNext().sumOf { (p, q) -> abs(q.x - p.x) + abs(q.y - p.y) }
        val cost = length + path.size - 2
        if (cost < bestCost) {
            best = path
            bestCost = cost
        }
        if (cost < bestClearCost && clear(path)) {
            bestClear = path
            bestClearCost = cost
        }
    }

    val midX = (fromStub.x + toStub.x) / 2
    val midY = (fromStub.y + toStub.y) / 2
    consider(emptyList())
    consider(listOf(fromStub, Cell(midX, fromStub.y), Cell(midX, toStub.y), toStub))
    consider(listOf(fromStub, Cell(fromStub.x, midY), Cell(toStub.x, midY), toStub))
    for (cx in candidates(fromStub.x, toStub.x)) {
        for (cy in candidates(fromStub.y, toStub.y)) {
            consider(listOf(fromStub, Cell(cx, fromStub.y), Cell(cx, cy), Cell(toStub.x, cy), toStub))
            consider(listOf(fromStub, Cell(fromStub.x, cy), Cell(cx, cy), Cell(cx, toStub.y), toStub))
        }
    }
    bestClear?.let { return it }
    if (obstacles.isNotEmpty()) searchRoute(from, leave, to, arrive, obstacles, ::blocked)?.let { return it }
    return best ?: listOf(from, to)
}
