package edu.uconn.cpubuilder.ui.dock

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import edu.uconn.cpubuilder.ui.WorkbenchUi
import edu.uconn.cpubuilder.ui.theme.pressable
import java.awt.Cursor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import edu.uconn.cpubuilder.core.machine.PipelineStatus
import edu.uconn.cpubuilder.state.FailurePoint
import edu.uconn.cpubuilder.state.RunEvent
import edu.uconn.cpubuilder.state.RunState
import edu.uconn.cpubuilder.state.TableView
import edu.uconn.cpubuilder.ui.WorkbenchLayout
import edu.uconn.cpubuilder.ui.theme.BarIcon
import edu.uconn.cpubuilder.ui.theme.BarIconGlyph
import edu.uconn.cpubuilder.ui.theme.Corner
import edu.uconn.cpubuilder.ui.theme.tooltip
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import edu.uconn.cpubuilder.ui.theme.HLine
import edu.uconn.cpubuilder.ui.theme.Palette
import edu.uconn.cpubuilder.ui.theme.Type
import edu.uconn.cpubuilder.ui.theme.interactive
import edu.uconn.cpubuilder.ui.theme.rememberInteractionState

private enum class DockTab(val title: String) {
    TABLE("Control table"),
    PROGRAM("Program"),
    REGISTERS("Registers"),
    PIPELINE("Pipeline"),
    MEMORY("Memory"),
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
    /** The instruction a failed test points at; the editor and the listing mark it. */
    failure: FailurePoint? = null,
    ui: WorkbenchUi = remember { WorkbenchUi() },
    /** The height of the window area the dock sits in; its height is a share of it. */
    contentHeight: Dp = 900.dp,
    /** The board has a data memory block, so the Memory tab is offered. */
    hasMemory: Boolean = false,
) {
    val tabs = DockTab.entries.filter {
        (it != DockTab.TABLE || table != null) && (it != DockTab.PIPELINE || run.stages.isNotEmpty() || run.pipeline is PipelineStatus.Incomplete) &&
            (it != DockTab.MEMORY || hasMemory)
    }
    var selected by remember { mutableStateOf(tabs.first()) }
    val tab = if (selected in tabs) selected else tabs.first()
    val collapsed = ui.dockCollapsed
    fun pick(entry: DockTab) {
        when {
            collapsed -> { selected = entry; ui.dockCollapsed = false }
            entry == tab -> ui.dockCollapsed = true
            else -> selected = entry
        }
    }
    SideEffect { ui.openDockTab = if (collapsed) null else tab.title }
    Box(modifier.fillMaxWidth().height(ui.dockHeightIn(contentHeight)).background(Palette.bgPanel)) {
        ResizeEdge(ui, contentHeight, Modifier.align(Alignment.TopCenter))
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(WorkbenchLayout.dockTabHeight).zIndex(1f)) {
                HLine(Modifier.align(Alignment.BottomCenter))
                Row(Modifier.fillMaxSize().padding(horizontal = WorkbenchLayout.DOCK_SIDE_PADDING.dp)) {
                    for (entry in tabs) DockTabButton(entry.title, entry == tab && !collapsed) { pick(entry) }
                    Spacer(Modifier.weight(1f))
                    CollapseButton(collapsed) { ui.dockCollapsed = !collapsed }
                }
            }
            if (!collapsed) Box(Modifier.fillMaxSize()) {
                when (tab) {
                    DockTab.TABLE -> if (table != null) ControlTableTab(table, onCycleCell)
                    DockTab.PROGRAM -> ProgramTab(run, send, editable, programLabel, starter, failure)
                    DockTab.REGISTERS -> RegistersTab(run)
                    DockTab.PIPELINE -> PipelineTab(run)
                    DockTab.MEMORY -> MemoryTab(run)
                }
            }
        }
    }
}

private val EDGE_HIT = 6.dp
private val KEY_STEP = 24.dp

/** The dock's top edge: a hairline with a 6 dp strip over it. Drag it to resize, double-click to restore the default, Up and Down move it from the keyboard. */
@Composable
private fun ResizeEdge(ui: WorkbenchUi, contentHeight: Dp, modifier: Modifier) {
    val state = rememberInteractionState()
    val density = LocalDensity.current
    var dragging by remember { mutableStateOf(false) }
    val line = if (state.hovered || state.focused || dragging) Palette.glyphStroke else Palette.lineFrame
    Box(
        modifier.fillMaxWidth().height(EDGE_HIT)
            .pressable(state, radius = 0.dp, insetRing = true)
            .pointerHoverIcon(PointerIcon(Cursor(Cursor.N_RESIZE_CURSOR)))
            .focusable(true, state.source)
            .semantics { contentDescription = "Resize the bottom panel"; role = Role.Button }
            .onKeyEvent {
                val step = when (it.key) { Key.DirectionUp -> -KEY_STEP; Key.DirectionDown -> KEY_STEP; else -> null }
                if (step != null && it.type == KeyEventType.KeyDown) ui.resizeDock(contentHeight, step)
                step != null
            }
            .pointerInput(contentHeight) {
                detectTapGestures(onDoubleTap = { ui.resetDockHeight() })
            }
            .pointerInput(contentHeight) {
                detectVerticalDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false },
                ) { _, amount -> ui.resizeDock(contentHeight, with(density) { amount.toDp() }) }
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(line))
    }
}

/** A chevron at the right end of the tab row: down while the dock is open, up while it is folded to its tab row. */
@Composable
private fun RowScope.CollapseButton(collapsed: Boolean, onClick: () -> Unit) {
    val state = rememberInteractionState()
    val name = if (collapsed) "Expand panel" else "Collapse panel"
    Box(
        Modifier.align(Alignment.CenterVertically).size(24.dp).tooltip(name, focused = state.focused)
            .interactive(state, onClick, Corner.Well.radius, description = name)
            .background(state.fill(Color.Transparent), Corner.Well.shape),
        contentAlignment = Alignment.Center,
    ) {
        BarIconGlyph(if (collapsed) BarIcon.ChevronUp else BarIcon.ChevronDown, if (state.hovered) Palette.text else Palette.textDim)
    }
}

@Composable
private fun DockTabButton(title: String, active: Boolean, onClick: () -> Unit) {
    val state = rememberInteractionState()
    Box(
        Modifier.width(WorkbenchLayout.dockTabs.getValue(title).dp).fillMaxHeight()
            .interactive(state, onClick, Corner.Well.radius, Role.Tab, selected = active)
            .background(state.fill(Color.Transparent)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            title,
            color = if (active) Palette.dataText else if (state.hovered) Palette.text else Palette.textDim,
            style = if (active) Type.controlStrong else Type.control, maxLines = 1, softWrap = false,
        )
        if (active) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp).background(Palette.data))
    }
}
