package edu.uconn.cpubuilder.core.isa

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RegistersTest {
    @Test
    fun parsesNumericNames() {
        for (n in 0..31) assertEquals(n, Registers.parse("x$n"))
    }

    @Test
    fun parsesAbiNames() {
        val expected = mapOf(
            "zero" to 0, "ra" to 1, "sp" to 2, "gp" to 3, "tp" to 4,
            "t0" to 5, "t1" to 6, "t2" to 7, "s0" to 8, "fp" to 8, "s1" to 9,
            "a0" to 10, "a1" to 11, "a2" to 12, "a3" to 13, "a4" to 14, "a5" to 15, "a6" to 16, "a7" to 17,
            "s2" to 18, "s3" to 19, "s4" to 20, "s5" to 21, "s6" to 22, "s7" to 23,
            "s8" to 24, "s9" to 25, "s10" to 26, "s11" to 27,
            "t3" to 28, "t4" to 29, "t5" to 30, "t6" to 31,
        )
        for ((name, n) in expected) assertEquals(n, Registers.parse(name), name)
    }

    @Test
    fun isCaseInsensitive() {
        assertEquals(5, Registers.parse("T0"))
        assertEquals(5, Registers.parse("X5"))
    }

    @Test
    fun rejectsUnknown() {
        assertNull(Registers.parse("x32"))
        assertNull(Registers.parse(""))
        assertNull(Registers.parse("foo"))
    }

    @Test
    fun abiNameRoundTrips() {
        for (n in 0..31) assertEquals(n, Registers.parse(Registers.abiName(n)))
        assertEquals("zero", Registers.abiName(0))
        assertEquals("s0", Registers.abiName(8))
    }
}
