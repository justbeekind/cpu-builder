package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Combinational
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.circuit.SignalKind
import edu.uconn.cpubuilder.core.circuit.Signals

/** A null entry is a don't care and outputs 0. */
data class ControlRow(
    val aluSrc: Int?, val memToReg: Int?, val regWrite: Int?,
    val memRead: Int?, val memWrite: Int?, val branch: Int?, val aluOp: Int?,
)

data class MainControl(val table: Map<Int, ControlRow> = LECTURE_TABLE) : Combinational() {
    override val type = "MainControl"
    override val inputs = listOf(Port("Instruction[6-0]", 7))
    override val outputs = listOf(
        Port("Branch", 1, SignalKind.CONTROL),
        Port("MemRead", 1, SignalKind.CONTROL),
        Port("MemtoReg", 1, SignalKind.CONTROL),
        Port("MemWrite", 1, SignalKind.CONTROL),
        Port("ALUSrc", 1, SignalKind.CONTROL),
        Port("RegWrite", 1, SignalKind.CONTROL),
        Port("ALUOp", 2, SignalKind.CONTROL),
    )

    override fun evaluate(output: String, inputs: Signals): Int? {
        val opcode = inputs["Instruction[6-0]"] ?: return null
        val row = table[opcode and 0x7F] ?: return null
        val value = when (output) {
            "Branch" -> row.branch
            "MemRead" -> row.memRead
            "MemtoReg" -> row.memToReg
            "MemWrite" -> row.memWrite
            "ALUSrc" -> row.aluSrc
            "RegWrite" -> row.regWrite
            else -> row.aluOp
        }
        return value ?: 0
    }

    companion object {
        val LECTURE_TABLE = mapOf(
            0b0110011 to ControlRow(0, 0, 1, 0, 0, 0, 0b10),
            0b0000011 to ControlRow(1, 1, 1, 1, 0, 0, 0b00),
            0b0100011 to ControlRow(1, null, 0, 0, 1, 0, 0b00),
            0b1100011 to ControlRow(0, null, 0, 0, 0, 1, 0b01),
        )
    }
}
