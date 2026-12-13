package edu.uconn.cpubuilder.ui.board

import edu.uconn.cpubuilder.board.Placement
import edu.uconn.cpubuilder.board.blockAt
import edu.uconn.cpubuilder.board.portAt
import edu.uconn.cpubuilder.core.circuit.PortRef

/** What the pointer is over, so the board redraws only when this changes and not on every pointer move. */
data class HoverTarget(val block: String?, val port: PortRef?)

/** The block and port under the board position ([x], [y] in cells), or null when it is over neither. */
fun hoverTarget(placements: Collection<Placement>, x: Float, y: Float): HoverTarget? {
    val block = blockAt(placements, x, y)
    val port = portAt(placements, x, y)?.ref
    return if (block == null && port == null) null else HoverTarget(block, port)
}
