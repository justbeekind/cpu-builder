package edu.uconn.cpubuilder.ui.frame

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.awt.Cursor
import java.awt.Dimension
import java.awt.MouseInfo
import java.awt.Rectangle
import java.awt.Window

enum class ResizeEdge { N, S, E, W, NE, NW, SE, SW }

/** The window bounds after dragging [edge] by ([dx], [dy]) screen pixels from [start], never smaller than [min]; a west or north drag that hits the minimum keeps the opposite edge fixed. Pure, no AWT calls besides the data classes. */
fun resizedBounds(start: Rectangle, edge: ResizeEdge, dx: Int, dy: Int, min: Dimension): Rectangle {
    val east = edge == ResizeEdge.E || edge == ResizeEdge.NE || edge == ResizeEdge.SE
    val west = edge == ResizeEdge.W || edge == ResizeEdge.NW || edge == ResizeEdge.SW
    val north = edge == ResizeEdge.N || edge == ResizeEdge.NE || edge == ResizeEdge.NW
    val south = edge == ResizeEdge.S || edge == ResizeEdge.SE || edge == ResizeEdge.SW
    var x = start.x
    var y = start.y
    var width = start.width
    var height = start.height
    if (east) width = maxOf(min.width, start.width + dx)
    if (west) {
        width = maxOf(min.width, start.width - dx)
        x = start.x + start.width - width
    }
    if (south) height = maxOf(min.height, start.height + dy)
    if (north) {
        height = maxOf(min.height, start.height - dy)
        y = start.y + start.height - height
    }
    return Rectangle(x, y, width, height)
}

private fun cursorFor(edge: ResizeEdge) = Cursor.getPredefinedCursor(
    when (edge) {
        ResizeEdge.N -> Cursor.N_RESIZE_CURSOR
        ResizeEdge.S -> Cursor.S_RESIZE_CURSOR
        ResizeEdge.E -> Cursor.E_RESIZE_CURSOR
        ResizeEdge.W -> Cursor.W_RESIZE_CURSOR
        ResizeEdge.NE -> Cursor.NE_RESIZE_CURSOR
        ResizeEdge.NW -> Cursor.NW_RESIZE_CURSOR
        ResizeEdge.SE -> Cursor.SE_RESIZE_CURSOR
        ResizeEdge.SW -> Cursor.SW_RESIZE_CURSOR
    },
)

@Composable
private fun BoxScope.Handle(window: Window, edge: ResizeEdge, align: Alignment, modifier: Modifier) {
    Box(
        modifier.align(align)
            .pointerHoverIcon(PointerIcon(cursorFor(edge)))
            .pointerInput(edge) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    val origin = MouseInfo.getPointerInfo().location
                    val start = window.bounds
                    do {
                        val event = awaitPointerEvent()
                        val at = MouseInfo.getPointerInfo().location
                        window.bounds = resizedBounds(start, edge, at.x - origin.x, at.y - origin.y, window.minimumSize)
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                }
            },
    )
}

/** Invisible 5 dp strips on the four edges and 12 dp squares on the four corners (the bottom-right one 16 dp) that resize [window] by dragging; shows the matching AWT resize cursor on hover. */
@Composable
fun BoxScope.ResizeHandles(window: Window) {
    val strip: Dp = 5.dp
    Handle(window, ResizeEdge.N, Alignment.TopCenter, Modifier.fillMaxWidth().height(strip))
    Handle(window, ResizeEdge.S, Alignment.BottomCenter, Modifier.fillMaxWidth().height(strip))
    Handle(window, ResizeEdge.W, Alignment.CenterStart, Modifier.fillMaxHeight().width(strip))
    Handle(window, ResizeEdge.E, Alignment.CenterEnd, Modifier.fillMaxHeight().width(strip))
    Handle(window, ResizeEdge.NW, Alignment.TopStart, Modifier.size(12.dp))
    Handle(window, ResizeEdge.NE, Alignment.TopEnd, Modifier.size(12.dp))
    Handle(window, ResizeEdge.SW, Alignment.BottomStart, Modifier.size(12.dp))
    Handle(window, ResizeEdge.SE, Alignment.BottomEnd, Modifier.size(16.dp))
}
