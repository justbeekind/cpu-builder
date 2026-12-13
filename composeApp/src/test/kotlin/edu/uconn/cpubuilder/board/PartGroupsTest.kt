package edu.uconn.cpubuilder.board

import edu.uconn.cpubuilder.core.components.Catalog
import edu.uconn.cpubuilder.core.components.Pc
import edu.uconn.cpubuilder.core.components.PartType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PartGroupsTest {
    @Test
    fun `every catalog part lands in a named group`() {
        val grouped = groupedParts(Catalog.parts)
        assertEquals(listOf("STATE", "ARITHMETIC", "ROUTING", "LOGIC", "CONTROL", "PIPELINE"), grouped.map { it.first })
        assertEquals(Catalog.parts.map { it.name }.sorted(), grouped.flatMap { it.second }.map { it.name }.sorted())
    }

    @Test
    fun `order within a group follows the table`() {
        val arithmetic = groupedParts(Catalog.parts.reversed()).first { it.first == "ARITHMETIC" }.second
        assertEquals(listOf("Adder", "Alu", "Constant", "ImmGen"), arithmetic.map { it.name })
    }

    @Test
    fun `an unknown part goes to OTHER and empty groups are dropped`() {
        val mystery = PartType("Mystery", ::Pc)
        val grouped = groupedParts(listOf(mystery, Catalog.parts.first { it.name == "Mux" }))
        assertEquals(listOf("ROUTING", "OTHER"), grouped.map { it.first })
        assertEquals(listOf(mystery), grouped.last().second)
        assertTrue(groupedParts(emptyList()).isEmpty())
    }

    @Test
    fun `extended variants get distinct labels`() {
        fun label(name: String) = Catalog.parts.first { it.name == name }.let { partLabel(it, "Control") }
        assertEquals("Control (extended)", label("MainControlExtended"))
        assertEquals("Instruction memory (extended)", label("InstructionMemoryExtended"))
        assertEquals("ALU control (extended)", label("AluControlExtended"))
        assertEquals("Control", label("MainControl"))
    }
}
