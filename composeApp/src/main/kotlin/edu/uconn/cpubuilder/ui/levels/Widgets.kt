package edu.uconn.cpubuilder.ui.levels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.uconn.cpubuilder.core.components.Catalog
import edu.uconn.cpubuilder.board.Shapes
import edu.uconn.cpubuilder.ui.theme.BoardFont
import edu.uconn.cpubuilder.ui.theme.Palette

@Composable
fun PanelButton(
    text: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    height: Dp = 36.dp,
    onClick: () -> Unit,
) {
    val color = when {
        !enabled -> Palette.secondaryText.copy(alpha = 0.4f)
        primary -> Palette.panelBackground
        else -> Palette.text
    }
    Box(
        modifier
            .height(height)
            .background(if (primary && enabled) Palette.data else Color.Transparent, RoundedCornerShape(4.dp))
            .border(BorderStroke(1.dp, if (primary && enabled) Palette.data else color), RoundedCornerShape(4.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, color = color, fontFamily = BoardFont, fontSize = 13.sp,
            fontWeight = if (primary) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center,
        )
    }
}

/** A full-window dim layer that takes every pointer event, so nothing underneath can be clicked. */
@Composable
fun Scrim(content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) awaitPointerEvent().changes.forEach { it.consume() }
            }
        },
        contentAlignment = Alignment.Center,
        content = { content() },
    )
}

fun partLabel(part: String): String {
    val type = Catalog.parts.first { it.name == part }
    return type.displayName ?: Shapes.of(type.create()).name
}

fun lectureLabel(lecture: String) = if (lecture.isEmpty()) "" else "Lecture $lecture"

