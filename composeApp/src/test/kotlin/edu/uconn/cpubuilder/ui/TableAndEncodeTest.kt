package edu.uconn.cpubuilder.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import edu.uconn.cpubuilder.ALU_BLANK
import edu.uconn.cpubuilder.App
import edu.uconn.cpubuilder.MAIN_BLANK
import edu.uconn.cpubuilder.board.Shapes
import edu.uconn.cpubuilder.core.components.AluControl
import edu.uconn.cpubuilder.core.components.MainControl
import edu.uconn.cpubuilder.encodeLevel
import edu.uconn.cpubuilder.game.bench.Verdict
import edu.uconn.cpubuilder.game.level.Level
import edu.uconn.cpubuilder.game.progress.SaveStore
import edu.uconn.cpubuilder.state.AppStateHolder
import edu.uconn.cpubuilder.state.Screen
import edu.uconn.cpubuilder.state.SessionEvent
import edu.uconn.cpubuilder.state.TableView
import edu.uconn.cpubuilder.state.encodeSolved
import edu.uconn.cpubuilder.state.openTable
import edu.uconn.cpubuilder.tableLevel
import edu.uconn.cpubuilder.ui.dock.ControlTableLayout
import edu.uconn.cpubuilder.ui.levels.ContractCardLayout
import edu.uconn.cpubuilder.ui.levels.ContractPanelLayout
import edu.uconn.cpubuilder.ui.levels.LevelSelectLayout
import edu.uconn.cpubuilder.ui.levels.ResultsLayout
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat

private const val WIDTH = 1400
private const val HEIGHT = 900

@OptIn(InternalComposeUiApi::class)
class TableAndEncodeTest {
    private val store = SaveStore(Files.createTempDirectory("cpu-builder-table-ui").resolve("save.json"))
    private val window = Offset(WIDTH.toFloat(), HEIGHT.toFloat())
    private val current = CurrentWorkspace()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private var scene: ImageComposeScene? = null
    private var app = AppStateHolder(emptyList(), store)
    private var clock = 0L
    private var pressed = false

    private fun start(level: Level) {
        app = AppStateHolder(listOf(level), store)
        scene = ImageComposeScene(WIDTH, HEIGHT, Density(1f)) {
            App(app = app, scope = scope, io = Dispatchers.Unconfined, current = current)
        }
        frame()
        click(LevelSelectLayout.cardCenter(1, 0))
        assertEquals(Screen.Playing(level.id), app.state.value.screen)
        click(ContractCardLayout.startWork(window))
    }

    @AfterTest
    fun close() {
        scene?.close()
    }

    private val ws get() = checkNotNull(current.value)
    private val board get() = ws.board.state.value
    private val session get() = ws.session!!.state.value

    private fun frame() = checkNotNull(scene).let { it.render(clock.also { clock += 16_000_000 }); it.render(clock) }

    private fun screenshot(name: String) {
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").writeBytes(frame().encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    private fun pointer(type: PointerEventType, at: Offset) {
        val down = type == PointerEventType.Press || (type == PointerEventType.Move && pressed)
        checkNotNull(scene).sendPointerEvent(
            type, at,
            buttons = PointerButtons(isPrimaryPressed = down),
            button = if (type == PointerEventType.Press || type == PointerEventType.Release) PointerButton.Primary else null,
        )
        frame()
    }

    private fun click(at: Offset) {
        pointer(PointerEventType.Move, at)
        pressed = true
        pointer(PointerEventType.Press, at)
        pressed = false
        pointer(PointerEventType.Release, at)
    }

    private val runTests = Offset(
        WIDTH - ContractPanelLayout.WIDTH + ContractPanelLayout.RUN_TESTS_X,
        HEIGHT - 230f - ContractPanelLayout.RUN_TESTS_FROM_BOTTOM,
    )

    private fun cell(row: Int, column: Int) =
        ControlTableLayout.cellCenter(checkNotNull(session.table).view, row, column, HEIGHT)

    private fun clickCell(row: Int, column: Int, text: String) {
        repeat(8) { if (checkNotNull(session.table).view.rows[row].cells[column] != text) click(cell(row, column)) }
        assertEquals(text, checkNotNull(session.table).view.rows[row].cells[column])
    }

    private fun fill(rows: IntRange, goal: TableView) {
        for (r in rows) for (c in goal.inputColumns until goal.rows[r].cells.size) clickCell(r, c, goal.rows[r].cells[c])
    }

    private fun rgb(color: Int) = Triple((color shr 16) and 0xFF, (color shr 8) and 0xFF, color and 0xFF)

    @Test
    fun `clicking main control cells changes the block on the board and the filled table passes`() {
        start(tableLevel("control", MAIN_BLANK))
        val goal = openTable(MainControl(), emptyList(), null)!!.view
        val control = board.placements.getValue("control")
        assertEquals(List(7) { "X" }, session.table!!.view.rows[1].cells)

        click(cell(0, 2))
        assertEquals(0, (board.placements.getValue("control").component as MainControl).table.getValue(0b0110011).regWrite)
        click(cell(0, 2))
        assertEquals(1, (board.placements.getValue("control").component as MainControl).table.getValue(0b0110011).regWrite)

        fill(0..1, goal)
        screenshot("table-level")
        assertEquals(goal.rows[0].cells, session.table!!.view.rows[0].cells)
        assertEquals(MainControl.LECTURE_TABLE.getValue(0b0000011), (board.placements.getValue("control").component as MainControl).table.getValue(0b0000011))

        val view = ws.ui.transform(16f)
        val ring = view.toPx(control.origin)
        val bitmap = Bitmap.makeFromImage(frame())
        val shape = Shapes.of(control.component)
        val (r, g, b) = rgb(
            bitmap.getColor(
                (ws.ui.boardBounds.left + ring.x - 0.5f * view.cellPx).toInt(),
                (ws.ui.boardBounds.top + ring.y + shape.height / 2f * view.cellPx).toInt(),
            ),
        )
        assertEquals(Triple(0xFF, 0xB4, 0x54), Triple(r, g, b))

        fill(2..3, goal)
        click(runTests)
        assertIs<Verdict.Pass>(session.result?.verdict)
        screenshot("table-level-pass")
        click(ResultsLayout.keepBuilding(window))
        assertTrue(store.load().levels.getValue("test-table-control").completed)
    }

    @Test
    fun `alu control table shows blank operations and passes when filled`() {
        start(tableLevel("aluControl", ALU_BLANK))
        val goal = openTable(AluControl(), emptyList(), null)!!.view
        assertEquals("", session.table!!.view.rows[2].cells[6])
        fill(2..3, goal)
        screenshot("alu-control-table")
        assertEquals(AluControl.LECTURE_TABLE[2], (board.placements.getValue("aluControl").component as AluControl).table[2])
        fill(4..5, goal)
        click(runTests)
        assertIs<Verdict.Pass>(session.result?.verdict)
    }

    private fun type(text: String) {
        val source = javax.swing.JPanel()
        for (ch in text) {
            val typed = java.awt.event.KeyEvent(source, java.awt.event.KeyEvent.KEY_TYPED, 0L, 0, java.awt.event.KeyEvent.VK_UNDEFINED, ch)
            checkNotNull(scene).sendKeyEvent(KeyEvent(Key.Unknown, KeyEventType.Unknown, codePoint = ch.code, nativeEvent = typed))
            frame()
        }
    }

    private fun key(key: Key) {
        checkNotNull(scene).sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
        checkNotNull(scene).sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
        frame()
    }

    @Test
    fun `encode level takes typed answers marks them and completes`() {
        start(encodeLevel())
        assertEquals(listOf("", "", ""), session.answers)
        repeat(4) { key(Key.Tab) }
        type("0x003100B3")
        assertEquals("0x003100B3", session.answers[0])
        key(Key.Enter)
        repeat(2) { key(Key.Tab) }
        type("sub x1, x2, x3")
        key(Key.Enter)
        assertEquals(listOf(true, false, null), session.answerMarks)
        screenshot("encode-level")

        ws.session!!.send(SessionEvent.EditAnswer(1, "add x1, x2, x3"))
        ws.session!!.send(SessionEvent.CheckAnswer(1))
        ws.session!!.send(SessionEvent.EditAnswer(2, "8"))
        ws.session!!.send(SessionEvent.CheckAnswer(2))
        assertTrue(session.encodeSolved)
        screenshot("encode-level-done")
        click(ResultsLayout.nextLevel(window))
        assertEquals(Screen.LevelSelect, app.state.value.screen)
        assertTrue(store.load().levels.getValue("test-encode").completed)
    }
}
