package edu.uconn.cpubuilder.board

import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.circuit.CircuitError
import edu.uconn.cpubuilder.core.circuit.Component
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.core.components.Catalog

/** The Catalog name of [component]: the part that makes an equal component, else the part named like its type. */
fun partName(component: Component<*>): String =
    Catalog.parts.firstOrNull { it.create() == component }?.name ?: component.type

/**
 * [part] is the Catalog name the block was made from. A [locked] block belongs to the level and cannot be removed;
 * it can be moved only while its lock is open ([lockOpen]).
 */
data class Placement(
    val id: String,
    val component: Component<*>,
    val origin: Cell,
    val part: String = partName(component),
    val locked: Boolean = false,
    val lockOpen: Boolean = false,
) {
    val canMove: Boolean get() = !locked || lockOpen
}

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
