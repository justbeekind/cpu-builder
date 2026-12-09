package edu.uconn.cpubuilder.core.isa

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EncodingTest {
    private val vectors: List<Pair<Instruction, Int>> = listOf(
        Instruction(Op.ADD, rd = 1, rs1 = 2, rs2 = 3) to 0x003100B3,
        Instruction(Op.SUB, rd = 1, rs1 = 2, rs2 = 3) to 0x403100B3,
        Instruction(Op.SUB, rd = 11, rs1 = 10, rs2 = 9) to 0x409505B3,
        Instruction(Op.ADDI, rd = 1, rs1 = 2, imm = 32) to 0x02010093,
        Instruction(Op.SRLI, rd = 1, rs1 = 2, imm = 16) to 0x01015093,
        Instruction(Op.SRAI, rd = 1, rs1 = 2, imm = 16) to 0x41015093,
        Instruction(Op.LW, rd = 1, rs1 = 2, imm = 32) to 0x02012083,
        Instruction(Op.LW, rd = 10, rs1 = 20, imm = 16) to 0x010A2503,
        Instruction(Op.LB, rd = 10, rs1 = 6, imm = 0) to 0x00030503,
        Instruction(Op.SW, rs1 = 2, rs2 = 1, imm = 32) to 0x02112023,
        Instruction(Op.SW, rs1 = 10, rs2 = 20, imm = -4) to 0xFF452E23.toInt(),
        Instruction(Op.LUI, rd = 1, imm = 0xABCDE000.toInt()) to 0xABCDE0B7.toInt(),
        Instruction(Op.BNE, rs1 = 10, rs2 = 11, imm = 2000) to 0x7CB51863,
        Instruction(Op.BNE, rs1 = 10, rs2 = 11, imm = -64) to 0xFCB510E3.toInt(),
        Instruction(Op.BEQ, rs1 = 0, rs2 = 0, imm = -20) to 0xFE0006E3.toInt(),
        Instruction(Op.SLLI, rd = 10, rs1 = 22, imm = 2) to 0x002B1513,
        Instruction(Op.ADD, rd = 10, rs1 = 10, rs2 = 25) to 0x01950533,
        Instruction(Op.LW, rd = 9, rs1 = 10, imm = 0) to 0x00052483,
        Instruction(Op.BNE, rs1 = 9, rs2 = 24, imm = 12) to 0x01849663,
        Instruction(Op.ADDI, rd = 22, rs1 = 22, imm = 1) to 0x001B0B13,
        Instruction(Op.JAL, rd = 0, imm = 0xABD28) to 0x529AB06F,
    )

    @Test
    fun encodesLectureVectors() {
        for ((instruction, word) in vectors) {
            assertEquals(word, encode(instruction), "encode $instruction")
        }
    }

    @Test
    fun decodesLectureVectors() {
        for ((instruction, word) in vectors) {
            assertEquals(instruction, decode(word), "decode 0x${word.toUInt().toString(16)}")
        }
    }

    @Test
    fun immediateGeneration() {
        assertEquals(-64, immediate(0xFCB510E3.toInt()))
        assertEquals(-20, immediate(0xFE0006E3.toInt()))
        assertEquals(0xABD28, immediate(0x529AB06F))
        assertEquals(0xABCDE000.toInt(), immediate(0xABCDE0B7.toInt()))
        assertEquals(0x410, immediate(0x41015093))
        assertEquals(0, immediate(0x003100B3))
        assertEquals(0, immediate(0))
    }

    @Test
    fun rawFields() {
        assertEquals(Fields(opcode = 0x33, rd = 1, funct3 = 0, rs1 = 2, rs2 = 3, funct7 = 0), fields(0x003100B3))
    }

    @Test
    fun decodeRejectsInvalidWords() {
        assertNull(decode(0x00000000))
        assertNull(decode(-1))
        assertNull(decode(0x023100B3))
    }

    @Test
    fun opTable() {
        assertEquals(37, Op.entries.size)
        assertEquals(Op.SRAI, Op.fromMnemonic("SrAi"))
        assertNull(Op.fromMnemonic("nop"))
        assertEquals(setOf(Op.SLLI, Op.SRLI, Op.SRAI), Op.entries.filter { it.isShiftImmediate }.toSet())
    }

    @Test
    fun roundTripsEveryOp() {
        val regs = listOf(0, 1, 31)
        val immI = listOf(-2048, -1, 0, 2047)
        val shifts = listOf(0, 31)
        val immSB = listOf(-4096, -2, 0, 4094)
        val immUJ = listOf(-1048576, 0, 1048574)
        val immU = listOf(0, 0x7FFFF000, 0xFFFFF000.toInt())
        var count = 0
        for (op in Op.entries) {
            val candidates = when (op.format) {
                Format.R -> regs.flatMap { rd -> regs.flatMap { a -> regs.map { b -> Instruction(op, rd, a, b) } } }
                Format.I -> {
                    val imms = if (op.isShiftImmediate) shifts else immI
                    regs.flatMap { rd -> regs.flatMap { a -> imms.map { Instruction(op, rd, a, imm = it) } } }
                }
                Format.S -> regs.flatMap { a -> regs.flatMap { b -> immI.map { Instruction(op, rs1 = a, rs2 = b, imm = it) } } }
                Format.SB -> regs.flatMap { a -> regs.flatMap { b -> immSB.map { Instruction(op, rs1 = a, rs2 = b, imm = it) } } }
                Format.U -> regs.flatMap { rd -> immU.map { Instruction(op, rd = rd, imm = it) } }
                Format.UJ -> regs.flatMap { rd -> immUJ.map { Instruction(op, rd = rd, imm = it) } }
            }
            for (i in candidates) {
                assertEquals(i, decode(encode(i)), "round trip $i")
                count++
            }
        }
        assert(count > 0)
    }
}
