package edu.uconn.cpubuilder.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

/** [Type.label]: uppercase unless [verbatim], which keeps lecture signal and field names spelled as the slides spell them. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, color: Color = Palette.textDim, verbatim: Boolean = false) {
    Text(if (verbatim) text else text.uppercase(), modifier = modifier, color = color, style = Type.label)
}

/** 1 px line. */
@Composable
fun HLine(modifier: Modifier = Modifier, color: Color = Palette.line) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

@Composable
fun VLine(modifier: Modifier = Modifier, color: Color = Palette.line) {
    Box(modifier.fillMaxHeight().width(1.dp).background(color))
}

enum class BarIcon { Levels, Undo, Redo, StepBack, Step, Run, Pause, Reset, Check, Cross, ChevronDown, ChevronUp }

private fun Path.mirrored(): Path = Path().also { out ->
    out.addPath(this)
    out.transform(androidx.compose.ui.graphics.Matrix().apply { translate(12f, 0f); scale(-1f, 1f) })
}

private fun undoPath() = Path().apply {
    moveTo(4f, 2.5f); lineTo(2f, 4.5f); lineTo(4f, 6.5f)
    moveTo(2f, 4.5f); lineTo(7f, 4.5f)
    cubicTo(10f, 4.5f, 10f, 9.5f, 7f, 9.5f)
    lineTo(4f, 9.5f)
}

private fun stepBackPath() = Path().apply {
    moveTo(2.5f, 2f); lineTo(2.5f, 10f)
    moveTo(10f, 2f); lineTo(4.5f, 6f); lineTo(10f, 10f); close()
}

private fun resetPath() = Path().apply {
    arcTo(Rect(2f, 2f, 10f, 10f), -40f, -280f, true)
    moveTo(9.6f, 1.6f); lineTo(9.1f, 3.4f); lineTo(7.2f, 3f)
}

private fun DrawScope.glyph(icon: BarIcon, color: Color) {
    val line = Stroke(1.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (icon) {
        BarIcon.Levels -> for (x in listOf(1.5f, 6.5f)) for (y in listOf(1.5f, 6.5f)) {
            drawRect(color, Offset(x, y), Size(4f, 4f), style = line)
        }
        BarIcon.Undo -> drawPath(undoPath(), color, style = line)
        BarIcon.Redo -> drawPath(undoPath().mirrored(), color, style = line)
        BarIcon.StepBack -> drawPath(stepBackPath(), color, style = line)
        BarIcon.Step -> drawPath(stepBackPath().mirrored(), color, style = line)
        BarIcon.Run -> drawPath(
            Path().apply { moveTo(3f, 1.5f); lineTo(10.5f, 6f); lineTo(3f, 10.5f); close() },
            color, style = Fill,
        )
        BarIcon.Pause -> {
            drawRect(color, Offset(2.5f, 2f), Size(2.5f, 8f))
            drawRect(color, Offset(7f, 2f), Size(2.5f, 8f))
        }
        BarIcon.Reset -> drawPath(resetPath(), color, style = line)
        BarIcon.Check -> drawPath(Path().apply { moveTo(2f, 6.5f); lineTo(5f, 9.5f); lineTo(10f, 2.5f) }, color, style = line)
        BarIcon.ChevronDown -> drawPath(Path().apply { moveTo(2.5f, 4.5f); lineTo(6f, 8f); lineTo(9.5f, 4.5f) }, color, style = line)
        BarIcon.ChevronUp -> drawPath(Path().apply { moveTo(2.5f, 7.5f); lineTo(6f, 4f); lineTo(9.5f, 7.5f) }, color, style = line)
        BarIcon.Cross -> drawPath(Path().apply { moveTo(2.5f, 2.5f); lineTo(9.5f, 9.5f); moveTo(9.5f, 2.5f); lineTo(2.5f, 9.5f) }, color, style = line)
    }
}

/** Draws [icon] 12×12 dp, stroke 1.4 dp, round caps and joins, no fill (Run and Pause are filled). */
@Composable
fun BarIconGlyph(icon: BarIcon, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(12.dp)) {
        val unit = size.width / 12f
        scale(unit, unit, pivot = Offset.Zero) { glyph(icon, color) }
    }
}

enum class ControlStyle { Outline, Primary, Dashed, Segment }

/**
 * A 28 dp tall button: 11 dp horizontal padding, optional icon then 7 dp gap then label in [Type.control].
 * Outline: fill bgControl, 1 dp lineStrong border, radius 4. Primary: fill data, text onData, [Type.controlStrong], 14 dp padding.
 * Dashed: transparent, 1 dp dashed lineStrong border, text textSoft. Segment: no border and no fill of its own (it sits in a SegmentedGroup).
 * Disabled: label and icon in textDisabled, nothing else changes, not clickable. Hover, pressed and keyboard focus come from [InteractionState].
 * [iconOnly] hides the label (it stays the accessible name); [iconTint] colours the icon of an enabled button.
 * [width] fixes the width when given (tests locate buttons by known widths); otherwise it wraps content. [height] is 28 dp unless a taller button is needed;
 * a full-width button passes Modifier.fillMaxWidth(). [shape] is the clip of the fill; segments pass one that rounds only the group's outer corners.
 */
@Composable
fun ControlButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: BarIcon? = null,
    style: ControlStyle = ControlStyle.Outline,
    width: Dp? = null,
    height: Dp = 28.dp,
    shape: Shape = Corner.Control.shape,
    iconOnly: Boolean = false,
    iconTint: Color? = null,
    /** The accessible name when it differs from [label], such as a button whose label is "?". */
    description: String? = null,
    /** Whether the whole button shrinks while pressed. Segments of a group keep their shared hairlines still. */
    scaleOnPress: Boolean = style != ControlStyle.Segment,
    /** The key that does the same, shown in the tooltip. */
    shortcut: String? = null,
    /** The tooltip's name when the button has a visible label but still wants one (Speed); an icon-only button always has one, from [description] or [label]. */
    tooltip: String? = null,
) {
    val state = rememberInteractionState(enabled)
    val primary = style == ControlStyle.Primary
    val base = when (style) {
        ControlStyle.Primary -> if (enabled) Palette.data else Color.Transparent
        ControlStyle.Outline -> Palette.bgControl
        ControlStyle.Segment, ControlStyle.Dashed -> Color.Transparent
    }
    val content = when {
        !enabled -> Palette.textDisabled
        primary -> Palette.onData
        style == ControlStyle.Dashed -> Palette.textSoft
        else -> Palette.text
    }
    val glyphColor = if (enabled && iconTint != null) iconTint else content
    var box = modifier.height(height).zIndex(if (state.focused) 1f else 0f)
    if (width != null) box = box.width(width)
    val tip = tooltip ?: if (iconOnly) description ?: label else null
    box = box.then(if (tip != null) Modifier.tooltip(tip, shortcut, state.focused) else Modifier)
        .interactive(state, onClick, description = description ?: if (iconOnly) label else null)
        .then(if (scaleOnPress) Modifier.pressScale(state) else Modifier)
        .clip(shape).background(state.fill(base, if (primary) Tone.Primary else Tone.Neutral), shape)
    box = when (style) {
        ControlStyle.Outline -> box.border(1.dp, state.border(Palette.lineStrong), shape)
        ControlStyle.Dashed -> box.drawBehind {
            drawRoundRect(
                state.border(Palette.lineStrong),
                topLeft = Offset(0.5f, 0.5f),
                size = Size(size.width - 1f, size.height - 1f),
                cornerRadius = CornerRadius(Corner.Control.radius.toPx()),
                style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))),
            )
        }
        else -> box
    }
    Row(
        box.padding(horizontal = if (iconOnly) 0.dp else if (primary) 14.dp else 11.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) BarIconGlyph(icon, glyphColor)
        if (!iconOnly) Text(label, color = content, style = if (primary) Type.controlStrong else Type.control, maxLines = 1)
    }
}

class SegmentScope internal constructor() {
    /** Adds a button to the group; each draws a 1 dp lineStrong line on its left edge (invisible on the first, which meets the group's border). */
    @Composable
    fun segment(
        label: String,
        enabled: Boolean,
        onClick: () -> Unit,
        icon: BarIcon? = null,
        primary: Boolean = false,
        width: Dp? = null,
        iconOnly: Boolean = false,
        iconTint: Color? = null,
        shortcut: String? = null,
    ) {
        var first by remember { mutableStateOf(false) }
        var last by remember { mutableStateOf(false) }
        val round = Corner.Control.radius
        ControlButton(
            label, enabled, onClick,
            Modifier.fillMaxHeight()
                .onPlaced {
                    first = it.positionInParent().x < 0.5f
                    last = it.positionInParent().x + it.size.width > (it.parentLayoutCoordinates?.size?.width ?: 0) - 0.5f
                }
                .drawWithContent {
                    drawContent()
                    drawRect(Palette.lineStrong, size = Size(1.dp.toPx(), size.height))
                },
            icon = icon, width = width, iconOnly = iconOnly, iconTint = iconTint, shortcut = shortcut,
            style = if (primary) ControlStyle.Primary else ControlStyle.Segment, scaleOnPress = false,
            shape = RoundedCornerShape(
                topStart = if (first) round else 0.dp, bottomStart = if (first) round else 0.dp,
                topEnd = if (last) round else 0.dp, bottomEnd = if (last) round else 0.dp,
            ),
        )
    }
}

/**
 * One outlined box (1 dp lineStrong, radius 4, fill bgControl) holding Segment/Primary buttons; the group is exactly as wide as its segments.
 * It does not clip, so a focused segment's ring shows; each segment rounds its own outer corners instead.
 */
@Composable
fun SegmentedGroup(modifier: Modifier = Modifier, content: @Composable SegmentScope.() -> Unit) {
    Row(
        modifier.height(IntrinsicSize.Min)
            .background(Palette.bgControl, Corner.Control.shape)
            .border(1.dp, Palette.lineStrong, Corner.Control.shape),
    ) {
        SegmentScope().content()
    }
}
