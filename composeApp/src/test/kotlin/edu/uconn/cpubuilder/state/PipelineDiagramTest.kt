package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.core.asm.AssemblyResult
import edu.uconn.cpubuilder.core.asm.Program
import edu.uconn.cpubuilder.core.asm.assemble
import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.components.forwardingDatapath
import edu.uconn.cpubuilder.core.components.pipelinedDatapath
import edu.uconn.cpubuilder.core.cpu.CpuState
import edu.uconn.cpubuilder.core.cpu.Memory
import edu.uconn.cpubuilder.core.machine.CircuitRun
import edu.uconn.cpubuilder.core.machine.Slot
import edu.uconn.cpubuilder.core.machine.StageView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class PipelineDiagramTest {
    private fun program(source: String, base: Int = 0): Program =
        when (val result = assemble(source.trimIndent(), base)) {
            is AssemblyResult.Success -> result.program
            is AssemblyResult.Failure -> fail("assembly failed: ${result.errors}")
        }

    /** Every cycle of the run up to the halt. */
    private fun diagram(circuit: Circuit, program: Program, start: CpuState): PipelineDiagram {
        val run = CircuitRun(circuit, program, start)
        val halt = (0..200).first { run.isHalted(it) }
        return pipelineDiagram((0..halt).map { run[it].stages!! }, program)
    }

    /** Row [index] as space-separated cells, "." for an empty one, without the empty cells after the last stage. */
    private fun PipelineDiagram.row(index: Int) =
        rows[index].cells.dropLastWhile { it.isEmpty() }.joinToString(" ") { it.ifEmpty { "." } }

    @Test
    fun `lecture 3-4 shows five instructions each shifted by one cycle`() {
        val source = program(
            """
            lw  x10, 40(x1)
            sub x11, x2, x3
            add x12, x3, x4
            lw  x13, 48(x1)
            add x14, x5, x6
            """,
            base = 0x3000,
        )
        val start = CpuState.initial(
            pc = 0x3000,
            registers = mapOf(1 to 0x100, 2 to 50, 3 to 8, 4 to 3, 5 to 7, 6 to 0x30),
            memory = Memory.ofWords(mapOf(0x128 to 1111, 0x130 to 2222)),
        )
        val result = diagram(pipelinedDatapath(), source, start)
        assertEquals(listOf("lw x10, 40(x1)", "sub x11, x2, x3", "add x12, x3, x4", "lw x13, 48(x1)", "add x14, x5, x6"), result.rows.map { it.label })
        assertEquals("IF ID EX MEM WB", result.row(0))
        assertEquals(". IF ID EX MEM WB", result.row(1))
        assertEquals(". . IF ID EX MEM WB", result.row(2))
        assertEquals(". . . IF ID EX MEM WB", result.row(3))
        assertEquals(". . . . IF ID EX MEM WB", result.row(4))
        assertEquals(10, result.cycles)
    }

    @Test
    fun `lecture 3-6 load-use shows dashes for the stalled instructions`() {
        val source = program(
            """
            lw  x2, 20(x1)
            and x4, x2, x5
            or  x8, x2, x6
            add x9, x4, x2
            """,
        )
        val start = CpuState.initial(registers = mapOf(1 to 0x100, 5 to 0b1100, 6 to 1), memory = Memory.ofWords(mapOf(0x114 to 0b1010)))
        val result = diagram(forwardingDatapath(), source, start)
        assertEquals("IF ID EX MEM WB", result.row(0))
        assertEquals(". IF ID - EX MEM WB", result.row(1))
        assertEquals(". . IF - ID EX MEM WB", result.row(2))
        assertEquals(". . . . IF ID EX MEM WB", result.row(3))
    }

    @Test
    fun `lecture 3-7 misprediction ends the flushed rows early and starts the target in cycle five`() {
        val source = program(
            """
            I1: beq x1, x0, I9
            I2: and x12, x2, x5
            I3: or  x13, x6, x2
            I4: add x14, x2, x2
            I5: add x15, x2, x2
            I6: add x15, x2, x2
            I7: add x15, x2, x2
            I8: add x15, x2, x2
            I9: sub x7, x8, x9
            """,
        )
        val start = CpuState.initial(registers = mapOf(2 to 6, 5 to 3, 6 to 9, 8 to 50, 9 to 8))
        val result = diagram(forwardingDatapath(), source, start)
        assertEquals(5, result.rows.size)
        assertEquals("IF ID EX MEM WB", result.row(0))
        assertEquals(". IF ID EX", result.row(1))
        assertEquals(". . IF ID", result.row(2))
        assertEquals(". . . IF", result.row(3))
        assertEquals(". . . . IF ID EX MEM WB", result.row(4))
        assertEquals("sub x7, x8, x9", result.rows[4].label)
        assertEquals(10, result.cycles)
    }

    @Test
    fun `a stage view and a program give the stage contents with bubbles and empty stages`() {
        val source = program("lw x2, 20(x1)\nand x4, x2, x5\nor x8, x2, x6")
        val view = StageView(listOf(Slot(2, 8), Slot(1, 4), null, Slot(0, 0), null))
        assertEquals(
            listOf("IF" to "or x8, x2, x6", "ID" to "and x4, x2, x5", "EX" to BUBBLE, "MEM" to "lw x2, 20(x1)", "WB" to EMPTY_STAGE),
            stageContents(view, source),
        )
        assertEquals(
            listOf("IF" to "lw x2, 20(x1)", "ID" to EMPTY_STAGE, "EX" to EMPTY_STAGE, "MEM" to EMPTY_STAGE, "WB" to EMPTY_STAGE),
            stageContents(StageView(listOf(Slot(0, 0), null, null, null, null)), source),
        )
        assertEquals(
            listOf("IF" to EMPTY_STAGE, "ID" to EMPTY_STAGE, "EX" to EMPTY_STAGE, "MEM" to EMPTY_STAGE, "WB" to "or x8, x2, x6"),
            stageContents(StageView(listOf(null, null, null, null, Slot(2, 8))), source),
        )
    }

    @Test
    fun `source text keeps neither labels nor comments nor runs of spaces`() {
        val source = program("loop:  add   x1,  x1, x2   # sum\n beq x0, x0, loop")
        val view = StageView(listOf(Slot(0, 0), Slot(1, 4), null, null, null))
        assertEquals("add x1, x1, x2", pipelineDiagram(listOf(view), source).rows[0].label)
        assertEquals("beq x0, x0, loop", pipelineDiagram(listOf(view), source).rows[1].label)
    }

    @Test
    fun `the window keeps the last 40 cycles with their true numbers`() {
        val loop = program("loop: beq x0, x0, loop\nadd x1, x1, x1")
        val run = CircuitRun(forwardingDatapath(), loop, CpuState.initial())
        val stages = (0 until 100).map { run[it].stages!! }
        val whole = pipelineDiagram(stages, loop)
        val window = pipelineDiagram(stages.takeLast(DIAGRAM_WINDOW), loop, firstCycle = 60)
        assertEquals(100, whole.cycles)
        assertEquals(DIAGRAM_WINDOW, window.cycles)
        assertEquals(60, window.firstCycle)
        assertTrue(window.rows.all { it.cells.size == DIAGRAM_WINDOW })
        val inside = window.rows.filter { row -> whole.rows.first { it.sequence == row.sequence }.cells.take(60).all { it.isEmpty() } }
        assertTrue(inside.size > 10)
        for (row in inside) {
            assertEquals(whole.rows.first { it.sequence == row.sequence }.cells.drop(60), row.cells)
        }
        assertTrue(window.rows.size < whole.rows.size)
    }

    @Test
    fun `an instruction still in flight at the window start begins with its stage there`() {
        val source = program("add x1, x1, x1\nadd x2, x2, x2\nadd x3, x3, x3")
        val stages = listOf(
            StageView(listOf(Slot(0, 0), null, null, null, null)),
            StageView(listOf(Slot(1, 4), Slot(0, 0), null, null, null)),
            StageView(listOf(Slot(2, 8), Slot(1, 4), Slot(0, 0), null, null)),
        )
        val result = pipelineDiagram(stages.takeLast(2), source, firstCycle = 6)
        assertEquals(6, result.firstCycle)
        assertEquals(listOf(0, 1, 2), result.rows.map { it.sequence })
        assertEquals(listOf("ID", "EX"), result.rows[0].cells)
        assertEquals(listOf("IF", "ID"), result.rows[1].cells)
        assertEquals(listOf("", "IF"), result.rows[2].cells)
    }
}
