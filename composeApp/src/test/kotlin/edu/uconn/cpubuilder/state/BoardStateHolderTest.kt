package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.core.components.singleCycleDatapath
import edu.uconn.cpubuilder.ui.board.Cell
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BoardStateHolderTest {
    private val holder = BoardStateHolder()
    private val state get() = holder.state.value

    private fun place(type: String, x: Int, y: Int = 0) = holder.send(BoardEvent.PlaceComponent(type, Cell(x, y)))

    private fun connect(from: String, to: String) =
        holder.send(BoardEvent.ConnectPorts(ref(from), ref(to)))

    private fun ref(text: String) = PortRef(text.substringBefore('.'), text.substringAfter('.'))

    private fun assertRejected(action: () -> Unit) {
        val before = state
        action()
        assertEquals(before, state)
    }

    @Test
    fun placeSelectsAndAssignsIds() {
        place("Mux", 0)
        place("Mux", 10)
        assertEquals(listOf("mux1", "mux2"), state.placements.keys.toList())
        assertEquals(Selection.Block("mux2"), state.selection)
        place("RegisterFile", 30)
        assertTrue("registerFile1" in state.placements)
    }

    @Test
    fun idsReuseSmallestFreeNumber() {
        place("Mux", 0)
        place("Mux", 10)
        holder.send(BoardEvent.RemoveComponent("mux1"))
        place("Mux", 20)
        assertEquals(setOf("mux1", "mux2"), state.placements.keys)
    }

    @Test
    fun placeRejectsUnknownTypeAndBadFootprint() {
        place("Mux", 0)
        assertRejected { place("Nope", 20) }
        assertRejected { place("Mux", 2) }
        assertRejected { place("Mux", 1, 3) }
        place("Mux", 3)
        assertEquals(2, state.placements.size)
    }

    @Test
    fun negativeOriginsAreAllowed() {
        place("Mux", -10, -10)
        assertEquals(Cell(-10, -10), state.placements.getValue("mux1").origin)
    }

    @Test
    fun moveRules() {
        place("Mux", 0)
        place("Mux", 10)
        assertRejected { holder.send(BoardEvent.MoveComponent("nope", Cell(5, 5))) }
        assertRejected { holder.send(BoardEvent.MoveComponent("mux1", Cell(0, 0))) }
        assertRejected { holder.send(BoardEvent.MoveComponent("mux1", Cell(9, 0))) }
        holder.send(BoardEvent.MoveComponent("mux1", Cell(1, 0)))
        assertEquals(Cell(1, 0), state.placements.getValue("mux1").origin)
        assertEquals(listOf("mux1", "mux2"), state.placements.keys.toList())
    }

    @Test
    fun removeTakesWiresAndSetsNotice() {
        place("Pc", 0)
        place("Alu", 10)
        connect("pc1.Out", "alu1.A")
        holder.send(BoardEvent.Select(Selection.Connection(Wire(ref("pc1.Out"), ref("alu1.A")))))
        holder.send(BoardEvent.RemoveComponent("pc1"))
        assertEquals(setOf("alu1"), state.placements.keys)
        assertTrue(state.wires.isEmpty())
        assertNull(state.selection)
        assertEquals("PC removed", state.notice)
        assertRejected { holder.send(BoardEvent.RemoveComponent("pc1")) }
    }

    @Test
    fun removeKeepsUnrelatedSelectionAndUsesTypeForEmptyLabel() {
        place("AndGate", 0)
        place("Mux", 10)
        holder.send(BoardEvent.RemoveComponent("andGate1"))
        assertEquals("AndGate removed", state.notice)
        assertEquals(Selection.Block("mux1"), state.selection)
    }

    @Test
    fun connectReplacesExistingWireIntoInput() {
        place("Pc", 0)
        place("Adder", 10)
        place("Constant", 30)
        connect("pc1.Out", "adder1.A")
        connect("constant1.Out", "adder1.A")
        assertEquals(listOf(Wire(ref("constant1.Out"), ref("adder1.A"))), state.wires)
    }

    @Test
    fun connectRejections() {
        place("Pc", 0)
        place("Adder", 10)
        place("InstructionMemory", 30)
        connect("pc1.Out", "adder1.A")
        assertRejected { connect("pc1.Out", "adder1.A") }
        assertRejected { connect("instructionMemory1.Instruction[19-15]", "adder1.A") }
        assertRejected { connect("pc1.Out", "pc1.Out") }
        assertRejected { connect("adder1.A", "adder1.B") }
        assertRejected { connect("pc1.In", "adder1.B") }
        assertRejected { connect("pc1.Out", "ghost.A") }
        assertRejected { connect("pc1.Out", "adder1.Nope") }
    }

    @Test
    fun removeWire() {
        place("Pc", 0)
        place("Adder", 10)
        connect("pc1.Out", "adder1.A")
        val wire = state.wires.single()
        holder.send(BoardEvent.Select(Selection.Connection(wire)))
        holder.send(BoardEvent.RemoveWire(wire))
        assertTrue(state.wires.isEmpty())
        assertNull(state.selection)
        assertEquals("Wire removed", state.notice)
        assertRejected { holder.send(BoardEvent.RemoveWire(wire)) }
    }

    @Test
    fun selectAndDismissDoNotTouchHistory() {
        assertFalse(state.canUndo)
        holder.send(BoardEvent.Select(Selection.Block("x")))
        holder.send(BoardEvent.DismissNotice)
        assertFalse(state.canUndo)
        place("Mux", 0)
        holder.send(BoardEvent.Undo)
        holder.send(BoardEvent.Select(null))
        assertTrue(state.canRedo)
    }

    @Test
    fun noticeClearsOnAcceptedEdits() {
        place("Mux", 0)
        holder.send(BoardEvent.RemoveComponent("mux1"))
        assertEquals("Mux removed", state.notice)
        place("Mux", 0)
        assertNull(state.notice)
        holder.send(BoardEvent.RemoveComponent("mux1"))
        holder.send(BoardEvent.DismissNotice)
        assertNull(state.notice)
    }

    @Test
    fun undoRedoPlaceAndMove() {
        place("Mux", 0)
        assertTrue(state.canUndo)
        assertFalse(state.canRedo)
        holder.send(BoardEvent.MoveComponent("mux1", Cell(5, 5)))
        holder.send(BoardEvent.Undo)
        assertEquals(Cell(0, 0), state.placements.getValue("mux1").origin)
        holder.send(BoardEvent.Undo)
        assertTrue(state.placements.isEmpty())
        assertNull(state.selection)
        assertFalse(state.canUndo)
        assertTrue(state.canRedo)
        holder.send(BoardEvent.Redo)
        holder.send(BoardEvent.Redo)
        assertEquals(Cell(5, 5), state.placements.getValue("mux1").origin)
        assertFalse(state.canRedo)
    }

    @Test
    fun undoRemoveBringsBackBlockAndWires() {
        place("Pc", 0)
        place("Adder", 10)
        connect("pc1.Out", "adder1.A")
        val before = state.placements to state.wires
        holder.send(BoardEvent.RemoveComponent("pc1"))
        assertEquals("PC removed", state.notice)
        holder.send(BoardEvent.Undo)
        assertEquals(before, state.placements to state.wires)
        assertNull(state.notice)
        holder.send(BoardEvent.Redo)
        assertEquals(setOf("adder1"), state.placements.keys)
    }

    @Test
    fun undoConnect() {
        place("Pc", 0)
        place("Adder", 10)
        connect("pc1.Out", "adder1.A")
        holder.send(BoardEvent.Undo)
        assertTrue(state.wires.isEmpty())
        holder.send(BoardEvent.Redo)
        assertEquals(1, state.wires.size)
    }

    @Test
    fun newEditClearsRedoAndEmptyUndoRedoAreNoOps() {
        assertRejected { holder.send(BoardEvent.Undo) }
        assertRejected { holder.send(BoardEvent.Redo) }
        place("Mux", 0)
        holder.send(BoardEvent.Undo)
        assertTrue(state.canRedo)
        place("Mux", 0)
        assertFalse(state.canRedo)
    }

    @Test
    fun undoKeepsSelectionThatStillExists() {
        place("Mux", 0)
        place("Mux", 10)
        holder.send(BoardEvent.Select(Selection.Block("mux1")))
        holder.send(BoardEvent.Undo)
        assertEquals(Selection.Block("mux1"), state.selection)
    }

    @Test
    fun lectureDatapathBuildsThroughEvents() {
        val reference = singleCycleDatapath()
        val ids = HashMap<String, String>()
        reference.components.entries.forEachIndexed { i, (name, component) ->
            place(component.type, (i % 5) * 20, (i / 5) * 20)
            ids[name] = (state.selection as Selection.Block).id
        }
        for (wire in reference.wires) {
            holder.send(
                BoardEvent.ConnectPorts(
                    PortRef(ids.getValue(wire.from.component), wire.from.port),
                    PortRef(ids.getValue(wire.to.component), wire.to.port),
                ),
            )
        }
        val circuit = state.toCircuit()
        assertEquals(emptyList(), circuit.check())
        assertEquals(15, circuit.components.size)
        assertEquals(33, circuit.wires.size)
    }

    @Test
    fun clearRemovesEverythingAsOneUndoableStep() {
        place("Alu", 0)
        place("RegisterFile", 20)
        connect("registerFile1.Read data 1", "alu1.A")
        val before = state
        holder.send(BoardEvent.Clear)
        assertTrue(state.placements.isEmpty())
        assertTrue(state.wires.isEmpty())
        assertNull(state.selection)
        holder.send(BoardEvent.Undo)
        assertEquals(before.placements, state.placements)
        assertEquals(before.wires, state.wires)
    }

    @Test
    fun clearIsRejectedOnAnEmptyBoard() {
        assertRejected { holder.send(BoardEvent.Clear) }
        assertFalse(state.canUndo)
    }

    @Test
    fun loadReplacesTheBoardAsOneUndoableStep() {
        place("Mux", 0)
        val before = state
        holder.send(BoardEvent.Load(listOf(
            BoardEvent.PlaceComponent("Alu", Cell(0, 0)),
            BoardEvent.PlaceComponent("RegisterFile", Cell(20, 0)),
            BoardEvent.ConnectPorts(ref("registerFile1.Read data 1"), ref("alu1.A")),
        )))
        assertEquals(setOf("alu1", "registerFile1"), state.placements.keys)
        assertEquals(1, state.wires.size)
        assertNull(state.selection)
        holder.send(BoardEvent.Undo)
        assertEquals(before.placements, state.placements)
        assertEquals(before.wires, state.wires)
    }
}
