package edu.uconn.cpubuilder.core.asm

import edu.uconn.cpubuilder.core.asm.Slot.*
import edu.uconn.cpubuilder.core.isa.Format
import edu.uconn.cpubuilder.core.isa.Instruction
import edu.uconn.cpubuilder.core.isa.Op

internal enum class Slot(val label: String) {
    RD("rd"), RS1("rs1"), RS2("rs2"), RS("rs"),
    IMM("imm"), SHAMT("shamt"), IMM20("imm20"),
    LABEL("label"), MEM("imm(rs1)"),
}

internal enum class Reach(val what: String, val range: IntRange) {
    BRANCH("branch", -4096..4094),
    JUMP("jump", -1048576..1048574),
}

internal typealias Values = Map<Slot, Int>

private fun Values.of(slot: Slot) = getOrDefault(slot, 0)

internal class Form(
    val slots: List<Slot>,
    val reach: Reach = Reach.JUMP,
    val pseudo: Boolean = false,
    val build: (Values) -> Instruction,
) {
    val pattern = if (slots.isEmpty()) "no operands" else slots.joinToString(", ") { it.label }
}

private const val RA = 1

private fun form(op: Op, vararg slots: Slot, reach: Reach = Reach.JUMP) =
    Form(slots.toList(), reach) {
        Instruction(op, rd = it.of(RD), rs1 = it.of(RS1), rs2 = it.of(RS2), imm = it.of(IMM))
    }

private fun pseudo(vararg slots: Slot, build: (Values) -> Instruction) =
    Form(slots.toList(), pseudo = true, build = build)

private fun formsOf(op: Op): List<Form> =
    when {
        op == Op.JALR -> listOf(form(op, RD, RS1, IMM), form(op, RD, MEM))
        op == Op.JAL -> listOf(
            form(op, RD, LABEL),
            Form(listOf(LABEL)) { Instruction(op, rd = RA, imm = it.of(IMM)) },
        )
        op.isShiftImmediate -> listOf(form(op, RD, RS1, SHAMT))
        op.isLoad -> listOf(form(op, RD, MEM))
        else -> listOf(
            when (op.format) {
                Format.R -> form(op, RD, RS1, RS2)
                Format.I -> form(op, RD, RS1, IMM)
                Format.S -> form(op, RS2, MEM)
                Format.SB -> form(op, RS1, RS2, LABEL, reach = Reach.BRANCH)
                Format.U -> form(op, RD, IMM20)
                Format.UJ -> form(op, RD, LABEL)
            },
        )
    }

internal val syntax: Map<String, List<Form>> =
    Op.entries.associate { it.mnemonic to formsOf(it) } + mapOf(
        "nop" to listOf(pseudo { Instruction(Op.ADDI) }),
        "mv" to listOf(pseudo(RD, RS) { Instruction(Op.ADDI, rd = it.of(RD), rs1 = it.of(RS)) }),
        "neg" to listOf(pseudo(RD, RS) { Instruction(Op.SUB, rd = it.of(RD), rs2 = it.of(RS)) }),
        "not" to listOf(pseudo(RD, RS) { Instruction(Op.XORI, rd = it.of(RD), rs1 = it.of(RS), imm = -1) }),
        "li" to listOf(pseudo(RD, IMM) { Instruction(Op.ADDI, rd = it.of(RD), imm = it.of(IMM)) }),
        "j" to listOf(pseudo(LABEL) { Instruction(Op.JAL, imm = it.of(IMM)) }),
    )
