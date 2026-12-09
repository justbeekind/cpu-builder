package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.asm.AssemblyResult
import edu.uconn.cpubuilder.core.asm.Program
import edu.uconn.cpubuilder.core.asm.assemble
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.cpu.CpuState
import edu.uconn.cpubuilder.core.cpu.Memory
import edu.uconn.cpubuilder.core.cpu.Outcome
import edu.uconn.cpubuilder.core.cpu.ReferenceCpu
import edu.uconn.cpubuilder.core.machine.CircuitRun
import edu.uconn.cpubuilder.core.machine.machineView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class ExtendedDatapathTest {
    private val s0 = 8
    private val s1 = 9
    private val a0 = 10
    private val s2 = 18
    private val t0 = 5
    private val t1 = 6

    private fun program(source: String, base: Int = 0): Program =
        when (val r = assemble(source.trimIndent(), base)) {
            is AssemblyResult.Success -> r.program
            is AssemblyResult.Failure -> fail("assembly failed: ${r.errors}")
        }

    /** Runs [source] on the extended datapath and the reference CPU, comparing after every instruction; returns the final state. */
    private fun matchesReference(source: String, registers: Map<Int, Int> = emptyMap(), memory: Memory = Memory.EMPTY): CpuState {
        val base = 0x100
        val p = program(source, base)
        val initial = CpuState.initial(base, registers, memory)
        val reference = ReferenceCpu.run(p, initial)
        assertEquals(Outcome.Halted, reference.outcome, source)
        val run = CircuitRun(extendedDatapath(), p, initial)
        reference.states.forEachIndexed { i, expected ->
            assertEquals(expected, run[i].machine.toCpuState(), "after $i instructions of: $source")
        }
        assertTrue(run.isHalted(reference.states.size - 1))
        return reference.states.last()
    }

    @Test
    fun `circuit is well formed with every input driven once`() {
        val circuit = extendedDatapath()
        assertEquals(emptyList(), circuit.check())
        assertEquals(18, circuit.components.size)
        assertEquals(42, circuit.wires.size)
        for ((id, component) in circuit.components) {
            for (input in component.inputs) {
                assertEquals(1, circuit.wires.count { it.to == PortRef(id, input.name) }, "$id.${input.name}")
            }
        }
    }

    @Test
    fun `lecture datapath is unchanged`() {
        val lecture = singleCycleDatapath()
        assertEquals(15, lecture.components.size)
        assertEquals(33, lecture.wires.size)
        assertEquals(1, (lecture.components.getValue(SingleCycle.CONTROL) as MainControl).outputs.first { it.name == "MemtoReg" }.width)
        assertEquals(6, lecture.components.getValue(SingleCycle.INSTRUCTION_MEMORY).outputs.size)
    }

    @Test
    fun `R-type instructions including xor`() {
        val regs = mapOf(s1 to 0x12F0_00F3, s2 to 0x0F0F_0F0F, t0 to -7)
        for (op in listOf("add", "sub", "and", "or", "xor")) {
            matchesReference("$op a0, s1, s2", regs)
            matchesReference("$op a0, t0, s2", regs)
        }
        assertEquals(0x1DFF_0FFC, matchesReference("xor a0, s1, s2", regs).registers[a0])
    }

    @Test
    fun `addi with a negative immediate`() {
        assertEquals(93, matchesReference("addi a0, s1, -7", mapOf(s1 to 100)).registers[a0])
        matchesReference("addi a0, x0, -2048")
        matchesReference("addi a0, s1, 2047", mapOf(s1 to -1))
    }

    @Test
    fun `lw and sw`() {
        matchesReference("lw a0, -8(s1)", mapOf(s1 to 0x2008), Memory.ofWords(mapOf(0x2000 to -123456)))
        val after = matchesReference("sw s2, 12(s1)", mapOf(s1 to 0x2000, s2 to 0x7BCD_1234))
        assertEquals(0x7BCD_1234, after.memory.loadWord(0x200C))
    }

    @Test
    fun `beq and bne taken and not taken`() {
        val source = { op: String ->
            """
            $op s1, s2, end
            addi t0, t0, 1
            addi t0, t0, 1
            end: addi t1, t1, 1
            """
        }
        for (op in listOf("beq", "bne")) {
            val equal = matchesReference(source(op), mapOf(s1 to 33, s2 to 33))
            val differ = matchesReference(source(op), mapOf(s1 to 33, s2 to 34))
            val (taken, notTaken) = if (op == "beq") equal to differ else differ to equal
            assertEquals(0, taken.registers[t0], op)
            assertEquals(2, notTaken.registers[t0], op)
        }
    }

    @Test
    fun `backward bne`() {
        matchesReference(
            """
            back: addi t0, t0, 1
            bne t0, s1, back
            """,
            mapOf(s1 to 3),
        )
    }

    @Test
    fun `lui`() {
        assertEquals(0x12345000, matchesReference("lui a0, 0x12345").registers[a0])
        assertEquals(-4096, matchesReference("lui a0, 0xFFFFF").registers[a0])
        matchesReference("lui x0, 0x12345")
    }

    @Test
    fun `jal forward`() {
        val after = matchesReference(
            """
            jal ra, end
            addi t0, x0, 1
            end: addi t1, x0, 2
            """,
        )
        assertEquals(0x104, after.registers[1])
        assertEquals(0, after.registers[t0])
        assertEquals(2, after.registers[t1])
    }

    @Test
    fun `jalr`() {
        val after = matchesReference(
            """
            jalr ra, 8(s1)
            addi t0, x0, 1
            addi t1, x0, 2
            """,
            mapOf(s1 to 0x100),
        )
        assertEquals(0x104, after.registers[1])
        assertEquals(0, after.registers[t0])
        assertEquals(2, after.registers[t1])
    }

    @Test
    fun `lecture 1-4 constants with lui and addi`() {
        val after = matchesReference(
            """
            lui s0, 0x12345
            addi s0, s0, 0x678
            lui s1, 0x789AC
            addi s1, s1, -802
            """,
        )
        assertEquals(0x12345678, after.registers[s0])
        assertEquals(0x789ABCDE, after.registers[s1])
    }

    @Test
    fun `counted loop with addi and bne sums 0 to 9`() {
        val after = matchesReference(
            """
            addi s2, x0, 10
            loop: add  s1, s1, s0
                  addi s0, s0, 1
                  bne  s0, s2, loop
            """,
        )
        assertEquals(45, after.registers[s1])
    }

    @Test
    fun `function called twice with jal and returned from with jalr`() {
        val after = matchesReference(
            """
                  addi a0, x0, 5
                  jal  ra, double
                  addi s1, a0, 0
                  jal  ra, double
                  beq  x0, x0, done
            double: add a0, a0, a0
                  jalr x0, 0(ra)
            done:
            """,
        )
        assertEquals(10, after.registers[s1])
        assertEquals(20, after.registers[a0])
    }

    @Test
    fun `array sum reads four words with lw in an addi and bne loop`() {
        val words = mapOf(0x2000 to 11, 0x2004 to -22, 0x2008 to 33, 0x200C to 0x7FFF_0001)
        val after = matchesReference(
            """
            addi s2, s0, 16
            loop: lw   t0, 0(s0)
                  add  s1, s1, t0
                  addi s0, s0, 4
                  bne  s0, s2, loop
            """,
            mapOf(s0 to 0x2000),
            Memory.ofWords(words),
        )
        assertEquals(11 - 22 + 33 + 0x7FFF_0001, after.registers[s1])
    }

    @Test
    fun `unsupported instruction makes control and the next pc undefined`() {
        val circuit = extendedDatapath()
        val run = CircuitRun(circuit, program("auipc t0, 1"), CpuState.initial(0))
        val values = run[0].values
        for (port in listOf("Branch", "MemRead", "MemtoReg", "MemWrite", "ALUSrc", "RegWrite", "ALUOp", "Jump", "Jalr")) {
            assertNull(values[PortRef(SingleCycle.CONTROL, port)], port)
        }
        assertNull(values[PortRef(SingleCycle.PC_SRC_MUX, "Out")])
        assertNull(machineView(circuit, run[1].state).pc)
        assertNull(run[1].machine.pc)
    }
}
