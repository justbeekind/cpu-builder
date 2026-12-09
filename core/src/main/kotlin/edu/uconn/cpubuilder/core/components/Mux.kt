package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Combinational
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.circuit.SignalKind
import edu.uconn.cpubuilder.core.circuit.Signals

/** A 2-input mux, or with `inputs = 4` a 4-input mux whose Select is 2 bits. */
class Mux(val width: Int = 32, inputs: Int = 2) : Combinational() {
    val inputCount = inputs
    private val selectWidth = if (inputCount == 4) 2 else 1

    override val type = if (inputCount == 4) "Mux4" else "Mux"
    override val inputs = List(inputCount) { Port("$it", width) } + Port("Select", selectWidth, SignalKind.CONTROL)
    override val outputs = listOf(Port("Out", width))

    override fun evaluate(output: String, inputs: Signals): Int? {
        val select = inputs["Select"] ?: return null
        return inputs["${select and ((1 shl selectWidth) - 1)}"]
    }

    override fun equals(other: Any?) = other is Mux && other.width == width && other.inputCount == inputCount

    override fun hashCode() = 31 * width + inputCount

    override fun toString() = "Mux(width=$width, inputCount=$inputCount)"
}
