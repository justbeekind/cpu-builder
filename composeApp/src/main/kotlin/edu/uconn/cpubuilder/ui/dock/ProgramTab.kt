package edu.uconn.cpubuilder.ui.dock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.uconn.cpubuilder.state.RunEvent
import edu.uconn.cpubuilder.state.RunState
import edu.uconn.cpubuilder.ui.reportsTextFocus
import edu.uconn.cpubuilder.ui.theme.BoardFont
import edu.uconn.cpubuilder.ui.theme.Palette

@Composable
fun ProgramTab(run: RunState, send: (RunEvent) -> Unit, editable: Boolean = true, label: String? = null, starter: String? = null) {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (label != null) Text(label, color = Palette.secondaryText, fontFamily = BoardFont, fontSize = 12.sp, maxLines = 1)
            if (starter != null) {
                val canReset = run.source != starter
                val color = if (canReset) Palette.text else Palette.secondaryText.copy(alpha = 0.4f)
                Text(
                    "Reset program",
                    Modifier.border(1.dp, color, RoundedCornerShape(4.dp))
                        .clickable(enabled = canReset) { send(RunEvent.LoadProgram(starter)) }
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    color, fontFamily = BoardFont, fontSize = 12.sp, maxLines = 1,
                )
            }
            Editor(run, send, editable, Modifier.weight(1f).fillMaxWidth())
            Column(Modifier.heightIn(max = 48.dp).verticalScroll(rememberScrollState())) {
                for (error in run.assemblyErrors) {
                    Text(
                        "line ${error.line}: ${error.message}",
                        color = Palette.invalid, fontFamily = BoardFont, fontSize = 12.sp,
                    )
                }
            }
        }
        Listing(run, Modifier.weight(1f).fillMaxHeight())
    }
}

@Composable
private fun Editor(run: RunState, send: (RunEvent) -> Unit, editable: Boolean, modifier: Modifier) {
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
        EditorField(field, editable, modifier)
    }
}

@Composable
private fun EditorField(field: TextFieldState, editable: Boolean, modifier: Modifier) {
    BasicTextField(
        field,
        readOnly = !editable,
        modifier = modifier
            .reportsTextFocus()
            .background(Palette.panelBackground)
            .border(1.dp, Palette.blockStroke)
            .padding(6.dp)
            .verticalScroll(rememberScrollState()),
        textStyle = TextStyle(fontFamily = BoardFont, fontSize = 12.sp, color = Palette.text),
        cursorBrush = SolidColor(Palette.text),
    )
}

@Composable
private fun Listing(run: RunState, modifier: Modifier) {
    val pc = run.machine.pc
    Column(
        modifier.background(Palette.panelBackground).border(1.dp, Palette.blockStroke).verticalScroll(rememberScrollState()),
    ) {
        for (word in run.program?.words.orEmpty()) {
            val current = word.address == pc
            Row(
                Modifier.fillMaxWidth()
                    .background(if (current) Palette.data.copy(alpha = 0.25f) else Palette.panelBackground)
                    .padding(horizontal = 8.dp, vertical = 1.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val color = if (current) Palette.text else Palette.secondaryText
                Text("0x%04X".format(word.address), Modifier.width(52.dp), color, fontFamily = BoardFont, fontSize = 12.sp)
                Text("%08X".format(word.word), Modifier.width(76.dp), color, fontFamily = BoardFont, fontSize = 12.sp)
                Text(word.source.trim(), color = Palette.text, fontFamily = BoardFont, fontSize = 12.sp, maxLines = 1)
            }
        }
    }
}
