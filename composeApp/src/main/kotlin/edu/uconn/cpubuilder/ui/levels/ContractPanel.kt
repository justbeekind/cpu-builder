package edu.uconn.cpubuilder.ui.levels

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.uconn.cpubuilder.game.bench.Verdict
import edu.uconn.cpubuilder.game.level.Level
import edu.uconn.cpubuilder.state.SessionEvent
import edu.uconn.cpubuilder.state.SessionState
import edu.uconn.cpubuilder.state.describe
import edu.uconn.cpubuilder.state.testMarks
import edu.uconn.cpubuilder.ui.theme.BoardFont
import edu.uconn.cpubuilder.ui.theme.Palette

object ContractPanelLayout {
    const val WIDTH = 300
    private const val PAD = 12
    private const val GAP = 8
    private const val RUN_HEIGHT = 36
    const val SMALL_HEIGHT = 28
    private const val SMALL_WIDTH = (WIDTH - 2 * PAD - GAP) / 2

    /** Distance from the panel's bottom edge to the middle of the "Run tests" button. */
    const val RUN_TESTS_FROM_BOTTOM = PAD + SMALL_HEIGHT + GAP + RUN_HEIGHT / 2f

    /** Distance from the panel's bottom edge to the middle of the hint and contract buttons. */
    const val SMALL_FROM_BOTTOM = PAD + SMALL_HEIGHT / 2f

    /** Distances from the panel's left edge to the middle of each button. */
    const val RUN_TESTS_X = WIDTH / 2f
    const val HINT_X = PAD + SMALL_WIDTH / 2f
    const val CONTRACT_X = PAD + SMALL_WIDTH + GAP + SMALL_WIDTH / 2f

    val padding = PAD.dp
    val gap = GAP.dp
    val runHeight = RUN_HEIGHT.dp
    val smallWidth = SMALL_WIDTH.dp
}

@Composable
fun ContractPanel(level: Level, session: SessionState, send: (SessionEvent) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.width(ContractPanelLayout.WIDTH.dp).fillMaxHeight().background(Palette.panelBackground)
            .border(1.dp, Palette.gridLine),
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(level.title, color = Palette.text, fontFamily = BoardFont, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(lectureLabel(level.lecture), color = Palette.secondaryText, fontFamily = BoardFont, fontSize = 12.sp)
            Text(level.brief, color = Palette.text, fontFamily = BoardFont, fontSize = 12.sp, lineHeight = 16.sp)
            Text("Tests", color = Palette.control, fontFamily = BoardFont, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            val marks = testMarks(level, session.verdict)
            for ((i, test) in level.tests.withIndex()) TestRow(test.name, i == session.selectedTest, marks[i]) {
                send(SessionEvent.SelectTest(i))
            }
            session.verdict?.let { VerdictText(it, level) }
            for (hint in level.hints.take(session.hintsShown)) {
                Text("Hint: $hint", color = Palette.data, fontFamily = BoardFont, fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
        Column(Modifier.padding(ContractPanelLayout.padding), verticalArrangement = Arrangement.spacedBy(ContractPanelLayout.gap)) {
            PanelButton("Run tests", Modifier.fillMaxWidth(), primary = true) { send(SessionEvent.RunTests) }
            Row(horizontalArrangement = Arrangement.spacedBy(ContractPanelLayout.gap)) {
                PanelButton(
                    "Show a hint", Modifier.width(ContractPanelLayout.smallWidth),
                    enabled = session.hintsShown < level.hints.size, height = ContractPanelLayout.SMALL_HEIGHT.dp,
                ) { send(SessionEvent.ShowHint) }
                PanelButton("Contract", Modifier.width(ContractPanelLayout.smallWidth), height = ContractPanelLayout.SMALL_HEIGHT.dp) {
                    send(SessionEvent.ShowContract)
                }
            }
        }
    }
}

@Composable
private fun TestRow(name: String, selected: Boolean, passed: Boolean?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(4.dp)
    Row(
        Modifier.fillMaxWidth()
            .background(if (selected) Palette.data.copy(alpha = 0.15f) else Palette.panelBackground, shape)
            .border(1.dp, if (selected) Palette.data else Palette.gridLine, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val dot = Modifier.size(10.dp)
        when (passed) {
            true -> Box(dot.background(Palette.validTarget, CircleShape))
            false -> Box(dot.background(Palette.invalid, CircleShape))
            null -> Box(dot.border(1.5.dp, Palette.secondaryText, CircleShape))
        }
        Text(name, color = Palette.text, fontFamily = BoardFont, fontSize = 12.sp, maxLines = 2)
    }
}

@Composable
private fun VerdictText(verdict: Verdict, level: Level) {
    Text(
        describe(verdict, level),
        color = if (verdict is Verdict.Pass) Palette.validTarget else Palette.invalid,
        fontFamily = BoardFont, fontSize = 12.sp, lineHeight = 16.sp,
    )
}
