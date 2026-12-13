package edu.uconn.cpubuilder.ui.board

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.uconn.cpubuilder.board.BlockShape
import edu.uconn.cpubuilder.board.Outline
import edu.uconn.cpubuilder.board.PortAnchor
import edu.uconn.cpubuilder.board.Shapes
import edu.uconn.cpubuilder.board.Side
import edu.uconn.cpubuilder.board.hasCrowdedOutputs
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.state.RunState
import edu.uconn.cpubuilder.ui.theme.BoardFont
import edu.uconn.cpubuilder.ui.theme.Palette
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sqrt

/** Base text sizes on the board in sp at zoom 1; the board scales them with the zoom, down to the minimums in [BoardType.MIN_PORT] and its siblings. */
object BoardType {
    const val PORT = 9.5f
    const val BLOCK = 10.5f
    const val CHIP = 10f
    const val TOOLTIP = 12f

    const val MIN_PORT = 8f
    const val MIN_BLOCK = 9f
    const val MIN_CHIP = 9f
}

/** Text sizes in pixels. */
data class BoardFontSizes(val port: Float, val block: Float, val chip: Float)

/** The text sizes at cell scale [k] (cell pixels over 16) when one sp is [spPx] pixels: base size times zoom, never below the minimums. */
fun boardFontSizes(k: Float, spPx: Float) = BoardFontSizes(
    port = max(BoardType.PORT * k, BoardType.MIN_PORT * spPx),
    block = max(BoardType.BLOCK * k, BoardType.MIN_BLOCK * spPx),
    chip = max(BoardType.CHIP * k, BoardType.MIN_CHIP * spPx),
)

/** The text styles of one frame; they depend only on the zoom, so they are built once and shared by every block. */
class BoardTextStyles(k: Float, val density: Density) {
    val sizes = boardFontSizes(k, density.density * density.fontScale)
    val port = TextStyle(fontFamily = BoardFont, fontSize = with(density) { sizes.port.toSp() }, color = Palette.textDim)
    val portControl = port.copy(color = Palette.control)
    val block = TextStyle(fontFamily = BoardFont, fontSize = with(density) { sizes.block.toSp() }, fontWeight = FontWeight.SemiBold, color = Palette.text)
    val chip = TextStyle(fontFamily = BoardFont, fontSize = with(density) { sizes.chip.toSp() }, color = Palette.text)
    val tooltip = TextStyle(fontFamily = BoardFont, fontSize = BoardType.TOOLTIP.sp, color = Palette.text)
}

/** The pixels a value tag at the right edge of the circuit needs beyond it at cell size [cellPx]: its gap and a 32-bit hex value. */
fun tagReserve(density: Density): (Float) -> Float = { cellPx ->
    0.35f * cellPx + 6.6f * boardFontSizes(cellPx / 16f, density.density * density.fontScale).chip
}

/** Higher in this list wins the space. */
enum class LabelKind { BLOCK_NAME, VALUE_TAG, PIN_NAME }

/**
 * The rectangle one piece of text wants, in pixels. A pin name must stay inside [limit] when it has one;
 * a [revealOnly] box is hidden until its block is hovered or selected.
 */
class LabelBox(val owner: String, val kind: LabelKind, val rect: Rect, val limit: Rect? = null, val revealOnly: Boolean = false)

private const val GAP = 1f

private fun Rect.touches(other: Rect) = inflate(GAP).overlaps(other)

private fun Rect.holds(inner: Rect) = inner.left >= left && inner.top >= top && inner.right <= right && inner.bottom <= bottom

/**
 * The boxes that get drawn. Block names always win; then value tags, hidden when they touch a shown name or tag or the body of another block;
 * then pin names, hidden when they touch anything shown or leave their limit. Within a kind the earlier box wins, so the result is deterministic.
 * [bodies] maps a block id to its body rectangle.
 */
fun visibleLabels(boxes: List<LabelBox>, bodies: Map<String, Rect>): Set<LabelBox> {
    val shown = LinkedHashSet<LabelBox>()
    for (kind in LabelKind.entries) {
        for (box in boxes) {
            if (box.kind != kind || box.revealOnly) continue
            val fits = when (kind) {
                LabelKind.BLOCK_NAME -> true
                LabelKind.VALUE_TAG -> bodies.none { (id, body) -> id != box.owner && body.touches(box.rect) }
                LabelKind.PIN_NAME -> box.limit?.holds(box.rect) ?: true
            }
            if (fits && shown.none { it.rect.touches(box.rect) }) shown += box
        }
    }
    return shown
}

/** The whole of a block name that was cut short to fit its block: drawn over the short one while the block is hovered or selected. */
class FullName(val layout: TextLayoutResult, val textAt: Offset, val rect: Rect)

/** One piece of text ready to draw. A value tag has its outline colour in [tagBorder] and the output it shows in [tag]. */
class PlacedLabel(
    val box: LabelBox,
    val layout: TextLayoutResult,
    val textAt: Offset,
    val tagBorder: Color? = null,
    val tag: PortRef? = null,
    val full: FullName? = null,
)

/** Every label the board could draw at one zoom, and which of them fit. Positions are relative to the view's pan. */
class LabelPlan(val all: List<PlacedLabel>, shown: Set<LabelBox>) {
    val visible: List<PlacedLabel> = all.filter { it.box in shown }
    private val hidden: Map<String, List<PlacedLabel>> = all.filter { it.box !in shown }.groupBy { it.box.owner }

    private val cutShort: Map<String, List<PlacedLabel>> = visible.filter { it.full != null }.groupBy { it.box.owner }

    fun hiddenOf(owner: String): List<PlacedLabel> = hidden[owner].orEmpty()

    fun cutShortOf(owner: String): List<PlacedLabel> = cutShort[owner].orEmpty()
}

/** A block with more outputs than this shows its value tags only while it is hovered or selected. */
const val MAX_OUTPUT_TAGS = 6

/** How far a block name may stick out past each side of its block, in dp, before it is cut short. */
const val NAME_OVERHANG_DP = 4f

/** The gap kept between a value tag and a block name, in dp. */
const val TAG_NAME_GAP_DP = 2f

/**
 * Where a value tag goes: [rect], or if that is within [gap] of a name, the nearest of four steps along its wire (direction [dx], [dy], a cell [cell] long
 * in all) that is clear of every name and passes [free]. If none is, [rect] again: the tag wins and the name gives way.
 */
internal fun clearOfNames(rect: Rect, dx: Float, dy: Float, cell: Float, names: List<Rect>, gap: Float, free: (Rect) -> Boolean = { true }): Rect {
    if (names.none { it.inflate(gap).overlaps(rect) }) return rect
    for (quarter in 1..4) {
        val moved = rect.translate(dx * cell * quarter / 4f, dy * cell * quarter / 4f)
        if (names.none { it.inflate(gap).overlaps(moved) } && free(moved)) return moved
    }
    return rect
}

/** The width a name drawn centred in [name] can keep so that it stays [gap] clear of every one of [tags]. */
internal fun widthClearOf(name: Rect, tags: List<Rect>, gap: Float): Float {
    var width = name.width
    for (tag in tags) {
        if (!name.inflate(gap).overlaps(tag)) continue
        val center = name.center.x
        val room = if (tag.left <= center && center <= tag.right) 0f else 2f * (minOf(abs(tag.left - center), abs(tag.right - center)) - gap)
        width = minOf(width, room.coerceAtLeast(0f))
    }
    return width
}


/** The left and right x of the ellipse in [body] over the vertical span [top] to [bottom]: the narrower of its two ends. */
private fun chordReach(body: Rect, top: Float, bottom: Float): Pair<Float, Float> {
    val b = body.height / 2f
    val far = max(abs(top - body.center.y), abs(bottom - body.center.y)) / b
    val half = body.width / 2f * sqrt(max(0f, 1f - far * far))
    return body.center.x - half to body.center.x + half
}

private class PortLabel(val anchor: PortAnchor, val inside: Boolean)

private fun portLabels(shape: BlockShape): List<PortLabel> {
    if (shape.labelAbove) return emptyList()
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

/** A block name before the value tags are known: [text] is the whole name at [style], [rect] where it would be centred. */
private class NameDraft(val owner: String, val name: String, val style: TextStyle, val body: Rect, val text: TextLayoutResult, val rect: Rect) {
    /** The widest the name may be: its block plus the overhang on each side. */
    fun sizeLimit(d: Float) = body.width + 2f * NAME_OVERHANG_DP * d

    /** The rectangle the name takes once it is cut to [sizeLimit]. */
    fun cutRect(d: Float): Rect {
        val width = minOf(rect.width, sizeLimit(d))
        return Rect(body.center.x - width / 2f, rect.top, body.center.x + width / 2f, rect.bottom)
    }

    /**
     * The name as drawn: whole when it fits the block, ellipsized to the block plus its overhang when it does not (the whole name is kept in
     * [PlacedLabel.full] for hover), and ellipsized further to stay [TAG_NAME_GAP_DP] clear of any of [tags] (the tag wins; no reveal then), or left out when not even the ellipsis fits.
     */
    fun place(measurer: TextMeasurer, tags: List<Rect>, d: Float): PlacedLabel? {
        val cut = cutRect(d)
        val cutWidth = minOf(rect.width, sizeLimit(d))
        val width = minOf(cutWidth, widthClearOf(cut, tags, TAG_NAME_GAP_DP * d))
        val shrunk = width < cutWidth - 0.5f
        val clipped = shrunk || rect.width > cutWidth
        val layout = if (!clipped) text else measurer.measure(
            name, style, overflow = TextOverflow.Ellipsis, softWrap = false, maxLines = 1,
            constraints = Constraints(maxWidth = width.toInt()),
        )
        val w = layout.size.width.toFloat()
        if (clipped && (w > width || width <= 0f)) return null
        val at = Offset(body.center.x - w / 2f, rect.top)
        val full = if (clipped && !shrunk) FullName(text, rect.topLeft, rect) else null
        return PlacedLabel(LabelBox(owner, LabelKind.BLOCK_NAME, Rect(at, Size(w, rect.height))), layout, at, full = full)
    }
}

private fun Density.planLabels(
    layout: BoardLayout, run: RunState, tags: Boolean, c: Float, measurer: TextMeasurer, styles: BoardTextStyles,
): LabelPlan {
    val k = c / 16f
    val d = density
    val placed = mutableListOf<PlacedLabel>()
    val bodies = HashMap<String, Rect>()
    val drafts = mutableListOf<NameDraft>()

    for (placement in layout.placements.values) {
        val component = placement.component
        val shape = Shapes.of(component)
        val ox = placement.origin.x * c
        val oy = placement.origin.y * c
        val body = Rect(ox, oy, ox + shape.width * c, oy + shape.height * c)
        bodies[placement.id] = body
        val labels = portLabels(shape)

        for (label in labels) {
            val anchor = label.anchor
            val text = measurer.measure(anchor.port, if (label.inside) styles.port else styles.portControl, softWrap = false, maxLines = 1)
            val w = text.size.width.toFloat()
            val h = text.size.height.toFloat()
            val stub = stubLength(shape, anchor) * c
            val pad = 4f * max(d, k)
            val ax = ox + anchor.dx * c
            val ay = oy + anchor.dy * c
            val reach = if (shape.outline == Outline.OVAL && label.inside) chordReach(body, ay - h / 2f, ay + h / 2f) else null
            val at = when (anchor.side) {
                Side.LEFT -> Offset(max(ax + stub + pad, (reach?.first ?: 0f) + pad), ay - h / 2f)
                Side.RIGHT -> Offset(min(ax - stub - pad, (reach?.second ?: Float.MAX_VALUE) - pad) - w, ay - h / 2f)
                Side.TOP -> Offset(ax + pad, ay - h - d)
                Side.BOTTOM -> Offset(ax + pad, ay + d)
            }
            val limit = if (label.inside) body else Rect(body.left, body.top - h - 2 * d, body.right, body.bottom + h + 2 * d)
            placed += PlacedLabel(LabelBox(placement.id, LabelKind.PIN_NAME, Rect(at, Size(w, h)), limit), text, at)
        }

        val name = shape.label
        if (name.isNotEmpty()) {
            var style = styles.block
            var text = measurer.measure(name, style, softWrap = false, maxLines = 1)
            val preferred = if (shape.outline == Outline.RECT && shape.width >= 5) shape.height - 1.5f else shape.height / 2f
            val row = if (shape.labelAbove) null else if (labels.isEmpty()) preferred else freeLabelRow(shape, labels, preferred)
            val chordWidth = if (row == null || shape.outline != Outline.OVAL) null else chordReach(body, oy + row * c - text.size.height / 2f, oy + row * c + text.size.height / 2f).let { it.second - it.first }
            val available = (chordWidth ?: (shape.width * c)) - 4f * d
            if (text.size.width > available) {
                val fitted = max(styles.sizes.block * available / text.size.width, BoardType.MIN_BLOCK * d * fontScale)
                style = styles.block.copy(fontSize = fitted.toSp())
                text = measurer.measure(name, style, softWrap = false, maxLines = 1)
            }
            val w = text.size.width.toFloat()
            val h = text.size.height.toFloat()
            val x = ox + (shape.width * c - w) / 2
            val y = if (row != null) oy + row * c - h / 2 else oy - h - 2f * k - d
            drafts += NameDraft(placement.id, name, style, body, text, Rect(Offset(x, y), Size(w, h)))
        }
    }

    val tagBoxes = mutableListOf<LabelBox>()
    val nameRects = drafts.map { it.cutRect(d) }
    if (tags) {
        val fs = styles.sizes.chip
        for ((from, wires) in layout.wiresByOutput) {
            val placement = layout.placements.getValue(from.component)
            val port = placement.component.outputs.first { it.name == from.port }
            val value = run.values[from]
            val path = layout.paths.getValue(wires.first())
            val start = Offset(path[0].x * c, path[0].y * c)
            val next = Offset(path[1].x * c, path[1].y * c)
            val dx = (next.x - start.x).sign
            val dy = (next.y - start.y).sign
            val text = measurer.measure(formatValue(value, port.width), styles.chip, softWrap = false, maxLines = 1)
            val h = text.size.height + 0.5f * fs
            val w = max(h, text.size.width + 0.6f * fs)
            val gap = c * 0.35f
            val x = when {
                dx > 0 -> start.x + gap
                dx < 0 -> start.x - gap - w
                else -> start.x - w / 2
            }
            val y = when {
                dy > 0 -> start.y + gap
                dy < 0 -> start.y - gap - h
                else -> start.y - h / 2
            }
            val crowded = placement.component.outputs.size > MAX_OUTPUT_TAGS || hasCrowdedOutputs(placement.component)
            val rect = clearOfNames(Rect(Offset(x, y), Size(w, h)), dx, dy, c, nameRects, TAG_NAME_GAP_DP * d) { moved ->
                bodies.none { (id, body) -> id != from.component && body.touches(moved) }
            }
            val box = LabelBox(from.component, LabelKind.VALUE_TAG, rect, revealOnly = crowded)
            tagBoxes += box
            val border = if (value == null) Palette.wireIdle else kindColor(port.kind)
            placed += PlacedLabel(box, text, Offset(rect.left + (w - text.size.width) / 2, rect.top + (h - text.size.height) / 2), border, from)
        }
    }
    val tagRects = visibleLabels(tagBoxes, bodies).map { it.rect }
    for (draft in drafts) draft.place(measurer, tagRects, d)?.let { placed += it }
    return LabelPlan(placed, visibleLabels(placed.map { it.box }, bodies))
}

/** Remembers the last [LabelPlan]; it is rebuilt only when the layout, the run values, the zoom or the density change, never for pointer moves or panning. */
class LabelPlanner {
    private var layout: BoardLayout? = null
    private var values: Map<*, *>? = null
    private var tags = false
    private var c = 0f
    private var density: Density? = null
    private var plan: LabelPlan? = null

    fun plan(layout: BoardLayout, run: RunState, c: Float, measurer: TextMeasurer, styles: BoardTextStyles): LabelPlan {
        val tags = run.wiringErrors.isEmpty()
        val cached = plan
        if (cached != null && this.layout === layout && values === run.values && this.tags == tags && this.c == c && density == styles.density) return cached
        return styles.density.planLabels(layout, run, tags, c, measurer, styles).also {
            this.layout = layout
            values = run.values
            this.tags = tags
            this.c = c
            density = styles.density
            plan = it
        }
    }
}

/** Draws the labels that fit, then every label of [forced] blocks (the hovered and selected ones) over a well-coloured backing. */
fun DrawScope.drawLabels(plan: LabelPlan, pan: Offset, forced: Set<String>, flash: ValueFlash? = null) {
    flash?.watch()
    for (label in plan.visible) drawLabel(label, pan, backed = false, flash)
    for (owner in forced) {
        for (label in plan.hiddenOf(owner)) drawLabel(label, pan, backed = true, flash)
        for (label in plan.cutShortOf(owner)) label.full?.let { drawFullName(it, pan) }
    }
}

private fun DrawScope.drawFullName(full: FullName, pan: Offset) {
    val rect = full.rect.translate(pan).inflate(1.dp.toPx())
    drawRect(Palette.bgWell, rect.topLeft, rect.size)
    drawText(full.layout, topLeft = full.textAt + pan)
}

private fun DrawScope.drawLabel(label: PlacedLabel, pan: Offset, backed: Boolean, flash: ValueFlash?) {
    val rect = label.box.rect.translate(pan)
    if (rect.right < 0f || rect.bottom < 0f || rect.left > size.width || rect.top > size.height) return
    val border = label.tagBorder
    if (border != null) {
        val corner = CornerRadius(3.dp.toPx())
        val mix = label.tag?.let { flash?.mix(it) } ?: 0f
        drawRoundRect(if (mix > 0f) lerp(Palette.bgWell, border, mix) else Palette.bgWell, rect.topLeft, rect.size, corner)
        drawRoundRect(border, rect.topLeft, rect.size, corner, style = Stroke(1.dp.toPx()))
    } else if (backed) {
        drawRect(Palette.bgWell, rect.inflate(1.dp.toPx()).topLeft, rect.inflate(1.dp.toPx()).size)
    }
    drawText(label.layout, topLeft = label.textAt + pan)
}
