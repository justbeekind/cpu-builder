package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.board.Placement
import edu.uconn.cpubuilder.board.Shapes
import edu.uconn.cpubuilder.board.footprintFits
import edu.uconn.cpubuilder.board.validate
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.core.components.Catalog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class BoardStateHolder(initial: BoardState = BoardState()) {
    private val mutableState = MutableStateFlow(initial)
    val state: StateFlow<BoardState> = mutableState

    private data class Snapshot(val placements: Map<String, Placement>, val wires: List<Wire>, val tableSaved: List<String>?)

    private val undoStack = ArrayDeque<Snapshot>()
    private val redoStack = ArrayDeque<Snapshot>()

    private fun BoardState.snapshot() = Snapshot(placements, wires, tableSaved)

    private fun BoardState.withHistoryFlags() = copy(canUndo = undoStack.isNotEmpty(), canRedo = redoStack.isNotEmpty())

    private fun commit(next: BoardState) {
        undoStack.addLast(mutableState.value.snapshot())
        redoStack.clear()
        mutableState.value = next.withHistoryFlags()
    }

    private fun restore(snapshot: Snapshot) {
        val current = mutableState.value
        val selection = when (val selected = current.selection) {
            is Selection.Block -> selected.takeIf { it.id in snapshot.placements }
            is Selection.Connection -> selected.takeIf { it.wire in snapshot.wires }
            null -> null
        }
        mutableState.value = current.copy(
            placements = snapshot.placements,
            wires = snapshot.wires,
            tableSaved = snapshot.tableSaved,
            selection = selection,
            notice = null,
        ).withHistoryFlags()
    }

    private fun newId(type: String): String {
        val prefix = type.replaceFirstChar { it.lowercase() }
        val number = generateSequence(1) { it + 1 }.first { "$prefix$it" !in mutableState.value.placements }
        return "$prefix$number"
    }

    fun send(event: BoardEvent) {
        val current = mutableState.value
        when (event) {
            is BoardEvent.PlaceComponent -> {
                val component = Catalog.create(event.part) ?: return
                if (current.remaining(event.part)?.let { it <= 0 } == true) return
                if (!footprintFits(current.placements.values, component, event.origin)) return
                val id = newId(component.type)
                commit(
                    current.copy(
                        placements = current.placements + (id to Placement(id, component, event.origin, event.part)),
                        selection = Selection.Block(id),
                        notice = null,
                    ),
                )
            }

            is BoardEvent.MoveComponent -> {
                val placement = current.placements[event.id] ?: return
                if (!placement.canMove || placement.origin == event.origin) return
                if (!footprintFits(current.placements.values, placement.component, event.origin, ignoreId = event.id)) return
                commit(
                    current.copy(
                        placements = current.placements + (event.id to placement.copy(origin = event.origin)),
                        notice = null,
                    ),
                )
            }

            is BoardEvent.ToggleLock -> {
                val placement = current.placements[event.id]?.takeIf { it.locked } ?: return
                commit(
                    current.copy(
                        placements = current.placements + (event.id to placement.copy(lockOpen = !placement.lockOpen)),
                        notice = null,
                    ),
                )
            }

            is BoardEvent.RemoveComponent -> {
                val placement = current.placements[event.id] ?: return
                if (placement.locked) return
                val removedWires = current.wires.filter { it.from.component == event.id || it.to.component == event.id }
                val selection = when (val selected = current.selection) {
                    is Selection.Block -> selected.takeIf { it.id != event.id }
                    is Selection.Connection -> selected.takeIf { it.wire !in removedWires }
                    null -> null
                }
                commit(
                    current.copy(
                        placements = current.placements - event.id,
                        wires = current.wires - removedWires.toSet(),
                        selection = selection,
                        notice = "${Shapes.of(placement.component).name} removed",
                    ),
                )
            }

            is BoardEvent.ConnectPorts -> {
                val wire = Wire(event.from, event.to)
                if (wire in current.wires) return
                val circuit = current.toCircuit()
                val output = circuit.outputPort(event.from) ?: return
                val input = circuit.inputPort(event.to) ?: return
                if (output.width != input.width) return
                commit(
                    current.copy(
                        wires = current.wires.filter { it.to != event.to } + wire,
                        notice = null,
                    ),
                )
            }

            is BoardEvent.ReplaceComponent -> {
                val placement = current.placements[event.id] ?: return
                val old = placement.component
                val new = event.component
                if (new.type != old.type || new.inputs != old.inputs || new.outputs != old.outputs) return
                if (new == old && event.tableSaved == current.tableSaved) return
                commit(
                    current.copy(
                        placements = current.placements + (event.id to placement.copy(component = new)),
                        tableSaved = event.tableSaved,
                        notice = null,
                    ),
                )
            }

            is BoardEvent.RemoveWire -> {
                if (event.wire !in current.wires) return
                val selection = current.selection.takeIf { it != Selection.Connection(event.wire) }
                commit(current.copy(wires = current.wires - event.wire, selection = selection, notice = "Wire removed"))
            }

            is BoardEvent.Select -> mutableState.value = current.copy(selection = event.selection)

            BoardEvent.Clear -> {
                val kept = current.placements.filterValues { it.locked }
                if (kept.size == current.placements.size && current.wires.isEmpty()) return
                commit(current.copy(placements = kept, wires = emptyList(), selection = null, notice = "Board cleared"))
            }

            BoardEvent.ResetLevel -> {
                if (current.atBaseline) return
                commit(
                    current.copy(
                        placements = current.baselinePlacements,
                        wires = current.baselineWires,
                        tableSaved = current.baselineTableSaved,
                        selection = null,
                        notice = "Level reset",
                    ),
                )
            }

            is BoardEvent.Load -> {
                if (!validate(event.layout)) return
                commit(
                    current.copy(
                        placements = event.layout.placements.associateBy { it.id },
                        wires = event.layout.wires,
                        selection = null,
                        notice = "Board replaced",
                    ),
                )
            }

            is BoardEvent.Open -> {
                if (!validate(event.layout)) return
                undoStack.clear()
                redoStack.clear()
                mutableState.value = current.copy(
                    placements = event.layout.placements.associateBy { it.id },
                    wires = event.layout.wires,
                    selection = null,
                    notice = null,
                    palette = event.palette,
                    baselinePlacements = event.baseline.placements.associateBy { it.id },
                    baselineWires = event.baseline.wires,
                    tableSaved = event.tableSaved,
                    baselineTableSaved = event.baselineTableSaved,
                ).withHistoryFlags()
            }

            BoardEvent.DismissNotice -> mutableState.value = current.copy(notice = null)

            BoardEvent.Undo -> {
                val snapshot = undoStack.removeLastOrNull() ?: return
                redoStack.addLast(current.snapshot())
                restore(snapshot)
            }

            BoardEvent.Redo -> {
                val snapshot = redoStack.removeLastOrNull() ?: return
                undoStack.addLast(current.snapshot())
                restore(snapshot)
            }
        }
    }
}
