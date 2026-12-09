package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Combinational
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.circuit.SignalKind
import edu.uconn.cpubuilder.core.circuit.Signals

class Alu : Combinational() {
    override val type = "Alu"
    override val inputs = listOf(Port("A", 32), Port("B", 32), Port("ALU operation", 4, SignalKind.CONTROL))
    override val outputs = listOf(Port("ALU result", 32), Port("Zero", 1, SignalKind.CONTROL))

    override fun evaluate(output: String, inputs: Signals): Int? {
        val a = inputs["A"] ?: return null
        val b = inputs["B"] ?: return null
        val result = when (inputs["ALU operation"]?.and(0xF)) {
            0b0000 -> a and b
            0b0001 -> a or b
            0b0010 -> a + b
            0b0011 -> a xor b
            0b0110 -> a - b
            else -> return null
        }
        return if (output == "Zero") (if (result == 0) 1 else 0) else result
    }
}
