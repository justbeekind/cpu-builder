package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.core.asm.AssemblyResult
import edu.uconn.cpubuilder.core.asm.assemble
import edu.uconn.cpubuilder.core.isa.Format
import edu.uconn.cpubuilder.core.isa.Instruction
import edu.uconn.cpubuilder.core.isa.decode
import edu.uconn.cpubuilder.core.isa.immediate
import edu.uconn.cpubuilder.game.level.EncodeKind
import edu.uconn.cpubuilder.game.level.EncodeTask
import edu.uconn.cpubuilder.game.level.parseNumber
import kotlin.math.abs

/** What is wrong with a wrong answer, without the answer. [field] names the first wrong part; machine-code answers mark it in the field breakdown. */
data class EncodeFeedback(val message: String, val field: String? = null)

private val labelAtEnd = Regex("([A-Za-z_][A-Za-z0-9_]*)\\s*$")

/** Null when [answer] is correct. */
fun explain(task: EncodeTask, answer: String): EncodeFeedback? = when (task.kind) {
    EncodeKind.TO_MACHINE -> explainMachine(task, answer)
    EncodeKind.TO_ASSEMBLY -> explainAssembly(task, answer)
    EncodeKind.IMMEDIATE -> explainImmediate(task, answer)
}

private fun explainMachine(task: EncodeTask, answer: String): EncodeFeedback? {
    val typed = parseNumber(answer, bareIsHex = true)
        ?: return EncodeFeedback("Enter the word as hex (0x…) or binary (0b…).")
    val expected = (assemble(task.prompt, task.address) as AssemblyResult.Success).program.words.single().word
    val field = fieldBreakdown(typed).parts.zip(fieldBreakdown(expected).parts).firstOrNull { (a, b) -> a.second != b.second }?.first?.first ?: return null
    return EncodeFeedback("$field does not match.", field)
}

private fun explainAssembly(task: EncodeTask, answer: String): EncodeFeedback? {
    val word = parseNumber(task.prompt, bareIsHex = true)!!
    val expected = decode(word) ?: return null
    val line = answer.trim()
    if (line.isEmpty()) return EncodeFeedback("Enter one instruction.")
    if ('\n' in line) return EncodeFeedback("Enter one instruction on one line.")
    val assembled = assembleAnswer(word, task.address, line)
    if (assembled is AssemblyResult.Failure) return EncodeFeedback("Does not assemble: ${assembled.errors.first().message}")
    val typed = decode((assembled as AssemblyResult.Success).program.words.first().word) ?: return EncodeFeedback("That is not an instruction.")
    val part = firstDifference(expected, typed, expected.op.format) ?: return null
    return EncodeFeedback("The $part does not match.")
}

private fun assembleAnswer(word: Int, address: Int, line: String): AssemblyResult {
    val format = decode(word)?.op?.format
    val label = if (format == Format.SB || format == Format.UJ) labelAtEnd.find(line.substringBefore('#').trimEnd())?.value else null
    if (label == null) return assemble(line, address)
    val offset = immediate(word) / 4
    val answerIndex = if (offset >= 0) 0 else -offset
    val targetIndex = answerIndex + offset
    val lines = MutableList(abs(offset) + 1) { "nop" }
    lines[answerIndex] = line
    lines[targetIndex] = if (targetIndex == answerIndex) "$label: $line" else "$label: ${lines[targetIndex]}"
    return when (val result = assemble(lines.joinToString("\n"), address - 4 * answerIndex)) {
        is AssemblyResult.Success -> AssemblyResult.Success(result.program.copy(words = listOf(result.program.words[answerIndex])))
        is AssemblyResult.Failure -> result
    }
}

private fun firstDifference(expected: Instruction, typed: Instruction, format: Format): String? {
    val parts = buildList {
        add("mnemonic" to (expected.op == typed.op))
        if (format != Format.S && format != Format.SB) add("rd" to (expected.rd == typed.rd))
        if (format != Format.U && format != Format.UJ) add("rs1" to (expected.rs1 == typed.rs1))
        if (format == Format.R || format == Format.S || format == Format.SB) add("rs2" to (expected.rs2 == typed.rs2))
        if (format != Format.R) add("immediate" to (expected.imm == typed.imm))
    }
    return parts.firstOrNull { !it.second }?.first
}

private fun explainImmediate(task: EncodeTask, answer: String): EncodeFeedback? {
    if (parseNumber(answer) == null) return EncodeFeedback("Enter a decimal number or 0x hex.")
    val word = parseNumber(task.prompt, bareIsHex = true)!!
    return if (parseNumber(answer) == immediate(word)) null else EncodeFeedback("That is not the immediate the processor builds. Check the sign and which bits it uses.")
}
