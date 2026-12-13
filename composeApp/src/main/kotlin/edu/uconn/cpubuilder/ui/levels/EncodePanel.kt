package edu.uconn.cpubuilder.ui.levels

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import edu.uconn.cpubuilder.game.level.EncodeKind
import edu.uconn.cpubuilder.game.level.EncodeTask
import edu.uconn.cpubuilder.game.level.Level
import edu.uconn.cpubuilder.state.SessionEvent
import edu.uconn.cpubuilder.state.SessionState
import edu.uconn.cpubuilder.state.ask
import edu.uconn.cpubuilder.state.explain
import edu.uconn.cpubuilder.state.fieldBreakdown
import edu.uconn.cpubuilder.ui.reportsTextFocus
import edu.uconn.cpubuilder.ui.theme.ControlButton
import edu.uconn.cpubuilder.ui.theme.Corner
import edu.uconn.cpubuilder.ui.theme.HLine
import edu.uconn.cpubuilder.ui.theme.Palette
import edu.uconn.cpubuilder.ui.theme.ScrollColumn
import edu.uconn.cpubuilder.ui.theme.SectionLabel
import edu.uconn.cpubuilder.ui.theme.Type
import edu.uconn.cpubuilder.ui.theme.interactive
import edu.uconn.cpubuilder.ui.theme.rememberInteractionState
import kotlinx.coroutines.flow.drop

/** One format of the reference card: a name and its fields, each with the number of instruction bits it covers. */
data class ReferenceFormat(val name: String, val fields: List<Pair<String, Int>>)

val REFERENCE_BIT_RANGES = listOf("31-25" to 7, "24-20" to 5, "19-15" to 5, "14-12" to 3, "11-7" to 5, "6-0" to 7)

val REFERENCE_FORMATS = listOf(
    ReferenceFormat("R", listOf("funct7" to 7, "rs2" to 5, "rs1" to 5, "funct3" to 3, "rd" to 5, "opcode" to 7)),
    ReferenceFormat("I", listOf("imm[11:0]" to 12, "rs1" to 5, "funct3" to 3, "rd" to 5, "opcode" to 7)),
    ReferenceFormat("S", listOf("imm[11:5]" to 7, "rs2" to 5, "rs1" to 5, "funct3" to 3, "imm[4:0]" to 5, "opcode" to 7)),
    ReferenceFormat("SB", listOf("imm[12|10:5]" to 7, "rs2" to 5, "rs1" to 5, "funct3" to 3, "imm[4:1|11]" to 5, "opcode" to 7)),
    ReferenceFormat("U", listOf("imm[31:12]" to 20, "rd" to 5, "opcode" to 7)),
    ReferenceFormat("UJ", listOf("imm[20|10:1|11|19:12]" to 20, "rd" to 5, "opcode" to 7)),
)

object EncodePanelLayout {
    const val PAD = 24
    const val MAX_WIDTH = 1280

    /** From this window width the format reference sits beside the tasks; below it the reference is pinned above them. */
    const val TWO_COLUMNS_FROM = 1100
    const val REFERENCE_WIDTH = 600

    /** Below this window height the pinned reference starts folded and the margins shrink. */
    const val FORMATS_OPEN_FROM = 700
}

@Composable
fun EncodePanel(level: Level, session: SessionState, send: (SessionEvent) -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.background(Palette.bgWindow), contentAlignment = Alignment.TopCenter) {
        val twoColumns = maxWidth >= EncodePanelLayout.TWO_COLUMNS_FROM.dp
        val roomy = maxHeight >= EncodePanelLayout.FORMATS_OPEN_FROM.dp
        var formatsOpen by remember { mutableStateOf(roomy) }
        val correct = session.answerMarks.count { it == true }
        Column(
            Modifier.widthIn(max = EncodePanelLayout.MAX_WIDTH.dp).fillMaxWidth().padding(if (roomy) EncodePanelLayout.PAD.dp else 12.dp)
                .background(Palette.bgPanel).border(1.dp, Palette.line).padding(if (roomy) 20.dp else 14.dp),
        ) {
            if (twoColumns) {
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    ScrollColumn(
                        Modifier.weight(1f),
                        contentModifier = Modifier.padding(end = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        fillHeight = false,
                    ) {
                        Title(level, correct)
                        Tasks(level, session, send)
                    }
                    ReferenceCard(Modifier.width(EncodePanelLayout.REFERENCE_WIDTH.dp))
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Title(level, correct, Modifier.weight(1f))
                    FormatsToggle(formatsOpen) { formatsOpen = !formatsOpen }
                }
                if (formatsOpen) ReferenceCard(Modifier.padding(top = 12.dp))
                ScrollColumn(
                    Modifier.weight(1f, fill = false).fillMaxWidth().padding(top = 12.dp),
                    contentModifier = Modifier.padding(end = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    fillHeight = false,
                ) {
                    Tasks(level, session, send)
                }
            }
        }
    }
}

@Composable
private fun FormatsToggle(open: Boolean, onToggle: () -> Unit) {
    val state = rememberInteractionState()
    Row(
        Modifier.height(28.dp).interactive(state, onToggle, Corner.Control.radius, selected = open)
            .background(state.fill(Color.Transparent), Corner.Control.shape).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(if (open) "▾" else "▸", color = Palette.textDim, style = Type.control)
        Text("Formats", color = Palette.dataText, style = Type.control)
    }
}

@Composable
private fun Title(level: Level, correct: Int, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(level.title, color = Palette.text, style = Type.heading)
            Text(lectureLabel(level.lecture), color = Palette.textDim, style = Type.caption)
        }
        Text(
            "$correct of ${level.encode.size} correct", Modifier.padding(top = 3.dp),
            color = if (correct == level.encode.size) Palette.valid else Palette.textDim, style = Type.control, maxLines = 1,
        )
    }
}

@Composable
private fun Tasks(level: Level, session: SessionState, send: (SessionEvent) -> Unit) {
    Text(level.brief, color = Palette.text, style = Type.prose)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val more = session.hintsShown < level.hints.size
        ControlButton(
            if (more) "Show a hint (${session.hintsShown + 1} of ${level.hints.size})" else "All hints shown", more, { send(SessionEvent.ShowHint) },
            width = 180.dp,
        )
        ControlButton("Contract", true, { send(SessionEvent.ShowContract) }, width = 140.dp)
    }
    for (hint in level.hints.take(session.hintsShown)) {
        Text("Hint: $hint", color = Palette.textSoft, style = Type.note)
    }
    for ((index, task) in level.encode.withIndex()) {
        TaskRow(index, task, session.answers[index], session.answerMarks[index], send)
    }
}

@Composable
private fun ReferenceCard(modifier: Modifier = Modifier) {
    val shape = Corner.Well.shape
    Column(
        modifier.fillMaxWidth().background(Palette.bgWell, shape).border(1.dp, Palette.line, shape).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SectionLabel("Instruction formats", Modifier.padding(bottom = 4.dp))
        Row {
            Box(Modifier.width(36.dp))
            for ((range, bits) in REFERENCE_BIT_RANGES) {
                Text(
                    range, Modifier.weight(bits.toFloat()), Palette.textDim,
                    style = Type.caption, textAlign = TextAlign.Center,
                )
            }
        }
        for (format in REFERENCE_FORMATS) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(format.name, Modifier.width(36.dp), Palette.dataText, style = Type.controlStrong)
                FieldCells(format.fields, Modifier.weight(1f))
            }
        }
    }
}

/**
 * The widths of cells that split [total] pixels in proportion to [bits], except that none is narrower than its entry in [mins]:
 * a cell that would be goes to its minimum and the others share what is left in proportion.
 */
fun fieldWidths(total: Int, bits: List<Int>, mins: List<Int>): List<Int> {
    val widths = MutableList(bits.size) { 0 }
    val fixed = BooleanArray(bits.size)
    while (true) {
        val free = bits.indices.filter { !fixed[it] }
        val room = total - bits.indices.filter { fixed[it] }.sumOf { mins[it] }
        val share = free.sumOf { bits[it] }
        val short = free.filter { room.toLong() * bits[it] < mins[it].toLong() * share }
        if (short.isEmpty()) {
            free.forEach { widths[it] = (room.toLong() * bits[it] / share).toInt() }
            break
        }
        short.forEach { fixed[it] = true; widths[it] = mins[it] }
        if (free.size == short.size) break
    }
    return widths
}

/** One format's fields in a row: each cell is as wide as its bits call for, or as its text plus 6 dp each side if that is more. */
@Composable
private fun FieldCells(fields: List<Pair<String, Int>>, modifier: Modifier) {
    Layout(
        {
            for ((field, _) in fields) {
                Box(Modifier.border(1.dp, Palette.lineStrong).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
                    Text(field, color = Palette.text, style = Type.caption, maxLines = 1)
                }
            }
        },
        modifier,
    ) { measurables, constraints ->
        val widths = fieldWidths(constraints.maxWidth, fields.map { it.second }, measurables.map { it.minIntrinsicWidth(Constraints.Infinity) })
        val height = 26.dp.roundToPx()
        val cells = measurables.mapIndexed { i, cell -> cell.measure(Constraints.fixed(widths[i], height)) }
        layout(constraints.maxWidth, height) {
            var x = 0
            for (cell in cells) {
                cell.placeRelative(x, 0)
                x += cell.width
            }
        }
    }
}

@Composable
private fun TaskRow(index: Int, task: EncodeTask, answer: String, mark: Boolean?, send: (SessionEvent) -> Unit) {
    val asked = ask(task)
    val shape = Corner.Well.shape
    val field = rememberTextFieldState(answer)
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.drop(1).collect { send(SessionEvent.EditAnswer(index, it)) }
    }
    HLine()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(asked.question, color = Palette.textDim, style = Type.caption)
        Text(asked.subject, color = Palette.text, style = Type.value.copy(fontWeight = FontWeight.SemiBold))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BasicTextField(
                field,
                Modifier.weight(1f).height(30.dp)
                    .background(Palette.bgWell, shape)
                    .border(1.dp, if (mark == false) Palette.invalid else if (focused) Palette.data else Palette.lineStrong, shape)
                    .padding(horizontal = 10.dp)
                    .reportsTextFocus()
                    .onPreviewKeyEvent {
                        val enter = it.key == Key.Enter && it.type == KeyEventType.KeyDown
                        if (enter) send(SessionEvent.CheckAnswer(index))
                        enter
                    },
                textStyle = Type.body.copy(color = Palette.text),
                lineLimits = TextFieldLineLimits.SingleLine,
                cursorBrush = SolidColor(Palette.data),
                interactionSource = interaction,
                decorator = { inner -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) { inner() } },
            )
            ControlButton("Check", true, { send(SessionEvent.CheckAnswer(index)) }, width = 90.dp, height = 30.dp)
            Mark(mark, Modifier.width(100.dp))
        }
        val feedback = if (mark == false) explain(task, answer) else null
        if (feedback != null) Text(feedback.message, color = Palette.invalid, style = Type.caption)
        if (task.kind == EncodeKind.TO_MACHINE) Breakdown(field.text.toString(), feedback?.field)
    }
}

@Composable
private fun Mark(mark: Boolean?, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ResultMark(mark)
        val (label, color) = when (mark) {
            true -> "correct" to Palette.valid
            false -> "incorrect" to Palette.invalid
            null -> "" to Palette.textDim
        }
        Text(label, color = color, style = Type.caption)
    }
}

@Composable
private fun Breakdown(text: String, wrongField: String?) {
    val fields = fieldBreakdown(text)
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        if (fields == null) {
            Text("your fields appear here once you type a number", color = Palette.textDim, style = Type.caption)
        } else {
            for ((name, bits) in fields.parts) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SectionLabel(name, color = if (name == wrongField) Palette.invalid else Palette.textDim, verbatim = true)
                    Text(
                        bits, color = if (name == wrongField) Palette.invalid else Palette.dataText, style = Type.body,
                        textDecoration = if (name == wrongField) TextDecoration.Underline else null,
                    )
                }
            }
        }
    }
}
