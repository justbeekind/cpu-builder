package edu.uconn.cpubuilder.game.level

import edu.uconn.cpubuilder.core.asm.AssemblyResult
import edu.uconn.cpubuilder.core.asm.assemble
import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.core.components.Catalog
import edu.uconn.cpubuilder.core.components.Forwarding
import edu.uconn.cpubuilder.core.components.pipelinedDatapath
import edu.uconn.cpubuilder.core.cpu.ReferenceCpu
import edu.uconn.cpubuilder.game.bench.Score
import edu.uconn.cpubuilder.game.bench.TestBench
import edu.uconn.cpubuilder.game.bench.Verdict
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class PipelineLevelSolutionsTest {
    private val levels = LevelLoader.loadAll().associateBy { it.id }

    private fun level(id: String) = levels.getValue(id)

    private fun assertPasses(level: Level, circuit: Circuit) = assertIs<Verdict.Pass>(TestBench.run(level, circuit), level.id)

    private fun assertFails(level: Level, circuit: Circuit) = assertFalse(TestBench.run(level, circuit) is Verdict.Pass, level.id)

    private fun cycles(level: Level, circuit: Circuit, test: String): Int =
        (TestBench.run(level.copy(tests = level.tests.filter { it.name == test }), circuit) as Verdict.Pass).score.cycles

    private fun totalCycles(level: Level, circuit: Circuit): Int = (TestBench.run(level, circuit) as Verdict.Pass).score.cycles

    private fun failedTest(level: Level, circuit: Circuit): String? = (TestBench.run(level, circuit) as? Verdict.Fail)?.test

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

    private fun assertBoard(level: Level, start: Circuit, board: Map<String, Triple<String, Int, Int>>) {
        assertTrue(level.preplaced.all { it.locked }, level.id)
        assertEquals(start.components.keys, level.preplaced.map { it.id }.toSet(), level.id)
        for (part in level.preplaced) {
            assertEquals(board.getValue(part.id), Triple(part.part, part.x, part.y), "${level.id} ${part.id}")
        }
        assertSameBoard(start, level.circuit())
        assertTrue(level.circuit().components.size in 19..26, level.id)
    }

    private fun assertPalette(level: Level, vararg parts: Pair<String, Int>) =
        assertEquals(parts.toMap(), level.palette.associate { it.part to it.count }, level.id)

    /** The level's board plus [parts], with the player's [removed] wires taken out and [added] wires put in. */
    private fun played(level: Level, parts: Map<String, String>, removed: Collection<Wire>, added: Collection<Wire>): Circuit {
        val board = level.circuit()
        val placed = parts.mapValues { Catalog.create(it.value)!! }
        return Circuit(board.components + placed, board.wires - removed.toSet() + added)
    }

    private fun Circuit.without(vararg removed: Wire, add: List<Wire> = emptyList()) = Circuit(components, wires - removed.toSet() + add)

    private fun swapPorts(circuit: Circuit, sink: String, first: String, second: String) = Circuit(
        circuit.components,
        circuit.wires.map {
            when (it.to.toString()) {
                "$sink.$first" -> Wire(it.from, it.to.copy(port = second))
                "$sink.$second" -> Wire(it.from, it.to.copy(port = first))
                else -> it
            }
        },
    )

    @Test
    fun `destination register level starts with rd read in decode and its solution is the pipeline`() {
        val level = level("4-1-destination-register")
        assertBoard(level, EraFour.destinationStart, pipelineBoard)
        assertEquals(emptyList(), level.palette)
        assertEquals(listOf(Compare.REGISTERS, Compare.MEMORY), level.compare)
        val solved = played(level, emptyMap(), EraFour.destinationAdded, EraFour.destinationRemoved)
        assertSameBoard(pipelinedDatapath(), solved)
        assertPasses(level, solved)
        assertFails(level, level.circuit())
        assertEquals(8 + 8 + 9, totalCycles(level, solved))
        assertEquals(5 + 4, cycles(level, solved, "a result used after two paddings"))
        assertTrue(level.tests.any { test -> test.program.lines().any { it.startsWith("lw") } })
    }

    @Test
    fun `destination register fails when rd is carried only as far as ex-mem`() {
        val level = level("4-1-destination-register")
        val solved = played(level, emptyMap(), EraFour.destinationAdded, EraFour.destinationRemoved)
        val early = solved.without(
            wire("exMem.Instruction[11-7]", "memWb.Instruction[11-7] in"),
            wire("memWb.Instruction[11-7]", "registers.Write register"),
            add = listOf(wire("exMem.Instruction[11-7]", "registers.Write register")),
        )
        assertFails(level, early)
    }

    @Test
    fun `control signal level starts with five signals skipping the pipeline registers`() {
        val level = level("4-2-control-signals")
        assertBoard(level, EraFour.controlStart(), pipelineBoard)
        assertEquals(emptyList(), level.palette)
        val skips = EraFour.controlSkips.values
        val solved = played(level, emptyMap(), skips.map { it.added }, skips.flatMap { it.removed })
        assertSameBoard(pipelinedDatapath(), solved)
        assertPasses(level, solved)
        assertFails(level, level.circuit())
        assertEquals(10 + 10 + 10, totalCycles(level, solved))
        assertEquals(3 + 4 + 3, cycles(level, solved, "branch taken"))
    }

    @Test
    fun `control signal level catches each signal arriving in the wrong cycle`() {
        val level = level("4-2-control-signals")
        for (signal in EraFour.controlSkips.keys) assertFails(level, EraFour.controlStart(setOf(signal)))
    }

    @Test
    fun `control signal level fails when regwrite and memtoreg come from ex-mem`() {
        val level = level("4-2-control-signals")
        val skips = EraFour.controlSkips.values
        val solved = played(level, emptyMap(), skips.map { it.added }, skips.flatMap { it.removed })
        val early = solved.without(
            wire("memWb.RegWrite", "registers.RegWrite"),
            wire("memWb.MemtoReg", "memToRegMux.Select"),
            add = listOf(wire("exMem.RegWrite", "registers.RegWrite"), wire("exMem.MemtoReg", "memToRegMux.Select")),
        )
        assertFails(level, early)
    }

    private val padded = "add x0, x0, x0"

    @Test
    fun `nop level accepts the minimal padding and rejects the starter, too little and too much`() {
        val level = level("4-3-insert-nops")
        val task = level.program!!
        assertSameBoard(pipelinedDatapath(), level.circuit())
        assertTrue(level.preplaced.all { it.locked })
        assertEquals(emptyList(), level.palette)
        assertEquals(setOf("add", "sub", "and", "or", "lw", "sw", "beq"), task.allowed.toSet())
        assertEquals(13, task.maxInstructions)
        assertEquals(task.maxInstructions, task.solution.lines().count { it.isNotBlank() })
        assertEquals(2, level.tests.size)
        assertNotEquals(level.tests[0].registers, level.tests[1].registers)
        assertIs<Verdict.Pass>(TestBench.run(level, level.circuit(), task.solution))
        assertFalse(TestBench.run(level, level.circuit(), task.starter) is Verdict.Pass)

        val lines = task.solution.lines().filter { it.isNotBlank() }
        val oneShort = lines.toMutableList().apply { removeAt(lines.indexOf(padded) + 1) }
        assertFalse(TestBench.run(level, level.circuit(), oneShort.joinToString("\n")) is Verdict.Pass)
        val lastPad = lines.toMutableList().apply { removeAt(lines.lastIndexOf(padded)) }
        assertFalse(TestBench.run(level, level.circuit(), lastPad.joinToString("\n")) is Verdict.Pass)
        val oneExtra = lines.toMutableList().apply { add(1, padded) }
        assertEquals(Verdict.TooLong(13, 14), TestBench.run(level, level.circuit(), oneExtra.joinToString("\n")))
    }

    @Test
    fun `forward to alu level starts without the two muxes and its solution is the forwarding pipeline`() {
        val level = level("5-1-forward-to-alu")
        assertBoard(level, EraFive.forwardToAluStart, forwardingBoard)
        assertPalette(level, "Mux4" to 2)
        val solved = played(
            level,
            mapOf(Forwarding.FORWARD_A_MUX to "Mux4", Forwarding.FORWARD_B_MUX to "Mux4"),
            EraFive.aluPlainWires,
            EraFive.solution.wires.filter { w -> Forwarding.FORWARD_A_MUX in listOf(w.from.component, w.to.component) || Forwarding.FORWARD_B_MUX in listOf(w.from.component, w.to.component) },
        )
        assertSameBoard(EraFive.solution, solved)
        assertPasses(level, solved)
        assertFails(level, level.circuit())
        assertEquals(4 + 4, cycles(level, solved, "three instructions read the new x1"))
        assertEquals(2 + 4, cycles(level, solved, "result used by the next instruction"))
        assertEquals(3 + 4, cycles(level, solved, "both stages hold a new x1"))
    }

    @Test
    fun `forward to alu fails with the newest-value inputs swapped on one mux`() {
        val level = level("5-1-forward-to-alu")
        assertPasses(level, EraFive.solution)
        assertFails(level, swapPorts(EraFive.solution, Forwarding.FORWARD_A_MUX, "1", "2"))
        assertFails(level, swapPorts(EraFive.solution, Forwarding.FORWARD_B_MUX, "1", "2"))
    }

    @Test
    fun `forward to alu fails when the store data does not come from the operand b mux`() {
        val level = level("5-1-forward-to-alu")
        val stale = EraFive.solution.without(
            wire("forwardBMux.Out", "exMem.Read data 2 in"),
            add = listOf(wire("idEx.Read data 2", "exMem.Read data 2 in")),
        )
        assertFails(level, stale)
    }

    @Test
    fun `load-use level starts with the hazard unit unwired and its solution stalls as in the lecture`() {
        val level = level("5-2-load-use-stall")
        assertBoard(level, EraFive.loadUseStart, forwardingBoard)
        assertEquals(emptyList(), level.palette)
        assertEquals(8, EraFive.hazardRemoved.size)
        val solved = played(level, emptyMap(), emptyList(), EraFive.hazardRemoved)
        assertSameBoard(EraFive.solution, solved)
        assertPasses(level, solved)
        assertFails(level, level.circuit())
        assertEquals(4 + 4 + 1, cycles(level, solved, "load then two uses"))
        assertEquals(2 + 4 + 1, cycles(level, solved, "loaded value is the base of a store"))
        assertEquals(7 + 4 + 2, cycles(level, solved, "A = B + E and C = B + F"))
    }

    @Test
    fun `load-use fails when the stall holds if-id but not the pc`() {
        val level = level("5-2-load-use-stall")
        assertPasses(level, EraFive.solution)
        assertFails(level, EraFive.solution.without(wire("hazardUnit.PCWrite", "pcWriteOr.A")))
    }

    @Test
    fun `load then store level starts without the store data mux and its solution passes`() {
        val level = level("5-3-load-then-store")
        assertBoard(level, EraFive.loadThenStoreStart, forwardingBoard)
        assertPalette(level, "Mux" to 1)
        val mux = Forwarding.FORWARD_M_MUX
        val solved = played(
            level,
            mapOf(mux to "Mux"),
            listOf(EraFive.storeDataPlainWire),
            EraFive.solution.wires.filter { mux in listOf(it.from.component, it.to.component) },
        )
        assertSameBoard(EraFive.solution, solved)
        assertPasses(level, solved)
        assertFails(level, level.circuit())
        assertEquals(2 + 4, cycles(level, solved, "copy one word"))
        assertEquals(6 + 4, cycles(level, solved, "copy three words"))
        assertTrue(level.tests.any { it.program.lines().count { line -> line.startsWith("lw") } == 3 })
    }

    @Test
    fun `reorder level takes 13 cycles in the given order and 11 reordered`() {
        val level = level("5-4-reorder-code")
        val task = level.program!!
        assertSameBoard(EraFive.solution, level.circuit())
        assertTrue(level.preplaced.all { it.locked })
        assertEquals(7, task.maxInstructions)
        assertEquals(listOf("0x10C", "0x110"), task.checkMemory)
        assertEquals(2, level.tests.size)
        assertNotEquals(level.tests[0].memory, level.tests[1].memory)
        assertEquals(11, task.maxCycles)
        assertEquals(Limits(), level.limits)
        assertIs<Verdict.Pass>(TestBench.run(level, level.circuit(), task.solution))
        assertEquals(Verdict.TooSlow(level.tests[0].name, 11, 13), TestBench.run(level, level.circuit(), task.starter))
        assertEquals(2 * (7 + 4), totalCycles(level, level.circuit(), task.solution))
        val unlimited = level.copy(program = task.copy(maxCycles = null))
        assertEquals(2 * 13, totalCycles(unlimited, level.circuit(), task.starter))
        val pass = TestBench.run(level, level.circuit(), task.solution) as Verdict.Pass
        val instructions = level.tests.sumOf {
            ReferenceCpu.run((assemble(task.solution) as AssemblyResult.Success).program, it.startState()).states.lastIndex
        }
        assertEquals(2 * 7, instructions)
        assertEquals(Score(cycles = 2 * 11, cpi = (2 * 11).toDouble() / instructions, parts = level.preplaced.size), pass.score)
    }

    @Test
    fun `reorder level rejects a reordering that changes the result`() {
        val level = level("5-4-reorder-code")
        val wrong = "lw t1, 0(t0)\nlw t2, 4(t0)\nlw t4, 8(t0)\nsw t3, 12(t0)\nadd t3, t1, t2\nadd t5, t1, t4\nsw t5, 16(t0)"
        assertIs<Verdict.Fail>(TestBench.run(level, level.circuit(), wrong))
        val slowAndWrong = "lw t1, 0(t0)\nlw t2, 4(t0)\nadd t3, t1, t2\nlw t4, 8(t0)\nsw t3, 12(t0)\nadd t5, t1, t4"
        assertIs<Verdict.Fail>(TestBench.run(level, level.circuit(), slowAndWrong))
        assertIs<Verdict.NotAllowed>(TestBench.run(level, level.circuit(), "addi t1, x0, 1"))
    }

    private fun totalCycles(level: Level, circuit: Circuit, program: String): Int =
        (TestBench.run(level, circuit, program) as Verdict.Pass).score.cycles

    @Test
    fun `flush level starts without the two or gates and its solution is the forwarding pipeline`() {
        val level = level("6-1-flush")
        assertBoard(level, EraFive.flushStart, forwardingBoard)
        assertPalette(level, "OrGate" to 2)
        val gates = setOf(Forwarding.FLUSH_OR, Forwarding.PC_WRITE_OR)
        val solved = played(
            level,
            gates.associateWith { "OrGate" },
            EraFive.flushStartAdded,
            EraFive.solution.wires.filter { w -> w.from.component in gates || w.to.component in gates } +
                listOf(wire("branchAnd.Out", "ifId.Flush"), wire("branchAnd.Out", "exMem.Flush")),
        )
        assertSameBoard(EraFive.solution, solved)
        assertPasses(level, solved)
        assertFails(level, level.circuit())
        assertEquals(2 + 4 + 3, cycles(level, solved, "taken branch over three instructions that write registers"))
        assertEquals(2 + 4 + 3, cycles(level, solved, "load and use behind a taken branch"))
    }

    @Test
    fun `flush level fails on the load behind a branch when the pc write skips the second or gate`() {
        val level = level("6-1-flush")
        val direct = EraFive.solution.let {
            Circuit(
                it.components - Forwarding.PC_WRITE_OR,
                it.wires.filter { w -> Forwarding.PC_WRITE_OR !in listOf(w.from.component, w.to.component) } +
                    wire("hazardUnit.PCWrite", "pc.Write"),
            )
        }
        for (test in level.tests.dropLast(1)) {
            assertPasses(level.copy(tests = listOf(test)), direct)
        }
        assertEquals("load and use behind a taken branch", failedTest(level, direct))
        assertPasses(level, EraFive.solution)
    }

    private fun assertNotEquals(a: Any?, b: Any?) = assertFalse(a == b)
}
