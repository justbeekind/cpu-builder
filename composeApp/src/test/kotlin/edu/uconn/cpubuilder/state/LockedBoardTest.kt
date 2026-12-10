package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.board.Placement
import edu.uconn.cpubuilder.board.extendedDatapathLayout
import edu.uconn.cpubuilder.board.validate
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.game.level.Level
import edu.uconn.cpubuilder.game.level.LevelLoader
import edu.uconn.cpubuilder.game.level.PlacedPart
import edu.uconn.cpubuilder.game.progress.SavedBoard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LockedBoardTest {
    private val levels = LevelLoader.loadAll()
    private val fetch = levels.first { it.id == "1-1-fetch" }
    private val holder = BoardStateHolder().also {
        it.send(BoardEvent.Open(fetch.toBoardLayout(), fetch.paletteCounts()))
    }
    private val state get() = holder.state.value

    private fun ref(text: String) = PortRef(text.substringBefore('.'), text.substringAfter('.'))

    private fun connect(from: String, to: String) = holder.send(BoardEvent.ConnectPorts(ref(from), ref(to)))

    private fun assertRejected(action: () -> Unit) {
        val before = state
        action()
        assertEquals(before, state)
    }

    @Test
    fun `opening a level loads its locked parts with no undo history`() {
        assertEquals(setOf("pc", "instructionMemory"), state.placements.keys)
        assertTrue(state.placements.values.all { it.locked })
        assertEquals(mapOf("Adder" to 1, "Constant" to 1), state.palette)
        assertFalse(state.canUndo)
        assertFalse(state.canRedo)
    }

    @Test
    fun `a locked block cannot be moved or removed`() {
        assertRejected { holder.send(BoardEvent.MoveComponent("pc", Cell(3, 25))) }
        assertRejected { holder.send(BoardEvent.RemoveComponent("pc")) }
    }

    @Test
    fun `wires of locked blocks can be added replaced and removed`() {
        connect("pc.Out", "instructionMemory.Read address")
        assertEquals(1, state.wires.size)
        holder.send(BoardEvent.Select(Selection.Block("pc")))
        holder.send(BoardEvent.RemoveWire(state.wires.single()))
        assertTrue(state.wires.isEmpty())
        holder.send(BoardEvent.PlaceComponent("Adder", Cell(30, 2)))
        connect("adder1.Sum", "pc.In")
        connect("pc.Out", "adder1.A")
        assertEquals(2, state.wires.size)
        holder.send(BoardEvent.PlaceComponent("Constant", Cell(30, 14)))
        connect("constant1.Out", "adder1.A")
        assertTrue(Wire(ref("constant1.Out"), ref("adder1.A")) in state.wires)
        assertFalse(Wire(ref("pc.Out"), ref("adder1.A")) in state.wires)
    }

    @Test
    fun `reset level returns to the starting board in one undoable step`() {
        holder.send(BoardEvent.PlaceComponent("Adder", Cell(30, 2)))
        connect("pc.Out", "adder1.A")
        holder.send(BoardEvent.ResetLevel)
        assertEquals(setOf("pc", "instructionMemory"), state.placements.keys)
        assertTrue(state.wires.isEmpty())
        assertTrue(state.atBaseline)
        assertRejected { holder.send(BoardEvent.ResetLevel) }
        holder.send(BoardEvent.Undo)
        assertEquals(setOf("pc", "instructionMemory", "adder1"), state.placements.keys)
        assertEquals(1, state.wires.size)
        assertEquals(mapOf("Adder" to 1, "Constant" to 1), state.palette)
    }

    @Test
    fun `reset level restores prewired wires the player deleted`() {
        val sum = levels.first { it.id == "3-4-sum-array" }
        val board = BoardStateHolder().also { it.send(BoardEvent.Open(sum.toBoardLayout(), sum.paletteCounts())) }
        val start = board.state.value
        assertEquals(42, start.wires.size)
        assertTrue(start.atBaseline)
        board.send(BoardEvent.RemoveWire(start.wires[0]))
        board.send(BoardEvent.RemoveWire(start.wires[1]))
        assertFalse(board.state.value.atBaseline)
        board.send(BoardEvent.ResetLevel)
        assertEquals(start.wires, board.state.value.wires)
        assertEquals(start.placements, board.state.value.placements)
        board.send(BoardEvent.Undo)
        assertEquals(40, board.state.value.wires.size)
    }

    @Test
    fun `clear in the sandbox still empties the board`() {
        val sandbox = BoardStateHolder()
        sandbox.send(BoardEvent.PlaceComponent("Adder", Cell(2, 2)))
        sandbox.send(BoardEvent.Clear)
        assertTrue(sandbox.state.value.placements.isEmpty())
    }

    @Test
    fun `the palette limits what can be placed`() {
        assertEquals(1, state.remaining("Adder"))
        assertEquals(0, state.remaining("Mux"))
        assertRejected { holder.send(BoardEvent.PlaceComponent("Mux", Cell(30, 2))) }
        holder.send(BoardEvent.PlaceComponent("Adder", Cell(30, 2)))
        assertEquals(0, state.remaining("Adder"))
        assertRejected { holder.send(BoardEvent.PlaceComponent("Adder", Cell(30, 14))) }
        holder.send(BoardEvent.RemoveComponent("adder1"))
        assertEquals(1, state.remaining("Adder"))
        holder.send(BoardEvent.PlaceComponent("Adder", Cell(30, 14)))
        assertEquals("Adder", state.placements.getValue("adder1").part)
    }

    @Test
    fun `the sandbox has no budget`() {
        assertNull(BoardState().remaining("Adder"))
    }

    @Test
    fun `every bundled level makes a valid board`() {
        for (level in levels) assertTrue(validate(level.toBoardLayout()), level.id)
        val sum = levels.first { it.id == "3-4-sum-array" }.toBoardLayout()
        assertEquals(18, sum.placements.size)
        assertTrue(sum.placements.all { it.locked })
    }

    private fun placeFetchSolution() {
        holder.send(BoardEvent.PlaceComponent("Adder", Cell(30, 2)))
        holder.send(BoardEvent.PlaceComponent("Constant", Cell(30, 14)))
        connect("pc.Out", "adder1.A")
    }

    @Test
    fun `a saved board round trips`() {
        placeFetchSolution()
        val saved = state.toSavedBoard()
        val layout = assertNotNull(saved.toBoardLayout(fetch))
        fun List<Placement>.key() = map { listOf(it.id, it.part, it.origin, it.locked) }
        assertEquals(state.placements.values.toList().key(), layout.placements.key())
        assertEquals(state.wires, layout.wires)
    }

    private fun savedWith(change: (List<PlacedPart>) -> List<PlacedPart>): SavedBoard {
        placeFetchSolution()
        val saved = state.toSavedBoard()
        return saved.copy(parts = change(saved.parts))
    }

    @Test
    fun `a stale saved board is rejected`() {
        assertNull(savedWith { it.filter { part -> part.id != "pc" } }.toBoardLayout(fetch))
        assertNull(savedWith { parts -> parts.map { if (it.id == "pc") it.copy(y = 25) else it } }.toBoardLayout(fetch))
        assertNull(savedWith { parts -> parts.map { if (it.id == "pc") it.copy(locked = false) else it } }.toBoardLayout(fetch))
        assertNull(savedWith { it + PlacedPart("adder2", "Adder", 30, 26) }.toBoardLayout(fetch))
        assertNull(savedWith { it + PlacedPart("mux1", "Mux", 30, 26) }.toBoardLayout(fetch))
        assertNull(savedWith { it + PlacedPart("x1", "Nope", 30, 26) }.toBoardLayout(fetch))
        assertNull(savedWith { it + PlacedPart("extra", "Adder", 30, 26, locked = true) }.toBoardLayout(fetch))
    }

    @Test
    fun `a saved board for another level is rejected`() {
        placeFetchSolution()
        val sum: Level = levels.first { it.id == "3-4-sum-array" }
        assertNull(state.toSavedBoard().toBoardLayout(sum))
    }
}

class PlacementPartTest {
    @Test
    fun `a placement knows the catalog part it was made from`() {
        for (part in edu.uconn.cpubuilder.core.components.Catalog.parts) {
            assertEquals(part.name, Placement("x", part.create(), Cell(0, 0)).part)
        }
        assertEquals("AluControlExtended", extendedDatapathLayout().placements.first { it.id == "aluControl" }.part)
    }
}
