package edu.uconn.cpubuilder.ui.levels

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.uconn.cpubuilder.game.bench.Score
import edu.uconn.cpubuilder.ui.theme.BoardFont
import edu.uconn.cpubuilder.ui.theme.Palette
import java.util.Locale

object ResultsLayout {
    const val WIDTH = 480
    const val HEIGHT = 280
    const val PAD = 24
    const val BUTTON_WIDTH = 170
    const val BUTTON_HEIGHT = 36
    const val BUTTON_GAP = 12

    private fun buttonCenter(window: Offset, slot: Int): Offset {
        val row = 2 * BUTTON_WIDTH + BUTTON_GAP
        return Offset(
            window.x / 2 - row / 2f + BUTTON_WIDTH / 2f + slot * (BUTTON_WIDTH + BUTTON_GAP),
            window.y / 2 + HEIGHT / 2f - PAD - BUTTON_HEIGHT / 2f,
        )
    }

    /** Button centres for a window of the given size (x = width, y = height), in dp. */
    fun nextLevel(window: Offset) = buttonCenter(window, 0)

    fun keepBuilding(window: Offset) = buttonCenter(window, 1)
}

@Composable
fun Results(score: Score?, onNext: () -> Unit, onKeepBuilding: () -> Unit) {
    Scrim {
        Column(
            Modifier
                .size(ResultsLayout.WIDTH.dp, ResultsLayout.HEIGHT.dp)
                .background(Palette.panelBackground, RoundedCornerShape(8.dp))
                .border(1.dp, Palette.validTarget, RoundedCornerShape(8.dp))
                .padding(ResultsLayout.PAD.dp),
        ) {
            Text("Contract complete", color = Palette.validTarget, fontFamily = BoardFont, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (score == null) {
                    Text("Every answer is correct.", color = Palette.text, fontFamily = BoardFont, fontSize = 16.sp)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(36.dp)) {
                        Stat(score.cycles.toString(), "cycles")
                        Stat(String.format(Locale.ROOT, "%.2f", score.cpi), "CPI")
                        Stat(score.parts.toString(), "parts placed")
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(ResultsLayout.BUTTON_GAP.dp)) {
                PanelButton("Next level", Modifier.width(ResultsLayout.BUTTON_WIDTH.dp), primary = true, onClick = onNext)
                PanelButton("Keep building", Modifier.width(ResultsLayout.BUTTON_WIDTH.dp), onClick = onKeepBuilding)
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(value, color = Palette.text, fontFamily = BoardFont, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Palette.secondaryText, fontFamily = BoardFont, fontSize = 12.sp)
    }
}
