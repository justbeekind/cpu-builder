package edu.uconn.cpubuilder.core.machine

import edu.uconn.cpubuilder.core.asm.Program
import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.components.PipelineRegister
import edu.uconn.cpubuilder.core.components.Stage

/** One instruction in flight. [sequence] counts fetches, so two trips through a loop are different slots. */
data class Slot(val sequence: Int, val address: Int)

/** The instruction in each of IF, ID, EX, MEM, WB during one cycle. Null is an empty stage or a bubble. */
data class StageView(val slots: List<Slot?>) {
    val isEmpty get() = slots.all { it == null }

    companion object {
        val NAMES = listOf("IF", "ID", "EX", "MEM", "WB")
    }
}

internal fun Program.holds(address: Int): Boolean {
    val offset = address - baseAddress
    return offset >= 0 && offset % 4 == 0 && offset / 4 < words.size
}

sealed interface PipelineStatus {
    /** No pipeline registers on the board. */
    data object None : PipelineStatus

    /** Exactly one register per stage. */
    data object Complete : PipelineStatus

    data class Incomplete(val missing: List<Stage>, val duplicated: List<Stage>) : PipelineStatus
}

fun pipelineStatus(circuit: Circuit): PipelineStatus {
    val counts = Stage.entries.associateWith { stage ->
        circuit.components.values.count { it is PipelineRegister && it.stage == stage }
    }
    return when {
        counts.values.all { it == 0 } -> PipelineStatus.None
        counts.values.all { it == 1 } -> PipelineStatus.Complete
        else -> PipelineStatus.Incomplete(
            missing = counts.filterValues { it == 0 }.keys.toList(),
            duplicated = counts.filterValues { it > 1 }.keys.toList(),
        )
    }
}

/**
 * Follows instructions through a circuit that has exactly one pipeline register per stage boundary.
 * It watches the PC and each register's Write and Flush inputs; it does not look at the data.
 */
internal class PipelineTracker(private val circuit: Circuit, private val program: Program) {
    private val registers: Map<Stage, String>? = Stage.entries
        .associateWith { stage ->
            circuit.components.filterValues { it is PipelineRegister && it.stage == stage }.keys.singleOrNull()
        }
        .takeIf { found -> found.values.all { it != null } }
        ?.mapValues { it.value!! }

    private var fetched = 0

    private fun fetch(pc: Int?): Slot? = pc?.takeIf(program::holds)?.let { Slot(fetched++, it) }

    fun first(pc: Int?): StageView? = registers?.let { StageView(listOf(fetch(pc), null, null, null, null)) }

    /** The stages one clock edge after [previous], given that cycle's settled [values]. */
    fun next(previous: StageView, values: Map<PortRef, Int>, pcBefore: Int?, pcAfter: Int?): StageView {
        val registers = registers!!
        fun input(stage: Stage, port: String) =
            circuit.driverOf(PortRef(registers.getValue(stage), port))?.let(values::get)?.and(1)

        fun latched(stage: Stage, incoming: Slot?, held: Slot?): Slot? = when {
            input(stage, PipelineRegister.FLUSH) == 1 -> null
            input(stage, PipelineRegister.WRITE) == 0 -> held
            else -> incoming
        }

        val (fetchStage, decode, execute, memory, writeBack) = previous.slots
        val decodeHeld = input(Stage.IF_ID, PipelineRegister.WRITE) == 0
        return StageView(
            listOf(
                if (decodeHeld && pcAfter == pcBefore) fetchStage else fetch(pcAfter),
                latched(Stage.IF_ID, fetchStage, decode),
                // An instruction held in ID does not also move on: EX gets a bubble.
                latched(Stage.ID_EX, decode.takeUnless { decodeHeld }, execute),
                latched(Stage.EX_MEM, execute, memory),
                latched(Stage.MEM_WB, memory, writeBack),
            ),
        )
    }
}
