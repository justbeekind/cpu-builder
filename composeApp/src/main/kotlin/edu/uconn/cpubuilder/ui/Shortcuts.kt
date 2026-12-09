package edu.uconn.cpubuilder.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import edu.uconn.cpubuilder.state.BoardEvent
import edu.uconn.cpubuilder.state.BoardStateHolder

fun handleShortcut(event: KeyEvent, holder: BoardStateHolder, ui: WorkbenchUi): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val command = event.isCtrlPressed || event.isMetaPressed
    return when {
        event.key == Key.Escape -> ui.cancel().let { true }
        command && event.key == Key.Z && !event.isShiftPressed -> holder.send(BoardEvent.Undo).let { true }
        command && (event.key == Key.Y || event.key == Key.Z && event.isShiftPressed) ->
            holder.send(BoardEvent.Redo).let { true }
        else -> false
    }
}
