package edu.uconn.cpubuilder.ui.board

import androidx.compose.ui.geometry.Offset
import edu.uconn.cpubuilder.board.Cell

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
