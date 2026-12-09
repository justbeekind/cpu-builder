package edu.uconn.cpubuilder.core.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HazardUnitsTest {
    private val forwarding = ForwardingUnit()
    private val hazard = HazardUnit()

    private fun forward(
        rs1: Int = 0, rs2: Int = 0,
        exMemRd: Int = 0, exMemRegWrite: Int = 0, exMemMemRead: Int = 0, exMemRs2: Int = 0,
        memWbRd: Int = 0, memWbRegWrite: Int = 0, memWbMemRead: Int = 0,
    ) = mapOf(
        "ID/EX.rs1" to rs1, "ID/EX.rs2" to rs2,
        "EX/MEM.rd" to exMemRd, "EX/MEM.RegWrite" to exMemRegWrite, "EX/MEM.MemRead" to exMemMemRead, "EX/MEM.rs2" to exMemRs2,
        "MEM/WB.rd" to memWbRd, "MEM/WB.RegWrite" to memWbRegWrite, "MEM/WB.MemRead" to memWbMemRead,
    )

    @Test
    fun forwardsFromExMemWhenTheInstructionInMemWritesANeededRegister() {
        val inputs = forward(rs1 = 1, rs2 = 5, exMemRd = 1, exMemRegWrite = 1)
        assertEquals(0b10, forwarding.evaluate("ForwardA", inputs))
        assertEquals(0b00, forwarding.evaluate("ForwardB", inputs))
        assertEquals(0b10, forwarding.evaluate("ForwardB", forward(rs2 = 1, exMemRd = 1, exMemRegWrite = 1)))
    }

    @Test
    fun doesNotForwardFromExMemForX0OrWithoutRegWriteOrForALoad() {
        assertEquals(0, forwarding.evaluate("ForwardA", forward(rs1 = 0, exMemRd = 0, exMemRegWrite = 1)))
        assertEquals(0, forwarding.evaluate("ForwardA", forward(rs1 = 1, exMemRd = 1, exMemRegWrite = 0)))
        assertEquals(0, forwarding.evaluate("ForwardA", forward(rs1 = 1, exMemRd = 1, exMemRegWrite = 1, exMemMemRead = 1)))
    }

    @Test
    fun forwardsFromMemWbUnlessExMemAlreadyDoes() {
        assertEquals(0b01, forwarding.evaluate("ForwardA", forward(rs1 = 1, memWbRd = 1, memWbRegWrite = 1)))
        assertEquals(0b01, forwarding.evaluate("ForwardB", forward(rs2 = 1, memWbRd = 1, memWbRegWrite = 1)))
        // Both stages write x1: the newer value in EX/MEM wins.
        assertEquals(
            0b10,
            forwarding.evaluate("ForwardA", forward(rs1 = 1, exMemRd = 1, exMemRegWrite = 1, memWbRd = 1, memWbRegWrite = 1)),
        )
        assertEquals(0, forwarding.evaluate("ForwardA", forward(rs1 = 0, memWbRd = 0, memWbRegWrite = 1)))
        // A load in MEM cannot forward yet, but once it is in WB it can.
        assertEquals(
            0b01,
            forwarding.evaluate("ForwardA", forward(rs1 = 1, memWbRd = 1, memWbRegWrite = 1, memWbMemRead = 1)),
        )
    }

    @Test
    fun forwardMIsForALoadFollowedByAStoreOfTheLoadedRegister() {
        assertEquals(1, forwarding.evaluate("ForwardM", forward(exMemRs2 = 1, memWbRd = 1, memWbMemRead = 1)))
        assertEquals(0, forwarding.evaluate("ForwardM", forward(exMemRs2 = 1, memWbRd = 1, memWbMemRead = 0)))
        assertEquals(0, forwarding.evaluate("ForwardM", forward(exMemRs2 = 2, memWbRd = 1, memWbMemRead = 1)))
        assertEquals(0, forwarding.evaluate("ForwardM", forward(exMemRs2 = 0, memWbRd = 0, memWbMemRead = 1)))
    }

    @Test
    fun forwardingOutputsAreUndefinedWithoutTheInputsTheyRead() {
        assertNull(forwarding.evaluate("ForwardA", forward() - "ID/EX.rs1"))
        assertNull(forwarding.evaluate("ForwardB", forward() - "MEM/WB.RegWrite"))
        assertNull(forwarding.evaluate("ForwardM", forward() - "EX/MEM.rs2"))
        // ForwardM does not read the ALU-operand inputs.
        assertEquals(0, forwarding.evaluate("ForwardM", forward() - "ID/EX.rs1" - "EX/MEM.RegWrite"))
        assertEquals(setOf("MEM/WB.rd", "EX/MEM.rs2", "MEM/WB.MemRead"), forwarding.dependencies("ForwardM"))
    }

    private fun load(memRead: Int = 1, rd: Int = 2, rs1: Int = 0, rs2: Int = 0, memWrite: Int = 0) = mapOf(
        "ID/EX.MemRead" to memRead, "ID/EX.rd" to rd, "IF/ID.rs1" to rs1, "IF/ID.rs2" to rs2, "MemWrite" to memWrite,
    )

    private fun outputs(inputs: Map<String, Int>) = listOf("Stall", "PCWrite", "IF/IDWrite").map { hazard.evaluate(it, inputs) }

    @Test
    fun stallsWhenTheInstructionInIdReadsWhatTheLoadInExWrites() {
        assertEquals(listOf<Int?>(1, 0, 0), outputs(load(rs1 = 2)))
        assertEquals(listOf<Int?>(1, 0, 0), outputs(load(rs2 = 2)))
    }

    @Test
    fun doesNotStallOtherwise() {
        assertEquals(listOf<Int?>(0, 1, 1), outputs(load(rs1 = 3, rs2 = 4)))
        assertEquals(listOf<Int?>(0, 1, 1), outputs(load(memRead = 0, rs1 = 2, rs2 = 2)))
        assertEquals(listOf<Int?>(0, 1, 1), outputs(load(rd = 0, rs1 = 0, rs2 = 0)))
    }

    @Test
    fun aStoreInIdDoesNotStallForItsRs2ButDoesForItsBase() {
        assertEquals(listOf<Int?>(0, 1, 1), outputs(load(rs1 = 3, rs2 = 2, memWrite = 1)))
        assertEquals(listOf<Int?>(1, 0, 0), outputs(load(rs1 = 2, rs2 = 3, memWrite = 1)))
    }

    @Test
    fun hazardOutputsAreUndefinedOnlyWhenTheAnswerDependsOnAMissingInput() {
        assertNull(hazard.evaluate("Stall", load() - "ID/EX.MemRead"))
        assertNull(hazard.evaluate("Stall", load(rs1 = 2) - "MemWrite"))
        assertEquals(0, hazard.evaluate("Stall", load(memRead = 0) - "IF/ID.rs1"))
    }

    @Test
    fun aPcWithAWriteInputHoldsOnZero() {
        val pc = Pc(hasWrite = true)
        assertEquals(listOf("In", "Write"), pc.inputs.map { it.name })
        assertEquals(listOf("In"), Pc().inputs.map { it.name })
        val state = WordState(8)
        assertEquals(WordState(8), pc.clock(mapOf("In" to 12, "Write" to 0), state))
        assertEquals(WordState(12), pc.clock(mapOf("In" to 12, "Write" to 1), state))
        assertEquals(WordState(12), pc.clock(mapOf("In" to 12), state))
        assertEquals(WordState(12), Pc().clock(mapOf("In" to 12, "Write" to 0), state))
    }

    @Test
    fun forwardingRegistersCarryTheExtraFields() {
        fun names(register: PipelineRegister) = register.fields.map { it.name }
        assertEquals(listOf("Instruction[19-15]", "Instruction[24-20]"), names(PipelineRegister.idEx(forwarding = true)).takeLast(2))
        assertEquals("Instruction[24-20]", names(PipelineRegister.exMem(forwarding = true)).last())
        assertEquals("MemRead", names(PipelineRegister.memWb(forwarding = true)).last())
        assertEquals(names(PipelineRegister.idEx()), names(PipelineRegister.idEx(forwarding = true)).dropLast(2))
    }
}
