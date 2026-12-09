package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Component

/** [name] is the unique catalog key; it can differ from the created component's `type`. [displayName] overrides the shape's name in the parts list. */
data class PartType(val name: String, val create: () -> Component<*>, val displayName: String? = null)

object Catalog {
    val parts: List<PartType> = listOf(
        PartType("Pc", ::Pc),
        PartType("Adder", ::Adder),
        PartType("Constant", { Constant(4) }),
        PartType("Mux", { Mux() }),
        PartType("Mux4", { Mux(inputs = 4) }),
        PartType("AndGate", ::AndGate),
        PartType("OrGate", ::OrGate),
        PartType("XorGate", ::XorGate),
        PartType("RegisterFile", ::RegisterFile),
        PartType("Alu", ::Alu),
        PartType("AluControl", { AluControl() }),
        PartType("AluControlExtended", { AluControl(AluControl.EXTENDED_TABLE) }, "ALU control (extended)"),
        PartType("MainControl", { MainControl() }),
        PartType("MainControlExtended", { MainControl(MainControl.EXTENDED_TABLE, extended = true) }),
        PartType("ImmGen", ::ImmGen),
        PartType("InstructionMemory", { InstructionMemory() }),
        PartType("InstructionMemoryExtended", { InstructionMemory(extended = true) }),
        PartType("DataMemory", ::DataMemory),
        PartType("IfId", { PipelineRegister.ifId() }),
        PartType("IdEx", { PipelineRegister.idEx() }),
        PartType("ExMem", { PipelineRegister.exMem() }),
        PartType("MemWb", { PipelineRegister.memWb() }),
        PartType("IfIdStall", { PipelineRegister.ifId(hasWrite = true, hasFlush = true) }, "IF/ID (stall and flush)"),
        PartType("IdExForwarding", { PipelineRegister.idEx(hasFlush = true, forwarding = true) }, "ID/EX (flush, forwarding)"),
        PartType("ExMemForwarding", { PipelineRegister.exMem(hasFlush = true, forwarding = true) }, "EX/MEM (flush, forwarding)"),
        PartType("MemWbForwarding", { PipelineRegister.memWb(forwarding = true) }, "MEM/WB (forwarding)"),
        PartType("PcStall", { Pc(hasWrite = true) }, "PC (with Write)"),
        PartType("RegisterFileWriteFirst", { RegisterFile(writeFirst = true) }, "Registers (write first)"),
        PartType("ForwardingUnit", ::ForwardingUnit),
        PartType("HazardUnit", ::HazardUnit),
    )

    fun create(name: String): Component<*>? = parts.find { it.name == name }?.create?.invoke()
}
