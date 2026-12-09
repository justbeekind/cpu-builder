package edu.uconn.cpubuilder.core.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GateDominanceTest {
    @Test
    fun andWithAKnownZeroIsZeroWhateverTheOtherInput() {
        val gate = AndGate()
        assertEquals(0, gate.evaluate("Out", mapOf("A" to 0)))
        assertEquals(0, gate.evaluate("Out", mapOf("B" to 0)))
        assertNull(gate.evaluate("Out", mapOf("A" to 1)))
        assertNull(gate.evaluate("Out", emptyMap()))
        assertEquals(1, gate.evaluate("Out", mapOf("A" to 1, "B" to 1)))
    }

    @Test
    fun orWithAKnownOneIsOneWhateverTheOtherInput() {
        val gate = OrGate()
        assertEquals(1, gate.evaluate("Out", mapOf("A" to 1)))
        assertEquals(1, gate.evaluate("Out", mapOf("B" to 1)))
        assertNull(gate.evaluate("Out", mapOf("A" to 0)))
        assertNull(gate.evaluate("Out", emptyMap()))
        assertEquals(0, gate.evaluate("Out", mapOf("A" to 0, "B" to 0)))
    }
}
