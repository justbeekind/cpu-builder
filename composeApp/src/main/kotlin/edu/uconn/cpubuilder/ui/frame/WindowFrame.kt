package edu.uconn.cpubuilder.ui.frame

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.uconn.cpubuilder.ui.clearsFocusOnPress
import edu.uconn.cpubuilder.ui.theme.Palette
import edu.uconn.cpubuilder.ui.theme.Tone
import edu.uconn.cpubuilder.ui.theme.Type
import edu.uconn.cpubuilder.ui.theme.drawCornerMarks
import edu.uconn.cpubuilder.ui.theme.interactive
import edu.uconn.cpubuilder.ui.theme.rememberInteractionState

/** Border, corner marks and title bar around [content]. [context] is the dim text after the title ("Sandbox", a level title, "Levels"). */
@Composable
fun WindowFrame(chrome: WindowChrome, context: String, content: @Composable () -> Unit) {
    val maximized = chrome.maximized()
    val inset = if (maximized) 0.dp else FrameLayout.BORDER.dp
    Box(Modifier.fillMaxSize().background(Palette.bgWindow)) {
        Column(Modifier.fillMaxSize().padding(inset)) {
            TitleBar(chrome, context)
            Box(Modifier.fillMaxWidth().weight(1f)) {
                CompositionLocalProvider(LocalWindowChrome provides chrome) { content() }
            }
        }
        if (!maximized) Canvas(Modifier.fillMaxSize()) { drawBorder() }
    }
}

private fun DrawScope.drawBorder() {
    val t = 1.dp.roundToPx().coerceAtLeast(1).toFloat()
    val w = size.width
    val h = size.height
    val frame = Palette.lineFrame
    drawRect(frame, Offset.Zero, Size(w, t))
    drawRect(frame, Offset(0f, h - t), Size(w, t))
    drawRect(frame, Offset.Zero, Size(t, h))
    drawRect(frame, Offset(w - t, 0f), Size(t, h))
    drawCornerMarks()
}

@Composable
private fun TitleBar(chrome: WindowChrome, context: String) {
    Box(
        Modifier.fillMaxWidth().height(FrameLayout.TITLE_BAR.dp).background(Palette.bgChrome)
            .drawBehind { drawRect(Palette.line, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }
            .clearsFocusOnPress(),
    ) {
        val titleRow: @Composable () -> Unit = {
            Row(
                Modifier.fillMaxSize().onDoublePress(chrome.toggleMaximize),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.width(12.dp))
                ChipLogo()
                Grip(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("CPU BUILDER", modifier = Modifier.alignByBaseline(), color = Palette.text, style = Type.title, maxLines = 1)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        context,
                        modifier = Modifier.widthIn(max = 320.dp).alignByBaseline(),
                        color = Palette.textDim,
                        style = Type.caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Grip(Modifier.weight(1f))
                Spacer(Modifier.width((FrameLayout.WINDOW_BUTTON_WIDTH * 3).dp))
            }
        }
        if (chrome.maximized()) titleRow() else chrome.dragArea(titleRow)
        Row(Modifier.align(Alignment.CenterEnd).fillMaxHeight()) {
            WindowButton("Minimize", onClick = chrome.minimize, close = false) { drawLine(it, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.dp.toPx()) }
            WindowButton(if (chrome.maximized()) "Restore" else "Maximize", onClick = chrome.toggleMaximize, close = false) {
                if (chrome.maximized()) drawRestore(it) else drawSquare(it)
            }
            WindowButton("Close", onClick = chrome.close, close = true) {
                val w = 1.dp.toPx()
                drawLine(it, Offset(0f, 0f), Offset(size.width, size.height), w)
                drawLine(it, Offset(size.width, 0f), Offset(0f, size.height), w)
            }
        }
    }
}

private const val DOUBLE_PRESS_MILLIS = 400L
private const val DOUBLE_PRESS_SLOP_DP = 4

/** Calls [onDouble] on the second primary press within 400 ms and 4 dp of the first. Observes on the final pass and never consumes, so a drag area above it still sees every press. */
@OptIn(ExperimentalComposeUiApi::class)
private fun Modifier.onDoublePress(onDouble: () -> Unit): Modifier = pointerInput(Unit) {
    val slop = DOUBLE_PRESS_SLOP_DP.dp.toPx()
    awaitPointerEventScope {
        var lastTime = Long.MIN_VALUE
        var lastAt = Offset.Zero
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Final)
            if (event.type != PointerEventType.Press || event.button != PointerButton.Primary) continue
            val press = event.changes.first()
            if (press.uptimeMillis - lastTime <= DOUBLE_PRESS_MILLIS && (press.position - lastAt).getDistance() <= slop) {
                lastTime = Long.MIN_VALUE
                onDouble()
            } else {
                lastTime = press.uptimeMillis
                lastAt = press.position
            }
        }
    }
}

private fun DrawScope.drawSquare(color: Color) {
    val w = 1.dp.toPx()
    drawRect(color, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w))
}

private fun DrawScope.drawRestore(color: Color) {
    val w = 1.dp.toPx()
    val side = size.width * 0.7f
    val shift = size.width - side
    drawRect(color, Offset(w / 2, shift + w / 2), Size(side - w, side - w), style = Stroke(w))
    drawLine(color, Offset(shift + w / 2, w / 2), Offset(size.width - w / 2, w / 2), w)
    drawLine(color, Offset(size.width - w / 2, w / 2), Offset(size.width - w / 2, side - w / 2), w)
    drawLine(color, Offset(side, w / 2), Offset(shift, w / 2), w)
}

@Composable
private fun WindowButton(description: String, onClick: () -> Unit, close: Boolean, glyph: DrawScope.(Color) -> Unit) {
    val state = rememberInteractionState()
    val active = state.hovered || state.pressed
    Box(
        Modifier.width(FrameLayout.WINDOW_BUTTON_WIDTH.dp).fillMaxHeight()
            .interactive(state, onClick, radius = 0.dp, description = description, insetRing = true)
            .background(state.fill(Color.Transparent, if (close) Tone.Danger else Tone.Neutral))
            .drawBehind { drawRect(Palette.line, Offset.Zero, Size(1.dp.toPx(), size.height)) },
        contentAlignment = Alignment.Center,
    ) {
        val color = if (close && active) Palette.onData else Palette.textSoft
        Canvas(Modifier.size(10.dp)) { glyph(color) }
    }
}

@Composable
private fun ChipLogo() {
    Canvas(Modifier.size(18.dp)) {
        val u = size.width / 18f
        val stroke = 1.3f * u
        val color = Palette.data
        drawRoundRect(color, Offset(5f * u, 5f * u), Size(8f * u, 8f * u), CornerRadius(1.5f * u), Stroke(stroke))
        for (p in listOf(7.5f, 10.5f)) {
            drawLine(color, Offset(p * u, 2f * u), Offset(p * u, 5f * u), stroke, StrokeCap.Butt)
            drawLine(color, Offset(p * u, 13f * u), Offset(p * u, 16f * u), stroke, StrokeCap.Butt)
            drawLine(color, Offset(2f * u, p * u), Offset(5f * u, p * u), stroke, StrokeCap.Butt)
            drawLine(color, Offset(13f * u, p * u), Offset(16f * u, p * u), stroke, StrokeCap.Butt)
        }
    }
}

@Composable
private fun Grip(modifier: Modifier) {
    Canvas(modifier.padding(horizontal = 14.dp).height(11.dp)) {
        for (i in 0..2) {
            val y = (1.5f + 4f * i).dp.toPx()
            drawLine(Palette.line, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        }
    }
}
