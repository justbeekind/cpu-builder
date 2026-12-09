package edu.uconn.cpubuilder

import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import edu.uconn.cpubuilder.ui.KeyRouter

fun main() = application {
    val keys = remember { KeyRouter() }
    Window(
        onCloseRequest = ::exitApplication,
        title = "CPU Builder",
        state = rememberWindowState(size = DpSize(1400.dp, 900.dp)),
        onPreviewKeyEvent = { keys.handler(it) },
    ) {
        App(keys = keys)
    }
}
