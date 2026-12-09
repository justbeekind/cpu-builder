package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire

object SingleCycle {
    const val PC = "pc"
    const val FOUR = "four"
    const val PC_ADD4 = "pcAdd4"
    const val INSTRUCTION_MEMORY = "instructionMemory"
    const val CONTROL = "control"
    const val REGISTERS = "registers"
    const val IMM_GEN = "immGen"
    const val ALU_SRC_MUX = "aluSrcMux"
    const val ALU_CONTROL = "aluControl"
    const val ALU = "alu"
    const val BRANCH_ADD = "branchAdd"
    const val BRANCH_AND = "branchAnd"
    const val PC_SRC_MUX = "pcSrcMux"
    const val DATA_MEMORY = "dataMemory"
    const val MEM_TO_REG_MUX = "memToRegMux"
}

private fun ref(text: String) = PortRef(text.substringBefore('.'), text.substringAfter('.'))

private fun wires(vararg pairs: Pair<String, String>) = pairs.map { (from, to) -> Wire(ref(from), ref(to)) }

fun singleCycleDatapath(): Circuit = Circuit(
    components = mapOf(
        SingleCycle.PC to Pc(),
        SingleCycle.FOUR to Constant(4),
        SingleCycle.PC_ADD4 to Adder(),
        SingleCycle.INSTRUCTION_MEMORY to InstructionMemory(),
        SingleCycle.CONTROL to MainControl(),
        SingleCycle.REGISTERS to RegisterFile(),
        SingleCycle.IMM_GEN to ImmGen(),
        SingleCycle.ALU_SRC_MUX to Mux(),
        SingleCycle.ALU_CONTROL to AluControl(),
        SingleCycle.ALU to Alu(),
        SingleCycle.BRANCH_ADD to Adder(),
        SingleCycle.BRANCH_AND to AndGate(),
        SingleCycle.PC_SRC_MUX to Mux(),
        SingleCycle.DATA_MEMORY to DataMemory(),
        SingleCycle.MEM_TO_REG_MUX to Mux(),
    ),
    wires = wires(
        "pc.Out" to "instructionMemory.Read address",
        "pc.Out" to "pcAdd4.A",
        "pc.Out" to "branchAdd.A",
        "four.Out" to "pcAdd4.B",
        "pcAdd4.Sum" to "pcSrcMux.0",
        "branchAdd.Sum" to "pcSrcMux.1",
        "pcSrcMux.Out" to "pc.In",
        "instructionMemory.Instruction[6-0]" to "control.Instruction[6-0]",
        "instructionMemory.Instruction[19-15]" to "registers.Read register 1",
        "instructionMemory.Instruction[24-20]" to "registers.Read register 2",
        "instructionMemory.Instruction[11-7]" to "registers.Write register",
        "instructionMemory.Instruction[31-0]" to "immGen.Instruction[31-0]",
        "instructionMemory.Instruction[30,14-12]" to "aluControl.Instruction[30,14-12]",
        "immGen.Imm" to "aluSrcMux.1",
        "immGen.Imm" to "branchAdd.B",
        "registers.Read data 1" to "alu.A",
        "registers.Read data 2" to "aluSrcMux.0",
        "registers.Read data 2" to "dataMemory.Write data",
        "aluSrcMux.Out" to "alu.B",
        "control.ALUSrc" to "aluSrcMux.Select",
        "control.ALUOp" to "aluControl.ALUOp",
        "aluControl.ALU operation" to "alu.ALU operation",
        "alu.ALU result" to "dataMemory.Address",
        "alu.ALU result" to "memToRegMux.0",
        "control.Branch" to "branchAnd.A",
        "alu.Zero" to "branchAnd.B",
        "branchAnd.Out" to "pcSrcMux.Select",
        "control.MemRead" to "dataMemory.MemRead",
        "control.MemWrite" to "dataMemory.MemWrite",
        "dataMemory.Read data" to "memToRegMux.1",
        "control.MemtoReg" to "memToRegMux.Select",
        "memToRegMux.Out" to "registers.Write data",
        "control.RegWrite" to "registers.RegWrite",
    ),
)
