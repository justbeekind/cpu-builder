package edu.uconn.cpubuilder.core.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WriteFirstRegisterFileTest {
    private val rf = RegisterFile(writeFirst = true)
    private val state = RegistersState(List(32) { it * 10 })

    private fun read(inputs: Map<String, Int>) = rf.evaluate("Read data 1", inputs, state)

    @Test
    fun readOutputsDependOnTheWritePorts() {
        assertEquals(setOf("Read register 1", "Write register", "Write data", "RegWrite"), rf.dependencies("Read data 1"))
        assertEquals(setOf("Read register 2", "Write register", "Write data", "RegWrite"), rf.dependencies("Read data 2"))
        assertEquals(setOf("Read register 1"), RegisterFile().dependencies("Read data 1"))
    }

    @Test
    fun aReadSeesTheValueBeingWrittenThisCycle() {
        assertEquals(777, read(mapOf("Read register 1" to 5, "Write register" to 5, "Write data" to 777, "RegWrite" to 1)))
    }

    @Test
    fun otherRegistersAndDisabledWritesReadTheStoredValue() {
        assertEquals(60, read(mapOf("Read register 1" to 6, "Write register" to 5, "Write data" to 777, "RegWrite" to 1)))
        assertEquals(50, read(mapOf("Read register 1" to 5, "Write register" to 5, "Write data" to 777, "RegWrite" to 0)))
    }

    @Test
    fun registerZeroIsAlwaysZero() {
        assertEquals(0, read(mapOf("Read register 1" to 0, "Write register" to 0, "Write data" to 777, "RegWrite" to 1)))
        assertEquals(0, read(mapOf("Read register 1" to 0)))
    }

    @Test
    fun aReadIsUndefinedWhenItCannotTellWhetherItIsBeingWritten() {
        assertNull(read(mapOf("Read register 1" to 5)))
        assertNull(read(mapOf("Read register 1" to 5, "RegWrite" to 1, "Write data" to 1)))
        assertNull(read(mapOf("Read register 1" to 5, "Write register" to 5, "RegWrite" to 1)))
    }

    @Test
    fun theDefaultRegisterFileDoesNotBypass() {
        val plain = RegisterFile()
        assertEquals(50, plain.evaluate("Read data 1", mapOf("Read register 1" to 5, "Write register" to 5, "Write data" to 777, "RegWrite" to 1), state))
    }

    @Test
    fun theEmptySlotOpcodeDrivesEveryControlSignalToZero() {
        val control = MainControl()
        for (port in control.outputs) assertEquals(0, control.evaluate(port.name, mapOf("Instruction[6-0]" to 0)))
        assertNull(control.evaluate("RegWrite", mapOf("Instruction[6-0]" to 0b0010011)))
    }
}
