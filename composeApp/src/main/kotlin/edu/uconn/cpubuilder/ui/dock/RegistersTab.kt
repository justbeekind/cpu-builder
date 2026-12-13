package edu.uconn.cpubuilder.ui.dock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import edu.uconn.cpubuilder.core.isa.Registers
import edu.uconn.cpubuilder.state.RunState
import edu.uconn.cpubuilder.ui.theme.Palette
import edu.uconn.cpubuilder.ui.theme.ScrollColumn
import edu.uconn.cpubuilder.ui.theme.Type

@Composable
fun RegistersTab(run: RunState) {
    val registers = run.machine.registers
    ScrollColumn(Modifier.fillMaxSize().background(Palette.bgWell), contentModifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp), fade = Palette.bgWell) {
        if (registers == null) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("No register file on the board yet", color = Palette.text, style = Type.body)
                Text(
                    "Registers show up once the board has exactly one register file.",
                    color = Palette.textDim, style = Type.caption,
                )
            }
            return@ScrollColumn
        }
        val previous = run.previousMachine?.registers
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            for (column in 0 until 4) {
                Column(Modifier.weight(1f)) {
                    for (number in column * 8 until column * 8 + 8) {
                        val changed = previous != null && previous[number] != registers[number]
                        Row(
                            Modifier.fillMaxWidth()
                                .background(if (changed) Palette.dataWash else Color.Transparent)
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                "x%-2d %-4s".format(number, Registers.abiName(number)),
                                color = if (changed) Palette.dataText else Palette.textDim,
                                style = Type.bodyRow,
                            )
                            Text(
                                "0x%08X".format(registers[number]),
                                color = if (changed) Palette.dataText else if (registers[number] == 0) Palette.textDim else Palette.text,
                                style = Type.bodyRow,
                            )
                        }
                    }
                }
            }
        }
    }
}
