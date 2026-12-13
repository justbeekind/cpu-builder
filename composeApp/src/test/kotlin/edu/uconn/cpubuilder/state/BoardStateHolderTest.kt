package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.board.BoardLayout
import edu.uconn.cpubuilder.board.Placement
import edu.uconn.cpubuilder.board.lectureDatapathLayout
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.components.Alu
import edu.uconn.cpubuilder.core.components.Constant
import edu.uconn.cpubuilder.core.components.Mux
import edu.uconn.cpubuilder.core.components.RegisterFile
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.core.components.singleCycleDatapath
import edu.uconn.cpubuilder.board.Cell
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
        assertRejected { place("Mux", 3) }
        assertRejected { place("Mux", 1, 3) }
        place("Mux", 4)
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
        assertEquals("AND removed", state.notice)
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
    fun everyKindOfBoardEditDismissesTheNotice() {
        val edits = listOf<(BoardStateHolder) -> Unit>(
            { it.send(BoardEvent.PlaceComponent("Adder", Cell(40, 0))) },
            { it.send(BoardEvent.MoveComponent("pc1", Cell(10, 20))) },
            { it.send(BoardEvent.ConnectPorts(PortRef("pc1", "Out"), PortRef("adder1", "A"))) },
        )
        for (edit in edits) {
            val board = BoardStateHolder()
            board.send(BoardEvent.PlaceComponent("Mux", Cell(0, 0)))
            board.send(BoardEvent.PlaceComponent("Pc", Cell(10, 0)))
            board.send(BoardEvent.PlaceComponent("Adder", Cell(20, 0)))
            board.send(BoardEvent.RemoveComponent("mux1"))
            assertEquals("Mux removed", board.state.value.notice)
            edit(board)
            assertNull(board.state.value.notice, "an accepted edit clears the notice")
        }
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

    private val pairLayout = BoardLayout(
        listOf(
            Placement("alu1", Alu(), Cell(0, 0)),
            Placement("registerFile1", RegisterFile(), Cell(20, 0)),
        ),
        listOf(Wire(ref("registerFile1.Read data 1"), ref("alu1.A"))),
    )

    @Test
    fun loadReplacesTheBoardAsOneUndoableStep() {
        place("Mux", 0)
        val before = state
        holder.send(BoardEvent.Load(pairLayout))
        assertEquals(setOf("alu1", "registerFile1"), state.placements.keys)
        assertEquals(pairLayout.wires, state.wires)
        assertNull(state.selection)
        holder.send(BoardEvent.Undo)
        assertEquals(before.placements, state.placements)
        assertEquals(before.wires, state.wires)
    }

    @Test
    fun loadIsRejectedWithADuplicateId() {
        place("Mux", 0)
        assertRejected {
            holder.send(
                BoardEvent.Load(BoardLayout(listOf(Placement("a", Mux(), Cell(0, 0)), Placement("a", Mux(), Cell(20, 0))), emptyList())),
            )
        }
    }

    @Test
    fun loadIsRejectedWhenBlocksOverlapOrCrowd() {
        place("Mux", 0)
        for (second in listOf(Cell(0, 0), Cell(3, 0))) {
            assertRejected {
                val placements = listOf(Placement("a", Mux(), Cell(0, 0)), Placement("b", Mux(), second))
                holder.send(BoardEvent.Load(BoardLayout(placements, emptyList())))
            }
        }
    }

    @Test
    fun loadIsRejectedWithAWidthMismatchedWire() {
        place("Mux", 0)
        val placements = listOf(Placement("c", Constant(4), Cell(0, 0)), Placement("m", Mux(), Cell(20, 0)))
        assertRejected {
            holder.send(BoardEvent.Load(BoardLayout(placements, listOf(Wire(ref("c.Out"), ref("m.Select"))))))
        }
    }

    @Test
    fun loadIsRejectedWithAnUnknownPortOrTwoDrivers() {
        val placements = listOf(
            Placement("c", Constant(4), Cell(0, 0)),
            Placement("d", Constant(5), Cell(10, 0)),
            Placement("m", Mux(), Cell(20, 0)),
        )
        assertRejected {
            holder.send(BoardEvent.Load(BoardLayout(placements, listOf(Wire(ref("c.Out"), ref("m.Nope"))))))
        }
        assertRejected {
            holder.send(
                BoardEvent.Load(BoardLayout(placements, listOf(Wire(ref("c.Out"), ref("m.0")), Wire(ref("d.Out"), ref("m.0"))))),
            )
        }
    }

    @Test
    fun generatedIdsSkipIdsAlreadyOnTheBoard() {
        holder.send(BoardEvent.Load(BoardLayout(listOf(Placement("mux1", Mux(), Cell(0, 0))), emptyList())))
        place("Mux", 20)
        assertEquals(setOf("mux1", "mux2"), state.placements.keys)
    }

    @Test
    fun loadAcceptsACombinationalLoop() {
        val placements = listOf(Placement("m", Mux(), Cell(0, 0)))
        holder.send(BoardEvent.Load(BoardLayout(placements, listOf(Wire(ref("m.Out"), ref("m.0"))))))
        assertEquals(setOf("m"), state.placements.keys)
    }

    @Test
    fun lectureLayoutLoadsWithItsOwnIdsAndLaterIdsSkipThem() {
        holder.send(BoardEvent.Load(lectureDatapathLayout()))
        assertEquals(15, state.placements.size)
        assertEquals(33, state.wires.size)
        assertTrue("pc" in state.placements && "alu" in state.placements && "registers" in state.placements)
        assertEquals(emptyList(), state.toCircuit().check())
        place("Mux", 100)
        assertEquals("mux1", (state.selection as Selection.Block).id)
        place("Mux", 120)
        assertEquals("mux2", (state.selection as Selection.Block).id)
    }
}
