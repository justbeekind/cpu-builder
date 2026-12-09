package edu.uconn.cpubuilder.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.LaunchedEffect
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
import edu.uconn.cpubuilder.board.Shapes
import edu.uconn.cpubuilder.board.extendedDatapathLayout
import edu.uconn.cpubuilder.board.lectureDatapathLayout
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.components.Catalog
import edu.uconn.cpubuilder.state.BoardEvent
import edu.uconn.cpubuilder.state.BoardState
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.RunEvent
import edu.uconn.cpubuilder.state.RunState
import edu.uconn.cpubuilder.state.RunStateHolder
import edu.uconn.cpubuilder.state.Selection
import edu.uconn.cpubuilder.ui.board.Board
import edu.uconn.cpubuilder.ui.board.PartsList
import edu.uconn.cpubuilder.ui.board.formatValue
import edu.uconn.cpubuilder.ui.board.placementOrigin
import edu.uconn.cpubuilder.ui.board.portValue
import edu.uconn.cpubuilder.ui.dock.Dock
import edu.uconn.cpubuilder.ui.theme.BoardFont
import edu.uconn.cpubuilder.ui.theme.Palette

object WorkbenchLayout {
    val topBarHeight = 48.dp
    val partsWidth = 190.dp

    private data class BarItem(val label: String, val width: Int)

    private const val EDGE = 12
    private const val GAP = 8
    const val TITLE = "CPU Builder"
    const val CYCLE = "Cycle"

    private val leftItems = listOf(BarItem(TITLE, 150), BarItem("Undo", 72), BarItem("Redo", 72))
    private val rightItems = listOf(
        BarItem("Step back", 96),
        BarItem("Step", 72),
        BarItem("Reset", 72),
        BarItem(CYCLE, 90),
        BarItem("Load lecture datapath", 190),
        BarItem("Load extended datapath", 200),
        BarItem("Clear board", 120),
    )

    fun itemWidth(label: String): Dp = (leftItems + rightItems).first { it.label == label }.width.dp

    fun leftButtonCenterX(label: String): Float {
        val index = leftItems.indexOfFirst { it.label == label }
        val before = leftItems.take(index).sumOf { it.width + GAP }
        return EDGE + before + leftItems[index].width / 2f
    }

    /** Distance from the window's right edge to the centre of a right-hand top bar item. */
    fun rightButtonCenterFromRight(label: String): Float {
        val index = rightItems.indexOfFirst { it.label == label }
        val after = rightItems.drop(index + 1).sumOf { it.width + GAP }
        return EDGE + after + rightItems[index].width / 2f
    }

    val dockHeight = 230.dp
    val dockTabHeight = 32.dp
    val dockTabWidth = 110.dp
    const val DOCK_PROGRAM_TAB_CENTER_X = 12 + 55
    const val DOCK_REGISTERS_TAB_CENTER_X = 12 + 110 + 8 + 55
}

@Composable
fun Workbench(
    holder: BoardStateHolder,
    run: RunStateHolder,
    ui: WorkbenchUi,
    modifier: Modifier = Modifier,
) {
    val state by holder.state.collectAsState()
    val runState by run.state.collectAsState()
    val unit = 16f * LocalDensity.current.density

    fun drop(part: String, windowPos: Offset) {
        val origin = placementOrigin(part, windowPos, ui.boardBounds, ui.transform(unit)) ?: return
        holder.send(BoardEvent.PlaceComponent(part, origin))
    }

    LaunchedEffect(state) { ui.reconcile(state) }

    Column(modifier.fillMaxSize().background(Palette.panelBackground)) {
        TopBar(state, holder, runState, run, ui)
        Row(Modifier.weight(1f).fillMaxWidth()) {
            PartsList(Catalog.parts, ui, ::drop, Modifier.width(WorkbenchLayout.partsWidth).fillMaxHeight())
            Box(Modifier.weight(1f).fillMaxHeight()) {
                Board(
                    holder, state, runState, ui, unit,
                    Modifier.fillMaxSize().onGloballyPositioned { ui.boardBounds = it.boundsInWindow() },
                )
                val banner = runState.wiringErrors.firstOrNull()
                if (banner != null) WiringBanner(banner, Modifier.align(Alignment.TopStart))
                state.notice?.let {
                    NoticeChip(
                        it, holder, ui,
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
    ui: WorkbenchUi,
) {
    Row(
        Modifier.fillMaxWidth().height(WorkbenchLayout.topBarHeight).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            WorkbenchLayout.TITLE, Modifier.width(WorkbenchLayout.itemWidth(WorkbenchLayout.TITLE)), Palette.text,
            fontFamily = BoardFont, fontSize = 16.sp, fontWeight = FontWeight.Bold,
        )
        BarButton("Undo", state.canUndo) { ui.undo(holder) }
        BarButton("Redo", state.canRedo) { ui.redo(holder) }
        Box(Modifier.weight(1f))
        val canStep = runState.program != null && runState.wiringErrors.isEmpty() && !runState.halted
        BarButton("Step back", runState.canStepBack) { run.send(RunEvent.StepBack) }
        BarButton("Step", canStep) { run.send(RunEvent.Step) }
        BarButton("Reset", true) { run.send(RunEvent.Reset) }
        Text(
            if (runState.halted) "Cycle ${runState.cycle} · halted" else "Cycle ${runState.cycle}",
            Modifier.width(WorkbenchLayout.itemWidth(WorkbenchLayout.CYCLE)), Palette.text,
            fontFamily = BoardFont, fontSize = 13.sp, textAlign = TextAlign.Center,
        )
        BarButton("Load lecture datapath", true) { holder.send(BoardEvent.Load(lectureDatapathLayout())) }
        BarButton("Load extended datapath", true) { holder.send(BoardEvent.Load(extendedDatapathLayout())) }
        BarButton("Clear board", state.placements.isNotEmpty() || state.wires.isNotEmpty()) {
            holder.send(BoardEvent.Clear)
        }
    }
}

@Composable
private fun BarButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val color = if (enabled) Palette.text else Palette.secondaryText.copy(alpha = 0.4f)
    Box(
        Modifier
            .width(WorkbenchLayout.itemWidth(label))
            .height(30.dp)
            .border(BorderStroke(1.dp, color), RoundedCornerShape(4.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = color, fontFamily = BoardFont, fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun NoticeChip(notice: String, holder: BoardStateHolder, ui: WorkbenchUi, modifier: Modifier) {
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
            "Undo", Modifier.clickable { ui.undo(holder) },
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
            shape.name,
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
