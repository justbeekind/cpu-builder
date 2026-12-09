package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Combinational
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.circuit.Signals
import edu.uconn.cpubuilder.core.isa.immediate

class ImmGen : Combinational() {
    override val type = "ImmGen"
    override val inputs = listOf(Port("Instruction[31-0]", 32))
    override val outputs = listOf(Port("Imm", 32))

    override fun evaluate(output: String, inputs: Signals): Int? =
        inputs["Instruction[31-0]"]?.let { immediate(it) }
}
