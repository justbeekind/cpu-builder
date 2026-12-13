package edu.uconn.cpubuilder.ui.board

import androidx.compose.ui.graphics.Path
import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.board.Obstacle
import edu.uconn.cpubuilder.board.Placement
import edu.uconn.cpubuilder.board.Shapes
import edu.uconn.cpubuilder.board.junctions
import edu.uconn.cpubuilder.board.obstacles
import edu.uconn.cpubuilder.board.wirePaths
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire

/**
 * Everything the board draws that depends only on the placements and wires, not on the view or the run:
 * routed wires, junctions, and outline paths in cell units (draw them under a cell-to-pixel transform).
 */
class BoardLayout(val placements: Map<String, Placement>, val wires: List<Wire>) {
    val paths: Map<Wire, List<Cell>> = wirePaths(placements, wires)
    val junctions: Map<PortRef, Set<Cell>> = junctions(paths)
    val connected: Set<PortRef> = wires.flatMapTo(mutableSetOf()) { listOf(it.from, it.to) }
    val wiresByOutput: Map<PortRef, List<Wire>> = wires.groupBy { it.from }
    val obstacles: List<Obstacle> = obstacles(placements.values)
    val wirePaths: Map<Wire, Path> = paths.mapValues { (_, cells) -> cellPath(cells) }
    val outlines: Map<String, Path> = placements.mapValues { (_, placement) ->
        outlinePath(Shapes.of(placement.component), placement.origin.x.toFloat(), placement.origin.y.toFloat(), 1f)
    }
}

private fun cellPath(cells: List<Cell>) = Path().apply {
    cells.forEachIndexed { i, cell -> if (i == 0) moveTo(cell.x.toFloat(), cell.y.toFloat()) else lineTo(cell.x.toFloat(), cell.y.toFloat()) }
}
