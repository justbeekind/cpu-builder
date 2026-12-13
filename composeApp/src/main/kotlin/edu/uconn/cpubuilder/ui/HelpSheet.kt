package edu.uconn.cpubuilder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import edu.uconn.cpubuilder.ui.levels.ModalCard
import edu.uconn.cpubuilder.ui.levels.opensFocused
import edu.uconn.cpubuilder.ui.theme.ControlButton
import edu.uconn.cpubuilder.ui.theme.Corner
import edu.uconn.cpubuilder.ui.theme.ControlStyle
import edu.uconn.cpubuilder.ui.theme.HLine
import edu.uconn.cpubuilder.ui.theme.LocalMotionSetting
import edu.uconn.cpubuilder.ui.theme.MotionLevel
import edu.uconn.cpubuilder.ui.theme.SegmentedGroup
import edu.uconn.cpubuilder.ui.theme.Palette
import edu.uconn.cpubuilder.ui.theme.ScrollColumn
import edu.uconn.cpubuilder.ui.theme.SectionLabel
import edu.uconn.cpubuilder.ui.theme.Type

object HelpLayout {
    const val WIDTH = 780
    const val PAD = 24

    /** The sheet is as tall as its content, but leaves this much of the window height free. */
    const val WINDOW_MARGIN = 96

    /** The sheet lays its sections out in two columns from this inner width. */
    const val TWO_COLUMNS_FROM = 600
    val mouseWidth = 72.dp
    val panelsWidth = 104.dp
    val keysWidth = 168.dp
    val legendWidth = 72.dp
}

private val MOUSE = listOf(
    "Place" to "Drag a part from the list onto the board, or select it in the list and press Enter.",
    "Wire" to "Drag from an output dot to an input dot.",
    "Select" to "Click a part or a wire.",
    "Move" to "Drag a part.",
    "Delete" to "Right-click a part or a wire.",
    "Pan" to "Drag the empty board.",
    "Zoom" to "Scroll over the board.",
)

private val PANELS = listOf(
    "Dock" to "Drag its top edge to resize it; double-click the edge to reset. The chevron or the active tab collapses it.",
    "Table cells" to "Click a cell to change it: empty, 0, 1, X.",
    "Tests" to "Click a test to load its program. Click a failed verdict to go to the cycle.",
    "Speed" to "Click Speed to step through 1×, 4×, 16× and 64× cycles per second.",
    "Zoom and UI" to "In the status strip, zoom fits the circuit to the board and UI changes the interface scale.",
)

private val ON_THE_BOARD = listOf(
    "Blue" to "data: wires and values that carry numbers.",
    "Orange" to "control: signals that steer the datapath.",
    "?" to "on a value tag, the value is undefined.",
    "Lock" to "a part of the level. You cannot remove it. Closed, it cannot move; open, it can.",
)

@Composable
fun HelpSheet(onClose: () -> Unit) {
    ModalCard(HelpLayout.WIDTH, null, HelpLayout.PAD, onClose, margin = HelpLayout.WINDOW_MARGIN) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Help", Modifier.weight(1f), Palette.text, style = Type.heading)
            ControlButton("Close help", true, onClose, Modifier.opensFocused(), style = ControlStyle.Primary)
        }
        Spacer(Modifier.height(12.dp))
        HLine()
        BoxWithConstraints(Modifier.weight(1f, fill = false).fillMaxWidth()) {
            val wide = maxWidth.value >= HelpLayout.TWO_COLUMNS_FROM
            ScrollColumn(Modifier.fillMaxWidth(), contentModifier = Modifier.padding(top = 14.dp, end = 12.dp), fillHeight = false) {
                if (wide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                            MotionSwitch()
                            Mouse()
                            Panels()
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                            Keys()
                            OnTheBoard()
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        MotionSwitch()
                        Mouse()
                        Panels()
                        Keys()
                        OnTheBoard()
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionLabel(title)
        content()
    }
}

@Composable
private fun Entry(keys: String, text: String, keysWidth: Dp, swatch: Color? = null) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.width(keysWidth), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (swatch != null) Box(Modifier.size(8.dp).background(swatch, Corner.Well.shape))
            Text(keys, color = Palette.dataText, style = Type.controlStrong)
        }
        Text(text, Modifier.weight(1f), Palette.text, style = Type.note)
    }
}

@Composable
private fun Mouse() = Section("Mouse") { for ((what, how) in MOUSE) Entry(what, how, HelpLayout.mouseWidth) }

@Composable
private fun Panels() = Section("Panels") { for ((what, how) in PANELS) Entry(what, how, HelpLayout.panelsWidth) }

@Composable
private fun Keys() = Section("Keys") {
    Text("Ctrl is Cmd on a Mac.", color = Palette.textDim, style = Type.caption)
    for (doc in SHORTCUT_DOCS) Entry(doc.keys, doc.does, HelpLayout.keysWidth)
}

@Composable
private fun OnTheBoard() = Section("On the board") {
    for ((what, meaning) in ON_THE_BOARD) {
        Entry(what, meaning, HelpLayout.legendWidth, if (what == "Blue") Palette.data else if (what == "Orange") Palette.control else null)
    }
}

/** The Reduce motion switch: Full, or Reduced (short fades and colour changes, no scaling or movement). Shown only where a setting is provided. */
@Composable
private fun MotionSwitch() {
    val setting = LocalMotionSetting.current ?: return
    Section("Motion") {
        SegmentedGroup {
            segment("Full", true, { setting.set(MotionLevel.Full) }, primary = setting.level == MotionLevel.Full, width = 84.dp)
            segment("Reduced", true, { setting.set(MotionLevel.Reduced) }, primary = setting.level == MotionLevel.Reduced, width = 84.dp)
        }
        Text("Reduced keeps short fades and colour changes and drops scaling and movement.", color = Palette.textDim, style = Type.caption)
    }
}
