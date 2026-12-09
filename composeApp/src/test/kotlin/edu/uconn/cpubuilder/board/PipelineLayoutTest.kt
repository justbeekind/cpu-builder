package edu.uconn.cpubuilder.board

import edu.uconn.cpubuilder.core.components.Pipelined
import edu.uconn.cpubuilder.core.components.forwardingDatapath
import edu.uconn.cpubuilder.core.components.pipelinedDatapath
import kotlin.math.sign
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PipelineLayoutTest {
    private val layouts = mapOf(
        "pipelined" to (pipelinedDatapathLayout() to pipelinedDatapath()),
        "forwarding" to (forwardingDatapathLayout() to forwardingDatapath()),
    )

    @Test
    fun everyBlockAndWireOfTheCircuitIsPlaced() {
        for ((name, pair) in layouts) {
            val (layout, circuit) = pair
            assertEquals(circuit.components.keys, layout.placements.map { it.id }.toSet(), name)
            assertEquals(circuit.wires, layout.wires, name)
        }
        assertEquals(19, layouts.getValue("pipelined").first.placements.size)
        assertEquals(26, layouts.getValue("forwarding").first.placements.size)
    }

    @Test
    fun layoutsValidate() {
        for ((name, pair) in layouts) assertTrue(validate(pair.first), name)
    }

    @Test
    fun noWirePassesThroughABlockExceptAtItsOwnPorts() {
        for ((name, pair) in layouts) {
            val layout = pair.first
            val obstacles = obstacles(layout.placements)
            for ((wire, path) in wirePaths(layout.placements.associateBy { it.id }, layout.wires)) {
                val ends = setOf(path.first(), path.last())
                for ((a, b) in path.zipWithNext()) {
                    val dx = (b.x - a.x).sign
                    val dy = (b.y - a.y).sign
                    var p = a
                    while (true) {
                        assertTrue(p in ends || obstacles.none { it.contains(p) }, "$name: $wire passes through a block at $p")
                        if (p == b) break
                        p = Cell(p.x + dx, p.y + dy)
                    }
                }
            }
        }
    }

    @Test
    fun blocksKeepTwoCellsApart() {
        for ((name, pair) in layouts) {
            val boxes = obstacles(pair.first.placements)
            for ((i, a) in boxes.withIndex()) {
                for (b in boxes.drop(i + 1)) {
                    val apart = a.right + BLOCK_GAP <= b.left || b.right + BLOCK_GAP <= a.left ||
                        a.bottom + BLOCK_GAP <= b.top || b.bottom + BLOCK_GAP <= a.top
                    assertTrue(apart, "$name: $a overlaps $b")
                }
            }
        }
    }

    @Test
    fun theFourRegistersDivideTheStagesInOrderWithWireLanesBetweenColumns() {
        for ((name, pair) in layouts) {
            val placements = pair.first.placements.associateBy { it.id }
            val bars = listOf(Pipelined.IF_ID, Pipelined.ID_EX, Pipelined.EX_MEM, Pipelined.MEM_WB).map { placements.getValue(it) }
            assertEquals(bars.sortedBy { it.origin.x }, bars, name)
            val columns = placements.values.filter { it.id !in bars.map { bar -> bar.id } }
            for ((left, right) in bars.zipWithNext()) {
                val barRows = left.origin.y..(left.origin.y + Shapes.of(left.component).height)
                val between = columns.filter {
                    it.origin.x > left.origin.x && it.origin.x < right.origin.x &&
                        it.origin.y <= barRows.last && it.origin.y + Shapes.of(it.component).height >= barRows.first
                }
                assertTrue(between.isNotEmpty(), "$name: nothing between ${left.id} and ${right.id}")
                assertTrue(between.all { it.origin.x - (left.origin.x + 3) >= 4 }, "$name: no lane after ${left.id}")
                assertTrue(between.all { right.origin.x - (it.origin.x + Shapes.of(it.component).width) >= 4 }, "$name: no lane before ${right.id}")
            }
        }
    }
}
