package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.asm.AssemblyResult
import edu.uconn.cpubuilder.core.asm.Program
import edu.uconn.cpubuilder.core.asm.assemble
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.cpu.CpuState
import edu.uconn.cpubuilder.core.cpu.Memory
import edu.uconn.cpubuilder.core.cpu.Outcome
import edu.uconn.cpubuilder.core.cpu.ReferenceCpu
import edu.uconn.cpubuilder.core.machine.CircuitRun
import edu.uconn.cpubuilder.core.machine.TraceCycle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class PipelinedDatapathTest {
    private fun program(source: String, base: Int = 0): Program =
        when (val result = assemble(source.trimIndent(), base)) {
            is AssemblyResult.Success -> result.program
            is AssemblyResult.Failure -> fail("assembly failed: ${result.errors}")
        }

    private fun haltIndex(run: CircuitRun, limit: Int = 200): Int =
        (0..limit).firstOrNull { run.isHalted(it) } ?: fail("did not halt within $limit cycles")

    private fun addresses(cycle: TraceCycle) = cycle.stages!!.slots.map { it?.address }

    /** The six instructions of the lecture 3.4 pipeline diagrams (Figure 4.47), at address 0x3000. */
    private val lectureProgram = program(
        """
        lw  x10, 40(x1)
        sub x11, x2, x3
        add x12, x3, x4
        lw  x13, 48(x1)
        add x14, x5, x6
        or  x15, x4, x6
        """,
        base = 0x3000,
    )
    private val lectureStart = CpuState.initial(
        pc = 0x3000,
        registers = mapOf(1 to 0x100, 2 to 50, 3 to 8, 4 to 3, 5 to 7, 6 to 0x30),
        memory = Memory.ofWords(mapOf(0x128 to 1111, 0x130 to 2222)),
    )

    @Test
    fun circuitIsWellFormedWithEveryInputDrivenOnce() {
        val circuit = pipelinedDatapath()
        assertEquals(emptyList(), circuit.check())
        assertEquals(19, circuit.components.size)
        for ((id, component) in circuit.components) {
            for (input in component.inputs) {
                assertEquals(1, circuit.wires.count { it.to == PortRef(id, input.name) }, "$id.${input.name}")
            }
        }
    }

    @Test
    fun independentInstructionsFinishWithTheReferenceResult() {
        val run = CircuitRun(pipelinedDatapath(), lectureProgram, lectureStart)
        val reference = ReferenceCpu.run(lectureProgram, lectureStart)
        assertEquals(Outcome.Halted, reference.outcome)

        val last = haltIndex(run)
        // n instructions leave an n + 4 cycle pipeline; the halt is seen one cycle after the last WB.
        assertEquals(lectureProgram.words.size + 4, last)
        assertEquals(reference.states.last().registers, run[last].machine.registers)
        assertEquals(reference.states.last().memory, run[last].machine.memory)
        assertEquals(1111, run[last].machine.registers!![10])
        assertEquals(2222, run[last].machine.registers!![13])
    }

    @Test
    fun stagesMatchTheLectureDiagramForCyclesFiveAndSix() {
        val run = CircuitRun(pipelinedDatapath(), lectureProgram, lectureStart)
        // Lecture cycle 1 is index 0.
        assertEquals(listOf<Int?>(0x3000, null, null, null, null), addresses(run[0]))
        assertEquals(listOf<Int?>(0x3010, 0x300C, 0x3008, 0x3004, 0x3000), addresses(run[4]))
        assertEquals(listOf<Int?>(0x3014, 0x3010, 0x300C, 0x3008, 0x3004), addresses(run[5]))
        // The PC has left the program: IF is empty and the rest drain.
        assertEquals(listOf<Int?>(null, 0x3014, 0x3010, 0x300C, 0x3008), addresses(run[6]))
        assertEquals(listOf<Int?>(null, null, null, null, 0x3014), addresses(run[9]))
        assertFalse(run.isHalted(9))
        assertTrue(run.isHalted(10))
        assertEquals((0..5).toList(), (0..5).map { run[it].stages!!.slots[0]!!.sequence })
    }

    @Test
    fun eachStageSeesItsOwnInstructionDuringCycleFive() {
        val values = CircuitRun(pipelinedDatapath(), lectureProgram, lectureStart)[4].values
        fun value(ref: String) = values[PortRef.parse(ref)]
        assertEquals(0x3010, value("pc.Out"))
        // ID: lw x13, 48(x1)
        assertEquals(0b0000011, value("ifId.Instruction[6-0]"))
        assertEquals(48, value("immGen.Imm"))
        // EX: add x12, x3, x4
        assertEquals(8 + 3, value("alu.ALU result"))
        assertEquals(0b10, value("idEx.ALUOp"))
        // MEM: sub x11, x2, x3
        assertEquals(50 - 8, value("exMem.ALU result"))
        assertEquals(0, value("exMem.MemRead"))
        // WB: lw x10, 40(x1) writes the loaded word
        assertEquals(1111, value("memToRegMux.Out"))
        assertEquals(10, value("memWb.Instruction[11-7]"))
        assertEquals(1, value("memWb.RegWrite"))
    }

    @Test
    fun aRegisterWrittenInWbIsReadInIdInTheSameCycle() {
        // sub reads x1 three instructions after add writes it: add is in WB while sub is in ID.
        val source = program(
            """
            add x1, x2, x3
            add x0, x0, x0
            add x0, x0, x0
            sub x4, x1, x5
            """,
        )
        val start = CpuState.initial(registers = mapOf(2 to 20, 3 to 30, 5 to 1))
        val run = CircuitRun(pipelinedDatapath(), source, start)
        val reference = ReferenceCpu.run(source, start)
        assertEquals(reference.states.last().registers, run[haltIndex(run)].machine.registers)
        assertEquals(49, run[haltIndex(run)].machine.registers!![4])
    }

    @Test
    fun withoutHazardLogicADependentInstructionReadsAStaleValue() {
        val source = program(
            """
            add x1, x2, x3
            sub x4, x1, x5
            """,
        )
        val start = CpuState.initial(registers = mapOf(1 to 1000, 2 to 20, 3 to 30, 5 to 1))
        val run = CircuitRun(pipelinedDatapath(), source, start)
        val reference = ReferenceCpu.run(source, start)
        val final = run[haltIndex(run)].machine.registers!!
        assertEquals(49, reference.states.last().registers[4])
        assertEquals(999, final[4])
        assertEquals(50, final[1])
    }

    @Test
    fun aTakenBranchResolvesInMemAndTheThreeInstructionsBehindItStillRun() {
        val source = program(
            """
                  beq x0, x0, target
                  add x5, x1, x1
                  add x6, x1, x1
                  add x7, x1, x1
                  add x8, x1, x1
            target: add x9, x1, x1
            """,
        )
        val start = CpuState.initial(registers = mapOf(1 to 4))
        val run = CircuitRun(pipelinedDatapath(), source, start)
        val reference = ReferenceCpu.run(source, start)

        // The branch is in MEM in the fourth cycle; the PC takes the target on that clock edge.
        assertEquals(1, run[3].values[PortRef.parse("branchAnd.Out")])
        assertEquals(20, run[4].machine.pc)

        val final = run[haltIndex(run)].machine.registers!!
        assertEquals(listOf(8, 8, 8, 0, 8), listOf(5, 6, 7, 8, 9).map { final[it] })
        assertEquals(listOf(0, 0, 0, 0, 8), listOf(5, 6, 7, 8, 9).map { reference.states.last().registers[it] })
        assertNotEquals(reference.states.last().registers, final)
    }

    @Test
    fun loadsAndStoresGoThroughMemoryInTheMemStage() {
        val source = program(
            """
            lw  x5, 0(x1)
            add x0, x0, x0
            add x0, x0, x0
            sw  x5, 8(x1)
            """,
        )
        val start = CpuState.initial(registers = mapOf(1 to 0x200), memory = Memory.ofWords(mapOf(0x200 to 77)))
        val run = CircuitRun(pipelinedDatapath(), source, start)
        val reference = ReferenceCpu.run(source, start)
        val last = run[haltIndex(run)].machine
        assertEquals(reference.states.last().memory, last.memory)
        assertEquals(77, last.memory!!.loadWord(0x208))
    }

    @Test
    fun aSingleCycleCircuitHasNoStages() {
        val run = CircuitRun(singleCycleDatapath(), lectureProgram, lectureStart)
        assertNull(run[0].stages)
        assertNotNull(CircuitRun(pipelinedDatapath(), lectureProgram, lectureStart)[0].stages)
    }
}
