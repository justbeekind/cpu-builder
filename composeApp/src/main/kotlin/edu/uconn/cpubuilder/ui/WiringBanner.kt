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
import edu.uconn.cpubuilder.ui.theme.BoardFont
import edu.uconn.cpubuilder.ui.theme.Palette

fun wiringErrorText(error: CircuitError): String = "Wiring error: " + when (error) {
    is CircuitError.CombinationalLoop ->
        "these outputs feed each other with no register in between: " + error.path.joinToString(" → ") + " → …"
    is CircuitError.WidthMismatch ->
        "${error.wire.from} is ${error.fromWidth} bits wide but ${error.wire.to} takes ${error.toWidth} bits."
    is CircuitError.MultipleDrivers ->
        "${error.input} is driven by more than one output: " + error.drivers.joinToString(", ")
    is CircuitError.UnknownPort -> "${error.ref} is not a port on this board."
}

@Composable
fun WiringBanner(error: CircuitError, modifier: Modifier = Modifier) {
    Text(
        wiringErrorText(error),
        modifier.fillMaxWidth().background(Palette.invalid).padding(horizontal = 12.dp, vertical = 8.dp),
        Palette.panelBackground, fontFamily = BoardFont, fontSize = 13.sp, maxLines = 2,
    )
}
