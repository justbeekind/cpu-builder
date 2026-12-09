package edu.uconn.cpubuilder.core.circuit

enum class SignalKind { DATA, CONTROL }

data class Port(val name: String, val width: Int, val kind: SignalKind = SignalKind.DATA)

/** Port name to value. A port with no entry is undefined. */
typealias Signals = Map<String, Int>

/**
 * A block on the board. [S] is what the block stores between clock cycles.
 *
 * Within one cycle an output may be read before all inputs have settled, so each output names the
 * inputs it depends on. A register's output depends on none of them, which is what breaks loops.
 */
abstract class Component<S : Any> {
    abstract val type: String
    abstract val inputs: List<Port>
    abstract val outputs: List<Port>
    abstract val initialState: S

    open fun dependencies(output: String): Set<String> = inputs.mapTo(mutableSetOf()) { it.name }

    /** The value of [output], or null if it is undefined. [inputs] holds at least its dependencies. */
    abstract fun evaluate(output: String, inputs: Signals, state: S): Int?

    /** The state after the clock edge, given the settled inputs. */
    abstract fun clock(inputs: Signals, state: S): S
}

abstract class Combinational : Component<Unit>() {
    final override val initialState = Unit

    abstract fun evaluate(output: String, inputs: Signals): Int?

    final override fun evaluate(output: String, inputs: Signals, state: Unit): Int? = evaluate(output, inputs)

    final override fun clock(inputs: Signals, state: Unit) = Unit
}
