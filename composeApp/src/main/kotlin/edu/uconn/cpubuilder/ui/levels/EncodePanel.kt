package edu.uconn.cpubuilder.ui.levels

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.uconn.cpubuilder.game.level.EncodeKind
import edu.uconn.cpubuilder.game.level.EncodeTask
import edu.uconn.cpubuilder.game.level.Level
import edu.uconn.cpubuilder.state.SessionEvent
import edu.uconn.cpubuilder.state.SessionState
import edu.uconn.cpubuilder.state.ask
import edu.uconn.cpubuilder.state.fieldBreakdown
import edu.uconn.cpubuilder.ui.theme.BoardFont
import edu.uconn.cpubuilder.ui.theme.Palette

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
    const val MAX_WIDTH = 1000
}

@Composable
fun EncodePanel(level: Level, session: SessionState, send: (SessionEvent) -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.background(Palette.boardBackground), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = EncodePanelLayout.MAX_WIDTH.dp).fillMaxSize().verticalScroll(rememberScrollState())
                .padding(EncodePanelLayout.PAD.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(level.title, color = Palette.text, fontFamily = BoardFont, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(lectureLabel(level.lecture), color = Palette.secondaryText, fontFamily = BoardFont, fontSize = 12.sp)
            Text(level.brief, color = Palette.text, fontFamily = BoardFont, fontSize = 13.sp, lineHeight = 18.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PanelButton(
                    "Show a hint", Modifier.width(140.dp), enabled = session.hintsShown < level.hints.size,
                    height = ContractPanelLayout.SMALL_HEIGHT.dp,
                ) { send(SessionEvent.ShowHint) }
                PanelButton("Contract", Modifier.width(140.dp), height = ContractPanelLayout.SMALL_HEIGHT.dp) {
                    send(SessionEvent.ShowContract)
                }
            }
            for (hint in level.hints.take(session.hintsShown)) {
                Text("Hint: $hint", color = Palette.data, fontFamily = BoardFont, fontSize = 12.sp, lineHeight = 16.sp)
            }
            ReferenceCard()
            for ((index, task) in level.encode.withIndex()) {
                TaskRow(index, task, session.answers[index], session.answerMarks[index], send)
            }
        }
    }
}

@Composable
private fun ReferenceCard() {
    val shape = RoundedCornerShape(6.dp)
    Column(Modifier.fillMaxWidth().border(1.dp, Palette.gridLine, shape).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Instruction formats", color = Palette.control, fontFamily = BoardFont, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Row {
            Box(Modifier.width(36.dp))
            for ((range, bits) in REFERENCE_BIT_RANGES) {
                Text(
                    range, Modifier.weight(bits.toFloat()), Palette.secondaryText,
                    fontFamily = BoardFont, fontSize = 10.sp, textAlign = TextAlign.Center,
                )
            }
        }
        for (format in REFERENCE_FORMATS) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(format.name, Modifier.width(36.dp), Palette.data, fontFamily = BoardFont, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                for ((field, bits) in format.fields) {
                    Box(
                        Modifier.weight(bits.toFloat()).height(26.dp).border(1.dp, Palette.blockStroke),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(field, color = Palette.text, fontFamily = BoardFont, fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskRow(index: Int, task: EncodeTask, answer: String, mark: Boolean?, send: (SessionEvent) -> Unit) {
    val asked = ask(task)
    val shape = RoundedCornerShape(6.dp)
    val field = rememberTextFieldState(answer)
    val current by rememberUpdatedState(answer)
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.collect { if (it != current) send(SessionEvent.EditAnswer(index, it)) }
    }
    LaunchedEffect(answer) { if (field.text.toString() != answer) field.setTextAndPlaceCursorAtEnd(answer) }
    Column(
        Modifier.fillMaxWidth().border(1.dp, Palette.gridLine, shape).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(asked.question, color = Palette.secondaryText, fontFamily = BoardFont, fontSize = 12.sp)
        Text(asked.subject, color = Palette.text, fontFamily = BoardFont, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BasicTextField(
                field,
                Modifier.weight(1f).height(34.dp)
                    .border(1.dp, if (mark == false) Palette.invalid else Palette.blockStroke, RoundedCornerShape(4.dp))
                    .padding(horizontal = 10.dp)
                    .onPreviewKeyEvent {
                        val enter = it.key == Key.Enter && it.type == KeyEventType.KeyDown
                        if (enter) send(SessionEvent.CheckAnswer(index))
                        enter
                    },
                textStyle = TextStyle(color = Palette.text, fontFamily = BoardFont, fontSize = 14.sp),
                lineLimits = TextFieldLineLimits.SingleLine,
                cursorBrush = SolidColor(Palette.data),
                decorator = { inner -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) { inner() } },
            )
            PanelButton("Check", Modifier.width(90.dp), primary = true, height = 34.dp) { send(SessionEvent.CheckAnswer(index)) }
            Mark(mark, Modifier.width(100.dp))
        }
        if (task.kind == EncodeKind.TO_MACHINE) Breakdown(field.text.toString())
    }
}

@Composable
private fun Mark(mark: Boolean?, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val dot = Modifier.size(10.dp)
        when (mark) {
            true -> Box(dot.background(Palette.validTarget, CircleShape))
            false -> Box(dot.background(Palette.invalid, CircleShape))
            null -> Box(dot.border(1.5.dp, Palette.secondaryText, CircleShape))
        }
        val (label, color) = when (mark) {
            true -> "correct" to Palette.validTarget
            false -> "not yet" to Palette.invalid
            null -> "" to Palette.secondaryText
        }
        Text(label, color = color, fontFamily = BoardFont, fontSize = 12.sp)
    }
}

@Composable
private fun Breakdown(text: String) {
    val fields = fieldBreakdown(text)
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        if (fields == null) {
            Text("your fields appear here once you type a number", color = Palette.secondaryText, fontFamily = BoardFont, fontSize = 11.sp)
        } else {
            for ((name, bits) in fields.parts) {
                Column {
                    Text(name, color = Palette.secondaryText, fontFamily = BoardFont, fontSize = 10.sp)
                    Text(bits, color = Palette.data, fontFamily = BoardFont, fontSize = 13.sp)
                }
            }
        }
    }
}
