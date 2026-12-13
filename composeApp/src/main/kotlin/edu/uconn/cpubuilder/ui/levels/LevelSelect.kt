package edu.uconn.cpubuilder.ui.levels

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.style.TextOverflow
import edu.uconn.cpubuilder.ui.scale.LocalUiScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import edu.uconn.cpubuilder.game.level.Level
import edu.uconn.cpubuilder.state.AppState
import edu.uconn.cpubuilder.ui.frame.LocalWindowChrome
import edu.uconn.cpubuilder.ui.theme.ControlButton
import edu.uconn.cpubuilder.ui.theme.Corner
import edu.uconn.cpubuilder.ui.theme.HLine
import edu.uconn.cpubuilder.ui.theme.Motion
import edu.uconn.cpubuilder.ui.theme.pressScale
import edu.uconn.cpubuilder.ui.theme.Palette
import edu.uconn.cpubuilder.ui.theme.ScrollColumn
import edu.uconn.cpubuilder.ui.theme.SectionLabel
import edu.uconn.cpubuilder.ui.theme.Type
import edu.uconn.cpubuilder.ui.theme.interactive
import edu.uconn.cpubuilder.ui.theme.rememberInteractionState

val ERA_NAMES = listOf("Datapath", "Control", "Run code", "Pipeline", "Data hazards", "Control hazards")

object LevelSelectLayout {
    const val PAD = 32
    const val HEADER = 64
    const val ERA_LABEL = 190
    /** The narrowest a card gets; cards stretch from here up to [MAX_CARD_WIDTH] to fill the row. */
    const val CARD_WIDTH = 230
    const val MAX_CARD_WIDTH = 320
    const val CARD_HEIGHT = 96
    const val CARD_GAP = 12
    const val ERA_PAD = 10
    const val RULE = 1
    const val SANDBOX_WIDTH = 180
    const val HELP_WIDTH = 34
    const val HELP_GAP = 8
    const val SCALE_WIDTH = 84

    /** How many cards fit on one line of an era in a window [windowWidth] dp wide. */
    fun perLine(windowWidth: Int) =
        ((windowWidth - 2 * PAD - ERA_LABEL + CARD_GAP) / (CARD_WIDTH + CARD_GAP)).coerceAtLeast(1)

    /** Width of every card in a window [windowWidth] dp wide: the room for [perLine] cards shared out, at most [MAX_CARD_WIDTH]. */
    fun cardWidth(windowWidth: Int): Int =
        ((windowWidth - 2 * PAD - ERA_LABEL + CARD_GAP) / perLine(windowWidth) - CARD_GAP).coerceIn(CARD_WIDTH, MAX_CARD_WIDTH)

    /** Height of an era with [count] levels, its top rule included: its cards wrap onto as many lines as the width needs. */
    fun eraHeight(count: Int, windowWidth: Int): Int {
        val lines = ((count + perLine(windowWidth) - 1) / perLine(windowWidth)).coerceAtLeast(1)
        return RULE + lines * CARD_HEIGHT + (lines - 1) * CARD_GAP + 2 * ERA_PAD
    }

    /**
     * Centre of the card at [index] within era number [era] (1-based), in dp from the window's top left when the
     * list is not scrolled. [perEra] gives each era's level count; an era missing from it has no levels.
     */
    fun cardCenter(era: Int, index: Int, perEra: Map<Int, Int> = emptyMap(), windowWidth: Int = 1400): Offset {
        val above = (1 until era).sumOf { eraHeight(perEra[it] ?: 0, windowWidth) }
        val line = index / perLine(windowWidth)
        val column = index % perLine(windowWidth)
        return Offset(
            PAD + ERA_LABEL + column * (cardWidth(windowWidth) + CARD_GAP) + cardWidth(windowWidth) / 2f,
            HEADER + above + RULE + ERA_PAD + line * (CARD_HEIGHT + CARD_GAP) + CARD_HEIGHT / 2f,
        )
    }

    /** The header's buttons from the right: help, the UI scale button when the window has one, then the sandbox. */
    fun sandboxCenter(windowWidth: Int, withScale: Boolean = false) =
        Offset(windowWidth - PAD - HELP_WIDTH - HELP_GAP - (if (withScale) SCALE_WIDTH + HELP_GAP else 0) - SANDBOX_WIDTH / 2f, HEADER / 2f)

    fun scaleCenter(windowWidth: Int) = Offset(windowWidth - PAD - HELP_WIDTH - HELP_GAP - SCALE_WIDTH / 2f, HEADER / 2f)

    fun helpCenter(windowWidth: Int) = Offset(windowWidth - PAD - HELP_WIDTH / 2f, HEADER / 2f)
}

@Composable
fun LevelSelect(state: AppState, onOpen: (String) -> Unit, onSandbox: () -> Unit, modifier: Modifier = Modifier, onHelp: () -> Unit = {}) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    BoxWithConstraints(modifier.fillMaxSize().background(Palette.bgWindow)) {
        val perLine = LevelSelectLayout.perLine(maxWidth.value.toInt())
        val cardWidth = LevelSelectLayout.cardWidth(maxWidth.value.toInt()).dp
        val next = state.levels.indices.firstOrNull { state.isUnlocked(it) && state.save.levels[state.levels[it].id]?.completed != true }
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().height(LevelSelectLayout.HEADER.dp).padding(horizontal = LevelSelectLayout.PAD.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (LocalWindowChrome.current == null) {
                        Text("CPU Builder", color = Palette.text, style = Type.heading)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        SectionLabel("Pick a contract")
                        if (state.allUnlocked) Text("All levels open", color = Palette.textDim, style = Type.caption, maxLines = 1)
                        if (state.problems.isNotEmpty()) ProblemsLink(state.problems.size) { scope.launch { scroll.animateScrollTo(scroll.maxValue) } }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ControlButton("Sandbox: free build", true, onSandbox, width = LevelSelectLayout.SANDBOX_WIDTH.dp)
                    val scale = LocalUiScale.current
                    if (scale != null) {
                        ControlButton(
                            "UI ${scale.percent}%", true, scale::cycle, width = LevelSelectLayout.SCALE_WIDTH.dp,
                            description = "Change the UI scale", tooltip = "Change the UI scale", shortcut = "Ctrl+=",
                        )
                    }
                    ControlButton("?", true, onHelp, width = LevelSelectLayout.HELP_WIDTH.dp, description = "Help (F1)", tooltip = "Help", shortcut = "F1")
                }
            }
            Box(Modifier.fillMaxSize()) {
                ScrollColumn(Modifier.fillMaxSize(), state = scroll, fade = Palette.bgWindow) {
                    for ((i, name) in ERA_NAMES.withIndex()) {
                        val era = i + 1
                        val levels = state.levels.withIndex().filter { it.value.era == era }
                        HLine()
                        Row(Modifier.fillMaxWidth().padding(horizontal = LevelSelectLayout.PAD.dp, vertical = LevelSelectLayout.ERA_PAD.dp)) {
                            Row(
                                Modifier.width(LevelSelectLayout.ERA_LABEL.dp).height(LevelSelectLayout.CARD_HEIGHT.dp).padding(end = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SectionLabel("$era", Modifier.padding(top = 2.dp))
                                SectionLabel(name, Modifier.padding(top = 2.dp).weight(1f), color = Palette.text)
                                if (levels.isNotEmpty()) {
                                    val done = levels.count { state.save.levels[it.value.id]?.completed == true }
                                    Text("$done / ${levels.size}", Modifier.padding(top = 1.dp), Palette.textDim, style = Type.caption, maxLines = 1)
                                }
                            }
                            if (levels.isEmpty()) {
                                Text("No levels yet", color = Palette.textDisabled, style = Type.caption)
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(LevelSelectLayout.CARD_GAP.dp)) {
                                for (line in levels.chunked(perLine)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(LevelSelectLayout.CARD_GAP.dp)) {
                                        for ((index, level) in line) LevelCard(level, state, index, cardWidth, index == next, onOpen)
                                    }
                                }
                            }
                        }
                    }
                    HLine()
                    if (state.problems.isNotEmpty()) {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = LevelSelectLayout.PAD.dp, vertical = LevelSelectLayout.PAD.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text("Some levels could not be loaded:", color = Palette.invalid, style = Type.caption)
                            for (problem in state.problems) {
                                Text(problem, color = Palette.textDim, style = Type.caption)
                            }
                        }
                    }
                }
                if (scroll.value > 0) HLine(Modifier.align(Alignment.TopStart))
            }
        }
    }
}

@Composable
private fun ProblemsLink(count: Int, onClick: () -> Unit) {
    val state = rememberInteractionState()
    Text(
        if (count == 1) "1 level could not be loaded" else "$count levels could not be loaded",
        Modifier.interactive(state, onClick, Corner.Well.radius).padding(vertical = 2.dp),
        Palette.invalid, style = Type.caption, maxLines = 1,
    )
}

@Composable
private fun LevelCard(level: Level, state: AppState, index: Int, width: Dp, next: Boolean, onOpen: (String) -> Unit) {
    val unlocked = state.isUnlocked(index)
    val previous = state.levels.getOrNull(index - 1)?.title.orEmpty()
    val progress = state.save.levels[level.id]
    val done = progress?.completed == true
    val shape = Corner.Tag.shape
    val state = rememberInteractionState(unlocked)
    Column(
        Modifier
            .size(width, LevelSelectLayout.CARD_HEIGHT.dp)
            .then(if (unlocked) Modifier.interactive(state, { onOpen(level.id) }, Corner.Tag.radius).pressScale(state, Motion.CARD_PRESS_SCALE) else Modifier)
            .background(state.fill(Palette.bgPanel), shape)
            .border(1.dp, if (next) Palette.data else state.border(Palette.lineStrong), shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            level.title, color = if (unlocked) Palette.text else Palette.textDim,
            style = Type.bodyStrong, maxLines = 2,
        )
        Text(lectureLabel(level.lecture), color = if (unlocked) Palette.textDim else Palette.textDisabled, style = Type.caption)
        Box(Modifier.weight(1f))
        when {
            !unlocked -> {
                SectionLabel("Locked", color = Palette.textDisabled)
                Text("Finish $previous first", color = Palette.textDim, style = Type.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            done -> {
                val best = progress.best?.let { " · ${it.cycles} cycles · ${it.parts} parts" }.orEmpty()
                Text("DONE$best", color = Palette.valid, style = Type.caption, maxLines = 1)
            }
            next -> Text("NEXT", color = Palette.dataText, style = Type.controlStrong)
            else -> Text("Not done yet", color = Palette.textDim, style = Type.caption)
        }
    }
}
