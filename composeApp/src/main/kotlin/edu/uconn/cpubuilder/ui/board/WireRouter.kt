package edu.uconn.cpubuilder.ui.board

import kotlin.math.abs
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

/**
 * Corner points of an axis-aligned path from [from] to [to], leaving [from] toward [fromSide]
 * and arriving at [to] from [toSide], each with a stub of at least one cell.
 */
fun route(from: Cell, fromSide: Side, to: Cell, toSide: Side): List<Cell> {
    val leave = direction(fromSide)
    val arrive = direction(toSide)
    val fromStub = Cell(from.x + leave.x, from.y + leave.y)
    val toStub = Cell(to.x + arrive.x, to.y + arrive.y)

    var best: List<Cell>? = null
    var bestCost = Int.MAX_VALUE
    fun consider(middle: List<Cell>) {
        val path = simplify(listOf(from) + middle + to) ?: return
        if (path.size < 2 || !leaves(path, leave) || !leaves(path.asReversed(), arrive)) return
        val length = path.zipWithNext().sumOf { (p, q) -> abs(q.x - p.x) + abs(q.y - p.y) }
        val cost = length + path.size - 2
        if (cost < bestCost) {
            best = path
            bestCost = cost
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
    return best ?: listOf(from, to)
}
