package edu.uconn.cpubuilder.game.bench

import edu.uconn.cpubuilder.core.asm.AsmError
import edu.uconn.cpubuilder.core.asm.AssemblyResult
import edu.uconn.cpubuilder.core.asm.Program
import edu.uconn.cpubuilder.core.asm.assemble
import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.circuit.CircuitError
import edu.uconn.cpubuilder.core.cpu.CpuState
import edu.uconn.cpubuilder.core.cpu.Outcome
import edu.uconn.cpubuilder.core.cpu.ReferenceCpu
import edu.uconn.cpubuilder.core.isa.Format
import edu.uconn.cpubuilder.core.isa.Registers
import edu.uconn.cpubuilder.core.isa.decode
import edu.uconn.cpubuilder.core.isa.immediate
import edu.uconn.cpubuilder.core.machine.CircuitRun
import edu.uconn.cpubuilder.core.machine.MachineView
import edu.uconn.cpubuilder.core.machine.PipelineStatus
import edu.uconn.cpubuilder.core.machine.haltCycle
import edu.uconn.cpubuilder.core.machine.pipelineStatus
import edu.uconn.cpubuilder.game.level.Compare
import edu.uconn.cpubuilder.game.level.EncodeKind
import edu.uconn.cpubuilder.game.level.EncodeTask
import edu.uconn.cpubuilder.game.level.Level
import edu.uconn.cpubuilder.game.level.LevelKind
import edu.uconn.cpubuilder.game.level.parseNumber
import edu.uconn.cpubuilder.game.level.startState
import kotlinx.serialization.Serializable
import kotlin.math.abs

@Serializable
data class Score(val cycles: Int, val cpi: Double, val parts: Int)

sealed interface Difference {
    /** [actual] null means the circuit left the PC undefined. */
    data class Pc(val expected: Int, val actual: Int?) : Difference
    data class Register(val number: Int, val expected: Int, val actual: Int) : Difference
    data class MemoryWord(val address: Int, val expected: Int, val actual: Int) : Difference

    /** The level compares [what] but the board has no (single) such block. */
    data class MissingPart(val what: Compare) : Difference
}

sealed interface Verdict {
    data class Pass(val score: Score) : Verdict

    /**
     * [cycle] is the 0-based index of the instruction whose result was wrong. On a pipelined circuit the bench
     * judges only the final state: [atEnd] is true and [cycle] is the cycle the run halted in.
     */
    data class Fail(val test: String, val cycle: Int, val difference: Difference, val atEnd: Boolean = false) : Verdict
    data class WiringError(val errors: List<CircuitError>) : Verdict
    data class ProgramError(val errors: List<AsmError>) : Verdict
    data class NotAllowed(val line: Int, val mnemonic: String) : Verdict
    data class TooLong(val limit: Int, val actual: Int) : Verdict
    data class DidNotFinish(val test: String, val cycles: Int) : Verdict

    /** The program gave the right result but took [actual] cycles on [test]; the level allows [limit]. */
    data class TooSlow(val test: String, val limit: Int, val actual: Int) : Verdict
    data class TooManyParts(val limit: Int, val actual: Int) : Verdict

    /** The board has some but not exactly one of each pipeline register; the lists hold stage labels such as "IF/ID". */
    data class IncompletePipeline(val status: PipelineStatus.Incomplete) : Verdict
}

/** Runs a level's tests on a single-cycle or pipelined circuit and judges the result against the reference CPU. Levels must already pass `LevelLoader.validate`. */
object TestBench {
    fun run(level: Level, circuit: Circuit, playerProgram: String = ""): Verdict {
        val errors = circuit.check()
        if (errors.isNotEmpty()) return Verdict.WiringError(errors)
        if (level.kind == LevelKind.ENCODE) throw IllegalArgumentException("ENCODE levels have no circuit to run; use check")
        // PROGRAM levels run on a prebuilt board the player cannot change, so there is no part count to limit.
        if (level.kind != LevelKind.PROGRAM) {
            level.limits.maxParts?.let { if (circuit.components.size > it) return Verdict.TooManyParts(it, circuit.components.size) }
        }
        val pipeline = pipelineStatus(circuit)
        if (pipeline is PipelineStatus.Incomplete) return Verdict.IncompletePipeline(pipeline)
        return when (level.kind) {
            LevelKind.PROGRAM -> runProgram(level, circuit, playerProgram)
            else -> runInstructionByInstruction(level, circuit, pipeline)
        }
    }

    /**
     * TO_MACHINE: the answer is a 32-bit number, hex with or without `0x`, or binary with `0b`.
     * TO_ASSEMBLY: the answer must assemble at the task's address to exactly the prompt word. A branch or jump
     * answer ends in a label of the player's choosing; the bench defines that label at the prompt's target
     * address by surrounding the answer with `nop` lines, so any label name works.
     * IMMEDIATE: the answer is a decimal or `0x` hex number equal to the immediate the processor builds.
     */
    fun check(task: EncodeTask, answer: String): Boolean = when (task.kind) {
        EncodeKind.TO_MACHINE -> {
            val expected = (assemble(task.prompt, task.address) as AssemblyResult.Success).program.words.single().word
            parseNumber(answer, bareIsHex = true) == expected
        }
        EncodeKind.TO_ASSEMBLY -> assemblesTo(parseNumber(task.prompt, bareIsHex = true)!!, task.address, answer)
        EncodeKind.IMMEDIATE -> parseNumber(answer) == immediate(parseNumber(task.prompt, bareIsHex = true)!!)
    }
}

private fun score(cycles: Int, instructions: Int, circuit: Circuit) =
    Score(cycles, if (instructions == 0) 1.0 else cycles.toDouble() / instructions, circuit.components.size)

private fun assembleTrusted(source: String): Program = when (val result = assemble(source)) {
    is AssemblyResult.Success -> result.program
    is AssemblyResult.Failure -> error("level program does not assemble: ${result.errors}")
}

private fun runInstructionByInstruction(level: Level, circuit: Circuit, pipeline: PipelineStatus): Verdict {
    var cycles = 0
    var instructions = 0
    for (test in level.tests) {
        val program = assembleTrusted(test.program)
        val start = test.startState()
        val reference = ReferenceCpu.run(program, start, level.limits.maxCycles).states
        val run = CircuitRun(circuit, program, start)
        if (pipeline is PipelineStatus.Complete) {
            val compare = level.compare - Compare.PC
            missingPart(run[0].machine, compare)?.let { return Verdict.Fail(test.name, 0, it, atEnd = true) }
            val n = run.haltCycle(level.limits.maxCycles) ?: return Verdict.DidNotFinish(test.name, level.limits.maxCycles)
            difference(reference.last(), run[n].machine, compare)?.let { return Verdict.Fail(test.name, n, it, atEnd = true) }
            cycles += n
        } else {
            missingPart(run[0].machine, level.compare)?.let { return Verdict.Fail(test.name, 0, it) }
            for (i in 0 until reference.lastIndex) {
                difference(reference[i + 1], run[i + 1].machine, level.compare)?.let { return Verdict.Fail(test.name, i, it) }
            }
            cycles += reference.lastIndex
        }
        instructions += reference.lastIndex
    }
    return Verdict.Pass(score(cycles, instructions, circuit))
}

private fun runProgram(level: Level, circuit: Circuit, playerProgram: String): Verdict {
    val task = level.program!!
    val player = when (val result = assemble(playerProgram)) {
        is AssemblyResult.Success -> result.program
        is AssemblyResult.Failure -> return Verdict.ProgramError(result.errors)
    }
    if (task.allowed.isNotEmpty()) {
        val allowed = task.allowed.map(String::lowercase)
        player.words.firstOrNull { it.instruction.op.mnemonic !in allowed }
            ?.let { return Verdict.NotAllowed(it.line, it.instruction.op.mnemonic) }
    }
    task.maxInstructions?.let { if (player.words.size > it) return Verdict.TooLong(it, player.words.size) }

    val solution = assembleTrusted(task.solution)
    var cycles = 0
    var instructions = 0
    for (test in level.tests) {
        val start = test.startState()
        val run = CircuitRun(circuit, player, start)
        val n = run.haltCycle(level.limits.maxCycles) ?: return Verdict.DidNotFinish(test.name, level.limits.maxCycles)
        val expected = ReferenceCpu.run(solution, start, level.limits.maxCycles).states.last()
        finalDifference(expected, run[n].machine, task.checkRegisters, task.checkMemory)
            ?.let { return Verdict.Fail(test.name, n, it) }
        task.maxCycles?.let { if (n > it) return Verdict.TooSlow(test.name, it, n) }
        val executed = ReferenceCpu.run(player, start, level.limits.maxCycles)
        cycles += n
        instructions += if (executed.outcome == Outcome.Halted) executed.states.lastIndex else n
    }
    return Verdict.Pass(score(cycles, instructions, circuit))
}

private fun missingPart(view: MachineView, compare: List<Compare>): Difference? = when {
    Compare.PC in compare && view.pc == null -> Difference.MissingPart(Compare.PC)
    Compare.REGISTERS in compare && view.registers == null -> Difference.MissingPart(Compare.REGISTERS)
    Compare.MEMORY in compare && view.memory == null -> Difference.MissingPart(Compare.MEMORY)
    else -> null
}

private fun difference(expected: CpuState, actual: MachineView, compare: List<Compare>): Difference? {
    if (Compare.PC in compare && actual.pc != expected.pc) return Difference.Pc(expected.pc, actual.pc)
    if (Compare.REGISTERS in compare) {
        registerDifference(expected, actual, (0..31).toList())?.let { return it }
    }
    if (Compare.MEMORY in compare) {
        val addresses = expected.memory.words().keys + actual.memory!!.words().keys
        memoryDifference(expected, actual, addresses.sortedWith { a, b -> a.toUInt().compareTo(b.toUInt()) })?.let { return it }
    }
    return null
}

private fun finalDifference(expected: CpuState, actual: MachineView, registers: List<String>, memory: List<String>): Difference? {
    if (registers.isNotEmpty()) {
        if (actual.registers == null) return Difference.MissingPart(Compare.REGISTERS)
        registerDifference(expected, actual, registers.map { Registers.parse(it)!! })?.let { return it }
    }
    if (memory.isNotEmpty()) {
        if (actual.memory == null) return Difference.MissingPart(Compare.MEMORY)
        memoryDifference(expected, actual, memory.map { parseNumber(it)!! })?.let { return it }
    }
    return null
}

private fun registerDifference(expected: CpuState, actual: MachineView, numbers: List<Int>): Difference? =
    numbers.firstOrNull { expected.registers[it] != actual.registers!![it] }
        ?.let { Difference.Register(it, expected.registers[it], actual.registers!![it]) }

private fun memoryDifference(expected: CpuState, actual: MachineView, addresses: List<Int>): Difference? =
    addresses.firstOrNull { expected.memory.loadWord(it) != actual.memory!!.loadWord(it) }
        ?.let { Difference.MemoryWord(it, expected.memory.loadWord(it), actual.memory!!.loadWord(it)) }

private val labelAtEnd = Regex("([A-Za-z_][A-Za-z0-9_]*)\\s*$")

private fun assemblesTo(word: Int, address: Int, answer: String): Boolean {
    val line = answer.trim()
    if ('\n' in line) return false
    val format = decode(word)?.op?.format
    val label = if (format == Format.SB || format == Format.UJ) labelAtEnd.find(line.substringBefore('#').trimEnd())?.value else null
    if (label == null) {
        val program = (assemble(line, address) as? AssemblyResult.Success)?.program ?: return false
        return program.words.singleOrNull()?.word == word
    }
    val offset = immediate(word) / 4
    val answerIndex = if (offset >= 0) 0 else -offset
    val targetIndex = answerIndex + offset
    val lines = MutableList(abs(offset) + 1) { "nop" }
    lines[answerIndex] = line
    lines[targetIndex] = if (targetIndex == answerIndex) "$label: $line" else "$label: ${lines[targetIndex]}"
    val program = (assemble(lines.joinToString("\n"), address - 4 * answerIndex) as? AssemblyResult.Success)?.program
        ?: return false
    return program.words[answerIndex].word == word
}
