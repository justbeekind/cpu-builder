package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.core.asm.AsmError
import edu.uconn.cpubuilder.core.circuit.CircuitError
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.components.Stage
import edu.uconn.cpubuilder.core.machine.PipelineStatus
import edu.uconn.cpubuilder.game.bench.Difference
import edu.uconn.cpubuilder.game.bench.Score
import edu.uconn.cpubuilder.game.bench.Verdict
import edu.uconn.cpubuilder.game.level.Compare
import edu.uconn.cpubuilder.game.level.LevelLoader
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DescribeTest {
    private val levels = LevelLoader.loadAll()
    private val fetch = levels.first { it.id == "1-1-fetch" }
    private val sum = levels.first { it.id == "3-4-sum-array" }
    private val test = "four instructions in a row"

    @Test
    fun `pc difference names the instruction`() {
        assertEquals(
            "Test \"$test\": after instruction 1 (add t0, t1, t2) the PC should be 0x00000004 but it is undefined.",
            describe(Verdict.Fail(test, 0, Difference.Pc(4, null)), fetch),
        )
        assertEquals(
            "Test \"$test\": after instruction 3 (and s1, s2, s3) the PC should be 0x0000000C but it is 0x00000008.",
            describe(Verdict.Fail(test, 2, Difference.Pc(12, 8)), fetch),
        )
    }

    @Test
    fun `register difference`() {
        assertEquals(
            "Test \"$test\": after instruction 1 (add t0, t1, t2) register t0 (x5) should be 0x00000063 but is 0x00000000.",
            describe(Verdict.Fail(test, 0, Difference.Register(5, 0x63, 0)), fetch),
        )
    }

    @Test
    fun `memory difference`() {
        assertEquals(
            "Test \"$test\": after instruction 2 (sub t3, t4, t5) memory word 0x00000100 should be 0x0000000C but is 0x00000000.",
            describe(Verdict.Fail(test, 1, Difference.MemoryWord(0x100, 12, 0)), fetch),
        )
    }

    @Test
    fun `a program level failure is judged at the end`() {
        assertEquals(
            "Test \"one word\": at the end of the program register a0 (x10) should be 0x0000002A but is 0x00000001.",
            describe(Verdict.Fail("one word", 9, Difference.Register(10, 42, 1)), sum),
        )
    }

    @Test
    fun `a pipelined failure is judged when the program finished`() {
        assertEquals(
            "Test \"$test\": when the program finished register t1 (x6) should be 0x0000000C but is 0xFFFFFFFB.",
            describe(Verdict.Fail(test, 14, Difference.Register(6, 12, -5), atEnd = true), fetch),
        )
    }

    @Test
    fun `missing parts`() {
        assertEquals(
            "The board has no register file for this level to check.",
            describe(Verdict.Fail(test, 0, Difference.MissingPart(Compare.REGISTERS)), fetch),
        )
        assertEquals(
            "The board has no PC for this level to check.",
            describe(Verdict.Fail(test, 0, Difference.MissingPart(Compare.PC)), fetch),
        )
        assertEquals(
            "The board has no data memory for this level to check.",
            describe(Verdict.Fail(test, 0, Difference.MissingPart(Compare.MEMORY)), fetch),
        )
    }

    @Test
    fun `wiring error reuses the banner wording`() {
        val error = CircuitError.MultipleDrivers(PortRef("pc", "In"), listOf(PortRef("a", "Out"), PortRef("b", "Out")))
        assertEquals(
            "Wiring error: pc.In is driven by more than one output: a.Out, b.Out. Remove all but one of these wires.",
            describe(Verdict.WiringError(listOf(error)), fetch),
        )
    }

    @Test
    fun `program problems`() {
        assertEquals(
            "Line 3: unknown register `x32`",
            describe(Verdict.ProgramError(listOf(AsmError(3, "unknown register `x32`"))), sum),
        )
        assertEquals("`slli` is not allowed in this level (line 2).", describe(Verdict.NotAllowed(2, "slli"), sum))
        assertEquals(
            "Your program is 12 instructions long; the limit is 8.",
            describe(Verdict.TooLong(8, 12), sum),
        )
        assertEquals(
            "Test \"x\" was still running after 2000 cycles.",
            describe(Verdict.DidNotFinish("x", 2000), sum),
        )
    }

    @Test
    fun `budget, part limit and pipeline verdicts read as sentences`() {
        assertEquals(
            "Test \"x\": the program is correct but took 13 cycles; the limit is 11.",
            describe(Verdict.TooSlow("x", 11, 13), sum),
        )
        assertEquals(
            "This board uses 21 parts; the limit for this level is 19.",
            describe(Verdict.TooManyParts(19, 21), fetch),
        )
        assertEquals(
            "The pipeline needs exactly one IF/ID, ID/EX, EX/MEM and MEM/WB register. Missing: MEM/WB.",
            describe(Verdict.IncompletePipeline(PipelineStatus.Incomplete(listOf(Stage.MEM_WB), emptyList())), fetch),
        )
        assertEquals(
            "The pipeline needs exactly one IF/ID, ID/EX, EX/MEM and MEM/WB register. There are two IF/ID registers.",
            describe(Verdict.IncompletePipeline(PipelineStatus.Incomplete(emptyList(), listOf(Stage.IF_ID))), fetch),
        )
    }

    @Test
    fun `pass reports the score`() {
        assertTrue(fetch.palette.isNotEmpty())
        assertEquals(
            "The test passes. 4 cycles, CPI 1.00, 1 part.",
            describe(Verdict.Pass(Score(4, 1.0, 1)), fetch),
        )
        assertTrue(sum.palette.isEmpty(), "a level with no palette does not count parts")
        assertEquals(
            "All 3 tests pass. 41 cycles, CPI 1.00.",
            describe(Verdict.Pass(Score(41, 1.0, 18)), sum),
        )
    }

    @Test
    fun `test marks follow the first failure`() {
        assertEquals(listOf(null, null, null), testMarks(sum, null))
        assertEquals(listOf(true, true, true), testMarks(sum, Verdict.Pass(Score(1, 1.0, 1))))
        assertEquals(
            listOf(true, false, null),
            testMarks(sum, Verdict.Fail("one word", 3, Difference.Register(10, 1, 2))),
        )
        assertEquals(listOf(null, null, null), testMarks(sum, Verdict.TooLong(1, 2)))
    }
}
