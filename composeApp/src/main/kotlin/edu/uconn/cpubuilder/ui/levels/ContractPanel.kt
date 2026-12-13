package edu.uconn.cpubuilder.ui.levels

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import edu.uconn.cpubuilder.game.bench.Verdict
import edu.uconn.cpubuilder.game.level.Level
import edu.uconn.cpubuilder.state.SessionEvent
import edu.uconn.cpubuilder.state.SessionState
import edu.uconn.cpubuilder.state.VerdictView
import edu.uconn.cpubuilder.state.limitLines
import edu.uconn.cpubuilder.state.testMarks
import edu.uconn.cpubuilder.ui.theme.ControlButton
import edu.uconn.cpubuilder.ui.theme.ControlStyle
import edu.uconn.cpubuilder.ui.theme.Corner
import edu.uconn.cpubuilder.ui.theme.Palette
import edu.uconn.cpubuilder.ui.theme.ScrollColumn
import edu.uconn.cpubuilder.ui.theme.SectionLabel
import edu.uconn.cpubuilder.ui.theme.Type
import edu.uconn.cpubuilder.ui.theme.interactive
import edu.uconn.cpubuilder.ui.theme.rememberInteractionState

object ContractPanelLayout {
    const val WIDTH = 300
    const val NARROW_WIDTH = 280
    const val NARROW_BELOW = 1100

    /** 260 dp when the window is narrower than 1100 dp, otherwise 300. */
    fun widthFor(windowWidth: Float): Int = if (windowWidth < NARROW_BELOW) NARROW_WIDTH else WIDTH
    private const val PAD = 12
    private const val GAP = 8
    private const val RUN_HEIGHT = 32
    const val SMALL_HEIGHT = 28

    /** The Contract button's width; the hint button takes the rest of the row, which fits "Show a hint (1 of 2)". */
    const val CONTRACT_BUTTON_WIDTH = 84
    private const val HINT_WIDTH = WIDTH - 2 * PAD - GAP - CONTRACT_BUTTON_WIDTH

    /** The brief is cut to this many lines on a short window, with a button to show it all. */
    const val SHORT_BRIEF_LINES = 4

    /** Distance from the panel's bottom edge to the middle of the "Run tests" button. */
    const val RUN_TESTS_FROM_BOTTOM = PAD + SMALL_HEIGHT + GAP + RUN_HEIGHT / 2f

    /** Distance from the panel's bottom edge to the middle of the hint and contract buttons. */
    const val SMALL_FROM_BOTTOM = PAD + SMALL_HEIGHT / 2f

    /** Distances from the panel's left edge to the middle of each button. */
    const val RUN_TESTS_X = WIDTH / 2f
    const val HINT_X = PAD + HINT_WIDTH / 2f
    const val CONTRACT_X = PAD + HINT_WIDTH + GAP + CONTRACT_BUTTON_WIDTH / 2f

    val padding = PAD.dp
    val gap = GAP.dp
    val runHeight = RUN_HEIGHT.dp

    fun hintWidthFor(panelWidth: Int) = (panelWidth - 2 * PAD - GAP - CONTRACT_BUTTON_WIDTH).dp
}

@Composable
fun ContractPanel(
    level: Level,
    session: SessionState,
    send: (SessionEvent) -> Unit,
    modifier: Modifier = Modifier,
    width: Int = ContractPanelLayout.WIDTH,
    /** The length of the player's program and the blocks on the board, for the live counts under Limits. */
    instructions: Int = 0,
    parts: Int = 0,
    /** False while the program does not assemble. */
    canRunTests: Boolean = true,
    /** The level is solved and its results card is closed: "Next level" becomes the main button and "Run tests" an outline. */
    offerNext: Boolean = false,
    onNext: () -> Unit = {},
    /** A short window: the brief is cut to [ContractPanelLayout.SHORT_BRIEF_LINES] lines until "Show all". */
    compact: Boolean = false,
) {
    val scroll = rememberScrollState()
    val verdictInView = remember { BringIntoViewRequester() }
    LaunchedEffect(session.result) {
        if (session.result != null) {
            withFrameNanos { }
            verdictInView.bringIntoView()
        }
    }
    Column(
        modifier.width(width.dp).fillMaxHeight().background(Palette.bgPanel)
            .drawBehind { drawRect(Palette.line, size = Size(1.dp.toPx(), size.height)) },
    ) {
        ScrollColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = scroll,
            contentModifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(level.title, color = Palette.text, style = Type.heading)
            Text(lectureLabel(level.lecture), color = Palette.textDim, style = Type.caption)
            Brief(level.brief, compact)
            val limits = limitLines(level, instructions, parts)
            if (limits.isNotEmpty()) {
                SectionLabel("Limits", Modifier.padding(top = 6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (limit in limits) {
                        Text(
                            buildAnnotatedString {
                                withStyle(SpanStyle(color = Palette.textDim)) { append(limit.name + " ") }
                                withStyle(SpanStyle(color = if (limit.over) Palette.invalid else Palette.text)) { append(limit.value) }
                            },
                            style = Type.note,
                        )
                    }
                }
            }
            SectionLabel("Tests", Modifier.padding(top = 6.dp))
            val marks = testMarks(level, session.result?.verdict)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for ((i, test) in level.tests.withIndex()) TestRow(test.name, i == session.selectedTest, marks[i]) {
                    send(SessionEvent.SelectTest(i))
                }
            }
            session.result?.let { VerdictText(it, Modifier.bringIntoViewRequester(verdictInView)) { send(SessionEvent.ShowFailure) } }
            for (hint in level.hints.take(session.hintsShown)) {
                MessageBox("Hint: $hint", Palette.textSoft)
            }
        }
        Column(Modifier.padding(ContractPanelLayout.padding), verticalArrangement = Arrangement.spacedBy(ContractPanelLayout.gap)) {
            if (offerNext) ControlButton("Next level", true, onNext, Modifier.fillMaxWidth(), style = ControlStyle.Primary, height = ContractPanelLayout.runHeight)
            ControlButton(
                "Run tests", canRunTests, { send(SessionEvent.RunTests) }, Modifier.fillMaxWidth(),
                style = if (offerNext) ControlStyle.Outline else ControlStyle.Primary, height = ContractPanelLayout.runHeight,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(ContractPanelLayout.gap)) {
                val more = session.hintsShown < level.hints.size
                ControlButton(
                    if (more) "Show a hint (${session.hintsShown + 1} of ${level.hints.size})" else "All hints shown", more, { send(SessionEvent.ShowHint) },
                    width = ContractPanelLayout.hintWidthFor(width),
                )
                ControlButton("Contract", true, { send(SessionEvent.ShowContract) }, width = ContractPanelLayout.CONTRACT_BUTTON_WIDTH.dp)
            }
        }
    }
}

/** The level's brief; on a [compact] window it is cut to a few lines, with "Show all" and "Show less" to change that. */
@Composable
private fun Brief(brief: String, compact: Boolean) {
    var expanded by remember(brief) { mutableStateOf(false) }
    var cut by remember(brief) { mutableStateOf(false) }
    val clamp = compact && !expanded
    Text(
        brief, color = Palette.text, style = Type.prose,
        maxLines = if (clamp) ContractPanelLayout.SHORT_BRIEF_LINES else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis,
        onTextLayout = { if (it.hasVisualOverflow) cut = true },
    )
    if (compact && cut) {
        val state = rememberInteractionState()
        Box(
            Modifier.heightIn(min = 24.dp).interactive(state, { expanded = !expanded }, Corner.Well.radius)
                .background(state.fill(Color.Transparent), Corner.Well.shape).padding(horizontal = 4.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(if (expanded) "Show less" else "Show all", color = Palette.dataText, style = Type.controlStrong)
        }
    }
}

@Composable
private fun TestRow(name: String, selected: Boolean, passed: Boolean?, onClick: () -> Unit) {
    val shape = Corner.Tag.shape
    val state = rememberInteractionState()
    val result = when (passed) {
        true -> "passed"
        false -> "failed"
        null -> "not run"
    }
    Row(
        Modifier.fillMaxWidth().height(28.dp)
            .interactive(state, onClick, Corner.Tag.radius, selected = selected)
            .semantics { stateDescription = result }
            .background(state.fill(if (selected) Palette.bgCurrent else Color.Transparent), shape)
            .border(1.dp, if (selected) Palette.data else state.border(Color.Transparent), shape)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ResultMark(passed)
        Text(name, color = Palette.text, style = Type.control, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun VerdictText(result: VerdictView, modifier: Modifier, onShowFailure: () -> Unit) {
    val failure = result.verdict as? Verdict.Fail
    if (failure == null) {
        MessageBox(result.text, if (result.verdict is Verdict.Pass) Palette.valid else Palette.invalid, modifier)
        return
    }
    val state = rememberInteractionState()
    val shape = Corner.Well.shape
    Column(
        modifier.fillMaxWidth()
            .interactive(state, onShowFailure, Corner.Well.radius)
            .background(state.fill(Palette.bgWell), shape).border(1.dp, state.border(Palette.line), shape).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(result.text, color = Palette.invalid, style = Type.note)
        Text(
            "Click to go to cycle ${failure.cycle}.",
            color = Palette.textDim, style = Type.caption,
        )
    }
}

@Composable
private fun MessageBox(text: String, color: Color, modifier: Modifier = Modifier) {
    val shape = Corner.Well.shape
    Text(
        text,
        modifier.fillMaxWidth().background(Palette.bgWell, shape).border(1.dp, Palette.line, shape).padding(8.dp),
        color = color, style = Type.note,
    )
}
