package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.core.asm.AssemblyResult
import edu.uconn.cpubuilder.core.asm.assemble
import edu.uconn.cpubuilder.core.circuit.CircuitError
import edu.uconn.cpubuilder.core.cpu.ReferenceCpu
import edu.uconn.cpubuilder.ui.board.Cell
import edu.uconn.cpubuilder.ui.board.lectureDatapathEvents
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import edu.uconn.cpubuilder.core.circuit.PortRef

class RunStateHolderTest {
    private val board = BoardStateHolder()
    private val run = RunStateHolder(board.state, CoroutineScope(Dispatchers.Unconfined))
    private val state get() = run.state.value

    private val program = (assemble(SANDBOX_PROGRAM) as AssemblyResult.Success).program
    private val reference = ReferenceCpu.run(program, SANDBOX_START).states

    private fun loadLecture() = board.send(BoardEvent.Load(lectureDatapathEvents()))

    private fun step(times: Int = 1) = repeat(times) { run.send(RunEvent.Step) }

    @Test
    fun `sandbox program matches the reference cpu at every step`() {
        loadLecture()
        assertEquals(0, state.cycle)
        for (i in reference.indices) {
            assertEquals(reference[i], state.machine, "cycle $i")
            assertEquals(i, state.cycle)
            if (i < reference.lastIndex) step()
        }
        val end = state.machine!!
        assertEquals(45, end.registers[9])
        assertEquals(45, end.memory.loadWord(0))
    }

    @Test
    fun `step back then step returns identical values`() {
        loadLecture()
        step(5)
        val before = state
        run.send(RunEvent.StepBack)
        assertEquals(4, state.cycle)
        assertEquals(reference[4], state.machine)
        assertEquals(reference[3], state.previousMachine)
        step()
        assertEquals(before, state)
    }

    @Test
    fun `step back stops at cycle zero and reset returns there`() {
        loadLecture()
        run.send(RunEvent.StepBack)
        assertEquals(0, state.cycle)
        assertFalse(state.canStepBack)
        assertNull(state.previousMachine)
        step(4)
        assertTrue(state.canStepBack)
        assertTrue(state.values.isNotEmpty())
        run.send(RunEvent.Reset)
        assertEquals(0, state.cycle)
        assertEquals(reference[0], state.machine)
    }

    @Test
    fun `changing the circuit resets to cycle zero`() {
        loadLecture()
        step(3)
        board.send(BoardEvent.RemoveWire(board.state.value.wires.first()))
        assertEquals(0, state.cycle)
    }

    @Test
    fun `moving a block or selecting does not reset`() {
        loadLecture()
        step(3)
        val id = board.state.value.placements.keys.first()
        board.send(BoardEvent.Select(Selection.Block(id)))
        val origin = board.state.value.placements.getValue(id).origin
        board.send(BoardEvent.MoveComponent(id, Cell(origin.x, origin.y + 30)))
        assertEquals(origin.y + 30, board.state.value.placements.getValue(id).origin.y)
        assertEquals(3, state.cycle)
    }

    @Test
    fun `a program with an error keeps the old program and reports the line`() {
        loadLecture()
        step(2)
        run.send(RunEvent.EditProgram("add x1, x2, x3\nadd x1, x2, x32"))
        assertEquals(2, state.assemblyErrors.single().line)
        assertEquals(program, state.program)
        assertEquals(2, state.cycle)
        assertEquals("add x1, x2, x3\nadd x1, x2, x32", state.source)
    }

    @Test
    fun `a good edit loads the new program from cycle zero`() {
        loadLecture()
        step(2)
        run.send(RunEvent.EditProgram("add x1, x5, x5"))
        assertTrue(state.assemblyErrors.isEmpty())
        assertEquals(0, state.cycle)
        assertEquals(1, state.program!!.words.size)
        step()
        assertEquals(2, state.machine!!.registers[1])
    }

    @Test
    fun `empty board has no values and no machine`() {
        assertTrue(state.values.isEmpty())
        assertNull(state.machine)
        assertTrue(state.wiringErrors.isEmpty())
    }

    @Test
    fun `combinational loop surfaces as a wiring error and step does nothing`() {
        board.send(BoardEvent.PlaceComponent("Adder", Cell(0, 0)))
        board.send(BoardEvent.PlaceComponent("Adder", Cell(30, 0)))
        board.send(BoardEvent.ConnectPorts(PortRef("adder1", "Sum"), PortRef("adder2", "A")))
        board.send(BoardEvent.ConnectPorts(PortRef("adder2", "Sum"), PortRef("adder1", "A")))
        assertTrue(state.wiringErrors.single() is CircuitError.CombinationalLoop)
        assertTrue(state.values.isEmpty())
        assertNull(state.machine)
        step(3)
        assertEquals(0, state.cycle)
    }

    @Test
    fun `values are the settled outputs of the current cycle`() {
        loadLecture()
        assertNotNull(state.values[PortRef("pc1", "Out")])
        assertEquals(0, state.values[PortRef("pc1", "Out")])
    }
}
