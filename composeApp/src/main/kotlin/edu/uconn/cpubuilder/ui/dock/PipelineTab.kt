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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.uconn.cpubuilder.core.machine.PipelineStatus
import edu.uconn.cpubuilder.core.machine.StageView
import edu.uconn.cpubuilder.state.DiagramRow
import edu.uconn.cpubuilder.state.PipelineDiagram
import edu.uconn.cpubuilder.state.RunState
import edu.uconn.cpubuilder.state.SAME_STAGE
import edu.uconn.cpubuilder.state.describe
import edu.uconn.cpubuilder.state.pipelineDiagram
import edu.uconn.cpubuilder.state.stageContents
import edu.uconn.cpubuilder.ui.theme.BoardFont
import edu.uconn.cpubuilder.ui.theme.Palette

private val LABEL_WIDTH = 200.dp
private val CELL_WIDTH = 46.dp
private val ROW_HEIGHT = 20.dp

@Composable
fun PipelineTab(run: RunState) {
    val status = run.pipeline
    if (status is PipelineStatus.Incomplete) {
        Text(describe(status), color = Palette.invalid, fontFamily = BoardFont, fontSize = 13.sp)
        return
    }
    val program = run.program ?: return
    if (run.stages.isEmpty()) return
    val diagram = remember(run.stages, run.stagesFrom, program) { pipelineDiagram(run.stages, program, run.stagesFrom) }
    val now = remember(run.stages, program) { stageContents(run.stages.last(), program) }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for ((stage, content) in now.withIndex()) {
                val dim = content.second.startsWith("(")
                Text(
                    "${content.first}: ${content.second}",
                    Modifier.weight(1f),
                    if (dim) Palette.secondaryText else Palette.stageColors[stage],
                    fontFamily = BoardFont, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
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
                Text("Cycle", color = Palette.secondaryText, fontFamily = BoardFont, fontSize = 12.sp)
            }
            Row(Modifier.weight(1f).horizontalScroll(horizontal)) {
                for (cycle in 0 until diagram.cycles) {
                    Cell((diagram.firstCycle + cycle + 1).toString(), cycle == current, null, if (cycle == current) Palette.data else Palette.secondaryText, bold = cycle == current)
                }
            }
        }
        Row(Modifier.fillMaxSize().verticalScroll(vertical)) {
            Column(Modifier.width(LABEL_WIDTH)) {
                for (row in rows) {
                    Box(Modifier.height(ROW_HEIGHT).padding(end = 8.dp), contentAlignment = Alignment.CenterStart) {
                        Text(
                            row.label, color = Palette.text, fontFamily = BoardFont, fontSize = 12.sp,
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
                                when {
                                    stage >= 0 -> Palette.stageColors[stage]
                                    text == SAME_STAGE -> Palette.secondaryText.copy(alpha = 0.5f)
                                    else -> Palette.text
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Cell(text: String, highlighted: Boolean, tint: Color?, color: Color, bold: Boolean = false) {
    Box(
        Modifier.width(CELL_WIDTH).height(ROW_HEIGHT)
            .background(if (highlighted) Palette.data.copy(alpha = 0.12f) else Color.Transparent)
            .background(tint ?: Color.Transparent),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, color = color, fontFamily = BoardFont, fontSize = 12.sp, textAlign = TextAlign.Center,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        )
    }
}
