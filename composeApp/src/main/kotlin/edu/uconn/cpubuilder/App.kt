package edu.uconn.cpubuilder

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.ui.Workbench
import edu.uconn.cpubuilder.ui.WorkbenchUi

@Composable
fun App(holder: BoardStateHolder = remember { BoardStateHolder() }, ui: WorkbenchUi = remember { WorkbenchUi() }) {
    MaterialTheme(colorScheme = darkColorScheme()) {
        Surface { Workbench(holder, ui) }
    }
}
