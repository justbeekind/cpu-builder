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
    )

    fun create(name: String): Component<*>? = parts.find { it.name == name }?.create?.invoke()
}
