package edu.uconn.cpubuilder

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.RunStateHolder
import edu.uconn.cpubuilder.ui.Workbench
import edu.uconn.cpubuilder.ui.WorkbenchUi

@Composable
fun App(
    holder: BoardStateHolder = remember { BoardStateHolder() },
    ui: WorkbenchUi = remember { WorkbenchUi() },
    run: RunStateHolder? = null,
) {
    val scope = rememberCoroutineScope()
    val runHolder = run ?: remember(holder) { RunStateHolder(holder.state, scope) }
    MaterialTheme(colorScheme = darkColorScheme()) {
        Surface { Workbench(holder, runHolder, ui) }
    }
}
