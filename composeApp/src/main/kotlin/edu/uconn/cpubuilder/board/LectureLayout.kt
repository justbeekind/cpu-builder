package edu.uconn.cpubuilder.board

import edu.uconn.cpubuilder.core.components.SingleCycle
import edu.uconn.cpubuilder.core.components.singleCycleDatapath

private val lectureOrigins: Map<String, Cell> = mapOf(
    SingleCycle.PC to Cell(3, 15),
    SingleCycle.FOUR to Cell(3, 7),
    SingleCycle.PC_ADD4 to Cell(9, 3),
    SingleCycle.INSTRUCTION_MEMORY to Cell(12, 16),
    SingleCycle.CONTROL to Cell(25, 2),
    SingleCycle.REGISTERS to Cell(25, 19),
    SingleCycle.IMM_GEN to Cell(26, 32),
    SingleCycle.ALU_SRC_MUX to Cell(37, 25),
    SingleCycle.ALU_CONTROL to Cell(41, 33),
    SingleCycle.ALU to Cell(44, 21),
    SingleCycle.BRANCH_ADD to Cell(42, 3),
    SingleCycle.BRANCH_AND to Cell(52, 5),
    SingleCycle.PC_SRC_MUX to Cell(62, 3),
    SingleCycle.DATA_MEMORY to Cell(56, 21),
    SingleCycle.MEM_TO_REG_MUX to Cell(67, 22),
)

/** The single-cycle datapath from the lectures, laid out on the board. */
fun lectureDatapathLayout(): BoardLayout {
    val circuit = singleCycleDatapath()
    return BoardLayout(
        circuit.components.map { (id, component) -> Placement(id, component, lectureOrigins.getValue(id)) },
        circuit.wires,
    )
}
