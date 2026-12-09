package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.asm.AssemblyResult
import edu.uconn.cpubuilder.core.asm.assemble
import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.circuit.Simulator
import edu.uconn.cpubuilder.core.cpu.CpuState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MachineTest {
    private val program = (assemble("add x1, x2, x3") as AssemblyResult.Success).program

    @Test
    fun `round trip on the single cycle datapath`() {
        val circuit = singleCycleDatapath()
        val simulator = Simulator(circuit)
        val initial = CpuState.initial(pc = 8, registers = mapOf(5 to 1, 18 to 10))
        val state = simulator.stateFor(program, initial)
        assertEquals(initial, architecturalState(circuit, state))
    }

    @Test
    fun `default initial state starts at the program base address`() {
        val circuit = singleCycleDatapath()
        val state = Simulator(circuit).stateFor(program)
        assertEquals(CpuState.initial(pc = program.baseAddress), architecturalState(circuit, state))
    }

    @Test
    fun `instruction memory holds the program`() {
        val circuit = singleCycleDatapath()
        val state = Simulator(circuit).stateFor(program)
        val memory = state[SingleCycle.INSTRUCTION_MEMORY] as MemoryState
        assertEquals(program.words.single().word, memory.memory.loadWord(0))
    }

    @Test
    fun `null without a register file`() {
        val circuit = Circuit(mapOf("pc" to Pc(), "mem" to DataMemory()))
        assertNull(architecturalState(circuit, Simulator(circuit).initialState))
    }

    @Test
    fun `null with two pcs`() {
        val full = singleCycleDatapath()
        val circuit = full.copy(components = full.components + ("pc2" to Pc()))
        assertNull(architecturalState(circuit, circuit.let { Simulator(it) }.initialState))
    }

    @Test
    fun `null when the pc is undefined`() {
        val circuit = singleCycleDatapath()
        val state = Simulator(circuit).initialState.with(SingleCycle.PC, WordState(null))
        assertNull(architecturalState(circuit, state))
    }

    @Test
    fun `stateFor on a circuit without those blocks is the initial state`() {
        val circuit = Circuit(mapOf("alu" to Alu()))
        val simulator = Simulator(circuit)
        assertEquals(simulator.initialState, simulator.stateFor(program))
    }
}
