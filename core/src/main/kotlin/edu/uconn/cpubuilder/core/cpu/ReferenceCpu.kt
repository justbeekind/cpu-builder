package edu.uconn.cpubuilder.core.cpu

import edu.uconn.cpubuilder.core.asm.Program
import edu.uconn.cpubuilder.core.isa.Instruction
import edu.uconn.cpubuilder.core.isa.Op

sealed interface Step {
    data class Next(val state: CpuState) : Step
    data class Fault(val message: String) : Step
}

sealed interface Outcome {
    data object Halted : Outcome
    data object StepLimit : Outcome
    data class Fault(val message: String) : Outcome
}

data class RunResult(val states: List<CpuState>, val outcome: Outcome)

object ReferenceCpu {
    fun step(state: CpuState, instruction: Instruction): Step {
        val op = instruction.op
        val a = state.registers[instruction.rs1]
        val b = state.registers[instruction.rs2]
        val imm = instruction.imm
        val pc = state.pc
        var nextPc = pc + 4
        var memory = state.memory
        var result: Int? = null

        when (op) {
            Op.ADD -> result = a + b
            Op.SUB -> result = a - b
            Op.SLL -> result = a shl (b and 0x1F)
            Op.SLT -> result = if (a < b) 1 else 0
            Op.SLTU -> result = if (a.toUInt() < b.toUInt()) 1 else 0
            Op.XOR -> result = a xor b
            Op.SRL -> result = a ushr (b and 0x1F)
            Op.SRA -> result = a shr (b and 0x1F)
            Op.OR -> result = a or b
            Op.AND -> result = a and b
            Op.ADDI -> result = a + imm
            Op.SLTI -> result = if (a < imm) 1 else 0
            Op.SLTIU -> result = if (a.toUInt() < imm.toUInt()) 1 else 0
            Op.XORI -> result = a xor imm
            Op.ORI -> result = a or imm
            Op.ANDI -> result = a and imm
            Op.SLLI -> result = a shl (imm and 0x1F)
            Op.SRLI -> result = a ushr (imm and 0x1F)
            Op.SRAI -> result = a shr (imm and 0x1F)
            Op.LB -> result = state.memory.loadByte(a + imm).toByte().toInt()
            Op.LBU -> result = state.memory.loadByte(a + imm)
            Op.LH -> {
                val address = a + imm
                if (address and 1 != 0) return Step.Fault(unaligned("halfword", address))
                result = state.memory.loadHalf(address).toShort().toInt()
            }
            Op.LHU -> {
                val address = a + imm
                if (address and 1 != 0) return Step.Fault(unaligned("halfword", address))
                result = state.memory.loadHalf(address)
            }
            Op.LW -> {
                val address = a + imm
                if (address and 3 != 0) return Step.Fault(unaligned("word", address))
                result = state.memory.loadWord(address)
            }
            Op.SB -> memory = memory.storeByte(a + imm, b)
            Op.SH -> {
                val address = a + imm
                if (address and 1 != 0) return Step.Fault(unaligned("halfword", address))
                memory = memory.storeHalf(address, b)
            }
            Op.SW -> {
                val address = a + imm
                if (address and 3 != 0) return Step.Fault(unaligned("word", address))
                memory = memory.storeWord(address, b)
            }
            Op.BEQ -> if (a == b) nextPc = pc + imm
            Op.BNE -> if (a != b) nextPc = pc + imm
            Op.BLT -> if (a < b) nextPc = pc + imm
            Op.BGE -> if (a >= b) nextPc = pc + imm
            Op.BLTU -> if (a.toUInt() < b.toUInt()) nextPc = pc + imm
            Op.BGEU -> if (a.toUInt() >= b.toUInt()) nextPc = pc + imm
            Op.LUI -> result = imm
            Op.AUIPC -> result = pc + imm
            Op.JAL -> {
                result = pc + 4
                nextPc = pc + imm
            }
            Op.JALR -> {
                result = pc + 4
                nextPc = (a + imm) and 1.inv()
            }
        }

        val registers = if (result != null && instruction.rd != 0) {
            state.registers.toMutableList().also { it[instruction.rd] = result }
        } else {
            state.registers
        }
        return Step.Next(CpuState(nextPc, registers, memory))
    }

    fun run(
        program: Program,
        initial: CpuState = CpuState.initial(pc = program.baseAddress),
        maxSteps: Int = 10_000,
    ): RunResult {
        val states = mutableListOf(initial)
        val end = program.baseAddress + 4 * program.words.size
        var state = initial
        var executed = 0
        while (true) {
            if (state.pc == end) return RunResult(states, Outcome.Halted)
            val offset = state.pc - program.baseAddress
            val word = program.words.getOrNull(offset / 4)?.takeIf { offset >= 0 && offset % 4 == 0 }
                ?: return RunResult(states, Outcome.Fault("pc 0x%08X is outside the program".format(state.pc)))
            if (executed == maxSteps) return RunResult(states, Outcome.StepLimit)
            when (val step = step(state, word.instruction)) {
                is Step.Fault -> return RunResult(states, Outcome.Fault(step.message))
                is Step.Next -> {
                    state = step.state
                    states.add(state)
                    executed++
                }
            }
        }
    }

    private fun unaligned(kind: String, address: Int) = "unaligned $kind access at 0x%08X".format(address)
}
