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

    private fun pointsOf(path: List<Cell>) = path.zipWithNext().flatMap { (a, b) ->
        val dx = (b.x - a.x).sign
        val dy = (b.y - a.y).sign
        generateSequence(a) { if (it == b) null else Cell(it.x + dx, it.y + dy) }.toList()
    }

    private fun assertAvoids(path: List<Cell>, obstacles: List<Obstacle>) {
        val ends = setOf(path.first(), path.last())
        for (p in pointsOf(path)) {
            if (p in ends) continue
            assertTrue(obstacles.none { it.contains(p) }, "$p inside an obstacle on $path")
        }
    }

    @Test
    fun blockBetweenPortsIsAvoided() {
        val wall = Obstacle(4, -3, 6, 3)
        val from = Cell(0, 0)
        val to = Cell(10, 0)
        val path = route(from, Side.RIGHT, to, Side.LEFT, listOf(wall))
        assertWellFormed(path, from, Side.RIGHT, to, Side.LEFT)
        assertAvoids(path, listOf(wall))
    }

    @Test
    fun searchedPathsCountBendsNotJustLength() {
        val wall = Obstacle(4, -3, 6, 3)
        val path = route(Cell(0, 0), Side.RIGHT, Cell(10, 0), Side.LEFT, listOf(wall))
        assertEquals(6, path.size)
    }

    @Test
    fun pathWrapsAroundOwnBlock() {
        val own = Obstacle(10, 0, 14, 6)
        val other = Obstacle(2, 0, 6, 6)
        val from = Cell(14, 3)
        val to = Cell(2, 3)
        val path = route(from, Side.RIGHT, to, Side.LEFT, listOf(own, other))
        assertWellFormed(path, from, Side.RIGHT, to, Side.LEFT)
        assertAvoids(path, listOf(own, other))
    }

    @Test
    fun noObstaclesGivesTheSameRoute() {
        val plain = route(Cell(0, 0), Side.RIGHT, Cell(10, 6), Side.LEFT)
        assertEquals(plain, route(Cell(0, 0), Side.RIGHT, Cell(10, 6), Side.LEFT, emptyList()))
        assertEquals(listOf(Cell(0, 0), Cell(5, 0), Cell(5, 6), Cell(10, 6)), plain)
    }

    @Test
    fun enclosedPortFallsBackToTheUnobstructedRoute() {
        val ring = listOf(Obstacle(-2, -2, 3, -2), Obstacle(-2, 2, 3, 2), Obstacle(3, -2, 3, 2), Obstacle(-2, -2, -2, 2))
        val from = Cell(0, 0)
        val to = Cell(10, 0)
        assertEquals(route(from, Side.RIGHT, to, Side.LEFT), route(from, Side.RIGHT, to, Side.LEFT, ring))
    }

    @Test
    fun randomLayoutsNeverEnterObstacles() {
        val random = Random(12)
        val sides = Side.entries
        var checked = 0
        repeat(400) {
            val obstacles = List(random.nextInt(1, 6)) {
                val left = random.nextInt(-12, 12)
                val top = random.nextInt(-12, 12)
                Obstacle(left, top, left + random.nextInt(1, 7), top + random.nextInt(1, 7))
            }
            val from = Cell(random.nextInt(-15, 16), random.nextInt(-15, 16))
            val to = Cell(random.nextInt(-15, 16), random.nextInt(-15, 16))
            val fromSide = sides.random(random)
            val toSide = sides.random(random)
            val fromStub = Cell(from.x + dir(fromSide).x, from.y + dir(fromSide).y)
            val toStub = Cell(to.x + dir(toSide).x, to.y + dir(toSide).y)
            val free = listOf(from, to, fromStub, toStub).none { p -> obstacles.any { it.contains(p) } }
            if (!free || from == to) return@repeat
            val path = route(from, fromSide, to, toSide, obstacles)
            assertWellFormed(path, from, fromSide, to, toSide)
            assertAvoids(path, obstacles)
            checked++
        }
        assertTrue(checked > 100, "only $checked layouts had free stubs")
    }
}
