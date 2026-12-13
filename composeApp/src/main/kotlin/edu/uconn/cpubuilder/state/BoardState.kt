package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.board.BoardLayout
import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.board.Placement
import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.circuit.Component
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
    /** Catalog name to how many the player may place; null means unlimited. */
    val palette: Map<String, Int>? = null,
    /** The board a level starts with, which "Reset level" returns to; empty in the sandbox. */
    val baselinePlacements: Map<String, Placement> = emptyMap(),
    val baselineWires: List<Wire> = emptyList(),
    /**
     * The control table's rows as [ControlTable.saved] writes them, for a level with a table. A block holds a blank cell and a don't-care cell
     * the same way, so this is what undo and redo restore to tell them apart; null with no table.
     */
    val tableSaved: List<String>? = null,
    val baselineTableSaved: List<String>? = null,
) {
    fun toCircuit(): Circuit = Circuit(placements.mapValues { it.value.component }, wires)

    val atBaseline: Boolean get() = placements == baselinePlacements && wires == baselineWires && tableSaved == baselineTableSaved
}

/** How many more of [part] can be placed, or null when the board has no parts budget. */
fun BoardState.remaining(part: String): Int? =
    palette?.let { (it[part] ?: 0) - placements.values.count { placed -> !placed.locked && placed.part == part } }

sealed interface BoardEvent {
    data class PlaceComponent(val part: String, val origin: Cell) : BoardEvent
    data class MoveComponent(val id: String, val origin: Cell) : BoardEvent
    data class RemoveComponent(val id: String) : BoardEvent

    /** Opens or closes the lock of the locked block [id]; ignored for any other block. */
    data class ToggleLock(val id: String) : BoardEvent
    data class ConnectPorts(val from: PortRef, val to: PortRef) : BoardEvent

    /**
     * Swaps the component of block [id] for [component], which must have the same type and ports (a different
     * truth table, say). Position, wires and a locked block's lock stay. [tableSaved] becomes [BoardState.tableSaved]; a change to it alone is a step too.
     */
    data class ReplaceComponent(val id: String, val component: Component<*>, val tableSaved: List<String>? = null) : BoardEvent
    data class RemoveWire(val wire: Wire) : BoardEvent
    data class Select(val selection: Selection?) : BoardEvent
    data object Clear : BoardEvent

    /** Returns the board to [BoardState.baselinePlacements] and [BoardState.baselineWires] as one undoable step; ignored when it is already there. */
    data object ResetLevel : BoardEvent
    data class Load(val layout: BoardLayout) : BoardEvent

    /**
     * Replaces the board with [layout] and [palette], and forgets all undo history. [baseline] is what reset returns to;
     * [tableSaved] and [baselineTableSaved] are the control table of the board and of the baseline.
     */
    data class Open(
        val layout: BoardLayout,
        val palette: Map<String, Int>?,
        val baseline: BoardLayout = layout,
        val tableSaved: List<String>? = null,
        val baselineTableSaved: List<String>? = null,
    ) : BoardEvent
    data object DismissNotice : BoardEvent
    data object Undo : BoardEvent
    data object Redo : BoardEvent
}
