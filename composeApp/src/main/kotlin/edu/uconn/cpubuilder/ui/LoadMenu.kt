package edu.uconn.cpubuilder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import edu.uconn.cpubuilder.board.BoardLayout
import edu.uconn.cpubuilder.board.extendedDatapathLayout
import edu.uconn.cpubuilder.board.forwardingDatapathLayout
import edu.uconn.cpubuilder.board.lectureDatapathLayout
import edu.uconn.cpubuilder.board.pipelinedDatapathLayout
import edu.uconn.cpubuilder.ui.theme.Corner
import edu.uconn.cpubuilder.ui.theme.LocalActionOrigin
import edu.uconn.cpubuilder.ui.theme.LocalPresence
import edu.uconn.cpubuilder.ui.theme.Motion
import edu.uconn.cpubuilder.ui.theme.presenceMotion
import edu.uconn.cpubuilder.ui.theme.Palette
import edu.uconn.cpubuilder.ui.theme.Type
import edu.uconn.cpubuilder.ui.theme.interactive
import edu.uconn.cpubuilder.ui.theme.rememberFocusReturn
import edu.uconn.cpubuilder.ui.theme.rememberInteractionState

/** What the sandbox's "Load…" menu lists, in order. */
val LOAD_OPTIONS: List<Pair<String, () -> BoardLayout>> = listOf(
    "Lecture datapath" to ::lectureDatapathLayout,
    "Extended datapath" to ::extendedDatapathLayout,
    "Pipeline (no hazard logic)" to ::pipelinedDatapathLayout,
    "Pipeline with forwarding" to ::forwardingDatapathLayout,
)

/** The menu grows from its top right corner, the one nearest the Load button. */
val LOAD_MENU_ORIGIN = TransformOrigin(1f, 0f)

/**
 * The menu hangs below the top bar's right edge; a click anywhere else closes it. Opened from the keyboard it takes focus on its first row
 * (the rows come after the status strip in Tab order otherwise), Up and Down move between the rows, and closing it returns focus to the
 * control that opened it.
 */
@Composable
fun LoadMenu(onPick: (BoardLayout) -> Unit, onClose: () -> Unit) {
    val leaving = LocalPresence.current?.exiting == true
    val fromKeyboard = LocalActionOrigin.current.keyboard
    val states = LOAD_OPTIONS.map { rememberInteractionState() }
    rememberFocusReturn()
    LaunchedEffect(Unit) {
        if (fromKeyboard) {
            withFrameNanos { }
            states.first().requester.requestFocus()
        }
    }
    Box(
        Modifier.fillMaxSize().pointerInput(onClose, leaving) { if (!leaving) detectTapGestures { onClose() } },
    ) {
        Column(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = WorkbenchLayout.topBarHeight, end = WorkbenchLayout.LOAD_MENU_EDGE.dp)
                .width(WorkbenchLayout.LOAD_MENU_WIDTH.dp)
                .presenceMotion(scaleFrom = Motion.ENTER_SCALE, origin = LOAD_MENU_ORIGIN)
                .background(Palette.bgPanel, Corner.Control.shape)
                .border(1.dp, Palette.lineStrong, Corner.Control.shape)
                .padding(WorkbenchLayout.LOAD_MENU_PADDING.dp)
                .onPreviewKeyEvent { event ->
                    val step = when (event.key) { Key.DirectionDown -> 1; Key.DirectionUp -> -1; else -> return@onPreviewKeyEvent false }
                    if (event.type == KeyEventType.KeyDown) {
                        val at = states.indexOfFirst { it.focused }
                        if (at >= 0) states[(at + step).mod(states.size)].requester.requestFocus()
                    }
                    true
                },
        ) {
            for ((i, option) in LOAD_OPTIONS.withIndex()) {
                val (label, layout) = option
                val state = states[i]
                Box(
                    Modifier.fillMaxWidth().height(WorkbenchLayout.LOAD_ROW_HEIGHT.dp)
                        .interactive(state, { onPick(layout()) }, Corner.Tag.radius)
                        .background(state.fill(Color.Transparent), Corner.Tag.shape)
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(label, color = Palette.text, style = Type.control)
                }
            }
        }
    }
}
