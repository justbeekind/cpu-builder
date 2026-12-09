package edu.uconn.cpubuilder.core.circuit

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

private data class Const(val value: Int, val width: Int = 32) : Combinational() {
    override val type = "Const"
    override val inputs = emptyList<Port>()
    override val outputs = listOf(Port("out", width))
    override fun evaluate(output: String, inputs: Signals) = value
}

private data class Inc(val width: Int = 32) : Combinational() {
    override val type = "Inc"
    override val inputs = listOf(Port("in", width))
    override val outputs = listOf(Port("out", width))
    override fun evaluate(output: String, inputs: Signals) = inputs["in"]?.plus(1)
}

private class Mux : Combinational() {
    override val type = "Mux"
    override val inputs = listOf(Port("0", 32), Port("1", 32), Port("sel", 1, SignalKind.CONTROL))
    override val outputs = listOf(Port("out", 32))
    override fun evaluate(output: String, inputs: Signals) = inputs["sel"]?.let { inputs[it.toString()] }
}

/** Latches "in" on every clock edge; holds its value when "in" is undefined. */
private class Reg(start: Int = 0) : Component<Int>() {
    override val type = "Reg"
    override val inputs = listOf(Port("in", 32))
    override val outputs = listOf(Port("out", 32))
    override val initialState = start
    override fun dependencies(output: String) = emptySet<String>()
    override fun evaluate(output: String, inputs: Signals, state: Int) = state
    override fun clock(inputs: Signals, state: Int) = inputs["in"] ?: state
}

private fun ref(text: String) = text.split(".").let { PortRef(it[0], it[1]) }

private fun wire(from: String, to: String) = Wire(ref(from), ref(to))

class SimulatorTest {
    @Test
    fun combinationalLogicSettlesInDependencyOrder() {
        // Declared in reverse so that settling order cannot come from declaration order.
        val circuit = Circuit(
            linkedMapOf("b" to Inc(), "a" to Inc(), "k" to Const(5)),
            listOf(wire("a.out", "b.in"), wire("k.out", "a.in")),
        )
        assertEquals(emptyList(), circuit.check())
        val sim = Simulator(circuit)
        val values = sim.cycle(sim.initialState).values
        assertEquals(mapOf(ref("k.out") to 5, ref("a.out") to 6, ref("b.out") to 7), values)
    }

    @Test
    fun registerBreaksTheLoopAndLatchesOnTheClockEdge() {
        val circuit = Circuit(
            mapOf("pc" to Reg(), "inc" to Inc()),
            listOf(wire("pc.out", "inc.in"), wire("inc.out", "pc.in")),
        )
        assertEquals(emptyList(), circuit.check())
        val sim = Simulator(circuit)

        val first = sim.cycle(sim.initialState)
        assertEquals(0, first.values[ref("pc.out")])
        assertEquals(1, first.values[ref("inc.out")])
        assertEquals(1, first.next["pc"])

        val second = sim.cycle(first.next)
        assertEquals(1, second.values[ref("pc.out")])
        assertEquals(2, second.next["pc"])
    }

    @Test
    fun cycleDoesNotChangeTheStateItWasGiven() {
        val circuit = Circuit(
            mapOf("pc" to Reg(), "inc" to Inc()),
            listOf(wire("pc.out", "inc.in"), wire("inc.out", "pc.in")),
        )
        val sim = Simulator(circuit)
        val start = sim.initialState
        sim.cycle(start)
        assertEquals(0, start["pc"])
        assertEquals(1, sim.cycle(start).next["pc"])
    }

    @Test
    fun stateCanBeReplacedPerComponent() {
        val circuit = Circuit(mapOf("pc" to Reg()))
        val sim = Simulator(circuit)
        val state = sim.initialState.with("pc", 80000)
        assertEquals(80000, sim.cycle(state).values[ref("pc.out")])
        assertEquals(0, sim.initialState["pc"])
    }

    @Test
    fun unconnectedInputIsUndefinedAndPropagates() {
        val circuit = Circuit(
            mapOf("a" to Inc(), "b" to Inc()),
            listOf(wire("a.out", "b.in")),
        )
        assertEquals(emptyList(), circuit.check())
        val sim = Simulator(circuit)
        val values = sim.cycle(sim.initialState).values
        assertNull(values[ref("a.out")])
        assertNull(values[ref("b.out")])
    }

    @Test
    fun componentDecidesWhichUndefinedInputsMatter() {
        val circuit = Circuit(
            mapOf("sel" to Const(1, width = 1), "k" to Const(9), "mux" to Mux()),
            listOf(wire("sel.out", "mux.sel"), wire("k.out", "mux.1")),
        )
        val sim = Simulator(circuit)
        assertEquals(9, sim.cycle(sim.initialState).values[ref("mux.out")])
    }

    @Test
    fun outputsAreMaskedToTheirPortWidth() {
        val circuit = Circuit(
            mapOf("k" to Const(15, width = 4), "inc" to Inc(width = 4)),
            listOf(wire("k.out", "inc.in")),
        )
        val sim = Simulator(circuit)
        assertEquals(0, sim.cycle(sim.initialState).values[ref("inc.out")])
    }

    @Test
    fun loopWithoutARegisterIsAWiringError() {
        val circuit = Circuit(
            mapOf("a" to Inc(), "b" to Inc(), "k" to Const(1), "c" to Inc()),
            listOf(wire("a.out", "b.in"), wire("b.out", "a.in"), wire("k.out", "c.in")),
        )
        val error = circuit.check().single() as CircuitError.CombinationalLoop
        assertEquals(setOf(ref("a.out"), ref("b.out")), error.path.toSet())
        assertEquals(2, error.path.size)
    }

    @Test
    fun selfLoopIsAWiringError() {
        val circuit = Circuit(mapOf("a" to Inc()), listOf(wire("a.out", "a.in")))
        assertEquals(listOf(CircuitError.CombinationalLoop(listOf(ref("a.out")))), circuit.check())
    }

    @Test
    fun unknownPortsAreReported() {
        val circuit = Circuit(
            mapOf("k" to Const(1), "a" to Inc()),
            listOf(wire("k.nope", "a.in"), wire("k.out", "a.nope"), wire("ghost.out", "a.in"), wire("a.in", "a.in")),
        )
        assertEquals(
            listOf(ref("k.nope"), ref("a.nope"), ref("ghost.out"), ref("a.in")),
            circuit.check().filterIsInstance<CircuitError.UnknownPort>().map { it.ref },
        )
    }

    @Test
    fun widthMismatchIsReported() {
        val bad = wire("k.out", "a.in")
        val circuit = Circuit(mapOf("k" to Const(1, width = 5), "a" to Inc()), listOf(bad))
        assertEquals(listOf(CircuitError.WidthMismatch(bad, 5, 32)), circuit.check())
    }

    @Test
    fun twoDriversOnOneInputAreReported() {
        val circuit = Circuit(
            mapOf("k" to Const(1), "j" to Const(2), "a" to Inc()),
            listOf(wire("k.out", "a.in"), wire("j.out", "a.in")),
        )
        assertEquals(
            listOf(CircuitError.MultipleDrivers(ref("a.in"), listOf(ref("k.out"), ref("j.out")))),
            circuit.check(),
        )
    }

    @Test
    fun oneOutputMayFeedManyInputs() {
        val circuit = Circuit(
            mapOf("k" to Const(3), "a" to Inc(), "b" to Inc()),
            listOf(wire("k.out", "a.in"), wire("k.out", "b.in")),
        )
        assertEquals(emptyList(), circuit.check())
        val sim = Simulator(circuit)
        val values = sim.cycle(sim.initialState).values
        assertEquals(4, values[ref("a.out")])
        assertEquals(4, values[ref("b.out")])
    }

    @Test
    fun simulatorRejectsACircuitWithWiringErrors() {
        val circuit = Circuit(mapOf("a" to Inc()), listOf(wire("a.out", "a.in")))
        assertFailsWith<IllegalArgumentException> { Simulator(circuit) }
    }
}
