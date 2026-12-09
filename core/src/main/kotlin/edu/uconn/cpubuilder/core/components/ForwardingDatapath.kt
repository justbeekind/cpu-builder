package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Circuit

object Forwarding {
    const val FORWARD_A_MUX = "forwardAMux"
    const val FORWARD_B_MUX = "forwardBMux"
    const val FORWARD_M_MUX = "forwardMMux"
    const val FORWARDING_UNIT = "forwardingUnit"
    const val HAZARD_UNIT = "hazardUnit"
    const val FLUSH_OR = "flushOr"
    const val PC_WRITE_OR = "pcWriteOr"
}

private val replacedPipelineWires = wires(
    "idEx.Read data 1" to "alu.A",
    "idEx.Read data 2" to "aluSrcMux.0",
    "idEx.Read data 2" to "exMem.Read data 2 in",
    "exMem.Read data 2" to "dataMemory.Write data",
).toSet()

private val hazardWires = wires(
    // Fields the forwarding unit needs carried along.
    "ifId.Instruction[19-15]" to "idEx.Instruction[19-15] in",
    "ifId.Instruction[24-20]" to "idEx.Instruction[24-20] in",
    "idEx.Instruction[24-20]" to "exMem.Instruction[24-20] in",
    "exMem.MemRead" to "memWb.MemRead in",
    // ALU operand A: ID/EX, MEM/WB (write data), or EX/MEM.
    "idEx.Read data 1" to "forwardAMux.0",
    "memToRegMux.Out" to "forwardAMux.1",
    "exMem.ALU result" to "forwardAMux.2",
    "forwardingUnit.ForwardA" to "forwardAMux.Select",
    "forwardAMux.Out" to "alu.A",
    // Operand B, which is also the value a store writes.
    "idEx.Read data 2" to "forwardBMux.0",
    "memToRegMux.Out" to "forwardBMux.1",
    "exMem.ALU result" to "forwardBMux.2",
    "forwardingUnit.ForwardB" to "forwardBMux.Select",
    "forwardBMux.Out" to "aluSrcMux.0",
    "forwardBMux.Out" to "exMem.Read data 2 in",
    // Store data: EX/MEM, or the word a load just read (MEM/WB).
    "exMem.Read data 2" to "forwardMMux.0",
    "memWb.Read data" to "forwardMMux.1",
    "forwardingUnit.ForwardM" to "forwardMMux.Select",
    "forwardMMux.Out" to "dataMemory.Write data",
    "idEx.Instruction[19-15]" to "forwardingUnit.ID/EX.rs1",
    "idEx.Instruction[24-20]" to "forwardingUnit.ID/EX.rs2",
    "exMem.Instruction[11-7]" to "forwardingUnit.EX/MEM.rd",
    "exMem.RegWrite" to "forwardingUnit.EX/MEM.RegWrite",
    "exMem.MemRead" to "forwardingUnit.EX/MEM.MemRead",
    "exMem.Instruction[24-20]" to "forwardingUnit.EX/MEM.rs2",
    "memWb.Instruction[11-7]" to "forwardingUnit.MEM/WB.rd",
    "memWb.RegWrite" to "forwardingUnit.MEM/WB.RegWrite",
    "memWb.MemRead" to "forwardingUnit.MEM/WB.MemRead",
    // Load-use stall: hold PC and IF/ID, put a bubble in ID/EX.
    "idEx.MemRead" to "hazardUnit.ID/EX.MemRead",
    "idEx.Instruction[11-7]" to "hazardUnit.ID/EX.rd",
    "ifId.Instruction[19-15]" to "hazardUnit.IF/ID.rs1",
    "ifId.Instruction[24-20]" to "hazardUnit.IF/ID.rs2",
    "control.MemWrite" to "hazardUnit.MemWrite",
    "hazardUnit.IF/IDWrite" to "ifId.Write",
    // A taken branch must reach the PC even while a wrong-path instruction asks for a stall.
    "hazardUnit.PCWrite" to "pcWriteOr.A",
    "branchAnd.Out" to "pcWriteOr.B",
    "pcWriteOr.Out" to "pc.Write",
    // Taken branch (resolved in MEM): flush the three instructions behind it.
    "branchAnd.Out" to "ifId.Flush",
    "hazardUnit.Stall" to "flushOr.A",
    "branchAnd.Out" to "flushOr.B",
    "flushOr.Out" to "idEx.Flush",
    "branchAnd.Out" to "exMem.Flush",
)

/**
 * The five-stage pipeline with forwarding (lecture 3.6), load-use stalls, and a flush on taken
 * branches with predict-not-taken (lecture 3.7). It finishes every program with the same registers
 * and memory as the single-cycle processor.
 */
fun forwardingDatapath(): Circuit = Circuit(
    components = pipelinedDatapath().components + mapOf(
        SingleCycle.PC to Pc(hasWrite = true),
        Pipelined.IF_ID to PipelineRegister.ifId(hasWrite = true, hasFlush = true),
        Pipelined.ID_EX to PipelineRegister.idEx(hasFlush = true, forwarding = true),
        Pipelined.EX_MEM to PipelineRegister.exMem(hasFlush = true, forwarding = true),
        Pipelined.MEM_WB to PipelineRegister.memWb(forwarding = true),
        Forwarding.FORWARD_A_MUX to Mux(inputs = 4),
        Forwarding.FORWARD_B_MUX to Mux(inputs = 4),
        Forwarding.FORWARD_M_MUX to Mux(),
        Forwarding.FORWARDING_UNIT to ForwardingUnit(),
        Forwarding.HAZARD_UNIT to HazardUnit(),
        Forwarding.FLUSH_OR to OrGate(),
        Forwarding.PC_WRITE_OR to OrGate(),
    ),
    wires = pipelinedWires.filter { it !in replacedPipelineWires } + hazardWires,
)
