package edu.uconn.cpubuilder.game.bench

import edu.uconn.cpubuilder.core.asm.AsmError
import edu.uconn.cpubuilder.core.asm.AssemblyResult
import edu.uconn.cpubuilder.core.asm.assemble
import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.circuit.CircuitError
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.core.components.Adder
import edu.uconn.cpubuilder.core.components.Constant
import edu.uconn.cpubuilder.core.components.ControlRow
import edu.uconn.cpubuilder.core.components.MainControl
import edu.uconn.cpubuilder.core.components.PipelineRegister
import edu.uconn.cpubuilder.core.components.SingleCycle
import edu.uconn.cpubuilder.core.components.Stage
import edu.uconn.cpubuilder.core.components.forwardingDatapath
import edu.uconn.cpubuilder.core.components.pipelinedDatapath
import edu.uconn.cpubuilder.core.components.singleCycleDatapath
import edu.uconn.cpubuilder.core.cpu.ReferenceCpu
import edu.uconn.cpubuilder.core.machine.PipelineStatus
import edu.uconn.cpubuilder.game.level.Compare
import edu.uconn.cpubuilder.game.level.Level
import edu.uconn.cpubuilder.game.level.LevelKind
import edu.uconn.cpubuilder.game.level.LevelLoader
import edu.uconn.cpubuilder.game.level.LevelTest
import edu.uconn.cpubuilder.game.level.Limits
import edu.uconn.cpubuilder.game.level.circuit
import edu.uconn.cpubuilder.game.level.startState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

private fun wires(vararg pairs: Pair<String, String>) = pairs.map { Wire(PortRef.parse(it.first), PortRef.parse(it.second)) }

class FetchLevelTest {
    private val level = LevelLoader.loadAll().first { it.id == "1-1-fetch" }

    private fun board(vararg wires: Pair<String, String>): Circuit {
        val locked = level.circuit()
        return Circuit(
            locked.components + mapOf("adder" to Adder(), "four" to Constant(4)),
            locked.wires + wires(*wires),
        )
    }

    private val correct = arrayOf(
        "pc.Out" to "adder.A",
        "four.Out" to "adder.B",
        "adder.Sum" to "pc.In",
        "pc.Out" to "instructionMemory.Read address",
    )

    @Test
    fun `correct fetch wiring passes`() {
        val verdict = TestBench.run(level, board(*correct))
        assertEquals(Verdict.Pass(Score(cycles = 4, cpi = 1.0, parts = 4)), verdict)
    }

    @Test
    fun `an unconnected adder fails at cycle zero with an undefined pc`() {
        val verdict = TestBench.run(level, board("pc.Out" to "instructionMemory.Read address"))
        assertEquals(
            Verdict.Fail("four instructions in a row", 0, Difference.Pc(expected = 4, actual = null)),
            verdict,
        )
    }

    @Test
    fun `a sum that does not reach the pc fails`() {
        val verdict = TestBench.run(level, board("pc.Out" to "adder.A", "pc.Out" to "adder.B", "adder.Sum" to "pc.In"))
        assertEquals(Verdict.Fail("four instructions in a row", 0, Difference.Pc(expected = 4, actual = 0)), verdict)
    }

    @Test
    fun `comparing registers on a board with no register file is a missing part`() {
        val verdict = TestBench.run(level.copy(compare = listOf(Compare.REGISTERS)), board(*correct))
        assertEquals(Verdict.Fail("four instructions in a row", 0, Difference.MissingPart(Compare.REGISTERS)), verdict)
        val memory = TestBench.run(level.copy(compare = listOf(Compare.MEMORY)), board(*correct))
        assertEquals(Verdict.Fail("four instructions in a row", 0, Difference.MissingPart(Compare.MEMORY)), memory)
    }

    @Test
    fun `wiring errors come back before anything runs`() {
        val verdict = TestBench.run(level, board("pc.Out" to "adder.Nope"))
        assertIs<Verdict.WiringError>(verdict)
        assertIs<CircuitError.UnknownPort>(verdict.errors.single())
    }
}

class LectureDatapathTest {
    private fun level(vararg tests: LevelTest) = Level("lecture", 1, "t", "b", LevelKind.WIRE, tests = tests.toList())

    private fun dataLevel(vararg tests: LevelTest) =
        level(*tests).copy(compare = listOf(Compare.REGISTERS, Compare.MEMORY))

    private val lectureProgram = """
        add t0, a0, a1
        sub t1, a0, a1
        and t2, a0, a1
        or t3, a0, a1
        sw t0, 0(s0)
        lw t4, 0(s0)
        beq t4, t0, skip
        add t5, t5, t5
        skip: add t6, t4, t4
    """.trimIndent()

    private val state = mapOf("a0" to 12, "a1" to 5, "s0" to 0x100)

    @Test
    fun `the lecture datapath passes the seven lecture instructions`() {
        val verdict = TestBench.run(level(LevelTest("seven", lectureProgram, state)), singleCycleDatapath())
        assertEquals(Verdict.Pass(Score(cycles = 8, cpi = 1.0, parts = 15)), verdict)
    }

    @Test
    fun `a branch that is not taken passes too`() {
        val test = LevelTest("not taken", "sw a1, 0(s0)\nlw t4, 0(s0)\nbeq t4, a0, skip\nadd t5, t5, t5\nskip: add t6, t4, t4", state)
        assertEquals(Verdict.Pass(Score(5, 1.0, 15)), TestBench.run(level(test), singleCycleDatapath()))
    }

    private val withoutAluSrc = singleCycleDatapath().let { datapath ->
        datapath.copy(wires = datapath.wires.filterNot { it.to == PortRef.parse("aluSrcMux.Select") })
    }

    @Test
    fun `without ALUSrc the pc still advances and the lw result is what differs`() {
        val test = LevelTest("lw", "lw t0, 0(s0)", state, mapOf("0x100" to 99))
        assertEquals(Verdict.Fail("lw", 0, Difference.Register(5, 99, 0)), TestBench.run(level(test), withoutAluSrc))
    }

    @Test
    fun `without ALUSrc a lw fails at its own cycle`() {
        val test = LevelTest("lw", "lw t0, 0(s0)", state, mapOf("0x100" to 99))
        val verdict = TestBench.run(dataLevel(test), withoutAluSrc)
        assertEquals(Verdict.Fail("lw", 0, Difference.Register(5, 99, 0)), verdict)
    }

    @Test
    fun `without ALUSrc a sw fails at its own cycle`() {
        val test = LevelTest("sw", "sw a0, 0(s0)", state)
        val verdict = TestBench.run(dataLevel(test), withoutAluSrc)
        assertEquals(Verdict.Fail("sw", 0, Difference.MemoryWord(0x100, 12, 0)), verdict)
    }

    @Test
    fun `without ALUSrc the first r-type instruction already differs`() {
        val verdict = TestBench.run(dataLevel(LevelTest("seven", lectureProgram, state)), withoutAluSrc)
        assertEquals(Verdict.Fail("seven", 0, Difference.Register(5, 17, 0)), verdict)
    }

    @Test
    fun `a main control whose lw row does not write the register fails on the first lw`() {
        val lw = MainControl.LECTURE_TABLE.getValue(0b0000011)
        val broken = MainControl(MainControl.LECTURE_TABLE + (0b0000011 to lw.copy(regWrite = 0)))
        val circuit = singleCycleDatapath().let { it.copy(components = it.components + (SingleCycle.CONTROL to broken)) }
        val verdict = TestBench.run(level(LevelTest("seven", lectureProgram, state)), circuit)
        assertEquals(Verdict.Fail("seven", 5, Difference.Register(29, 17, 0)), verdict)
    }

    @Test
    fun `compare lists choose what is checked`() {
        val lw = MainControl.LECTURE_TABLE.getValue(0b0000011)
        val broken = MainControl(MainControl.LECTURE_TABLE + (0b0000011 to lw.copy(regWrite = 0)))
        val circuit = singleCycleDatapath().let { it.copy(components = it.components + (SingleCycle.CONTROL to broken)) }
        val memoryOnly = level(LevelTest("seven", lectureProgram, state)).copy(compare = listOf(Compare.MEMORY))
        assertIs<Verdict.Pass>(TestBench.run(memoryOnly, circuit))
    }

    @Test
    fun `a store whose MemWrite is off leaves memory different`() {
        val control = MainControl(MainControl.LECTURE_TABLE + (0b0100011 to ControlRow(1, null, 0, 0, 0, 0, 0b00)))
        val circuit = singleCycleDatapath().let { it.copy(components = it.components + (SingleCycle.CONTROL to control)) }
        val test = LevelTest("sw", "sw a0, 0(s0)", state)
        assertEquals(Verdict.Fail("sw", 0, Difference.MemoryWord(0x100, 12, 0)), TestBench.run(level(test), circuit))
    }
}

class SumArrayLevelTest {
    private val level = LevelLoader.loadAll().first { it.id == "3-4-sum-array" }
    private val circuit = level.circuit()
    private val solution = level.program!!.solution

    @Test
    fun `the reference solution passes`() {
        val pass = assertIs<Verdict.Pass>(TestBench.run(level, circuit, solution))
        assertEquals(18, pass.score.parts)
        assertEquals(1.0, pass.score.cpi)
        assertTrue(pass.score.cycles > 20)
    }

    @Test
    fun `a wrong sum fails on a0`() {
        val verdict = TestBench.run(level, circuit, "addi a0, x0, 1")
        assertEquals(Verdict.Fail("three positive words", 1, Difference.Register(10, 21, 1)), verdict)
    }

    @Test
    fun `a syntax error is a program error`() {
        val verdict = TestBench.run(level, circuit, "addi a0, a0\nfrob")
        val error = assertIs<Verdict.ProgramError>(verdict)
        assertEquals(listOf(1, 2), error.errors.map(AsmError::line))
    }

    @Test
    fun `an instruction outside the allowed list is rejected`() {
        assertEquals(Verdict.NotAllowed(2, "slli"), TestBench.run(level, circuit, "addi a0, a0, 1\nslli a0, a0, 1"))
    }

    @Test
    fun `a pseudoinstruction counts as the instruction it expands to`() {
        val onlyAnd = level.copy(program = level.program!!.copy(allowed = listOf("and")))
        assertEquals(Verdict.NotAllowed(1, "addi"), TestBench.run(onlyAnd, circuit, "mv a0, a1"))
    }

    @Test
    fun `an endless loop does not finish`() {
        val verdict = TestBench.run(level, circuit, "loop: jal x0, loop")
        assertEquals(Verdict.DidNotFinish("three positive words", 2000), verdict)
    }

    @Test
    fun `too many instructions is too long`() {
        val limited = level.copy(program = level.program!!.copy(maxInstructions = 2))
        assertEquals(Verdict.TooLong(2, 8), TestBench.run(limited, circuit, solution))
    }

    @Test
    fun `a broken board is reported as a wiring error`() {
        val broken = circuit.copy(wires = circuit.wires + wires("pc.Out" to "alu.Nope"))
        assertIs<Verdict.WiringError>(TestBench.run(level, broken, solution))
    }

    @Test
    fun `memory checks compare the words the level names`() {
        val withMemory = level.copy(program = level.program!!.copy(checkRegisters = emptyList(), checkMemory = listOf("0x100")))
        val storing = "addi t0, x0, 77\nlui t1, 0\nsw t0, 256(x0)"
        val verdict = TestBench.run(withMemory, circuit, storing)
        assertEquals(Verdict.Fail("three positive words", 3, Difference.MemoryWord(0x100, 5, 77)), verdict)
    }

    @Test
    fun `encode levels cannot be run on a circuit`() {
        assertFailsWith<IllegalArgumentException> { TestBench.run(level.copy(kind = LevelKind.ENCODE), circuit) }
    }
}

class PipelinedBenchTest {
    private val program = """
        add t0, a0, a1
        sub t1, t0, a1
        sw t1, 0(s0)
        lw t2, 0(s0)
        add t3, t2, t2
        beq t3, t3, done
        add t4, t4, t4
        add t4, t4, t4
        done: or t5, t3, t0
    """.trimIndent()

    private val level = Level(
        "pipe", 4, "t", "b", LevelKind.WIRE,
        tests = listOf(LevelTest("hazards", program, mapOf("a0" to 12, "a1" to 5, "s0" to 0x100))),
        limits = Limits(maxCycles = 60),
    )

    @Test
    fun `forwarding passes dependent instructions, a load-use pair and a taken branch`() {
        val verdict = TestBench.run(level, forwardingDatapath())
        // 7 instructions executed: 7 + 4 cycles to drain, 1 load-use stall, 3 flushed after the taken branch.
        assertEquals(Verdict.Pass(Score(cycles = 15, cpi = 15 / 7.0, parts = 26)), verdict)
    }

    @Test
    fun `no hazard logic fails on the stale register at the end of the run`() {
        val verdict = TestBench.run(level, pipelinedDatapath())
        assertEquals(Verdict.Fail("hazards", 14, Difference.Register(6, 12, -5), atEnd = true), verdict)
    }

    @Test
    fun `a pipeline whose pc is never driven does not finish`() {
        val circuit = forwardingDatapath().let { it.copy(wires = it.wires.filterNot { wire -> wire.to == PortRef.parse("pc.In") }) }
        assertEquals(Verdict.DidNotFinish("hazards", 60), TestBench.run(level, circuit))
    }

    @Test
    fun `the pc is not compared on a pipeline`() {
        val noPc = level.copy(compare = listOf(Compare.PC))
        assertIs<Verdict.Pass>(TestBench.run(noPc, pipelinedDatapath()))
    }

    private fun without(circuit: Circuit, id: String) =
        Circuit(circuit.components - id, circuit.wires.filter { id !in listOf(it.from.component, it.to.component) })

    private fun incomplete(missing: List<Stage> = emptyList(), duplicated: List<Stage> = emptyList()) =
        Verdict.IncompletePipeline(PipelineStatus.Incomplete(missing, duplicated))

    @Test
    fun `a pipeline without MEM-WB is incomplete instead of being judged as single-cycle`() {
        val verdict = TestBench.run(level, without(forwardingDatapath(), "memWb"))
        assertEquals(incomplete(missing = listOf(Stage.MEM_WB)), verdict)
    }

    @Test
    fun `a second IF-ID register is reported as duplicated`() {
        val full = forwardingDatapath()
        val circuit = Circuit(full.components + ("ifId2" to PipelineRegister.ifId()), full.wires)
        assertEquals(incomplete(duplicated = listOf(Stage.IF_ID)), TestBench.run(level, circuit))
    }

    @Test
    fun `an incomplete pipeline is reported for table and program levels too`() {
        val broken = without(forwardingDatapath(), "exMem")
        val expected = incomplete(missing = listOf(Stage.EX_MEM))
        assertEquals(expected, TestBench.run(level.copy(kind = LevelKind.TABLE), broken))
        val sum = LevelLoader.loadAll().first { it.id == "3-4-sum-array" }
        assertEquals(expected, TestBench.run(sum, broken, sum.program!!.solution))
    }

    @Test
    fun `a program level on a single-cycle board has a CPI of one`() {
        val sum = LevelLoader.loadAll().first { it.id == "3-4-sum-array" }
        val solution = sum.program!!.solution
        val program = (assemble(solution) as AssemblyResult.Success).program
        val instructions = sum.tests.sumOf { ReferenceCpu.run(program, it.startState()).states.lastIndex }
        val single = assertIs<Verdict.Pass>(TestBench.run(sum, sum.circuit(), solution))
        assertEquals(instructions, single.score.cycles)
        assertEquals(1.0, single.score.cpi)
    }

    @Test
    fun `a program that is right but over the cycle budget is too slow, a wrong one is not`() {
        val sum = LevelLoader.loadAll().first { it.id == "3-4-sum-array" }
        val task = sum.program!!
        val budget = sum.copy(program = task.copy(maxCycles = 5))
        val verdict = assertIs<Verdict.TooSlow>(TestBench.run(budget, budget.circuit(), task.solution))
        assertEquals(5, verdict.limit)
        assertEquals(sum.tests.first().name, verdict.test)
        assertTrue(verdict.actual > 5)
        assertIs<Verdict.Fail>(TestBench.run(budget, budget.circuit(), "addi a0, x0, 1"))
    }

    @Test
    fun `a board over the part limit is rejected before running`() {
        val limited = level.copy(limits = Limits(maxCycles = 60, maxParts = 20))
        assertEquals(Verdict.TooManyParts(limit = 20, actual = 26), TestBench.run(limited, forwardingDatapath()))
        assertIs<Verdict.Pass>(TestBench.run(level.copy(limits = Limits(maxCycles = 60, maxParts = 26)), forwardingDatapath()))
        val table = limited.copy(kind = LevelKind.TABLE)
        assertEquals(Verdict.TooManyParts(20, 26), TestBench.run(table, forwardingDatapath()))
    }
}
