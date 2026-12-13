package edu.uconn.cpubuilder.ui.dock

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.insert
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.uconn.cpubuilder.state.RunEvent
import edu.uconn.cpubuilder.state.FailurePoint
import edu.uconn.cpubuilder.state.RunState
import edu.uconn.cpubuilder.ui.reportsTextFocus
import edu.uconn.cpubuilder.ui.theme.ControlButton
import edu.uconn.cpubuilder.ui.theme.HLine
import edu.uconn.cpubuilder.ui.theme.Palette
import edu.uconn.cpubuilder.ui.theme.ScrollColumn
import edu.uconn.cpubuilder.ui.theme.ScrollIndicator
import edu.uconn.cpubuilder.ui.theme.SectionLabel
import edu.uconn.cpubuilder.ui.theme.Type
import edu.uconn.cpubuilder.ui.theme.VLine
import edu.uconn.cpubuilder.ui.theme.scrollFades

private val EditorStyle = Type.editor.copy(color = Palette.text)

private val SyntaxColors = mapOf(
    AsmTokenKind.LABEL to Palette.control,
    AsmTokenKind.MNEMONIC to Palette.dataText,
    AsmTokenKind.COMMENT to Palette.textDim,
)

private const val MESSAGE_INDENT = "  "

/** Where the editor shows what: error text goes under its line, so the gutter keeps a blank row there. */
private fun lineStarts(text: String): List<Int> {
    val starts = mutableListOf(0)
    text.forEachIndexed { i, c -> if (c == '\n') starts += i + 1 }
    return starts
}

private fun syntaxTransformation(errors: Map<Int, String>) = OutputTransformation {
    val text = asCharSequence().toString()
    val starts = lineStarts(text)
    fun lineEnd(line: Int) = if (line < starts.size) starts[line] - 1 else text.length
    val inserts = errors.filterKeys { it in 1..starts.size }.toSortedMap().map { (line, message) ->
        Triple(lineEnd(line), "\n$MESSAGE_INDENT$message", line)
    }
    fun shifted(offset: Int) = offset + inserts.filter { it.first < offset }.sumOf { it.second.length }
    for ((at, message, _) in inserts.asReversed()) insert(at, message)
    val errorLines = errors.keys
    for (token in tokenizeAsm(text)) {
        val line = starts.indexOfLast { it <= token.start } + 1
        if (line in errorLines) continue
        addStyle(SpanStyle(color = SyntaxColors.getValue(token.kind)), shifted(token.start), shifted(token.end))
    }
    for ((at, message, line) in inserts) {
        val start = starts[line - 1]
        val code = text.substring(start, at).substringBefore('#')
        val from = start + code.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
        val to = start + code.trimEnd().length
        if (to > from) addStyle(SpanStyle(color = Palette.invalid, textDecoration = TextDecoration.Underline), shifted(from), shifted(to))
        addStyle(Type.caption.toSpanStyle().copy(color = Palette.invalid), shifted(at), shifted(at) + message.length)
    }
}

@Composable
fun ProgramTab(
    run: RunState,
    send: (RunEvent) -> Unit,
    editable: Boolean = true,
    label: String? = null,
    starter: String? = null,
    failure: FailurePoint? = null,
) {
    val stale = run.assemblyErrors.isNotEmpty()
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxHeight().background(Palette.bgWell)) {
            if (label != null || starter != null) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (label != null) Text(label, Modifier.weight(1f), Palette.textDim, style = Type.caption, maxLines = 1)
                    else Box(Modifier.weight(1f))
                    if (starter != null) ControlButton("Reset program", run.source != starter, { send(RunEvent.ResetProgram(starter)) })
                }
            }
            val currentLine = if (stale) null else run.program?.words?.firstOrNull { it.address == run.machine.pc }?.line
            Editor(run, send, editable, currentLine, failure?.line, Modifier.weight(1f).fillMaxWidth())
        }
        VLine()
        Listing(run, failure?.address, Modifier.weight(1f).fillMaxHeight())
    }
}

@Composable
private fun Editor(run: RunState, send: (RunEvent) -> Unit, editable: Boolean, currentLine: Int?, failLine: Int?, modifier: Modifier) {
    key(run.programVersion) {
        val field = rememberTextFieldState(run.source)
        val currentSend by rememberUpdatedState(send)
        LaunchedEffect(field) {
            var lastSent = field.text.toString()
            snapshotFlow { field.text.toString() }.collect { text ->
                if (text != lastSent) {
                    lastSent = text
                    currentSend(RunEvent.EditProgram(text))
                }
            }
        }
        val errors = run.assemblyErrors.groupBy { it.line }.mapValues { it.value.first().message }
        EditorField(field, editable, currentLine, failLine, errors, modifier)
    }
}

@Composable
private fun EditorField(field: TextFieldState, editable: Boolean, currentLine: Int?, failLine: Int?, errors: Map<Int, String>, modifier: Modifier) {
    val lineHeight = with(LocalDensity.current) { Type.editor.lineHeight.toDp() }
    val lines = field.text.count { it == '\n' } + 1
    val vertical = rememberScrollState()
    Box(modifier) {
    Box(Modifier.fillMaxSize().scrollFades(vertical, Palette.bgWell).verticalScroll(vertical).padding(vertical = 12.dp)) {
        if (currentLine != null) {
            Box(Modifier.fillMaxWidth().height(lineHeight).offset(y = lineHeight * (currentLine - 1)).currentRow())
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
            Text(gutter(lines, failLine, errors.keys), color = Palette.textGutter, style = EditorStyle, softWrap = false)
            Box(Modifier.padding(start = 12.dp).weight(1f).horizontalScroll(rememberScrollState())) {
                BasicTextField(
                    field,
                    readOnly = !editable,
                    modifier = Modifier.fillMaxWidth().reportsTextFocus(),
                    textStyle = EditorStyle,
                    cursorBrush = SolidColor(Palette.text),
                    outputTransformation = remember(errors) { syntaxTransformation(errors) },
                )
            }
        }
    }
    ScrollIndicator(vertical, Modifier.align(Alignment.CenterEnd).padding(end = 2.dp))
    }
}

/** Line numbers; an error line's number is invalid red and followed by a blank row for its message, a failing instruction gets a dot in front. */
private fun gutter(lines: Int, failLine: Int?, errorLines: Set<Int>): AnnotatedString = buildAnnotatedString {
    for (line in 1..lines) {
        if (line > 1) append("\n")
        if (line == failLine) withStyle(SpanStyle(color = Palette.invalid)) { append("●") } else append(" ")
        if (line in errorLines) withStyle(SpanStyle(color = Palette.invalid)) { append("%3d".format(line)) } else append("%3d".format(line))
        if (line in errorLines) append("\n")
    }
}

@Composable
private fun Listing(run: RunState, failAddress: Int?, modifier: Modifier) {
    val pc = run.machine.pc
    val stale = run.assemblyErrors.isNotEmpty()
    Column(modifier.background(Palette.bgWell).padding(top = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(18.dp), verticalAlignment = Alignment.CenterVertically) {
            if (stale) {
                Text(
                    "NOT ASSEMBLED: showing the last program that assembled", color = Palette.textDisabled,
                    style = Type.caption, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            } else {
                Box(Modifier.weight(0.05f))
                SectionLabel("ADDR", Modifier.weight(0.15f))
                SectionLabel("WORD", Modifier.weight(0.20f))
                SectionLabel("INSTRUCTION", Modifier.weight(0.60f))
            }
        }
        HLine(Modifier.padding(horizontal = 14.dp))
        ScrollColumn(Modifier.fillMaxSize(), fade = Palette.bgWell) {
            for (word in run.program?.words.orEmpty()) {
                val current = word.address == pc && !stale
                val failed = word.address == failAddress && !stale
                val color = if (stale) Palette.textDisabled else if (current) Palette.text else Palette.textDim
                val weight = if (current) FontWeight.SemiBold else FontWeight.Normal
                Row(
                    Modifier.fillMaxWidth().height(22.dp).then(if (current) Modifier.currentRow() else Modifier)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(0.05f)) { if (failed) FailureDot() else if (current) Marker() }
                    Text("0x%04X".format(word.address), Modifier.weight(0.15f), color, style = Type.body, fontWeight = weight)
                    Text("%08X".format(word.word), Modifier.weight(0.20f), color, style = Type.body, fontWeight = weight)
                    Text(
                        word.source.trim(), Modifier.weight(0.60f), if (stale) Palette.textDisabled else Palette.text,
                        style = Type.body, fontWeight = weight, maxLines = 1,
                    )
                }
            }
        }
    }
}

/** The row being executed: the bgCurrent fill plus a 2 dp data bar on its left edge, so the row does not rest on a 1.2:1 fill alone. */
private fun Modifier.currentRow(): Modifier = background(Palette.bgCurrent).drawBehind {
    drawRect(Palette.data, size = Size(2.dp.toPx(), size.height))
}

@Composable
private fun Marker() {
    Canvas(Modifier.size(8.dp, 10.dp)) {
        drawPath(
            Path().apply { moveTo(0f, 0f); lineTo(size.width, size.height / 2); lineTo(0f, size.height); close() },
            Palette.data,
        )
    }
}

@Composable
private fun FailureDot() {
    Canvas(Modifier.size(8.dp).semantics { contentDescription = "Failing instruction" }) { drawCircle(Palette.invalid) }
}
