package edu.uconn.cpubuilder.ui.board

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import edu.uconn.cpubuilder.board.BlockShape
import edu.uconn.cpubuilder.board.Outline
import edu.uconn.cpubuilder.board.Shapes
import edu.uconn.cpubuilder.board.extendedDatapathLayout
import edu.uconn.cpubuilder.board.forwardingDatapathLayout
import edu.uconn.cpubuilder.board.lectureDatapathLayout
import edu.uconn.cpubuilder.board.pipelinedDatapathLayout
import edu.uconn.cpubuilder.state.BoardEvent
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.RunStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BlockShapeFitTest {
    private val layouts = listOf(lectureDatapathLayout(), extendedDatapathLayout(), pipelinedDatapathLayout(), forwardingDatapathLayout())
    private val cells = listOf(16f, 12f)

    private fun planAt(layout: edu.uconn.cpubuilder.board.BoardLayout, c: Float): LabelPlan {
        val holder = BoardStateHolder()
        holder.send(BoardEvent.Load(layout))
        val run = RunStateHolder(holder.state, CoroutineScope(Dispatchers.Unconfined), tick = { }).state.value
        var measurer: TextMeasurer? = null
        val scene = ImageComposeScene(100, 100, Density(1f)) { measurer = rememberTextMeasurer() }
        scene.render(0)
        val state = holder.state.value
        val plan = LabelPlanner().plan(BoardLayout(state.placements, state.wires), run, c, checkNotNull(measurer), BoardTextStyles(c / 16f, Density(1f)))
        scene.close()
        return plan
    }

    private fun insideEllipse(rect: Rect, body: Rect): Boolean {
        val a = body.width / 2f
        val b = body.height / 2f
        return listOf(rect.topLeft, rect.topRight, rect.bottomLeft, rect.bottomRight).all { p ->
            val u = (p.x - body.center.x) / a
            val v = (p.y - body.center.y) / b
            u * u + v * v <= 1f
        }
    }

    private fun forEachBlock(outline: Outline, check: (id: String, type: String, shape: BlockShape, plan: LabelPlan, body: Rect, c: Float) -> Unit) {
        var seen = 0
        for (layout in layouts) for (c in cells) {
            val plan = planAt(layout, c)
            for (placement in layout.placements) {
                val shape = Shapes.of(placement.component)
                if (shape.outline != outline || shape.labelAbove) continue
                val body = Rect(placement.origin.x * c, placement.origin.y * c, (placement.origin.x + shape.width) * c, (placement.origin.y + shape.height) * c)
                check(placement.id, placement.component.type, shape, plan, body, c)
                seen++
            }
        }
        assertTrue(seen > 0)
    }

    @Test
    fun `oval blocks keep their name and inside port names within the outline at 100 and 75 percent`() {
        val problems = mutableListOf<String>()
        forEachBlock(Outline.OVAL) { id, type, shape, plan, body, c ->
            val own = plan.all.filter { it.box.owner == id && it.box.kind != LabelKind.VALUE_TAG }
            fun text(label: PlacedLabel) = label.layout.layoutInput.text.text
            val name = own.firstOrNull { it.box.kind == LabelKind.BLOCK_NAME }
            if (name == null) problems += "$type $id has no name at $c"
            else if (name.full != null || name.layout.didOverflowWidth || text(name) != shape.label) problems += "$type $id name is cut at $c"
            for (label in own) if (!insideEllipse(label.box.rect, body)) problems += "${text(label)} of $type $id leaves the outline at $c"
            for ((i, a) in own.withIndex()) for (b in own.drop(i + 1)) {
                if (a.box.rect.overlaps(b.box.rect)) problems += "${text(a)} meets ${text(b)} in $type $id at $c"
            }
        }
        assertTrue(problems.isEmpty(), problems.distinct().joinToString("\n"))
    }

    @Test
    fun `instruction memory names sit in the band below the last port row`() {
        for (layout in layouts) for (c in cells) {
            val plan = planAt(layout, c)
            for (placement in layout.placements.filter { it.component.type.startsWith("InstructionMemory") }) {
                val shape = Shapes.of(placement.component)
                val oy = placement.origin.y * c
                val own = plan.all.filter { it.box.owner == placement.id }
                val name = assertNotNull(own.firstOrNull { it.box.kind == LabelKind.BLOCK_NAME })
                assertNull(name.full)
                assertEquals("Instruction memory", name.layout.layoutInput.text.text)
                val lastPort = shape.anchors.filter { it.labelInside }.maxOf { it.dy }
                assertTrue(name.box.rect.top >= oy + lastPort * c, "name above the last port row at $c")
                assertTrue(name.box.rect.bottom <= oy + shape.height * c)
                for (pin in own.filter { it.box.kind == LabelKind.PIN_NAME }) assertFalse(pin.box.rect.overlaps(name.box.rect), "${pin.layout.layoutInput.text.text} meets the name at $c")
            }
        }
    }
}
