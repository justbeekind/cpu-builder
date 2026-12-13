package edu.uconn.cpubuilder.ui.theme

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp

/** Four 10 dp L-shaped marks, 1 dp thick, sitting exactly on the outer corners of the drawing area. */
fun DrawScope.drawCornerMarks() {
    val t = 1.dp.roundToPx().coerceAtLeast(1).toFloat()
    val arm = 10.dp.toPx()
    val mark = Palette.cornerMark
    for (right in listOf(false, true)) for (bottom in listOf(false, true)) {
        val x = if (right) size.width - arm else 0f
        val y = if (bottom) size.height - arm else 0f
        drawRect(mark, Offset(x, if (bottom) size.height - t else 0f), Size(arm, t))
        drawRect(mark, Offset(if (right) size.width - t else 0f, y), Size(t, arm))
    }
}

fun Modifier.cornerMarks(): Modifier = drawWithContent {
    drawContent()
    drawCornerMarks()
}
