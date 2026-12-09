package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Component
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.circuit.SignalKind
import edu.uconn.cpubuilder.core.circuit.Signals

class RegisterFile : Component<RegistersState>() {
    override val type = "RegisterFile"
    override val inputs = listOf(
        Port("Read register 1", 5),
        Port("Read register 2", 5),
        Port("Write register", 5),
        Port("Write data", 32),
        Port("RegWrite", 1, SignalKind.CONTROL),
    )
    override val outputs = listOf(Port("Read data 1", 32), Port("Read data 2", 32))
    override val initialState = RegistersState(List(32) { 0 })

    override fun dependencies(output: String) =
        setOf(if (output == "Read data 1") "Read register 1" else "Read register 2")

    override fun evaluate(output: String, inputs: Signals, state: RegistersState): Int? {
        val register = inputs[dependencies(output).first()] ?: return null
        return state.values[register and 31]
    }

    override fun clock(inputs: Signals, state: RegistersState): RegistersState {
        if (inputs["RegWrite"]?.and(1) != 1) return state
        val register = inputs["Write register"]?.and(31) ?: return state
        val data = inputs["Write data"] ?: return state
        if (register == 0) return state
        return RegistersState(state.values.toMutableList().also { it[register] = data })
    }
}
