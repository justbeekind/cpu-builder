package edu.uconn.cpubuilder

import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.ui.WorkbenchUi
import edu.uconn.cpubuilder.ui.handleShortcut

fun main() = application {
    val holder = remember { BoardStateHolder() }
    val ui = remember { WorkbenchUi() }
    Window(
        onCloseRequest = ::exitApplication,
        title = "CPU Builder",
        state = rememberWindowState(size = DpSize(1400.dp, 900.dp)),
        onPreviewKeyEvent = { handleShortcut(it, holder, ui) },
    ) {
        App(holder, ui)
    }
}
