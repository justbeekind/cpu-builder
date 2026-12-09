package edu.uconn.cpubuilder.state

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

data class AppState(val screen: Screen, val levels: List<Level>, val save: SaveFile) {
    /** A level is open when it is the first, or the one before it is completed. */
    fun isUnlocked(index: Int) = index == 0 || save.levels[levels[index - 1].id]?.completed == true
}

sealed interface AppEvent {
    data class OpenLevel(val id: String) : AppEvent
    data object OpenSandbox : AppEvent

    /** Returns to level select and reloads the save file so the cards show new progress. */
    data object BackToLevels : AppEvent
}

class AppStateHolder(
    levels: List<Level> = LevelLoader.loadAll(),
    val store: SaveStore = SaveStore(),
    start: Screen = Screen.LevelSelect,
) {
    private val mutableState = MutableStateFlow(AppState(start, levels, store.load()))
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
        }
    }
}
