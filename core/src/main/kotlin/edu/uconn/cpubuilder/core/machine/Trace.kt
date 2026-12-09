package edu.uconn.cpubuilder.core.machine

import edu.uconn.cpubuilder.core.asm.Program
import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.circuit.CircuitState
import edu.uconn.cpubuilder.core.circuit.Cycle
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Simulator
import edu.uconn.cpubuilder.core.cpu.CpuState

/** One clock cycle of a circuit running a program. [state] is the stored state BEFORE this cycle's clock edge; [values] are the settled outputs during it. */
data class TraceCycle(val state: CircuitState, val values: Map<PortRef, Int>, val machine: MachineView)

/** A circuit running a program from a starting machine state. Cycles are computed on demand and kept, so stepping back is free. */
class CircuitRun(
    val circuit: Circuit,
    val program: Program,
    initial: CpuState = CpuState.initial(pc = program.baseAddress),
) {
    private val simulator = Simulator(circuit)
    private val evaluated = mutableListOf<Cycle>()
    private val cycles = mutableListOf<TraceCycle>()
    private val end = program.baseAddress + 4 * program.words.size

    val computed: List<TraceCycle> get() = cycles

    init {
        evaluate(simulator.stateFor(program, initial))
    }

    private fun evaluate(state: CircuitState) {
        val cycle = simulator.cycle(state)
        evaluated += cycle
        cycles += TraceCycle(state, cycle.values, machineView(circuit, state))
    }

    operator fun get(index: Int): TraceCycle {
        while (cycles.size <= index) evaluate(evaluated.last().next)
        return cycles[index]
    }

    fun isHalted(index: Int): Boolean = this[index].machine.pc == end
}
