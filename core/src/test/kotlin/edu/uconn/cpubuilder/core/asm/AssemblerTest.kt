package edu.uconn.cpubuilder.core.asm

import edu.uconn.cpubuilder.core.isa.Instruction
import edu.uconn.cpubuilder.core.isa.Op
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class AssemblerTest {
    private fun ok(source: String, base: Int = 0): Program =
        when (val r = assemble(source, base)) {
            is AssemblyResult.Success -> r.program
            is AssemblyResult.Failure -> fail("expected success, got ${r.errors}")
        }

    private fun word(line: String): Int = ok(line).words.single().word
    private fun instr(line: String): Instruction = ok(line).words.single().instruction

    @Test
    fun emptySourceHasNoWords() {
        assertEquals(emptyList(), ok("").words)
        assertEquals(emptyList(), ok("  # only a comment\n\n").words)
    }

    @Test
    fun lecture18Loop() {
        val p = ok(
            """
            Loop: slli x10, x22, 2      # 0x002B1513
                  add  x10, x10, x25    # 0x01950533
                  lw   x9, 0(x10)       # 0x00052483
                  bne  x9, x24, Exit    # 0x01849663
                  addi x22, x22, 1      # 0x001B0B13
                  beq  x0, x0, Loop     # 0xFE0006E3
            Exit:
            """.trimIndent(),
            base = 80000,
        )
        assertEquals(
            listOf(0x002B1513, 0x01950533, 0x00052483, 0x01849663, 0x001B0B13, 0xFE0006E3.toInt()),
            p.words.map { it.word },
        )
        assertEquals(mapOf("Loop" to 80000, "Exit" to 80024), p.labels)
        assertEquals((0..5).map { 80000 + 4 * it }, p.words.map { it.address })
        assertEquals(80000, p.baseAddress)
        assertEquals(1, p.words[0].line)
        assertEquals("slli x10, x22, 2", p.words[0].source)
        assertEquals(6, p.words[5].line)
        assertEquals("beq  x0, x0, Loop", p.words[5].source)
    }

    @Test
    fun lecture12WhileLoop() {
        val p = ok(
            """
                  addi s0, x0, 0
                  addi s1, x0, 0
                  addi s2, x0, 100
            loop: bge  s0, s2, exit
                  add  s1, s1, s0
                  addi s0, s0, 1
                  beq  x0, x0, loop
            exit:
            """.trimIndent(),
        )
        assertEquals(16, p.words[3].instruction.imm)
        assertEquals(-12, p.words[6].instruction.imm)
        assertEquals(mapOf("loop" to 12, "exit" to 28), p.labels)
        assertEquals(8, p.words[0].instruction.rd)
        assertEquals(9, p.words[1].instruction.rd)
        assertEquals(18, p.words[2].instruction.rd)
    }

    @Test
    fun lecture18Offsets() {
        val p = ok(
            """
            I1: add s0, s0, t0
            I2: bne x8, x9, I7
            I3: NOP
            I4: NOP
            I5: NOP
            I6: NOP
            I7: beq x0, x0, I1
            I8: NOP
            I9: NOP
            """.trimIndent(),
        )
        assertEquals(20, p.words[1].instruction.imm)
        assertEquals(-24, p.words[6].instruction.imm)
        assertEquals(0x00000013, p.words[2].word)
        assertTrue(p.words[2].isPseudo)
        assertTrue(!p.words[0].isPseudo)
    }

    @Test
    fun lecture17Abs() {
        val p = ok(
            """
            abs:
                  bge  a0, x0, exit   # n < 0?
                  sub  a0, x0, a0     # rv = -n
            exit:
                  jalr x0, ra, 0      # return
                  addi a0, x0, -2
                  jal  ra, abs
            """.trimIndent(),
        )
        assertEquals(8, p.words[0].instruction.imm)
        assertEquals(-16, p.words[4].instruction.imm)
        assertEquals(1, p.words[4].instruction.rd)
        val a = ok("abs: nop\njal abs").words[1].word
        val b = ok("abs: nop\njal ra, abs").words[1].word
        assertEquals(b, a)
        assertEquals(word("jalr x0, ra, 0"), word("jalr x0, 0(ra)"))
        assertEquals(word("jalr x0, ra, 0"), 0x00008067)
    }

    @Test
    fun singleLineEncodings() {
        assertEquals(0x010A2503, word("lw x10, 16(x20)"))
        assertEquals(0xFF452E23.toInt(), word("sw x20, -4(x10)"))
        assertEquals(0xABCDE0B7.toInt(), word("lui x1, 0xABCDE"))
        assertEquals(0x003100B3, word("ADD x1, x2, x3"))
        assertEquals(word("add x10, x9, x0"), word("add x10, s1, zero"))
        assertEquals(word("addi s1, x0, 48"), word("addi s1, x0, '0'"))
        assertEquals(word("addi s1, x0, 48"), word("addi s1, x0, 0x30"))
        assertEquals(48, instr("addi s1, x0, '0'").imm)
        assertEquals(65, instr("addi s1, x0, 'A'").imm)
        assertEquals(-802, instr("addi s1, s1, 0xFFFFFCDE").imm)
        assertEquals(-1348, instr("lw x1, 0xFFFFFABC(x3)").imm)
        assertEquals(0xFE9 shl 12, instr("Lui t1, 0x00FE9").imm)
        assertEquals(Instruction(Op.LB, rd = 1, rs1 = 2, imm = 3), instr("lb x1, 3(x2)"))
        assertEquals(Instruction(Op.LBU, rd = 1, rs1 = 2, imm = -3), instr("lbu x1, -3(x2)"))
        assertEquals(Instruction(Op.SB, rs1 = 2, rs2 = 1, imm = 7), instr("sb x1, 7(x2)"))
        assertEquals(Instruction(Op.SLLI, rd = 1, rs1 = 2, imm = 31), instr("slli x1, x2, 31"))
        assertEquals(Instruction(Op.ADDI, rd = 1, rs1 = 2, imm = 2047), instr("addi x1, x2, 2047"))
        assertEquals(Instruction(Op.ADDI, rd = 1, rs1 = 2, imm = -2048), instr("addi x1,x2,-2048"))
    }

    @Test
    fun pseudoInstructions() {
        assertEquals(Instruction(Op.ADDI), instr("nop"))
        assertEquals(Instruction(Op.ADDI, rd = 5, rs1 = 6), instr("mv t0, t1"))
        assertEquals(Instruction(Op.SUB, rd = 5, rs1 = 0, rs2 = 6), instr("neg t0, t1"))
        assertEquals(Instruction(Op.XORI, rd = 5, rs1 = 6, imm = -1), instr("not t0, t1"))
        assertEquals(Instruction(Op.ADDI, rd = 5, rs1 = 0, imm = 100), instr("li t0, 100"))
        val j = ok("loop: nop\nj loop").words[1]
        assertEquals(Instruction(Op.JAL, rd = 0, imm = -4), j.instruction)
        assertEquals(ok("loop: nop\njal x0, loop").words[1].word, j.word)
        assertTrue(j.isPseudo)
        assertTrue(ok("mv t0, t1").words[0].isPseudo)
    }

    @Test
    fun multipleLabelsOnOneInstruction() {
        val p = ok("L1:\nL2: ADD x1, x2, x0")
        assertEquals(1, p.words.size)
        assertEquals(mapOf("L1" to 0, "L2" to 0), p.labels)
        assertEquals(2, p.words[0].line)
        assertEquals("ADD x1, x2, x0", p.words[0].source)
    }

    @Test
    fun labelCasingAndSpacing() {
        val p = ok("  Top : nop\n  beq x0,x0,Top")
        assertEquals(mapOf("Top" to 0), p.labels)
        assertEquals(-4, p.words[1].instruction.imm)
    }
}
