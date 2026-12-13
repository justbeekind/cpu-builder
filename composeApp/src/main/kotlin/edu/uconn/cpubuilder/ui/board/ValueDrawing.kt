package edu.uconn.cpubuilder.ui.board

import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.state.BoardState
import edu.uconn.cpubuilder.state.RunState

fun formatValue(value: Int?, width: Int): String = when {
    value == null -> "?"
    width == 32 -> "0x%08X".format(value)
    width == 5 -> value.toString()
    else -> Integer.toBinaryString(value and ((1 shl width) - 1)).padStart(width, '0')
}

/** The value arriving at [port] of [id]: an output's own value, or the value of the output that drives an input. */
fun portValue(state: BoardState, run: RunState, id: String, port: String, isOutput: Boolean): Int? {
    val ref = PortRef(id, port)
    val source = if (isOutput) ref else state.wires.firstOrNull { it.to == ref }?.from
    return source?.let(run.values::get)
}

fun wireIsLive(run: RunState, from: PortRef) = run.wiringErrors.isEmpty() && from in run.values
