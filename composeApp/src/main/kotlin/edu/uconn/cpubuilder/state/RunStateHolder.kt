package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.core.asm.AsmError
import edu.uconn.cpubuilder.core.asm.AssemblyResult
import edu.uconn.cpubuilder.core.asm.Program
import edu.uconn.cpubuilder.core.asm.assemble
import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.circuit.CircuitError
import edu.uconn.cpubuilder.core.circuit.CircuitState
import edu.uconn.cpubuilder.core.circuit.Simulator
import edu.uconn.cpubuilder.core.components.architecturalState
import edu.uconn.cpubuilder.core.components.stateFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class RunStateHolder(
    private val board: StateFlow<BoardState>,
    scope: CoroutineScope,
    initialSource: String = SANDBOX_PROGRAM,
) {
    private var source = initialSource
    private var assemblyErrors = emptyList<AsmError>()
    private var program: Program? = null
    private var circuit: Circuit? = null
    private var wiringErrors = emptyList<CircuitError>()
    private var simulator: Simulator? = null
    private var states = emptyList<CircuitState>()
    private var cycle = 0

    private val mutableState = MutableStateFlow(snapshot())
    val state: StateFlow<RunState> = mutableState

    init {
        (assemble(initialSource) as? AssemblyResult.Success)?.let { program = it.program }
        rebuild(board.value.toCircuit())
        scope.launch { board.collect(::onBoard) }
    }

    private fun onBoard(boardState: BoardState) {
        val next = boardState.toCircuit()
        if (next != circuit) rebuild(next)
    }

    private fun rebuild(next: Circuit) {
        circuit = next
        wiringErrors = next.check()
        val program = program
        simulator = if (wiringErrors.isEmpty()) Simulator(next) else null
        states = simulator?.let { sim -> program?.let { listOf(sim.stateFor(it, SANDBOX_START)) } } ?: emptyList()
        cycle = 0
        publish()
    }

    private fun snapshot(): RunState {
        val current = states.getOrNull(cycle)
        val circuit = circuit
        val values = if (current != null) simulator!!.cycle(current).values else emptyMap()
        return RunState(
            source = source,
            assemblyErrors = assemblyErrors,
            program = program,
            wiringErrors = wiringErrors,
            cycle = cycle,
            values = values,
            machine = if (current != null && circuit != null) architecturalState(circuit, current) else null,
            previousMachine = if (cycle > 0 && circuit != null) architecturalState(circuit, states[cycle - 1]) else null,
            canStepBack = cycle > 0,
        )
    }

    private fun publish() {
        mutableState.value = snapshot()
    }

    fun send(event: RunEvent) {
        onBoard(board.value)
        when (event) {
            is RunEvent.EditProgram -> {
                source = event.source
                when (val result = assemble(event.source)) {
                    is AssemblyResult.Failure -> {
                        assemblyErrors = result.errors
                        publish()
                    }
                    is AssemblyResult.Success -> {
                        assemblyErrors = emptyList()
                        program = result.program
                        rebuild(circuit!!)
                    }
                }
            }

            RunEvent.Step -> {
                val simulator = simulator ?: return
                if (states.isEmpty()) return
                if (cycle + 1 == states.size) states = states + simulator.cycle(states[cycle]).next
                cycle++
                publish()
            }

            RunEvent.StepBack -> {
                if (cycle == 0) return
                cycle--
                publish()
            }

            RunEvent.Reset -> {
                cycle = 0
                publish()
            }
        }
    }
}
