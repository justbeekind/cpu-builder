package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Combinational
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.circuit.Signals

data class Constant(val value: Int, val width: Int = 32) : Combinational() {
    override val type = "Constant"
    override val inputs = emptyList<Port>()
    override val outputs = listOf(Port("Out", width))

    override fun evaluate(output: String, inputs: Signals) = value
}
