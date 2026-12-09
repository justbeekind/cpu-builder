package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Combinational
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.circuit.SignalKind
import edu.uconn.cpubuilder.core.circuit.Signals

class XorGate : Combinational() {
    override val type = "XorGate"
    override val inputs = listOf(Port("A", 1, SignalKind.CONTROL), Port("B", 1, SignalKind.CONTROL))
    override val outputs = listOf(Port("Out", 1, SignalKind.CONTROL))

    override fun evaluate(output: String, inputs: Signals): Int? {
        val a = inputs["A"] ?: return null
        val b = inputs["B"] ?: return null
        return (a xor b) and 1
    }
}
