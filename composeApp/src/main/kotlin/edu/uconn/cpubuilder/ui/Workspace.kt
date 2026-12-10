package edu.uconn.cpubuilder.ui

import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.RunStateHolder
import edu.uconn.cpubuilder.state.SessionEvent
import edu.uconn.cpubuilder.state.SessionHolder

/** The holders behind one workbench. [session] is null in the sandbox. */
class Workspace(
    val board: BoardStateHolder,
    val run: RunStateHolder,
    val ui: WorkbenchUi,
    val session: SessionHolder?,
)

/** Saves the level being played and waits until the file is written; nothing to do in the sandbox. */
suspend fun Workspace.saveAndWait() {
    val session = session ?: return
    session.send(SessionEvent.Leave)
    session.awaitSaved()
}

/** The workbench on screen, which the window's key handler and close handler act on; null when none is. */
class CurrentWorkspace {
    var value: Workspace? = null
}
