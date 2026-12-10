package edu.uconn.cpubuilder

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import edu.uconn.cpubuilder.ui.KeyRouter
import edu.uconn.cpubuilder.ui.Workspace
import edu.uconn.cpubuilder.ui.saveAndWait
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.launch

fun main() = application {
    val keys = remember { KeyRouter() }
    val open = remember { mutableStateOf<Workspace?>(null) }
    val scope = rememberCoroutineScope()
    val closing = remember { AtomicBoolean(false) }
    Window(
        onCloseRequest = {
            if (closing.compareAndSet(false, true)) {
                scope.launch {
                    try {
                        open.value?.saveAndWait()
                    } finally {
                        exitApplication()
                    }
                }
            }
        },
        onKeyEvent = { keys.handler(it) },
        title = "CPU Builder",
        state = rememberWindowState(size = DpSize(1400.dp, 900.dp)),
    ) {
        App(keys = keys, onWorkspace = { open.value = it })
    }
}
