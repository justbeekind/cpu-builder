package edu.uconn.cpubuilder.core.machine

import edu.uconn.cpubuilder.core.asm.AssemblyResult
import edu.uconn.cpubuilder.core.asm.assemble
import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.circuit.Simulator
import edu.uconn.cpubuilder.core.components.Alu
import edu.uconn.cpubuilder.core.components.DataMemory
import edu.uconn.cpubuilder.core.components.MemoryState
import edu.uconn.cpubuilder.core.components.Pc
import edu.uconn.cpubuilder.core.components.RegisterFile
import edu.uconn.cpubuilder.core.components.SingleCycle
import edu.uconn.cpubuilder.core.components.WordState
import edu.uconn.cpubuilder.core.components.singleCycleDatapath
import edu.uconn.cpubuilder.core.cpu.CpuState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class MachineTest {
    private val program = (assemble("add x1, x2, x3") as AssemblyResult.Success).program

    private fun view(circuit: Circuit) = machineView(circuit, Simulator(circuit).initialState)

    @Test
    fun `round trip on the single cycle datapath`() {
        val circuit = singleCycleDatapath()
        val simulator = Simulator(circuit)
        val initial = CpuState.initial(pc = 8, registers = mapOf(5 to 1, 18 to 10))
        val state = simulator.stateFor(program, initial)
        assertEquals(initial, machineView(circuit, state).toCpuState())
    }

    @Test
    fun `default initial state starts at the program base address`() {
        val circuit = singleCycleDatapath()
        val state = Simulator(circuit).stateFor(program)
        assertEquals(CpuState.initial(pc = program.baseAddress), machineView(circuit, state).toCpuState())
    }

    @Test
    fun `instruction memory holds the program`() {
        val circuit = singleCycleDatapath()
        val state = Simulator(circuit).stateFor(program)
        val memory = state[SingleCycle.INSTRUCTION_MEMORY] as MemoryState
        assertEquals(program.words.single().word, memory.memory.loadWord(0))
    }

    @Test
    fun `no register file gives no registers and no cpu state`() {
        val machine = view(Circuit(mapOf("pc" to Pc(), "mem" to DataMemory())))
        assertEquals(0, machine.pc)
        assertNull(machine.registers)
        assertNotNull(machine.memory)
        assertNull(machine.toCpuState())
    }

    @Test
    fun `pc and register file without data memory`() {
        val machine = view(Circuit(mapOf("pc" to Pc(), "regs" to RegisterFile())))
        assertEquals(0, machine.pc)
        assertEquals(32, machine.registers!!.size)
        assertNull(machine.memory)
        assertNull(machine.toCpuState())
    }

    @Test
    fun `two pcs leave pc null but keep the registers`() {
        val full = singleCycleDatapath()
        val machine = view(full.copy(components = full.components + ("pc2" to Pc())))
        assertNull(machine.pc)
        assertNotNull(machine.registers)
        assertNotNull(machine.memory)
    }

    @Test
    fun `undefined pc gives no cpu state but keeps the registers`() {
        val circuit = singleCycleDatapath()
        val state = Simulator(circuit).initialState.with(SingleCycle.PC, WordState(null))
        val machine = machineView(circuit, state)
        assertNull(machine.pc)
        assertNotNull(machine.registers)
        assertNull(machine.toCpuState())
    }

    @Test
    fun `stateFor on a circuit without those blocks is the initial state`() {
        val circuit = Circuit(mapOf("alu" to Alu()))
        val simulator = Simulator(circuit)
        assertEquals(simulator.initialState, simulator.stateFor(program))
    }
}
