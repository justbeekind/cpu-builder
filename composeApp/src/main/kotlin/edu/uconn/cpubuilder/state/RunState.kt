package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.core.asm.AsmError
import edu.uconn.cpubuilder.core.asm.Program
import edu.uconn.cpubuilder.core.circuit.CircuitError
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.cpu.CpuState
import edu.uconn.cpubuilder.core.machine.MachineView
import edu.uconn.cpubuilder.core.machine.PipelineStatus
import edu.uconn.cpubuilder.core.machine.StageView

val SANDBOX_PROGRAM = """
# Sandbox: this processor runs add, sub, and, or, lw, sw, beq.
# Registers start at: t0 = 1, s2 = 10, everything else 0.
loop: beq  s0, s2, exit    # while (s0 != 10)
      add  s1, s1, s0      #   s1 += s0
      add  s0, s0, t0      #   s0 += 1
      beq  x0, x0, loop
exit: sw   s1, 0(x0)       # memory[0] = s1
      lw   t1, 0(x0)
""".trimIndent()

val SANDBOX_START: CpuState = CpuState.initial(pc = 0, registers = mapOf(5 to 1, 18 to 10))

data class RunState(
    val source: String,
    /** Increases only when the program text is replaced from outside the editor. */
    val programVersion: Int,
    val assemblyErrors: List<AsmError>,
    val program: Program?,
    val wiringErrors: List<CircuitError>,
    val cycle: Int,
    val values: Map<PortRef, Int>,
    /** All-null when there is no run. */
    val machine: MachineView,
    /** One cycle earlier; null at cycle 0 or with no run. */
    val previousMachine: MachineView?,
    val canStepBack: Boolean,
    val halted: Boolean,
    val running: Boolean,
    /** Cycles per second while running. */
    val speed: Int,
    /** Which instruction is in which stage in the last [DIAGRAM_WINDOW] cycles up to [cycle]; empty when the circuit is not a pipeline. */
    val stages: List<StageView> = emptyList(),
    /** The cycle that `stages[0]` belongs to. */
    val stagesFrom: Int = 0,
    val pipeline: PipelineStatus = PipelineStatus.None,
    /** Why the last automatic run stopped before the program finished; null otherwise. */
    val notice: String? = null,
    /** What produced this state, so the board knows whether a changed value should flash. */
    val advance: Advance = Advance.None,
    /** The program text "Reset program" replaced, kept until the player edits again, undoes the reset or dismisses it; null otherwise. */
    val programReset: String? = null,
)

/** How the cycle moved to reach a [RunState]: by a Step or Step back, by the automatic run, or not at all (restart, edit, new circuit). */
enum class Advance { None, Manual, Auto }

val RUN_SPEEDS = listOf(1, 4, 16, 64)

/** Automatic running stops after this many cycles from where Run was pressed. */
const val RUN_LIMIT = 2000

const val RUN_LIMIT_NOTICE = "Stopped after $RUN_LIMIT cycles. The program has not finished."

sealed interface RunEvent {
    /** Typing in the editor. */
    data class EditProgram(val source: String) : RunEvent

    /** Replace the program from outside the editor (level start, "Reset program"). */
    data class LoadProgram(val source: String) : RunEvent

    /** Replace the program with [starter] and keep the text it replaced in [RunState.programReset]. Ignored when the program already is [starter]. */
    data class ResetProgram(val starter: String) : RunEvent

    /** Put back the text a [ResetProgram] replaced. */
    data object UndoProgramReset : RunEvent
    data object DismissProgramReset : RunEvent
    data object Step : RunEvent
    data object StepBack : RunEvent
    data object Reset : RunEvent

    /** Restart at cycle 0 from a new starting machine state. */
    data class SetStart(val initial: CpuState) : RunEvent

    /** Jump to [cycle], or to the halting cycle if the run halts earlier. */
    data class GoTo(val cycle: Int) : RunEvent
    data class Run(val on: Boolean) : RunEvent
    data class SetSpeed(val cyclesPerSecond: Int) : RunEvent
}
