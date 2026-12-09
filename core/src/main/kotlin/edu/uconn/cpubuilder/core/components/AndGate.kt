package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Combinational
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.circuit.SignalKind
import edu.uconn.cpubuilder.core.circuit.Signals

class AndGate : Combinational() {
    override val type = "AndGate"
    override val inputs = listOf(Port("A", 1, SignalKind.CONTROL), Port("B", 1, SignalKind.CONTROL))
    override val outputs = listOf(Port("Out", 1, SignalKind.CONTROL))

    override fun evaluate(output: String, inputs: Signals): Int? {
        val a = inputs["A"]?.and(1)
        val b = inputs["B"]?.and(1)
        // A known 0 decides the output even when the other input is undefined.
        if (a == 0 || b == 0) return 0
        return if (a == null || b == null) null else 1
    }
}
