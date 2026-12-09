package edu.uconn.cpubuilder.core.asm

import edu.uconn.cpubuilder.core.isa.Instruction

data class AsmError(val line: Int, val message: String)

data class AssembledWord(
    val address: Int,
    val word: Int,
    val instruction: Instruction,
    val line: Int,
    val source: String,
    val isPseudo: Boolean,
)

data class Program(val baseAddress: Int, val words: List<AssembledWord>, val labels: Map<String, Int>)

sealed interface AssemblyResult {
    data class Success(val program: Program) : AssemblyResult
    data class Failure(val errors: List<AsmError>) : AssemblyResult
}
