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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

class ForwardingDatapathTest {
    private fun program(source: String, base: Int = 0): Program =
        when (val result = assemble(source.trimIndent(), base)) {
            is AssemblyResult.Success -> result.program
            is AssemblyResult.Failure -> fail("assembly failed: ${result.errors}")
        }

    private fun haltIndex(run: CircuitRun, limit: Int = 2000): Int =
        (0..limit).firstOrNull { run.isHalted(it) } ?: fail("did not halt within $limit cycles")

    private fun run(source: Program, start: CpuState = CpuState.initial(pc = source.baseAddress)) =
        CircuitRun(forwardingDatapath(), source, start)

    /** Runs to the halt, checks registers and memory against the reference, and returns the cycle count. */
    private fun assertMatchesReference(source: Program, start: CpuState = CpuState.initial(pc = source.baseAddress)): Int {
        val run = run(source, start)
        val reference = ReferenceCpu.run(source, start)
        assertEquals(Outcome.Halted, reference.outcome)
        val last = haltIndex(run)
        assertEquals(reference.states.last().registers, run[last].machine.registers)
        assertEquals(reference.states.last().memory, run[last].machine.memory)
        return last
    }

    private fun CircuitRun.value(index: Int, ref: String) = this[index].values[PortRef.parse(ref)]

    private fun CircuitRun.stages(index: Int) = this[index].stages!!.slots.map { it?.address }

    private val registers = CpuState.initial(registers = (1..15).associateWith { it * 3 } + (10 to 0x100))

    @Test
    fun circuitIsWellFormed() {
        val circuit = forwardingDatapath()
        assertEquals(emptyList(), circuit.check())
        assertEquals(26, circuit.components.size)
        val spare = setOf(PortRef("forwardAMux", "3"), PortRef("forwardBMux", "3"))
        for ((id, component) in circuit.components) {
            for (input in component.inputs) {
                val ref = PortRef(id, input.name)
                assertEquals(if (ref in spare) 0 else 1, circuit.wires.count { it.to == ref }, "$ref")
            }
        }
    }

    @Test
    fun lectureDataHazardSequenceGivesTheReferenceResultWithNoStall() {
        // Lecture 3.5: every later instruction reads the x1 that add writes.
        val source = program(
            """
            add x1, x1, x1
            sub x4, x1, x5
            and x6, x1, x7
            or  x8, x1, x9
            add x4, x1, x5
            """,
        )
        assertEquals(5 + 4, assertMatchesReference(source, registers))
    }

    @Test
    fun forwardingPathsMatchTheLectureQuestions() {
        // Q1: add then sub reads x1 -> EX/MEM to EX.
        val q1 = run(program("add x1, x2, x3\nsub x2, x1, x4"), registers)
        assertEquals(0b10, q1.value(3, "forwardingUnit.ForwardA"))
        assertEquals(0b00, q1.value(3, "forwardingUnit.ForwardB"))

        // Q2: sub then sw stores x2 -> EX/MEM to EX on operand B (the store data).
        val q2 = run(program("sub x2, x1, x4\nsw x2, 0(x10)"), registers)
        assertEquals(0b10, q2.value(3, "forwardingUnit.ForwardB"))
        assertEquals(0, q2.value(4, "forwardingUnit.ForwardM"))

        // Q3: one instruction in between -> MEM/WB to EX.
        val q3 = run(program("sub x2, x1, x4\nadd x0, x0, x0\nsw x2, 0(x10)"), registers)
        assertEquals(0b01, q3.value(4, "forwardingUnit.ForwardB"))

        // Q4: a load, one instruction, then a use -> MEM/WB to EX, no stall.
        val q4 = run(program("lw x1, 0(x2)\nadd x0, x0, x0\nsub x2, x1, x4"), registers)
        assertEquals(0b01, q4.value(4, "forwardingUnit.ForwardA"))
        assertEquals(0, q4.value(2, "hazardUnit.Stall"))

        // Both EX/MEM and MEM/WB hold a new x1: the newer one is used.
        val newest = run(program("add x1, x1, x2\nsub x1, x1, x3\nor x1, x1, x4"), registers)
        assertEquals(0b10, newest.value(4, "forwardingUnit.ForwardA"))
        for (source in listOf("add x1, x2, x3\nsub x2, x1, x4", "sub x2, x1, x4\nsw x2, 0(x10)", "sub x2, x1, x4\nadd x0, x0, x0\nsw x2, 0(x10)", "add x1, x1, x2\nsub x1, x1, x3\nor x1, x1, x4")) {
            assertMatchesReference(program(source), registers)
        }
    }

    @Test
    fun aLoadFollowedByAStoreForwardsFromMemWbToMem() {
        val source = program("lw x1, 4(x2)\nsw x1, 4(x3)")
        val start = CpuState.initial(registers = mapOf(1 to 5, 2 to 0x100, 3 to 0x200), memory = Memory.ofWords(mapOf(0x104 to 4242)))
        val run = run(source, start)
        assertEquals(1, run.value(4, "forwardingUnit.ForwardM"))
        assertEquals(4242, run.value(4, "forwardMMux.Out"))
        assertEquals(0, run.value(2, "hazardUnit.Stall"))
        assertEquals(2 + 4, assertMatchesReference(source, start))
    }

    @Test
    fun aLoadUseHazardStallsOneCycleAsInTheLectureDiagram() {
        // Lecture 3.6: lw x2, 20(x1) / and x4, x2, x5 / or x8, x2, x6 / add x9, x4, x2
        val source = program(
            """
            lw  x2, 20(x1)
            and x4, x2, x5
            or  x8, x2, x6
            add x9, x4, x2
            """,
        )
        val start = CpuState.initial(registers = mapOf(1 to 0x100, 5 to 0b1100, 6 to 1), memory = Memory.ofWords(mapOf(0x114 to 0b1010)))
        val run = run(source, start)

        // Cycle 3 (index 2): the hazard is detected in ID.
        assertEquals(listOf<Int?>(8, 4, 0, null, null), run.stages(2))
        assertEquals(1, run.value(2, "hazardUnit.Stall"))
        assertEquals(0, run.value(2, "hazardUnit.PCWrite"))
        // Cycle 4: IF and ID repeat, EX holds the bubble, lw continues.
        assertEquals(listOf<Int?>(8, 4, null, 0, null), run.stages(3))
        assertEquals(run[2].stages!!.slots[0], run[3].stages!!.slots[0])
        assertEquals(0, run.value(3, "hazardUnit.Stall"))
        // Cycle 5: everything moves on; and gets x2 from MEM/WB.
        assertEquals(listOf<Int?>(12, 8, 4, null, 0), run.stages(4))
        assertEquals(0b01, run.value(4, "forwardingUnit.ForwardA"))

        assertEquals(4 + 4 + 1, assertMatchesReference(source, start))
    }

    @Test
    fun codeSchedulingRemovesTheTwoStallsOfTheLectureExample() {
        val start = CpuState.initial(registers = mapOf(5 to 0x100), memory = Memory.ofWords(mapOf(0x100 to 7, 0x104 to 11, 0x108 to 13)))
        val original = program(
            """
            lw  t1, 0(t0)
            lw  t2, 4(t0)
            add t3, t1, t2
            sw  t3, 12(t0)
            lw  t4, 8(t0)
            add t5, t1, t4
            sw  t5, 16(t0)
            """,
        )
        val scheduled = program(
            """
            lw  t1, 0(t0)
            lw  t2, 4(t0)
            lw  t4, 8(t0)
            add t3, t1, t2
            sw  t3, 12(t0)
            add t5, t1, t4
            sw  t5, 16(t0)
            """,
        )
        val slow = assertMatchesReference(original, start)
        val fast = assertMatchesReference(scheduled, start)
        assertEquals(7 + 4 + 2, slow)
        assertEquals(7 + 4, fast)
    }

    @Test
    fun aTakenBranchFlushesTheThreeInstructionsBehindIt() {
        // Lecture 3.7: I1 beq taken to I9; I2, I3, I4 are flushed.
        val source = program(
            """
            I1: beq x1, x0, I9
            I2: and x12, x2, x5
            I3: or  x13, x6, x2
            I4: add x14, x2, x2
            I5: add x15, x2, x2
            I6: add x15, x2, x2
            I7: add x15, x2, x2
            I8: add x15, x2, x2
            I9: sub x7, x8, x9
            """,
        )
        val start = CpuState.initial(registers = mapOf(2 to 6, 5 to 3, 6 to 9, 8 to 50, 9 to 8))
        val run = run(source, start)
        // Cycle 4 (index 3): beq is in MEM and taken.
        assertEquals(listOf<Int?>(12, 8, 4, 0, null), run.stages(3))
        assertEquals(1, run.value(3, "branchAnd.Out"))
        // Cycle 5: the target is fetched, the wrong-path stages are empty, beq is in WB.
        assertEquals(listOf<Int?>(32, null, null, null, 0), run.stages(4))
        // 2 instructions execute; the branch costs 3 extra cycles.
        assertEquals(2 + 4 + 3, assertMatchesReference(source, start))
    }

    @Test
    fun aBranchThatIsNotTakenCostsNothing() {
        val source = program(
            """
            beq x1, x2, skip
            and x12, x2, x5
            or  x13, x6, x2
            skip: add x14, x2, x2
            """,
        )
        assertEquals(4 + 4, assertMatchesReference(source, registers))
    }

    @Test
    fun loopsFinishWithTheReferenceResult() {
        val sum = program(
            """
            loop: beq s0, s2, exit
                  add s1, s1, s0
                  add s0, s0, t0
                  beq x0, x0, loop
            exit: sw  s1, 0(x0)
                  lw  t1, 0(x0)
                  sub t2, t1, s2
            """,
        )
        assertMatchesReference(sum, CpuState.initial(registers = mapOf(5 to 1, 18 to 10)))

        // Copy four words; the loop branch reads a register written just before it.
        val copy = program(
            """
            loop: lw  t1, 0(s2)
                  sw  t1, 0(s3)
                  add s2, s2, t0
                  add s3, s3, t0
                  sub s1, s1, t2
                  beq s1, x0, done
                  beq x0, x0, loop
            done: add t3, t1, t1
            """,
            base = 0x400,
        )
        val start = CpuState.initial(
            pc = 0x400,
            registers = mapOf(5 to 4, 7 to 1, 9 to 4, 18 to 0x1000, 19 to 0x2000),
            memory = Memory.ofWords(mapOf(0x1000 to 11, 0x1004 to 22, 0x1008 to 33, 0x100C to 44)),
        )
        assertMatchesReference(copy, start)
    }

    @Test
    fun aTakenBranchStillReachesThePcWhileAWrongPathInstructionAsksForAStall() {
        // Behind the taken branch sit a load and an instruction that uses it: the hazard unit asks
        // for a stall in the same cycle the branch resolves.
        val source = program(
            """
                  beq x0, x0, target
                  lw  x5, 0(x1)
                  add x6, x5, x5
                  add x7, x1, x1
            target: add x9, x1, x1
            """,
        )
        val start = CpuState.initial(registers = mapOf(1 to 4), memory = Memory.ofWords(mapOf(4 to 99)))
        val run = run(source, start)
        assertEquals(1, run.value(3, "hazardUnit.Stall"))
        assertEquals(1, run.value(3, "branchAnd.Out"))
        assertEquals(16, run[4].machine.pc)
        assertMatchesReference(source, start)
    }

    @Test
    fun loadIntoABaseRegisterOfAStoreStalls() {
        val source = program("lw x2, 0(x1)\nsw x3, 4(x2)")
        val start = CpuState.initial(registers = mapOf(1 to 0x100, 3 to 77), memory = Memory.ofWords(mapOf(0x100 to 0x200)))
        assertEquals(2 + 4 + 1, assertMatchesReference(source, start))
    }
}
