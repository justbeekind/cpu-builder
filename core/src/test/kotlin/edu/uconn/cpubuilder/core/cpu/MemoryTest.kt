package edu.uconn.cpubuilder.core.cpu

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class MemoryTest {
    @Test
    fun littleEndianWordStore() {
        val m = Memory.EMPTY.storeWord(0x100, 0x01020304)
        assertEquals(listOf(4, 3, 2, 1), (0x100..0x103).map { m.loadByte(it) })
        assertEquals(0x01020304, m.loadWord(0x100))
    }

    @Test
    fun mixedWidthLoads() {
        val m = Memory.EMPTY.storeByte(0x200, 0xAC).storeByte(0x201, 0x81)
            .storeByte(0x202, 0x65).storeByte(0x203, 0x32)
        assertEquals(0x326581AC, m.loadWord(0x200))
        assertEquals(0x81AC, m.loadHalf(0x200))
        assertEquals(0x81, m.loadByte(0x201))
    }

    @Test
    fun storeByteChangesOneByte() {
        val m = Memory.EMPTY.storeWord(0, -1).storeByte(1, 0x1234)
        assertEquals(0xFFFF34FF.toInt(), m.loadWord(0))
    }

    @Test
    fun storeHalfWritesTwoBytes() {
        val m = Memory.EMPTY.storeHalf(4, 0x12345678)
        assertEquals(0x5678, m.loadWord(4))
    }

    @Test
    fun wordsAreSortedByUnsignedAddressAndSkipZeros() {
        val m = Memory.EMPTY.storeWord(0x8000_0000.toInt(), 1).storeWord(8, 2).storeWord(4, 0).storeByte(0x11, 7)
        assertEquals(listOf(8, 0x10, 0x8000_0000.toInt()), m.words().keys.toList())
        assertEquals(mapOf(8 to 2, 0x10 to 0x700, 0x8000_0000.toInt() to 1), m.words())
    }

    @Test
    fun ofWordsRoundTrip() {
        val words = mapOf(0 to 5, 4 to -1, 0x100 to 0x01020304)
        assertEquals(words, Memory.ofWords(words).words())
    }

    @Test
    fun equalityIgnoresZeroBytes() {
        assertEquals(Memory.EMPTY, Memory.EMPTY.storeWord(8, 5).storeWord(8, 0))
        assertEquals(Memory.EMPTY.hashCode(), Memory.EMPTY.storeWord(8, 5).storeWord(8, 0).hashCode())
        assertNotEquals(Memory.EMPTY, Memory.EMPTY.storeWord(8, 5))
    }

    @Test
    fun storingDoesNotMutateOriginal() {
        val original = Memory.EMPTY.storeWord(0, 1)
        original.storeWord(0, 2)
        assertEquals(1, original.loadWord(0))
        assertEquals(0, Memory.EMPTY.loadWord(0))
    }
}
