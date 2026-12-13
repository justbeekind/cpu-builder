package edu.uconn.cpubuilder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import edu.uconn.cpubuilder.state.WiringProblem
import edu.uconn.cpubuilder.ui.theme.Corner
import edu.uconn.cpubuilder.ui.theme.Motion
import edu.uconn.cpubuilder.ui.theme.presenceMotion
import edu.uconn.cpubuilder.ui.theme.Palette
import edu.uconn.cpubuilder.ui.theme.Type
import edu.uconn.cpubuilder.ui.theme.interactive
import edu.uconn.cpubuilder.ui.theme.rememberInteractionState

/** The first wiring problem, with how many more there are. Clicking it selects the first block involved. */
@Composable
fun WiringBanner(problem: WiringProblem, more: Int, onSelect: () -> Unit, modifier: Modifier = Modifier) {
    val state = rememberInteractionState()
    Row(
        modifier.fillMaxWidth()
            .presenceMotion(riseDp = Motion.NOTICE_RISE_DP)
            .interactive(state, onSelect, Corner.Tag.radius)
            .background(state.fill(Palette.bgPanel), Corner.Tag.shape)
            .border(1.dp, Palette.invalid, Corner.Tag.shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Wiring error: ${problem.text}", Modifier.weight(1f), Palette.text, style = Type.caption, maxLines = 2)
        if (more > 0) Text("+$more more", color = Palette.invalid, style = Type.controlStrong, maxLines = 1)
    }
}
