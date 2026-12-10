package edu.uconn.cpubuilder.core.machine

import edu.uconn.cpubuilder.core.asm.AssemblyResult
import edu.uconn.cpubuilder.core.asm.assemble
import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.components.PipelineRegister
import edu.uconn.cpubuilder.core.components.Pipelined
import edu.uconn.cpubuilder.core.components.Stage
import edu.uconn.cpubuilder.core.components.forwardingDatapath
import edu.uconn.cpubuilder.core.components.pipelinedDatapath
import edu.uconn.cpubuilder.core.components.singleCycleDatapath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PipelineStatusTest {
    private val program = (assemble("add t0, x0, x0\nadd t1, t0, t0\n") as AssemblyResult.Success).program

    @Test
    fun `the datapaths report their pipeline`() {
        assertEquals(PipelineStatus.None, CircuitRun(singleCycleDatapath(), program).pipeline)
        assertIs<PipelineStatus.Complete>(CircuitRun(pipelinedDatapath(), program).pipeline)
        assertIs<PipelineStatus.Complete>(CircuitRun(forwardingDatapath(), program).pipeline)
    }

    @Test
    fun `a missing register is incomplete and the run never halts`() {
        val full = pipelinedDatapath()
        val circuit = Circuit(
            full.components - Pipelined.MEM_WB,
            full.wires.filter { Pipelined.MEM_WB !in listOf(it.from.component, it.to.component) },
        )
        val run = CircuitRun(circuit, program)
        assertEquals(PipelineStatus.Incomplete(missing = listOf(Stage.MEM_WB), duplicated = emptyList()), run.pipeline)
        assertNull(run[0].stages)
        assertTrue((0..30).none(run::isHalted))
        assertNull(run.haltCycle(30))
    }

    @Test
    fun `a duplicated register is incomplete and the run never halts`() {
        val full = pipelinedDatapath()
        val circuit = Circuit(full.components + ("extraIfId" to PipelineRegister.ifId()), full.wires)
        val run = CircuitRun(circuit, program)
        assertEquals(PipelineStatus.Incomplete(missing = emptyList(), duplicated = listOf(Stage.IF_ID)), run.pipeline)
        assertNull(run[0].stages)
        assertTrue((0..30).none(run::isHalted))
    }

    @Test
    fun `haltCycle finds the first halted cycle within the limit`() {
        val single = CircuitRun(singleCycleDatapath(), program)
        assertEquals(2, single.haltCycle(10))
        assertNull(single.haltCycle(1))
        val pipelined = CircuitRun(forwardingDatapath(), program)
        val halt = assertNotNull(pipelined.haltCycle(50))
        assertTrue(pipelined.isHalted(halt))
        assertFalse(pipelined.isHalted(halt - 1))
    }
}
