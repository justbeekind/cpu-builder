package edu.uconn.cpubuilder.core.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RegisterFileTest {
    private val rf = RegisterFile()

    private fun write(reg: Int?, data: Int?, regWrite: Int?, state: RegistersState = rf.initialState) =
        rf.clock(
            listOfNotNull(
                reg?.let { "Write register" to it }, data?.let { "Write data" to it },
                regWrite?.let { "RegWrite" to it },
            ).toMap(),
            state,
        )

    @Test
    fun initialStateIsZeros() {
        assertEquals(List(32) { 0 }, rf.initialState.values)
        assertEquals(0, rf.evaluate("Read data 1", mapOf("Read register 1" to 5), rf.initialState))
    }

    @Test
    fun writeThenReadInNextState() {
        val next = write(5, 99, 1)
        assertEquals(99, rf.evaluate("Read data 1", mapOf("Read register 1" to 5), next))
        assertEquals(99, rf.evaluate("Read data 2", mapOf("Read register 2" to 5), next))
        assertEquals(0, rf.evaluate("Read data 1", mapOf("Read register 1" to 6), next))
    }

    @Test
    fun undefinedReadRegister() {
        assertNull(rf.evaluate("Read data 1", mapOf("Read register 2" to 1), rf.initialState))
        assertNull(rf.evaluate("Read data 2", mapOf("Read register 1" to 1), rf.initialState))
    }

    @Test
    fun registerZeroStaysZero() {
        assertEquals(0, write(0, 7, 1).values[0])
    }

    @Test
    fun noWriteUnlessEnabledAndDefined() {
        val start = write(3, 1, 1)
        assertEquals(start, write(4, 9, 0, start))
        assertEquals(start, write(4, 9, null, start))
        assertEquals(start, write(4, null, 1, start))
        assertEquals(start, write(null, 9, 1, start))
    }

    @Test
    fun dependencies() {
        assertEquals(setOf("Read register 1"), rf.dependencies("Read data 1"))
        assertEquals(setOf("Read register 2"), rf.dependencies("Read data 2"))
    }

    @Test
    fun clockDoesNotMutateOldState() {
        val old = rf.initialState
        write(5, 99, 1, old)
        assertEquals(0, old.values[5])
    }
}
