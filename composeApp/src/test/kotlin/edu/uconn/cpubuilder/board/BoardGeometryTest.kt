package edu.uconn.cpubuilder.board

import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.core.components.Alu
import edu.uconn.cpubuilder.core.components.Mux
import edu.uconn.cpubuilder.core.components.RegisterFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BoardGeometryTest {
    private val placements = listOf(
        Placement("registerFile1", RegisterFile(), Cell(10, 20)),
        Placement("alu1", Alu(), Cell(30, 20)),
    )
    private val byId = placements.associateBy { it.id }
    private val wire = Wire(PortRef("registerFile1", "Read data 1"), PortRef("alu1", "A"))
    private val registers = byId.getValue("registerFile1")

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
        val hit = portAt(placements, 18.2f, 22.1f)
        assertEquals(PortHit(PortRef("registerFile1", "Read data 1"), true), hit)
        assertEquals(PortHit(PortRef("alu1", "A"), false), portAt(placements, 30f, 22.3f))
        assertEquals(PortHit(PortRef("registerFile1", "Read register 2"), false), portAt(placements, 10.4f, 23.4f, radius = 1f))
        assertNull(portAt(placements, 18f, 23.5f))
        assertNull(portAt(placements, 0f, 0f))
    }

    @Test
    fun blockAtUsesBoundingBoxes() {
        assertEquals("registerFile1", blockAt(placements, 12f, 25f))
        assertEquals("alu1", blockAt(placements, 33f, 25f))
        assertNull(blockAt(placements, 25f, 25f))
        assertNull(blockAt(placements, 12f, 5f))
    }

    @Test
    fun blockAtPrefersLastPlaced() {
        val overlapping = placements + placements.last().copy(id = "alu2")
        assertEquals("alu2", blockAt(overlapping, 33f, 25f))
    }

    @Test
    fun wireAtOnAndOffPath() {
        val path = wirePath(byId, wire)
        assertEquals(Cell(18, 22), path.first())
        assertEquals(Cell(30, 22), path.last())
        val paths = wirePaths(byId, listOf(wire))
        assertEquals(wire, wireAt(paths, 24f, 22.2f))
        assertNull(wireAt(paths, 24f, 24f))
    }

    @Test
    fun footprintGap() {
        val mux = Mux()
        val small = listOf(Placement("mux1", mux, Cell(0, 0)))
        assertEquals(false, footprintFits(small, mux, Cell(3, 0)))
        assertEquals(true, footprintFits(small, mux, Cell(4, 0)))
        assertEquals(false, footprintFits(small, mux, Cell(0, 7)))
        assertEquals(true, footprintFits(small, mux, Cell(0, 8)))
        assertEquals(false, footprintFits(small, mux, Cell(-3, 0)))
        assertEquals(true, footprintFits(small, mux, Cell(-4, 0)))
        assertEquals(true, footprintFits(small, mux, Cell(0, 0), ignoreId = "mux1"))
    }
}
