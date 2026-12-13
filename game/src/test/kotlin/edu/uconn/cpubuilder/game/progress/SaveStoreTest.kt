package edu.uconn.cpubuilder.game.progress

import edu.uconn.cpubuilder.game.bench.Score
import edu.uconn.cpubuilder.game.level.PlacedPart
import edu.uconn.cpubuilder.game.level.WireSpec
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SaveStoreTest {
    private val directory: Path = Files.createTempDirectory("cpu-builder-save")
    private val file = directory.resolve("nested").resolve("save.json")

    @Test
    fun `a missing file loads as an empty save`() {
        assertEquals(SaveFile(), SaveStore(file).load())
    }

    @Test
    fun `save then load returns the same data and creates folders`() {
        val saved = SaveFile(
            mapOf(
                "1-1-fetch" to LevelProgress(
                    completed = true,
                    best = Score(4, 1.0, 4),
                    board = SavedBoard(listOf(PlacedPart("adder", "Adder", 3, 4)), listOf(WireSpec("pc.Out", "adder.A"))),
                ),
                "3-4-sum-array" to LevelProgress(program = "addi a0, a0, 1", table = listOf("0110011")),
            ),
        )
        val store = SaveStore(file)
        store.save(saved)
        assertEquals(saved, store.load())
        assertFalse(Files.exists(file.resolveSibling("save.json.tmp")))
    }

    @Test
    fun `a corrupt file loads as empty and is renamed to bad`() {
        Files.createDirectories(file.parent)
        Files.writeString(file, "{ this is not json")
        assertEquals(SaveFile(), SaveStore(file).load())
        assertFalse(Files.exists(file))
        assertEquals("{ this is not json", Files.readString(file.resolveSibling("save.json.bad")))
    }

    @Test
    fun `a file with the wrong shape counts as corrupt`() {
        Files.createDirectories(file.parent)
        Files.writeString(file, """{"levels": 5}""")
        assertEquals(SaveFile(), SaveStore(file).load())
        assertTrue(Files.exists(file.resolveSibling("save.json.bad")))
    }

    @Test
    fun `an unreadable path loads as empty`() {
        Files.createDirectories(file)
        assertEquals(SaveFile(), SaveStore(file).load())
    }

    @Test
    fun `the default path is under the home folder`() {
        assertEquals(Path.of(System.getProperty("user.home"), ".cpu-builder", "save.json"), SaveStore.defaultPath())
    }

    @Test
    fun `record marks completion and keeps the better score`() {
        val first = SaveFile().record("a", Score(10, 1.0, 5))
        assertTrue(first.levels.getValue("a").completed)
        assertEquals(Score(10, 1.0, 5), first.levels.getValue("a").best)

        val fewerCycles = first.record("a", Score(8, 1.0, 9))
        assertEquals(Score(8, 1.0, 9), fewerCycles.levels.getValue("a").best)
        val worse = fewerCycles.record("a", Score(12, 1.0, 2))
        assertEquals(Score(8, 1.0, 9), worse.levels.getValue("a").best)
        val sameCyclesFewerParts = worse.record("a", Score(8, 1.0, 7))
        assertEquals(Score(8, 1.0, 7), sameCyclesFewerParts.levels.getValue("a").best)
        assertEquals(Score(8, 1.0, 7), sameCyclesFewerParts.record("a", Score(8, 1.0, 7)).levels.getValue("a").best)
    }

    @Test
    fun `record keeps the saved board and program`() {
        val saved = SaveFile(mapOf("a" to LevelProgress(program = "nop")))
        assertEquals("nop", saved.record("a", Score(1, 1.0, 1)).levels.getValue("a").program)
        assertEquals(setOf("a", "b"), saved.record("b", Score(1, 1.0, 1)).levels.keys)
    }

    @Test
    fun `complete marks a level done without a score and keeps its other progress`() {
        val saved = SaveFile(mapOf("a" to LevelProgress(table = listOf("0110011:X"), best = Score(1, 1.0, 1))))
        val done = saved.complete("a")
        assertTrue(done.levels.getValue("a").completed)
        assertEquals(saved.levels.getValue("a").copy(completed = true), done.levels.getValue("a"))
        val fresh = SaveFile().complete("b")
        assertEquals(LevelProgress(completed = true), fresh.levels.getValue("b"))
        assertEquals(null, fresh.levels.getValue("b").best)
    }

    @Test
    fun `a save that cannot be written returns false and keeps the old file`() {
        val store = SaveStore(file)
        val old = SaveFile(mapOf("1-1-fetch" to LevelProgress(completed = true)))
        assertTrue(store.save(old))
        Files.createDirectory(file.resolveSibling("save.json.tmp"))
        assertFalse(store.save(SaveFile()))
        assertEquals(old, store.load())
    }

    @Test
    fun `a save whose parent cannot be created returns false`() {
        val notADirectory = Files.createFile(directory.resolve("plain-file"))
        assertFalse(SaveStore(notADirectory.resolve("save.json")).save(SaveFile()))
        assertTrue(Files.isRegularFile(notADirectory))
    }

    @Test
    fun `deleteAll removes the folder with everything in it`() {
        val folder = Files.createDirectory(directory.resolve("cpu-builder"))
        Files.writeString(folder.resolve("save.json"), "{}")
        Files.writeString(folder.resolve("save.json.bad"), "junk")
        Files.writeString(Files.createDirectory(folder.resolve("sub")).resolve("x"), "x")
        assertTrue(SaveStore.deleteAll(folder))
        assertFalse(Files.exists(folder))
    }

    @Test
    fun `deleteAll on a missing folder succeeds`() {
        assertTrue(SaveStore.deleteAll(directory.resolve("nothing-here")))
    }
}
