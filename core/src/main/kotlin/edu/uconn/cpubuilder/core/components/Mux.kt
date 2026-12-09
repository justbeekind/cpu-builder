package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Combinational
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.circuit.SignalKind
import edu.uconn.cpubuilder.core.circuit.Signals

data class Mux(val width: Int = 32) : Combinational() {
    override val type = "Mux"
    override val inputs = listOf(Port("0", width), Port("1", width), Port("Select", 1, SignalKind.CONTROL))
    override val outputs = listOf(Port("Out", width))

    override fun evaluate(output: String, inputs: Signals): Int? {
        val select = inputs["Select"] ?: return null
        return inputs[if (select and 1 == 1) "1" else "0"]
    }
}
