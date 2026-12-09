package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Combinational
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.circuit.SignalKind
import edu.uconn.cpubuilder.core.circuit.Signals

/** [pattern] is ALUOp1 ALUOp0 I[30] I[14] I[13] I[12], each 0, 1 or X. */
data class AluControlRow(val pattern: String, val operation: Int?)

data class AluControl(val table: List<AluControlRow> = LECTURE_TABLE) : Combinational() {
    override val type = "AluControl"
    override val inputs = listOf(Port("ALUOp", 2, SignalKind.CONTROL), Port("Instruction[30,14-12]", 4))
    override val outputs = listOf(Port("ALU operation", 4, SignalKind.CONTROL))

    override fun evaluate(output: String, inputs: Signals): Int? {
        val aluOp = inputs["ALUOp"] ?: return null
        val funct = inputs["Instruction[30,14-12]"] ?: return null
        val bits = ((aluOp and 3) shl 4) or (funct and 0xF)
        val row = table.firstOrNull { matches(it.pattern, bits) } ?: return null
        return row.operation
    }

    private fun matches(pattern: String, bits: Int) = pattern.indices.all { i ->
        val bit = (bits shr (5 - i)) and 1
        pattern[i] == 'X' || pattern[i] - '0' == bit
    }

    companion object {
        val LECTURE_TABLE = listOf(
            AluControlRow("00XXXX", 0b0010),
            AluControlRow("X1XXXX", 0b0110),
            AluControlRow("1X0000", 0b0010),
            AluControlRow("1X1000", 0b0110),
            AluControlRow("1X0111", 0b0000),
            AluControlRow("1X0110", 0b0001),
        )

        val EXTENDED_TABLE = LECTURE_TABLE + AluControlRow("1X0100", 0b0011)
    }
}
