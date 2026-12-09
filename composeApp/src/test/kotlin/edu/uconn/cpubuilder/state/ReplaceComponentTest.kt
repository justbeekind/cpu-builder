package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.board.BoardLayout
import edu.uconn.cpubuilder.board.Placement
import edu.uconn.cpubuilder.board.lectureDatapathLayout
import edu.uconn.cpubuilder.core.components.AluControl
import edu.uconn.cpubuilder.core.components.Alu
import edu.uconn.cpubuilder.core.components.MainControl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReplaceComponentTest {
    private val holder = BoardStateHolder()
    private val state get() = holder.state.value

    private fun placeControl(locked: Boolean = false) {
        holder.send(BoardEvent.Open(
            BoardLayout(
                listOf(
                    Placement("control", MainControl(), Cell(5, 5), locked = locked),
                    Placement("alu", Alu(), Cell(30, 5)),
                ),
                emptyList(),
            ),
            null,
        ))
    }

    private val changed = MainControl(MainControl.LECTURE_TABLE - 0b0110011)

    @Test
    fun `replaces the component and keeps position id part lock and wires`() {
        placeControl(locked = true)
        val before = state.placements.getValue("control")
        holder.send(BoardEvent.ReplaceComponent("control", changed))
        val after = state.placements.getValue("control")
        assertEquals(changed, after.component)
        assertEquals(before.copy(component = changed), after)
        assertTrue(after.locked)
        assertEquals(before.part, after.part)
    }

    @Test
    fun `is one undo step and undo restores the old table`() {
        placeControl()
        holder.send(BoardEvent.ReplaceComponent("control", changed))
        assertTrue(state.canUndo)
        holder.send(BoardEvent.Undo)
        assertEquals(MainControl(), state.placements.getValue("control").component)
        assertFalse(state.canUndo)
        holder.send(BoardEvent.Redo)
        assertEquals(changed, state.placements.getValue("control").component)
    }

    @Test
    fun `a different type or different ports is rejected`() {
        placeControl()
        val before = state
        holder.send(BoardEvent.ReplaceComponent("control", Alu()))
        holder.send(BoardEvent.ReplaceComponent("control", MainControl(MainControl.EXTENDED_TABLE, extended = true)))
        holder.send(BoardEvent.ReplaceComponent("alu", AluControl()))
        holder.send(BoardEvent.ReplaceComponent("missing", MainControl()))
        assertEquals(before, state)
    }

    @Test
    fun `an equal component changes nothing`() {
        placeControl()
        holder.send(BoardEvent.ReplaceComponent("control", MainControl()))
        assertFalse(state.canUndo)
    }

    @Test
    fun `wires stay`() {
        holder.send(BoardEvent.Open(lectureDatapathLayout(), null))
        val wires = state.wires
        holder.send(BoardEvent.ReplaceComponent("control", changed))
        assertEquals(wires, state.wires)
    }
}
