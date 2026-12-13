package edu.uconn.cpubuilder.ui

import androidx.compose.ui.unit.dp
import edu.uconn.cpubuilder.state.RunState
import edu.uconn.cpubuilder.core.asm.AssemblyResult
import edu.uconn.cpubuilder.core.asm.assemble
import edu.uconn.cpubuilder.core.machine.MachineView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ToolbarFormTest {
    private val widths = listOf(2560, 1400, 1240, 1100, 960)

    private val sandboxControls = setOf(
        ToolbarControl.Levels, ToolbarControl.Undo, ToolbarControl.Redo, ToolbarControl.StepBack, ToolbarControl.Step, ToolbarControl.Run,
        ToolbarControl.Restart, ToolbarControl.Cycle, ToolbarControl.Speed, ToolbarControl.Load, ToolbarControl.ClearBoard, ToolbarControl.Help,
    )
    private val levelControls = setOf(
        ToolbarControl.Levels, ToolbarControl.Undo, ToolbarControl.Redo, ToolbarControl.StepBack, ToolbarControl.Step, ToolbarControl.Run,
        ToolbarControl.Restart, ToolbarControl.Cycle, ToolbarControl.Speed, ToolbarControl.ResetLevel, ToolbarControl.Help,
    )

    @Test
    fun `every control is present and the toolbar fits at each width in both modes`() {
        for (level in listOf(false, true)) for (width in widths) {
            val form = ToolbarLayout.form(width.toFloat(), level)
            val shown = ToolbarLayout.controls(form, level).toSet()
            assertTrue(shown.containsAll(if (level) levelControls else sandboxControls), "controls at $width dp, level=$level: $shown")
            assertTrue(ToolbarLayout.totalWidth(form, level) <= width, "width at $width dp, level=$level is ${ToolbarLayout.totalWidth(form, level)}")
        }
    }

    @Test
    fun `the form steps down as the window narrows`() {
        val sandbox = widths.map { ToolbarLayout.form(it.toFloat(), false) }
        assertEquals(ToolbarForm(loadLabel = true, iconOnly = false, shortReadouts = false), sandbox[0])
        assertEquals(sandbox[0], sandbox[1])
        assertEquals(ToolbarForm(loadLabel = false, iconOnly = false, shortReadouts = false), sandbox[2])
        assertEquals(ToolbarForm(loadLabel = false, iconOnly = true, shortReadouts = false), sandbox[3])
        assertEquals(ToolbarForm(loadLabel = false, iconOnly = true, shortReadouts = true), sandbox[4])
        assertTrue(ToolbarLayout.form(1400f, true).let { !it.iconOnly })
        assertTrue(ToolbarLayout.form(960f, true).shortReadouts)
    }

    @Test
    fun `icon only history buttons are narrower than their labelled form`() {
        val labelled = ToolbarForm(loadLabel = false, iconOnly = false, shortReadouts = false)
        val icons = labelled.copy(iconOnly = true)
        for (control in listOf(ToolbarControl.Undo, ToolbarControl.Redo, ToolbarControl.StepBack)) {
            assertTrue(ToolbarLayout.width(control, icons) < ToolbarLayout.width(control, labelled))
        }
        assertEquals(ToolbarLayout.width(ToolbarControl.Step, labelled), ToolbarLayout.width(ToolbarControl.Step, icons))
    }

    @Test
    fun `button centres follow the slots with one gap in front of a button`() {
        val form = ToolbarLayout.form(1400f, false)
        val levels = ToolbarLayout.width(ToolbarControl.Levels, form)
        val undo = ToolbarLayout.width(ToolbarControl.Undo, form)
        assertEquals(ToolbarLayout.EDGE + levels / 2f, WorkbenchLayout.buttonCenterX("Levels", false, 1400f))
        assertEquals(ToolbarLayout.EDGE + levels + ToolbarLayout.GAP + undo / 2f, WorkbenchLayout.buttonCenterX("Undo", false, 1400f))
        val redo = ToolbarLayout.width(ToolbarControl.Redo, form)
        assertEquals(ToolbarLayout.EDGE + levels + ToolbarLayout.GAP + undo + redo / 2f, WorkbenchLayout.buttonCenterX("Redo", false, 1400f))
        val clear = ToolbarLayout.width(ToolbarControl.ClearBoard, form)
        val help = ToolbarLayout.width(ToolbarControl.Help, form)
        assertEquals(1400f - ToolbarLayout.EDGE - help / 2f, WorkbenchLayout.buttonCenterX("Help", false, 1400f))
        assertEquals(1400f - ToolbarLayout.EDGE - help - ToolbarLayout.GAP - clear / 2f, WorkbenchLayout.buttonCenterX("Clear board", false, 1400f))
    }

    @Test
    fun `centres never overlap and stay inside the window`() {
        for (level in listOf(false, true)) for (width in widths) {
            val form = ToolbarLayout.form(width.toFloat(), level)
            val spans = ToolbarLayout.controls(form, level).map {
                val half = ToolbarLayout.width(it, form) / 2f
                val centre = checkNotNull(ToolbarLayout.centerX(it, level, width.toFloat()))
                centre - half to centre + half
            }.sortedBy { it.first }
            assertTrue(spans.first().first >= 0f && spans.last().second <= width, "inside at $width")
            for ((a, b) in spans.zipWithNext()) assertTrue(a.second <= b.first + 0.01f, "overlap at $width dp, level=$level: $a $b")
        }
    }

    @Test
    fun `controls a form does not show have no centre`() {
        assertNull(ToolbarLayout.centerX(ToolbarControl.LoadLabel, false, 960f))
        assertNull(ToolbarLayout.centerX(ToolbarControl.ResetLevel, false, 1400f))
        assertNotEquals(null, ToolbarLayout.centerX(ToolbarControl.LoadLabel, false, 1400f))
    }

    private fun run(source: String, running: Boolean = false, halted: Boolean = false): RunState {
        val program = (assemble(source) as AssemblyResult.Success).program
        return RunState(
            source, 0, emptyList(), program, emptyList(), 0, emptyMap(),
            MachineView(null, null, null), null, false, halted, running, 4,
        )
    }

    @Test
    fun `the tag always says ready, no program, running or halted`() {
        assertEquals(RunTag.NoProgram, runTag(run("")))
        assertEquals(RunTag.NoProgram, runTag(run("# only a comment")))
        assertEquals(RunTag.Ready, runTag(run("add x1, x1, x1")))
        assertEquals("READY", RunTag.Ready.label)
        assertEquals(RunTag.Running, runTag(run("add x1, x1, x1", running = true)))
        assertEquals(RunTag.Halted, runTag(run("add x1, x1, x1", halted = true)))
        assertFalse(RunTag.NoProgram.label.isEmpty())
        assertEquals("NOT ASSEMBLED", RunTag.NotAssembled.label)
    }

    @Test
    fun `the dock is 210 dp by default but at most 34 percent of the content, 26 percent on a short window`() {
        assertEquals(210.dp, WorkbenchLayout.dockHeightFor(900.dp, null, collapsed = false))
        assertEquals(540.dp * 0.26f, WorkbenchLayout.dockHeightFor(540.dp, null, collapsed = false))
        assertEquals(639.dp * 0.26f, WorkbenchLayout.dockHeightFor(639.dp, null, collapsed = false))
        assertEquals(210.dp, WorkbenchLayout.dockHeightFor(640.dp, null, collapsed = false))
        assertEquals(WorkbenchLayout.dockTabHeight, WorkbenchLayout.dockHeightFor(900.dp, 400.dp, collapsed = true))
        assertEquals(540.dp, WorkbenchLayout.dockHeightFor(900.dp, 800.dp, collapsed = false))
        assertEquals(WorkbenchLayout.dockTabHeight, WorkbenchLayout.dockHeightFor(900.dp, 2.dp, collapsed = false))
        assertEquals(320.dp, WorkbenchLayout.dockHeightFor(900.dp, 320.dp, collapsed = false))
    }

    @Test
    fun `resizing the dock keeps it between the tab row and 60 percent and reopens a collapsed one`() {
        val ui = WorkbenchUi()
        ui.dockCollapsed = true
        ui.resizeDock(900.dp, (-100).dp)
        assertEquals(false, ui.dockCollapsed)
        assertEquals(WorkbenchLayout.dockHeight + 100.dp, ui.dockHeightIn(900.dp))
        ui.resizeDock(900.dp, (-1000).dp)
        assertEquals(540.dp, ui.dockHeightIn(900.dp))
        ui.resizeDock(900.dp, 1000.dp)
        assertEquals(WorkbenchLayout.dockTabHeight, ui.dockHeightIn(900.dp))
        ui.resetDockHeight()
        assertEquals(WorkbenchLayout.dockHeight, ui.dockHeightIn(900.dp))
    }
}
