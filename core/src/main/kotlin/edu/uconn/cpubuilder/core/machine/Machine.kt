package edu.uconn.cpubuilder.core.machine

import edu.uconn.cpubuilder.core.asm.Program
import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.circuit.CircuitState
import edu.uconn.cpubuilder.core.circuit.Component
import edu.uconn.cpubuilder.core.circuit.Simulator
import edu.uconn.cpubuilder.core.components.DataMemory
import edu.uconn.cpubuilder.core.components.InstructionMemory
import edu.uconn.cpubuilder.core.components.MemoryState
import edu.uconn.cpubuilder.core.components.Pc
import edu.uconn.cpubuilder.core.components.RegisterFile
import edu.uconn.cpubuilder.core.components.RegistersState
import edu.uconn.cpubuilder.core.components.WordState
import edu.uconn.cpubuilder.core.cpu.CpuState
import edu.uconn.cpubuilder.core.cpu.Memory

/** What a circuit holds, as far as it has the parts: each field is null unless the circuit has exactly one such part (and, for pc, its value is defined). */
data class MachineView(val pc: Int?, val registers: List<Int>?, val memory: Memory?) {
    fun toCpuState(): CpuState? =
        if (pc != null && registers != null && memory != null) CpuState(pc, registers, memory) else null
}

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

fun machineView(circuit: Circuit, state: CircuitState): MachineView {
    fun <S> only(isPart: (Component<*>) -> Boolean, read: (Any) -> S): S? =
        circuit.components.filterValues(isPart).keys.singleOrNull()?.let { read(state[it]) }
    return MachineView(
        pc = only({ it is Pc }) { (it as WordState).value },
        registers = only({ it is RegisterFile }) { (it as RegistersState).values },
        memory = only({ it is DataMemory }) { (it as MemoryState).memory },
    )
}
