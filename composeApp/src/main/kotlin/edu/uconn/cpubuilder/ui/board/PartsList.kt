package edu.uconn.cpubuilder.ui.board

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.uconn.cpubuilder.core.components.Catalog
import edu.uconn.cpubuilder.core.components.Constant
import edu.uconn.cpubuilder.ui.PartDrag
import edu.uconn.cpubuilder.ui.WorkbenchUi
import edu.uconn.cpubuilder.ui.theme.BoardFont
import edu.uconn.cpubuilder.ui.theme.Palette
import kotlin.math.min

val PART_ROW_HEIGHT = 44.dp

fun partLabel(type: String): String {
    val component = Catalog.create(type) ?: return type
    return when {
        component is Constant -> "Constant ${component.value}"
        type == "AndGate" -> "AND"
        else -> Shapes.of(component).label.ifEmpty { type }
    }
}

@Composable
fun PartsList(ui: WorkbenchUi, onDrop: (type: String, windowPos: Offset) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.background(Palette.panelBackground)) {
        for (part in Catalog.parts) PartRow(part.type, ui, onDrop)
    }
}

@Composable
private fun PartRow(type: String, ui: WorkbenchUi, onDrop: (String, Offset) -> Unit) {
    val rowOrigin = remember { floatArrayOf(0f, 0f) }
    val shape = remember(type) { Shapes.of(Catalog.create(type)!!) }
    Row(
        Modifier
            .fillMaxWidth()
            .height(PART_ROW_HEIGHT)
            .onGloballyPositioned {
                val p = it.positionInWindow()
                rowOrigin[0] = p.x
                rowOrigin[1] = p.y
            }
            .pointerInput(type) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var moved = false
                    var started = false
                    var cancelled = false
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        val window = Offset(rowOrigin[0], rowOrigin[1]) + change.position
                        if (!change.pressed) {
                            if (started && !cancelled) onDrop(type, window)
                            ui.partDrag = null
                            break
                        }
                        if ((change.position - down.position).getDistance() > 4f) moved = true
                        if (moved && !cancelled) {
                            if (started && ui.partDrag == null) {
                                cancelled = true
                            } else {
                                ui.partDrag = PartDrag(type, window)
                                started = true
                            }
                        }
                    }
                }
            }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Canvas(Modifier.size(40.dp, 30.dp)) {
            val c = min(size.width / shape.width, size.height / shape.height) * 0.9f
            val x = (size.width - shape.width * c) / 2
            val y = (size.height - shape.height * c) / 2
            drawOutline(shape, x, y, c, Palette.blockFill, Palette.blockStroke, 1.5f)
        }
        Text(partLabel(type), color = Palette.text, fontFamily = BoardFont, fontSize = 13.sp)
    }
}
