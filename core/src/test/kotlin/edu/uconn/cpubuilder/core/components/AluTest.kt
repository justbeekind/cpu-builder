package edu.uconn.cpubuilder.core.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AluTest {
    private val alu = Alu()

    private fun run(op: Int?, a: Int? = 12, b: Int? = 10) = listOf("ALU result", "Zero").map {
        alu.evaluate(
            it,
            listOfNotNull(a?.let { v -> "A" to v }, b?.let { v -> "B" to v }, op?.let { v -> "ALU operation" to v })
                .toMap(),
        )
    }

    @Test
    fun operations() {
        assertEquals(listOf(8, 0), run(0b0000))
        assertEquals(listOf(14, 0), run(0b0001))
        assertEquals(listOf(22, 0), run(0b0010))
        assertEquals(listOf(2, 0), run(0b0110))
    }

    @Test
    fun zeroForEqualOperandsUnderSubtract() = assertEquals(listOf(0, 1), run(0b0110, 5, 5))

    @Test
    fun unknownCodeIsUndefined() = assertEquals(listOf(null, null), run(0b0111))

    @Test
    fun undefinedInputIsUndefined() {
        assertEquals(listOf(null, null), run(0b0010, a = null))
        assertEquals(listOf(null, null), run(0b0010, b = null))
        assertEquals(listOf(null, null), run(null))
    }
}
