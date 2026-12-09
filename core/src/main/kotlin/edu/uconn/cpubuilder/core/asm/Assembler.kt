package edu.uconn.cpubuilder.core.asm

import edu.uconn.cpubuilder.core.isa.Instruction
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

private fun memoryOffset(mem: Operand.Mem): Int {
    val offset = mem.offset ?: throw AsmException("missing offset: write `0(${mem.base})`")
    if (Registers.parse(offset) != null) throw AsmException("offset must be a number, not register `$offset`")
    return immediate12(offset)
}

private fun labelOffset(name: String, reach: Reach, address: Int, labels: Map<String, Int>): Int {
    val target = labels[name] ?: throw AsmException("undefined label `$name`")
    val offset = target - address
    if (offset !in reach.range) throw AsmException("${reach.what} target `$name` is too far (offset $offset)")
    return offset
}

private fun matches(form: Form, ops: List<Operand>) =
    form.slots.size == ops.size && form.slots.zip(ops).all { (slot, op) ->
        when (slot) {
            Slot.MEM -> op is Operand.Mem
            Slot.LABEL -> op is Operand.Plain && isIdentifier(op.text)
            else -> op is Operand.Plain
        }
    }

private fun read(slot: Slot, operand: Operand, form: Form, address: Int, labels: Map<String, Int>, into: MutableMap<Slot, Int>) {
    if (operand is Operand.Mem) {
        into[Slot.IMM] = memoryOffset(operand)
        into[Slot.RS1] = register(operand.base)
        return
    }
    val text = (operand as Operand.Plain).text
    when (slot) {
        Slot.RD, Slot.RS1, Slot.RS2, Slot.RS -> into[slot] = register(text)
        Slot.IMM -> into[Slot.IMM] = immediate12(text)
        Slot.SHAMT -> into[Slot.IMM] = shiftAmount(text)
        Slot.IMM20 -> into[Slot.IMM] = upperImmediate(text)
        Slot.LABEL -> into[Slot.IMM] = labelOffset(text, form.reach, address, labels)
        Slot.MEM -> error("MEM slot requires a memory operand")
    }
}

private fun build(
    written: String,
    ops: List<Operand>,
    address: Int,
    labels: Map<String, Int>,
): Pair<Instruction, Boolean> {
    val mnemonic = written.lowercase()
    val forms = syntax[mnemonic] ?: throw AsmException("unknown instruction `$written`")
    val form = forms.firstOrNull { matches(it, ops) }
        ?: throw AsmException("`$mnemonic` expects: ${forms.first().pattern}")
    val values = HashMap<Slot, Int>()
    form.slots.zip(ops).forEach { (slot, operand) -> read(slot, operand, form, address, labels, values) }
    return form.build(values) to form.pseudo
}
