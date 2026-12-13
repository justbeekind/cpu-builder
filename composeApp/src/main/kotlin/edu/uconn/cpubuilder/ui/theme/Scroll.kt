package edu.uconn.cpubuilder.ui.theme

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val ScrollbarThickness = 6.dp

private val ThumbStyle
    get() = ScrollbarStyle(
        minimalHeight = 24.dp,
        thickness = ScrollbarThickness,
        shape = RoundedCornerShape(ScrollbarThickness / 2),
        hoverDurationMillis = 0,
        unhoverColor = Palette.lineStrong,
        hoverColor = Palette.glyphStroke,
    )

/** The app's one scrollbar: a 6 dp thumb with no track, drawn only once [state] has been measured and has something to scroll. Put it in a Box over the scrolling content. */
@Composable
fun ScrollIndicator(state: ScrollState, modifier: Modifier = Modifier) {
    if (state.maxValue !in 1 until Int.MAX_VALUE) return
    VerticalScrollbar(rememberScrollbarAdapter(state), modifier.fillMaxHeight().width(ScrollbarThickness), style = ThumbStyle)
}

/** How tall the fade at a scroll edge is. */
val ScrollFadeHeight = 16.dp

/**
 * Fades the content into [color] (the surface behind the region) at whichever edge has more content beyond it, over [ScrollFadeHeight],
 * so a row is never cut off mid-line without a cue. The fade grows from nothing as the content moves away from the edge. Put it before the scroll modifier.
 */
fun Modifier.scrollFades(state: ScrollState, color: Color): Modifier = drawWithContent {
    drawContent()
    val height = ScrollFadeHeight.toPx()
    if (state.value > 0) {
        val strength = (state.value / height).coerceIn(0f, 1f)
        drawRect(Brush.verticalGradient(listOf(color.copy(alpha = strength), Color.Transparent), 0f, height), size = Size(size.width, height))
    }
    if (state.maxValue != Int.MAX_VALUE && state.value < state.maxValue) {
        val strength = ((state.maxValue - state.value) / height).coerceIn(0f, 1f)
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, color.copy(alpha = strength)), size.height - height, size.height),
            Offset(0f, size.height - height), Size(size.width, height),
        )
    }
}

/**
 * A column that scrolls vertically and shows the shared scrollbar on its right edge. [modifier] sizes the region;
 * [contentModifier] (padding, background) applies inside the scrolled content. [fade] is the colour behind the region, for [scrollFades];
 * [fillHeight] false lets the column be as tall as its content, up to the height it is given.
 */
@Composable
fun ScrollColumn(
    modifier: Modifier = Modifier,
    state: ScrollState = rememberScrollState(),
    contentModifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    fade: Color = Palette.bgPanel,
    fillHeight: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier) {
        Column(
            (if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth()).scrollFades(state, fade).verticalScroll(state).then(contentModifier),
            verticalArrangement, horizontalAlignment, content,
        )
        ScrollIndicator(state, Modifier.align(Alignment.CenterEnd).padding(end = 2.dp))
    }
}
