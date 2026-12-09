package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.game.bench.Score
import edu.uconn.cpubuilder.game.level.BundledLevels
import edu.uconn.cpubuilder.game.level.LevelLoader
import edu.uconn.cpubuilder.game.progress.LevelProgress
import edu.uconn.cpubuilder.game.progress.SaveFile
import edu.uconn.cpubuilder.game.progress.SaveStore
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppStateHolderTest {
    private val store = SaveStore(Files.createTempDirectory("cpu-builder-app").resolve("save.json"))
    private val levels = LevelLoader.loadAll()
    private val app = AppStateHolder(levels, store)
    private val state get() = app.state.value
    private val first = levels[0].id
    private val second = levels[1].id

    @Test
    fun `opens on level select with only the first level unlocked`() {
        assertEquals(Screen.LevelSelect, state.screen)
        assertTrue(state.isUnlocked(0))
        assertFalse(state.isUnlocked(1))
    }

    @Test
    fun `a locked or unknown level does not open`() {
        app.send(AppEvent.OpenLevel(second))
        assertEquals(Screen.LevelSelect, state.screen)
        app.send(AppEvent.OpenLevel("nope"))
        assertEquals(Screen.LevelSelect, state.screen)
        app.send(AppEvent.OpenLevel(first))
        assertEquals(Screen.Playing(first), state.screen)
    }

    @Test
    fun `back to levels picks up new progress`() {
        app.send(AppEvent.OpenLevel(first))
        store.save(SaveFile(mapOf(first to LevelProgress(completed = true, best = Score(4, 1.0, 4)))))
        assertFalse(state.isUnlocked(1))
        app.send(AppEvent.BackToLevels)
        assertEquals(Screen.LevelSelect, state.screen)
        assertTrue(state.isUnlocked(1))
        assertEquals(Score(4, 1.0, 4), state.save.levels.getValue(first).best)
        app.send(AppEvent.OpenLevel(second))
        assertEquals(Screen.Playing(second), state.screen)
    }

    @Test
    fun `the sandbox opens whatever the progress`() {
        app.send(AppEvent.OpenSandbox)
        assertEquals(Screen.Sandbox, state.screen)
    }

    @Test
    fun `problems from the level loader reach the state and the good levels still open`() {
        val problems = listOf("levels/x.json: The era must be from 1 to 6.")
        val holder = AppStateHolder(store = store, bundled = BundledLevels(levels.take(2), problems))
        assertEquals(problems, holder.state.value.problems)
        assertEquals(2, holder.state.value.levels.size)
        assertEquals(emptyList(), app.state.value.problems)
        val none = AppStateHolder(store = store, bundled = BundledLevels(emptyList(), listOf("levels/index.json is missing.")))
        assertEquals(emptyList(), none.state.value.levels)
    }
}
