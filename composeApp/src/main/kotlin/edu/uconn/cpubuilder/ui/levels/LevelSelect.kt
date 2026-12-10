package edu.uconn.cpubuilder.ui.levels

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.uconn.cpubuilder.game.level.Level
import edu.uconn.cpubuilder.state.AppState
import edu.uconn.cpubuilder.ui.theme.BoardFont
import edu.uconn.cpubuilder.ui.theme.Palette

val ERA_NAMES = listOf("Datapath", "Control", "Run code", "Pipeline", "Data hazards", "Control hazards")

object LevelSelectLayout {
    const val PAD = 32
    const val HEADER = 88
    const val ERA_LABEL = 190
    const val CARD_WIDTH = 230
    const val CARD_HEIGHT = 132
    const val CARD_GAP = 14
    const val ERA_PAD = 10
    const val SANDBOX_WIDTH = 140

    /** How many cards fit on one line of an era in a window [windowWidth] dp wide. */
    fun perLine(windowWidth: Int) =
        ((windowWidth - 2 * PAD - ERA_LABEL + CARD_GAP) / (CARD_WIDTH + CARD_GAP)).coerceAtLeast(1)

    /** Height of an era with [count] levels: its cards wrap onto as many lines as the width needs. */
    fun eraHeight(count: Int, windowWidth: Int): Int {
        val lines = ((count + perLine(windowWidth) - 1) / perLine(windowWidth)).coerceAtLeast(1)
        return lines * CARD_HEIGHT + (lines - 1) * CARD_GAP + 2 * ERA_PAD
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
            PAD + ERA_LABEL + column * (CARD_WIDTH + CARD_GAP) + CARD_WIDTH / 2f,
            HEADER + above + ERA_PAD + line * (CARD_HEIGHT + CARD_GAP) + CARD_HEIGHT / 2f,
        )
    }

    fun sandboxCenter(windowWidth: Int) = Offset(windowWidth - PAD - SANDBOX_WIDTH / 2f, HEADER / 2f)
}

@Composable
fun LevelSelect(state: AppState, onOpen: (String) -> Unit, onSandbox: () -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxSize().background(Palette.boardBackground)) {
        val perLine = LevelSelectLayout.perLine(maxWidth.value.toInt())
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().height(LevelSelectLayout.HEADER.dp).padding(horizontal = LevelSelectLayout.PAD.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("CPU Builder", color = Palette.text, fontFamily = BoardFont, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text("Pick a contract", color = Palette.secondaryText, fontFamily = BoardFont, fontSize = 13.sp)
                }
                PanelButton("Sandbox", Modifier.width(LevelSelectLayout.SANDBOX_WIDTH.dp), onClick = onSandbox)
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                for ((i, name) in ERA_NAMES.withIndex()) {
                    val era = i + 1
                    val levels = state.levels.withIndex().filter { it.value.era == era }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = LevelSelectLayout.PAD.dp, vertical = LevelSelectLayout.ERA_PAD.dp),
                    ) {
                        Box(Modifier.width(LevelSelectLayout.ERA_LABEL.dp).height(LevelSelectLayout.CARD_HEIGHT.dp), contentAlignment = Alignment.CenterStart) {
                            Text(
                                "$era  $name", color = Palette.secondaryText, fontFamily = BoardFont, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            )
                        }
                        if (levels.isEmpty()) {
                            Box(Modifier.height(LevelSelectLayout.CARD_HEIGHT.dp), contentAlignment = Alignment.CenterStart) {
                                Text("No levels yet", color = Palette.deadWire, fontFamily = BoardFont, fontSize = 13.sp)
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(LevelSelectLayout.CARD_GAP.dp)) {
                            for (line in levels.chunked(perLine)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(LevelSelectLayout.CARD_GAP.dp)) {
                                    for ((index, level) in line) LevelCard(level, state, index, onOpen)
                                }
                            }
                        }
                    }
                }
                if (state.problems.isNotEmpty()) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = LevelSelectLayout.PAD.dp, vertical = LevelSelectLayout.PAD.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text("Some levels could not be loaded:", color = Palette.secondaryText, fontFamily = BoardFont, fontSize = 12.sp)
                        for (problem in state.problems) {
                            Text(problem, color = Palette.secondaryText.copy(alpha = 0.7f), fontFamily = BoardFont, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LevelCard(level: Level, state: AppState, index: Int, onOpen: (String) -> Unit) {
    val unlocked = state.isUnlocked(index)
    val progress = state.save.levels[level.id]
    val done = progress?.completed == true
    val shape = RoundedCornerShape(6.dp)
    Column(
        Modifier
            .size(LevelSelectLayout.CARD_WIDTH.dp, LevelSelectLayout.CARD_HEIGHT.dp)
            .background(Palette.panelBackground, shape)
            .border(1.dp, if (done) Palette.validTarget else if (unlocked) Palette.blockStroke else Palette.gridLine, shape)
            .clickable(enabled = unlocked) { onOpen(level.id) }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        val titleColor = if (unlocked) Palette.text else Palette.secondaryText.copy(alpha = 0.5f)
        Text(level.title, color = titleColor, fontFamily = BoardFont, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2)
        Text(lectureLabel(level.lecture), color = Palette.secondaryText, fontFamily = BoardFont, fontSize = 12.sp)
        Box(Modifier.weight(1f))
        when {
            !unlocked -> Text("LOCKED", color = Palette.secondaryText, fontFamily = BoardFont, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            done -> {
                Text("DONE", color = Palette.validTarget, fontFamily = BoardFont, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                progress.best?.let {
                    Text("${it.cycles} cycles · ${it.parts} parts", color = Palette.text, fontFamily = BoardFont, fontSize = 12.sp)
                }
            }
            else -> Text("Not done yet", color = Palette.secondaryText, fontFamily = BoardFont, fontSize = 12.sp)
        }
    }
}
