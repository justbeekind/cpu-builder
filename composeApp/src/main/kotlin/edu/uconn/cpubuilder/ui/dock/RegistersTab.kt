package edu.uconn.cpubuilder.ui.dock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.uconn.cpubuilder.core.isa.Registers
import edu.uconn.cpubuilder.state.RunState
import edu.uconn.cpubuilder.ui.theme.BoardFont
import edu.uconn.cpubuilder.ui.theme.Palette

@Composable
fun RegistersTab(run: RunState) {
    val machine = run.machine
    if (machine == null) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("No register file on the board yet", color = Palette.text, fontFamily = BoardFont, fontSize = 13.sp)
            Text(
                "Registers show up once the board has one PC, one register file and one data memory, and the PC has a value.",
                color = Palette.secondaryText, fontFamily = BoardFont, fontSize = 12.sp,
            )
        }
        return
    }
    val previous = run.previousMachine
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        for (column in 0 until 4) {
            Column(Modifier.weight(1f)) {
                for (number in column * 8 until column * 8 + 8) {
                    val changed = previous != null && previous.registers[number] != machine.registers[number]
                    Text(
                        "x%-2d %-4s 0x%08X".format(number, Registers.abiName(number), machine.registers[number]),
                        Modifier.fillMaxWidth()
                            .background(if (changed) Palette.data.copy(alpha = 0.25f) else Palette.boardBackground)
                            .padding(horizontal = 4.dp),
                        if (changed) Palette.data else Palette.text,
                        fontFamily = BoardFont, fontSize = 12.sp, lineHeight = 16.sp,
                    )
                }
            }
        }
    }
}
