package edu.uconn.cpubuilder.core.components

import edu.uconn.cpubuilder.core.circuit.Component
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.circuit.SignalKind
import edu.uconn.cpubuilder.core.circuit.Signals

/**
 * With [writeFirst] a read returns the value being written in the same cycle ("write in the first
 * half, read in the second"). The read outputs then depend on the write inputs, which is only legal
 * when a pipeline register separates them from the write-back path.
 */
data class RegisterFile(val writeFirst: Boolean = false) : Component<RegistersState>() {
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

    private fun readPort(output: String) = if (output == "Read data 1") "Read register 1" else "Read register 2"

    override fun dependencies(output: String) =
        if (writeFirst) setOf(readPort(output), "Write register", "Write data", "RegWrite") else setOf(readPort(output))

    override fun evaluate(output: String, inputs: Signals, state: RegistersState): Int? {
        val register = inputs[readPort(output)]?.and(31) ?: return null
        if (!writeFirst || register == 0) return state.values[register]
        val regWrite = inputs["RegWrite"]?.and(1) ?: return null
        if (regWrite == 0) return state.values[register]
        val written = inputs["Write register"]?.and(31) ?: return null
        return if (written == register) inputs["Write data"] else state.values[register]
    }

    override fun clock(inputs: Signals, state: RegistersState): RegistersState {
        if (inputs["RegWrite"]?.and(1) != 1) return state
        val register = inputs["Write register"]?.and(31) ?: return state
        val data = inputs["Write data"] ?: return state
        if (register == 0) return state
        return RegistersState(state.values.toMutableList().also { it[register] = data })
    }
}
