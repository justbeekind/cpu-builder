package edu.uconn.cpubuilder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.uconn.cpubuilder.board.BoardLayout
import edu.uconn.cpubuilder.board.extendedDatapathLayout
import edu.uconn.cpubuilder.board.forwardingDatapathLayout
import edu.uconn.cpubuilder.board.lectureDatapathLayout
import edu.uconn.cpubuilder.board.pipelinedDatapathLayout
import edu.uconn.cpubuilder.ui.theme.BoardFont
import edu.uconn.cpubuilder.ui.theme.Palette

/** What the sandbox's "Load…" menu lists, in order. */
val LOAD_OPTIONS: List<Pair<String, () -> BoardLayout>> = listOf(
    "Lecture datapath" to ::lectureDatapathLayout,
    "Extended datapath" to ::extendedDatapathLayout,
    "Pipeline (no hazard logic)" to ::pipelinedDatapathLayout,
    "Pipeline with forwarding" to ::forwardingDatapathLayout,
)

/** The menu hangs below the top bar's right edge; a click anywhere else closes it. */
@Composable
fun LoadMenu(onPick: (BoardLayout) -> Unit, onClose: () -> Unit) {
    Box(
        Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose),
    ) {
        Column(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = WorkbenchLayout.topBarHeight, end = WorkbenchLayout.LOAD_MENU_EDGE.dp)
                .width(WorkbenchLayout.LOAD_MENU_WIDTH.dp)
                .background(Palette.panelBackground, RoundedCornerShape(6.dp))
                .border(1.dp, Palette.blockStroke, RoundedCornerShape(6.dp))
                .padding(WorkbenchLayout.LOAD_MENU_PADDING.dp),
        ) {
            for ((label, layout) in LOAD_OPTIONS) {
                Box(
                    Modifier.fillMaxWidth().height(WorkbenchLayout.LOAD_ROW_HEIGHT.dp).clickable { onPick(layout()) }.padding(horizontal = 8.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(label, color = Palette.text, fontFamily = BoardFont, fontSize = 13.sp)
                }
            }
        }
    }
}
