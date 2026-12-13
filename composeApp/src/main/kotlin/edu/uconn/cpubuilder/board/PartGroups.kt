package edu.uconn.cpubuilder.board

import edu.uconn.cpubuilder.core.components.PartType

const val CONTROL_GROUP = "CONTROL"
const val OTHER_GROUP = "OTHER"

private val groups: List<Pair<String, List<String>>> = listOf(
    "STATE" to listOf("Pc", "PcStall", "RegisterFile", "RegisterFileWriteFirst", "InstructionMemory", "InstructionMemoryExtended", "DataMemory"),
    "ARITHMETIC" to listOf("Adder", "Alu", "Constant", "ImmGen"),
    "ROUTING" to listOf("Mux", "Mux4"),
    "LOGIC" to listOf("AndGate", "OrGate", "XorGate"),
    CONTROL_GROUP to listOf("MainControl", "MainControlExtended", "AluControl", "AluControlExtended"),
    "PIPELINE" to listOf(
        "IfId", "IfIdStall", "IdEx", "IdExForwarding", "ExMem", "ExMemForwarding", "MemWb", "MemWbForwarding",
        "ForwardingUnit", "HazardUnit",
    ),
)

private val labelOverrides = mapOf(
    "MainControlExtended" to "Control (extended)",
    "InstructionMemoryExtended" to "Instruction memory (extended)",
)

/** [parts] split into the parts list's groups, in group order and then table order; groups with no parts are dropped and unknown parts go last under OTHER. */
fun groupedParts(parts: List<PartType>): List<Pair<String, List<PartType>>> {
    val byName = parts.associateBy { it.name }
    val known = groups.flatMap { it.second }.toSet()
    val named = groups.map { (group, names) -> group to names.mapNotNull(byName::get) }
    val other = OTHER_GROUP to parts.filter { it.name !in known }
    return (named + other).filter { it.second.isNotEmpty() }
}

fun partLabel(part: PartType, shapeName: String): String = labelOverrides[part.name] ?: part.displayName ?: shapeName

/** Parts that are a variant of another part: the parts list shows them as a short indented line under it. Maps the variant to its parent and its short name. */
private val variants = mapOf(
    "PcStall" to ("Pc" to "with Write"),
    "RegisterFileWriteFirst" to ("RegisterFile" to "write first"),
    "InstructionMemoryExtended" to ("InstructionMemory" to "extended (bne)"),
    "MainControlExtended" to ("MainControl" to "extended (addi, lui, jal, jalr)"),
    "AluControlExtended" to ("AluControl" to "extended (xor)"),
    "IfIdStall" to ("IfId" to "stall and flush"),
    "IdExForwarding" to ("IdEx" to "flush, forwarding"),
    "ExMemForwarding" to ("ExMem" to "flush, forwarding"),
    "MemWbForwarding" to ("MemWb" to "forwarding"),
)

/** The short name [part] shows as an indented line under its parent, or null when it is not a variant or its parent is not among [shown]. */
fun variantLabel(part: PartType, shown: Collection<PartType>): String? =
    variants[part.name]?.takeIf { (parent, _) -> shown.any { it.name == parent } }?.second
