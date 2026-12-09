package edu.uconn.cpubuilder.game.level

import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.core.components.AluControl
import edu.uconn.cpubuilder.core.components.AluControlRow
import edu.uconn.cpubuilder.core.components.Catalog
import edu.uconn.cpubuilder.core.components.ControlRow
import edu.uconn.cpubuilder.core.components.MainControl
import edu.uconn.cpubuilder.core.components.SingleCycle
import edu.uconn.cpubuilder.game.bench.TestBench
import edu.uconn.cpubuilder.game.bench.Verdict
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class LevelSolutionsTest {
    private val levels = LevelLoader.loadAll().associateBy { it.id }

    private fun level(id: String) = levels.getValue(id)

    /** The level's board plus [parts] (id to catalog part), with [removed] wires taken out and [added] wires put in. */
    private fun solve(level: Level, parts: List<String>, added: List<Wire>, removed: List<Wire> = emptyList()): Circuit {
        val board = level.circuit()
        val placed = parts.associateWith { Catalog.create(lectureBoard.getValue(it).first)!! }
        return Circuit(board.components + placed, board.wires - removed.toSet() + added)
    }

    private fun assertPasses(level: Level, circuit: Circuit) = assertIs<Verdict.Pass>(TestBench.run(level, circuit), level.id)

    private fun assertFails(level: Level, circuit: Circuit) = assertFalse(TestBench.run(level, circuit) is Verdict.Pass, level.id)

    private fun assertSameBoard(expected: Circuit, actual: Circuit) {
        assertEquals(expected.components.keys, actual.components.keys)
        for ((id, component) in expected.components) {
            assertEquals(component.type, actual.components.getValue(id).type, id)
            assertEquals(component.inputs, actual.components.getValue(id).inputs, id)
            assertEquals(component.outputs, actual.components.getValue(id).outputs, id)
        }
        assertEquals(expected.wires.toSet(), actual.wires.toSet())
        assertEquals(expected.wires.size, actual.wires.size)
    }

    private fun assertPalette(level: Level, parts: List<String>) {
        val expected = parts.groupingBy { lectureBoard.getValue(it).first }.eachCount()
        assertEquals(expected, level.palette.associate { it.part to it.count }, level.id)
    }

    private val rTypeParts = listOf(SingleCycle.REGISTERS, SingleCycle.ALU)
    private val loadStoreParts = listOf(SingleCycle.IMM_GEN, SingleCycle.ALU_SRC_MUX, SingleCycle.MEM_TO_REG_MUX, SingleCycle.DATA_MEMORY)
    private val branchParts = listOf(SingleCycle.BRANCH_ADD, SingleCycle.BRANCH_AND, SingleCycle.PC_SRC_MUX)

    private fun rType() = solve(level("1-2-r-type"), rTypeParts, EraOne.rTypeAddedWires)

    private fun loadStore(): Circuit {
        val wanted = EraOne.loadStore
        val board = level("1-3-load-store").circuit()
        return solve(
            level("1-3-load-store"),
            loadStoreParts,
            wanted.wires.filter { it !in board.wires },
            board.wires.filter { it !in wanted.wires },
        )
    }

    private fun branch(): Circuit {
        val wanted = EraOne.branch
        val board = level("1-4-branch").circuit()
        return solve(
            level("1-4-branch"),
            branchParts,
            wanted.wires.filter { it !in board.wires },
            board.wires.filter { it !in wanted.wires },
        )
    }

    @Test
    fun `r-type starts from the finished fetch board and its solution passes`() {
        val level = level("1-2-r-type")
        assertPalette(level, rTypeParts)
        assertTrue(level.preplaced.all { it.locked })
        assertEquals(
            listOf(SingleCycle.PC, SingleCycle.FOUR, SingleCycle.PC_ADD4, SingleCycle.INSTRUCTION_MEMORY, SingleCycle.CONTROL, SingleCycle.ALU_CONTROL),
            level.preplaced.map { it.id },
        )
        assertPasses(level, rType())
        assertFails(level, level.circuit())
    }

    @Test
    fun `load and store solution passes and the starting board fails`() {
        val level = level("1-3-load-store")
        assertPalette(level, loadStoreParts)
        assertTrue(level.preplaced.all { it.locked })
        assertPasses(level, loadStore())
        assertFails(level, level.circuit())
    }

    @Test
    fun `branch solution is the lecture datapath and the starting board fails`() {
        val level = level("1-4-branch")
        assertPalette(level, branchParts)
        assertTrue(level.preplaced.all { it.locked })
        assertSameBoard(EraOne.branch, branch())
        assertPasses(level, branch())
        assertFails(level, level.circuit())
    }

    @Test
    fun `each era one level opens with the previous level's solution`() {
        assertSameBoard(rType(), level("1-3-load-store").circuit())
        assertSameBoard(loadStore(), level("1-4-branch").circuit())
        assertSameBoard(EraOne.rType, rType())
        assertSameBoard(EraOne.loadStore, loadStore())
        val fetch = level("1-1-fetch")
        val next = level("1-2-r-type")
        val fetchSolution = fetch.preplaced + listOf(
            PlacedPart(SingleCycle.FOUR, "Constant", 3, 7, locked = true),
            PlacedPart(SingleCycle.PC_ADD4, "Adder", 9, 3, locked = true),
        )
        assertTrue(fetchSolution.all { part -> next.preplaced.any { it.id == part.id && it.part == part.part && it.x == part.x && it.y == part.y } })
        assertTrue(EraOne.rTypeStartWires.take(4).all { it in next.circuit().wires })
    }

    @Test
    fun `r-type fails when the two register reads are swapped into the alu`() {
        val swapped = listOf(wire("registers.Read data 2", "alu.A"), wire("registers.Read data 1", "alu.B"))
        val circuit = solve(
            level("1-2-r-type"), rTypeParts,
            EraOne.rTypeAddedWires - wire("registers.Read data 1", "alu.A") - wire("registers.Read data 2", "alu.B") + swapped,
        )
        assertFails(level("1-2-r-type"), circuit)
    }

    @Test
    fun `load and store fails when the memtoreg mux inputs are swapped`() {
        val wires = loadStore().wires.map {
            when (it.to.toString()) {
                "memToRegMux.0" -> Wire(it.from, it.to.copy(port = "1"))
                "memToRegMux.1" -> Wire(it.from, it.to.copy(port = "0"))
                else -> it
            }
        }
        assertFails(level("1-3-load-store"), loadStore().copy(wires = wires))
    }

    @Test
    fun `branch fails when the branch signal alone selects the next pc`() {
        val circuit = branch()
        val noGate = Circuit(
            circuit.components - SingleCycle.BRANCH_AND,
            circuit.wires.filter { SingleCycle.BRANCH_AND !in listOf(it.from.component, it.to.component) } +
                wire("control.Branch", "pcSrcMux.Select"),
        )
        assertPasses(level("1-4-branch"), circuit)
        assertFails(level("1-4-branch"), noGate)
    }

    @Test
    fun `branch fails when the pc never takes the branch`() {
        val never = branch().let { it.copy(wires = it.wires.filter { w -> w.to.toString() != "pcSrcMux.Select" }) }
        assertFails(level("1-4-branch"), never)
    }

    private fun blanked(level: Level): Circuit {
        val board = level.circuit()
        val task = level.table!!
        val component = when (task.block) {
            SingleCycle.CONTROL -> MainControl(
                MainControl.LECTURE_TABLE.mapValues { (opcode, row) ->
                    if (opcode.toString(2).padStart(7, '0') in task.blank) ControlRow(null, null, null, null, null, null, null) else row
                },
            )
            else -> AluControl(AluControl.LECTURE_TABLE.map { if (it.pattern in task.blank) AluControlRow(it.pattern, null) else it })
        }
        return board.copy(components = board.components + (task.block to component))
    }

    @Test
    fun `table levels fail with blank rows and pass with the lecture table`() {
        for (id in listOf("2-1-alu-control", "2-2-main-control")) {
            val level = level(id)
            assertTrue(level.preplaced.all { it.locked }, id)
            assertEquals(33, level.wires.size, id)
            assertEquals(emptyList(), level.palette, id)
            assertEquals(ALL_COMPARE, level.compare, id)
            assertSameBoard(EraOne.branch, level.circuit())
            assertPasses(level, level.circuit())
            assertFails(level, blanked(level))
        }
        assertEquals(6, level("2-1-alu-control").table!!.blank.size)
        assertEquals(AluControl.LECTURE_TABLE.map { it.pattern }, level("2-1-alu-control").table!!.blank)
    }

    @Test
    fun `the table level tests run every lecture instruction`() {
        val mnemonics = level("2-1-alu-control").tests.flatMap { it.program.lines() }
            .map { it.substringAfter(':').trim().substringBefore(' ') }.toSet()
        assertEquals(setOf("add", "sub", "and", "or", "lw", "sw", "beq"), mnemonics)
        assertEquals(level("2-1-alu-control").tests, level("2-2-main-control").tests)
    }

    @Test
    fun `encode answers pass and a wrong answer fails`() {
        val answers = mapOf(
            "3-1-encode" to listOf("0x003100B3", "0x02010093", "0x010A2503", "0xFF452E23"),
            "3-2-decode" to listOf("sub x11, x10, x9", "lb x10, 0(x6)", "srli x1, x2, 16", "lui x1, 0xABCDE"),
            "3-3-branch-offsets" to listOf("-20", "-64", "0xABD28", "2000"),
        )
        for ((id, correct) in answers) {
            val tasks = level(id).encode
            assertEquals(correct.size, tasks.size, id)
            for ((task, answer) in tasks.zip(correct)) {
                assertTrue(TestBench.check(task, answer), "$id $answer")
                assertFalse(TestBench.check(task, "nonsense"), "$id wrong")
            }
        }
        assertFalse(TestBench.check(level("3-1-encode").encode[0], "0x003100B4"))
        assertFalse(TestBench.check(level("3-2-decode").encode[0], "add x11, x10, x9"))
        assertFalse(TestBench.check(level("3-3-branch-offsets").encode[0], "20"))
    }

    private val wrongPrograms = mapOf(
        "3-4-sum-array" to "addi a0, x0, 0",
        "3-5-function-call" to "jal ra, mul\naddi s0, a0, 0\naddi a0, a2, 0\naddi a1, a3, 0\njal ra, mul\naddi s1, a0, 0\njal x0, end\nmul:\nadd a0, a0, a1\njalr x0, ra, 0\nend:\n",
        "3-6-big-constant" to "lui s1, 0x789AB\naddi s1, s1, 0x5DE",
    )

    @Test
    fun `program levels accept the solution and reject the starter and a wrong program`() {
        for (id in listOf("3-4-sum-array", "3-5-function-call", "3-6-big-constant")) {
            val level = level(id)
            val task = level.program!!
            val circuit = level.circuit()
            assertIs<Verdict.Pass>(TestBench.run(level, circuit, task.solution), id)
            assertFalse(TestBench.run(level, circuit, task.starter) is Verdict.Pass, "$id starter")
            assertFalse(TestBench.run(level, circuit, wrongPrograms.getValue(id)) is Verdict.Pass, "$id wrong")
        }
    }

    @Test
    fun `the call level starter runs to a halt and the multiplier can be zero`() {
        val level = level("3-5-function-call")
        val starter = TestBench.run(level, level.circuit(), level.program!!.starter)
        assertIs<Verdict.Fail>(starter)
        assertTrue(level.tests.any { it.registers["a1"] == 0 })
    }

    @Test
    fun `the big constant level needs the carry and nothing shorter`() {
        val level = level("3-6-big-constant")
        val naive = TestBench.run(level, level.circuit(), "lui s1, 0x789AB\naddi s1, s1, 0xCDE")
        assertFalse(naive is Verdict.Pass)
        assertIs<Verdict.TooLong>(TestBench.run(level, level.circuit(), "lui s1, 0x789AC\naddi s1, s1, -802\naddi s1, s1, 0"))
        assertIs<Verdict.NotAllowed>(TestBench.run(level, level.circuit(), "lui s1, 0x789AC\nadd s1, s1, x0"))
    }

    private companion object {
        val ALL_COMPARE = listOf(Compare.PC, Compare.REGISTERS, Compare.MEMORY)
    }
}
