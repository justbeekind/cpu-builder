package edu.uconn.cpubuilder.ui.board

import kotlin.math.sign
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WireRouterTest {
    private fun dir(side: Side) = when (side) {
        Side.LEFT -> Cell(-1, 0)
        Side.RIGHT -> Cell(1, 0)
        Side.TOP -> Cell(0, -1)
        Side.BOTTOM -> Cell(0, 1)
    }

    private fun assertWellFormed(path: List<Cell>, from: Cell, fromSide: Side, to: Cell, toSide: Side) {
        val label = "$from $fromSide -> $to $toSide: $path"
        assertEquals(from, path.first(), label)
        assertEquals(to, path.last(), label)
        for ((a, b) in path.zipWithNext()) {
            assertTrue(a != b, label)
            assertTrue(a.x == b.x || a.y == b.y, label)
        }
        for ((a, b, c) in path.windowed(3)) {
            assertTrue((b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x) != 0, "collinear $label")
        }
        val out = dir(fromSide)
        assertEquals(out, Cell((path[1].x - path[0].x).sign, (path[1].y - path[0].y).sign), label)
        val into = dir(toSide)
        val last = path[path.size - 1]
        val before = path[path.size - 2]
        assertEquals(into, Cell((before.x - last.x).sign, (before.y - last.y).sign), label)
    }

    @Test
    fun straightAcrossSameRow() {
        val path = route(Cell(0, 5), Side.RIGHT, Cell(10, 5), Side.LEFT)
        assertEquals(listOf(Cell(0, 5), Cell(10, 5)), path)
        assertEquals(listOf(Cell(0, 5), Cell(1, 5)), route(Cell(0, 5), Side.RIGHT, Cell(1, 5), Side.LEFT))
    }

    @Test
    fun zShapeToLaterColumn() {
        val path = route(Cell(0, 0), Side.RIGHT, Cell(10, 6), Side.LEFT)
        assertEquals(listOf(Cell(0, 0), Cell(5, 0), Cell(5, 6), Cell(10, 6)), path)
    }

    @Test
    fun targetBehind() {
        val from = Cell(10, 0)
        val to = Cell(4, 8)
        val path = route(from, Side.RIGHT, to, Side.LEFT)
        assertWellFormed(path, from, Side.RIGHT, to, Side.LEFT)
        assertEquals(Cell(11, 0), path[1])
        assertEquals(Cell(11, 4), path[2])
        assertEquals(Cell(3, 4), path[3])
    }

    @Test
    fun targetBehindOnSameRowDetours() {
        val path = route(Cell(10, 0), Side.RIGHT, Cell(4, 0), Side.LEFT)
        assertWellFormed(path, Cell(10, 0), Side.RIGHT, Cell(4, 0), Side.LEFT)
    }

    @Test
    fun verticalPortsMirrorHorizontal() {
        val path = route(Cell(0, 0), Side.BOTTOM, Cell(6, 10), Side.TOP)
        assertEquals(listOf(Cell(0, 0), Cell(0, 5), Cell(6, 5), Cell(6, 10)), path)
    }

    @Test
    fun rightIntoTopMakesAnL() {
        val path = route(Cell(0, 0), Side.RIGHT, Cell(8, 6), Side.TOP)
        assertEquals(listOf(Cell(0, 0), Cell(8, 0), Cell(8, 6)), path)
    }

    @Test
    fun randomPathsAreWellFormed() {
        val random = Random(3666)
        val sides = Side.entries
        repeat(500) {
            val from = Cell(random.nextInt(-15, 16), random.nextInt(-15, 16))
            val to = Cell(random.nextInt(-15, 16), random.nextInt(-15, 16))
            if (from == to) return@repeat
            val fromSide = sides.random(random)
            val toSide = sides.random(random)
            assertWellFormed(route(from, fromSide, to, toSide), from, fromSide, to, toSide)
        }
    }
}
