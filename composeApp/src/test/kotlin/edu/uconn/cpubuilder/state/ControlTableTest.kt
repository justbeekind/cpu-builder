package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.core.circuit.Component
import edu.uconn.cpubuilder.core.components.Alu
import edu.uconn.cpubuilder.core.components.AluControl
import edu.uconn.cpubuilder.core.components.AluControlRow
import edu.uconn.cpubuilder.core.components.ControlRow
import edu.uconn.cpubuilder.core.components.MainControl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ControlTableTest {
    private val main = MainControl()
    private val extended = MainControl(MainControl.EXTENDED_TABLE, extended = true)
    private val blankMain = listOf("0110011", "0000011", "0100011", "1100011")
    private val blankAlu = listOf("1X0000", "1X1000", "1X0111", "1X0110")

    private fun open(original: Component<*>, blank: List<String>, saved: List<String>? = null) =
        assertNotNull(openTable(original, blank, saved))

    private fun ControlTable.cells(row: Int) = view.rows[row].cells

    private fun ControlTable.press(row: Int, column: Int, times: Int) =
        (1..times).fold(this) { table, _ -> table.cycle(row, column) }

    @Test
    fun `opening blanks the listed rows of a main control and leaves the others`() {
        val table = open(main, listOf("0000011", "0100011"))
        val rows = (table.component as MainControl).table
        assertEquals(ControlRow(null, null, null, null, null, null, null, null, null), rows.getValue(0b0000011))
        assertEquals(ControlRow(null, null, null, null, null, null, null, null, null), rows.getValue(0b0100011))
        assertEquals(MainControl.LECTURE_TABLE.getValue(0b0110011), rows.getValue(0b0110011))
        assertEquals(MainControl.LECTURE_TABLE.getValue(0b1100011), rows.getValue(0b1100011))
        assertEquals(listOf(false, true, true, false), table.view.rows.map { it.editable })
        assertEquals(List(7) { "" }, table.cells(1))
        assertEquals(listOf("0", "0", "1", "0", "0", "0", "10"), table.cells(0))
    }

    @Test
    fun `opening blanks an alu control row but keeps its pattern`() {
        val table = open(AluControl(), blankAlu)
        val rows = (table.component as AluControl).table
        assertEquals(AluControl.LECTURE_TABLE.take(2), rows.take(2))
        assertEquals(AluControl.LECTURE_TABLE.drop(2).map { it.copy(operation = null) }, rows.drop(2))
        assertEquals(listOf("1", "X", "0", "0", "0", "0", ""), table.cells(2))
        assertEquals(listOf(false, false, true, true, true, true), table.view.rows.map { it.editable })
    }

    @Test
    fun `a single bit cell cycles blank 0 1 X and back to blank`() {
        val table = open(main, blankMain)
        val shown = (0..4).map { table.press(0, 0, it).cells(0)[0] }
        assertEquals(listOf("", "0", "1", "X", ""), shown)
        assertEquals(1, (table.press(0, 0, 2).component as MainControl).table.getValue(0b0110011).aluSrc)
    }

    @Test
    fun `ALUOp cycles through the four two bit values`() {
        val table = open(main, blankMain)
        assertEquals(listOf("", "00", "01", "10", "11", "X"), (0..5).map { table.press(1, 6, it).cells(1)[6] })
    }

    @Test
    fun `an extended MemtoReg is two bits and Jump and Jalr are single bits`() {
        val table = open(extended, listOf("0110111"))
        val lui = extended.table.keys.indexOf(0b0110111)
        assertEquals(listOf("ALUSrc", "MemtoReg", "RegWrite", "MemRead", "MemWrite", "Branch", "ALUOp", "Jump", "Jalr"), table.view.headers)
        assertEquals(List(9) { "" }, table.cells(lui))
        assertEquals("11", table.press(lui, 1, 4).cells(lui)[1])
        assertEquals("1", table.press(lui, 7, 2).cells(lui)[7])
        assertEquals("X", table.press(lui, 8, 3).cells(lui)[8])
        assertEquals(ControlRow(null, 3, null, null, null, null, null, null, null), (table.press(lui, 1, 4).component as MainControl).table.getValue(0b0110111))
    }

    @Test
    fun `an alu operation cycles through blank and the codes of the original table`() {
        val table = open(AluControl(), blankAlu)
        assertEquals(listOf("", "0000", "0001", "0010", "0110", ""), (0..5).map { table.press(2, 6, it).cells(2)[6] })
        val extendedAlu = open(AluControl(AluControl.EXTENDED_TABLE), listOf("1X0100"))
        val last = AluControl.EXTENDED_TABLE.lastIndex
        assertEquals(listOf("", "0000", "0001", "0010", "0011", "0110", ""), (0..6).map { extendedAlu.press(last, 6, it).cells(last)[6] })
    }

    @Test
    fun `cells that are not the players to edit do not change`() {
        val table = open(main, listOf("0000011"))
        assertSame(table, table.cycle(0, 0))
        assertSame(table, table.cycle(1, 9))
        assertSame(table, table.cycle(7, 0))
        val alu = open(AluControl(), blankAlu)
        assertSame(alu, alu.cycle(2, 0))
        assertSame(alu, alu.cycle(0, 6))
    }

    @Test
    fun `labels headers and columns follow the lecture slide`() {
        val table = open(main, blankMain)
        assertEquals(listOf("ALUSrc", "MemtoReg", "RegWrite", "MemRead", "MemWrite", "Branch", "ALUOp"), table.view.headers)
        assertEquals(listOf("R-type 0110011", "lw 0000011", "sw 0100011", "beq 1100011"), table.view.rows.map { it.label })
        assertEquals(0, table.view.inputColumns)
        val big = open(extended, emptyList()).view.rows.map { it.label }
        assertEquals(
            listOf("R-type 0110011", "lw 0000011", "sw 0100011", "beq/bne 1100011", "addi 0010011", "lui 0110111", "jal 1101111", "jalr 1100111"),
            big,
        )
        val alu = open(AluControl(), blankAlu).view
        assertEquals(listOf("ALUOp1", "ALUOp0", "I[30]", "I[14]", "I[13]", "I[12]", "ALU operation"), alu.headers)
        assertEquals(6, alu.inputColumns)
        assertEquals(listOf("0", "0", "X", "X", "X", "X", "0010"), alu.rows[0].cells)
    }

    @Test
    fun `an unknown opcode shows its bits only`() {
        val odd = MainControl(mapOf(0b1111111 to ControlRow(0, 0, 0, 0, 0, 0, 0)))
        assertEquals("1111111", open(odd, emptyList()).view.rows.single().label)
    }

    @Test
    fun `the saved table round trips for a main control`() {
        val table = open(main, blankMain).press(0, 0, 2).press(0, 6, 3).press(1, 2, 1).press(3, 5, 2)
        val saved = table.saved()
        assertEquals(blankMain.size, saved.size)
        assertEquals("0110011:1,-,-,-,-,-,2", saved[0])
        assertEquals(table, open(main, blankMain, saved))
        assertEquals(table.component, open(main, blankMain, saved).component)
    }

    @Test
    fun `the saved table round trips for an extended main control and an alu control`() {
        val blank = listOf("0110111", "1101111")
        val table = open(extended, blank).press(5, 1, 4).press(5, 7, 1).press(6, 8, 2)
        assertEquals(table, open(extended, blank, table.saved()))

        val alu = open(AluControl(), blankAlu).press(2, 6, 3).press(3, 6, 4)
        assertEquals(listOf("1X0000:0010", "1X1000:0110", "1X0111:X", "1X0110:X"), alu.saved())
        assertEquals(alu, open(AluControl(), blankAlu, alu.saved()))
    }

    @Test
    fun `a saved table that does not fit the level is ignored`() {
        val fresh = open(main, blankMain)
        val good = fresh.press(0, 0, 1).saved()
        assertEquals(fresh, open(main, blankMain, good.drop(1)))
        assertEquals(fresh, open(main, blankMain, good.map { it.replace("0110011", "0110111") }))
        assertEquals(fresh, open(main, blankMain, good.map { it.substringBefore(',') }))
        assertEquals(fresh, open(main, blankMain, good.map { it.replaceFirst("0,", "5,") }))
        assertEquals(fresh, open(main, blankMain, good.map { it.replace("-", "q") }))
        assertEquals(fresh, open(main, blankMain, listOf("nonsense", "", "", "")))
        val alu = open(AluControl(), blankAlu)
        assertEquals(alu, open(AluControl(), blankAlu, listOf("1X0000:0011", "1X1000:X", "1X0111:X", "1X0110:X")))
        assertEquals(alu, open(AluControl(), blankAlu, listOf("1X0000:2", "1X1000:X", "1X0111:X", "1X0110:X")))
        assertEquals(alu, open(AluControl(), blankAlu, listOf("1X0000:0010")))
        assertEquals(alu, open(AluControl(), blankAlu, blankMain))
    }

    @Test
    fun `a blank cell and a don't care cell hold the same value in the block but differ in the table`() {
        val blank = open(main, blankMain)
        val dontCare = blank.press(0, 0, 3)
        assertEquals((blank.component as MainControl).table.getValue(0b0110011), (dontCare.component as MainControl).table.getValue(0b0110011))
        assertEquals("", blank.cells(0)[0])
        assertEquals("X", dontCare.cells(0)[0])
        assertEquals("0110011:-,-,-,-,-,-,-", blank.saved()[0])
        assertEquals("0110011:X,-,-,-,-,-,-", dontCare.saved()[0])
        assertEquals("X", open(main, blankMain, dontCare.saved()).cells(0)[0])
        assertEquals("", open(main, blankMain, blank.saved()).cells(0)[0])
    }

    @Test
    fun `old saves that wrote X for every untouched cell open with those cells as don't care`() {
        val old = blankMain.map { "$it:X,X,X,X,X,X,X" }
        assertEquals("X", open(main, blankMain, old).cells(0)[0])
    }

    @Test
    fun `withSaved puts back exactly the blank and don't care cells it was given`() {
        val blank = open(main, blankMain)
        val toX = blank.press(0, 0, 3)
        assertEquals("", toX.withSaved(blank.saved()).cells(0)[0])
        assertEquals("X", blank.withSaved(toX.saved()).cells(0)[0])
        assertEquals(toX.component, blank.withSaved(toX.saved()).component)
        assertEquals("1", toX.withSaved(blank.press(0, 0, 2).saved()).cells(0)[0])
        assertEquals(toX, toX.withSaved(listOf("not a table")))
    }

    @Test
    fun `a block that is not a control has no table`() {
        assertNull(openTable(Alu(), emptyList(), null))
    }

    @Test
    fun `withSaved follows the board`() {
        val table = open(main, blankMain)
        val filled = table.press(0, 0, 2)
        assertEquals(filled, table.withSaved(filled.saved()))
        assertTrue(table.withSaved(filled.saved()).view.rows[0].cells[0] == "1")
        val alu = open(AluControl(), blankAlu)
        assertEquals(alu.press(2, 6, 1), alu.withSaved(alu.press(2, 6, 1).saved()))
        assertEquals(AluControlRow("1X0000", 0), (alu.press(2, 6, 1).component as AluControl).table[2])
    }
}
