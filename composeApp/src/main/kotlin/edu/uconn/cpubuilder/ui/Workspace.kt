package edu.uconn.cpubuilder.ui

import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.RunStateHolder
import edu.uconn.cpubuilder.state.SessionHolder

/** The holders behind one workbench. [session] is null in the sandbox. */
class Workspace(
    val board: BoardStateHolder,
    val run: RunStateHolder,
    val ui: WorkbenchUi,
    val session: SessionHolder?,
)
