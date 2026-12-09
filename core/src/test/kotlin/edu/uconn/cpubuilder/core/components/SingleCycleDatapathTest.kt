package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.asm.AssemblyResult
import edu.uconn.cpubuilder.core.asm.Program
import edu.uconn.cpubuilder.core.asm.assemble
import edu.uconn.cpubuilder.core.circuit.CircuitState
import edu.uconn.cpubuilder.core.circuit.Cycle
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Simulator
import edu.uconn.cpubuilder.core.cpu.CpuState
import edu.uconn.cpubuilder.core.cpu.Memory
import edu.uconn.cpubuilder.core.cpu.Outcome
import edu.uconn.cpubuilder.core.cpu.ReferenceCpu
import edu.uconn.cpubuilder.core.cpu.Step
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class SingleCycleDatapathTest {
    private val simulator = Simulator(singleCycleDatapath())

    private val t0 = 5
    private val t1 = 6
    private val t2 = 7
    private val s0 = 8
    private val s1 = 9
    private val a0 = 10
    private val s2 = 18
    private val s3 = 19
    private val t3 = 28
    private val t4 = 29

    private fun program(source: String, base: Int = 0): Program =
        when (val r = assemble(source.trimIndent(), base)) {
            is AssemblyResult.Success -> r.program
            is AssemblyResult.Failure -> fail("assembly failed: ${r.errors}")
        }

    private fun start(program: Program, initial: CpuState): CircuitState = simulator.initialState
        .with(SingleCycle.PC, WordState(initial.pc))
        .with(SingleCycle.INSTRUCTION_MEMORY, InstructionMemory.load(program))
        .with(SingleCycle.REGISTERS, RegistersState(initial.registers))
        .with(SingleCycle.DATA_MEMORY, MemoryState(initial.memory))

    private fun architectural(state: CircuitState): CpuState? {
        val pc = (state[SingleCycle.PC] as WordState).value ?: return null
        return CpuState(
            pc,
            (state[SingleCycle.REGISTERS] as RegistersState).values,
            (state[SingleCycle.DATA_MEMORY] as MemoryState).memory,
        )
    }

    private fun Cycle.value(id: String, port: String) = values[PortRef(id, port)]

    @Test
    fun `circuit is well formed with every input driven once`() {
        val circuit = singleCycleDatapath()
        assertTrue(circuit.check().isEmpty())
        assertEquals(15, circuit.components.size)
        assertEquals(33, circuit.wires.size)
        for ((id, component) in circuit.components) {
            for (input in component.inputs) {
                val drivers = circuit.wires.count { it.to == PortRef(id, input.name) }
                assertEquals(1, drivers, "$id.${input.name}")
            }
        }
    }

    @Test
    fun `lecture 3-2 signal values for lw`() {
        val base = 0x0400800C
        val p = program("lw x10, 16(x20)", base)
        val initial = CpuState.initial(
            pc = base,
            registers = mapOf(20 to 0x04007FFC),
            memory = Memory.ofWords(mapOf(base to 0x12345678)),
        )
        val cycle = simulator.cycle(start(p, initial))
        val im = SingleCycle.INSTRUCTION_MEMORY
        val c = SingleCycle.CONTROL

        assertEquals(0x010A2503, cycle.value(im, "Instruction[31-0]"))
        assertEquals(0b0000011, cycle.value(im, "Instruction[6-0]"))
        assertEquals(20, cycle.value(im, "Instruction[19-15]"))
        assertEquals(16, cycle.value(im, "Instruction[24-20]"))
        assertEquals(10, cycle.value(im, "Instruction[11-7]"))
        assertEquals(16, cycle.value(SingleCycle.IMM_GEN, "Imm"))
        assertEquals(1, cycle.value(c, "ALUSrc"))
        assertEquals(1, cycle.value(c, "MemtoReg"))
        assertEquals(1, cycle.value(c, "RegWrite"))
        assertEquals(1, cycle.value(c, "MemRead"))
        assertEquals(0, cycle.value(c, "MemWrite"))
        assertEquals(0, cycle.value(c, "Branch"))
        assertEquals(0b00, cycle.value(c, "ALUOp"))
        assertEquals(0b0010, cycle.value(SingleCycle.ALU_CONTROL, "ALU operation"))
        assertEquals(0x04007FFC, cycle.value(SingleCycle.REGISTERS, "Read data 1"))
        assertEquals(0x0400800C, cycle.value(SingleCycle.ALU, "ALU result"))
        assertEquals(0, cycle.value(SingleCycle.ALU, "Zero"))
        assertEquals(0x12345678, cycle.value(SingleCycle.DATA_MEMORY, "Read data"))
        assertEquals(0x12345678, cycle.value(SingleCycle.MEM_TO_REG_MUX, "Out"))
        assertEquals(0x04008010, cycle.value(SingleCycle.PC_ADD4, "Sum"))
        assertEquals(0x0400801C, cycle.value(SingleCycle.BRANCH_ADD, "Sum"))
        assertEquals(0, cycle.value(SingleCycle.BRANCH_AND, "Out"))
        assertEquals(0x04008010, cycle.value(SingleCycle.PC_SRC_MUX, "Out"))

        val next = architectural(cycle.next)!!
        assertEquals(0x04008010, next.pc)
        assertEquals(0x12345678, next.registers[10])
    }

    private fun checkSingle(
        source: String,
        registers: Map<Int, Int>,
        memory: Memory = Memory.EMPTY,
        base: Int = 0x100,
        index: Int = 0,
    ): Cycle {
        val p = program(source, base)
        val initial = CpuState.initial(base + 4 * index, registers, memory)
        val expected = (ReferenceCpu.step(initial, p.words[index].instruction) as Step.Next).state
        val cycle = simulator.cycle(start(p, initial))
        assertEquals(expected, architectural(cycle.next), source)
        return cycle
    }

    @Test
    fun `R-type instructions match the reference`() {
        val regs = mapOf(s1 to 0x12F0_00F3, s2 to 0x0F0F_0F0F, t0 to -7)
        for (op in listOf("add", "sub", "and", "or")) {
            val cycle = checkSingle("$op a0, s1, s2", regs)
            assertNull(cycle.value(SingleCycle.DATA_MEMORY, "Read data"), op)
        }
        val cycle = checkSingle("sub a0, t0, s2", regs)
        assertNull(cycle.value(SingleCycle.DATA_MEMORY, "Read data"))
    }

    @Test
    fun `lw matches the reference`() {
        checkSingle(
            "lw a0, -8(s1)",
            mapOf(s1 to 0x2008),
            Memory.ofWords(mapOf(0x2000 to -123456)),
        )
    }

    @Test
    fun `sw matches the reference and leaves registers unchanged`() {
        val regs = mapOf(s1 to 0x2000, s2 to 0x7BCD_1234)
        val cycle = checkSingle("sw s2, 12(s1)", regs)
        assertEquals(CpuState.initial(registers = regs).registers, architectural(cycle.next)!!.registers)
        assertEquals(0x7BCD_1234, architectural(cycle.next)!!.memory.loadWord(0x200C))
    }

    @Test
    fun `beq taken forward and backward and not taken match the reference`() {
        val equal = mapOf(s1 to 33, s2 to 33)
        val forwardSource = """
            beq s1, s2, end
            add t0, t0, t0
            add t0, t0, t0
            end: add t0, t0, t0
        """
        val forward = checkSingle(forwardSource, equal)
        assertEquals(1, forward.value(SingleCycle.BRANCH_AND, "Out"))
        val backward = checkSingle(
            """
            back: add t0, t0, t0
            add t0, t0, t0
            beq s1, s2, back
            """,
            equal,
            index = 2,
        )
        assertEquals(1, backward.value(SingleCycle.BRANCH_AND, "Out"))
        val notTaken = checkSingle(forwardSource, mapOf(s1 to 33, s2 to 34))
        assertEquals(0, notTaken.value(SingleCycle.BRANCH_AND, "Out"))
    }

    private fun assertMatchesReference(p: Program, initial: CpuState) {
        val result = ReferenceCpu.run(p, initial)
        assertEquals(Outcome.Halted, result.outcome)
        var state = start(p, initial)
        result.states.forEachIndexed { i, expected ->
            assertEquals(expected, architectural(state), "after $i instructions")
            state = simulator.cycle(state).next
        }
    }

    @Test
    fun `sum loop matches the reference after every instruction`() {
        val p = program(
            """
            loop: beq s0, s2, exit
                  add s1, s1, s0
                  add s0, s0, t0
                  beq x0, x0, loop
            exit: sw  s1, 0(x0)
                  lw  t1, 0(x0)
                  sub t2, t1, s2
                  and t3, t1, s2
                  or  t4, t1, s2
            """,
        )
        val initial = CpuState.initial(0, mapOf(s0 to 0, s1 to 0, s2 to 10, t0 to 1))
        assertMatchesReference(p, initial)
        val last = ReferenceCpu.run(p, initial).states.last()
        assertEquals(45, last.registers[s1])
        assertEquals(45, last.memory.loadWord(0))
        assertEquals(35, last.registers[t2])
    }

    @Test
    fun `array copy with negative offsets matches the reference`() {
        val base = 0x0040_0000
        val p = program(
            """
            loop: beq s0, s2, done
                  lw  t1, -16(s1)
                  sw  t1, 16(s3)
                  add s1, s1, t0
                  add s3, s3, t0
                  add s0, s0, t3
                  beq x0, x0, loop
            done: lw  t2, 12(s3)
            """,
            base,
        )
        val source = 0x1010
        val dest = 0x2000
        val words = mapOf(source - 16 to 11, source - 12 to -22, source - 8 to 33, source - 4 to 0x7FFF_0001)
        val initial = CpuState.initial(
            base,
            mapOf(s0 to 0, s2 to 4, s1 to source, s3 to dest - 16, t0 to 4, t3 to 1),
            Memory.ofWords(words),
        )
        assertMatchesReference(p, initial)
        val last = ReferenceCpu.run(p, initial).states.last()
        assertEquals(0x7FFF_0001, last.registers[t2])
        assertEquals(-22, last.memory.loadWord(dest + 4))
    }

    @Test
    fun `writes to x0 are discarded`() {
        val regs = mapOf(s1 to 5, s2 to 9)
        val cycle = checkSingle("add x0, s1, s2", regs)
        assertEquals(0, architectural(cycle.next)!!.registers[0])
    }

    @Test
    fun `unsupported instruction makes the pc undefined`() {
        val p = program("addi t0, x0, 5")
        val cycle = simulator.cycle(start(p, CpuState.initial(0)))
        for (port in listOf("Branch", "MemRead", "MemtoReg", "MemWrite", "ALUSrc", "RegWrite", "ALUOp")) {
            assertNull(cycle.value(SingleCycle.CONTROL, port), port)
        }
        assertNull(cycle.value(SingleCycle.PC_SRC_MUX, "Out"))
        assertEquals(WordState(null), cycle.next[SingleCycle.PC])
        val second = simulator.cycle(cycle.next)
        assertNull(second.value(SingleCycle.PC, "Out"))
    }
}
