package edu.uconn.cpubuilder.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.uconn.cpubuilder.state.BoardState
import edu.uconn.cpubuilder.state.RunState
import edu.uconn.cpubuilder.ui.frame.LocalWindowChrome
import edu.uconn.cpubuilder.ui.theme.Motion
import edu.uconn.cpubuilder.ui.theme.Palette
import edu.uconn.cpubuilder.ui.theme.PresenceOf
import edu.uconn.cpubuilder.ui.theme.presenceMotion
import edu.uconn.cpubuilder.ui.scale.LocalUiScale
import edu.uconn.cpubuilder.ui.theme.Type
import edu.uconn.cpubuilder.ui.theme.interactive
import edu.uconn.cpubuilder.ui.theme.rememberInteractionState
import edu.uconn.cpubuilder.ui.theme.tooltip
import kotlin.math.roundToInt

/** A warning shown in the status strip until the player dismisses it. */
class StripNotice(val text: String, val onDismiss: () -> Unit)

/** The strip's four parts, which [SubcomposeLayout] composes in the order that gives each its share of the width. */
private enum class StripPart { Pc, Next, Notice, Right }

/** The narrowest the "Next" field may get before it is left out. */
private val NEXT_MIN = 48.dp

@Composable
fun StatusStrip(
    state: BoardState,
    run: RunState,
    ui: WorkbenchUi,
    showMachine: Boolean,
    modifier: Modifier = Modifier,
    notices: List<StripNotice> = emptyList(),
    /** False on screens with no board (encode levels): the block count and the zoom button go. */
    showBoard: Boolean = true,
    /** The block and wire counts; levels leave them out. */
    showCounts: Boolean = true,
) {
    val chrome = LocalWindowChrome.current
    val grip = chrome != null && !chrome.maximized()
    val pc = run.machine.pc
    val next = pc?.let { at -> run.program?.words?.firstOrNull { it.address == at }?.source?.trim() }
    Box(
        modifier.fillMaxWidth().height(WorkbenchLayout.statusStripHeight).background(Palette.bgChrome)
            .drawBehind { drawRect(Palette.line, size = Size(size.width, 1.dp.toPx())) },
    ) {
        SubcomposeLayout(Modifier.fillMaxSize().padding(start = 12.dp)) { constraints ->
            val gap = 18.dp.roundToPx()
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val right = subcompose(StripPart.Right) {
                Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                    if (showBoard) {
                        if (showCounts) {
                            Text(
                                "${state.placements.size} blocks · ${state.wires.size} wires", Modifier.padding(end = 10.dp),
                                color = Palette.textDim, style = Type.caption, maxLines = 1,
                            )
                        }
                        StripButton("zoom ${(ui.zoom * 100).roundToInt()}%", "Fit the circuit in the board", { ui.fitView() }, key = "Ctrl+0")
                    }
                    val scale = LocalUiScale.current
                    if (scale != null) StripButton("UI ${scale.percent}%", "Change the UI scale", scale::cycle, Modifier.padding(end = if (grip) 0.dp else 4.dp), key = "Ctrl+=")
                    if (grip) ResizeGrip(Modifier.padding(end = 4.dp))
                }
            }.map { it.measure(loose) }
            val pcField = if (showMachine) subcompose(StripPart.Pc) { Field("PC", pc?.let { "0x%08X".format(it) } ?: "—") }.map { it.measure(loose) } else emptyList()
            val rightWidth = right.sumOf { it.width }
            val pcWidth = pcField.sumOf { it.width }
            var free = (constraints.maxWidth - rightWidth - (if (pcField.isEmpty()) 0 else pcWidth + gap) - gap).coerceAtLeast(0)
            val notice = subcompose(StripPart.Notice) {
                PresenceOf(notices.takeIf { it.isNotEmpty() }) { shown ->
                    Row(Modifier.presenceMotion(riseDp = Motion.NOTICE_RISE_DP)) { for (notice in shown) Notice(notice, Modifier) }
                }
            }.map { it.measure(loose.copy(maxWidth = free)) }
            free = (free - notice.sumOf { it.width } - (if (notice.isEmpty()) 0 else gap)).coerceAtLeast(0)
            val nextField = subcompose(StripPart.Next) {
                if (showMachine && free >= NEXT_MIN.roundToPx()) Field("Next", next ?: "—")
            }.map { it.measure(loose.copy(maxWidth = free)) }
            layout(constraints.maxWidth, constraints.maxHeight) {
                var x = 0
                for (placeable in pcField + nextField + notice) {
                    placeable.placeRelative(x, (constraints.maxHeight - placeable.height) / 2)
                    x += placeable.width + gap
                }
                right.forEach { it.placeRelative(constraints.maxWidth - rightWidth, 0) }
            }
        }
    }
}

@Composable
private fun Notice(notice: StripNotice, modifier: Modifier) {
    val dismiss = rememberInteractionState()
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            notice.text, Modifier.weight(1f, fill = false).semantics { liveRegion = LiveRegionMode.Polite },
            Palette.invalid, style = Type.caption, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Box(
            Modifier.fillMaxHeight().width(24.dp).tooltip("Dismiss notice", focused = dismiss.focused).interactive(dismiss, notice.onDismiss, radius = 0.dp, description = "Dismiss notice", insetRing = true)
                .background(dismiss.fill(Color.Transparent)),
            contentAlignment = Alignment.Center,
        ) {
            Text("×", color = if (dismiss.hovered) Palette.text else Palette.textDim, style = Type.caption)
        }
    }
}

@Composable
private fun StripButton(label: String, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, key: String? = null) {
    val state = rememberInteractionState()
    Box(
        modifier.fillMaxHeight().tooltip(description, key, state.focused).interactive(state, onClick, radius = 0.dp, description = description, insetRing = true)
            .background(state.fill(Color.Transparent)).padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (state.hovered) Palette.text else Palette.textDim, style = Type.caption, maxLines = 1)
    }
}

@Composable
private fun Field(name: String, value: String, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(name, color = Palette.textDim, style = Type.caption, maxLines = 1)
        Text(value, Modifier.weight(1f, fill = false), Palette.text, style = Type.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ResizeGrip(modifier: Modifier = Modifier) {
    Canvas(modifier.size(14.dp)) {
        for (offset in listOf(4f, 8f, 12f)) {
            val d = offset.dp.toPx()
            drawLine(Palette.glyphStroke, Offset(size.width, size.height - d), Offset(size.width - d, size.height), 1.dp.toPx())
        }
    }
}
