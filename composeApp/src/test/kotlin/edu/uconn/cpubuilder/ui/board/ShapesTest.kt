package edu.uconn.cpubuilder.ui.board

import edu.uconn.cpubuilder.core.circuit.Combinational
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.circuit.Signals
import edu.uconn.cpubuilder.core.components.Catalog
import edu.uconn.cpubuilder.core.components.Constant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private class FakeBlock : Combinational() {
    override val type = "Fake"
    override val inputs = listOf(Port("a", 8), Port("b", 8), Port("c", 8))
    override val outputs = listOf(Port("x", 8))
    override fun evaluate(output: String, inputs: Signals): Int? = null
}

class ShapesTest {
    @Test
    fun everyPartAnchorsExactlyItsPorts() {
        for (part in Catalog.parts) {
            val component = part.create()
            val shape = Shapes.of(component)
            val ports = (component.inputs + component.outputs).map { it.name }
            assertEquals(ports.sorted(), shape.anchors.map { it.port }.sorted(), part.type)
        }
    }

    @Test
    fun anchorsLieOnTheirEdgeAndNeverShareAPoint() {
        for (part in Catalog.parts) {
            val shape = Shapes.of(part.create())
            for (a in shape.anchors) {
                when (a.side) {
                    Side.LEFT -> assertEquals(0, a.dx, "${part.type} ${a.port}")
                    Side.RIGHT -> assertEquals(shape.width, a.dx, "${part.type} ${a.port}")
                    Side.TOP -> assertEquals(0, a.dy, "${part.type} ${a.port}")
                    Side.BOTTOM -> assertEquals(shape.height, a.dy, "${part.type} ${a.port}")
                }
                assertTrue(a.dx in 0..shape.width && a.dy in 0..shape.height)
            }
            assertEquals(shape.anchors.size, shape.anchors.map { it.dx to it.dy }.toSet().size, part.type)
        }
    }

    @Test
    fun tableSizes() {
        fun size(type: String) = Shapes.of(Catalog.create(type)!!).let { it.width to it.height }
        assertEquals(8 to 10, size("RegisterFile"))
        assertEquals(6 to 9, size("Alu"))
        assertEquals(2 to 6, size("Mux"))
        assertEquals(5 to 14, size("MainControl"))
    }

    @Test
    fun constantLabelIsItsValue() {
        assertEquals("4", Shapes.of(Constant(4)).label)
        assertEquals("12", Shapes.of(Constant(12)).label)
    }

    @Test
    fun fallbackAnchorsEveryPort() {
        val shape = Shapes.of(FakeBlock())
        assertEquals(Outline.RECT, shape.outline)
        assertEquals(8, shape.width)
        assertEquals(6, shape.height)
        assertEquals("Fake", shape.label)
        assertEquals(PortAnchor("a", 0, 1, Side.LEFT), shape.anchor("a"))
        assertEquals(PortAnchor("c", 0, 5, Side.LEFT), shape.anchor("c"))
        assertEquals(PortAnchor("x", 8, 1, Side.RIGHT), shape.anchor("x"))
    }
}
