package edu.uconn.cpubuilder.core.cpu

class Memory private constructor(private val bytes: Map<Int, Int>) {
    fun loadByte(address: Int): Int = bytes[address] ?: 0

    fun loadHalf(address: Int): Int = loadByte(address) or (loadByte(address + 1) shl 8)

    fun loadWord(address: Int): Int =
        loadByte(address) or (loadByte(address + 1) shl 8) or
            (loadByte(address + 2) shl 16) or (loadByte(address + 3) shl 24)

    fun storeByte(address: Int, value: Int): Memory = store(mapOf(address to (value and 0xFF)))

    fun storeHalf(address: Int, value: Int): Memory = store(
        mapOf(address to (value and 0xFF), address + 1 to ((value ushr 8) and 0xFF)),
    )

    fun storeWord(address: Int, value: Int): Memory = store(
        (0..3).associate { address + it to ((value ushr (8 * it)) and 0xFF) },
    )

    fun words(): Map<Int, Int> {
        val result = LinkedHashMap<Int, Int>()
        bytes.keys.map { it and 3.inv() }.distinct()
            .sortedWith { a, b -> a.toUInt().compareTo(b.toUInt()) }
            .forEach { address -> result[address] = loadWord(address) }
        return result
    }

    private fun store(updates: Map<Int, Int>): Memory {
        val next = HashMap(bytes)
        for ((address, value) in updates) {
            if (value == 0) next.remove(address) else next[address] = value
        }
        return Memory(next)
    }

    override fun equals(other: Any?): Boolean = other is Memory && bytes == other.bytes

    override fun hashCode(): Int = bytes.hashCode()

    override fun toString(): String =
        words().entries.joinToString(prefix = "Memory{", postfix = "}") {
            "0x%08X=0x%08X".format(it.key, it.value)
        }

    companion object {
        val EMPTY = Memory(emptyMap())

        fun ofWords(words: Map<Int, Int>): Memory =
            words.entries.fold(EMPTY) { memory, (address, word) -> memory.storeWord(address, word) }
    }
}
