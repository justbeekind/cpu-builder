package edu.uconn.cpubuilder.ui.levels

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import edu.uconn.cpubuilder.game.level.Level
import edu.uconn.cpubuilder.game.level.LevelKind
import edu.uconn.cpubuilder.ui.theme.ControlButton
import edu.uconn.cpubuilder.ui.theme.ControlStyle
import edu.uconn.cpubuilder.ui.theme.HLine
import edu.uconn.cpubuilder.ui.theme.Palette
import edu.uconn.cpubuilder.ui.theme.ScrollColumn
import edu.uconn.cpubuilder.ui.theme.SectionLabel
import edu.uconn.cpubuilder.ui.theme.Type

object ContractCardLayout {
    const val WIDTH = 560
    const val HEIGHT = 360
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
    fun startWork(window: Offset) = buttonCenter(window, 0)

    fun backToLevels(window: Offset) = buttonCenter(window, 1)
}

@Composable
fun ContractCard(level: Level, onStart: () -> Unit, onBack: () -> Unit) {
    ModalCard(ContractCardLayout.WIDTH, ContractCardLayout.HEIGHT, ContractCardLayout.PAD, onStart) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ScrollColumn(Modifier.weight(1f).fillMaxWidth(), contentModifier = Modifier.padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Contract")
                Text(level.title, color = Palette.text, style = Type.heading)
                Text(lectureLabel(level.lecture), color = Palette.textDim, style = Type.caption)
                Spacer(Modifier.height(2.dp))
                Text(level.brief, color = Palette.text, style = Type.prose)
            }
            if (level.kind == LevelKind.ENCODE) {
                Text(
                    "${level.encode.size} " + if (level.encode.size == 1) "answer to check" else "answers to check",
                    color = Palette.textDim, style = Type.caption,
                )
            } else {
                Text(
                    "Parts on hand: " + if (level.palette.isEmpty()) "none, the board is already built" else
                        level.palette.joinToString(", ") { "${partLabel(it.part)} ×${it.count}" },
                    color = Palette.textSoft, style = Type.caption,
                )
                Text(
                    "${level.tests.size} " + if (level.tests.size == 1) "test to pass" else "tests to pass",
                    color = Palette.textDim, style = Type.caption,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        HLine()
        Spacer(Modifier.height(14.dp))
        Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(ContractCardLayout.BUTTON_GAP.dp)) {
            ControlButton(
                "Back to levels", true, onBack, width = ContractCardLayout.BUTTON_WIDTH.dp, height = ContractCardLayout.BUTTON_HEIGHT.dp,
            )
            ControlButton(
                "Start work", true, onStart, width = ContractCardLayout.BUTTON_WIDTH.dp, height = ContractCardLayout.BUTTON_HEIGHT.dp,
                style = ControlStyle.Primary, modifier = Modifier.opensFocused(),
            )
        }
    }
}
