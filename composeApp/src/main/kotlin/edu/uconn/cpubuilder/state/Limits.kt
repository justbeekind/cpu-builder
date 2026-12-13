package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.game.level.Level

/** One limit a level sets, as the contract panel lists it before the player hits it. [name] and [value] are drawn side by side; [over] marks a count past its limit. */
data class LimitLine(val name: String, val value: String, val over: Boolean = false)

/**
 * The limits [level] actually sets. [instructions] is the length of the player's program and [parts] the blocks on the board;
 * both are live counts. A level with no limits gives an empty list.
 */
fun limitLines(level: Level, instructions: Int, parts: Int): List<LimitLine> {
    val task = level.program
    return listOfNotNull(
        task?.allowed?.takeIf { it.isNotEmpty() }?.let { LimitLine("Allowed", it.joinToString(", ")) },
        task?.maxInstructions?.let { LimitLine("Instructions", "$instructions / $it", instructions > it) },
        task?.maxCycles?.let { LimitLine("Cycles", "at most $it") },
        level.limits.maxParts?.let { LimitLine("Parts", "$parts / $it", parts > it) },
    )
}
