package edu.uconn.cpubuilder.ui.board

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.board.hasCrowdedOutputs
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.state.BoardState
import edu.uconn.cpubuilder.state.RunState
import edu.uconn.cpubuilder.ui.theme.BoardFont
import edu.uconn.cpubuilder.ui.theme.Palette
import kotlin.math.sign

const val CHIP_ZOOM = 0.6f

fun formatValue(value: Int?, width: Int): String = when {
    value == null -> "?"
    width == 32 -> "0x%08X".format(value)
    width == 5 -> value.toString()
    else -> Integer.toBinaryString(value and ((1 shl width) - 1)).padStart(width, '0')
}

/** The value arriving at [port] of [id]: an output's own value, or the value of the output that drives an input. */
fun portValue(state: BoardState, run: RunState, id: String, port: String, isOutput: Boolean): Int? {
    val ref = PortRef(id, port)
    val source = if (isOutput) ref else state.wires.firstOrNull { it.to == ref }?.from
    return source?.let(run.values::get)
}

fun wireIsLive(run: RunState, from: PortRef) = run.wiringErrors.isEmpty() && from in run.values

fun DrawScope.drawValueChips(
    state: BoardState,
    paths: Map<Wire, List<Cell>>,
    run: RunState, view: ViewTransform,
    measurer: TextMeasurer,
    /** Blocks whose chips would overlap draw them only when listed here (selected or hovered). */
    revealed: Set<String> = emptySet(),
) {
    if (view.zoom < CHIP_ZOOM || run.wiringErrors.isNotEmpty()) return
    val c = view.cellPx
    val style = TextStyle(fontFamily = BoardFont, fontSize = (c * 0.6f).toSp(), color = Palette.text)
    for ((from, wires) in state.wires.groupBy { it.from }) {
        val placement = state.placements.getValue(from.component)
        if (hasCrowdedOutputs(placement.component) && from.component !in revealed) continue
        val port = placement.component.outputs.first { it.name == from.port }
        val value = run.values[from]
        val path = paths.getValue(wires.first())
        val start = view.toPx(path[0])
        val next = view.toPx(path[1])
        val dx = (next.x - start.x).sign
        val dy = (next.y - start.y).sign

        val layout = measurer.measure(formatValue(value, port.width), style, softWrap = false, maxLines = 1)
        val padX = c * 0.3f
        val padY = c * 0.15f
        val size = Size(layout.size.width + 2 * padX, layout.size.height + 2 * padY)
        val gap = c * 0.35f
        val topLeft = Offset(
            when {
                dx > 0 -> start.x + gap
                dx < 0 -> start.x - gap - size.width
                else -> start.x - size.width / 2
            },
            when {
                dy > 0 -> start.y + gap
                dy < 0 -> start.y - gap - size.height
                else -> start.y - size.height / 2
            },
        )
        val border: Color = if (value == null) Palette.secondaryText else kindColor(port.kind)
        drawRoundRect(Palette.panelBackground, topLeft, size, CornerRadius(c * 0.25f))
        drawRoundRect(border, topLeft, size, CornerRadius(c * 0.25f), style = Stroke(1f))
        drawText(layout, topLeft = topLeft + Offset(padX, padY))
    }
}
