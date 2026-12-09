package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Circuit

object Extended {
    const val BRANCH_XOR = "branchXor"
    const val JUMP_OR = "jumpOr"
    const val TARGET_MUX = "targetMux"
}

private val removedLectureWires = wires(
    "alu.Zero" to "branchAnd.B",
    "branchAnd.Out" to "pcSrcMux.Select",
    "branchAdd.Sum" to "pcSrcMux.1",
).toSet()

private val addedWires = wires(
    "pcAdd4.Sum" to "memToRegMux.2",
    "immGen.Imm" to "memToRegMux.3",
    "alu.Zero" to "branchXor.A",
    "instructionMemory.Instruction[12]" to "branchXor.B",
    "branchXor.Out" to "branchAnd.B",
    "control.Jump" to "jumpOr.A",
    "branchAnd.Out" to "jumpOr.B",
    "jumpOr.Out" to "pcSrcMux.Select",
    "branchAdd.Sum" to "targetMux.0",
    "alu.ALU result" to "targetMux.1",
    "control.Jalr" to "targetMux.Select",
    "targetMux.Out" to "pcSrcMux.1",
)

/** The lecture datapath plus the Phase 2 additions: addi, bne, xor, lui, jal, jalr. */
fun extendedDatapath(): Circuit {
    val lecture = singleCycleDatapath()
    return Circuit(
        components = lecture.components + mapOf(
            SingleCycle.CONTROL to MainControl(MainControl.EXTENDED_TABLE, extended = true),
            SingleCycle.ALU_CONTROL to AluControl(AluControl.EXTENDED_TABLE),
            SingleCycle.INSTRUCTION_MEMORY to InstructionMemory(extended = true),
            SingleCycle.MEM_TO_REG_MUX to Mux(inputs = 4),
            Extended.BRANCH_XOR to XorGate(),
            Extended.JUMP_OR to OrGate(),
            Extended.TARGET_MUX to Mux(),
        ),
        wires = lectureWires.filter { it !in removedLectureWires } + addedWires,
    )
}
