package edu.uconn.cpubuilder.core.machine

import edu.uconn.cpubuilder.core.asm.AssemblyResult
import edu.uconn.cpubuilder.core.asm.assemble
import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.core.components.Constant
import edu.uconn.cpubuilder.core.components.PipelineRegister
import edu.uconn.cpubuilder.core.components.pipelinedDatapath
import edu.uconn.cpubuilder.core.components.singleCycleDatapath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PipelineTrackerTest {
    private val program = (assemble("add x1, x1, x1\n".repeat(6)) as AssemblyResult.Success).program

    /** Four registers with Write and Flush inputs, each driven by a 1-bit constant the test reads values for. */
    private val circuit = Circuit(
        components = mapOf(
            "ifId" to PipelineRegister.ifId(hasWrite = true, hasFlush = true),
            "idEx" to PipelineRegister.idEx(hasWrite = true, hasFlush = true),
            "exMem" to PipelineRegister.exMem(hasFlush = true),
            "memWb" to PipelineRegister.memWb(),
            "ifIdWrite" to Constant(1, 1),
            "ifIdFlush" to Constant(0, 1),
            "idExFlush" to Constant(0, 1),
            "exMemFlush" to Constant(0, 1),
        ),
        wires = listOf(
            Wire(PortRef("ifIdWrite", "Out"), PortRef("ifId", "Write")),
            Wire(PortRef("ifIdFlush", "Out"), PortRef("ifId", "Flush")),
            Wire(PortRef("idExFlush", "Out"), PortRef("idEx", "Flush")),
            Wire(PortRef("exMemFlush", "Out"), PortRef("exMem", "Flush")),
        ),
    )

    private fun signals(ifIdWrite: Int = 1, ifIdFlush: Int = 0, idExFlush: Int = 0, exMemFlush: Int = 0) = mapOf(
        PortRef("ifIdWrite", "Out") to ifIdWrite,
        PortRef("ifIdFlush", "Out") to ifIdFlush,
        PortRef("idExFlush", "Out") to idExFlush,
        PortRef("exMemFlush", "Out") to exMemFlush,
    )

    private fun tracker() = PipelineTracker(circuit, program, (pipelineStatus(circuit) as PipelineStatus.Complete).registers)

    private fun StageView.addresses() = slots.map { it?.address }

    @Test
    fun instructionsAdvanceOneStagePerCycle() {
        val tracker = tracker()
        var view = tracker.first(0)
        assertEquals(listOf<Int?>(0, null, null, null, null), view.addresses())
        view = tracker.next(view, signals(), 0, 4)
        view = tracker.next(view, signals(), 4, 8)
        assertEquals(listOf<Int?>(8, 4, 0, null, null), view.addresses())
    }

    @Test
    fun aStallHoldsIfAndIdAndPutsABubbleInEx() {
        val tracker = tracker()
        var view = tracker.first(0)
        view = tracker.next(view, signals(), 0, 4)
        view = tracker.next(view, signals(), 4, 8)
        val stalledFetch = view.slots[0]
        // PC and IF/ID are held for one cycle.
        view = tracker.next(view, signals(ifIdWrite = 0), 8, 8)
        assertEquals(listOf<Int?>(8, 4, null, 0, null), view.addresses())
        assertEquals(stalledFetch, view.slots[0])
        view = tracker.next(view, signals(), 8, 12)
        assertEquals(listOf<Int?>(12, 8, 4, null, 0), view.addresses())
    }

    @Test
    fun aFlushEmptiesTheStagesBehindATakenBranch() {
        val tracker = tracker()
        var view = tracker.first(0)
        view = tracker.next(view, signals(), 0, 4)
        view = tracker.next(view, signals(), 4, 8)
        view = tracker.next(view, signals(), 8, 12)
        assertEquals(listOf<Int?>(12, 8, 4, 0, null), view.addresses())
        // The instruction at 0 is a taken branch in MEM: flush IF/ID, ID/EX, EX/MEM and jump to 20.
        view = tracker.next(view, signals(ifIdFlush = 1, idExFlush = 1, exMemFlush = 1), 12, 20)
        assertEquals(listOf<Int?>(20, null, null, null, 0), view.addresses())
    }

    @Test
    fun fetchingOutsideTheProgramLeavesIfEmptyAndTheSameAddressTwiceIsTwoSlots() {
        val tracker = tracker()
        var view = tracker.first(0)
        view = tracker.next(view, signals(), 0, 0)
        assertEquals(listOf<Int?>(0, 0, null, null, null), view.addresses())
        assertEquals(listOf(1, 0), view.slots.take(2).map { it!!.sequence })
        view = tracker.next(view, signals(), 0, 24)
        assertNull(view.slots[0])
        assertNull(tracker.next(view, signals(), 24, null).slots[0])
    }

    @Test
    fun onlyACircuitWithAllFourRegistersIsTracked() {
        assertNull(CircuitRun(singleCycleDatapath(), program)[0].stages)
        assertEquals(listOf<Int?>(0, null, null, null, null), CircuitRun(pipelinedDatapath(), program)[0].stages!!.addresses())
        val full = pipelinedDatapath()
        val missingOne = Circuit(full.components - "memWb", full.wires.filter { "memWb" !in listOf(it.from.component, it.to.component) })
        assertNull(CircuitRun(missingOne, program)[0].stages)
    }
}
