package edu.uconn.cpubuilder.core.cpu

data class CpuState(val pc: Int, val registers: List<Int>, val memory: Memory) {
    companion object {
        fun initial(pc: Int = 0, registers: Map<Int, Int> = emptyMap(), memory: Memory = Memory.EMPTY): CpuState =
            CpuState(pc, List(32) { if (it == 0) 0 else registers[it] ?: 0 }, memory)
    }
}
