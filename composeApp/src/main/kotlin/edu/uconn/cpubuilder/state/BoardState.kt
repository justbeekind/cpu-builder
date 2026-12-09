package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.board.BoardLayout
import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.board.Placement
import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire

sealed interface Selection {
    data class Block(val id: String) : Selection
    data class Connection(val wire: Wire) : Selection
}

data class BoardState(
    val placements: Map<String, Placement> = emptyMap(),
    val wires: List<Wire> = emptyList(),
    val selection: Selection? = null,
    val notice: String? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
) {
    fun toCircuit(): Circuit = Circuit(placements.mapValues { it.value.component }, wires)
}

sealed interface BoardEvent {
    data class PlaceComponent(val part: String, val origin: Cell) : BoardEvent
    data class MoveComponent(val id: String, val origin: Cell) : BoardEvent
    data class RemoveComponent(val id: String) : BoardEvent
    data class ConnectPorts(val from: PortRef, val to: PortRef) : BoardEvent
    data class RemoveWire(val wire: Wire) : BoardEvent
    data class Select(val selection: Selection?) : BoardEvent
    data object Clear : BoardEvent
    data class Load(val layout: BoardLayout) : BoardEvent
    data object DismissNotice : BoardEvent
    data object Undo : BoardEvent
    data object Redo : BoardEvent
}
