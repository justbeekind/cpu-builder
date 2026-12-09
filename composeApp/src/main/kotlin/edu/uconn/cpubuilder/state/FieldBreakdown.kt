package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.core.isa.fields

/** The six raw fields of a 32-bit instruction word, each as a binary string of its width. */
data class FieldBreakdown(val funct7: String, val rs2: String, val rs1: String, val funct3: String, val rd: String, val opcode: String) {
    val parts get() = listOf("funct7" to funct7, "rs2" to rs2, "rs1" to rs1, "funct3" to funct3, "rd" to rd, "opcode" to opcode)
}

private val hexDigits = Regex("[0-9a-fA-F]{1,8}")
private val binaryDigits = Regex("[01]{1,32}")

/** A machine-code answer as the test bench reads it: hex with or without `0x`, or binary with `0b`; spaces and underscores are ignored. */
private fun parseWord(text: String): Int? {
    val clean = text.filterNot { it == '_' || it.isWhitespace() }
    return when {
        clean.startsWith("0x", ignoreCase = true) -> clean.substring(2).takeIf(hexDigits::matches)?.toLong(16)?.toInt()
        clean.startsWith("0b", ignoreCase = true) -> clean.substring(2).takeIf(binaryDigits::matches)?.toLong(2)?.toInt()
        else -> clean.takeIf(hexDigits::matches)?.toLong(16)?.toInt()
    }
}

/** The fields of the word the player typed, or null while the text is not a number. */
fun fieldBreakdown(text: String): FieldBreakdown? {
    val f = fields(parseWord(text) ?: return null)
    fun bits(value: Int, width: Int) = value.toString(2).padStart(width, '0')
    return FieldBreakdown(bits(f.funct7, 7), bits(f.rs2, 5), bits(f.rs1, 5), bits(f.funct3, 3), bits(f.rd, 5), bits(f.opcode, 7))
}
