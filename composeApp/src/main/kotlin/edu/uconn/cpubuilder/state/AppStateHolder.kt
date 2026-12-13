package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.game.level.BundledLevels
import edu.uconn.cpubuilder.game.level.Level
import edu.uconn.cpubuilder.game.level.LevelLoader
import edu.uconn.cpubuilder.game.progress.SaveFile
import edu.uconn.cpubuilder.game.progress.SaveStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

sealed interface Screen {
    data object LevelSelect : Screen
    data class Playing(val levelId: String) : Screen
    data object Sandbox : Screen
}

data class AppState(
    val screen: Screen,
    val levels: List<Level>,
    val save: SaveFile,
    val problems: List<String> = emptyList(),
    val allUnlocked: Boolean = false,
) {
    /** A level is open when [allUnlocked] is on, or it is the first, or the one before it is completed. */
    fun isUnlocked(index: Int) = allUnlocked || index == 0 || save.levels[levels[index - 1].id]?.completed == true
}

/** Whether the JVM property `cpubuilder.unlockAll` is `true` or the environment variable `CPUBUILDER_UNLOCK_ALL` is `1` or `true`, ignoring case and spaces. */
fun unlockAllRequested(property: String?, environment: String?): Boolean {
    val value = environment?.trim()
    return property?.trim().equals("true", ignoreCase = true) || value == "1" || value.equals("true", ignoreCase = true)
}

sealed interface AppEvent {
    data class OpenLevel(val id: String) : AppEvent
    data object OpenSandbox : AppEvent

    /** Returns to level select and reloads the save file so the cards show new progress. */
    data object BackToLevels : AppEvent

    /** Opens every level, or goes back to the progress rule. Lasts for the session; the save file is untouched. */
    data object ToggleUnlockAll : AppEvent
}

class AppStateHolder(
    levels: List<Level>,
    val store: SaveStore = SaveStore(),
    start: Screen = Screen.LevelSelect,
    problems: List<String> = emptyList(),
    allUnlocked: Boolean = false,
) {
    constructor(
        store: SaveStore = SaveStore(),
        start: Screen = Screen.LevelSelect,
        bundled: BundledLevels = LevelLoader.loadBundled(),
        allUnlocked: Boolean = false,
    ) : this(bundled.levels, store, start, bundled.problems, allUnlocked)

    private val mutableState = MutableStateFlow(AppState(start, levels, store.load(), problems, allUnlocked))
    val state: StateFlow<AppState> = mutableState

    fun send(event: AppEvent) {
        val current = mutableState.value
        when (event) {
            is AppEvent.OpenLevel -> {
                val index = current.levels.indexOfFirst { it.id == event.id }
                if (index < 0 || !current.isUnlocked(index)) return
                mutableState.value = current.copy(screen = Screen.Playing(event.id))
            }
            AppEvent.OpenSandbox -> mutableState.value = current.copy(screen = Screen.Sandbox)
            AppEvent.BackToLevels -> mutableState.value = current.copy(screen = Screen.LevelSelect, save = store.load())
            AppEvent.ToggleUnlockAll -> mutableState.value = current.copy(allUnlocked = !current.allUnlocked)
        }
    }
}
