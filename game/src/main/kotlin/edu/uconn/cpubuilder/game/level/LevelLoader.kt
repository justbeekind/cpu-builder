package edu.uconn.cpubuilder.game.level

import edu.uconn.cpubuilder.core.asm.AssemblyResult
import edu.uconn.cpubuilder.core.asm.Program
import edu.uconn.cpubuilder.core.asm.assemble
import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.circuit.CircuitError
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.core.components.AluControl
import edu.uconn.cpubuilder.core.components.Catalog
import edu.uconn.cpubuilder.core.components.MainControl
import edu.uconn.cpubuilder.core.cpu.Outcome
import edu.uconn.cpubuilder.core.cpu.ReferenceCpu
import edu.uconn.cpubuilder.core.isa.Format
import edu.uconn.cpubuilder.core.isa.Op
import edu.uconn.cpubuilder.core.isa.Registers
import edu.uconn.cpubuilder.core.isa.decode
import edu.uconn.cpubuilder.core.isa.immediate
import edu.uconn.cpubuilder.game.bench.TestBench
import edu.uconn.cpubuilder.game.bench.Verdict
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import java.io.IOException
import kotlin.math.abs

class LevelException(message: String) : Exception(message)

/** The bundled levels that loaded, in index order, and one sentence for each file that did not. */
data class BundledLevels(val levels: List<Level>, val problems: List<String>)

object LevelLoader {
    private const val INDEX = "/levels/index.json"

    fun parse(json: String): Level = try {
        levelJson.decodeFromString<Level>(json)
    } catch (e: SerializationException) {
        throw LevelException("The level file is malformed: ${e.message}")
    } catch (e: IllegalArgumentException) {
        throw LevelException("The level file is malformed: ${e.message}")
    }

    /** The bundled levels; throws a [LevelException] for the first problem [loadBundled] would report. */
    fun loadAll(): List<Level> {
        val bundled = loadBundled()
        bundled.problems.firstOrNull()?.let { throw LevelException(it) }
        return bundled.levels
    }

    /** Every bundled level that parses and validates, in index order, with one sentence for each file that does not. Never throws. */
    fun loadBundled(): BundledLevels = loadBundled(::resource)

    /** [read] returns the text of a resource path such as `/levels/index.json`, or throws [LevelException]. */
    internal fun loadBundled(read: (String) -> String): BundledLevels {
        val names = try {
            readIndex(read)
        } catch (e: LevelException) {
            return BundledLevels(emptyList(), listOf(e.message.orEmpty()))
        }
        val levels = mutableListOf<Level>()
        val problems = mutableListOf<String>()
        for (name in names) {
            try {
                val level = loadLevel(name, read)
                if (levels.any { it.id == level.id }) problems += "levels/$name: another level file already uses the id `${level.id}`."
                else levels += level
            } catch (e: LevelException) {
                problems += e.message.orEmpty()
            }
        }
        return BundledLevels(levels, problems)
    }

    private fun readIndex(read: (String) -> String): List<String> = try {
        levelJson.decodeFromString(ListSerializer(String.serializer()), read(INDEX))
    } catch (e: SerializationException) {
        throw LevelException("levels/index.json is malformed: ${e.message}")
    }

    private fun loadLevel(name: String, read: (String) -> String): Level {
        val text = read("/levels/$name")
        val level = try {
            parse(text)
        } catch (e: LevelException) {
            throw LevelException("levels/$name: ${e.message}")
        }
        val problems = validate(level)
        if (problems.isNotEmpty()) throw LevelException("levels/$name: ${problems.joinToString(" ")}")
        if (level.kind == LevelKind.PROGRAM) {
            val verdict = TestBench.run(level, level.circuit(), checkNotNull(level.program).solution)
            if (verdict !is Verdict.Pass) throw LevelException("levels/$name: the level's own solution does not pass its tests ($verdict).")
        }
        return level
    }

    private fun resource(path: String): String {
        val name = path.removePrefix("/")
        return try {
            LevelLoader::class.java.getResourceAsStream(path)?.use { it.readBytes().decodeToString() }
        } catch (e: IOException) {
            throw LevelException("$name could not be read.")
        } ?: throw LevelException("$name is missing.")
    }

    fun validate(level: Level): List<String> {
        val problems = mutableListOf<String>()
        if (level.era !in 1..6) problems += "The era must be from 1 to 6."
        if (level.id.isBlank()) problems += "The level needs an id."
        if (level.id.contains('.')) problems += "The id `${level.id}` must not contain a dot."
        if (level.title.isBlank()) problems += "The level needs a title."
        if (level.brief.isBlank()) problems += "The level needs a brief."
        if (level.limits.maxCycles <= 0) problems += "The cycle limit must be positive."
        if (level.limits.maxParts?.let { it <= 0 } == true) problems += "The part limit must be positive."
        problems += boardProblems(level)
        when (level.kind) {
            LevelKind.WIRE -> problems += testProblems(level)
            LevelKind.TABLE -> problems += tableProblems(level) + testProblems(level)
            LevelKind.PROGRAM -> problems += programProblems(level) + testProblems(level)
            LevelKind.ENCODE -> problems += encodeProblems(level)
        }
        return problems
    }
}

fun Level.circuit(): Circuit = Circuit(
    components = preplaced.associate { part ->
        part.id to (Catalog.create(part.part) ?: throw LevelException("`${part.part}` is not a known part."))
    },
    wires = wires.map { Wire(PortRef.parse(it.from), PortRef.parse(it.to)) },
)

private fun boardProblems(level: Level): List<String> {
    val problems = mutableListOf<String>()
    val known = Catalog.parts.map { it.name }.toSet()
    for (entry in level.palette) {
        if (entry.part !in known) problems += "The palette lists `${entry.part}`, which is not a known part."
        if (entry.count <= 0) problems += "The palette count for `${entry.part}` must be positive."
    }
    for (part in level.preplaced) {
        if (part.part !in known) problems += "The preplaced part `${part.id}` is `${part.part}`, which is not a known part."
    }
    val allowed = level.palette.groupBy { it.part }.mapValues { (_, entries) -> entries.sumOf { it.count } }
    for ((part, parts) in level.preplaced.filter { !it.locked }.groupBy { it.part }) {
        if (parts.size > (allowed[part] ?: 0)) {
            problems += "The level places ${parts.size} unlocked `$part` but the palette allows ${allowed[part] ?: 0}."
        }
    }
    val duplicated = level.preplaced.groupBy { it.id }.filterValues { it.size > 1 }.keys
    for (id in duplicated) problems += "Two preplaced parts share the id `$id`."
    if (level.preplaced.any { it.id.contains('.') }) problems += "Preplaced part ids must not contain a dot."
    for (wire in level.wires) {
        if ('.' !in wire.from || '.' !in wire.to) problems += "The wire `${wire.from}` to `${wire.to}` must name a part and a port, like `pc.Out`."
    }
    if (problems.isEmpty()) {
        problems += level.circuit().check()
            .filter { it !is CircuitError.CombinationalLoop }
            .map(::describe)
    }
    return problems
}

private fun describe(error: CircuitError): String = when (error) {
    is CircuitError.UnknownPort -> "The wire ${error.wire.from} to ${error.wire.to} uses ${error.ref}, which does not exist."
    is CircuitError.WidthMismatch ->
        "The wire ${error.wire.from} to ${error.wire.to} joins ${error.fromWidth} bits to ${error.toWidth} bits."
    is CircuitError.MultipleDrivers -> "${error.input} is driven by ${error.drivers.joinToString(" and ")}."
    is CircuitError.CombinationalLoop -> "The wires form a loop through ${error.path.joinToString(", ")}."
}

private fun assembles(source: String, who: String, problems: MutableList<String>): Program? =
    when (val result = assemble(source)) {
        is AssemblyResult.Success -> result.program
        is AssemblyResult.Failure -> {
            for (error in result.errors) problems += "$who does not assemble: line ${error.line}: ${error.message}."
            null
        }
    }

private fun registerProblems(names: Collection<String>, who: String) =
    names.filter { Registers.parse(it) == null }.map { "$who names `$it`, which is not a register." }

private fun addressProblems(addresses: Collection<String>, who: String) = addresses.mapNotNull {
    val address = parseNumber(it)
    when {
        address == null -> "$who lists `$it`, which is not an address."
        address and 3 != 0 -> "$who lists address `$it`, which is not word-aligned."
        else -> null
    }
}

private fun testProblems(level: Level): List<String> {
    if (level.tests.isEmpty()) return listOf("The level needs at least one test.")
    val problems = mutableListOf<String>()
    level.tests.groupBy { it.name }.filterValues { it.size > 1 }.keys.forEach { problems += "Two tests are named `$it`." }
    val solution = level.program?.let { assemble(it.solution) as? AssemblyResult.Success }?.program
    for (test in level.tests) {
        val who = "Test `${test.name}`"
        if (test.name.isBlank()) problems += "Every test needs a name."
        val start = registerProblems(test.registers.keys, who) + addressProblems(test.memory.keys, who)
        problems += start
        val program = if (level.kind == LevelKind.PROGRAM) solution else assembles(test.program, "$who's program", problems)
        if (program != null && level.kind != LevelKind.PROGRAM && program.words.isEmpty()) {
            problems += "$who has an empty program."
        }
        if (program != null && start.isEmpty()) {
            val outcome = ReferenceCpu.run(program, test.startState(), level.limits.maxCycles).outcome
            if (outcome != Outcome.Halted) {
                problems += "$who does not finish on the reference CPU within ${level.limits.maxCycles} cycles" +
                    if (outcome is Outcome.Fault) " (${outcome.message})." else "."
            }
        }
    }
    return problems
}

private fun tableProblems(level: Level): List<String> {
    val task = level.table ?: return listOf("A TABLE level needs a `table` task.")
    val part = level.preplaced.find { it.id == task.block }
        ?: return listOf("The table block `${task.block}` is not a preplaced part.")
    if (!part.locked) return listOf("The table block `${task.block}` must be locked.")
    val rows = when (val component = Catalog.create(part.part)) {
        is MainControl -> component.table.keys.map { it.toString(2).padStart(7, '0') }
        is AluControl -> component.table.map { it.pattern }
        else -> return listOf("The table block `${task.block}` must be a main control or an ALU control.")
    }
    val problems = task.blank.filter { it !in rows }.map { "The blank row `$it` does not exist in `${task.block}`." }
    return if (task.blank.isEmpty()) problems + "The table task needs at least one blank row." else problems
}

private fun programProblems(level: Level): List<String> {
    val task = level.program ?: return listOf("A PROGRAM level needs a `program` task.")
    val problems = mutableListOf<String>()
    val solution = assembles(task.solution, "The solution", problems)
    if (task.allowed.isEmpty()) problems += "The program task must list the allowed instructions."
    for (name in task.allowed) {
        if (Op.fromMnemonic(name) == null) problems += "The allowed list names `$name`, which is not an instruction."
    }
    if (solution != null && task.allowed.isNotEmpty()) {
        val allowed = task.allowed.map(String::lowercase)
        for (word in solution.words.filter { it.instruction.op.mnemonic !in allowed }) {
            problems += "The solution uses `${word.instruction.op.mnemonic}` on line ${word.line}, which is not allowed."
        }
    }
    if (task.maxInstructions?.let { it <= 0 } == true) problems += "The instruction limit must be positive."
    if (task.maxCycles?.let { it <= 0 } == true) problems += "The cycle budget must be positive."
    if (solution != null && task.maxInstructions?.let { solution.words.size > it } == true) {
        problems += "The solution is ${solution.words.size} instructions, over the limit of ${task.maxInstructions}."
    }
    if (task.checkRegisters.isEmpty() && task.checkMemory.isEmpty()) {
        problems += "The program task must check at least one register or memory word."
    }
    problems += registerProblems(task.checkRegisters, "The program task")
    problems += addressProblems(task.checkMemory, "The program task")
    return problems
}

private fun encodeProblems(level: Level): List<String> {
    if (level.encode.isEmpty()) return listOf("An ENCODE level needs at least one task.")
    val problems = mutableListOf<String>()
    for (task in level.encode) {
        val who = "The task `${task.prompt}`"
        when (task.kind) {
            EncodeKind.TO_MACHINE -> when (val result = assemble(task.prompt, task.address)) {
                is AssemblyResult.Failure -> problems += "$who does not assemble: ${result.errors.first().message}."
                is AssemblyResult.Success -> if (result.program.words.size != 1) problems += "$who must be exactly one instruction."
            }
            EncodeKind.TO_ASSEMBLY -> {
                val word = parseNumber(task.prompt, bareIsHex = true)
                val op = word?.let(::decode)?.op
                if (word == null) problems += "$who is not a 32-bit hex word."
                else if (op == null) problems += "$who is not a valid instruction."
                else if ((op.format == Format.SB || op.format == Format.UJ) && immediate(word).let { it % 4 != 0 || abs(it) > 4096 }) {
                    problems += "$who is a branch or jump whose offset is not a multiple of 4 or is more than 4096 bytes away."
                }
            }
            EncodeKind.IMMEDIATE -> {
                val word = parseNumber(task.prompt, bareIsHex = true)
                if (word == null) problems += "$who is not a 32-bit hex word."
                else if (decode(word) == null) problems += "$who is not a valid instruction."
            }
        }
    }
    return problems
}
