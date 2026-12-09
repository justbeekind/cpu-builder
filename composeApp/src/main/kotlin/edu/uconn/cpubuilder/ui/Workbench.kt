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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.state.BoardEvent
import edu.uconn.cpubuilder.state.BoardState
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.Selection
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
}

@Composable
fun Workbench(
    holder: BoardStateHolder,
    ui: WorkbenchUi,
    modifier: Modifier = Modifier,
    topBarActions: @Composable RowScope.() -> Unit = {},
) {
    val state by holder.state.collectAsState()
    val unit = 16f * LocalDensity.current.density

    fun drop(type: String, windowPos: Offset) {
        val origin = placementOrigin(type, windowPos, ui.boardBounds, ui.transform(unit)) ?: return
        val component = Catalog.create(type) ?: return
        if (footprintFits(holder.state.value, component, origin)) holder.send(BoardEvent.PlaceComponent(type, origin))
    }

    Column(modifier.fillMaxSize().background(Palette.panelBackground)) {
        TopBar(state, holder, topBarActions)
        Row(Modifier.weight(1f).fillMaxWidth()) {
            PartsList(ui, ::drop, Modifier.width(WorkbenchLayout.partsWidth).fillMaxHeight())
            Box(Modifier.weight(1f).fillMaxHeight()) {
                Board(
                    holder, state, ui, unit,
                    Modifier.fillMaxSize().onGloballyPositioned { ui.boardBounds = it.boundsInWindow() },
                )
                state.notice?.let { NoticeChip(it, holder, Modifier.align(Alignment.TopCenter).padding(top = 12.dp)) }
                InfoCard(state, Modifier.align(Alignment.BottomStart).padding(12.dp))
            }
        }
    }
}

@Composable
private fun TopBar(state: BoardState, holder: BoardStateHolder, actions: @Composable RowScope.() -> Unit) {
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
    }
}

@Composable
private fun BarButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val color = if (enabled) Palette.text else Palette.secondaryText.copy(alpha = 0.4f)
    Box(
        Modifier
            .width(WorkbenchLayout.buttonWidth)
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
private fun InfoCard(state: BoardState, modifier: Modifier) {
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
        for (port in selected.component.inputs + selected.component.outputs) PortLine(port)
    }
}

@Composable
private fun PortLine(port: Port) {
    val bits = if (port.width == 1) "1 bit" else "${port.width} bits"
    Text("${port.name}  $bits", color = Palette.text, fontFamily = BoardFont, fontSize = 12.sp)
}
