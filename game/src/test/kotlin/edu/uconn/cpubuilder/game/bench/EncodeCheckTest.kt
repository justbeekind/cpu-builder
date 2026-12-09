package edu.uconn.cpubuilder.game.bench

import edu.uconn.cpubuilder.game.level.EncodeKind
import edu.uconn.cpubuilder.game.level.EncodeTask
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EncodeCheckTest {
    private val toMachine = EncodeTask(EncodeKind.TO_MACHINE, "lw x10, 16(x20)")
    private val toAssembly = EncodeTask(EncodeKind.TO_ASSEMBLY, "0x010A2503")

    @Test
    fun `to machine accepts hex with and without a prefix and binary`() {
        for (answer in listOf("0x010A2503", "010a2503", "0X010a2503", "0x010A_2503", " 0x010A 2503 ", "0b" + "00000001000010100010010100000011")) {
            assertTrue(TestBench.check(toMachine, answer), answer)
        }
    }

    @Test
    fun `to machine rejects a wrong word and garbage`() {
        for (answer in listOf("0x010A2504", "", "lw", "0xZZ", "0x1_0000_0000_0", "0b102", "19212547")) {
            assertFalse(TestBench.check(toMachine, answer), answer)
        }
    }

    @Test
    fun `to assembly accepts any spelling that assembles to the word`() {
        assertTrue(TestBench.check(toAssembly, "lw x10, 16(x20)"))
        assertTrue(TestBench.check(toAssembly, "lw a0, 16(s4)"))
        assertTrue(TestBench.check(toAssembly, "  LW a0, 0x10(s4)  # load"))
    }

    @Test
    fun `to assembly rejects other instructions and more than one`() {
        assertFalse(TestBench.check(toAssembly, "lw x10, 20(x20)"))
        assertFalse(TestBench.check(toAssembly, "lw x10, 16(x20)\nadd t0, t0, t0"))
        assertFalse(TestBench.check(toAssembly, "garbage"))
        assertFalse(TestBench.check(toAssembly, ""))
    }

    @Test
    fun `to assembly takes a label for a branch target`() {
        val beq = EncodeTask(EncodeKind.TO_ASSEMBLY, "0xFE0006E3", address = 80020)
        assertTrue(TestBench.check(beq, "beq x0, x0, loop"))
        assertTrue(TestBench.check(beq, "beq zero, zero, top # branch back"))
        assertFalse(TestBench.check(beq, "beq x0, x1, loop"))
        assertFalse(TestBench.check(beq, "bne x0, x0, loop"))
        assertFalse(TestBench.check(beq, "beq x0, x0, 80"))
    }

    @Test
    fun `to assembly takes a label for a forward branch and a jump`() {
        val forward = EncodeTask(EncodeKind.TO_ASSEMBLY, "0x00B50663", address = 0)
        assertTrue(TestBench.check(forward, "beq a0, a1, done"))
        assertFalse(TestBench.check(forward, "beq a1, a0, done"))
        val jump = EncodeTask(EncodeKind.TO_ASSEMBLY, "0x008000EF", address = 100)
        assertTrue(TestBench.check(jump, "jal ra, target"))
        assertTrue(TestBench.check(jump, "jal target"))
    }

    @Test
    fun `immediate accepts signed decimal and hex forms`() {
        val task = EncodeTask(EncodeKind.IMMEDIATE, "0xFCB510E3")
        assertTrue(TestBench.check(task, "-64"))
        assertTrue(TestBench.check(task, "0xFFFFFFC0"))
        assertTrue(TestBench.check(task, " -64 "))
        assertFalse(TestBench.check(task, "64"))
        assertFalse(TestBench.check(task, "0x40"))
        assertFalse(TestBench.check(task, "minus sixty four"))
    }
}
