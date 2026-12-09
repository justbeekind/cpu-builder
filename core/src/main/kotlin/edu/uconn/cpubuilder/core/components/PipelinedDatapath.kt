package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Circuit

object Pipelined {
    const val IF_ID = "ifId"
    const val ID_EX = "idEx"
    const val EX_MEM = "exMem"
    const val MEM_WB = "memWb"
}

internal val pipelinedWires = wires(
    // IF
    "pc.Out" to "instructionMemory.Read address",
    "pc.Out" to "pcAdd4.A",
    "four.Out" to "pcAdd4.B",
    "pcAdd4.Sum" to "pcSrcMux.0",
    "exMem.Branch target" to "pcSrcMux.1",
    "branchAnd.Out" to "pcSrcMux.Select",
    "pcSrcMux.Out" to "pc.In",
    "pc.Out" to "ifId.PC in",
    "instructionMemory.Instruction[6-0]" to "ifId.Instruction[6-0] in",
    "instructionMemory.Instruction[19-15]" to "ifId.Instruction[19-15] in",
    "instructionMemory.Instruction[24-20]" to "ifId.Instruction[24-20] in",
    "instructionMemory.Instruction[11-7]" to "ifId.Instruction[11-7] in",
    "instructionMemory.Instruction[31-0]" to "ifId.Instruction[31-0] in",
    "instructionMemory.Instruction[30,14-12]" to "ifId.Instruction[30,14-12] in",
    // ID
    "ifId.Instruction[6-0]" to "control.Instruction[6-0]",
    "ifId.Instruction[19-15]" to "registers.Read register 1",
    "ifId.Instruction[24-20]" to "registers.Read register 2",
    "ifId.Instruction[31-0]" to "immGen.Instruction[31-0]",
    "control.RegWrite" to "idEx.RegWrite in",
    "control.MemtoReg" to "idEx.MemtoReg in",
    "control.Branch" to "idEx.Branch in",
    "control.MemRead" to "idEx.MemRead in",
    "control.MemWrite" to "idEx.MemWrite in",
    "control.ALUOp" to "idEx.ALUOp in",
    "control.ALUSrc" to "idEx.ALUSrc in",
    "ifId.PC" to "idEx.PC in",
    "registers.Read data 1" to "idEx.Read data 1 in",
    "registers.Read data 2" to "idEx.Read data 2 in",
    "immGen.Imm" to "idEx.Imm in",
    "ifId.Instruction[30,14-12]" to "idEx.Instruction[30,14-12] in",
    "ifId.Instruction[11-7]" to "idEx.Instruction[11-7] in",
    // EX
    "idEx.PC" to "branchAdd.A",
    "idEx.Imm" to "branchAdd.B",
    "idEx.Read data 1" to "alu.A",
    "idEx.Read data 2" to "aluSrcMux.0",
    "idEx.Imm" to "aluSrcMux.1",
    "idEx.ALUSrc" to "aluSrcMux.Select",
    "aluSrcMux.Out" to "alu.B",
    "idEx.ALUOp" to "aluControl.ALUOp",
    "idEx.Instruction[30,14-12]" to "aluControl.Instruction[30,14-12]",
    "aluControl.ALU operation" to "alu.ALU operation",
    "idEx.RegWrite" to "exMem.RegWrite in",
    "idEx.MemtoReg" to "exMem.MemtoReg in",
    "idEx.Branch" to "exMem.Branch in",
    "idEx.MemRead" to "exMem.MemRead in",
    "idEx.MemWrite" to "exMem.MemWrite in",
    "branchAdd.Sum" to "exMem.Branch target in",
    "alu.Zero" to "exMem.Zero in",
    "alu.ALU result" to "exMem.ALU result in",
    "idEx.Read data 2" to "exMem.Read data 2 in",
    "idEx.Instruction[11-7]" to "exMem.Instruction[11-7] in",
    // MEM
    "exMem.Branch" to "branchAnd.A",
    "exMem.Zero" to "branchAnd.B",
    "exMem.ALU result" to "dataMemory.Address",
    "exMem.Read data 2" to "dataMemory.Write data",
    "exMem.MemRead" to "dataMemory.MemRead",
    "exMem.MemWrite" to "dataMemory.MemWrite",
    "exMem.RegWrite" to "memWb.RegWrite in",
    "exMem.MemtoReg" to "memWb.MemtoReg in",
    "dataMemory.Read data" to "memWb.Read data in",
    "exMem.ALU result" to "memWb.ALU result in",
    "exMem.Instruction[11-7]" to "memWb.Instruction[11-7] in",
    // WB
    "memWb.ALU result" to "memToRegMux.0",
    "memWb.Read data" to "memToRegMux.1",
    "memWb.MemtoReg" to "memToRegMux.Select",
    "memToRegMux.Out" to "registers.Write data",
    "memWb.Instruction[11-7]" to "registers.Write register",
    "memWb.RegWrite" to "registers.RegWrite",
)

/**
 * The five-stage pipeline of lecture 3.4 with no hazard logic: dependent instructions read stale
 * values, and a taken branch (resolved in MEM) lets the three instructions behind it run.
 */
fun pipelinedDatapath(): Circuit = Circuit(
    components = singleCycleDatapath().components + mapOf(
        SingleCycle.REGISTERS to RegisterFile(writeFirst = true),
        Pipelined.IF_ID to PipelineRegister.ifId(),
        Pipelined.ID_EX to PipelineRegister.idEx(),
        Pipelined.EX_MEM to PipelineRegister.exMem(),
        Pipelined.MEM_WB to PipelineRegister.memWb(),
    ),
    wires = pipelinedWires,
)
