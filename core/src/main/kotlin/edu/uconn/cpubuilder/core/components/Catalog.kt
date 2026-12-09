package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Component

data class PartType(val type: String, val create: () -> Component<*>)

object Catalog {
    val parts: List<PartType> = listOf(
        PartType("Pc", ::Pc),
        PartType("Adder", ::Adder),
        PartType("Constant") { Constant(4) },
        PartType("Mux") { Mux() },
        PartType("AndGate", ::AndGate),
        PartType("RegisterFile", ::RegisterFile),
        PartType("Alu", ::Alu),
        PartType("AluControl") { AluControl() },
        PartType("MainControl") { MainControl() },
        PartType("ImmGen", ::ImmGen),
        PartType("InstructionMemory", ::InstructionMemory),
        PartType("DataMemory", ::DataMemory),
    )

    fun create(type: String): Component<*>? = parts.find { it.type == type }?.create?.invoke()
}
