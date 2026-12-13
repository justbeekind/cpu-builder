package edu.uconn.cpubuilder.ui.levels

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.uconn.cpubuilder.game.bench.Score
import edu.uconn.cpubuilder.game.level.Level
import edu.uconn.cpubuilder.game.level.LevelKind
import edu.uconn.cpubuilder.ui.theme.ControlButton
import edu.uconn.cpubuilder.ui.theme.ControlStyle
import edu.uconn.cpubuilder.ui.theme.Corner
import edu.uconn.cpubuilder.ui.theme.LocalMotion
import edu.uconn.cpubuilder.ui.theme.Motion
import edu.uconn.cpubuilder.ui.theme.MotionLevel
import edu.uconn.cpubuilder.ui.theme.layerMotion
import edu.uconn.cpubuilder.ui.theme.moves
import edu.uconn.cpubuilder.ui.theme.HLine
import edu.uconn.cpubuilder.ui.theme.Palette
import edu.uconn.cpubuilder.ui.theme.SectionLabel
import edu.uconn.cpubuilder.ui.theme.Type
import java.util.Locale

object ResultsLayout {
    const val WIDTH = 480

    /** About the card's height when it shows stats; the card sizes itself to its content. */
    const val HEIGHT = 250
    const val PAD = 24
    const val BUTTON_WIDTH = 170
    const val BUTTON_HEIGHT = 32
    const val BUTTON_GAP = 12

    /** Slot 0 is the right-most button. */
    private fun buttonCenter(window: Offset, slot: Int) = Offset(
        window.x / 2 + WIDTH / 2f - PAD - BUTTON_WIDTH / 2f - slot * (BUTTON_WIDTH + BUTTON_GAP),
        window.y / 2 + HEIGHT / 2f - PAD - BUTTON_HEIGHT / 2f,
    )

    /** Button centres for a window of the given size (x = width, y = height), in dp. */
    fun nextLevel(window: Offset) = buttonCenter(window, 0)

    fun keepBuilding(window: Offset) = buttonCenter(window, 1)
}

/** What "Keep building" is called on levels that are not about building a board. */
fun stayLabel(level: Level) = if (level.kind == LevelKind.WIRE) "Keep building" else "Stay here"

/** The results card. After the card itself enters, its items follow in order: title, the level line, each stat, then the buttons. */
@Composable
fun Results(level: Level, score: Score?, best: Score?, onNext: () -> Unit, onStay: () -> Unit) {
    val motion = LocalMotion.current
    val shown = score.takeIf { level.kind != LevelKind.TABLE }
    val stats = if (shown == null) 0 else if (level.palette.isNotEmpty()) 3 else 2
    val last = 2 + stats
    val finish = Motion.ITEMS_START + last * Motion.STAGGER + Motion.STAGGER_ITEM
    val clock = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (motion != MotionLevel.Off) clock.animateTo(finish.toFloat(), tween(finish, easing = LinearEasing))
    }
    @Composable
    fun item(index: Int) = Modifier.resultsItem(index) { clock.value }
    ModalCard(ResultsLayout.WIDTH, null, ResultsLayout.PAD, onStay) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel("Result", item(0))
            Text("Contract complete", item(0), color = Palette.valid, style = Type.display)
            Text(
                if (score == null) "${level.title}: every answer is correct." else "${level.title}: all tests pass.", item(1),
                color = Palette.text, style = Type.body, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (shown != null) {
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Stat("cycles", shown.cycles.toString(), best?.cycles?.toString(), item(2))
                    Stat("CPI", cpi(shown), best?.let(::cpi), item(3))
                    if (level.palette.isNotEmpty()) Stat("Parts on board", shown.parts.toString(), best?.parts?.toString(), item(4))
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        HLine()
        Spacer(Modifier.height(14.dp))
        Row(Modifier.align(Alignment.End).then(item(last)), horizontalArrangement = Arrangement.spacedBy(ResultsLayout.BUTTON_GAP.dp)) {
            ControlButton(
                stayLabel(level), true, onStay, width = ResultsLayout.BUTTON_WIDTH.dp, height = ResultsLayout.BUTTON_HEIGHT.dp,
            )
            ControlButton(
                "Next level", true, onNext, width = ResultsLayout.BUTTON_WIDTH.dp, height = ResultsLayout.BUTTON_HEIGHT.dp,
                style = ControlStyle.Primary, modifier = Modifier.opensFocused(),
            )
        }
    }
}

/** Fades in with a rise, [index] steps after the first; reduced motion fades everything together with no rise. [elapsed] is the card's clock in milliseconds. */
@Composable
private fun Modifier.resultsItem(index: Int, elapsed: () -> Float): Modifier {
    val level = LocalMotion.current
    if (level == MotionLevel.Off) return this
    val start = if (level.moves) Motion.ITEMS_START + index * Motion.STAGGER else Motion.ITEMS_START
    return layerMotion(
        alpha = { Motion.EaseOut.transform(((elapsed() - start) / Motion.STAGGER_ITEM).coerceIn(0f, 1f)) },
        riseDp = Motion.ITEM_RISE_DP,
    )
}

private fun cpi(score: Score) = String.format(Locale.ROOT, "%.2f", score.cpi)

@Composable
private fun Stat(label: String, value: String, best: String?, modifier: Modifier = Modifier) {
    Column(
        modifier.widthIn(min = 104.dp)
            .background(Palette.bgReadout, Corner.Well.shape)
            .border(1.dp, Palette.line, Corner.Well.shape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        SectionLabel(label)
        Text(
            if (best == null) value else "$value · best $best", Modifier.align(Alignment.End),
            color = Palette.text, style = Type.value, textAlign = TextAlign.End,
        )
    }
}
