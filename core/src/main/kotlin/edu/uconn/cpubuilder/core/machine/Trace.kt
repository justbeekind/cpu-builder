package edu.uconn.cpubuilder.core.machine

import edu.uconn.cpubuilder.core.asm.Program
import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.circuit.CircuitState
import edu.uconn.cpubuilder.core.circuit.Cycle
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Simulator
import edu.uconn.cpubuilder.core.cpu.CpuState

/**
 * One clock cycle of a circuit running a program. [state] is the stored state BEFORE this cycle's
 * clock edge; [values] are the settled outputs during it.
 * [stages] says which instruction is in which pipeline stage; null when the circuit is not a five-stage pipeline.
 */
data class TraceCycle(
    val state: CircuitState,
    val values: Map<PortRef, Int>,
    val machine: MachineView,
    val stages: StageView? = null,
)

/** A circuit running a program from a starting machine state. Cycles are computed on demand and kept, so stepping back is free. */
class CircuitRun(
    val circuit: Circuit,
    val program: Program,
    initial: CpuState = CpuState.initial(pc = program.baseAddress),
) {
    private val simulator = Simulator(circuit)
    val pipeline: PipelineStatus = pipelineStatus(circuit)
    private val tracker = (pipeline as? PipelineStatus.Complete)?.let { PipelineTracker(circuit, program, it.registers) }
    private lateinit var latestNext: CircuitState
    private val cycles = mutableListOf<TraceCycle>()
    private val end = program.baseAddress + 4 * program.words.size

    val computed: List<TraceCycle> get() = cycles

    init {
        evaluate(simulator.stateFor(program, initial))
    }

    private fun evaluate(state: CircuitState) {
        val machine = machineView(circuit, state)
        val before = cycles.lastOrNull()
        val stages = tracker?.let { tracker ->
            val previous = before?.stages ?: return@let tracker.first(machine.pc)
            tracker.next(previous, before.values, before.machine.pc, machine.pc)
        }
        val cycle = simulator.cycle(state)
        latestNext = cycle.next
        cycles += TraceCycle(state, cycle.values, machine, stages)
    }

    operator fun get(index: Int): TraceCycle {
        while (cycles.size <= index) evaluate(latestNext)
        return cycles[index]
    }

    /**
     * Single-cycle: the PC has reached the end of the program. Pipelined: the PC has left the
     * program and every stage has drained. A board with a missing or duplicated pipeline register never halts.
     */
    fun isHalted(index: Int): Boolean {
        val cycle = this[index]
        val pc = cycle.machine.pc
        return when (pipeline) {
            PipelineStatus.None -> pc == end
            is PipelineStatus.Complete -> pc != null && !program.holds(pc) && cycle.stages?.isEmpty == true
            is PipelineStatus.Incomplete -> false
        }
    }
}

/** The first cycle index in 0..[limit] at which the run is halted, or null. */
fun CircuitRun.haltCycle(limit: Int): Int? = (0..limit).firstOrNull(::isHalted)
