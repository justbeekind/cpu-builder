package edu.uconn.cpubuilder.core.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PcTest {
    private val pc = Pc()

    @Test
    fun outputsStateAndLatches() {
        assertEquals(0, pc.evaluate("Out", emptyMap(), pc.initialState))
        val next = pc.clock(mapOf("In" to 0x400), pc.initialState)
        assertEquals(WordState(0x400), next)
        assertEquals(0x400, pc.evaluate("Out", emptyMap(), next))
    }

    @Test
    fun undefinedInputLatchesUndefined() {
        val next = pc.clock(emptyMap(), WordState(8))
        assertEquals(WordState(null), next)
        assertNull(pc.evaluate("Out", emptyMap(), next))
    }

    @Test
    fun outputDependsOnNothing() = assertEquals(emptySet(), pc.dependencies("Out"))
}

class AdderTest {
    private val adder = Adder()

    @Test
    fun adds() = assertEquals(7, adder.evaluate("Sum", mapOf("A" to 3, "B" to 4)))

    @Test
    fun wrapsAround32Bits() =
        assertEquals(Int.MIN_VALUE, adder.evaluate("Sum", mapOf("A" to Int.MAX_VALUE, "B" to 1)))

    @Test
    fun undefinedInput() {
        assertNull(adder.evaluate("Sum", mapOf("A" to 3)))
        assertNull(adder.evaluate("Sum", mapOf("B" to 3)))
    }
}

class ConstantTest {
    @Test
    fun outputsItsValue() = assertEquals(4, Constant(4).evaluate("Out", emptyMap()))
}

class MuxTest {
    private val mux = Mux()

    @Test
    fun selects() {
        val inputs = mapOf("0" to 10, "1" to 20)
        assertEquals(10, mux.evaluate("Out", inputs + ("Select" to 0)))
        assertEquals(20, mux.evaluate("Out", inputs + ("Select" to 1)))
    }

    @Test
    fun unselectedInputMayBeUndefined() {
        assertEquals(10, mux.evaluate("Out", mapOf("0" to 10, "Select" to 0)))
        assertEquals(20, mux.evaluate("Out", mapOf("1" to 20, "Select" to 1)))
    }

    @Test
    fun undefinedSelectOrSelectedInput() {
        assertNull(mux.evaluate("Out", mapOf("0" to 10, "1" to 20)))
        assertNull(mux.evaluate("Out", mapOf("1" to 20, "Select" to 0)))
        assertNull(mux.evaluate("Out", mapOf("0" to 10, "Select" to 1)))
    }
}

class AndGateTest {
    private val gate = AndGate()

    @Test
    fun truthTable() {
        for (a in 0..1) for (b in 0..1) {
            assertEquals(a and b, gate.evaluate("Out", mapOf("A" to a, "B" to b)))
        }
    }

    @Test
    fun undefinedInput() {
        assertNull(gate.evaluate("Out", mapOf("A" to 1)))
        assertNull(gate.evaluate("Out", mapOf("B" to 1)))
    }
}

class ImmGenTest {
    private val gen = ImmGen()

    private fun imm(word: Int) = gen.evaluate("Imm", mapOf("Instruction[31-0]" to word))

    @Test
    fun immediates() {
        assertEquals(16, imm(0x010A2503))
        assertEquals(-20, imm(0xFE0006E3.toInt()))
        assertEquals(-4, imm(0xFF452E23.toInt()))
        assertEquals(0, imm(0x00B50533))
    }

    @Test
    fun undefinedInput() = assertNull(gen.evaluate("Imm", emptyMap()))
}
