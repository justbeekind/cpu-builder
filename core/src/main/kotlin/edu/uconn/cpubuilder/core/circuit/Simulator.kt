package edu.uconn.cpubuilder.core.circuit

/** What every component stores, keyed by component id. */
data class CircuitState(private val states: Map<String, Any>) {
    operator fun get(component: String): Any = states.getValue(component)

    fun with(component: String, state: Any) = CircuitState(states + (component to state))
}

/** One clock cycle: the settled value of every defined output, and the state after the clock edge. */
data class Cycle(val values: Map<PortRef, Int>, val next: CircuitState)

internal sealed interface EvaluationOrder {
    data class Sorted(val outputs: List<PortRef>) : EvaluationOrder
    data class Loop(val path: List<PortRef>) : EvaluationOrder
}

private fun driversByInput(circuit: Circuit): Map<PortRef, PortRef> = circuit.wires.associate { it.to to it.from }

/** Orders outputs so each comes after the outputs it depends on, or finds a loop. */
internal fun evaluationOrder(circuit: Circuit): EvaluationOrder {
    val drivers = driversByInput(circuit)
    val sorted = LinkedHashSet<PortRef>()
    val visiting = LinkedHashSet<PortRef>()

    fun visit(output: PortRef): List<PortRef>? {
        if (output in sorted) return null
        if (!visiting.add(output)) return visiting.dropWhile { it != output }
        val component = circuit.components.getValue(output.component)
        for (input in component.dependencies(output.port)) {
            val driver = drivers[PortRef(output.component, input)] ?: continue
            visit(driver)?.let { return it }
        }
        visiting -= output
        sorted += output
        return null
    }

    for ((id, component) in circuit.components) {
        for (port in component.outputs) {
            visit(PortRef(id, port.name))?.let { return EvaluationOrder.Loop(it) }
        }
    }
    return EvaluationOrder.Sorted(sorted.toList())
}

private fun mask(value: Int, width: Int) = if (width >= 32) value else value and ((1 shl width) - 1)

@Suppress("UNCHECKED_CAST")
private fun <S : Any> Component<S>.stateIn(state: CircuitState, id: String) = state[id] as S

private fun <S : Any> Component<S>.evaluateIn(state: CircuitState, id: String, output: String, inputs: Signals) =
    evaluate(output, inputs, stateIn(state, id))

private fun <S : Any> Component<S>.clockIn(state: CircuitState, id: String, inputs: Signals): S =
    clock(inputs, stateIn(state, id))

/** Runs a circuit that passes [Circuit.check], one clock cycle at a time. */
class Simulator(val circuit: Circuit) {
    private val order: List<PortRef>
    private val drivers = driversByInput(circuit)

    init {
        val errors = circuit.check()
        require(errors.isEmpty()) { "circuit has wiring errors: $errors" }
        order = (evaluationOrder(circuit) as EvaluationOrder.Sorted).outputs
    }

    val initialState = CircuitState(circuit.components.mapValues { it.value.initialState })

    fun cycle(state: CircuitState): Cycle {
        val values = HashMap<PortRef, Int>()

        fun inputsOf(id: String, component: Component<*>): Signals = buildMap {
            for (port in component.inputs) {
                val value = drivers[PortRef(id, port.name)]?.let(values::get) ?: continue
                put(port.name, value)
            }
        }

        for (output in order) {
            val component = circuit.components.getValue(output.component)
            val value = component.evaluateIn(state, output.component, output.port, inputsOf(output.component, component))
                ?: continue
            values[output] = mask(value, circuit.outputPort(output)!!.width)
        }

        val next = circuit.components.mapValues { (id, component) ->
            component.clockIn(state, id, inputsOf(id, component))
        }
        return Cycle(values, CircuitState(next))
    }
}
