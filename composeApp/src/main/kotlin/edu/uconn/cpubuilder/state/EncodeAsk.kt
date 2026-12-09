package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.game.level.EncodeKind
import edu.uconn.cpubuilder.game.level.EncodeTask

/** What an ENCODE task asks, in plain words: the [question] and the [subject] it is about. */
data class Ask(val question: String, val subject: String)

fun ask(task: EncodeTask): Ask {
    val question = when (task.kind) {
        EncodeKind.TO_MACHINE -> "Write the machine code for:"
        EncodeKind.TO_ASSEMBLY -> "Write the assembly for:"
        EncodeKind.IMMEDIATE -> "What immediate does the processor build from:"
    }
    val where = if (task.address != 0) "  at address 0x%X".format(task.address) else ""
    return Ask(question, task.prompt + where)
}
