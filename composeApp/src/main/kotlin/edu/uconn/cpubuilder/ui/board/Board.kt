package edu.uconn.cpubuilder.ui.board

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.board.Shapes
import edu.uconn.cpubuilder.board.blockAt
import edu.uconn.cpubuilder.board.footprintFits
import edu.uconn.cpubuilder.board.obstacles
import edu.uconn.cpubuilder.board.portAt
import edu.uconn.cpubuilder.board.portCell
import edu.uconn.cpubuilder.board.portSide
import edu.uconn.cpubuilder.board.route
import edu.uconn.cpubuilder.board.wirePaths
import edu.uconn.cpubuilder.core.circuit.Component
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.core.components.Catalog
import edu.uconn.cpubuilder.state.BoardState
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.RunState
import edu.uconn.cpubuilder.state.Selection
import edu.uconn.cpubuilder.ui.Gesture
import edu.uconn.cpubuilder.ui.WorkbenchUi
import edu.uconn.cpubuilder.ui.theme.BoardFont
import edu.uconn.cpubuilder.ui.theme.Palette
import kotlin.math.max

@Composable
fun Board(
    holder: BoardStateHolder,
    state: BoardState,
    run: RunState,
    ui: WorkbenchUi,
    unit: Float,
    modifier: Modifier = Modifier,
    /** Placement ids to ring in the invalid colour. */
    failed: Set<String> = emptySet(),
    /** Placement ids to tint in the control colour, the block a table level is about. */
    highlighted: Set<String> = emptySet(),
) {
    val paths = remember(state.placements, state.wires) { wirePaths(state.placements, state.wires) }
    val currentPaths by rememberUpdatedState(paths)
    val gestures = remember(holder, ui, unit) { BoardGestures(holder, ui, unit) { currentPaths } }
    val measurer = rememberTextMeasurer()
    Box(
        modifier
            .pointerInput(gestures) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.first()
                        when (event.type) {
                            PointerEventType.Press -> gestures.down(change.position, event.buttons.isSecondaryPressed)
                            PointerEventType.Move -> {
                                gestures.hover(change.position)
                                if (change.pressed) gestures.move(change.position)
                            }
                            PointerEventType.Release -> gestures.up(change.position)
                            PointerEventType.Scroll -> gestures.scroll(change.position, change.scrollDelta.y)
                            PointerEventType.Exit -> gestures.hover(null)
                            else -> Unit
                        }
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) { drawBoard(state, paths, run, ui, unit, measurer, failed, highlighted) }
    }
}

private fun DrawScope.drawBoard(
    state: BoardState,
    paths: Map<Wire, List<Cell>>,
    run: RunState, ui: WorkbenchUi,
    unit: Float,
    measurer: TextMeasurer,
    failed: Set<String>,
    highlighted: Set<String>,
) {
    val view = ui.transform(unit)
    drawRect(Palette.boardBackground)
    drawGrid(view)

    val hover = ui.hover?.let { view.toCell(it) }
    val hoveredBlock = hover?.let { blockAt(state.placements.values, it.x, it.y) }
    val selection = state.selection

    for (wire in state.wires) {
        val attached = hoveredBlock != null && (wire.from.component == hoveredBlock || wire.to.component == hoveredBlock)
        val width = when {
            selection == Selection.Connection(wire) -> 4f
            attached -> 3.5f
            else -> 2f
        }
        drawPolyline(paths.getValue(wire), wireColor(state, run, wire.from), width, view, dashed = false)
    }

    for (placement in state.placements.values) {
        drawBlock(placement, view, selection == Selection.Block(placement.id), measurer)
    }
    for (id in highlighted) state.placements[id]?.let { drawHighlight(it, view) }
    for (id in failed) state.placements[id]?.let { drawFailureRing(it, view) }
    drawValueChips(state, paths, run, view, measurer, setOfNotNull(hoveredBlock, (selection as? Selection.Block)?.id))

    when (val gesture = ui.live(state)) {
        is Gesture.Wiring -> drawWiringPreview(state, gesture, view)
        is Gesture.MoveBlock -> {
            val placement = state.placements.getValue(gesture.id)
            val fits = footprintFits(state.placements.values, placement.component, gesture.origin, gesture.id)
            drawGhost(placement.component, gesture.origin, fits, view)
        }
        else -> Unit
    }

    ui.partDrag?.let { drag ->
        val origin = placementOrigin(drag.type, drag.pos, ui.boardBounds, view) ?: return@let
        val component = Catalog.create(drag.type) ?: return@let
        drawGhost(component, origin, footprintFits(state.placements.values, component, origin), view)
    }

    if (hover != null) drawPortTooltip(state, hover, ui.hover!!, measurer, view)
}

private fun DrawScope.drawGrid(view: ViewTransform) {
    val c = view.cellPx
    var x = ((view.pan.x % c) + c) % c
    while (x < size.width) {
        drawLine(Palette.gridLine, Offset(x, 0f), Offset(x, size.height), 1f)
        x += c
    }
    var y = ((view.pan.y % c) + c) % c
    while (y < size.height) {
        drawLine(Palette.gridLine, Offset(0f, y), Offset(size.width, y), 1f)
        y += c
    }
}

private fun wireColor(state: BoardState, run: RunState, from: PortRef): Color {
    if (!wireIsLive(run, from)) return Palette.deadWire
    val port = state.placements.getValue(from.component).component.outputs.first { it.name == from.port }
    return kindColor(port.kind)
}

private fun DrawScope.drawPolyline(points: List<Cell>, color: Color, width: Float, view: ViewTransform, dashed: Boolean) {
    val path = Path()
    points.forEachIndexed { i, cell ->
        val p = view.toPx(cell)
        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    val effect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(8f, 6f)) else null
    drawPath(path, color, style = Stroke(width, pathEffect = effect))
    if (!dashed) {
        drawCircle(color, max(2.5f, width * 1.2f), view.toPx(points.first()))
        drawCircle(color, max(2.5f, width * 1.2f), view.toPx(points.last()))
    }
}

private fun DrawScope.drawGhost(component: Component<*>, origin: Cell, fits: Boolean, view: ViewTransform) {
    val p = view.toPx(origin)
    drawOutline(Shapes.of(component), p.x, p.y, view.cellPx, null, if (fits) Palette.data else Palette.invalid, 2f, dashed = true)
}

private fun DrawScope.drawWiringPreview(state: BoardState, gesture: Gesture.Wiring, view: ViewTransform) {
    val from = state.placements.getValue(gesture.from.component)
    val output = from.component.outputs.first { it.name == gesture.from.port }
    val pointer = view.toCell(gesture.pointer)
    val target = wireTarget(state, gesture.from, pointer)
    val color = kindColor(output.kind)
    val path = route(
        portCell(from, gesture.from.port), portSide(from, gesture.from.port), target.end, target.endSide, obstacles(state.placements.values),
    )
    drawPolyline(path, color, 2f, view, dashed = true)

    val ringRadius = view.cellPx * 0.45f
    for (placement in state.placements.values) {
        for (input in placement.component.inputs) {
            val ref = PortRef(placement.id, input.name)
            val ringColor = when {
                ref == target.wrongWidth -> Palette.invalid
                input.width == output.width -> Palette.validTarget
                else -> continue
            }
            drawCircle(ringColor, ringRadius, view.toPx(portCell(placement, input.name)), style = Stroke(2f))
        }
    }
}

private fun DrawScope.drawPortTooltip(state: BoardState, hover: Offset, hoverPx: Offset, measurer: TextMeasurer, view: ViewTransform) {
    val hit = portAt(state.placements.values, hover.x, hover.y) ?: return
    val component = state.placements.getValue(hit.ref.component).component
    val port = (component.inputs + component.outputs).first { it.name == hit.ref.port }
    val bits = if (port.width == 1) "1 bit" else "${port.width} bits"
    val style = TextStyle(fontFamily = BoardFont, fontSize = 12.sp(this), color = Palette.text)
    val layout = measurer.measure("${port.name} · $bits", style, softWrap = false, maxLines = 1)
    val topLeft = Offset(hoverPx.x + 12f, hoverPx.y + 14f)
    drawRoundRect(
        Palette.panelBackground, topLeft - Offset(6f, 4f),
        Size(layout.size.width + 12f, layout.size.height + 8f), CornerRadius(4f),
    )
    drawRoundRect(
        Palette.blockStroke, topLeft - Offset(6f, 4f),
        Size(layout.size.width + 12f, layout.size.height + 8f), CornerRadius(4f), style = Stroke(1f),
    )
    drawText(layout, topLeft = topLeft)
}

private fun Int.sp(scope: DrawScope) = with(scope) { toFloat().toSp() }
