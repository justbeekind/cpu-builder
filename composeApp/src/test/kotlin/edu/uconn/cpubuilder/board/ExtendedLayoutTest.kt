package edu.uconn.cpubuilder.board

import kotlin.math.sign
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ExtendedLayoutTest {
    private val layout = extendedDatapathLayout()
    private val placements = layout.placements.associateBy { it.id }

    @Test
    fun everyBlockPlacedAndWired() {
        assertEquals(18, layout.placements.size)
        assertEquals(42, layout.wires.size)
    }

    @Test
    fun layoutValidates() {
        assertTrue(validate(layout))
    }

    @Test
    fun noWirePassesThroughABlockExceptAtItsOwnPorts() {
        val obstacles = obstacles(layout.placements)
        for ((wire, path) in wirePaths(placements, layout.wires)) {
            val ends = setOf(path.first(), path.last())
            for ((a, b) in path.zipWithNext()) {
                val dx = (b.x - a.x).sign
                val dy = (b.y - a.y).sign
                var p = a
                while (true) {
                    assertTrue(p in ends || obstacles.none { it.contains(p) }, "$wire passes through a block at $p")
                    if (p == b) break
                    p = Cell(p.x + dx, p.y + dy)
                }
            }
        }
    }

    @Test
    fun layoutFitsTheBoardAtZoomOne() {
        val boardCells = 1210 / 16 to 620 / 16
        val boxes = obstacles(layout.placements)
        assertTrue(boxes.maxOf { it.right } < boardCells.first)
        assertTrue(boxes.maxOf { it.bottom } < boardCells.second)
        assertTrue(boxes.minOf { it.left } >= 0 && boxes.minOf { it.top } >= 0)
    }

    @Test
    fun blocksKeepTwoCellsApart() {
        val boxes = obstacles(layout.placements)
        for ((i, a) in boxes.withIndex()) {
            for (b in boxes.drop(i + 1)) {
                val apart = a.right + BLOCK_GAP <= b.left || b.right + BLOCK_GAP <= a.left ||
                    a.bottom + BLOCK_GAP <= b.top || b.bottom + BLOCK_GAP <= a.top
                assertTrue(apart, "$a overlaps $b")
            }
        }
    }
}
