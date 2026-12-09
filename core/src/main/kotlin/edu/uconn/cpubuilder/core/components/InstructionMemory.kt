package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.asm.Program
import edu.uconn.cpubuilder.core.circuit.Component
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.circuit.Signals
import edu.uconn.cpubuilder.core.cpu.Memory

class InstructionMemory(val extended: Boolean = false) : Component<MemoryState>() {
    override val type = if (extended) "InstructionMemoryExtended" else "InstructionMemory"
    override val inputs = listOf(Port("Read address", 32))
    override val outputs = listOf(
        Port("Instruction[31-0]", 32),
        Port("Instruction[6-0]", 7),
        Port("Instruction[19-15]", 5),
        Port("Instruction[24-20]", 5),
        Port("Instruction[11-7]", 5),
        Port("Instruction[30,14-12]", 4),
    ) + if (extended) listOf(Port("Instruction[12]", 1)) else emptyList()
    override val initialState = MemoryState(Memory.EMPTY)

    override fun evaluate(output: String, inputs: Signals, state: MemoryState): Int? {
        val address = inputs["Read address"] ?: return null
        val word = state.memory.loadWord(address)
        return when (output) {
            "Instruction[31-0]" -> word
            "Instruction[6-0]" -> word and 0x7F
            "Instruction[19-15]" -> (word ushr 15) and 0x1F
            "Instruction[24-20]" -> (word ushr 20) and 0x1F
            "Instruction[11-7]" -> (word ushr 7) and 0x1F
            "Instruction[12]" -> (word ushr 12) and 1
            else -> (((word ushr 30) and 1) shl 3) or ((word ushr 12) and 7)
        }
    }

    override fun clock(inputs: Signals, state: MemoryState) = state

    companion object {
        fun load(program: Program) = MemoryState(
            program.words.fold(Memory.EMPTY) { memory, it -> memory.storeWord(it.address, it.word) },
        )
    }
}
