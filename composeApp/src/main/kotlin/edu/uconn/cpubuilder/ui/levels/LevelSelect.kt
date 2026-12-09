package edu.uconn.cpubuilder.ui.levels

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
    const val CARD_HEIGHT = 104
    const val CARD_GAP = 14
    const val ROW = 124
    const val SANDBOX_WIDTH = 140

    /** Centre of the card at [index] within the row of era number [era] (1-based), in dp from the window's top left. */
    fun cardCenter(era: Int, index: Int) = Offset(
        PAD + ERA_LABEL + index * (CARD_WIDTH + CARD_GAP) + CARD_WIDTH / 2f,
        HEADER + (era - 1) * ROW + ROW / 2f,
    )

    fun sandboxCenter(windowWidth: Int) = Offset(windowWidth - PAD - SANDBOX_WIDTH / 2f, HEADER / 2f)
}

@Composable
fun LevelSelect(state: AppState, onOpen: (String) -> Unit, onSandbox: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().background(Palette.boardBackground)) {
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
                    Modifier.fillMaxWidth().height(LevelSelectLayout.ROW.dp).padding(horizontal = LevelSelectLayout.PAD.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "$era  $name", Modifier.width(LevelSelectLayout.ERA_LABEL.dp),
                        Palette.secondaryText, fontFamily = BoardFont, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    )
                    if (levels.isEmpty()) {
                        Text("No levels yet", color = Palette.deadWire, fontFamily = BoardFont, fontSize = 13.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(LevelSelectLayout.CARD_GAP.dp)) {
                        for ((index, level) in levels) LevelCard(level, state, index, onOpen)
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
        Text(level.title, color = titleColor, fontFamily = BoardFont, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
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
