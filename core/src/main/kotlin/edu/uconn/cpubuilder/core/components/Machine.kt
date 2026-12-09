package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.asm.Program
import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.circuit.CircuitState
import edu.uconn.cpubuilder.core.circuit.Simulator
import edu.uconn.cpubuilder.core.cpu.CpuState

/** The simulator's initial state with [program] in every InstructionMemory and [initial] in every Pc, RegisterFile and DataMemory. */
fun Simulator.stateFor(program: Program, initial: CpuState = CpuState.initial(pc = program.baseAddress)): CircuitState {
    var state = initialState
    for ((id, component) in circuit.components) {
        val loaded = when (component) {
            is InstructionMemory -> InstructionMemory.load(program)
            is Pc -> WordState(initial.pc)
            is RegisterFile -> RegistersState(initial.registers)
            is DataMemory -> MemoryState(initial.memory)
            else -> continue
        }
        state = state.with(id, loaded)
    }
    return state
}

/** pc / registers / data memory read back out of a circuit state; null when the circuit lacks exactly one Pc, one RegisterFile and one DataMemory, or the PC is undefined. */
fun architecturalState(circuit: Circuit, state: CircuitState): CpuState? {
    val pcs = circuit.components.filterValues { it is Pc }.keys
    val files = circuit.components.filterValues { it is RegisterFile }.keys
    val memories = circuit.components.filterValues { it is DataMemory }.keys
    if (pcs.size != 1 || files.size != 1 || memories.size != 1) return null
    val pc = (state[pcs.single()] as WordState).value ?: return null
    return CpuState(
        pc,
        (state[files.single()] as RegistersState).values,
        (state[memories.single()] as MemoryState).memory,
    )
}
