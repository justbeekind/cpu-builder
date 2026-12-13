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
import edu.uconn.cpubuilder.core.machine.PipelineStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

private val NO_MACHINE = MachineView(null, null, null)

val DEFAULT_TICK: suspend (Long) -> Unit = { delay(it) }

private fun machineCode(program: Program?) = program?.words?.map { it.address to it.word }

/** [tick] waits the given number of milliseconds between automatic steps; tests replace it. */
class RunStateHolder(
    board: StateFlow<BoardState>,
    private val scope: CoroutineScope,
    initialSource: String = SANDBOX_PROGRAM,
    private var initial: CpuState = SANDBOX_START,
    private val tick: suspend (Long) -> Unit = DEFAULT_TICK,
) {
    private var source = initialSource
    private var programVersion = 0
    private var assemblyErrors = emptyList<AsmError>()
    private var program: Program? = null
    private var circuit = Circuit(emptyMap())
    private var wiringErrors = emptyList<CircuitError>()
    private var run: CircuitRun? = null
    private var cycle = 0
    private var running = false
    private var speed = 4
    private var autoRun: Job? = null
    private var notice: String? = null
    private var programReset: String? = null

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
                stopRunning()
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

    private fun stopRunning() {
        autoRun?.cancel()
        autoRun = null
        running = false
        notice = null
    }

    private fun restart(next: Circuit) {
        stopRunning()
        circuit = next
        wiringErrors = next.check()
        val program = program
        run = if (wiringErrors.isEmpty() && program != null) CircuitRun(next, program, initial) else null
        cycle = 0
        publish()
    }

    private fun snapshot(advance: Advance = Advance.None): RunState {
        val run = run
        val current = run?.get(cycle)
        val windowStart = maxOf(0, cycle + 1 - DIAGRAM_WINDOW)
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
            running = running,
            speed = speed,
            stages = run?.let { r -> (windowStart..cycle).mapNotNull { r[it].stages } }.orEmpty(),
            stagesFrom = windowStart,
            pipeline = run?.pipeline ?: PipelineStatus.None,
            notice = notice,
            advance = advance,
            programReset = programReset,
        )
    }

    private fun publish(advance: Advance = Advance.None) {
        mutableState.value = snapshot(advance)
    }

    fun send(event: RunEvent) {
        when (event) {
            is RunEvent.EditProgram -> {
                programReset = null
                edit(event.source)
            }
            is RunEvent.LoadProgram -> {
                programReset = null
                programVersion++
                edit(event.source)
            }
            is RunEvent.ResetProgram -> {
                if (source == event.starter) return
                val previous = source
                programVersion++
                programReset = previous
                edit(event.starter)
            }
            RunEvent.UndoProgramReset -> {
                val previous = programReset ?: return
                programReset = null
                programVersion++
                edit(previous)
            }
            RunEvent.DismissProgramReset -> {
                programReset = null
                publish()
            }

            RunEvent.Step -> step()

            RunEvent.StepBack -> {
                if (cycle == 0) return
                stopRunning()
                cycle--
                publish(Advance.Manual)
            }

            RunEvent.Reset -> {
                stopRunning()
                cycle = 0
                publish()
            }

            is RunEvent.SetStart -> {
                initial = event.initial
                restart(circuit)
            }

            is RunEvent.GoTo -> {
                stopRunning()
                val run = run
                var target = 0
                while (run != null && target < event.cycle && !run.isHalted(target)) target++
                cycle = target
                publish()
            }

            is RunEvent.Run -> if (event.on) startRunning() else if (running) {
                stopRunning()
                publish()
            }

            is RunEvent.SetSpeed -> {
                speed = event.cyclesPerSecond.coerceAtLeast(1)
                publish()
            }
        }
    }

    private fun step(advance: Advance = Advance.Manual) {
        val run = run ?: return
        if (assemblyErrors.isNotEmpty() || run.isHalted(cycle)) return
        cycle++
        publish(advance)
    }

    private fun startRunning() {
        val run = run ?: return
        if (assemblyErrors.isNotEmpty() || running || run.isHalted(cycle) || run[cycle].machine.pc == null) return
        val limit = cycle + RUN_LIMIT
        running = true
        notice = null
        publish()
        autoRun = scope.launch {
            while (true) {
                tick(1000L / speed)
                step(Advance.Auto)
                if (run.isHalted(cycle) || run[cycle].machine.pc == null) break
                if (cycle >= limit) {
                    if (run.pipeline !is PipelineStatus.Incomplete) notice = RUN_LIMIT_NOTICE
                    break
                }
            }
            running = false
            autoRun = null
            publish()
        }
    }

    private fun edit(text: String) {
        if (assembleSource(text)) restart(circuit) else publish()
    }
}
