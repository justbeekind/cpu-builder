package edu.uconn.cpubuilder.core.asm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

class AssemblerErrorTest {
    private fun errors(source: String): List<AsmError> =
        when (val r = assemble(source)) {
            is AssemblyResult.Success -> fail("expected failure")
            is AssemblyResult.Failure -> r.errors
        }

    private fun assertError(source: String, line: Int, message: String) =
        assertEquals(listOf(AsmError(line, message)), errors(source))

    @Test
    fun unknownRegister() = assertError("add x1, x2, x32", 1, "unknown register `x32`")

    @Test
    fun unknownMnemonic() = assertError("mul a0, a0, t0", 1, "unknown instruction `mul`")

    @Test
    fun immediateOutOfRange() {
        assertError("lw x1, 3666(x3)", 1, "immediate `3666` is out of range (-2048 to 2047)")
        assertError("addi s1, s1, 0xCDE", 1, "immediate `0xCDE` is out of range (-2048 to 2047)")
        assertError("lw x1, 0xabc(x3)", 1, "immediate `0xabc` is out of range (-2048 to 2047)")
    }

    @Test
    fun shiftOutOfRange() = assertError("slli x1, x2, 32", 1, "shift amount `32` is out of range (0 to 31)")

    @Test
    fun upperImmediateOutOfRange() =
        assertError("lui x1, 0x100000", 1, "immediate `0x100000` is out of range (0 to 0xFFFFF)")

    @Test
    fun missingOffset() = assertError("lw x1, (x3)", 1, "missing offset: write `0(x3)`")

    @Test
    fun registerAsOffset() = assertError("lw x1, x2(x3)", 1, "offset must be a number, not register `x2`")

    @Test
    fun undefinedLabel() = assertError("nop\nbeq x0, x0, L1", 2, "undefined label `L1`")

    @Test
    fun duplicateLabel() = assertError("loop: nop\nnop\nloop: nop", 3, "duplicate label `loop`")

    @Test
    fun wrongOperandShape() {
        assertError("add x1, x2", 1, "`add` expects: rd, rs1, rs2")
        assertError("lw x1, 4", 1, "`lw` expects: rd, imm(rs1)")
        assertError("L: beq x0, x0, 8", 1, "`beq` expects: rs1, rs2, label")
        assertError("sw x1, x2, x3", 1, "`sw` expects: rs2, imm(rs1)")
    }

    @Test
    fun branchTooFar() {
        val source = "beq x0, x0, L1\n" + "nop\n".repeat(1249) + "L1:"
        assertError(source, 1, "branch target `L1` is too far (offset 5000)")
    }

    @Test
    fun errorsAreCollectedInLineOrder() {
        val source = "add x1, x2, x32\nnop\nmul a0, a0, t0"
        assertEquals(
            listOf(AsmError(1, "unknown register `x32`"), AsmError(3, "unknown instruction `mul`")),
            errors(source),
        )
    }
}
