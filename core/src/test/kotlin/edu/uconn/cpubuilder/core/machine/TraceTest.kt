package edu.uconn.cpubuilder.core.machine

import edu.uconn.cpubuilder.core.asm.AssemblyResult
import edu.uconn.cpubuilder.core.asm.assemble
import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.circuit.Simulator
import edu.uconn.cpubuilder.core.components.Adder
import edu.uconn.cpubuilder.core.components.singleCycleDatapath
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.core.cpu.CpuState
import edu.uconn.cpubuilder.core.cpu.ReferenceCpu
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class TraceTest {
    private val source = """
        loop: beq s0, s2, exit
              add s1, s1, s0
              add s0, s0, t0
              beq x0, x0, loop
        exit: sw s1, 0(x0)
              lw t1, 0(x0)
    """.trimIndent()
    private val program = (assemble(source) as AssemblyResult.Success).program
    private val start = CpuState.initial(pc = 0, registers = mapOf(5 to 1, 18 to 10))
    private val reference = ReferenceCpu.run(program, start).states
    private val circuit = singleCycleDatapath()
    private val run = CircuitRun(circuit, program, start)

    @Test
    fun `machine view matches the reference cpu at every cycle`() {
        for (i in reference.indices) assertEquals(reference[i], run[i].machine.toCpuState(), "cycle $i")
    }

    @Test
    fun `halts exactly at the last reference state`() {
        val last = reference.lastIndex
        for (i in 0 until last) assertFalse(run.isHalted(i), "cycle $i")
        assertTrue(run.isHalted(last))
        assertEquals(last + 2, run.also { it[last + 1] }.computed.size)
    }

    @Test
    fun `cycles are computed lazily and cached`() {
        assertEquals(1, run.computed.size)
        run[3]
        assertEquals(4, run.computed.size)
        assertSame(run[3], run[3])
        run[1]
        assertEquals(4, run.computed.size)
    }

    @Test
    fun `values of cycle zero match a direct simulator cycle`() {
        val simulator = Simulator(circuit)
        val direct = simulator.cycle(simulator.stateFor(program, start))
        assertEquals(direct.values, run[0].values)
        assertEquals(direct.next, run[1].state)
    }

    @Test
    fun `an invalid circuit is rejected`() {
        val loop = Circuit(
            mapOf("a" to Adder(), "b" to Adder()),
            listOf(
                Wire(PortRef("a", "Sum"), PortRef("b", "A")),
                Wire(PortRef("b", "Sum"), PortRef("a", "A")),
            ),
        )
        assertFailsWith<IllegalArgumentException> { CircuitRun(loop, program) }
    }

    @Test
    fun `a circuit with no pc never halts`() {
        val noPc = CircuitRun(Circuit(mapOf("add" to Adder())), program)
        assertNull(noPc[0].machine.pc)
        assertFalse(noPc.isHalted(0))
        assertFalse(noPc.isHalted(5))
    }
}
