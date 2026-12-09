package edu.uconn.cpubuilder.game.level

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private val fetchTest = LevelTest("four", program = "add t0, t1, t2\nsub t3, t4, t5")

internal fun wireLevel() = Level(
    id = "x-1",
    era = 1,
    title = "Title",
    brief = "Brief.",
    kind = LevelKind.WIRE,
    palette = listOf(PaletteEntry("Adder", 1)),
    preplaced = listOf(PlacedPart("pc", "Pc", 0, 0, locked = true), PlacedPart("adder", "Adder", 5, 0, locked = true)),
    wires = listOf(WireSpec("pc.Out", "adder.A")),
    compare = listOf(Compare.PC),
    tests = listOf(fetchTest),
)

private fun List<String>.mention(text: String) = any { text in it }

class LevelLoaderTest {
    private val levels = LevelLoader.loadAll()

    @Test
    fun `bundled levels validate`() {
        for (level in levels) assertEquals(emptyList(), LevelLoader.validate(level), level.id)
    }

    @Test
    fun `levels survive a round trip through json`() {
        for (level in levels + wireLevel()) {
            assertEquals(level, LevelLoader.parse(levelJson.encodeToString(Level.serializer(), level)))
        }
    }

    @Test
    fun `malformed json and unknown keys are level exceptions`() {
        assertFailsWith<LevelException> { LevelLoader.parse("{ not json") }
        val json = levelJson.encodeToString(Level.serializer(), wireLevel())
        val unknown = assertFailsWith<LevelException> { LevelLoader.parse(json.replaceFirst("{", "{\"colour\": 1,")) }
        assertTrue("colour" in unknown.message!!, unknown.message)
        assertFailsWith<LevelException> { LevelLoader.parse("""{"id": "a"}""") }
    }

    @Test
    fun `values parse from numbers and from strings`() {
        val level = LevelLoader.parse(
            """
            {"id": "a", "era": 1, "title": "t", "brief": "b", "kind": "ENCODE",
             "encode": [{"kind": "TO_MACHINE", "prompt": "beq x0, x0, 0", "address": "0x100"}, {"kind": "IMMEDIATE", "prompt": "0x0", "address": 8}],
             "tests": [{"name": "t",
               "registers": {"a0": "0x89ABCDEF", "a1": -5, "a2": "300", "a3": "-7", "a4": 12},
               "memory": {"0x100": "0xFFFFFFFF", "260": 3}}]}
            """,
        )
        val test = level.tests.first()
        assertEquals(
            mapOf("a0" to 0x89ABCDEF.toInt(), "a1" to -5, "a2" to 300, "a3" to -7, "a4" to 12),
            test.registers,
        )
        assertEquals(mapOf("0x100" to -1, "260" to 3), test.memory)
        assertEquals(listOf(0x100, 8), level.encode.map { it.address })
    }

    @Test
    fun `a non-number value is rejected`() {
        val level = wireLevel().copy(tests = listOf(LevelTest("t", "add t0, t1, t2", registers = mapOf("a0" to 1))))
        val json = levelJson.encodeToString(Level.serializer(), level).replace("\"a0\": 1", "\"a0\": \"lots\"")
        assertFailsWith<LevelException> { LevelLoader.parse(json) }
        assertFailsWith<LevelException> { LevelLoader.parse(json.replace("\"lots\"", "1.5")) }
    }

    @Test
    fun `a valid level has no problems`() {
        assertEquals(emptyList(), LevelLoader.validate(wireLevel()))
    }

    @Test
    fun `blank id title and brief are reported`() {
        val problems = LevelLoader.validate(wireLevel().copy(id = " ", title = "", brief = ""))
        assertTrue(problems.mention("needs an id"))
        assertTrue(problems.mention("needs a title"))
        assertTrue(problems.mention("needs a brief"))
    }

    @Test
    fun `unknown parts and bad counts are reported`() {
        val level = wireLevel().copy(
            palette = listOf(PaletteEntry("Flux", 1), PaletteEntry("Adder", 0)),
            preplaced = listOf(PlacedPart("pc", "Pc", 0, 0), PlacedPart("pc", "Adder", 1, 1), PlacedPart("q", "Quark", 2, 2)),
            wires = emptyList(),
        )
        val problems = LevelLoader.validate(level)
        assertTrue(problems.mention("`Flux`, which is not a known part"))
        assertTrue(problems.mention("count for `Adder` must be positive"))
        assertTrue(problems.mention("`Quark`, which is not a known part"))
        assertTrue(problems.mention("share the id `pc`"))
    }

    @Test
    fun `bad wires are reported`() {
        fun problems(vararg wires: Pair<String, String>) =
            LevelLoader.validate(wireLevel().copy(wires = wires.map { WireSpec(it.first, it.second) }))
        assertTrue(problems("pc" to "adder.A").mention("must name a part and a port"))
        assertTrue(problems("pc.Out" to "adder.Nope").mention("adder.Nope, which does not exist"))
        assertTrue(problems("ghost.Out" to "adder.A").mention("ghost.Out, which does not exist"))
        assertTrue(problems("pc.Out" to "adder.A", "adder.Sum" to "adder.A").mention("is driven by"))
    }

    @Test
    fun `a combinational loop is allowed on the starting board`() {
        val loop = wireLevel().copy(wires = listOf(WireSpec("adder.Sum", "adder.A")))
        assertEquals(emptyList(), LevelLoader.validate(loop))
    }

    @Test
    fun `limits must be positive`() {
        val problems = LevelLoader.validate(wireLevel().copy(limits = Limits(maxCycles = 0, maxParts = -1)))
        assertTrue(problems.mention("cycle limit"))
        assertTrue(problems.mention("part limit"))
    }

    @Test
    fun `wire and table levels need working tests`() {
        assertTrue(LevelLoader.validate(wireLevel().copy(tests = emptyList())).mention("at least one test"))
        val bad = wireLevel().copy(tests = listOf(LevelTest("broken", "frob t0")))
        assertTrue(LevelLoader.validate(bad).mention("Test `broken`'s program does not assemble: line 1"))
        val forever = wireLevel().copy(tests = listOf(LevelTest("spin", "loop: beq x0, x0, loop")))
        assertTrue(LevelLoader.validate(forever).mention("Test `spin` does not finish"))
    }

    @Test
    fun `test registers and memory addresses are checked`() {
        val test = LevelTest("t", "add t0, t1, t2", registers = mapOf("q9" to 1), memory = mapOf("0x101" to 1, "zz" to 2))
        val problems = LevelLoader.validate(wireLevel().copy(tests = listOf(test)))
        assertTrue(problems.mention("`q9`, which is not a register"))
        assertTrue(problems.mention("`0x101`, which is not word-aligned"))
        assertTrue(problems.mention("`zz`, which is not an address"))
    }

    private fun tableLevel(task: TableTask?, block: String = "control") = wireLevel().copy(
        kind = LevelKind.TABLE,
        preplaced = listOf(
            PlacedPart("control", "MainControl", 0, 0, locked = true),
            PlacedPart("aluControl", "AluControl", 4, 0, locked = true),
            PlacedPart("pc", "Pc", 8, 0, locked = true),
        ),
        wires = emptyList(),
        table = task?.copy(block = block),
    )

    @Test
    fun `table levels need a real block and real rows`() {
        assertEquals(emptyList(), LevelLoader.validate(tableLevel(TableTask("control", listOf("0110011", "0000011")))))
        assertEquals(emptyList(), LevelLoader.validate(tableLevel(TableTask("aluControl", listOf("1X0000")), "aluControl")))
        assertTrue(LevelLoader.validate(tableLevel(null)).mention("needs a `table` task"))
        assertTrue(LevelLoader.validate(tableLevel(TableTask("x", listOf("0110011")), "missing")).mention("not a preplaced part"))
        assertTrue(LevelLoader.validate(tableLevel(TableTask("x", listOf("0110011")), "pc")).mention("main control or an ALU control"))
        assertTrue(LevelLoader.validate(tableLevel(TableTask("x", listOf("1111111")))).mention("row `1111111` does not exist"))
        assertTrue(LevelLoader.validate(tableLevel(TableTask("x", listOf("1X0000")))).mention("row `1X0000` does not exist"))
        assertTrue(LevelLoader.validate(tableLevel(TableTask("x", emptyList()))).mention("at least one blank row"))
    }

    private val task = ProgramTask(solution = "addi a0, a0, 1", allowed = listOf("addi"), checkRegisters = listOf("a0"))
    private fun programLevel(program: ProgramTask?) = wireLevel().copy(
        kind = LevelKind.PROGRAM,
        program = program,
        tests = listOf(LevelTest("t", registers = mapOf("a0" to 1))),
    )

    @Test
    fun `program levels need a sound task`() {
        assertEquals(emptyList(), LevelLoader.validate(programLevel(task)))
        assertTrue(LevelLoader.validate(programLevel(null)).mention("needs a `program` task"))
        assertTrue(LevelLoader.validate(programLevel(task.copy(solution = "frob"))).mention("The solution does not assemble"))
        assertTrue(LevelLoader.validate(programLevel(task.copy(solution = "sub a0, a0, a0"))).mention("uses `sub` on line 1"))
        assertTrue(LevelLoader.validate(programLevel(task.copy(allowed = listOf("addi", "flux")))).mention("`flux`, which is not an instruction"))
        assertTrue(LevelLoader.validate(programLevel(task.copy(checkRegisters = emptyList()))).mention("at least one register or memory word"))
        assertTrue(LevelLoader.validate(programLevel(task.copy(checkRegisters = listOf("q1")))).mention("`q1`, which is not a register"))
        assertTrue(LevelLoader.validate(programLevel(task.copy(checkMemory = listOf("0x102")))).mention("not word-aligned"))
        assertTrue(LevelLoader.validate(programLevel(task.copy(maxInstructions = 0))).mention("instruction limit"))
        assertTrue(LevelLoader.validate(programLevel(task.copy(solution = "nop\nnop", maxInstructions = 1))).mention("over the limit of 1"))
        assertTrue(LevelLoader.validate(programLevel(task).copy(tests = emptyList())).mention("at least one test"))
        val spin = task.copy(solution = "loop: beq x0, x0, loop")
        assertTrue(LevelLoader.validate(programLevel(spin)).mention("does not finish"))
    }

    @Test
    fun `encode levels need tasks that assemble or parse`() {
        fun encode(vararg tasks: EncodeTask) = wireLevel().copy(kind = LevelKind.ENCODE, encode = tasks.toList(), tests = emptyList())
        val good = encode(
            EncodeTask(EncodeKind.TO_MACHINE, "lw x10, 16(x20)"),
            EncodeTask(EncodeKind.TO_ASSEMBLY, "0x010A2503"),
            EncodeTask(EncodeKind.IMMEDIATE, "0xFCB510E3"),
        )
        assertEquals(emptyList(), LevelLoader.validate(good))
        assertTrue(LevelLoader.validate(encode()).mention("at least one task"))
        assertTrue(LevelLoader.validate(encode(EncodeTask(EncodeKind.TO_MACHINE, "lw x10, 16(x99)"))).mention("does not assemble"))
        assertTrue(LevelLoader.validate(encode(EncodeTask(EncodeKind.TO_MACHINE, "add t0, t1, t2\nsub t0, t1, t2"))).mention("exactly one instruction"))
        assertTrue(LevelLoader.validate(encode(EncodeTask(EncodeKind.TO_ASSEMBLY, "hello"))).mention("not a 32-bit hex word"))
        assertTrue(LevelLoader.validate(encode(EncodeTask(EncodeKind.TO_ASSEMBLY, "0xFFFFFFFF"))).mention("not a valid instruction"))
        assertTrue(LevelLoader.validate(encode(EncodeTask(EncodeKind.IMMEDIATE, "nope"))).mention("not a 32-bit hex word"))
    }

    @Test
    fun `the era must be 1 to 6`() {
        assertTrue(LevelLoader.validate(wireLevel().copy(era = 0)).mention("era must be from 1 to 6"))
        assertTrue(LevelLoader.validate(wireLevel().copy(era = 7)).mention("era must be from 1 to 6"))
    }

    @Test
    fun `test names must be unique and programs non-empty`() {
        val twice = wireLevel().copy(tests = listOf(fetchTest, fetchTest))
        assertTrue(LevelLoader.validate(twice).mention("Two tests are named `four`"))
        val empty = wireLevel().copy(tests = listOf(LevelTest("blank", "# nothing\n")))
        assertTrue(LevelLoader.validate(empty).mention("Test `blank` has an empty program"))
    }

    @Test
    fun `a table block must be locked`() {
        val level = tableLevel(TableTask("control", listOf("0110011")))
        val unlocked = level.copy(
            preplaced = level.preplaced.map { if (it.id == "control") it.copy(locked = false) else it },
            palette = level.palette + PaletteEntry("MainControl", 1),
        )
        assertTrue(LevelLoader.validate(unlocked).mention("table block `control` must be locked"))
    }

    @Test
    fun `an unlocked preplaced part needs room in the palette`() {
        val level = wireLevel()
        fun unlockedPc(count: Int?) = level.copy(
            preplaced = listOf(PlacedPart("pc", "Pc", 0, 0), PlacedPart("adder", "Adder", 5, 0, locked = true)),
            palette = listOfNotNull(count?.let { PaletteEntry("Pc", it) }),
            wires = emptyList(),
        )
        assertTrue(LevelLoader.validate(unlockedPc(null)).mention("1 unlocked `Pc` but the palette allows 0"))
        assertEquals(emptyList(), LevelLoader.validate(unlockedPc(1)))
    }

    @Test
    fun `program levels must list the allowed instructions and may set a cycle budget`() {
        assertTrue(LevelLoader.validate(programLevel(task.copy(allowed = emptyList()))).mention("allowed instructions"))
        assertTrue(LevelLoader.validate(programLevel(task.copy(maxCycles = 0))).mention("cycle budget must be positive"))
        assertEquals(emptyList(), LevelLoader.validate(programLevel(task.copy(maxCycles = 12))))
    }

    @Test
    fun `immediate and assembly prompts must be instruction words`() {
        fun encode(vararg tasks: EncodeTask) = wireLevel().copy(kind = LevelKind.ENCODE, encode = tasks.toList(), tests = emptyList())
        assertTrue(LevelLoader.validate(encode(EncodeTask(EncodeKind.IMMEDIATE, "0xFFFFFFFF"))).mention("not a valid instruction"))
    }

    @Test
    fun `a branch or jump prompt must be answerable`() {
        fun problems(word: Int) = LevelLoader.validate(
            wireLevel().copy(
                kind = LevelKind.ENCODE,
                tests = emptyList(),
                encode = listOf(EncodeTask(EncodeKind.TO_ASSEMBLY, "0x%08X".format(word))),
            ),
        )
        fun beq(o: Int): Int = ((o shr 12 and 1) shl 31) or ((o shr 5 and 0x3F) shl 25) or ((o shr 1 and 0xF) shl 8) or
            ((o shr 11 and 1) shl 7) or 0x63
        fun jal(o: Int): Int = ((o shr 20 and 1) shl 31) or ((o shr 1 and 0x3FF) shl 21) or ((o shr 11 and 1) shl 20) or
            (o and 0xFF000) or 0x6F
        assertEquals(emptyList(), problems(beq(-16)))
        assertTrue(problems(beq(6)).mention("not a multiple of 4"))
        assertTrue(problems(jal(4098)).mention("not a multiple of 4 or is more than 4096 bytes away"))
        assertTrue(problems(jal(8192)).mention("more than 4096 bytes away"))
        assertTrue(problems(beq(4092)).isEmpty())
    }

    @Test
    fun `the circuit holds the preplaced parts and wires`() {
        val circuit = wireLevel().circuit()
        assertEquals(setOf("pc", "adder"), circuit.components.keys)
        assertEquals(1, circuit.wires.size)
        assertFailsWith<LevelException> { wireLevel().copy(preplaced = listOf(PlacedPart("q", "Quark", 0, 0))).circuit() }
    }
}
