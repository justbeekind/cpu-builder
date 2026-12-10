package edu.uconn.cpubuilder

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import edu.uconn.cpubuilder.ui.CurrentWorkspace
import edu.uconn.cpubuilder.ui.handleShortcut
import edu.uconn.cpubuilder.ui.saveAndWait
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.launch

fun main() = application {
    val current = remember { CurrentWorkspace() }
    val scope = rememberCoroutineScope()
    val closing = remember { AtomicBoolean(false) }
    Window(
        onCloseRequest = {
            if (closing.compareAndSet(false, true)) {
                scope.launch {
                    try {
                        current.value?.saveAndWait()
                    } finally {
                        exitApplication()
                    }
                }
            }
        },
        onKeyEvent = { e -> current.value?.let { handleShortcut(e, it.board, it.ui) } ?: false },
        title = "CPU Builder",
        state = rememberWindowState(size = DpSize(1400.dp, 900.dp)),
    ) {
        App(current = current)
    }
}
