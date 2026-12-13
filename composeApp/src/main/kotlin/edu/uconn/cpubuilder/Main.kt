package edu.uconn.cpubuilder

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import edu.uconn.cpubuilder.game.progress.SaveStore
import edu.uconn.cpubuilder.state.AppEvent
import edu.uconn.cpubuilder.state.AppStateHolder
import edu.uconn.cpubuilder.state.unlockAllRequested
import edu.uconn.cpubuilder.ui.CurrentWorkspace
import edu.uconn.cpubuilder.ui.frame.ResizeHandles
import edu.uconn.cpubuilder.ui.frame.WindowChrome
import edu.uconn.cpubuilder.ui.frame.useCustomFrame
import edu.uconn.cpubuilder.ui.handleLevelSelectShortcut
import edu.uconn.cpubuilder.ui.handlePreviewShortcut
import edu.uconn.cpubuilder.ui.handleShortcut
import edu.uconn.cpubuilder.ui.handleScaleShortcut
import edu.uconn.cpubuilder.ui.saveAndWait
import edu.uconn.cpubuilder.ui.scale.PrefsScalePreference
import edu.uconn.cpubuilder.ui.scale.ScaledContent
import edu.uconn.cpubuilder.ui.scale.UiScaleState
import edu.uconn.cpubuilder.ui.scale.allowedScales
import edu.uconn.cpubuilder.ui.scale.minimumWindowSize
import edu.uconn.cpubuilder.ui.scale.grownWindowSize
import edu.uconn.cpubuilder.ui.theme.MotionState
import edu.uconn.cpubuilder.ui.theme.PrefsMotionPreference
import edu.uconn.cpubuilder.ui.theme.ProvidesMotion
import java.awt.Dimension
import java.awt.GraphicsEnvironment
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.launch
import kotlin.system.exitProcess

/** The custom frame is on unless the JVM property `cpubuilder.frame` or the environment variable `CPUBUILDER_FRAME` is `native`; the environment variable is the one that reaches the app through `./gradlew :composeApp:run`. */
private val customFrame = useCustomFrame(System.getProperty("cpubuilder.frame"), System.getenv("CPUBUILDER_FRAME"))

/** Every level is open when the JVM property `cpubuilder.unlockAll` or the environment variable `CPUBUILDER_UNLOCK_ALL` asks for it; the environment variable is the one that reaches the app through `./gradlew :composeApp:run`. */
private val unlockAll = unlockAllRequested(System.getProperty("cpubuilder.unlockAll"), System.getenv("CPUBUILDER_UNLOCK_ALL"))

fun main(args: Array<String>) {
    if (DELETE_USER_DATA_FLAG in args) {
        val saveDir = SaveStore.defaultPath().parent
        val removal = deleteUserData(saveDir)
        println(if (removal.saveRemoved) "Removed saved progress: $saveDir" else "Could not remove saved progress: $saveDir")
        println(if (removal.settingsRemoved) "Removed settings: $PREFS_NODE_PATH" else "Could not remove settings: $PREFS_NODE_PATH")
        exitProcess(if (removal.complete) 0 else 1)
    }
    runApp()
}

private fun runApp() = application {
    val current = remember { CurrentWorkspace() }
    val app = remember { AppStateHolder(allUnlocked = unlockAll) }
    val scope = rememberCoroutineScope()
    val closing = remember { AtomicBoolean(false) }
    val state = rememberWindowState(size = DpSize(1400.dp, 900.dp))
    val scale = remember {
        val usable = GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
        UiScaleState(PrefsScalePreference(), System.getenv("CPUBUILDER_SCALE"), allowedScales(usable.width, usable.height))
    }

    val motion = remember { MotionState(PrefsMotionPreference(), System.getenv("CPUBUILDER_MOTION")) }

    fun closeApp() {
        if (closing.compareAndSet(false, true)) {
            scope.launch {
                try {
                    current.value?.saveAndWait()
                } finally {
                    exitApplication()
                }
            }
        }
    }

    Window(
        onCloseRequest = ::closeApp,
        onPreviewKeyEvent = { e -> handleScaleShortcut(e, scale) || current.value?.let { handlePreviewShortcut(e, it) } ?: false },
        onKeyEvent = { e -> current.value?.let { handleShortcut(e, it) } ?: handleLevelSelectShortcut(e, current) { app.send(AppEvent.ToggleUnlockAll) } },
        title = "CPU Builder",
        undecorated = customFrame,
        state = state,
    ) {
        LaunchedEffect(window, scale.percent) {
            val usable = GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
            val (minWidth, minHeight) = minimumWindowSize(scale.percent)
            window.minimumSize = Dimension(minWidth, minHeight)
            window.maximizedBounds = usable
            val (width, height) = grownWindowSize(window.width, window.height, scale.percent, usable.width, usable.height)
            if (width != window.width || height != window.height) window.setSize(width, height)
        }
        val chrome = if (customFrame) {
            remember {
                WindowChrome(
                    minimize = { state.isMinimized = true },
                    toggleMaximize = {
                        state.placement = if (state.placement == WindowPlacement.Maximized) WindowPlacement.Floating else WindowPlacement.Maximized
                    },
                    close = ::closeApp,
                    maximized = { state.placement == WindowPlacement.Maximized },
                    dragArea = { content -> WindowDraggableArea { content() } },
                )
            }
        } else {
            null
        }
        ProvidesMotion(motion) {
            ScaledContent(scale) {
                Box(Modifier.fillMaxSize()) {
                    App(app = app, current = current, chrome = chrome)
                    if (chrome != null && !chrome.maximized()) ResizeHandles(window)
                }
            }
        }
    }
}
