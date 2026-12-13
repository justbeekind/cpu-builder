package edu.uconn.cpubuilder.board

import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire
import kotlin.math.sign

private fun cellsAlong(path: List<Cell>): List<Cell> {
    val cells = mutableListOf(path.first())
    for ((a, b) in path.zipWithNext()) {
        val dx = (b.x - a.x).sign
        val dy = (b.y - a.y).sign
        var p = a
        while (p != b) {
            p = Cell(p.x + dx, p.y + dy)
            cells += p
        }
    }
    return cells
}

/** For each output port with branching wires, the cells where those wires part ways; wires that only cross are not junctions. */
fun junctions(paths: Map<Wire, List<Cell>>): Map<PortRef, Set<Cell>> {
    val result = mutableMapOf<PortRef, MutableSet<Cell>>()
    for ((from, group) in paths.entries.groupBy { it.key.from }) {
        val cells = group.map { cellsAlong(it.value) }
        for (i in cells.indices) for (j in i + 1 until cells.size) {
            val a = cells[i]
            val b = cells[j]
            val shared = a.zip(b).takeWhile { (p, q) -> p == q }.size
            if (shared >= 1 && shared < a.size && shared < b.size) result.getOrPut(from) { mutableSetOf() } += a[shared - 1]
        }
    }
    return result
}
