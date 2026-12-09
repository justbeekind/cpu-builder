package edu.uconn.cpubuilder.board

import edu.uconn.cpubuilder.core.components.Extended
import edu.uconn.cpubuilder.core.components.SingleCycle
import edu.uconn.cpubuilder.core.components.extendedDatapath

private val extendedOrigins: Map<String, Cell> = mapOf(
    SingleCycle.PC to Cell(3, 15),
    SingleCycle.FOUR to Cell(3, 7),
    SingleCycle.PC_ADD4 to Cell(9, 3),
    SingleCycle.INSTRUCTION_MEMORY to Cell(12, 16),
    SingleCycle.CONTROL to Cell(25, 1),
    SingleCycle.REGISTERS to Cell(25, 21),
    SingleCycle.IMM_GEN to Cell(26, 33),
    SingleCycle.ALU_SRC_MUX to Cell(37, 25),
    SingleCycle.ALU_CONTROL to Cell(41, 33),
    SingleCycle.ALU to Cell(44, 21),
    SingleCycle.BRANCH_ADD to Cell(42, 3),
    SingleCycle.BRANCH_AND to Cell(58, 12),
    SingleCycle.PC_SRC_MUX to Cell(66, 3),
    SingleCycle.DATA_MEMORY to Cell(56, 21),
    SingleCycle.MEM_TO_REG_MUX to Cell(68, 21),
    Extended.TARGET_MUX to Cell(48, 3),
    Extended.BRANCH_XOR to Cell(52, 15),
    Extended.JUMP_OR to Cell(64, 11),
)

/** The lecture datapath with the Phase 2 additions (addi, bne, xor, lui, jal, jalr), laid out on the board. */
fun extendedDatapathLayout(): BoardLayout {
    val circuit = extendedDatapath()
    return BoardLayout(
        circuit.components.map { (id, component) -> Placement(id, component, extendedOrigins.getValue(id)) },
        circuit.wires,
    )
}
