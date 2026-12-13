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

    @Test
    fun `toggling unlock all opens the last level and toggling again locks it`() {
        val last = levels.last().id
        app.send(AppEvent.OpenLevel(last))
        assertEquals(Screen.LevelSelect, state.screen)
        app.send(AppEvent.ToggleUnlockAll)
        assertTrue(state.allUnlocked)
        app.send(AppEvent.OpenLevel(last))
        assertEquals(Screen.Playing(last), state.screen)
        app.send(AppEvent.BackToLevels)
        app.send(AppEvent.ToggleUnlockAll)
        assertFalse(state.allUnlocked)
        app.send(AppEvent.OpenLevel(last))
        assertEquals(Screen.LevelSelect, state.screen)
    }

    @Test
    fun `a holder created with all unlocked starts open and keeps it across back to levels`() {
        val open = AppStateHolder(levels, store, allUnlocked = true)
        assertTrue(open.state.value.levels.indices.all(open.state.value::isUnlocked))
        open.send(AppEvent.OpenLevel(levels.last().id))
        open.send(AppEvent.BackToLevels)
        assertTrue(open.state.value.allUnlocked)
        assertEquals(Screen.LevelSelect, open.state.value.screen)
        assertTrue(AppStateHolder(store = store, allUnlocked = true).state.value.allUnlocked)
    }

    @Test
    fun `toggling unlock all writes nothing to the save file`() {
        store.save(SaveFile(mapOf(first to LevelProgress(completed = true, best = Score(4, 1.0, 4)))))
        val before = store.load()
        val fresh = AppStateHolder(levels, store)
        fresh.send(AppEvent.ToggleUnlockAll)
        fresh.send(AppEvent.OpenLevel(levels.last().id))
        fresh.send(AppEvent.BackToLevels)
        fresh.send(AppEvent.ToggleUnlockAll)
        assertEquals(before, store.load())
        assertEquals(before, fresh.state.value.save)
    }

    @Test
    fun `unlock all is requested by the property or the environment`() {
        assertTrue(unlockAllRequested("true", null))
        assertTrue(unlockAllRequested(" TRUE ", null))
        assertTrue(unlockAllRequested(null, "1"))
        assertTrue(unlockAllRequested(null, "TRUE"))
        assertTrue(unlockAllRequested(null, " 1 "))
        assertFalse(unlockAllRequested(null, null))
        assertFalse(unlockAllRequested("false", "0"))
        assertFalse(unlockAllRequested("", ""))
        assertFalse(unlockAllRequested("1", null))
    }
}
