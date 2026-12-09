package edu.uconn.cpubuilder.ui.board

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.TextStyle
import edu.uconn.cpubuilder.board.BlockShape
import edu.uconn.cpubuilder.board.Outline
import edu.uconn.cpubuilder.board.Placement
import edu.uconn.cpubuilder.board.PortAnchor
import edu.uconn.cpubuilder.board.Shapes
import edu.uconn.cpubuilder.board.Side
import edu.uconn.cpubuilder.core.circuit.SignalKind
import edu.uconn.cpubuilder.ui.theme.BoardFont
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
            Outline.RECT -> addRoundRect(RoundRect(x, y, x + w, y + h, CornerRadius(2f)))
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
    val effect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(8f, 6f)) else null
    drawPath(path, stroke, style = Stroke(strokeWidth, pathEffect = effect))
}

private fun inward(side: Side) = when (side) {
    Side.LEFT -> Offset(1f, 0f)
    Side.RIGHT -> Offset(-1f, 0f)
    Side.TOP -> Offset(0f, 1f)
    Side.BOTTOM -> Offset(0f, -1f)
}

private const val LABEL_ZOOM = 0.6f

private class PortLabel(val anchor: PortAnchor, val inside: Boolean)

private fun portLabels(shape: BlockShape, zoom: Float): List<PortLabel> {
    if (zoom < LABEL_ZOOM || shape.labelAbove) return emptyList()
    return shape.anchors.mapNotNull { anchor ->
        when {
            anchor.side == Side.TOP || anchor.side == Side.BOTTOM -> PortLabel(anchor, inside = false)
            anchor.labelInside -> PortLabel(anchor, inside = true)
            else -> null
        }
    }
}

/** The row (in cells from the top) for the block label: the free row nearest [preferred], or null if none. */
private fun freeLabelRow(shape: BlockShape, labels: List<PortLabel>, preferred: Float): Float? {
    val occupied = labels.filter { it.inside }.map { it.anchor.dy.toFloat() }
    val rows = generateSequence(1f) { it + 0.5f }.takeWhile { it <= shape.height - 1f }
    return rows.filter { row -> occupied.all { abs(it - row) >= 1f } }.minByOrNull { abs(it - preferred) }
}

fun DrawScope.drawBlock(placement: Placement, view: ViewTransform, selected: Boolean, measurer: TextMeasurer) {
    val component = placement.component
    val shape = Shapes.of(component)
    val c = view.cellPx
    val origin = view.toPx(placement.origin)
    val portStyle = TextStyle(fontFamily = BoardFont, fontSize = (c * 0.6f).toSp(), color = Palette.secondaryText)
    val blockStyle = TextStyle(fontFamily = BoardFont, fontSize = (c * 0.72f).toSp(), color = Palette.text)

    val stroke = when {
        selected -> Palette.selectedStroke
        placement.locked -> Palette.secondaryText
        else -> Palette.blockStroke
    }
    drawOutline(shape, origin.x, origin.y, c, Palette.blockFill, stroke, if (selected) 2.5f else 1.5f)
    if (placement.locked) drawLock(Offset(origin.x + 0.1f * c, origin.y - 0.95f * c), 0.85f * c)

    val kinds = (component.inputs + component.outputs).associate { it.name to it.kind }
    val dotRadius = max(2.5f, c * 0.2f)
    for (anchor in shape.anchors) {
        val point = view.toPx(placement.origin.x + anchor.dx.toFloat(), placement.origin.y + anchor.dy.toFloat())
        val stub = stubLength(shape, anchor)
        val color = kindColor(kinds.getValue(anchor.port))
        if (stub > 0f) {
            val d = inward(anchor.side)
            drawLine(Palette.blockStroke, point, Offset(point.x + d.x * stub * c, point.y + d.y * stub * c), 1.5f)
        }
        drawCircle(color, dotRadius, point)
    }

    val labels = portLabels(shape, view.zoom)
    for (label in labels) drawPortLabel(label, shape, origin, c, measurer, portStyle)

    val text = shape.label
    if (text.isNotEmpty()) {
        val available = (if (shape.outline == Outline.OVAL) shape.width * c * 0.85f else shape.width * c) - 4f
        var layout = measurer.measure(text, blockStyle, softWrap = false, maxLines = 1)
        if (layout.size.width > available) {
            val fitted = blockStyle.copy(fontSize = blockStyle.fontSize * (available / layout.size.width))
            layout = measurer.measure(text, fitted, softWrap = false, maxLines = 1)
        }
        val preferred = if (shape.outline == Outline.RECT && shape.width >= 5) shape.height - 1.5f else shape.height / 2f
        val row = if (shape.labelAbove) null else if (labels.isEmpty()) preferred else freeLabelRow(shape, labels, preferred)
        val x = origin.x + (shape.width * c - layout.size.width) / 2
        val y = if (row != null) origin.y + row * c - layout.size.height / 2 else origin.y - layout.size.height - dotRadius - 1f
        drawText(layout, topLeft = Offset(x, y))
    }
}

/** A small padlock with its top-left corner at [at]. */
private fun DrawScope.drawLock(at: Offset, size: Float) {
    val width = max(1.5f, size * 0.12f)
    drawArc(
        Palette.secondaryText, 180f, 180f, false,
        Offset(at.x + size * 0.2f, at.y), Size(size * 0.6f, size * 0.6f), style = Stroke(width),
    )
    drawRoundRect(
        Palette.secondaryText, Offset(at.x, at.y + size * 0.4f), Size(size, size * 0.6f), CornerRadius(size * 0.1f),
    )
}

fun DrawScope.drawHighlight(placement: Placement, view: ViewTransform) {
    val shape = Shapes.of(placement.component)
    val c = view.cellPx
    val origin = view.toPx(placement.origin)
    val topLeft = Offset(origin.x - 0.5f * c, origin.y - 0.5f * c)
    val size = Size((shape.width + 1) * c, (shape.height + 1) * c)
    drawRoundRect(Palette.control.copy(alpha = 0.18f), topLeft, size, CornerRadius(0.5f * c))
    drawRoundRect(Palette.control, topLeft, size, CornerRadius(0.5f * c), style = Stroke(3f))
}

fun DrawScope.drawFailureRing(placement: Placement, view: ViewTransform) {
    val shape = Shapes.of(placement.component)
    val c = view.cellPx
    val origin = view.toPx(placement.origin)
    drawRoundRect(
        Palette.invalid, Offset(origin.x - 0.5f * c, origin.y - 0.5f * c),
        Size((shape.width + 1) * c, (shape.height + 1) * c), CornerRadius(0.5f * c), style = Stroke(3f),
    )
}

private fun DrawScope.drawPortLabel(
    label: PortLabel,
    shape: BlockShape,
    origin: Offset,
    c: Float,
    measurer: TextMeasurer,
    style: TextStyle,
) {
    val anchor = label.anchor
    val layout = measurer.measure(
        anchor.port, if (label.inside) style else style.copy(color = Palette.control), softWrap = false, maxLines = 1,
    )
    val stub = stubLength(shape, anchor) * c
    val pad = 4f
    val ax = origin.x + anchor.dx * c
    val ay = origin.y + anchor.dy * c
    val centeredY = ay - layout.size.height / 2f
    val topLeft = when (anchor.side) {
        Side.LEFT -> Offset(ax + stub + pad, centeredY)
        Side.RIGHT -> Offset(ax - stub - pad - layout.size.width, centeredY)
        Side.TOP -> Offset(ax + pad, ay - layout.size.height - 1f)
        Side.BOTTOM -> Offset(ax + pad, ay + 1f)
    }
    drawText(layout, topLeft = topLeft)
}

fun opposite(side: Side) = when (side) {
    Side.LEFT -> Side.RIGHT
    Side.RIGHT -> Side.LEFT
    Side.TOP -> Side.BOTTOM
    Side.BOTTOM -> Side.TOP
}
