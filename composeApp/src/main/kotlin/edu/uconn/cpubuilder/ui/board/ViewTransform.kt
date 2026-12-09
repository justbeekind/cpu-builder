package edu.uconn.cpubuilder.ui.board

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.board.Placement
import edu.uconn.cpubuilder.board.Shapes

/** Maps between board-local pixels and cell units. [unit] is the pixel size of one cell at zoom 1. */
data class ViewTransform(val pan: Offset = Offset.Zero, val zoom: Float = 1f, val unit: Float = 16f) {
    val cellPx: Float get() = unit * zoom

    fun toCell(px: Offset) = Offset((px.x - pan.x) / cellPx, (px.y - pan.y) / cellPx)

    fun toPx(x: Float, y: Float) = Offset(pan.x + x * cellPx, pan.y + y * cellPx)

    fun toPx(cell: Cell) = toPx(cell.x.toFloat(), cell.y.toFloat())

    /** The same view at [newZoom] (clamped) with the cell under [point] left where it is. */
    fun zoomAbout(point: Offset, newZoom: Float): ViewTransform {
        val cell = toCell(point)
        val zoom = newZoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        return copy(pan = Offset(point.x - cell.x * unit * zoom, point.y - cell.y * unit * zoom), zoom = zoom)
    }

    companion object {
        const val MIN_ZOOM = 0.4f
        const val MAX_ZOOM = 2.5f
    }
}

/**
 * A view that shows every placement inside [viewport] pixels, zoomed out only as far as needed and centred,
 * or null when they already fit at full zoom without panning. The area keeps a margin for wires and value chips.
 */
fun fitPlacements(placements: Collection<Placement>, viewport: Size, unit: Float): ViewTransform? {
    if (placements.isEmpty()) return null
    val shapes = placements.associateWith { Shapes.of(it.component) }
    val left = placements.minOf { it.origin.x } - FIT_MARGIN
    val top = placements.minOf { it.origin.y } - FIT_MARGIN
    val right = placements.maxOf { it.origin.x + shapes.getValue(it).width } + FIT_MARGIN_RIGHT
    val bottom = placements.maxOf { it.origin.y + shapes.getValue(it).height } + FIT_MARGIN
    if (left >= 0 && top >= 0 && right * unit <= viewport.width && bottom * unit <= viewport.height) return null
    val zoom = minOf(
        viewport.width / ((right - left) * unit),
        viewport.height / ((bottom - top) * unit),
        1f,
    ).coerceAtLeast(ViewTransform.MIN_ZOOM)
    val cell = unit * zoom
    return ViewTransform(
        Offset((viewport.width - (right - left) * cell) / 2 - left * cell, (viewport.height - (bottom - top) * cell) / 2 - top * cell),
        zoom, unit,
    )
}

private const val FIT_MARGIN = 2
private const val FIT_MARGIN_RIGHT = 8
