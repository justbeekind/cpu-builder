package edu.uconn.cpubuilder.ui.dock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import edu.uconn.cpubuilder.state.TableRowView
import edu.uconn.cpubuilder.state.TableView
import edu.uconn.cpubuilder.ui.WorkbenchLayout
import edu.uconn.cpubuilder.ui.theme.Corner
import edu.uconn.cpubuilder.ui.theme.Palette
import edu.uconn.cpubuilder.ui.theme.ScrollColumn
import edu.uconn.cpubuilder.ui.theme.SectionLabel
import edu.uconn.cpubuilder.ui.theme.Type
import edu.uconn.cpubuilder.ui.theme.interactive
import edu.uconn.cpubuilder.ui.theme.rememberInteractionState

object ControlTableLayout {
    const val PAD = 14
    const val VERTICAL_PAD = 8
    const val LABEL_WIDTH = 170
    const val CELL_WIDTH = 100
    const val ROW_HEIGHT = 24
    const val HEADER_HEIGHT = 22
    const val DIVIDER_WIDTH = 16
    /** The strip above the table that holds the instruction; it takes the place of the table's top padding. */
    const val NOTE_HEIGHT = 16

    private fun labelWidth(view: TableView) = if (view.rows.any { it.label.isNotEmpty() }) LABEL_WIDTH else 0

    /** Centre of a cell, in dp from the window's top left, with the table scrolled to the top. */
    fun cellCenter(view: TableView, row: Int, column: Int, windowHeight: Int): Offset {
        val divider = if (view.inputColumns in 1..column) DIVIDER_WIDTH else 0
        return Offset(
            PAD + labelWidth(view) + column * CELL_WIDTH + divider + CELL_WIDTH / 2f,
            windowHeight - WorkbenchLayout.dockHeight.value + WorkbenchLayout.dockTabHeight.value + NOTE_HEIGHT +
                HEADER_HEIGHT + row * ROW_HEIGHT + ROW_HEIGHT / 2f,
        )
    }
}

/** A cell the player can still change and has not filled in. */
fun TableView.hasBlankCells() = rows.any { row -> row.editable && row.cells.drop(inputColumns).any { it.isEmpty() } }

/** A control block's truth table, drawn like the lecture slide. Cells of blank rows cycle when clicked; one the player has not filled in is empty with a dashed border. */
@Composable
fun ControlTableTab(table: TableView, onCycle: (row: Int, column: Int) -> Unit, modifier: Modifier = Modifier) {
    val labelWidth = if (table.rows.any { it.label.isNotEmpty() }) ControlTableLayout.LABEL_WIDTH else 0
    Column(modifier.fillMaxSize().background(Palette.bgWell)) {
        Box(Modifier.fillMaxWidth().height(ControlTableLayout.NOTE_HEIGHT.dp).padding(horizontal = ControlTableLayout.PAD.dp), contentAlignment = Alignment.BottomStart) {
            if (table.hasBlankCells()) Text("Click a cell to change it.", color = Palette.textDim, style = Type.caption, maxLines = 1)
        }
        ScrollColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentModifier = Modifier.padding(start = ControlTableLayout.PAD.dp, end = ControlTableLayout.PAD.dp, bottom = ControlTableLayout.VERTICAL_PAD.dp),
            fade = Palette.bgWell,
        ) {
            val split = if (table.inputColumns > 0) labelWidth + table.inputColumns * ControlTableLayout.CELL_WIDTH + ControlTableLayout.DIVIDER_WIDTH / 2 else null
            Column(Modifier.drawBehind { if (split != null) drawRect(Palette.lineStrong, Offset(split.dp.toPx(), 0f), Size(1.dp.toPx(), size.height)) }) {
                Row(Modifier.height(ControlTableLayout.HEADER_HEIGHT.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(labelWidth.dp))
                    for ((column, header) in table.headers.withIndex()) {
                        if (column == table.inputColumns && column > 0) Gap()
                        Box(Modifier.width(ControlTableLayout.CELL_WIDTH.dp), contentAlignment = Alignment.Center) { SectionLabel(header, verbatim = true) }
                    }
                }
                for ((index, row) in table.rows.withIndex()) TableRow(row, labelWidth, table.inputColumns) { onCycle(index, it) }
            }
        }
    }
}

@Composable
private fun Gap() {
    Box(Modifier.width(ControlTableLayout.DIVIDER_WIDTH.dp))
}

@Composable
private fun TableRow(row: TableRowView, labelWidth: Int, inputColumns: Int, onCycle: (column: Int) -> Unit) {
    Row(Modifier.height(ControlTableLayout.ROW_HEIGHT.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            row.label, Modifier.width(labelWidth.dp), if (row.editable) Palette.text else Palette.textDim,
            style = Type.body, maxLines = 1,
        )
        for ((column, text) in row.cells.withIndex()) {
            if (column == inputColumns && column > 0) Gap()
            TableCell(text, row.editable && column >= inputColumns) { onCycle(column) }
        }
    }
}

@Composable
private fun TableCell(text: String, editable: Boolean, onClick: () -> Unit) {
    val state = rememberInteractionState(editable)
    val shape = Corner.Well.shape
    val blank = text.isEmpty()
    Box(
        Modifier.width(ControlTableLayout.CELL_WIDTH.dp).height(ControlTableLayout.ROW_HEIGHT.dp).padding(horizontal = 12.dp, vertical = 2.dp)
            .then(
                if (editable) {
                    Modifier.interactive(state, onClick, Corner.Well.radius, description = "${if (blank) "empty" else text}, change value")
                        .background(state.fill(Palette.bgControl), shape)
                        .then(if (blank) Modifier.dashedBorder(state.border(Palette.lineStrong), Corner.Well.radius) else Modifier.border(1.dp, state.border(Palette.lineStrong), shape))
                } else Modifier,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (editable) Palette.text else Palette.textDim, style = Type.body)
    }
}

private fun Modifier.dashedBorder(color: Color, radius: Dp) = drawBehind {
    drawRoundRect(
        color, Offset(0.5f, 0.5f), Size(size.width - 1f, size.height - 1f), CornerRadius(radius.toPx()),
        style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))),
    )
}
