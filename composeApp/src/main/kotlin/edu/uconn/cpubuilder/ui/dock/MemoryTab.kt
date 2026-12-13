package edu.uconn.cpubuilder.ui.dock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import edu.uconn.cpubuilder.core.cpu.Memory
import edu.uconn.cpubuilder.state.RunState
import edu.uconn.cpubuilder.ui.theme.Palette
import edu.uconn.cpubuilder.ui.theme.ScrollColumn
import edu.uconn.cpubuilder.ui.theme.SectionLabel
import edu.uconn.cpubuilder.ui.theme.Type

/** One row of the Memory tab. */
class MemoryRow(val address: Int, val word: Int, val changed: Boolean)

/**
 * The words to list, by address: every word that holds something, plus any word the last step changed (a word the step wrote as 0 is still listed,
 * once, so the change can be seen).
 */
fun memoryRows(memory: Memory, previous: Memory?): List<MemoryRow> {
    val now = memory.words()
    val before = previous?.words().orEmpty()
    val changed = (now.keys + before.keys).filter { (now[it] ?: 0) != (before[it] ?: 0) }.toSet().takeIf { previous != null }.orEmpty()
    return (now.keys + changed).distinct().sortedWith { a, b -> a.toUInt().compareTo(b.toUInt()) }
        .map { MemoryRow(it, now[it] ?: 0, it in changed) }
}

@Composable
fun MemoryTab(run: RunState) {
    val memory = run.machine.memory
    val rows = if (memory == null) emptyList() else memoryRows(memory, run.previousMachine?.memory)
    ScrollColumn(Modifier.fillMaxSize().background(Palette.bgWell), contentModifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp), fade = Palette.bgWell) {
        if (rows.isEmpty()) {
            Text("Nothing in data memory yet.", color = Palette.textDim, style = Type.body)
            return@ScrollColumn
        }
        Column(Modifier.widthIn(max = 280.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SectionLabel("Address", Modifier.weight(1f))
                SectionLabel("Word", Modifier.weight(1f))
            }
            for (row in rows) {
                Row(
                    Modifier.fillMaxWidth().background(if (row.changed) Palette.dataWash else Color.Transparent).padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text("0x%08X".format(row.address), Modifier.weight(1f), if (row.changed) Palette.dataText else Palette.textDim, style = Type.bodyRow)
                    Text(
                        "0x%08X".format(row.word), Modifier.weight(1f),
                        if (row.changed) Palette.dataText else if (row.word == 0) Palette.textDim else Palette.text, style = Type.bodyRow,
                    )
                }
            }
        }
    }
}
