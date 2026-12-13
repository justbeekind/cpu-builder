package edu.uconn.cpubuilder.ui.board

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import edu.uconn.cpubuilder.board.BlockShape
import edu.uconn.cpubuilder.board.Outline
import edu.uconn.cpubuilder.board.Placement
import edu.uconn.cpubuilder.board.PortAnchor
import edu.uconn.cpubuilder.board.Shapes
import edu.uconn.cpubuilder.board.Side
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.SignalKind
import androidx.compose.ui.unit.dp
import edu.uconn.cpubuilder.ui.theme.Palette
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

fun kindColor(kind: SignalKind) = if (kind == SignalKind.DATA) Palette.data else Palette.control

private fun chord(radius: Float, offset: Float) = sqrt(max(0f, radius * radius - offset * offset))

/** Cells from [anchor] inward along its axis to the block outline; 0 when the anchor already sits on it. */
fun stubLength(shape: BlockShape, anchor: PortAnchor): Float {
    val w = shape.width.toFloat()
    val h = shape.height.toFloat()
    val dx = anchor.dx.toFloat()
    val dy = anchor.dy.toFloat()
    val horizontal = anchor.side == Side.LEFT || anchor.side == Side.RIGHT
    return when (shape.outline) {
        Outline.RECT -> 0f
        Outline.PILL -> {
            val r = min(w, h) / 2
            val (d, length) = if (horizontal) dy to h else dx to w
            when {
                d < r -> r - chord(r, r - d)
                d > length - r -> r - chord(r, d - (length - r))
                else -> 0f
            }
        }
        Outline.OVAL -> if (horizontal) (w / 2) * (1 - chord(1f, (dy - h / 2) / (h / 2))) else (h / 2) * (1 - chord(1f, (dx - w / 2) / (w / 2)))
        Outline.TRAPEZOID -> {
            val q = h / 4
            when (anchor.side) {
                Side.LEFT -> 0f
                Side.RIGHT -> when {
                    dy < q -> w * (1 - dy / q)
                    dy > h - q -> w * (1 - (h - dy) / q)
                    else -> 0f
                }
                Side.TOP, Side.BOTTOM -> q * dx / w
            }
        }
        Outline.GATE -> {
            val r = h / 2
            when (anchor.side) {
                Side.LEFT -> 0f
                Side.RIGHT -> r - chord(r, dy - r)
                Side.TOP, Side.BOTTOM -> if (dx <= w - r) 0f else r - chord(r, dx - (w - r))
            }
        }
    }
}

fun outlinePath(shape: BlockShape, x: Float, y: Float, c: Float): Path {
    val w = shape.width * c
    val h = shape.height * c
    return Path().apply {
        when (shape.outline) {
            Outline.RECT -> addRoundRect(RoundRect(x, y, x + w, y + h, CornerRadius(3f * c / 16f)))
            Outline.PILL -> addRoundRect(RoundRect(x, y, x + w, y + h, CornerRadius(min(w, h) / 2)))
            Outline.OVAL -> addOval(Rect(x, y, x + w, y + h))
            Outline.TRAPEZOID -> {
                val inset = h / 4
                moveTo(x, y)
                lineTo(x + w, y + inset)
                lineTo(x + w, y + h - inset)
                lineTo(x, y + h)
                lineTo(x, y + h / 2 + h / 8)
                lineTo(x + c, y + h / 2)
                lineTo(x, y + h / 2 - h / 8)
                close()
            }
            Outline.GATE -> {
                val r = h / 2
                moveTo(x, y)
                lineTo(x + w - r, y)
                arcTo(Rect(x + w - 2 * r, y, x + w, y + h), -90f, 180f, false)
                lineTo(x, y + h)
                close()
            }
        }
    }
}

fun DrawScope.drawOutline(
    shape: BlockShape,
    x: Float,
    y: Float,
    c: Float,
    fill: Color?,
    stroke: Color,
    strokeWidth: Float,
    dashed: Boolean = false,
) {
    val path = outlinePath(shape, x, y, c)
    if (fill != null) drawPath(path, fill)
    val effect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())) else null
    drawPath(path, stroke, style = Stroke(strokeWidth, pathEffect = effect))
}

private fun inward(side: Side) = when (side) {
    Side.LEFT -> Offset(1f, 0f)
    Side.RIGHT -> Offset(-1f, 0f)
    Side.TOP -> Offset(0f, 1f)
    Side.BOTTOM -> Offset(0f, -1f)
}

fun DrawScope.drawBlock(
    placement: Placement,
    outline: Path,
    view: ViewTransform,
    selected: Boolean,
    connected: Set<PortRef>,
) {
    val component = placement.component
    val shape = Shapes.of(component)
    val c = view.cellPx
    val origin = view.toPx(placement.origin)
    val k = c / 16f

    val stroke = when {
        selected -> Palette.selected
        placement.locked -> Palette.textDim
        else -> Palette.glyphStroke
    }
    val strokeWidth = if (selected) maxOf(2.dp.toPx(), k) else k
    withTransform({
        translate(view.pan.x, view.pan.y)
        scale(c, c, Offset.Zero)
    }) {
        drawPath(outline, Palette.bgPart)
        drawPath(outline, stroke, style = Stroke(strokeWidth / c))
    }
    if (placement.locked) drawLock(Offset(origin.x + 0.1f * c, origin.y - 0.95f * c), 0.85f * c, placement.lockOpen)

    val dotRadius = 2f * k
    for (anchor in shape.anchors) {
        val point = view.toPx(placement.origin.x + anchor.dx.toFloat(), placement.origin.y + anchor.dy.toFloat())
        val stub = stubLength(shape, anchor)
        val port = component.outputs.firstOrNull { it.name == anchor.port } ?: component.inputs.first { it.name == anchor.port }
        val color = kindColor(port.kind)
        if (stub > 0f) {
            val d = inward(anchor.side)
            drawLine(Palette.glyphStroke, point, Offset(point.x + d.x * stub * c, point.y + d.y * stub * c), 1.5f * k)
        }
        if (PortRef(placement.id, anchor.port) !in connected) drawCircle(color, dotRadius, point)
    }
}

/** A small padlock with its top-left corner at [at]. */
private fun DrawScope.drawLock(at: Offset, size: Float, open: Boolean) {
    val width = max(1.5f, size * 0.12f)
    if (open) {
        val left = at.x + size * 0.2f
        val top = at.y - size * 0.3f
        drawArc(Palette.textDim, 180f, 180f, false, Offset(left, top), Size(size * 0.6f, size * 0.6f), style = Stroke(width))
        drawLine(Palette.textDim, Offset(left + size * 0.6f, top + size * 0.3f), Offset(left + size * 0.6f, at.y + size * 0.4f), width)
    } else {
        drawArc(
            Palette.textDim, 180f, 180f, false,
            Offset(at.x + size * 0.2f, at.y), Size(size * 0.6f, size * 0.6f), style = Stroke(width),
        )
    }
    drawRoundRect(
        Palette.textDim, Offset(at.x, at.y + size * 0.4f), Size(size, size * 0.6f), CornerRadius(size * 0.1f),
    )
}

fun DrawScope.drawHighlight(placement: Placement, view: ViewTransform) {
    val shape = Shapes.of(placement.component)
    val c = view.cellPx
    val origin = view.toPx(placement.origin)
    val topLeft = Offset(origin.x - 0.5f * c, origin.y - 0.5f * c)
    val size = Size((shape.width + 1) * c, (shape.height + 1) * c)
    drawRoundRect(Palette.controlWash, topLeft, size, CornerRadius(0.5f * c))
    drawRoundRect(Palette.control, topLeft, size, CornerRadius(0.5f * c), style = Stroke(3.dp.toPx()))
}

fun DrawScope.drawFailureRing(placement: Placement, view: ViewTransform) {
    val shape = Shapes.of(placement.component)
    val c = view.cellPx
    val origin = view.toPx(placement.origin)
    drawRoundRect(
        Palette.invalid, Offset(origin.x - 0.5f * c, origin.y - 0.5f * c),
        Size((shape.width + 1) * c, (shape.height + 1) * c), CornerRadius(0.5f * c), style = Stroke(2f * c / 16f),
    )
}

fun opposite(side: Side) = when (side) {
    Side.LEFT -> Side.RIGHT
    Side.RIGHT -> Side.LEFT
    Side.TOP -> Side.BOTTOM
    Side.BOTTOM -> Side.TOP
}
