package edu.uconn.cpubuilder.ui.dock

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.uconn.cpubuilder.core.machine.PipelineStatus
import edu.uconn.cpubuilder.core.machine.StageView
import edu.uconn.cpubuilder.state.PipelineDiagram
import edu.uconn.cpubuilder.state.RunState
import edu.uconn.cpubuilder.state.SAME_STAGE
import edu.uconn.cpubuilder.state.describe
import edu.uconn.cpubuilder.state.pipelineDiagram
import edu.uconn.cpubuilder.state.stageContents
import edu.uconn.cpubuilder.ui.theme.Palette
import edu.uconn.cpubuilder.ui.theme.ScrollIndicator
import edu.uconn.cpubuilder.ui.theme.SectionLabel
import edu.uconn.cpubuilder.ui.theme.Type

private val LABEL_WIDTH = 200.dp
private val CELL_WIDTH = 46.dp
private val ROW_HEIGHT = 20.dp

/** Each stage's line of the summary above the grid is as wide as its text, up to this; the lines start at the left edge. */
private val SUMMARY_MAX_WIDTH = 190.dp

@Composable
fun PipelineTab(run: RunState) {
    val status = run.pipeline
    if (status is PipelineStatus.Incomplete) {
        Text(describe(status), Modifier.fillMaxSize().background(Palette.bgWell).padding(14.dp), Palette.invalid, style = Type.body)
        return
    }
    val program = run.program ?: return
    if (run.stages.isEmpty()) return
    val diagram = remember(run.stages, run.stagesFrom, program) { pipelineDiagram(run.stages, program, run.stagesFrom) }
    val now = remember(run.stages, program) { stageContents(run.stages.last(), program) }

    Column(Modifier.fillMaxSize().background(Palette.bgWell).padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            for ((stage, content) in now.withIndex()) {
                val dim = content.second.startsWith("(")
                Text(
                    "${content.first}: ${content.second}",
                    Modifier.widthIn(max = SUMMARY_MAX_WIDTH),
                    if (dim) Palette.textDim else Palette.stageColors[stage],
                    style = Type.body, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Grid(diagram, run.cycle - diagram.firstCycle)
    }
}

@Composable
private fun Grid(diagram: PipelineDiagram, current: Int) {
    val rows = diagram.rows
    val horizontal = rememberScrollState()
    val vertical = rememberScrollState()
    var viewportPx by remember { mutableIntStateOf(0) }
    val cellPx = with(LocalDensity.current) { CELL_WIDTH.roundToPx() }

    LaunchedEffect(current, viewportPx, horizontal.maxValue) {
        val start = current * cellPx
        val end = start + cellPx
        when {
            end > horizontal.value + viewportPx -> horizontal.scrollTo(end - viewportPx)
            start < horizontal.value -> horizontal.scrollTo(start)
        }
    }
    LaunchedEffect(rows.size, vertical.maxValue) { vertical.scrollTo(vertical.maxValue) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(ROW_HEIGHT)) {
            Box(Modifier.width(LABEL_WIDTH).height(ROW_HEIGHT), contentAlignment = Alignment.CenterStart) {
                SectionLabel("Cycle")
            }
            Row(Modifier.weight(1f).horizontalScroll(horizontal)) {
                for (cycle in 0 until diagram.cycles) {
                    Cell((diagram.firstCycle + cycle + 1).toString(), cycle == current, null, if (cycle == current) Palette.data else Palette.textDim, bold = cycle == current)
                }
            }
        }
        Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize().verticalScroll(vertical)) {
            Column(Modifier.width(LABEL_WIDTH)) {
                for (row in rows) {
                    Box(Modifier.height(ROW_HEIGHT).padding(end = 8.dp), contentAlignment = Alignment.CenterStart) {
                        Text(
                            row.label, color = Palette.text, style = Type.body,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Column(Modifier.weight(1f).horizontalScroll(horizontal).onSizeChanged { viewportPx = it.width }) {
                for (row in rows) {
                    Row {
                        for ((cycle, text) in row.cells.withIndex()) {
                            val stage = StageView.NAMES.indexOf(text)
                            Cell(
                                text, cycle == current, if (stage >= 0) Palette.stageTints[stage] else null,
                                if (text == SAME_STAGE) Palette.textDim else Palette.text,
                            )
                        }
                    }
                }
            }
        }
        ScrollIndicator(vertical, Modifier.align(Alignment.CenterEnd))
        }
    }
}

@Composable
private fun Cell(text: String, highlighted: Boolean, tint: Color?, color: Color, bold: Boolean = false) {
    Box(
        Modifier.width(CELL_WIDTH).height(ROW_HEIGHT)
            .background(if (highlighted) Palette.dataWash else Color.Transparent)
            .background(tint ?: Color.Transparent)
            .drawBehind {
                drawLine(Palette.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                drawLine(Palette.line, Offset(size.width, 0f), Offset(size.width, size.height), 1.dp.toPx())
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, color = color, style = if (bold) Type.bodyStrong else Type.body, textAlign = TextAlign.Center,
        )
    }
}
