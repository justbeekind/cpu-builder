package edu.uconn.cpubuilder.ui.board

import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.state.BoardEvent
import edu.uconn.cpubuilder.state.BoardStateHolder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BoardGeometryTest {
    private val holder = BoardStateHolder().apply {
        send(BoardEvent.PlaceComponent("RegisterFile", Cell(10, 20)))
        send(BoardEvent.PlaceComponent("Alu", Cell(30, 20)))
        send(BoardEvent.ConnectPorts(PortRef("registerFile1", "Read data 1"), PortRef("alu1", "A")))
    }
    private val state get() = holder.state.value
    private val registers get() = state.placements.getValue("registerFile1")

    @Test
    fun portCellAndSide() {
        assertEquals(Cell(10, 21), portCell(registers, "Read register 1"))
        assertEquals(Cell(18, 22), portCell(registers, "Read data 1"))
        assertEquals(Cell(14, 20), portCell(registers, "RegWrite"))
        assertEquals(Side.LEFT, portSide(registers, "Write data"))
        assertEquals(Side.RIGHT, portSide(registers, "Read data 2"))
        assertEquals(Side.TOP, portSide(registers, "RegWrite"))
    }

    @Test
    fun portAtFindsNearestWithinRadius() {
        val hit = portAt(state, 18.2f, 22.1f)
        assertEquals(PortHit(PortRef("registerFile1", "Read data 1"), true), hit)
        assertEquals(PortHit(PortRef("alu1", "A"), false), portAt(state, 30f, 22.3f))
        assertEquals(PortHit(PortRef("registerFile1", "Read register 2"), false), portAt(state, 10.4f, 23.4f, radius = 1f))
        assertNull(portAt(state, 18f, 23.5f))
        assertNull(portAt(state, 0f, 0f))
    }

    @Test
    fun blockAtUsesBoundingBoxes() {
        assertEquals("registerFile1", blockAt(state, 12f, 25f))
        assertEquals("alu1", blockAt(state, 33f, 25f))
        assertNull(blockAt(state, 25f, 25f))
        assertNull(blockAt(state, 12f, 5f))
    }

    @Test
    fun blockAtPrefersLastPlaced() {
        val overlapping = BoardStateHolder(
            state.copy(placements = state.placements + ("alu2" to state.placements.getValue("alu1").copy(id = "alu2"))),
        )
        assertEquals("alu2", blockAt(overlapping.state.value, 33f, 25f))
    }

    @Test
    fun wireAtOnAndOffPath() {
        val wire = Wire(PortRef("registerFile1", "Read data 1"), PortRef("alu1", "A"))
        val path = wirePath(state, wire)
        assertEquals(Cell(18, 22), path.first())
        assertEquals(Cell(30, 22), path.last())
        assertEquals(wire, wireAt(state, 24f, 22.2f))
        assertNull(wireAt(state, 24f, 24f))
    }

    @Test
    fun footprintGap() {
        val mux = edu.uconn.cpubuilder.core.components.Mux()
        val small = BoardStateHolder().apply { send(BoardEvent.PlaceComponent("Mux", Cell(0, 0))) }.state.value
        assertEquals(false, footprintFits(small, mux, Cell(3, 0)))
        assertEquals(true, footprintFits(small, mux, Cell(4, 0)))
        assertEquals(false, footprintFits(small, mux, Cell(0, 7)))
        assertEquals(true, footprintFits(small, mux, Cell(0, 8)))
        assertEquals(false, footprintFits(small, mux, Cell(-3, 0)))
        assertEquals(true, footprintFits(small, mux, Cell(-4, 0)))
        assertEquals(true, footprintFits(small, mux, Cell(0, 0), ignoreId = "mux1"))
    }
}
