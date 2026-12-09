package edu.uconn.cpubuilder.core.circuit

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PortRefTest {
    @Test
    fun parseSplitsOnTheFirstDot() {
        assertEquals(PortRef("pc", "Out"), PortRef.parse("pc.Out"))
        assertEquals(
            PortRef("instructionMemory", "Instruction[30,14-12]"),
            PortRef.parse("instructionMemory.Instruction[30,14-12]"),
        )
        assertEquals(PortRef("a", "b.c"), PortRef.parse("a.b.c"))
    }

    @Test
    fun parseRequiresADot() {
        assertFailsWith<IllegalArgumentException> { PortRef.parse("pcOut") }
    }
}
