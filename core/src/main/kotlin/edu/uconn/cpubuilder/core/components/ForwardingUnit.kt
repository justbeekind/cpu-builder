package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Combinational
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.circuit.SignalKind
import edu.uconn.cpubuilder.core.circuit.Signals

/**
 * The forwarding unit of lecture 3.6.
 *
 * ForwardA and ForwardB select an ALU operand: 0 from ID/EX, 1 from MEM/WB, 2 from EX/MEM (bit 1 is
 * "from EX/MEM", bit 0 is "from MEM/WB"). ForwardM selects the data memory's write data: 0 from
 * EX/MEM, 1 from MEM/WB.
 */
class ForwardingUnit : Combinational() {
    override val type = "ForwardingUnit"
    override val inputs = listOf(
        Port(ID_EX_RS1, 5),
        Port(ID_EX_RS2, 5),
        Port(EX_MEM_RD, 5),
        Port(EX_MEM_REG_WRITE, 1, SignalKind.CONTROL),
        Port(EX_MEM_MEM_READ, 1, SignalKind.CONTROL),
        Port(EX_MEM_RS2, 5),
        Port(MEM_WB_RD, 5),
        Port(MEM_WB_REG_WRITE, 1, SignalKind.CONTROL),
        Port(MEM_WB_MEM_READ, 1, SignalKind.CONTROL),
    )
    override val outputs = listOf(
        Port("ForwardA", 2, SignalKind.CONTROL),
        Port("ForwardB", 2, SignalKind.CONTROL),
        Port("ForwardM", 1, SignalKind.CONTROL),
    )

    override fun dependencies(output: String) = when (output) {
        "ForwardA" -> operandInputs + ID_EX_RS1
        "ForwardB" -> operandInputs + ID_EX_RS2
        else -> setOf(MEM_WB_RD, EX_MEM_RS2, MEM_WB_MEM_READ)
    }

    override fun evaluate(output: String, inputs: Signals): Int? = when (output) {
        "ForwardA" -> forwardOperand(inputs, ID_EX_RS1)
        "ForwardB" -> forwardOperand(inputs, ID_EX_RS2)
        else -> forwardMemory(inputs)
    }

    private fun forwardOperand(inputs: Signals, sourcePort: String): Int? {
        val source = inputs[sourcePort] ?: return null
        val exMemRd = inputs[EX_MEM_RD] ?: return null
        val exMemRegWrite = inputs[EX_MEM_REG_WRITE]?.and(1) ?: return null
        val exMemMemRead = inputs[EX_MEM_MEM_READ]?.and(1) ?: return null
        val memWbRd = inputs[MEM_WB_RD] ?: return null
        val memWbRegWrite = inputs[MEM_WB_REG_WRITE]?.and(1) ?: return null

        val fromExMem = exMemRegWrite == 1 && exMemRd == source && exMemRd != 0 && exMemMemRead == 0
        val fromMemWb = memWbRegWrite == 1 && memWbRd == source && memWbRd != 0 && !fromExMem
        return (if (fromExMem) 0b10 else 0) or (if (fromMemWb) 0b01 else 0)
    }

    private fun forwardMemory(inputs: Signals): Int? {
        val memWbRd = inputs[MEM_WB_RD] ?: return null
        val exMemRs2 = inputs[EX_MEM_RS2] ?: return null
        val memWbMemRead = inputs[MEM_WB_MEM_READ]?.and(1) ?: return null
        return if (memWbRd != 0 && memWbRd == exMemRs2 && memWbMemRead == 1) 1 else 0
    }

    companion object {
        const val ID_EX_RS1 = "ID/EX.rs1"
        const val ID_EX_RS2 = "ID/EX.rs2"
        const val EX_MEM_RD = "EX/MEM.rd"
        const val EX_MEM_REG_WRITE = "EX/MEM.RegWrite"
        const val EX_MEM_MEM_READ = "EX/MEM.MemRead"
        const val EX_MEM_RS2 = "EX/MEM.rs2"
        const val MEM_WB_RD = "MEM/WB.rd"
        const val MEM_WB_REG_WRITE = "MEM/WB.RegWrite"
        const val MEM_WB_MEM_READ = "MEM/WB.MemRead"

        private val operandInputs = setOf(EX_MEM_RD, EX_MEM_REG_WRITE, EX_MEM_MEM_READ, MEM_WB_RD, MEM_WB_REG_WRITE)
    }
}
