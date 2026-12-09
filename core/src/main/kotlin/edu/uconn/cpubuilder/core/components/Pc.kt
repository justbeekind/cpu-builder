package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Component
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.circuit.SignalKind
import edu.uconn.cpubuilder.core.circuit.Signals

/** [hasWrite] adds a `Write` input: 0 holds the PC (a stall). */
data class Pc(val hasWrite: Boolean = false) : Component<WordState>() {
    override val type = "Pc"
    override val inputs = listOfNotNull(
        Port("In", 32),
        Port(WRITE, 1, SignalKind.CONTROL).takeIf { hasWrite },
    )
    override val outputs = listOf(Port("Out", 32))
    override val initialState = WordState(0)

    override fun dependencies(output: String) = emptySet<String>()

    override fun evaluate(output: String, inputs: Signals, state: WordState) = state.value

    override fun clock(inputs: Signals, state: WordState) =
        if (hasWrite && inputs[WRITE]?.and(1) == 0) state else WordState(inputs["In"])

    companion object {
        const val WRITE = "Write"
    }
}
