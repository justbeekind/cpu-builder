package edu.uconn.cpubuilder.ui.board

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import edu.uconn.cpubuilder.board.forwardingDatapathLayout
import edu.uconn.cpubuilder.board.lectureDatapathLayout
import edu.uconn.cpubuilder.state.BoardEvent
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.RunStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LabelsTest {
    private val bodies = mapOf("a" to Rect(0f, 0f, 100f, 100f), "b" to Rect(200f, 0f, 300f, 100f))

    private fun box(owner: String, kind: LabelKind, x: Float, y: Float, w: Float = 20f, h: Float = 10f, limit: Rect? = null, reveal: Boolean = false) =
        LabelBox(owner, kind, Rect(x, y, x + w, y + h), limit, reveal)

    @Test
    fun `block name beats a pin name that overlaps it whatever the order`() {
        val pin = box("a", LabelKind.PIN_NAME, 40f, 40f)
        val name = box("a", LabelKind.BLOCK_NAME, 45f, 42f)
        assertEquals(setOf(name), visibleLabels(listOf(pin, name), bodies))
        assertEquals(setOf(name), visibleLabels(listOf(name, pin), bodies))
    }

    @Test
    fun `block name beats a value tag and a tag beats a pin name`() {
        val name = box("a", LabelKind.BLOCK_NAME, 120f, 10f)
        val tag = box("a", LabelKind.VALUE_TAG, 125f, 12f)
        val pin = box("b", LabelKind.PIN_NAME, 130f, 20f)
        assertEquals(setOf(name), visibleLabels(listOf(pin, tag, name), bodies - "b"))
        val tag2 = box("a", LabelKind.VALUE_TAG, 125f, 40f)
        val pin2 = box("a", LabelKind.PIN_NAME, 130f, 45f)
        assertEquals(setOf(tag2), visibleLabels(listOf(pin2, tag2), emptyMap()))
    }

    @Test
    fun `of two pin names that overlap the first one stays`() {
        val first = box("a", LabelKind.PIN_NAME, 10f, 10f)
        val second = box("a", LabelKind.PIN_NAME, 25f, 12f)
        val apart = box("a", LabelKind.PIN_NAME, 10f, 60f)
        assertEquals(listOf(first, apart), visibleLabels(listOf(first, second, apart), bodies).toList())
    }

    @Test
    fun `a pin name that leaves its limit is hidden`() {
        val limit = Rect(0f, 0f, 100f, 100f)
        val inside = box("a", LabelKind.PIN_NAME, 10f, 10f, limit = limit)
        val outside = box("a", LabelKind.PIN_NAME, 90f, 50f, limit = limit)
        assertEquals(setOf(inside), visibleLabels(listOf(inside, outside), bodies))
    }

    @Test
    fun `a value tag over another block is hidden but over its own block it stays`() {
        val own = box("a", LabelKind.VALUE_TAG, 80f, 40f)
        val other = box("a", LabelKind.VALUE_TAG, 190f, 40f)
        assertEquals(setOf(own), visibleLabels(listOf(own, other), bodies))
    }

    @Test
    fun `tags that touch each other keep the first`() {
        val first = box("a", LabelKind.VALUE_TAG, 110f, 50f, w = 40f)
        val second = box("b", LabelKind.VALUE_TAG, 140f, 52f, w = 40f)
        assertEquals(setOf(first), visibleLabels(listOf(first, second), emptyMap()))
    }

    @Test
    fun `reveal only boxes are never chosen and do not block others`() {
        val hidden = box("a", LabelKind.VALUE_TAG, 110f, 50f, reveal = true)
        val tag = box("b", LabelKind.VALUE_TAG, 112f, 52f)
        assertEquals(setOf(tag), visibleLabels(listOf(hidden, tag), emptyMap()))
    }

    @Test
    fun `the result does not depend on being asked twice`() {
        val boxes = (0 until 20).map { box("a", LabelKind.PIN_NAME, it * 7f, 10f) }
        assertEquals(visibleLabels(boxes, bodies).toList(), visibleLabels(boxes, bodies).toList())
        assertTrue(visibleLabels(boxes, bodies).size in 1 until 20)
    }

    @Test
    fun `text sizes never fall below the minimums at the lowest zoom and grow above zoom 1`() {
        for (density in listOf(1f, 1.5f, 2f)) {
            val low = boardFontSizes(density * ViewTransform.MIN_ZOOM, density)
            assertEquals(true, low.port >= BoardType.MIN_PORT * density)
            assertEquals(true, low.chip >= BoardType.MIN_CHIP * density)
            assertEquals(true, low.block >= BoardType.MIN_BLOCK * density)
            val high = boardFontSizes(density * 2f, density)
            assertEquals(BoardType.PORT * density * 2f, high.port, 0.001f)
            assertEquals(BoardType.CHIP * density * 2f, high.chip, 0.001f)
            assertEquals(BoardType.BLOCK * density * 2f, high.block, 0.001f)
        }
        assertEquals(8f, boardFontSizes(0.4f, 1f).port)
        assertEquals(9f, boardFontSizes(0.4f, 1f).chip)
        assertEquals(9f, boardFontSizes(0.4f, 1f).block)
        assertFalse(BoardType.PORT * 0.4f >= BoardType.MIN_PORT)
    }

    @Test
    fun `a tag that touches a name moves along its wire until it is 2 clear`() {
        val name = Rect(100f, 0f, 160f, 10f)
        val tag = Rect(161f, 0f, 181f, 10f)
        val moved = clearOfNames(tag, 1f, 0f, 16f, listOf(name), 2f)
        assertEquals(tag.translate(4f, 0f), moved, "one quarter cell is enough here")
        assertFalse(name.inflate(2f).overlaps(moved))
    }

    @Test
    fun `a tag that is already clear stays and one that cannot clear stays too`() {
        val name = Rect(100f, 0f, 160f, 10f)
        val clear = Rect(163f, 0f, 183f, 10f)
        assertEquals(clear, clearOfNames(clear, 1f, 0f, 16f, listOf(name), 2f))
        val touching = Rect(161f, 0f, 181f, 10f)
        assertEquals(touching, clearOfNames(touching, 1f, 0f, 16f, listOf(name), 2f) { false })
        assertEquals(touching, clearOfNames(touching, 0f, 0f, 16f, listOf(name), 2f))
    }

    @Test
    fun `a name gives way to a tag it cannot be moved from, ending 2 short of it`() {
        val name = Rect(100f, 0f, 160f, 10f)
        val tag = Rect(150f, 0f, 170f, 10f)
        val width = widthClearOf(name, listOf(tag), 2f)
        assertEquals(2f * (150f - 130f - 2f), width, 0.001f)
        assertEquals(60f, widthClearOf(name, listOf(Rect(300f, 0f, 320f, 10f)), 2f))
        assertEquals(0f, widthClearOf(name, listOf(Rect(120f, 0f, 140f, 10f)), 2f), "a tag over the middle leaves nothing")
        assertEquals(2f * (130f - 110f - 2f), widthClearOf(name, listOf(Rect(90f, 0f, 110f, 10f)), 2f), 0.001f)
    }

    private fun planAt(layout: edu.uconn.cpubuilder.board.BoardLayout, zoom: Float, density: Float = 1f): LabelPlan {
        val holder = BoardStateHolder()
        holder.send(BoardEvent.Load(layout))
        val run = RunStateHolder(holder.state, CoroutineScope(Dispatchers.Unconfined), tick = { }).state.value
        var measurer: TextMeasurer? = null
        val scene = ImageComposeScene(100, 100, Density(density)) { measurer = rememberTextMeasurer() }
        scene.render(0)
        val c = 16f * zoom * density
        val state = holder.state.value
        val plan = LabelPlanner().plan(BoardLayout(state.placements, state.wires), run, c, checkNotNull(measurer), BoardTextStyles(c / 16f, Density(density)))
        scene.close()
        return plan
    }

    @Test
    fun `at every zoom no name is wider than its block plus 4 dp a side and no tag is within 2 dp of a name`() {
        for (layout in listOf(lectureDatapathLayout(), forwardingDatapathLayout())) {
            for (zoom in listOf(ViewTransform.MIN_ZOOM, 0.45f, 0.72f, 1f)) {
                val plan = planAt(layout, zoom)
                val c = 16f * zoom
                val bodies = layout.placements.associate { it.id to edu.uconn.cpubuilder.board.Shapes.of(it.component).let { shape -> it.origin.x * c to shape.width * c } }
                val names = plan.all.filter { it.box.kind == LabelKind.BLOCK_NAME }
                for (name in names) {
                    val (_, width) = bodies.getValue(name.box.owner)
                    assertTrue(name.box.rect.width <= width + 8f + 0.01f, "${name.box.owner} is ${name.box.rect.width} wide in a $width block at $zoom")
                }
                for (tag in plan.visible.filter { it.box.kind == LabelKind.VALUE_TAG }) {
                    for (name in names) assertFalse(name.box.rect.inflate(2f).overlaps(tag.box.rect), "tag of ${tag.box.owner} touches ${name.box.owner} at $zoom")
                }
            }
        }
    }

    @Test
    fun `a name cut short keeps its whole text for hover, and none that fits does`() {
        val plan = planAt(lectureDatapathLayout(), 0.45f)
        val cut = plan.all.filter { it.full != null }
        assertTrue(cut.isNotEmpty(), "something is cut short at 45%: ${plan.all.filter { it.box.kind == LabelKind.BLOCK_NAME }.map { it.box.owner + ":" + it.box.rect.width }}")
        for (name in cut) assertTrue(name.full!!.layout.size.width > name.layout.size.width)
        val roomy = planAt(lectureDatapathLayout(), 2f)
        assertTrue(roomy.all.none { it.full != null })
    }

    @Test
    fun `no two shown value tags overlap or touch at any zoom`() {
        for (layout in listOf(lectureDatapathLayout(), forwardingDatapathLayout())) {
            for (zoom in listOf(ViewTransform.MIN_ZOOM, 0.45f, 0.72f, 1f, 2f)) {
                val tags = planAt(layout, zoom).visible.filter { it.box.kind == LabelKind.VALUE_TAG }
                for ((i, a) in tags.withIndex()) for (b in tags.drop(i + 1)) {
                    assertFalse(a.box.rect.inflate(1f).overlaps(b.box.rect), "tags of ${a.box.owner} and ${b.box.owner} touch at $zoom")
                }
            }
        }
    }

    @Test
    fun `a block with more than 6 outputs shows its tags only while it is hovered or selected`() {
        val layout = forwardingDatapathLayout()
        val crowded = layout.placements.filter { it.component.outputs.size > MAX_OUTPUT_TAGS }
        assertTrue(crowded.isNotEmpty(), "the pipeline registers have more than $MAX_OUTPUT_TAGS outputs")
        for (zoom in listOf(0.45f, 0.72f, 1f)) {
            val plan = planAt(layout, zoom)
            for (placement in crowded) {
                assertTrue(plan.visible.none { it.box.kind == LabelKind.VALUE_TAG && it.box.owner == placement.id }, "${placement.id} shows no tag by itself at $zoom")
                val held = plan.hiddenOf(placement.id).filter { it.box.kind == LabelKind.VALUE_TAG }
                assertEquals(
                    layout.wires.map { it.from }.filter { it.component == placement.id }.distinct().size, held.size,
                    "${placement.id} keeps every wired output's tag for hover and selection at $zoom",
                )
            }
            assertTrue(plan.visible.any { it.box.kind == LabelKind.VALUE_TAG }, "blocks with few outputs still show theirs")
        }
    }
}
