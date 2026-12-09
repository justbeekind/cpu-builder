package edu.uconn.cpubuilder

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import edu.uconn.cpubuilder.game.level.Level
import edu.uconn.cpubuilder.state.AppEvent
import edu.uconn.cpubuilder.state.AppStateHolder
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.DEFAULT_TICK
import edu.uconn.cpubuilder.state.RunStateHolder
import edu.uconn.cpubuilder.state.Screen
import edu.uconn.cpubuilder.state.SessionEvent
import edu.uconn.cpubuilder.state.SessionHolder
import edu.uconn.cpubuilder.ui.KeyRouter
import edu.uconn.cpubuilder.ui.LevelMode
import edu.uconn.cpubuilder.ui.Workbench
import edu.uconn.cpubuilder.ui.WorkbenchUi
import edu.uconn.cpubuilder.ui.Workspace
import edu.uconn.cpubuilder.ui.handleShortcut
import edu.uconn.cpubuilder.ui.levels.LevelSelect
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The whole game. The sandbox uses [holder], [ui] and [run] when given. Level screens build their own holders;
 * [onWorkspace] receives each workbench as it opens. [scope], [io] and [tick] let tests run without real threads or time.
 */
@Composable
fun App(
    holder: BoardStateHolder? = null,
    ui: WorkbenchUi? = null,
    run: RunStateHolder? = null,
    start: Screen = Screen.LevelSelect,
    app: AppStateHolder = remember { AppStateHolder(start = start) },
    keys: KeyRouter = remember { KeyRouter() },
    scope: CoroutineScope? = null,
    io: CoroutineDispatcher = Dispatchers.IO,
    tick: suspend (Long) -> Unit = DEFAULT_TICK,
    onWorkspace: (Workspace) -> Unit = {},
) {
    val state by app.state.collectAsState()
    MaterialTheme(colorScheme = darkColorScheme()) {
        Surface {
            when (val screen = state.screen) {
                Screen.LevelSelect -> LevelSelect(
                    state,
                    onOpen = { app.send(AppEvent.OpenLevel(it)) },
                    onSandbox = { app.send(AppEvent.OpenSandbox) },
                )
                Screen.Sandbox -> SandboxScreen(holder, ui, run, scope, tick, keys, onWorkspace) { app.send(AppEvent.BackToLevels) }
                is Screen.Playing -> key(screen.levelId) {
                    LevelScreen(state.levels.first { it.id == screen.levelId }, app, scope, io, tick, keys, onWorkspace)
                }
            }
        }
    }
}

@Composable
private fun SandboxScreen(
    holder: BoardStateHolder?,
    ui: WorkbenchUi?,
    run: RunStateHolder?,
    scope: CoroutineScope?,
    tick: suspend (Long) -> Unit,
    keys: KeyRouter,
    onWorkspace: (Workspace) -> Unit,
    onBack: () -> Unit,
) {
    val composeScope = rememberCoroutineScope()
    val workspace = remember {
        val board = holder ?: BoardStateHolder()
        Workspace(board, run ?: RunStateHolder(board.state, scope ?: composeScope, tick = tick), ui ?: WorkbenchUi(), null)
    }
    SideEffect {
        onWorkspace(workspace)
        keys.handler = { handleShortcut(it, workspace.board, workspace.ui) }
    }
    Workbench(workspace.board, workspace.run, workspace.ui, onBack = onBack)
}

@Composable
private fun LevelScreen(
    level: Level,
    app: AppStateHolder,
    scope: CoroutineScope?,
    io: CoroutineDispatcher,
    tick: suspend (Long) -> Unit,
    keys: KeyRouter,
    onWorkspace: (Workspace) -> Unit,
) {
    val composeScope = rememberCoroutineScope()
    val levelScope = scope ?: composeScope
    val workspace = remember {
        val board = BoardStateHolder()
        val run = RunStateHolder(board.state, levelScope, initialSource = "", tick = tick)
        Workspace(board, run, WorkbenchUi(), SessionHolder(level, board, run, app.store, levelScope, io))
    }
    val session = checkNotNull(workspace.session)
    SideEffect {
        onWorkspace(workspace)
        keys.handler = { handleShortcut(it, workspace.board, workspace.ui) }
    }

    fun leaveThen(next: () -> Unit) {
        levelScope.launch {
            session.send(SessionEvent.Leave)
            session.awaitSaved()
            next()
        }
    }

    fun nextLevelId() = app.state.value.levels.getOrNull(app.state.value.levels.indexOfFirst { it.id == level.id } + 1)?.id

    val mode = LevelMode(
        session,
        onLeave = { leaveThen { app.send(AppEvent.BackToLevels) } },
        onNext = {
            leaveThen {
                app.send(AppEvent.BackToLevels)
                nextLevelId()?.let { app.send(AppEvent.OpenLevel(it)) }
            }
        },
    )
    Workbench(workspace.board, workspace.run, workspace.ui, level = mode)
}
