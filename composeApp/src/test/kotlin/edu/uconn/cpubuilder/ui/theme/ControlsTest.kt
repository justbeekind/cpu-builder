package edu.uconn.cpubuilder.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jetbrains.skia.EncodedImageFormat

class ControlsTest {
    private var enabledClicks = 0
    private var disabledClicks = 0
    private var clock = 0L

    private val scene = ImageComposeScene(900, 140, Density(1f)) {
        Column(Modifier.background(Palette.bgPanel).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ControlButton("Enabled", true, { enabledClicks++ }, icon = BarIcon.Levels, width = 100.dp)
                ControlButton("Disabled", false, { disabledClicks++ }, icon = BarIcon.Undo, width = 100.dp)
                ControlButton("Run", true, {}, icon = BarIcon.Run, style = ControlStyle.Primary)
                ControlButton("Clear board", true, {}, style = ControlStyle.Dashed)
                SegmentedGroup {
                    segment("Back", true, {}, icon = BarIcon.StepBack)
                    segment("Step", true, {}, icon = BarIcon.Step)
                    segment("Reset", false, {}, icon = BarIcon.Reset)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BarIcon.entries.forEach { ControlButton(it.name, true, {}, icon = it) }
            }
            SectionLabel("Load datapath")
            HLine()
        }
    }

    @AfterTest
    fun close() = scene.close()

    private fun frame() = scene.render(clock.also { clock += 16_000_000 }).let { scene.render(clock) }

    private fun click(at: Offset) {
        scene.sendPointerEvent(PointerEventType.Move, at)
        frame()
        scene.sendPointerEvent(PointerEventType.Press, at, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
        frame()
        scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
        frame()
    }

    @Test
    fun enabledButtonFiresAndDisabledDoesNot() {
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "controls.png").writeBytes(frame().encodeToData(EncodedImageFormat.PNG)!!.bytes)
        click(Offset(12f + 50f, 12f + 14f))
        click(Offset(12f + 100f + 8f + 50f, 12f + 14f))
        assertEquals(1, enabledClicks)
        assertEquals(0, disabledClicks)
    }
}
