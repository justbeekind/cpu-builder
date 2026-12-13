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
        const val MIN_ZOOM = 0.25f
        const val MAX_ZOOM = 2.5f
    }
}

/** The view that fits [placements] and its margin in [viewport] pixels at the zoom [zoomFor] picks, centred; [rightReserve] is pixels kept free on the right at a given cell size. */
private fun centred(
    placements: Collection<Placement>, viewport: Size, unit: Float, rightReserve: (Float) -> Float, zoomFor: (Float) -> Float,
): ViewTransform {
    val shapes = placements.associateWith { Shapes.of(it.component) }
    val left = placements.minOf { it.origin.x } - FIT_MARGIN
    val top = placements.minOf { it.origin.y } - FIT_MARGIN
    val right = placements.maxOf { it.origin.x + shapes.getValue(it).width } + FIT_MARGIN
    val bottom = placements.maxOf { it.origin.y + shapes.getValue(it).height } + FIT_MARGIN
    val width = (right - left) * unit
    val height = (bottom - top) * unit
    var zoom = zoomFor(minOf(viewport.width / width, viewport.height / height))
    repeat(2) {
        zoom = zoomFor(minOf((viewport.width - rightReserve(unit * zoom)) / width, viewport.height / height))
    }
    val cell = unit * zoom
    val usedWidth = (right - left) * cell + rightReserve(cell)
    return ViewTransform(
        Offset((viewport.width - usedWidth) / 2 - left * cell, (viewport.height - (bottom - top) * cell) / 2 - top * cell),
        zoom, unit,
    )
}

/**
 * A view that shows every placement inside [viewport] pixels, centred, with a margin of 2 cells: zoomed in as far as [FIT_MAX_ZOOM] ([SMALL_BOARD_FIT_MAX_ZOOM] under [SMALL_BOARD_BLOCKS] blocks)
 * when the circuit is small, zoomed out as far as needed (down to the minimum zoom) when it is large. [rightReserve] is the room in pixels
 * the value tags to the right of the circuit need at a given cell size. Null when there is nothing to fit.
 */
fun fitPlacements(placements: Collection<Placement>, viewport: Size, unit: Float, rightReserve: (Float) -> Float = { 0f }): ViewTransform? {
    if (placements.isEmpty()) return null
    val cap = if (placements.size < SMALL_BOARD_BLOCKS) SMALL_BOARD_FIT_MAX_ZOOM else FIT_MAX_ZOOM
    return centred(placements, viewport, unit, rightReserve) { it.coerceIn(ViewTransform.MIN_ZOOM, cap) }
}

/** Zoom 1 with the centre of the circuit in the centre of [viewport]. */
fun actualSizeView(placements: Collection<Placement>, viewport: Size, unit: Float): ViewTransform =
    if (placements.isEmpty()) ViewTransform(Offset(viewport.width / 2, viewport.height / 2), 1f, unit) else centred(placements, viewport, unit, { 0f }) { 1f }

/** Whether a board area that was fitted at [fitted] and is now [now] should be fitted again: only when the player has not moved the view and a side changed by more than [threshold] pixels. */
fun shouldRefit(fitted: Size?, now: Size, touched: Boolean, threshold: Float): Boolean =
    fitted != null && !touched && !now.isEmpty() &&
        (kotlin.math.abs(now.width - fitted.width) > threshold || kotlin.math.abs(now.height - fitted.height) > threshold)

const val FIT_MAX_ZOOM = 2f

/** A board with fewer blocks than this is fitted no larger than [SMALL_BOARD_FIT_MAX_ZOOM], so a two-block level does not open at 200%. */
const val SMALL_BOARD_BLOCKS = 6
const val SMALL_BOARD_FIT_MAX_ZOOM = 1.25f
private const val FIT_MARGIN = 2
