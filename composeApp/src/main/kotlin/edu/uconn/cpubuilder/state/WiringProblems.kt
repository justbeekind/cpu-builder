package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.board.Placement
import edu.uconn.cpubuilder.board.Shapes
import edu.uconn.cpubuilder.core.circuit.CircuitError
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire

/** Turns block ids into the names the board shows, so a message never prints "adder1". */
fun interface ComponentNames {
    fun name(id: String): String

    companion object {
        /** The id itself, for messages written without a board. */
        val Raw = ComponentNames { it }
    }
}

/**
 * The block's name as the board draws it. When two blocks share a name each gets where it sits on the board,
 * for example "Add (top left)"; blocks that land in the same part of the board are numbered instead.
 */
fun boardNames(placements: Map<String, Placement>): ComponentNames {
    if (placements.isEmpty()) return ComponentNames.Raw
    val shapes = placements.mapValues { Shapes.of(it.value.component) }
    val minX = placements.values.minOf { it.origin.x }
    val maxX = placements.values.maxOf { it.origin.x }
    val minY = placements.values.minOf { it.origin.y }
    val maxY = placements.values.maxOf { it.origin.y }
    fun third(value: Int, low: Int, high: Int, names: List<String>): String {
        if (high == low) return names[1]
        return names[((value - low) * 3 / (high - low + 1)).coerceIn(0, 2)]
    }
    fun where(placement: Placement): String {
        val row = third(placement.origin.y, minY, maxY, listOf("top", "middle", "bottom"))
        val column = third(placement.origin.x, minX, maxX, listOf("left", "center", "right"))
        return if (row == "middle" && column == "center") "center" else if (row == "middle") column else if (column == "center") row else "$row $column"
    }
    val names = mutableMapOf<String, String>()
    for ((name, group) in placements.values.groupBy { shapes.getValue(it.id).name }) {
        if (group.size == 1) {
            names[group.single().id] = name
            continue
        }
        val byPlace = group.groupBy(::where)
        for ((place, sameSpot) in byPlace) {
            for ((i, placement) in sameSpot.sortedWith(compareBy({ it.origin.x }, { it.origin.y })).withIndex()) {
                names[placement.id] = if (sameSpot.size == 1) "$name ($place)" else "$name ($place, ${i + 1})"
            }
        }
    }
    return ComponentNames { names[it] ?: it }
}

/** One wiring error in plain words, with what the board should mark for it. */
data class WiringProblem(
    val text: String,
    /** Block ids involved, in the order the message names them. */
    val blocks: List<String>,
    /** Wires to draw in the invalid colour. */
    val wires: Set<Wire>,
)

private fun bits(n: Int) = if (n == 1) "1 bit" else "$n bits"

private fun PortRef.label(names: ComponentNames) = "${names.name(component)}.$port"

fun wiringProblem(error: CircuitError, wires: List<Wire>, names: ComponentNames): WiringProblem = when (error) {
    is CircuitError.CombinationalLoop -> {
        val blocks = error.path.map { it.component }.distinct()
        val loop = error.path.indices.flatMap { i ->
            val next = error.path[(i + 1) % error.path.size].component
            wires.filter { it.from == error.path[i] && it.to.component == next }
        }.toSet()
        val route = (blocks + blocks.first()).joinToString(" → ") { names.name(it) }
        WiringProblem("These blocks feed each other with no register in between: $route. Remove a wire in the loop or add a register.", blocks, loop)
    }
    is CircuitError.WidthMismatch -> WiringProblem(
        "${error.wire.from.label(names)} is ${bits(error.fromWidth)} wide but ${error.wire.to.label(names)} takes ${bits(error.toWidth)}. " +
            "Remove this wire or connect it to an input that is ${bits(error.fromWidth)} wide.",
        listOf(error.wire.from.component, error.wire.to.component).distinct(),
        setOf(error.wire),
    )
    is CircuitError.MultipleDrivers -> WiringProblem(
        "${error.input.label(names)} is driven by more than one output: ${error.drivers.joinToString(", ") { it.label(names) }}. Remove all but one of these wires.",
        (listOf(error.input.component) + error.drivers.map { it.component }).distinct(),
        wires.filter { it.to == error.input }.toSet(),
    )
    is CircuitError.UnknownPort -> WiringProblem(
        "${error.ref.label(names)} is not a port on this board. Remove this wire.",
        listOf(error.wire.from.component, error.wire.to.component).distinct(),
        setOf(error.wire),
    )
}

fun wiringProblems(errors: List<CircuitError>, wires: List<Wire>, names: ComponentNames): List<WiringProblem> =
    errors.map { wiringProblem(it, wires, names) }
