package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.core.asm.AssemblyResult
import edu.uconn.cpubuilder.core.asm.assemble
import edu.uconn.cpubuilder.core.circuit.CircuitError
import edu.uconn.cpubuilder.core.cpu.ReferenceCpu
import edu.uconn.cpubuilder.core.isa.Registers
import edu.uconn.cpubuilder.core.machine.PipelineStatus
import edu.uconn.cpubuilder.game.bench.Difference
import edu.uconn.cpubuilder.game.bench.Verdict
import edu.uconn.cpubuilder.game.level.Compare
import edu.uconn.cpubuilder.game.level.Level
import edu.uconn.cpubuilder.game.level.LevelKind
import edu.uconn.cpubuilder.game.level.startState
import java.util.Locale

fun wiringErrorText(error: CircuitError): String = "Wiring error: " + when (error) {
    is CircuitError.CombinationalLoop ->
        "these outputs feed each other with no register in between: " + error.path.joinToString(" → ") + " → …"
    is CircuitError.WidthMismatch ->
        "${error.wire.from} is ${error.fromWidth} bits wide but ${error.wire.to} takes ${error.toWidth} bits."
    is CircuitError.MultipleDrivers ->
        "${error.input} is driven by more than one output: " + error.drivers.joinToString(", ")
    is CircuitError.UnknownPort -> "${error.ref} is not a port on this board."
}

private fun hex(value: Int) = "0x%08X".format(value)

private fun count(n: Int, noun: String) = "$n $noun" + if (n == 1) "" else "s"

/** The verdict in plain language, for the contract panel. */
fun describe(verdict: Verdict, level: Level): String = when (verdict) {
    is Verdict.Pass -> {
        val score = verdict.score
        val tests = if (level.tests.size == 1) "The test passes." else "All ${level.tests.size} tests pass."
        "$tests ${count(score.cycles, "cycle")}, CPI ${String.format(Locale.ROOT, "%.2f", score.cpi)}, ${count(score.parts, "part")}."
    }
    is Verdict.Fail -> when (verdict.difference) {
        is Difference.MissingPart -> differenceText(verdict.difference)
        else -> "Test \"${verdict.test}\": ${whereText(verdict, level)} ${differenceText(verdict.difference)}"
    }
    is Verdict.WiringError -> wiringErrorText(verdict.errors.first())
    is Verdict.ProgramError -> verdict.errors.first().let { "Line ${it.line}: ${it.message}" }
    is Verdict.NotAllowed -> "`${verdict.mnemonic}` is not allowed in this level (line ${verdict.line})."
    is Verdict.TooLong -> "Your program is ${count(verdict.actual, "instruction")} long; the limit is ${verdict.limit}."
    is Verdict.DidNotFinish -> "Test \"${verdict.test}\" was still running after ${count(verdict.cycles, "cycle")}."
    is Verdict.TooSlow ->
        "Test \"${verdict.test}\": the program is correct but took ${count(verdict.actual, "cycle")}; the limit is ${verdict.limit}."
    is Verdict.TooManyParts -> "This board uses ${count(verdict.actual, "part")}; the limit for this level is ${verdict.limit}."
    is Verdict.IncompletePipeline -> incompletePipelineText(verdict)
}

/** The same sentence for a board being run in the sandbox or a level. */
fun describe(status: PipelineStatus.Incomplete): String =
    incompletePipelineText(Verdict.IncompletePipeline(status.missing.map { it.label }, status.duplicated.map { it.label }))

private fun incompletePipelineText(verdict: Verdict.IncompletePipeline): String {
    val details = listOfNotNull(
        verdict.missing.takeIf { it.isNotEmpty() }?.let { "Missing: ${it.joinToString(", ")}." },
        verdict.duplicated.takeIf { it.isNotEmpty() }?.let { stages ->
            stages.joinToString(" ") { "There are two $it registers." }
        },
    )
    return (listOf("The pipeline needs exactly one IF/ID, ID/EX, EX/MEM and MEM/WB register.") + details).joinToString(" ")
}

private fun whereText(fail: Verdict.Fail, level: Level): String {
    if (level.kind == LevelKind.PROGRAM) return "at the end of the program"
    if (fail.atEnd) return "when the program finished"
    val test = level.tests.first { it.name == fail.test }
    val program = (assemble(test.program) as AssemblyResult.Success).program
    val pc = ReferenceCpu.run(program, test.startState(), level.limits.maxCycles).states.getOrNull(fail.cycle)?.pc
    val source = program.words.firstOrNull { it.address == pc }?.source?.trim()
    return "after instruction ${fail.cycle + 1}" + (source?.let { " ($it)" } ?: "")
}

private fun differenceText(difference: Difference): String = when (difference) {
    is Difference.Pc ->
        "the PC should be ${hex(difference.expected)} but it is ${difference.actual?.let(::hex) ?: "undefined"}."
    is Difference.Register ->
        "register ${Registers.abiName(difference.number)} (x${difference.number}) should be ${hex(difference.expected)} " +
            "but is ${hex(difference.actual)}."
    is Difference.MemoryWord ->
        "memory word ${hex(difference.address)} should be ${hex(difference.expected)} but is ${hex(difference.actual)}."
    is Difference.MissingPart -> "The board has no ${
        when (difference.what) {
            Compare.PC -> "PC"
            Compare.REGISTERS -> "register file"
            Compare.MEMORY -> "data memory"
        }
    } for this level to check."
}
