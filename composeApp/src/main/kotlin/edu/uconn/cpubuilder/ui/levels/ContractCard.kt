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
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.uconn.cpubuilder.game.level.Level
import edu.uconn.cpubuilder.game.level.LevelKind
import edu.uconn.cpubuilder.ui.theme.BoardFont
import edu.uconn.cpubuilder.ui.theme.Palette

object ContractCardLayout {
    const val WIDTH = 560
    const val HEIGHT = 380
    const val PAD = 24
    const val BUTTON_WIDTH = 170
    const val BUTTON_HEIGHT = 36
    const val BUTTON_GAP = 12

    private fun buttonCenter(window: Offset, slot: Int) = Offset(
        window.x / 2 - WIDTH / 2f + PAD + BUTTON_WIDTH / 2f + slot * (BUTTON_WIDTH + BUTTON_GAP),
        window.y / 2 + HEIGHT / 2f - PAD - BUTTON_HEIGHT / 2f,
    )

    /** Button centres for a window of the given size (x = width, y = height), in dp. */
    fun startWork(window: Offset) = buttonCenter(window, 0)

    fun backToLevels(window: Offset) = buttonCenter(window, 1)
}

@Composable
fun ContractCard(level: Level, onStart: () -> Unit, onBack: () -> Unit) {
    Scrim {
        Column(
            Modifier
                .size(ContractCardLayout.WIDTH.dp, ContractCardLayout.HEIGHT.dp)
                .background(Palette.panelBackground, RoundedCornerShape(8.dp))
                .border(1.dp, Palette.control, RoundedCornerShape(8.dp))
                .padding(ContractCardLayout.PAD.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("NEW CONTRACT", color = Palette.control, fontFamily = BoardFont, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(level.title, color = Palette.text, fontFamily = BoardFont, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(lectureLabel(level.lecture), color = Palette.secondaryText, fontFamily = BoardFont, fontSize = 12.sp)
                Text(level.brief, color = Palette.text, fontFamily = BoardFont, fontSize = 13.sp, lineHeight = 18.sp)
                Box(Modifier.weight(1f))
                if (level.kind == LevelKind.ENCODE) {
                    Text(
                        "${level.encode.size} " + if (level.encode.size == 1) "answer to check" else "answers to check",
                        color = Palette.secondaryText, fontFamily = BoardFont, fontSize = 12.sp,
                    )
                } else {
                    Text(
                        "Parts on hand: " + if (level.palette.isEmpty()) "none, the board is already built" else
                            level.palette.joinToString(", ") { "${partLabel(it.part)} ×${it.count}" },
                        color = Palette.data, fontFamily = BoardFont, fontSize = 12.sp,
                    )
                    Text(
                        "${level.tests.size} " + if (level.tests.size == 1) "test to pass" else "tests to pass",
                        color = Palette.secondaryText, fontFamily = BoardFont, fontSize = 12.sp,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(ContractCardLayout.BUTTON_GAP.dp)) {
                PanelButton("Start work", Modifier.width(ContractCardLayout.BUTTON_WIDTH.dp), primary = true, onClick = onStart)
                PanelButton("Back to levels", Modifier.width(ContractCardLayout.BUTTON_WIDTH.dp), onClick = onBack)
            }
        }
    }
}
