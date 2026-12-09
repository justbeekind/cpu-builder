package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.core.asm.AsmError
import edu.uconn.cpubuilder.core.asm.AssemblyResult
import edu.uconn.cpubuilder.core.asm.Program
import edu.uconn.cpubuilder.core.asm.assemble
import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.circuit.CircuitError
import edu.uconn.cpubuilder.core.cpu.CpuState
import edu.uconn.cpubuilder.core.machine.CircuitRun
import edu.uconn.cpubuilder.core.machine.MachineView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

private val NO_MACHINE = MachineView(null, null, null)

private fun machineCode(program: Program?) = program?.words?.map { it.address to it.word }

class RunStateHolder(
    board: StateFlow<BoardState>,
    scope: CoroutineScope,
    initialSource: String = SANDBOX_PROGRAM,
    private val initial: CpuState = SANDBOX_START,
) {
    private var source = initialSource
    private var programVersion = 0
    private var assemblyErrors = emptyList<AsmError>()
    private var program: Program? = null
    private var circuit = Circuit(emptyMap())
    private var wiringErrors = emptyList<CircuitError>()
    private var run: CircuitRun? = null
    private var cycle = 0

    private val mutableState = MutableStateFlow(snapshot())
    val state: StateFlow<RunState> = mutableState

    init {
        assembleSource(initialSource)
        restart(board.value.toCircuit())
        scope.launch { board.collect { next -> if (next.toCircuit() != circuit) restart(next.toCircuit()) } }
    }

    private fun assembleSource(text: String): Boolean {
        source = text
        return when (val result = assemble(text)) {
            is AssemblyResult.Failure -> {
                assemblyErrors = result.errors
                false
            }
            is AssemblyResult.Success -> {
                assemblyErrors = emptyList()
                val changed = machineCode(result.program) != machineCode(program)
                program = result.program
                changed
            }
        }
    }

    private fun restart(next: Circuit) {
        circuit = next
        wiringErrors = next.check()
        val program = program
        run = if (wiringErrors.isEmpty() && program != null) CircuitRun(next, program, initial) else null
        cycle = 0
        publish()
    }

    private fun snapshot(): RunState {
        val run = run
        val current = run?.get(cycle)
        return RunState(
            source = source,
            programVersion = programVersion,
            assemblyErrors = assemblyErrors,
            program = program,
            wiringErrors = wiringErrors,
            cycle = cycle,
            values = current?.values ?: emptyMap(),
            machine = current?.machine ?: NO_MACHINE,
            previousMachine = if (run != null && cycle > 0) run[cycle - 1].machine else null,
            canStepBack = cycle > 0,
            halted = run?.isHalted(cycle) ?: false,
        )
    }

    private fun publish() {
        mutableState.value = snapshot()
    }

    fun send(event: RunEvent) {
        when (event) {
            is RunEvent.EditProgram -> edit(event.source)
            is RunEvent.LoadProgram -> {
                programVersion++
                edit(event.source)
            }

            RunEvent.Step -> {
                val run = run ?: return
                if (run.isHalted(cycle)) return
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

    private fun edit(text: String) {
        if (assembleSource(text)) restart(circuit) else publish()
    }
}
