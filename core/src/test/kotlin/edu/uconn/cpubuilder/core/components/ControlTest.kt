package edu.uconn.cpubuilder.core.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AluControlTest {
    private val control = AluControl()

    private fun op(aluOp: Int?, funct: Int?, c: AluControl = control) = c.evaluate(
        "ALU operation",
        listOfNotNull(aluOp?.let { "ALUOp" to it }, funct?.let { "Instruction[30,14-12]" to it }).toMap(),
    )

    @Test
    fun loadStoreAndBranchIgnoreFunct() {
        for (funct in 0..15) {
            assertEquals(0b0010, op(0b00, funct))
            assertEquals(0b0110, op(0b01, funct))
        }
    }

    @Test
    fun rType() {
        assertEquals(0b0010, op(0b10, 0b0000))
        assertEquals(0b0110, op(0b10, 0b1000))
        assertEquals(0b0000, op(0b10, 0b0111))
        assertEquals(0b0001, op(0b10, 0b0110))
    }

    @Test
    fun unlistedFunctIsUndefined() = assertNull(op(0b10, 0b0100))

    @Test
    fun aluOp11MatchesBranchRow() = assertEquals(0b0110, op(0b11, 0b0000))

    @Test
    fun nullOperationIsUndefined() =
        assertNull(op(0, 0, AluControl(listOf(AluControlRow("XXXXXX", null), AluControlRow("XXXXXX", 2)))))

    @Test
    fun undefinedInputs() {
        assertNull(op(null, 0))
        assertNull(op(0, null))
    }
}

class MainControlTest {
    private val control = MainControl()
    private val names = listOf("Branch", "MemRead", "MemtoReg", "MemWrite", "ALUSrc", "RegWrite", "ALUOp")

    private fun outputs(opcode: Int?, c: MainControl = control) =
        names.map { c.evaluate(it, if (opcode == null) emptyMap() else mapOf("Instruction[6-0]" to opcode)) }

    @Test
    fun lectureTable() {
        assertEquals(listOf(0, 0, 0, 0, 0, 1, 0b10), outputs(0b0110011))
        assertEquals(listOf(0, 1, 1, 0, 1, 1, 0b00), outputs(0b0000011))
        assertEquals(listOf(0, 0, 0, 1, 1, 0, 0b00), outputs(0b0100011))
        assertEquals(listOf(1, 0, 0, 0, 0, 0, 0b01), outputs(0b1100011))
    }

    @Test
    fun unknownOpcodeIsUndefined() = assertEquals(List(7) { null }, outputs(0b0010011))

    @Test
    fun undefinedInput() = assertEquals(List(7) { null }, outputs(null))

    @Test
    fun customTableIsHonoured() {
        val custom = MainControl(mapOf(0b0010011 to ControlRow(1, 0, 1, 0, 0, 0, 0b11)))
        assertEquals(listOf(0, 0, 0, 0, 1, 1, 0b11), outputs(0b0010011, custom))
        assertEquals(List(7) { null }, outputs(0b0110011, custom))
    }
}
