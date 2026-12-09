package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.asm.AssemblyResult
import edu.uconn.cpubuilder.core.asm.assemble
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class InstructionMemoryTest {
    private val im = InstructionMemory()
    private val base = 0x0400800C

    private val state = run {
        val result = assemble("lw x10, 16(x20)\nsub x1, x2, x3", base)
        assertIs<AssemblyResult.Success>(result)
        InstructionMemory.load(result.program)
    }

    private fun read(output: String, address: Int?) =
        im.evaluate(output, if (address == null) emptyMap() else mapOf("Read address" to address), state)

    @Test
    fun slicesTheLw() {
        assertEquals(0x010A2503, read("Instruction[31-0]", base))
        assertEquals(0b0000011, read("Instruction[6-0]", base))
        assertEquals(20, read("Instruction[19-15]", base))
        assertEquals(16, read("Instruction[24-20]", base))
        assertEquals(10, read("Instruction[11-7]", base))
        assertEquals(0b0010, read("Instruction[30,14-12]", base))
    }

    @Test
    fun subSetsBit30() = assertEquals(0b1000, read("Instruction[30,14-12]", base + 4))

    @Test
    fun emptyAddressReadsZero() = assertEquals(0, read("Instruction[31-0]", 0))

    @Test
    fun undefinedAddress() = outputsUndefined()

    private fun outputsUndefined() = im.outputs.forEach { assertNull(read(it.name, null)) }

    @Test
    fun clockKeepsState() = assertEquals(state, im.clock(mapOf("Read address" to 0), state))
}

class DataMemoryTest {
    private val dm = DataMemory()
    private val start = MemoryState(dm.initialState.memory.storeWord(8, 1234))

    private fun read(address: Int?, memRead: Int?, state: MemoryState = start) = dm.evaluate(
        "Read data",
        listOfNotNull(address?.let { "Address" to it }, memRead?.let { "MemRead" to it }).toMap(),
        state,
    )

    private fun write(address: Int?, data: Int?, memWrite: Int?, state: MemoryState = start) = dm.clock(
        listOfNotNull(
            address?.let { "Address" to it }, data?.let { "Write data" to it },
            memWrite?.let { "MemWrite" to it },
        ).toMap(),
        state,
    )

    @Test
    fun reads() = assertEquals(1234, read(8, 1))

    @Test
    fun undefinedWithoutMemRead() {
        assertNull(read(8, 0))
        assertNull(read(8, null))
        assertNull(read(null, 1))
    }

    @Test
    fun unalignedAddress() {
        assertNull(read(9, 1))
        assertEquals(start, write(9, 5, 1))
    }

    @Test
    fun writeThenReadBack() {
        val next = write(16, 77, 1)
        assertEquals(77, read(16, 1, next))
    }

    @Test
    fun noWriteUnlessEnabledAndDefined() {
        assertEquals(start, write(16, 77, 0))
        assertEquals(start, write(16, 77, null))
        assertEquals(start, write(16, null, 1))
        assertEquals(start, write(null, 77, 1))
    }

    @Test
    fun dependencies() = assertEquals(setOf("Address", "MemRead"), dm.dependencies("Read data"))

    @Test
    fun oldStateNotMutated() {
        write(8, 5, 1)
        assertEquals(1234, read(8, 1))
    }
}
