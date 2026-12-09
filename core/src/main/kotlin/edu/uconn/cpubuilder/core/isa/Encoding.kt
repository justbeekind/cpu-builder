package edu.uconn.cpubuilder.core.isa

data class Fields(
    val opcode: Int,
    val rd: Int,
    val funct3: Int,
    val rs1: Int,
    val rs2: Int,
    val funct7: Int,
)

fun fields(word: Int): Fields = Fields(
    opcode = word and 0x7F,
    rd = (word ushr 7) and 0x1F,
    funct3 = (word ushr 12) and 0x7,
    rs1 = (word ushr 15) and 0x1F,
    rs2 = (word ushr 20) and 0x1F,
    funct7 = (word ushr 25) and 0x7F,
)

fun encode(instruction: Instruction): Int {
    val op = instruction.op
    val rd = instruction.rd and 0x1F
    val rs1 = instruction.rs1 and 0x1F
    val rs2 = instruction.rs2 and 0x1F
    val imm = instruction.imm
    val low = op.opcode or (op.funct3 shl 12)
    return when (op.format) {
        Format.R -> low or (rd shl 7) or (rs1 shl 15) or (rs2 shl 20) or (op.funct7 shl 25)
        Format.I -> {
            val field = if (op.isShiftImmediate) (op.funct7 shl 5) or (imm and 0x1F) else imm and 0xFFF
            low or (rd shl 7) or (rs1 shl 15) or (field shl 20)
        }
        Format.S -> low or ((imm and 0x1F) shl 7) or (rs1 shl 15) or (rs2 shl 20) or (((imm shr 5) and 0x7F) shl 25)
        Format.SB -> low or
            (((imm shr 11) and 1) shl 7) or
            (((imm shr 1) and 0xF) shl 8) or
            (rs1 shl 15) or (rs2 shl 20) or
            (((imm shr 5) and 0x3F) shl 25) or
            (((imm shr 12) and 1) shl 31)
        Format.U -> op.opcode or (rd shl 7) or (imm and 0xFFFFF000.toInt())
        Format.UJ -> op.opcode or (rd shl 7) or
            (imm and 0xFF000) or
            (((imm shr 11) and 1) shl 20) or
            (((imm shr 1) and 0x3FF) shl 21) or
            (((imm shr 20) and 1) shl 31)
    }
}

private fun formatOf(opcode: Int): Format? = when (opcode) {
    0x33 -> Format.R
    0x13, 0x03, 0x67 -> Format.I
    0x23 -> Format.S
    0x63 -> Format.SB
    0x37, 0x17 -> Format.U
    0x6F -> Format.UJ
    else -> null
}

fun immediate(word: Int): Int = when (formatOf(word and 0x7F)) {
    Format.I -> word shr 20
    Format.S -> ((word shr 25) shl 5) or ((word shr 7) and 0x1F)
    Format.SB -> ((word shr 31) shl 12) or
        (((word shr 7) and 1) shl 11) or
        (((word shr 25) and 0x3F) shl 5) or
        (((word shr 8) and 0xF) shl 1)
    Format.U -> word and 0xFFFFF000.toInt()
    Format.UJ -> ((word shr 31) shl 20) or
        (word and 0xFF000) or
        (((word shr 20) and 1) shl 11) or
        (((word shr 21) and 0x3FF) shl 1)
    Format.R, null -> 0
}

fun decode(word: Int): Instruction? {
    val f = fields(word)
    val op = Op.entries.firstOrNull {
        it.opcode == f.opcode &&
            (it.format == Format.U || it.format == Format.UJ || it.funct3 == f.funct3) &&
            (!(it.format == Format.R || it.isShiftImmediate) || it.funct7 == f.funct7)
    } ?: return null
    return when (op.format) {
        Format.R -> Instruction(op, rd = f.rd, rs1 = f.rs1, rs2 = f.rs2)
        Format.I -> Instruction(op, rd = f.rd, rs1 = f.rs1, imm = if (op.isShiftImmediate) f.rs2 else immediate(word))
        Format.S, Format.SB -> Instruction(op, rs1 = f.rs1, rs2 = f.rs2, imm = immediate(word))
        Format.U, Format.UJ -> Instruction(op, rd = f.rd, imm = immediate(word))
    }
}
