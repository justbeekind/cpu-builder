package edu.uconn.cpubuilder.ui.dock

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.uconn.cpubuilder.state.TableRowView
import edu.uconn.cpubuilder.state.TableView
import edu.uconn.cpubuilder.ui.WorkbenchLayout
import edu.uconn.cpubuilder.ui.theme.BoardFont
import edu.uconn.cpubuilder.ui.theme.Palette

object ControlTableLayout {
    const val PAD = 10
    const val LABEL_WIDTH = 170
    const val CELL_WIDTH = 100
    const val ROW_HEIGHT = 24
    const val HEADER_HEIGHT = 22
    const val DIVIDER_WIDTH = 16

    private fun labelWidth(view: TableView) = if (view.rows.any { it.label.isNotEmpty() }) LABEL_WIDTH else 0

    /** Centre of a cell, in dp from the window's top left, with the table scrolled to the top. */
    fun cellCenter(view: TableView, row: Int, column: Int, windowHeight: Int): Offset {
        val divider = if (view.inputColumns in 1..column) DIVIDER_WIDTH else 0
        return Offset(
            PAD + labelWidth(view) + column * CELL_WIDTH + divider + CELL_WIDTH / 2f,
            windowHeight - WorkbenchLayout.dockHeight.value + WorkbenchLayout.dockTabHeight.value + PAD +
                HEADER_HEIGHT + row * ROW_HEIGHT + ROW_HEIGHT / 2f,
        )
    }
}

/** A control block's truth table, drawn like the lecture slide. Cells of blank rows cycle when clicked. */
@Composable
fun ControlTableTab(table: TableView, onCycle: (row: Int, column: Int) -> Unit, modifier: Modifier = Modifier) {
    val labelWidth = if (table.rows.any { it.label.isNotEmpty() }) ControlTableLayout.LABEL_WIDTH else 0
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.height(ControlTableLayout.HEADER_HEIGHT.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(labelWidth.dp))
            for ((column, header) in table.headers.withIndex()) {
                if (column == table.inputColumns && column > 0) Divider()
                Text(
                    header, Modifier.width(ControlTableLayout.CELL_WIDTH.dp), Palette.secondaryText,
                    fontFamily = BoardFont, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, softWrap = false,
                )
            }
        }
        for ((index, row) in table.rows.withIndex()) TableRow(row, labelWidth, table.inputColumns) { onCycle(index, it) }
    }
}

@Composable
private fun Divider() {
    Text("|", Modifier.width(ControlTableLayout.DIVIDER_WIDTH.dp), Palette.secondaryText, fontFamily = BoardFont, textAlign = TextAlign.Center)
}

@Composable
private fun TableRow(row: TableRowView, labelWidth: Int, inputColumns: Int, onCycle: (column: Int) -> Unit) {
    val dim = if (row.editable) Palette.text else Palette.secondaryText.copy(alpha = 0.6f)
    Row(Modifier.height(ControlTableLayout.ROW_HEIGHT.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(row.label, Modifier.width(labelWidth.dp), dim, fontFamily = BoardFont, fontSize = 12.sp, maxLines = 1)
        for ((column, text) in row.cells.withIndex()) {
            if (column == inputColumns && column > 0) Divider()
            val editable = row.editable && column >= inputColumns
            val shape = RoundedCornerShape(4.dp)
            Box(
                Modifier.width(ControlTableLayout.CELL_WIDTH.dp).height(ControlTableLayout.ROW_HEIGHT.dp).padding(horizontal = 12.dp, vertical = 2.dp)
                    .then(if (editable) Modifier.border(1.dp, Palette.control, shape).clickable { onCycle(column) } else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                Text(text, color = if (editable) Palette.control else dim, fontFamily = BoardFont, fontSize = 13.sp)
            }
        }
    }
}
