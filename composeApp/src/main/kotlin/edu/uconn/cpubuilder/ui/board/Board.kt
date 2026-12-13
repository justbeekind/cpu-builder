package edu.uconn.cpubuilder.ui.board

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.board.Shapes
import edu.uconn.cpubuilder.board.footprintFits
import edu.uconn.cpubuilder.board.portCell
import edu.uconn.cpubuilder.board.portSide
import edu.uconn.cpubuilder.board.route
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
import edu.uconn.cpubuilder.ui.theme.LocalMotion
import edu.uconn.cpubuilder.ui.theme.MotionLevel
import edu.uconn.cpubuilder.ui.theme.Palette
import kotlin.math.floor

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
    /** Wires to draw in the invalid colour, such as the ones in a wiring loop. */
    invalidWires: Set<Wire> = emptySet(),
) {
    val layout = remember(state.placements, state.wires) { BoardLayout(state.placements, state.wires) }
    val labels = remember { LabelPlanner() }
    val flash = remember { ValueFlash() }
    val motion = LocalMotion.current
    LaunchedEffect(run.values, motion) {
        val changed = flash.changed(run)
        if (motion != MotionLevel.Off) flash.play(changed)
    }
    val currentLayout by rememberUpdatedState(layout)
    val gestures = remember(holder, ui, unit) { BoardGestures(holder, ui, unit) { currentLayout.paths } }
    val measurer = rememberTextMeasurer(cacheSize = TEXT_CACHE)
    val gesture = ui.live(state)
    val preview = remember(gesture, layout) { (gesture as? Gesture.Wiring)?.let { wiringPreview(layout, it) } }
    LaunchedEffect(gestures) {
        snapshotFlow { Triple(ui.pan, ui.zoom, holder.state.value.placements) }.collect { gestures.refreshHover() }
    }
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
        Canvas(Modifier.fillMaxSize().clipToBounds().gridBackground(ui, unit)) {
            drawBoard(state, layout, labels, flash, run, ui, unit, measurer, gesture, preview, failed, highlighted, invalidWires)
        }
    }
}

private const val TEXT_CACHE = 256

/** The board colour and the grid, rebuilt only when the size, pan or zoom changes (the cache block reads them). */
private fun Modifier.gridBackground(ui: WorkbenchUi, unit: Float) = drawWithCache {
    val view = ui.transform(unit)
    val minor = Path()
    val major = Path()
    val c = view.cellPx
    var column = floor(-view.pan.x / c).toInt()
    while (view.pan.x + column * c < size.width) {
        val x = view.pan.x + column * c
        (if (column.mod(5) == 0) major else minor).apply { moveTo(x, 0f); lineTo(x, size.height) }
        column++
    }
    var row = floor(-view.pan.y / c).toInt()
    while (view.pan.y + row * c < size.height) {
        val y = view.pan.y + row * c
        (if (row.mod(5) == 0) major else minor).apply { moveTo(0f, y); lineTo(size.width, y) }
        row++
    }
    val hairline = 1.dp.toPx()
    onDrawBehind {
        drawRect(Palette.bgBoard)
        drawPath(minor, Palette.gridMinor, style = Stroke(hairline))
        drawPath(major, Palette.gridMajor, style = Stroke(hairline))
    }
}

private fun DrawScope.drawBoard(
    state: BoardState,
    layout: BoardLayout,
    labels: LabelPlanner,
    flash: ValueFlash,
    run: RunState, ui: WorkbenchUi,
    unit: Float,
    measurer: TextMeasurer,
    gesture: Gesture,
    preview: WiringPreview?,
    failed: Set<String>,
    highlighted: Set<String>,
    invalidWires: Set<Wire>,
) {
    val view = ui.transform(unit)
    val k = view.cellPx / 16f
    val styles = BoardTextStyles(k, this)

    val hover = ui.hover
    val hoveredBlock = hover?.block
    val selection = state.selection

    withTransform({
        translate(view.pan.x, view.pan.y)
        scale(view.cellPx, view.cellPx, Offset.Zero)
    }) {
        for (wire in state.wires) {
            val attached = hoveredBlock != null && (wire.from.component == hoveredBlock || wire.to.component == hoveredBlock)
            val width = when {
                selection == Selection.Connection(wire) -> 3f * k
                attached -> 2.25f * k
                else -> 1.5f * k
            }
            drawPath(layout.wirePaths.getValue(wire), if (wire in invalidWires) Palette.invalid else wireColor(state, run, wire.from), style = Stroke(width / view.cellPx))
        }
    }
    for ((from, cells) in layout.junctions) {
        for (cell in cells) drawCircle(wireColor(state, run, from), 2.6f * k, view.toPx(cell))
    }

    for (placement in state.placements.values) {
        drawBlock(placement, layout.outlines.getValue(placement.id), view, selection == Selection.Block(placement.id), layout.connected)
    }
    for (id in highlighted) state.placements[id]?.let { drawHighlight(it, view) }
    for (id in failed) state.placements[id]?.let { drawFailureRing(it, view) }
    drawLabels(labels.plan(layout, run, view.cellPx, measurer, styles), view.pan, setOfNotNull(hoveredBlock, (selection as? Selection.Block)?.id), flash)

    when (gesture) {
        is Gesture.Wiring -> if (preview != null) drawWiringPreview(preview, view)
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

    hover?.port?.let { drawPortTooltip(state, it, measurer, styles, view) }
}

private fun wireColor(state: BoardState, run: RunState, from: PortRef): Color {
    if (!wireIsLive(run, from)) return Palette.wireIdle
    val port = state.placements.getValue(from.component).component.outputs.first { it.name == from.port }
    return kindColor(port.kind)
}

private fun DrawScope.drawPolyline(points: List<Cell>, color: Color, width: Float, view: ViewTransform, dashed: Boolean) {
    val path = Path()
    points.forEachIndexed { i, cell ->
        val p = view.toPx(cell)
        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    val effect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())) else null
    drawPath(path, color, style = Stroke(width, pathEffect = effect))
}

private fun DrawScope.drawGhost(component: Component<*>, origin: Cell, fits: Boolean, view: ViewTransform) {
    val p = view.toPx(origin)
    drawOutline(Shapes.of(component), p.x, p.y, view.cellPx, null, if (fits) Palette.data else Palette.invalid, 1.5f * view.cellPx / 16f, dashed = true)
}

/** The route and port rings of a wire being dragged; they change only when the target cell does. */
class WiringPreview(val route: List<Cell>, val color: Color, val rings: List<Pair<Cell, Color>>)

fun wiringPreview(layout: BoardLayout, gesture: Gesture.Wiring): WiringPreview {
    val from = layout.placements.getValue(gesture.from.component)
    val output = from.component.outputs.first { it.name == gesture.from.port }
    val target = gesture.target
    val route = route(
        portCell(from, gesture.from.port), portSide(from, gesture.from.port), target.end, target.endSide, layout.obstacles,
    )
    val rings = mutableListOf<Pair<Cell, Color>>()
    for (placement in layout.placements.values) {
        for (input in placement.component.inputs) {
            val ref = PortRef(placement.id, input.name)
            val ringColor = when {
                ref == target.wrongWidth -> Palette.invalid
                input.width == output.width -> Palette.valid
                else -> continue
            }
            rings += portCell(placement, input.name) to ringColor
        }
    }
    return WiringPreview(route, kindColor(output.kind), rings)
}

private fun DrawScope.drawWiringPreview(preview: WiringPreview, view: ViewTransform) {
    drawPolyline(preview.route, preview.color, 1.5f * view.cellPx / 16f, view, dashed = true)
    val ringRadius = view.cellPx * 0.45f
    for ((cell, color) in preview.rings) {
        drawCircle(color, ringRadius, view.toPx(cell), style = Stroke(1.5f * view.cellPx / 16f))
    }
}

private fun DrawScope.drawPortTooltip(state: BoardState, ref: PortRef, measurer: TextMeasurer, styles: BoardTextStyles, view: ViewTransform) {
    val placement = state.placements[ref.component] ?: return
    val component = placement.component
    val port = (component.inputs + component.outputs).firstOrNull { it.name == ref.port } ?: return
    val bits = if (port.width == 1) "1 bit" else "${port.width} bits"
    val layout = measurer.measure("${port.name} · $bits", styles.tooltip, softWrap = false, maxLines = 1)
    val anchor = view.toPx(portCell(placement, ref.port))
    val topLeft = Offset(anchor.x + 12.dp.toPx(), anchor.y + 14.dp.toPx())
    val padding = Offset(6.dp.toPx(), 4.dp.toPx())
    val box = Size(layout.size.width + 2 * padding.x, layout.size.height + 2 * padding.y)
    val corner = CornerRadius(3.dp.toPx())
    drawRoundRect(Palette.bgPanel, topLeft - padding, box, corner)
    drawRoundRect(Palette.lineFrame, topLeft - padding, box, corner, style = Stroke(1.dp.toPx()))
    drawText(layout, topLeft = topLeft)
}
