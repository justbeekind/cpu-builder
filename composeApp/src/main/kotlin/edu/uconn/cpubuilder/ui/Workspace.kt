package edu.uconn.cpubuilder.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.RunStateHolder
import edu.uconn.cpubuilder.state.SessionEvent
import edu.uconn.cpubuilder.state.SessionHolder
import edu.uconn.cpubuilder.ui.theme.ActionOrigin

/** The holders behind one workbench. [session] is null in the sandbox. */
class Workspace(
    val board: BoardStateHolder,
    val run: RunStateHolder,
    val ui: WorkbenchUi,
    val session: SessionHolder?,
    /** Where key handlers record that the last action came from the keyboard; the app shares one with every surface that closes. */
    val origin: ActionOrigin = ActionOrigin(),
) {
    /** Leaves for the next level; null in the sandbox and on the last level. */
    var next: (() -> Unit)? = null
}

/** Saves the level being played and waits until the file is written; nothing to do in the sandbox. */
suspend fun Workspace.saveAndWait() {
    val session = session ?: return
    session.send(SessionEvent.Leave)
    session.awaitSaved()
}

/** The workbench on screen, which the window's key handler and close handler act on; null when none is. */
class CurrentWorkspace {
    var value: Workspace? = null

    /** The window's record of whether the last action came from the keyboard. */
    val origin = ActionOrigin()

    /** The help sheet is showing on the level select screen, which has no workspace. */
    var levelSelectHelp by mutableStateOf(false)
}
