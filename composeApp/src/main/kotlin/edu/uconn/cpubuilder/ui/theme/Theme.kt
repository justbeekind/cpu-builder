package edu.uconn.cpubuilder.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily

object Palette {
    val boardBackground = Color(0xFF10141A)
    val gridLine = Color(0xFF1B222C)
    val panelBackground = Color(0xFF0B0F14)
    val blockFill = Color(0xFF1C232D)
    val blockStroke = Color(0xFF56637A)
    val selectedStroke = Color(0xFFE6EDF3)
    val text = Color(0xFFE6EDF3)
    val secondaryText = Color(0xFF9AA7B5)
    val deadWire = Color(0xFF3A4656)
    val data = Color(0xFF4FB6FF)
    val control = Color(0xFFFFB454)
    val validTarget = Color(0xFF5FE08A)
    val invalid = Color(0xFFFF6B6B)

    /** One quiet tint per stage (IF, ID, EX, MEM, WB) for the pipeline diagram. */
    val stageTints = listOf(
        data,
        validTarget,
        control,
        lerp(data, invalid, 0.5f),
        lerp(validTarget, data, 0.5f),
    ).map { it.copy(alpha = 0.3f) }

    /** The brighter stage colour used for stage names. */
    val stageColors = listOf(data, validTarget, control, lerp(data, invalid, 0.5f), lerp(validTarget, data, 0.5f))
}

val BoardFont = FontFamily.Monospace
