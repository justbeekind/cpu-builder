package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.core.asm.Program
import edu.uconn.cpubuilder.core.machine.StageView

const val SAME_STAGE = "-"

/** One fetched instruction. [cells] has one entry per cycle: a stage name, [SAME_STAGE], or "" before fetch and after the instruction left the pipeline. */
data class DiagramRow(val sequence: Int, val address: Int, val label: String, val cells: List<String>)

/** [cycles] columns, the first of which is cycle [firstCycle] (counted from 0). */
data class PipelineDiagram(val firstCycle: Int, val cycles: Int, val rows: List<DiagramRow>)

/** The diagram shows at most this many of the latest cycles. */
const val DIAGRAM_WINDOW = 40

private fun Program.sourceAt(address: Int) = words.firstOrNull { it.address == address }?.source?.trim()?.replace(Regex("\\s+"), " ").orEmpty()

/**
 * The multi-cycle pipeline diagram of lectures 3.4 to 3.7: one row per fetched instruction in fetch order,
 * with "-" where an instruction stays in the stage it was in. [stages] holds consecutive cycles starting at
 * cycle [firstCycle]; only the last [window] of them become columns, and instructions that left the pipeline
 * before that window get no row. An instruction already in flight at the window's start begins with its stage there.
 */
fun pipelineDiagram(stages: List<StageView>, program: Program, firstCycle: Int = 0, window: Int = DIAGRAM_WINDOW): PipelineDiagram {
    val skipped = maxOf(0, stages.size - window)
    val shown = stages.subList(skipped, stages.size)
    val addresses = sortedMapOf<Int, Int>()
    for (view in shown) for (slot in view.slots) if (slot != null) addresses[slot.sequence] = slot.address
    val rows = addresses.map { (sequence, address) ->
        val cells = shown.mapIndexed { cycle, view ->
            val stage = view.slots.indexOfFirst { it?.sequence == sequence }
            when {
                stage < 0 -> ""
                cycle > 0 && shown[cycle - 1].slots.getOrNull(stage)?.sequence == sequence -> SAME_STAGE
                else -> StageView.NAMES[stage]
            }
        }
        DiagramRow(sequence, address, program.sourceAt(address), cells)
    }
    return PipelineDiagram(firstCycle + skipped, shown.size, rows)
}

const val BUBBLE = "(bubble)"
const val EMPTY_STAGE = "(empty)"

/**
 * What each of IF, ID, EX, MEM and WB holds in [view], the lecture's single-cycle pipeline diagram.
 * A stage with no instruction is a bubble when instructions sit on both sides of it, otherwise empty.
 */
fun stageContents(view: StageView, program: Program): List<Pair<String, String>> {
    val occupied = view.slots.indices.filter { view.slots[it] != null }
    return view.slots.mapIndexed { stage, slot ->
        val text = when {
            slot != null -> program.sourceAt(slot.address)
            occupied.any { it < stage } && occupied.any { it > stage } -> BUBBLE
            else -> EMPTY_STAGE
        }
        StageView.NAMES[stage] to text
    }
}
