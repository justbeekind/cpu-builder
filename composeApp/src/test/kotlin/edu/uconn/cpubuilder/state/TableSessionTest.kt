package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.ALU_BLANK
import edu.uconn.cpubuilder.MAIN_BLANK
import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.core.components.AluControl
import edu.uconn.cpubuilder.core.components.MainControl
import edu.uconn.cpubuilder.game.bench.Difference
import edu.uconn.cpubuilder.game.bench.Verdict
import edu.uconn.cpubuilder.game.level.Level
import edu.uconn.cpubuilder.game.level.LevelLoader
import edu.uconn.cpubuilder.game.progress.SaveStore
import edu.uconn.cpubuilder.tableLevel
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors

class TableSessionTest {
    private val store = SaveStore(Files.createTempDirectory("cpu-builder-table").resolve("save.json"))

    private class Open(val board: BoardStateHolder, val session: SessionHolder, val block: String) {
        val state get() = session.state.value
        val table get() = assertNotNull(state.table)
        val component get() = board.state.value.placements.getValue(block).component

        /** Clicks a cell until it shows [text]. */
        fun set(row: Int, column: Int, text: String) {
            repeat(8) { if (table.view.rows[row].cells[column] != text) session.send(SessionEvent.CycleCell(row, column)) }
            assertEquals(text, table.view.rows[row].cells[column])
        }

        fun fillLikeTheLecture(goal: TableView) {
            for ((r, row) in goal.rows.withIndex()) for (c in row.cells.indices) {
                if (c >= goal.inputColumns) set(r, c, row.cells[c])
            }
        }
    }

    private fun open(level: Level, io: CoroutineDispatcher = Dispatchers.Unconfined): Open {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val board = BoardStateHolder()
        val run = RunStateHolder(board.state, scope, initialSource = "")
        val session = SessionHolder(level, board, run, store, scope, io) { awaitCancellation() }
        return Open(board, session, level.table!!.block)
    }

    private val mainGoal = openTable(MainControl(), emptyList(), null)!!.view
    private val aluGoal = openTable(AluControl(), emptyList(), null)!!.view

    @Test
    fun `opening blanks the table on the board with no undo history`() {
        val open = open(tableLevel("control", MAIN_BLANK))
        assertEquals(4, open.table.view.rows.size)
        assertTrue(open.table.view.rows.all { it.editable })
        assertEquals(List(7) { "" }, open.table.view.rows[1].cells)
        assertEquals(open.table.component, open.component)
        assertTrue(open.board.state.value.placements.getValue("control").locked)
        assertFalse(open.board.state.value.canUndo)
    }

    @Test
    fun `the untouched blank table fails the tests`() {
        val open = open(tableLevel("control", MAIN_BLANK))
        open.session.send(SessionEvent.RunTests)
        assertIs<Verdict.Fail>(open.state.result?.verdict)
        assertFalse(open.state.completed)
    }

    @Test
    fun `a cell click replaces the control block and clears the verdict`() {
        val open = open(tableLevel("control", MAIN_BLANK))
        open.session.send(SessionEvent.RunTests)
        assertNotNull(open.state.result?.verdict)
        open.session.send(SessionEvent.CycleCell(0, 2))
        assertNull(open.state.result?.verdict)
        assertEquals("0", open.table.view.rows[0].cells[2])
        assertEquals(0, (open.component as MainControl).table.getValue(0b0110011).regWrite)
        assertTrue(open.board.state.value.canUndo)
        open.session.send(SessionEvent.CycleCell(0, 99))
        open.board.send(BoardEvent.Undo)
        assertEquals("", open.table.view.rows[0].cells[2])
    }

    @Test
    fun `undo and redo bring back a don't care cell that was clicked to blank`() {
        val open = open(tableLevel("control", MAIN_BLANK))
        open.set(0, 2, "X")
        open.session.send(SessionEvent.CycleCell(0, 2))
        assertEquals("", open.table.view.rows[0].cells[2])
        open.board.send(BoardEvent.Undo)
        assertEquals("X", open.table.view.rows[0].cells[2])
        open.board.send(BoardEvent.Redo)
        assertEquals("", open.table.view.rows[0].cells[2])
        open.board.send(BoardEvent.Undo)
        open.board.send(BoardEvent.Undo)
        assertEquals("1", open.table.view.rows[0].cells[2])
    }

    @Test
    fun `reset level blanks a table that held don't care cells`() {
        val open = open(tableLevel("control", MAIN_BLANK))
        open.set(0, 2, "X")
        assertFalse(open.board.state.value.atBaseline)
        open.board.send(BoardEvent.ResetLevel)
        assertEquals("", open.table.view.rows[0].cells[2])
        open.board.send(BoardEvent.Undo)
        assertEquals("X", open.table.view.rows[0].cells[2])
    }

    @Test
    fun `cycling a cell past the last value shows don't care and one more click blanks it again`() {
        val open = open(tableLevel("control", MAIN_BLANK))
        repeat(3) { open.session.send(SessionEvent.CycleCell(0, 2)) }
        assertEquals("X", open.table.view.rows[0].cells[2])
        open.session.send(SessionEvent.CycleCell(0, 2))
        assertEquals("", open.table.view.rows[0].cells[2])
    }

    @Test
    fun `filling the four rows like the lecture passes`() {
        val open = open(tableLevel("control", MAIN_BLANK))
        open.fillLikeTheLecture(mainGoal)
        open.session.send(SessionEvent.RunTests)
        val verdict = assertIs<Verdict.Pass>(open.state.result?.verdict)
        assertEquals(8, verdict.score.cycles)
        assertTrue(open.state.completed)
        assertTrue(store.load().levels.getValue("test-table-control").completed)
    }

    @Test
    fun `a wrong RegWrite on the lw row fails at the first lw with the register sentence`() {
        val open = open(tableLevel("control", MAIN_BLANK))
        open.fillLikeTheLecture(mainGoal)
        open.set(1, 2, "0")
        open.session.send(SessionEvent.RunTests)
        val verdict = assertIs<Verdict.Fail>(open.state.result?.verdict)
        assertEquals(4, verdict.cycle)
        assertEquals(Difference.Register(20, 0x1234, 0), verdict.difference)
        assertEquals(
            "Test \"seven lecture instructions\": after instruction 5 (lw s4, 0(s5)) register s4 (x20) should be 0x00001234 but is 0x00000000.",
            describe(verdict, assertNotNull(open.state.level)),
        )
    }

    @Test
    fun `reopening restores the saved table`() {
        val first = open(tableLevel("control", MAIN_BLANK))
        first.set(0, 2, "1")
        first.set(1, 6, "00")
        first.session.send(SessionEvent.RunTests)
        runBlocking { first.session.awaitSaved() }
        val saved = assertNotNull(store.load().levels.getValue("test-table-control").table)
        assertEquals(first.table.saved(), saved)

        val again = open(tableLevel("control", MAIN_BLANK))
        assertEquals(first.table.view, again.table.view)
        assertEquals(first.component, again.component)
        assertFalse(again.board.state.value.canUndo)
    }

    @Test
    fun `leaving also saves the table and a stale save is ignored`() {
        val first = open(tableLevel("control", MAIN_BLANK))
        first.set(3, 5, "1")
        first.session.send(SessionEvent.Leave)
        runBlocking { first.session.awaitSaved() }
        assertEquals("1", open(tableLevel("control", MAIN_BLANK)).table.view.rows[3].cells[5])
        val other = open(tableLevel("control", listOf("0000011")))
        assertEquals(1, other.table.view.rows.count { it.editable })
        assertEquals(List(7) { "" }, other.table.view.rows[1].cells)
    }

    @Test
    fun `an alu control level blanks and passes when filled`() {
        val open = open(tableLevel("aluControl", ALU_BLANK))
        assertEquals(listOf(false, false, true, true, true, true), open.table.view.rows.map { it.editable })
        assertEquals(null, (open.component as AluControl).table[2].operation)
        open.session.send(SessionEvent.RunTests)
        assertIs<Verdict.Fail>(open.state.result?.verdict)

        open.fillLikeTheLecture(aluGoal)
        assertEquals(AluControl.LECTURE_TABLE, (open.component as AluControl).table)
        open.session.send(SessionEvent.RunTests)
        assertIs<Verdict.Pass>(open.state.result?.verdict)
    }

    @Test
    fun `an alu control block can be unlocked and moved and the level still saves loads and passes`() {
        val level = LevelLoader.loadAll().first { it.id == "2-1-alu-control" }
        val first = open(level)
        first.board.send(BoardEvent.ToggleLock("aluControl"))
        first.board.send(BoardEvent.MoveComponent("aluControl", Cell(300, 300)))
        assertEquals(Cell(300, 300), first.board.state.value.placements.getValue("aluControl").origin)
        first.fillLikeTheLecture(aluGoal)
        first.session.send(SessionEvent.RunTests)
        runBlocking { first.session.awaitSaved() }

        val again = open(level)
        val block = again.board.state.value.placements.getValue("aluControl")
        assertEquals(Cell(300, 300), block.origin)
        assertTrue(block.locked)
        assertFalse(block.lockOpen)
        assertEquals(first.table.view, again.table.view)
        again.session.send(SessionEvent.RunTests)
        assertIs<Verdict.Pass>(again.state.result?.verdict)
    }

    @Test
    fun `a wrong alu operation fails and the table is restored on reopening`() {
        val open = open(tableLevel("aluControl", ALU_BLANK))
        open.fillLikeTheLecture(aluGoal)
        open.set(5, 6, "0000")
        open.session.send(SessionEvent.RunTests)
        assertIs<Verdict.Fail>(open.state.result?.verdict)
        runBlocking { open.session.awaitSaved() }
        assertEquals("0000", open(tableLevel("aluControl", ALU_BLANK)).table.view.rows[5].cells[6])
    }

    @Test
    fun `selecting another test while the bench runs still publishes and records the verdict`() {
        val level = tableLevel("control", MAIN_BLANK).let { it.copy(tests = it.tests + it.tests.first().copy(name = "again")) }
        val executor = Executors.newSingleThreadExecutor()
        val latch = CountDownLatch(1)
        executor.execute { latch.await() }
        try {
            val open = open(level, executor.asCoroutineDispatcher())
            open.fillLikeTheLecture(mainGoal)
            open.session.send(SessionEvent.RunTests)
            open.session.send(SessionEvent.SelectTest(1))
            assertNull(open.state.result?.verdict)
            latch.countDown()
            runBlocking { open.session.awaitSaved() }
            assertIs<Verdict.Pass>(open.state.result?.verdict)
            assertEquals(1, open.state.selectedTest)
            assertTrue(store.load().levels.getValue(level.id).completed)
        } finally {
            latch.countDown()
            executor.shutdown()
        }
    }
}
