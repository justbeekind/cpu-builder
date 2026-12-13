package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.core.isa.fields
import edu.uconn.cpubuilder.game.level.parseNumber

/** The six raw fields of a 32-bit instruction word, each as a binary string of its width. */
data class FieldBreakdown(val funct7: String, val rs2: String, val rs1: String, val funct3: String, val rd: String, val opcode: String) {
    val parts get() = listOf("funct7" to funct7, "rs2" to rs2, "rs1" to rs1, "funct3" to funct3, "rd" to rd, "opcode" to opcode)
}

/** The fields of the word the player typed, or null while the text is not a number. */
fun fieldBreakdown(text: String): FieldBreakdown? = parseNumber(text, bareIsHex = true)?.let { fieldBreakdown(it) }

fun fieldBreakdown(word: Int): FieldBreakdown {
    val f = fields(word)
    fun bits(value: Int, width: Int) = value.toString(2).padStart(width, '0')
    return FieldBreakdown(bits(f.funct7, 7), bits(f.rs2, 5), bits(f.rs1, 5), bits(f.funct3, 3), bits(f.rd, 5), bits(f.opcode, 7))
}
