package edu.uconn.cpubuilder.core.asm

import edu.uconn.cpubuilder.core.isa.Format
import edu.uconn.cpubuilder.core.isa.Instruction
import edu.uconn.cpubuilder.core.isa.Op
import edu.uconn.cpubuilder.core.isa.Registers
import edu.uconn.cpubuilder.core.isa.encode

fun assemble(source: String, baseAddress: Int = 0): AssemblyResult {
    val errors = sortedMapOf<Int, AsmError>()
    val labels = LinkedHashMap<String, Int>()
    val statements = mutableListOf<Statement>()

    source.lines().forEachIndexed { index, text ->
        val lineNumber = index + 1
        val statement = try {
            parseLine(lineNumber, text)
        } catch (e: AsmException) {
            errors.putIfAbsent(lineNumber, AsmError(lineNumber, e.message))
            return@forEachIndexed
        }
        for (label in statement.labels) {
            if (label in labels) {
                errors.putIfAbsent(lineNumber, AsmError(lineNumber, "duplicate label `$label`"))
            } else {
                labels[label] = baseAddress + 4 * statements.size
            }
        }
        if (statement.mnemonic != null) statements += statement
    }

    val words = mutableListOf<AssembledWord>()
    statements.forEachIndexed { index, statement ->
        val address = baseAddress + 4 * index
        try {
            val (instruction, isPseudo) = build(statement.mnemonic!!, statement.operands, address, labels)
            words += AssembledWord(address, encode(instruction), instruction, statement.line, statement.source, isPseudo)
        } catch (e: AsmException) {
            errors.putIfAbsent(statement.line, AsmError(statement.line, e.message))
        }
    }

    return if (errors.isEmpty()) {
        AssemblyResult.Success(Program(baseAddress, words, labels))
    } else {
        AssemblyResult.Failure(errors.values.toList())
    }
}

private fun shapeError(mnemonic: String, pattern: String) =
    AsmException("`$mnemonic` expects: $pattern")

private fun plains(mnemonic: String, pattern: String, ops: List<Operand>, count: Int): List<String> {
    if (ops.size != count || ops.any { it !is Operand.Plain }) throw shapeError(mnemonic, pattern)
    return ops.map { (it as Operand.Plain).text }
}

private fun register(text: String): Int =
    Registers.parse(text) ?: throw AsmException("unknown register `$text`")

private val hexLiteral = Regex("0[xX][0-9a-fA-F]{1,8}")
private val decimalLiteral = Regex("[+-]?[0-9]+")

private fun parseNumber(text: String): Long? = when {
    text.length == 3 && text[0] == '\'' && text[2] == '\'' -> text[1].code.toLong()
    hexLiteral.matches(text) -> text.substring(2).toLong(16).toInt().toLong()
    decimalLiteral.matches(text) -> text.toLongOrNull() ?: Long.MAX_VALUE
    else -> null
}

private fun immediate12(text: String): Int {
    val value = parseNumber(text) ?: throw AsmException("invalid immediate `$text`")
    if (value !in -2048..2047) throw AsmException("immediate `$text` is out of range (-2048 to 2047)")
    return value.toInt()
}

private fun shiftAmount(text: String): Int {
    val value = parseNumber(text) ?: throw AsmException("invalid shift amount `$text`")
    if (value !in 0..31) throw AsmException("shift amount `$text` is out of range (0 to 31)")
    return value.toInt()
}

private fun upperImmediate(text: String): Int {
    val value = parseNumber(text) ?: throw AsmException("invalid immediate `$text`")
    if (value !in 0..0xFFFFF) throw AsmException("immediate `$text` is out of range (0 to 0xFFFFF)")
    return value.toInt() shl 12
}

private fun memory(mem: Operand.Mem): Pair<Int, Int> {
    val offset = mem.offset ?: throw AsmException("missing offset: write `0(${mem.base})`")
    if (Registers.parse(offset) != null) throw AsmException("offset must be a number, not register `$offset`")
    val imm = immediate12(offset)
    return imm to register(mem.base)
}

private fun labelOffset(
    mnemonic: String,
    pattern: String,
    name: String,
    address: Int,
    labels: Map<String, Int>,
    min: Int,
    max: Int,
    what: String,
): Int {
    if (!isIdentifier(name)) throw shapeError(mnemonic, pattern)
    val target = labels[name] ?: throw AsmException("undefined label `$name`")
    val offset = target - address
    if (offset !in min..max) throw AsmException("$what target `$name` is too far (offset $offset)")
    return offset
}

private fun build(
    written: String,
    ops: List<Operand>,
    address: Int,
    labels: Map<String, Int>,
): Pair<Instruction, Boolean> {
    val m = written.lowercase()
    when (m) {
        "nop" -> {
            plains(m, "no operands", ops, 0)
            return Instruction(Op.ADDI) to true
        }
        "mv", "neg", "not" -> {
            val (rd, rs) = plains(m, "rd, rs", ops, 2)
            val instruction = when (m) {
                "mv" -> Instruction(Op.ADDI, rd = register(rd), rs1 = register(rs))
                "neg" -> Instruction(Op.SUB, rd = register(rd), rs2 = register(rs))
                else -> Instruction(Op.XORI, rd = register(rd), rs1 = register(rs), imm = -1)
            }
            return instruction to true
        }
        "li" -> {
            val (rd, imm) = plains(m, "rd, imm", ops, 2)
            return Instruction(Op.ADDI, rd = register(rd), imm = immediate12(imm)) to true
        }
        "j" -> {
            val (target) = plains(m, "label", ops, 1)
            val offset = labelOffset(m, "label", target, address, labels, -1048576, 1048574, "jump")
            return Instruction(Op.JAL, imm = offset) to true
        }
    }

    val op = Op.fromMnemonic(m) ?: throw AsmException("unknown instruction `$written`")
    val instruction = when {
        op.format == Format.R -> {
            val (rd, rs1, rs2) = plains(m, "rd, rs1, rs2", ops, 3)
            Instruction(op, rd = register(rd), rs1 = register(rs1), rs2 = register(rs2))
        }
        op.isShiftImmediate -> {
            val (rd, rs1, shamt) = plains(m, "rd, rs1, shamt", ops, 3)
            Instruction(op, rd = register(rd), rs1 = register(rs1), imm = shiftAmount(shamt))
        }
        op == Op.JALR && ops.size == 2 -> {
            val mem = ops[1] as? Operand.Mem ?: throw shapeError(m, "rd, rs1, imm")
            val rd = (ops[0] as? Operand.Plain)?.text ?: throw shapeError(m, "rd, rs1, imm")
            val rdNumber = register(rd)
            val (imm, rs1) = memory(mem)
            Instruction(op, rd = rdNumber, rs1 = rs1, imm = imm)
        }
        op.format == Format.I && op.opcode == 0x03 -> {
            val pattern = "rd, imm(rs1)"
            val mem = ops.getOrNull(1) as? Operand.Mem
            val rd = (ops.getOrNull(0) as? Operand.Plain)?.text
            if (ops.size != 2 || mem == null || rd == null) throw shapeError(m, pattern)
            val rdNumber = register(rd)
            val (imm, rs1) = memory(mem)
            Instruction(op, rd = rdNumber, rs1 = rs1, imm = imm)
        }
        op.format == Format.I -> {
            val (rd, rs1, imm) = plains(m, "rd, rs1, imm", ops, 3)
            Instruction(op, rd = register(rd), rs1 = register(rs1), imm = immediate12(imm))
        }
        op.format == Format.S -> {
            val mem = ops.getOrNull(1) as? Operand.Mem
            val rs2 = (ops.getOrNull(0) as? Operand.Plain)?.text
            if (ops.size != 2 || mem == null || rs2 == null) throw shapeError(m, "rs2, imm(rs1)")
            val rs2Number = register(rs2)
            val (imm, rs1) = memory(mem)
            Instruction(op, rs1 = rs1, rs2 = rs2Number, imm = imm)
        }
        op.format == Format.SB -> {
            val pattern = "rs1, rs2, label"
            val (rs1, rs2, target) = plains(m, pattern, ops, 3)
            val offset = labelOffset(m, pattern, target, address, labels, -4096, 4094, "branch")
            Instruction(op, rs1 = register(rs1), rs2 = register(rs2), imm = offset)
        }
        op.format == Format.U -> {
            val (rd, imm) = plains(m, "rd, imm20", ops, 2)
            Instruction(op, rd = register(rd), imm = upperImmediate(imm))
        }
        else -> {
            val pattern = "rd, label"
            val (rd, target) = if (ops.size == 1) {
                listOf("ra") + plains(m, pattern, ops, 1)
            } else {
                plains(m, pattern, ops, 2)
            }
            val offset = labelOffset(m, pattern, target, address, labels, -1048576, 1048574, "jump")
            Instruction(op, rd = register(rd), imm = offset)
        }
    }
    return instruction to false
}
