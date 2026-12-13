package edu.uconn.cpubuilder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import edu.uconn.cpubuilder.board.Placement
import edu.uconn.cpubuilder.board.Shapes
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.circuit.SignalKind
import edu.uconn.cpubuilder.state.BoardState
import edu.uconn.cpubuilder.state.RunState
import edu.uconn.cpubuilder.ui.board.formatValue
import edu.uconn.cpubuilder.ui.board.portValue
import edu.uconn.cpubuilder.ui.theme.ControlButton
import edu.uconn.cpubuilder.ui.theme.Corner
import edu.uconn.cpubuilder.ui.theme.Palette
import edu.uconn.cpubuilder.ui.theme.ScrollIndicator
import edu.uconn.cpubuilder.ui.theme.SectionLabel
import edu.uconn.cpubuilder.ui.theme.scrollFades
import edu.uconn.cpubuilder.ui.theme.Type

private val WIDTH_COLUMN = 52.dp
private val VALUE_COLUMN = 78.dp

object InspectorLayout {
    val maxWidth = 320.dp
    const val MAX_HEIGHT_SHARE = 0.45f
    val margin = 12.dp
}

/** The inspector lives at the bottom of the board and never at the top: [BottomEnd] is its home, [BottomStart] is where it steps aside to. */
enum class InspectorCorner(val alignment: Alignment) {
    BottomStart(Alignment.BottomStart), BottomEnd(Alignment.BottomEnd),
}

/**
 * The corner of a [board] for the inspector card (both in board pixels): the bottom right, or the bottom left only when a card of at most [card] pixels
 * at the bottom right would cover [block] and one at the bottom left would not.
 */
fun inspectorCorner(block: Rect, board: Size, card: Size, margin: Float): InspectorCorner {
    val top = board.height - margin - card.height
    val end = Rect(board.width - margin - card.width, top, board.width - margin, top + card.height)
    val start = Rect(margin, top, margin + card.width, top + card.height)
    return if (end.overlaps(block) && !start.overlaps(block)) InspectorCorner.BottomStart else InspectorCorner.BottomEnd
}

/**
 * The card for the selected block: its name, one sentence on what it does, then its ports in two groups, In and Out, with name, width and value.
 * Control ports are named in orange, as on the board; a long port name wraps to a second line.
 */
@Composable
fun BlockInspector(
    state: BoardState, run: RunState, selected: Placement, maxHeight: Dp, onToggleLock: () -> Unit, modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()
    val shape = Shapes.of(selected.component)
    Box(
        modifier.widthIn(max = InspectorLayout.maxWidth).heightIn(max = maxHeight)
            .background(Palette.bgPanel, Corner.Tag.shape)
            .border(1.dp, Palette.lineFrame, Corner.Tag.shape)
            .semantics { paneTitle = "Block details" },
    ) {
        Column(
            Modifier.scrollFades(scroll, Palette.bgPanel).verticalScroll(scroll).padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(shape.name, color = Palette.text, style = Type.bodyStrong)
                if (shape.description.isNotEmpty()) Text(shape.description, color = Palette.textSoft, style = Type.note)
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                PortRow { SectionLabel("Port"); SectionLabel("Width"); SectionLabel("Value") }
                Spacer(Modifier.height(4.dp))
                PortGroup("In", selected.component.inputs, false, state, run, selected)
                Spacer(Modifier.height(6.dp))
                PortGroup("Out", selected.component.outputs, true, state, run, selected)
            }
            if (selected.locked) ControlButton(if (selected.lockOpen) "Lock in place" else "Unlock to move", true, onToggleLock)
        }
        ScrollIndicator(scroll, Modifier.align(Alignment.CenterEnd).padding(end = 4.dp))
    }
}

@Composable
private fun PortGroup(title: String, ports: List<Port>, isOutput: Boolean, state: BoardState, run: RunState, selected: Placement) {
    if (ports.isEmpty()) return
    SectionLabel(title, Modifier.padding(bottom = 2.dp))
    for (port in ports) {
        PortRow {
            Text(port.name, color = if (port.kind == SignalKind.CONTROL) Palette.control else Palette.textDim, style = Type.caption, maxLines = 2)
            Text(bits(port), color = Palette.textDim, style = Type.caption, maxLines = 1)
            Text(formatValue(portValue(state, run, selected.id, port.name, isOutput), port.width), color = Palette.text, style = Type.caption, maxLines = 1)
        }
    }
}

/** One row of three cells: the name takes what the width and value columns leave. */
@Composable
private fun PortRow(cells: @Composable () -> Unit) {
    Layout(cells, Modifier.fillMaxWidth()) { measurables, constraints ->
        val gap = 10.dp.roundToPx()
        val width = WIDTH_COLUMN.roundToPx()
        val value = VALUE_COLUMN.roundToPx()
        val name = measurables[0].measure(Constraints(maxWidth = (constraints.maxWidth - width - value - 2 * gap).coerceAtLeast(0)))
        val second = measurables[1].measure(Constraints(maxWidth = width))
        val third = measurables[2].measure(Constraints(maxWidth = value))
        val height = maxOf(name.height, second.height, third.height)
        layout(constraints.maxWidth, height) {
            name.placeRelative(0, 0)
            second.placeRelative(constraints.maxWidth - width - value - gap, 0)
            third.placeRelative(constraints.maxWidth - value, 0)
        }
    }
}

private fun bits(port: Port) = if (port.width == 1) "1 bit" else "${port.width} bits"
