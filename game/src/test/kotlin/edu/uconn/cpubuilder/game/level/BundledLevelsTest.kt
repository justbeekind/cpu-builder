package edu.uconn.cpubuilder.game.level

import edu.uconn.cpubuilder.core.components.Extended
import edu.uconn.cpubuilder.core.components.Forwarding
import edu.uconn.cpubuilder.core.components.Pipelined
import edu.uconn.cpubuilder.core.components.SingleCycle
import java.lang.reflect.Modifier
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

    @Test
    fun `loadBundled returns every bundled level with no problems`() {
        val bundled = LevelLoader.loadBundled()
        assertEquals(levels, bundled.levels)
        assertEquals(emptyList(), bundled.problems)
    }

    private fun files(index: String, vararg entries: Pair<String, String>): (String) -> String {
        val map = mapOf("/levels/index.json" to index) + entries.associate { "/levels/${it.first}" to it.second }
        return { path -> map[path] ?: throw LevelException("${path.removePrefix("/")} is missing.") }
    }

    private val good = levelJson.encodeToString(Level.serializer(), wireLevel())

    @Test
    fun `a broken level file is reported and the others still load`() {
        val bundled = LevelLoader.loadBundled(
            files(
                """["ok.json", "broken.json", "invalid.json", "gone.json", "again.json"]""",
                "ok.json" to good,
                "broken.json" to "{ not json",
                "invalid.json" to good.replace("\"era\": 1", "\"era\": 9").replace("x-1", "x-2"),
                "again.json" to good,
            ),
        )
        assertEquals(listOf("x-1"), bundled.levels.map { it.id })
        assertEquals(4, bundled.problems.size)
        assertEquals(true, bundled.problems[0].startsWith("levels/broken.json: The level file is malformed"))
        assertEquals("levels/invalid.json: The era must be from 1 to 6.", bundled.problems[1])
        assertEquals("levels/gone.json is missing.", bundled.problems[2])
        assertEquals(true, bundled.problems[3].startsWith("levels/again.json: another level file already uses the id `x-1`"))
    }

    @Test
    fun `a missing or malformed index is one problem and no levels`() {
        val missing = LevelLoader.loadBundled { throw LevelException("levels/index.json is missing.") }
        assertEquals(BundledLevels(emptyList(), listOf("levels/index.json is missing.")), missing)
        val malformed = LevelLoader.loadBundled(files("{ nope"))
        assertEquals(emptyList(), malformed.levels)
        assertEquals(1, malformed.problems.size)
        assertEquals(true, malformed.problems.single().startsWith("levels/index.json is malformed"))
    }

    @Test
    fun `a program level whose own solution misses its own cycle budget is a problem with the level id`() {
        val sum = levels.first { it.id == "3-4-sum-array" }
        val wrong = sum.copy(program = sum.program!!.copy(maxCycles = 1))
        val bundled = LevelLoader.loadBundled(
            files("[\"sum.json\"]", "sum.json" to levelJson.encodeToString(Level.serializer(), wrong)),
        )
        assertEquals(emptyList(), bundled.levels)
        assertEquals(true, bundled.problems.single().startsWith("levels/sum.json: the level's own solution does not pass its tests"))
    }

    private fun constantIds(holder: Any): List<String> =
        holder.javaClass.declaredFields.filter { Modifier.isStatic(it.modifiers) && it.type == String::class.java }
            .map { it.also { field -> field.isAccessible = true }.get(null) as String }

    private val ordinaryWords = setOf("control", "registers", "four")

    @Test
    fun `level text names blocks the way the board shows them, never by internal id`() {
        val internalIds = listOf(SingleCycle, Extended, Pipelined, Forwarding).flatMap(::constantIds)
        assertEquals(true, "pcWriteOr" in internalIds && "pc" in internalIds && "targetMux" in internalIds)
        for (level in levels) {
            val ids = (internalIds + level.preplaced.map { it.id }) - ordinaryWords
            for (text in listOf(level.brief) + level.hints) {
                val leaked = ids.filter { Regex("(?<![\\w.])${Regex.escape(it)}(?![\\w])").containsMatchIn(text) }
                assertEquals(emptyList(), leaked, "${level.id}: $text")
            }
        }
    }
}
