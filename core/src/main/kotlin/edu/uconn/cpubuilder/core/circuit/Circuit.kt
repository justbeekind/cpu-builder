package edu.uconn.cpubuilder.core.circuit

data class PortRef(val component: String, val port: String) {
    override fun toString() = "$component.$port"

    companion object {
        /** Splits at the first dot: "instructionMemory.Instruction[30,14-12]" is port "Instruction[30,14-12]". */
        fun parse(text: String): PortRef {
            require('.' in text) { "Port reference needs a dot: $text" }
            return PortRef(text.substringBefore('.'), text.substringAfter('.'))
        }
    }
}

/** Connects an output ([from]) to an input ([to]). One output may feed many inputs. */
data class Wire(val from: PortRef, val to: PortRef)

sealed interface CircuitError {
    data class UnknownPort(val wire: Wire, val ref: PortRef) : CircuitError
    data class WidthMismatch(val wire: Wire, val fromWidth: Int, val toWidth: Int) : CircuitError
    data class MultipleDrivers(val input: PortRef, val drivers: List<PortRef>) : CircuitError

    /** Outputs that depend on each other with no register in between; the last feeds the first. */
    data class CombinationalLoop(val path: List<PortRef>) : CircuitError
}

data class Circuit(val components: Map<String, Component<*>>, val wires: List<Wire> = emptyList()) {
    fun outputPort(ref: PortRef): Port? = components[ref.component]?.outputs?.find { it.name == ref.port }

    fun inputPort(ref: PortRef): Port? = components[ref.component]?.inputs?.find { it.name == ref.port }

    fun driverOf(input: PortRef): PortRef? = wires.firstOrNull { it.to == input }?.from

    fun check(): List<CircuitError> {
        val errors = mutableListOf<CircuitError>()
        for (wire in wires) {
            val from = outputPort(wire.from)
            val to = inputPort(wire.to)
            when {
                from == null -> errors += CircuitError.UnknownPort(wire, wire.from)
                to == null -> errors += CircuitError.UnknownPort(wire, wire.to)
                from.width != to.width -> errors += CircuitError.WidthMismatch(wire, from.width, to.width)
            }
        }
        wires.groupBy({ it.to }, { it.from })
            .filterValues { it.size > 1 }
            .mapTo(errors) { (input, drivers) -> CircuitError.MultipleDrivers(input, drivers) }
        if (errors.isEmpty()) {
            val order = evaluationOrder(this)
            if (order is EvaluationOrder.Loop) errors += CircuitError.CombinationalLoop(order.path)
        }
        return errors
    }
}
