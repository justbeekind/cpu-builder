package edu.uconn.cpubuilder.board

import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.circuit.CircuitError
import edu.uconn.cpubuilder.core.circuit.Component
import edu.uconn.cpubuilder.core.circuit.Wire

data class Placement(val id: String, val component: Component<*>, val origin: Cell)

data class BoardLayout(val placements: List<Placement>, val wires: List<Wire>)

/**
 * True when [layout] can be loaded as a board: ids are unique, no two blocks overlap or sit closer than the gap,
 * and the wiring has no unknown ports, width mismatches or multiple drivers. A combinational loop is allowed.
 */
fun validate(layout: BoardLayout): Boolean {
    val placements = layout.placements
    if (placements.map { it.id }.toSet().size != placements.size) return false
    if (!placements.all { footprintFits(placements, it.component, it.origin, ignoreId = it.id) }) return false
    val circuit = Circuit(placements.associate { it.id to it.component }, layout.wires)
    return circuit.check().all { it is CircuitError.CombinationalLoop }
}
