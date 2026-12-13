package edu.uconn.cpubuilder.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

/** What a tooltip says: a control's [name] and, where it has one, its [key]. */
class TooltipSpec(val owner: Any, val name: String, val key: String?, val anchor: Rect)

/**
 * The one tooltip of a window. Hover waits [DELAY_MS] before showing; a tooltip that appears within [SKIP_WITHIN_MS] of another one leaving, or
 * while another is showing, appears at once. The hover wait counts frame-clock time, so a test that renders frames controls it.
 */
@Stable
class TooltipHost {
    var showing by mutableStateOf<TooltipSpec?>(null)
        internal set
    internal var hiddenAtNanos = Long.MIN_VALUE / 2

    companion object {
        const val DELAY_MS = 600
        const val SKIP_WITHIN_MS = 300
    }
}

/** The window's [TooltipHost]; null outside [TooltipHostBox], where controls simply have no tooltip. */
val LocalTooltipHost = compositionLocalOf<TooltipHost?> { null }

private const val MILLI = 1_000_000L
private val GAP = 6.dp
private val EDGE = 4.dp

/** Draws the window's tooltip over [content]. */
@Composable
fun TooltipHostBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val host = remember { TooltipHost() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    CompositionLocalProvider(LocalTooltipHost provides host) {
        Box(modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }) {
            content()
            PresenceOf(host.showing, fadeOut = false, enterMs = Motion.MENU_ENTER) { spec ->
                Layout(
                    { TooltipSurface(spec, Modifier.presenceMotion()) },
                    Modifier.fillMaxSize(),
                ) { measurables, constraints ->
                    val tip = measurables.single().measure(Constraints())
                    val gap = GAP.roundToPx()
                    val edge = EDGE.roundToPx()
                    val anchor = spec.anchor.translate(-origin)
                    val x = (anchor.center.x - tip.width / 2f).toInt().coerceIn(edge, maxOf(edge, constraints.maxWidth - tip.width - edge))
                    val below = anchor.bottom + gap
                    val y = if (below + tip.height + edge <= constraints.maxHeight) below.toInt() else (anchor.top - gap - tip.height).toInt().coerceAtLeast(edge)
                    layout(constraints.maxWidth, constraints.maxHeight) { tip.place(IntOffset(x, y)) }
                }
            }
        }
    }
}

@Composable
private fun TooltipSurface(spec: TooltipSpec, modifier: Modifier) {
    Row(
        modifier
            .background(Palette.bgControl, Corner.Tag.shape)
            .border(1.dp, Palette.lineStrong, Corner.Tag.shape)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(spec.name, color = Palette.text, style = Type.caption, maxLines = 1)
        if (spec.key != null) Text(spec.key, color = Palette.textDim, style = Type.caption, maxLines = 1)
    }
}

private suspend fun waitFrames(ms: Int) {
    val start = withFrameNanos { it }
    while (withFrameNanos { it } - start < ms * MILLI) continue
}

/**
 * Names an icon-only (or otherwise unlabelled) control for people who can see it: [name] and its [key], in a small box under it.
 * It shows after [TooltipHost.DELAY_MS] of hover, at once when keyboard focus lands on the control [focused], and at once when another tooltip
 * was showing within [TooltipHost.SKIP_WITHIN_MS]. It fades in and goes at once, and a press or leaving the control hides it.
 */
@Composable
fun Modifier.tooltip(name: String, key: String? = null, focused: Boolean = false): Modifier {
    val host = LocalTooltipHost.current ?: return this
    val owner = remember { Any() }
    var hovered by remember { mutableStateOf(false) }
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val wanted = hovered || focused
    LaunchedEffect(wanted, focused, name, key) {
        if (!wanted) return@LaunchedEffect
        val recent = host.showing != null || System.nanoTime() - host.hiddenAtNanos <= TooltipHost.SKIP_WITHIN_MS * MILLI
        if (!focused && !recent) waitFrames(TooltipHost.DELAY_MS)
        host.showing = TooltipSpec(owner, name, key, bounds)
    }
    DisposableEffect(wanted) {
        onDispose {
            if (host.showing?.owner === owner) {
                host.showing = null
                host.hiddenAtNanos = System.nanoTime()
            }
        }
    }
    return this
        .onGloballyPositioned { bounds = it.boundsInWindow() }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    when (awaitPointerEvent(PointerEventPass.Initial).type) {
                        PointerEventType.Enter -> hovered = true
                        PointerEventType.Exit, PointerEventType.Press -> hovered = false
                    }
                }
            }
        }
}
