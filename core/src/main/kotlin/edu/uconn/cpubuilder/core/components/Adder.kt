package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Combinational
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.circuit.Signals

class Adder : Combinational() {
    override val type = "Adder"
    override val inputs = listOf(Port("A", 32), Port("B", 32))
    override val outputs = listOf(Port("Sum", 32))

    override fun evaluate(output: String, inputs: Signals): Int? {
        val a = inputs["A"] ?: return null
        val b = inputs["B"] ?: return null
        return a + b
    }
}
