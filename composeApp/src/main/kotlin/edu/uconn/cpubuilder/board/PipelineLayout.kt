package edu.uconn.cpubuilder.board

import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.components.Forwarding
import edu.uconn.cpubuilder.core.components.Pipelined
import edu.uconn.cpubuilder.core.components.SingleCycle
import edu.uconn.cpubuilder.core.components.forwardingDatapath
import edu.uconn.cpubuilder.core.components.pipelinedDatapath

private fun layoutOf(circuit: Circuit, origins: Map<String, Cell>) = BoardLayout(
    circuit.components.map { (id, component) -> Placement(id, component, origins.getValue(id)) },
    circuit.wires,
)

private val pipelinedOrigins: Map<String, Cell> = mapOf(
    // IF
    SingleCycle.PC_SRC_MUX to Cell(3, 10),
    SingleCycle.PC to Cell(10, 10),
    SingleCycle.FOUR to Cell(10, 2),
    SingleCycle.PC_ADD4 to Cell(17, 2),
    SingleCycle.INSTRUCTION_MEMORY to Cell(18, 10),
    Pipelined.IF_ID to Cell(31, 10),
    // ID
    SingleCycle.CONTROL to Cell(39, 2),
    SingleCycle.REGISTERS to Cell(39, 20),
    SingleCycle.IMM_GEN to Cell(39, 34),
    Pipelined.ID_EX to Cell(52, 6),
    // EX
    SingleCycle.BRANCH_ADD to Cell(64, 3),
    SingleCycle.ALU_SRC_MUX to Cell(60, 19),
    SingleCycle.ALU to Cell(67, 16),
    SingleCycle.ALU_CONTROL to Cell(66, 29),
    Pipelined.EX_MEM to Cell(78, 6),
    // MEM
    SingleCycle.BRANCH_AND to Cell(86, 4),
    SingleCycle.DATA_MEMORY to Cell(86, 14),
    Pipelined.MEM_WB to Cell(99, 10),
    // WB
    SingleCycle.MEM_TO_REG_MUX to Cell(107, 12),
)

private val forwardingOrigins: Map<String, Cell> = mapOf(
    // IF
    SingleCycle.PC_SRC_MUX to Cell(2, 16),
    SingleCycle.PC to Cell(9, 16),
    SingleCycle.FOUR to Cell(9, 8),
    SingleCycle.PC_ADD4 to Cell(16, 6),
    SingleCycle.INSTRUCTION_MEMORY to Cell(17, 16),
    Pipelined.IF_ID to Cell(29, 16),
    // ID
    Forwarding.HAZARD_UNIT to Cell(37, 2),
    SingleCycle.CONTROL to Cell(37, 17),
    SingleCycle.REGISTERS to Cell(37, 35),
    SingleCycle.IMM_GEN to Cell(37, 49),
    Forwarding.PC_WRITE_OR to Cell(51, 2),
    Forwarding.FLUSH_OR to Cell(51, 9),
    Pipelined.ID_EX to Cell(51, 17),
    // EX
    SingleCycle.BRANCH_ADD to Cell(64, 1),
    Forwarding.FORWARD_A_MUX to Cell(58, 6),
    Forwarding.FORWARD_B_MUX to Cell(58, 20),
    SingleCycle.ALU_SRC_MUX to Cell(64, 21),
    SingleCycle.ALU to Cell(70, 12),
    SingleCycle.ALU_CONTROL to Cell(69, 25),
    Forwarding.FORWARDING_UNIT to Cell(58, 34),
    Pipelined.EX_MEM to Cell(81, 12),
    // MEM
    SingleCycle.BRANCH_AND to Cell(89, 4),
    Forwarding.FORWARD_M_MUX to Cell(89, 26),
    SingleCycle.DATA_MEMORY to Cell(94, 16),
    Pipelined.MEM_WB to Cell(107, 16),
    // WB
    SingleCycle.MEM_TO_REG_MUX to Cell(114, 16),
)

/** The five-stage pipeline of lecture 3.4 (no hazard logic), with the four registers as dividers between the stage columns. */
fun pipelinedDatapathLayout(): BoardLayout = layoutOf(pipelinedDatapath(), pipelinedOrigins)

/** The pipeline with forwarding, the load-use hazard unit and the branch flush (lectures 3.6 and 3.7). */
fun forwardingDatapathLayout(): BoardLayout = layoutOf(forwardingDatapath(), forwardingOrigins)
