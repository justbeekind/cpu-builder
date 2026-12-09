package edu.uconn.cpubuilder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.uconn.cpubuilder.core.circuit.CircuitError
import edu.uconn.cpubuilder.state.wiringErrorText
import edu.uconn.cpubuilder.ui.theme.BoardFont
import edu.uconn.cpubuilder.ui.theme.Palette

@Composable
fun WiringBanner(error: CircuitError, modifier: Modifier = Modifier) {
    Text(
        wiringErrorText(error),
        modifier.fillMaxWidth().background(Palette.invalid).padding(horizontal = 12.dp, vertical = 8.dp),
        Palette.panelBackground, fontFamily = BoardFont, fontSize = 13.sp, maxLines = 2,
    )
}
