package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Component
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.circuit.SignalKind
import edu.uconn.cpubuilder.core.circuit.Signals
import edu.uconn.cpubuilder.core.cpu.Memory

class DataMemory : Component<MemoryState>() {
    override val type = "DataMemory"
    override val inputs = listOf(
        Port("Address", 32),
        Port("Write data", 32),
        Port("MemRead", 1, SignalKind.CONTROL),
        Port("MemWrite", 1, SignalKind.CONTROL),
    )
    override val outputs = listOf(Port("Read data", 32))
    override val initialState = MemoryState(Memory.EMPTY)

    override fun dependencies(output: String) = setOf("Address", "MemRead")

    override fun evaluate(output: String, inputs: Signals, state: MemoryState): Int? {
        val address = inputs["Address"] ?: return null
        if (inputs["MemRead"]?.and(1) != 1 || address and 3 != 0) return null
        return state.memory.loadWord(address)
    }

    override fun clock(inputs: Signals, state: MemoryState): MemoryState {
        if (inputs["MemWrite"]?.and(1) != 1) return state
        val address = inputs["Address"] ?: return state
        val data = inputs["Write data"] ?: return state
        if (address and 3 != 0) return state
        return MemoryState(state.memory.storeWord(address, data))
    }
}
