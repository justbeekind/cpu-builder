package edu.uconn.cpubuilder.core.cpu

import edu.uconn.cpubuilder.core.asm.AssemblyResult
import edu.uconn.cpubuilder.core.asm.Program
import edu.uconn.cpubuilder.core.asm.assemble
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

class ReferenceCpuTest {
    private val s0 = 8
    private val s1 = 9
    private val s2 = 18
    private val s3 = 19
    private val a0 = 10
    private val t0 = 5
    private val t1 = 6
    private val t2 = 7
    private val t3 = 28
    private val ra = 1

    private fun program(source: String, base: Int = 0): Program =
        when (val r = assemble(source.trimIndent(), base)) {
            is AssemblyResult.Success -> r.program
            is AssemblyResult.Failure -> fail("assembly failed: ${r.errors}")
        }

    private fun run(
        source: String,
        registers: Map<Int, Int> = emptyMap(),
        memory: Memory = Memory.EMPTY,
        base: Int = 0,
        maxSteps: Int = 10_000,
    ): RunResult {
        val p = program(source, base)
        return ReferenceCpu.run(p, CpuState.initial(base, registers, memory), maxSteps)
    }

    private fun RunResult.last() = states.last()
    private fun RunResult.reg(n: Int) = last().registers[n]

    private val loadMemory = Memory.EMPTY.storeByte(0x200, 0xAC).storeByte(0x201, 0x81)
        .storeByte(0x202, 0x65).storeByte(0x203, 0x32)

    @Test
    fun whileLoop() {
        val r = run(
            """
                  addi s0, x0, 0
                  addi s1, x0, 0
                  addi s2, x0, 100
            loop: bge  s0, s2, exit
                  add  s1, s1, s0
                  addi s0, s0, 1
                  beq  x0, x0, loop
            exit:
            """,
        )
        assertEquals(Outcome.Halted, r.outcome)
        assertEquals(4950, r.reg(s1))
        assertEquals(100, r.reg(s0))
        assertEquals(405, r.states.size)
    }

    @Test
    fun absCalled() {
        val r = run(
            """
                  addi a0, x0, -2
                  jal  ra, abs
                  beq  x0, x0, done
            abs:  bge  a0, x0, exit
                  sub  a0, x0, a0
            exit: jalr x0, ra, 0
            done:
            """,
        )
        assertEquals(Outcome.Halted, r.outcome)
        assertEquals(2, r.reg(a0))
        assertEquals(8, r.reg(ra))
    }

    @Test
    fun strlen() {
        val memory = "CSE3666".foldIndexed(Memory.EMPTY) { i, m, c -> m.storeByte(0x00FE9010 + i, c.code) }
        val r = run(
            """
                    lui  a0, 0x00FE9
                    addi a0, a0, 0x010
                    jal  ra, strlen
                    addi t0, a0, 0
                    beq  x0, x0, done
            strlen: add  t1, x0, x0
            loop:   add  t0, t1, a0
                    lb   t0, 0(t0)
                    beq  t0, x0, exit
                    addi t1, t1, 1
                    beq  x0, x0, loop
            exit:   addi a0, t1, 0
                    jalr x0, ra, 0
            done:
            """,
            memory = memory,
        )
        assertEquals(Outcome.Halted, r.outcome)
        assertEquals(7, r.reg(t0))
    }

    @Test
    fun arrayCopy() {
        val a = listOf(110, 100, 200, 300, 400, 500, 600, 700)
        val memory = a.foldIndexed(Memory.EMPTY) { i, m, v -> m.storeWord(0x9000 + 4 * i, v) }
        val r = run(
            """
                  addi s4, x0, 8
                  addi s1, x0, 0
            loop: slli t0, s1, 2
                  add  t2, t0, s2
                  lw   t1, 0(t2)
                  add  t3, t0, s3
                  sw   t1, 0(t3)
                  addi s1, s1, 1
                  bne  s1, s4, loop
            """,
            registers = mapOf(s2 to 0x9000, s3 to 0x9100),
            memory = memory,
        )
        assertEquals(Outcome.Halted, r.outcome)
        assertEquals(a, (0 until 8).map { r.last().memory.loadWord(0x9100 + 4 * it) })
        assertEquals(a, (0 until 8).map { r.last().memory.loadWord(0x9000 + 4 * it) })
    }

    @Test
    fun constants() {
        val r = run(
            """
            lui s0, 0x12345
            addi s0, s0, 0x678
            lui s1, 0x789AC
            addi s1, s1, 0xFFFFFCDE
            """,
        )
        assertEquals(0x12345678, r.reg(s0))
        assertEquals(0x789ABCDE, r.reg(s1))
    }

    @Test
    fun shifts() {
        val r = run(
            """
            slli t0, t1, 4
            srli t2, t1, 8
            srai t3, t1, 8
            sll  s0, t1, s3
            srl  s1, t1, s3
            sra  s2, t1, s3
            """,
            registers = mapOf(t1 to 0xA8003C0A.toInt(), s3 to 0x24),
        )
        assertEquals(0x8003C0A0.toInt(), r.reg(t0))
        assertEquals(0x00A8003C, r.reg(t2))
        assertEquals(0xFFA8003C.toInt(), r.reg(t3))
        assertEquals(0x8003C0A0.toInt(), r.reg(s0))
        assertEquals(0x0A8003C0, r.reg(s1))
        assertEquals(0xFA8003C0.toInt(), r.reg(s2))
    }

    @Test
    fun loads() {
        fun load(op: String, offset: Int) = run("$op t0, $offset(x0)", memory = loadMemory).reg(t0)
        assertEquals(0x326581AC, load("lw", 0x200))
        assertEquals(0xFFFFFF81.toInt(), load("lb", 0x201))
        assertEquals(0x81, load("lbu", 0x201))
        assertEquals(0xFFFF81AC.toInt(), load("lh", 0x200))
        assertEquals(0x81AC, load("lhu", 0x200))
    }

    @Test
    fun storesByteAndHalf() {
        val sb = run("sb t3, 0x300(x0)", registers = mapOf(t3 to 0x83828180.toInt()))
        assertEquals(mapOf(0x300 to 0x80), sb.last().memory.words())
        val sh = run("sh t3, 0x300(x0)", registers = mapOf(t3 to 0x83828180.toInt()))
        assertEquals(mapOf(0x300 to 0x8180), sh.last().memory.words())
    }

    @Test
    fun signedVersusUnsigned() {
        val regs = mapOf(t0 to -1, t1 to 1)
        val r = run(
            """
                  slt  s0, t0, t1
                  sltu s1, t0, t1
                  slti s2, t0, 0
                  sltiu a0, t1, -1
                  blt  t0, t1, lt
                  addi s3, x0, 99
            lt:   bltu t0, t1, ltu
                  addi s4, x0, 1
            ltu:  bge  t0, t1, ge
                  addi s5, x0, 2
            ge:   bgeu t0, t1, geu
                  addi s6, x0, 3
            geu:
            """,
            registers = regs,
        )
        assertEquals(1, r.reg(s0))
        assertEquals(0, r.reg(s1))
        assertEquals(1, r.reg(s2))
        assertEquals(1, r.reg(a0))
        assertEquals(0, r.reg(s3))
        assertEquals(1, r.reg(20))
        assertEquals(2, r.reg(21))
        assertEquals(0, r.reg(22))
    }

    @Test
    fun logic() {
        val r = run(
            """
            and  s0, t0, t1
            or   s1, t0, t1
            xor  s2, t0, t1
            andi s3, t0, 0xFF
            ori  a0, t0, 0x0F
            xori t2, t1, -1
            """,
            registers = mapOf(t0 to 0x0F0F, t1 to 0x00FF),
        )
        assertEquals(0x000F, r.reg(s0))
        assertEquals(0x0FFF, r.reg(s1))
        assertEquals(0x0FF0, r.reg(s2))
        assertEquals(0x0F, r.reg(s3))
        assertEquals(0x0F0F, r.reg(a0))
        assertEquals(0xFFFFFF00.toInt(), r.reg(t2))
    }

    @Test
    fun x0StaysZero() {
        val r = run(
            """
            addi x0, x0, 5
            jal  x0, next
            next:
            """,
        )
        assertEquals(0, r.reg(0))
        assertEquals(Outcome.Halted, r.outcome)
    }

    @Test
    fun auipcJumpsAndLinks() {
        val r = run(
            """
            auipc t0, 1
            jal   ra, next
            next: addi t1, ra, 0
            jalr  t2, t3, 1
            """,
            registers = mapOf(t3 to 0x1000_0013),
            base = 0x1000_0000,
        )
        assertEquals(0x1000_1000, r.reg(t0))
        assertEquals(0x1000_0008, r.reg(ra))
        assertEquals(0x1000_0008, r.reg(t1))
        assertEquals(0x1000_0010, r.reg(t2))
        assertEquals(0x1000_0014, r.last().pc)
    }

    @Test
    fun unalignedWordFault() {
        val r = run("lw t0, 2(x0)")
        assertEquals(Outcome.Fault("unaligned word access at 0x00000002"), r.outcome)
        assertEquals(1, r.states.size)
    }

    @Test
    fun unalignedHalfFault() {
        val r = run("sh t0, 0x101(x0)")
        assertEquals(Outcome.Fault("unaligned halfword access at 0x00000101"), r.outcome)
    }

    @Test
    fun pcOutsideProgram() {
        val r = run("jalr x0, t0, 0", registers = mapOf(t0 to 0x40))
        assertEquals(Outcome.Fault("pc 0x00000040 is outside the program"), r.outcome)
        assertEquals(2, r.states.size)
        assertEquals(0x40, r.last().pc)
    }

    @Test
    fun stepLimit() {
        val r = run("loop: beq x0, x0, loop", maxSteps = 50)
        assertEquals(Outcome.StepLimit, r.outcome)
        assertEquals(51, r.states.size)
    }

    @Test
    fun emptyProgramHalts() {
        val r = ReferenceCpu.run(program(""))
        assertEquals(Outcome.Halted, r.outcome)
        assertEquals(1, r.states.size)
    }
}
