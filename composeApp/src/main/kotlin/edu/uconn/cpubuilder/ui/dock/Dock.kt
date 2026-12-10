package edu.uconn.cpubuilder.ui.dock

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.uconn.cpubuilder.core.machine.PipelineStatus
import edu.uconn.cpubuilder.state.RunEvent
import edu.uconn.cpubuilder.state.RunState
import edu.uconn.cpubuilder.state.TableView
import edu.uconn.cpubuilder.ui.WorkbenchLayout
import edu.uconn.cpubuilder.ui.theme.BoardFont
import edu.uconn.cpubuilder.ui.theme.Palette

private enum class DockTab(val title: String) {
    TABLE("Control table"),
    PROGRAM("Program"),
    REGISTERS("Registers"),
    PIPELINE("Pipeline"),
}

@Composable
fun Dock(
    run: RunState,
    send: (RunEvent) -> Unit,
    modifier: Modifier = Modifier,
    /** False shows the program but does not let the player change it. */
    editable: Boolean = true,
    /** Says whose program the editor shows, above the editor. */
    programLabel: String? = null,
    /** A control table to fill in; it gets the first tab. */
    table: TableView? = null,
    onCycleCell: (row: Int, column: Int) -> Unit = { _, _ -> },
    /** The level's starting program; the editor then offers "Reset program". */
    starter: String? = null,
) {
    val tabs = DockTab.entries.filter {
        (it != DockTab.TABLE || table != null) && (it != DockTab.PIPELINE || run.stages.isNotEmpty() || run.pipeline is PipelineStatus.Incomplete)
    }
    var selected by remember { mutableStateOf(tabs.first()) }
    val tab = if (selected in tabs) selected else tabs.first()
    Column(modifier.fillMaxWidth().height(WorkbenchLayout.dockHeight).background(Palette.boardBackground)) {
        Row(
            Modifier.fillMaxWidth().height(WorkbenchLayout.dockTabHeight).background(Palette.panelBackground)
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (entry in tabs) {
                val active = entry == tab
                Box(
                    Modifier.width(if (entry == DockTab.TABLE) WorkbenchLayout.dockTableTabWidth else WorkbenchLayout.dockTabWidth).fillMaxSize().clickable { selected = entry },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        entry.title,
                        color = if (active) Palette.data else Palette.secondaryText,
                        fontFamily = BoardFont, fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
        Box(Modifier.fillMaxSize().padding(10.dp)) {
            when (tab) {
                DockTab.TABLE -> if (table != null) ControlTableTab(table, onCycleCell)
                DockTab.PROGRAM -> ProgramTab(run, send, editable, programLabel, starter)
                DockTab.REGISTERS -> RegistersTab(run)
                DockTab.PIPELINE -> PipelineTab(run)
            }
        }
    }
}
