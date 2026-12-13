package edu.uconn.cpubuilder.ui.board

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.uconn.cpubuilder.board.CONTROL_GROUP
import edu.uconn.cpubuilder.board.Shapes
import edu.uconn.cpubuilder.board.groupedParts
import edu.uconn.cpubuilder.board.partLabel
import edu.uconn.cpubuilder.board.variantLabel
import edu.uconn.cpubuilder.core.components.PartType
import edu.uconn.cpubuilder.ui.PartDrag
import edu.uconn.cpubuilder.ui.WorkbenchUi
import edu.uconn.cpubuilder.ui.theme.Corner
import edu.uconn.cpubuilder.ui.theme.Palette
import edu.uconn.cpubuilder.ui.theme.ScrollColumn
import edu.uconn.cpubuilder.ui.theme.SectionLabel
import edu.uconn.cpubuilder.ui.theme.Type
import edu.uconn.cpubuilder.ui.theme.pressable
import edu.uconn.cpubuilder.ui.theme.rememberInteractionState
import kotlin.math.min

@Composable
fun PartsList(
    parts: List<PartType>,
    ui: WorkbenchUi,
    onDrop: (type: String, windowPos: Offset) -> Unit,
    modifier: Modifier = Modifier,
    /** How many of a part can still be placed; null is unlimited. */
    remaining: (String) -> Int? = { null },
) {
    ScrollColumn(
        modifier
            .background(Palette.bgPanel)
            .drawBehind { drawRect(Palette.line, Offset(size.width - 1.dp.toPx(), 0f), Size(1.dp.toPx(), size.height)) },
        contentModifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
    ) {
        for ((group, members) in groupedParts(parts)) {
            SectionLabel(
                group, Modifier.padding(start = 14.dp, top = 10.dp, bottom = 4.dp),
                if (group == CONTROL_GROUP) Palette.control else Palette.textDim,
            )
            for (part in members) PartRow(part, ui, remaining(part.name), onDrop, variantLabel(part, parts))
        }
    }
}

@Composable
private fun PartRow(part: PartType, ui: WorkbenchUi, left: Int?, onDrop: (String, Offset) -> Unit, variant: String?) {
    val available = left == null || left > 0
    val rowOrigin = remember { floatArrayOf(0f, 0f) }
    val type = part.name
    val shape = remember(type) { Shapes.of(part.create()) }
    val state = rememberInteractionState(available)
    val fullName = partLabel(part, shape.name)
    val textColor = if (available) Palette.text else Palette.textDisabled
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .heightIn(min = 27.dp)
            .onGloballyPositioned {
                val p = it.positionInWindow()
                rowOrigin[0] = p.x
                rowOrigin[1] = p.y
                val center = Offset(p.x + it.size.width / 2f, p.y + it.size.height / 2f)
                if (ui.partRowCenters[type] != center) ui.partRowCenters[type] = center
            }
            .pressable(state, Corner.Well.radius)
            .focusable(available, state.source)
            .onKeyEvent {
                val activate = it.type == KeyEventType.KeyDown && (it.key == Key.Enter || it.key == Key.Spacebar)
                if (activate && !ui.boardBounds.isEmpty) onDrop(type, ui.boardBounds.center)
                activate
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = fullName
                if (!available) disabled()
            }
            .background(state.fill(Color.Transparent), Corner.Well.shape)
            .pointerInput(type, available) {
                if (!available) return@pointerInput
                val slop = 4.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val press = state.press(down.position)
                    var moved = false
                    var started = false
                    var cancelled = false
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            val window = Offset(rowOrigin[0], rowOrigin[1]) + change.position
                            if (!change.pressed) {
                                if (started && !cancelled) onDrop(type, window)
                                ui.partDrag = null
                                break
                            }
                            if ((change.position - down.position).getDistance() > slop) moved = true
                            if (moved && !cancelled) {
                                if (started && ui.partDrag == null) {
                                    cancelled = true
                                } else {
                                    ui.partDrag = PartDrag(type, window)
                                    started = true
                                }
                            }
                        }
                    } finally {
                        state.release(press)
                    }
                }
            }
            .padding(start = if (variant != null) 24.dp else 10.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Canvas(Modifier.size(22.dp, 16.dp)) {
            val c = min(size.width / shape.width, size.height / shape.height) * 0.9f
            val x = (size.width - shape.width * c) / 2
            val y = (size.height - shape.height * c) / 2
            val stroke = if (available) Palette.glyphStroke else Palette.glyphStrokeDimmed
            if (type == "ImmGen") {
                val w = size.width * 0.9f
                val h = w * 0.5f
                val topLeft = Offset((size.width - w) / 2, (size.height - h) / 2)
                drawOval(Palette.glyphFill, topLeft, Size(w, h))
                drawOval(stroke, topLeft, Size(w, h), style = Stroke(1.1.dp.toPx()))
            } else {
                drawOutline(shape, x, y, c, Palette.glyphFill, stroke, 1.1.dp.toPx())
            }
        }
        Text(
            variant ?: fullName, Modifier.weight(1f).padding(vertical = 5.dp),
            textColor, style = Type.control, maxLines = if (variant != null) 2 else 1, overflow = TextOverflow.Ellipsis,
        )
        if (left != null) Text("×$left", color = if (available) Palette.textDim else Palette.textDisabled, style = Type.caption)
    }
}
