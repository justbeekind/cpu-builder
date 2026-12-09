package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Component
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.circuit.Signals

class Pc : Component<WordState>() {
    override val type = "Pc"
    override val inputs = listOf(Port("In", 32))
    override val outputs = listOf(Port("Out", 32))
    override val initialState = WordState(0)

    override fun dependencies(output: String) = emptySet<String>()

    override fun evaluate(output: String, inputs: Signals, state: WordState) = state.value

    override fun clock(inputs: Signals, state: WordState) = WordState(inputs["In"])
}
