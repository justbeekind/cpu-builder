package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.core.asm.AssemblyResult
import edu.uconn.cpubuilder.core.asm.assemble
import edu.uconn.cpubuilder.core.circuit.CircuitError
import edu.uconn.cpubuilder.core.cpu.ReferenceCpu
import edu.uconn.cpubuilder.core.machine.MachineView
import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.board.extendedDatapathLayout
import edu.uconn.cpubuilder.board.forwardingDatapathLayout
import edu.uconn.cpubuilder.board.lectureDatapathLayout
import edu.uconn.cpubuilder.board.pipelinedDatapathLayout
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

    private fun loadLecture() = board.send(BoardEvent.Load(lectureDatapathLayout()))

    private fun step(times: Int = 1) = repeat(times) { run.send(RunEvent.Step) }

    @Test
    fun `sandbox program matches the reference cpu at every step`() {
        loadLecture()
        assertEquals(0, state.cycle)
        for (i in reference.indices) {
            assertEquals(reference[i], state.machine.toCpuState(), "cycle $i")
            assertEquals(i, state.cycle)
            if (i < reference.lastIndex) step()
        }
        val end = state.machine.toCpuState()!!
        assertEquals(45, end.registers[9])
        assertEquals(45, end.memory.loadWord(0))
    }

    @Test
    fun `a single-cycle board has no stages and a pipeline has one view per cycle so far`() {
        loadLecture()
        step(3)
        assertTrue(state.stages.isEmpty())

        board.send(BoardEvent.Load(pipelinedDatapathLayout()))
        assertEquals(1, state.stages.size)
        step(4)
        assertEquals(5, state.stages.size)
        assertEquals(listOf(16, 12, 8, 4, 0), state.stages.last().slots.map { it?.address })
        run.send(RunEvent.StepBack)
        assertEquals(4, state.stages.size)
    }

    @Test
    fun `the sandbox program runs on every board and only the plain pipeline never finishes`() {
        for (layout in listOf(lectureDatapathLayout(), extendedDatapathLayout(), forwardingDatapathLayout())) {
            board.send(BoardEvent.Load(layout))
            run.send(RunEvent.GoTo(400))
            assertTrue(state.halted, "${layout.placements.size} blocks")
            assertTrue(state.wiringErrors.isEmpty())
            assertEquals(reference.last().registers, state.machine.registers)
            assertEquals(reference.last().memory, state.machine.memory)
        }

        // Without hazard logic the wrong-path branch behind the exit branch sends the PC back to the loop.
        board.send(BoardEvent.Load(pipelinedDatapathLayout()))
        run.send(RunEvent.GoTo(400))
        assertTrue(state.wiringErrors.isEmpty())
        assertNotNull(state.machine.pc)
        assertFalse(state.halted)
    }

    @Test
    fun `step back then step returns identical values`() {
        loadLecture()
        step(5)
        val before = state
        run.send(RunEvent.StepBack)
        assertEquals(4, state.cycle)
        assertEquals(reference[4], state.machine.toCpuState())
        assertEquals(reference[3], state.previousMachine?.toCpuState())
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
        assertEquals(reference[0], state.machine.toCpuState())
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
        assertEquals(2, state.machine.registers!![1])
    }

    @Test
    fun `empty board has no values and no machine`() {
        assertTrue(state.values.isEmpty())
        assertEquals(MachineView(null, null, null), state.machine)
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
        assertEquals(MachineView(null, null, null), state.machine)
        step(3)
        assertEquals(0, state.cycle)
    }

    @Test
    fun `values are the settled outputs of the current cycle`() {
        loadLecture()
        assertNotNull(state.values[PortRef("pc", "Out")])
        assertEquals(0, state.values[PortRef("pc", "Out")])
    }

    @Test
    fun `stepping stops at the halt`() {
        loadLecture()
        step(reference.lastIndex)
        assertTrue(state.halted)
        val atHalt = state
        step(3)
        assertEquals(atHalt, state)
        assertEquals(reference.lastIndex, state.cycle)
        assertEquals(45, state.machine.registers!![9])
    }

    @Test
    fun `not halted before the end`() {
        loadLecture()
        step(reference.lastIndex - 1)
        assertFalse(state.halted)
    }

    @Test
    fun `a failing initial source reports its errors`() {
        val failing = RunStateHolder(board.state, CoroutineScope(Dispatchers.Unconfined), "add x1, x2, x32")
        assertEquals(1, failing.state.value.assemblyErrors.single().line)
        assertNull(failing.state.value.program)
    }

    @Test
    fun `a comment only edit keeps the cycle and a real edit resets`() {
        loadLecture()
        step(3)
        run.send(RunEvent.EditProgram(SANDBOX_PROGRAM + "\n# one more comment"))
        assertEquals(3, state.cycle)
        assertEquals(SANDBOX_PROGRAM + "\n# one more comment", state.source)
        run.send(RunEvent.EditProgram(SANDBOX_PROGRAM.replace("add  s0, s0, t0", "sub  s0, s0, t0")))
        assertEquals(0, state.cycle)
    }

    @Test
    fun `load program bumps the program version and edit program does not`() {
        assertEquals(0, state.programVersion)
        run.send(RunEvent.EditProgram("add x1, x2, x3"))
        assertEquals(0, state.programVersion)
        run.send(RunEvent.LoadProgram("add x1, x2, x4"))
        assertEquals(1, state.programVersion)
        assertEquals("add x1, x2, x4", state.source)
    }

    @Test
    fun `a fetch circuit has a pc but no registers`() {
        board.send(BoardEvent.PlaceComponent("Pc", Cell(0, 0)))
        board.send(BoardEvent.PlaceComponent("InstructionMemory", Cell(30, 0)))
        board.send(BoardEvent.PlaceComponent("Adder", Cell(0, 30)))
        board.send(BoardEvent.PlaceComponent("Constant", Cell(30, 30)))
        board.send(BoardEvent.ConnectPorts(PortRef("pc1", "Out"), PortRef("instructionMemory1", "Read address")))
        board.send(BoardEvent.ConnectPorts(PortRef("pc1", "Out"), PortRef("adder1", "A")))
        board.send(BoardEvent.ConnectPorts(PortRef("constant1", "Out"), PortRef("adder1", "B")))
        board.send(BoardEvent.ConnectPorts(PortRef("adder1", "Sum"), PortRef("pc1", "In")))
        assertTrue(state.wiringErrors.isEmpty())
        step()
        assertEquals(4, state.machine.pc)
        assertNull(state.machine.registers)
        assertNull(state.machine.toCpuState())
    }

    @Test
    fun `reset program keeps the replaced text until the player edits, undoes or dismisses`() {
        val starter = "add x1, x1, x1"
        run.send(RunEvent.LoadProgram("sub x1, x1, x1"))
        run.send(RunEvent.ResetProgram(starter))
        assertEquals(starter, state.source)
        assertEquals("sub x1, x1, x1", state.programReset)
        assertEquals(1, state.programVersion - 1, "the editor is told the text changed from outside")
        run.send(RunEvent.UndoProgramReset)
        assertEquals("sub x1, x1, x1", state.source)
        assertNull(state.programReset)

        run.send(RunEvent.ResetProgram(starter))
        run.send(RunEvent.EditProgram("or x1, x1, x1"))
        assertNull(state.programReset, "the next edit ends the offer")
        run.send(RunEvent.UndoProgramReset)
        assertEquals("or x1, x1, x1", state.source, "nothing to undo any more")

        run.send(RunEvent.ResetProgram(starter))
        run.send(RunEvent.DismissProgramReset)
        assertNull(state.programReset)
        assertEquals(starter, state.source)
        run.send(RunEvent.ResetProgram(starter))
        assertNull(state.programReset, "resetting an unchanged program raises nothing")
    }
}
