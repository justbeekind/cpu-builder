package edu.uconn.cpubuilder.game.level

import kotlin.test.Test
import kotlin.test.assertEquals

class BundledLevelsTest {
    private val levels = LevelLoader.loadAll()

    @Test
    fun `the twenty levels load in play order`() {
        assertEquals(
            listOf(
                "1-1-fetch", "1-2-r-type", "1-3-load-store", "1-4-branch",
                "2-1-alu-control", "2-2-main-control",
                "3-1-encode", "3-2-decode", "3-3-branch-offsets", "3-4-sum-array", "3-5-function-call", "3-6-big-constant",
                "4-1-destination-register", "4-2-control-signals", "4-3-insert-nops",
                "5-1-forward-to-alu", "5-2-load-use-stall", "5-3-load-then-store", "5-4-reorder-code",
                "6-1-flush",
            ),
            levels.map { it.id },
        )
    }

    @Test
    fun `every level validates and has a unique id`() {
        for (level in levels) assertEquals(emptyList(), LevelLoader.validate(level), level.id)
        assertEquals(levels.size, levels.map { it.id }.toSet().size)
    }

    @Test
    fun `the era number is the file name prefix`() {
        for (level in levels) assertEquals(level.id.substringBefore('-').toInt(), level.era, level.id)
    }

    @Test
    fun `every level has a hint count of two or three and a lecture`() {
        for (level in levels) {
            assertEquals(true, level.hints.size in 2..3, level.id)
            assertEquals(true, level.lecture.isNotBlank(), level.id)
        }
    }
}
