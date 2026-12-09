package edu.uconn.cpubuilder.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.state.BoardEvent
import edu.uconn.cpubuilder.state.BoardState
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.RunEvent
import edu.uconn.cpubuilder.state.RunState
import edu.uconn.cpubuilder.state.RunStateHolder
import edu.uconn.cpubuilder.state.Selection
import edu.uconn.cpubuilder.ui.board.formatValue
import edu.uconn.cpubuilder.ui.board.lectureDatapathEvents
import edu.uconn.cpubuilder.ui.board.portValue
import edu.uconn.cpubuilder.ui.dock.Dock
import edu.uconn.cpubuilder.core.components.Catalog
import edu.uconn.cpubuilder.ui.board.Board
import edu.uconn.cpubuilder.ui.board.PartsList
import edu.uconn.cpubuilder.ui.board.Shapes
import edu.uconn.cpubuilder.ui.board.displayLabel
import edu.uconn.cpubuilder.ui.board.footprintFits
import edu.uconn.cpubuilder.ui.board.placementOrigin
import edu.uconn.cpubuilder.ui.theme.BoardFont
import edu.uconn.cpubuilder.ui.theme.Palette

object WorkbenchLayout {
    val topBarHeight = 48.dp
    val partsWidth = 190.dp
    val titleWidth = 150.dp
    val buttonWidth = 72.dp
    const val UNDO_CENTER_X = 12 + 150 + 8 + 36
    const val REDO_CENTER_X = UNDO_CENTER_X + 72 + 8

    val dockHeight = 230.dp
    val dockTabHeight = 32.dp
    val dockTabWidth = 110.dp
    const val DOCK_PROGRAM_TAB_CENTER_X = 12 + 55
    const val DOCK_REGISTERS_TAB_CENTER_X = 12 + 110 + 8 + 55

    private const val STEP_BACK_WIDTH = 96
    private const val STEP_WIDTH = 72
    private const val RESET_WIDTH = 72
    private const val CYCLE_WIDTH = 90
    private const val LOAD_WIDTH = 190
    private const val CLEAR_WIDTH = 120
    private const val GAP = 8
    private const val EDGE = 12

    val stepBackWidth = STEP_BACK_WIDTH.dp
    val stepWidth = STEP_WIDTH.dp
    val resetWidth = RESET_WIDTH.dp
    val cycleWidth = CYCLE_WIDTH.dp
    val loadWidth = LOAD_WIDTH.dp
    val clearWidth = CLEAR_WIDTH.dp

    /** Distance from the window's right edge to the centre of each right-hand top bar button. */
    const val CLEAR_FROM_RIGHT = EDGE + CLEAR_WIDTH / 2
    const val LOAD_FROM_RIGHT = EDGE + CLEAR_WIDTH + GAP + LOAD_WIDTH / 2
    const val RESET_FROM_RIGHT = EDGE + CLEAR_WIDTH + GAP + LOAD_WIDTH + GAP + CYCLE_WIDTH + GAP + RESET_WIDTH / 2
    const val STEP_FROM_RIGHT = EDGE + CLEAR_WIDTH + GAP + LOAD_WIDTH + GAP + CYCLE_WIDTH + GAP + RESET_WIDTH + GAP +
        STEP_WIDTH / 2
    const val STEP_BACK_FROM_RIGHT = EDGE + CLEAR_WIDTH + GAP + LOAD_WIDTH + GAP + CYCLE_WIDTH + GAP + RESET_WIDTH + GAP +
        STEP_WIDTH + GAP + STEP_BACK_WIDTH / 2
}

@Composable
fun Workbench(
    holder: BoardStateHolder,
    run: RunStateHolder,
    ui: WorkbenchUi,
    modifier: Modifier = Modifier,
    topBarActions: @Composable RowScope.() -> Unit = {},
) {
    val state by holder.state.collectAsState()
    val runState by run.state.collectAsState()
    val unit = 16f * LocalDensity.current.density

    fun drop(type: String, windowPos: Offset) {
        val origin = placementOrigin(type, windowPos, ui.boardBounds, ui.transform(unit)) ?: return
        val component = Catalog.create(type) ?: return
        if (footprintFits(holder.state.value, component, origin)) holder.send(BoardEvent.PlaceComponent(type, origin))
    }

    Column(modifier.fillMaxSize().background(Palette.panelBackground)) {
        TopBar(state, holder, runState, run, topBarActions)
        Row(Modifier.weight(1f).fillMaxWidth()) {
            PartsList(ui, ::drop, Modifier.width(WorkbenchLayout.partsWidth).fillMaxHeight())
            Box(Modifier.weight(1f).fillMaxHeight()) {
                Board(
                    holder, state, runState, ui, unit,
                    Modifier.fillMaxSize().onGloballyPositioned { ui.boardBounds = it.boundsInWindow() },
                )
                val banner = runState.wiringErrors.firstOrNull()
                if (banner != null) WiringBanner(banner, Modifier.align(Alignment.TopStart))
                state.notice?.let {
                    NoticeChip(
                        it, holder,
                        Modifier.align(Alignment.TopCenter).padding(top = if (banner != null) 52.dp else 12.dp),
                    )
                }
                InfoCard(state, runState, Modifier.align(Alignment.BottomStart).padding(12.dp))
            }
        }
        Dock(runState, run::send)
    }
}

@Composable
private fun TopBar(
    state: BoardState,
    holder: BoardStateHolder,
    runState: RunState,
    run: RunStateHolder,
    actions: @Composable RowScope.() -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(WorkbenchLayout.topBarHeight).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "CPU Builder", Modifier.width(WorkbenchLayout.titleWidth), Palette.text,
            fontFamily = BoardFont, fontSize = 16.sp, fontWeight = FontWeight.Bold,
        )
        BarButton("Undo", state.canUndo) { holder.send(BoardEvent.Undo) }
        BarButton("Redo", state.canRedo) { holder.send(BoardEvent.Redo) }
        Box(Modifier.weight(1f))
        actions()
        val canStep = runState.program != null && runState.wiringErrors.isEmpty() && !runState.halted
        BarButton("Step back", runState.canStepBack, WorkbenchLayout.stepBackWidth) { run.send(RunEvent.StepBack) }
        BarButton("Step", canStep, WorkbenchLayout.stepWidth) { run.send(RunEvent.Step) }
        BarButton("Reset", true, WorkbenchLayout.resetWidth) { run.send(RunEvent.Reset) }
        Text(
            if (runState.halted) "Cycle ${runState.cycle} · halted" else "Cycle ${runState.cycle}", Modifier.width(WorkbenchLayout.cycleWidth), Palette.text,
            fontFamily = BoardFont, fontSize = 13.sp, textAlign = TextAlign.Center,
        )
        BarButton("Load lecture datapath", true, WorkbenchLayout.loadWidth) {
            holder.send(BoardEvent.Load(lectureDatapathEvents()))
        }
        BarButton("Clear board", state.placements.isNotEmpty() || state.wires.isNotEmpty(), WorkbenchLayout.clearWidth) {
            holder.send(BoardEvent.Clear)
        }
    }
}

@Composable
private fun BarButton(
    label: String,
    enabled: Boolean,
    width: Dp = WorkbenchLayout.buttonWidth,
    onClick: () -> Unit,
) {
    val color = if (enabled) Palette.text else Palette.secondaryText.copy(alpha = 0.4f)
    Box(
        Modifier
            .width(width)
            .height(30.dp)
            .border(BorderStroke(1.dp, color), RoundedCornerShape(4.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = color, fontFamily = BoardFont, fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun NoticeChip(notice: String, holder: BoardStateHolder, modifier: Modifier) {
    Row(
        modifier
            .background(Palette.panelBackground, RoundedCornerShape(16.dp))
            .border(1.dp, Palette.blockStroke, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(notice, color = Palette.text, fontFamily = BoardFont, fontSize = 13.sp)
        Text(
            "Undo", Modifier.clickable { holder.send(BoardEvent.Undo) },
            Palette.data, fontFamily = BoardFont, fontSize = 13.sp, fontWeight = FontWeight.Bold,
        )
        Text(
            "×", Modifier.clickable { holder.send(BoardEvent.DismissNotice) },
            Palette.secondaryText, fontFamily = BoardFont, fontSize = 15.sp,
        )
    }
}

@Composable
private fun InfoCard(state: BoardState, run: RunState, modifier: Modifier) {
    val selected = (state.selection as? Selection.Block)?.let { state.placements[it.id] } ?: return
    val shape = Shapes.of(selected.component)
    Column(
        modifier
            .background(Palette.panelBackground, RoundedCornerShape(6.dp))
            .border(1.dp, Palette.blockStroke, RoundedCornerShape(6.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            displayLabel(selected.component, shape).ifEmpty { selected.component.type },
            color = Palette.text, fontFamily = BoardFont, fontSize = 14.sp, fontWeight = FontWeight.Bold,
        )
        Text(selected.component.type, color = Palette.secondaryText, fontFamily = BoardFont, fontSize = 12.sp)
        for (port in selected.component.inputs) {
            PortLine(port, portValue(state, run, selected.id, port.name, isOutput = false))
        }
        for (port in selected.component.outputs) {
            PortLine(port, portValue(state, run, selected.id, port.name, isOutput = true))
        }
    }
}

@Composable
private fun PortLine(port: Port, value: Int?) {
    val bits = if (port.width == 1) "1 bit" else "${port.width} bits"
    Text("${port.name}  $bits  ${formatValue(value, port.width)}", color = Palette.text, fontFamily = BoardFont, fontSize = 12.sp)
}
