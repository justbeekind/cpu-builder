package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.game.bench.Difference
import edu.uconn.cpubuilder.game.bench.Verdict
import edu.uconn.cpubuilder.game.level.LevelLoader
import edu.uconn.cpubuilder.game.progress.SaveStore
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
import kotlinx.coroutines.runBlocking

class SessionHolderTest {
    private val store = SaveStore(Files.createTempDirectory("cpu-builder-session").resolve("save.json"))
    private val levels = LevelLoader.loadAll()

    private class Open(val board: BoardStateHolder, val run: RunStateHolder, val session: SessionHolder) {
        val state get() = session.state.value
        val circuit get() = board.state.value

        fun connect(from: String, to: String) = board.send(
            BoardEvent.ConnectPorts(
                PortRef(from.substringBefore('.'), from.substringAfter('.')),
                PortRef(to.substringBefore('.'), to.substringAfter('.')),
            ),
        )

        fun solveFetch() {
            board.send(BoardEvent.PlaceComponent("Adder", Cell(30, 2)))
            board.send(BoardEvent.PlaceComponent("Constant", Cell(30, 14)))
            connect("pc.Out", "instructionMemory.Read address")
            connect("pc.Out", "adder1.A")
            connect("constant1.Out", "adder1.B")
            connect("adder1.Sum", "pc.In")
        }
    }

    private fun open(id: String): Open {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val board = BoardStateHolder()
        val run = RunStateHolder(board.state, scope, initialSource = "")
        return Open(board, run, SessionHolder(levels.first { it.id == id }, board, run, store, scope, Dispatchers.Unconfined))
    }

    @Test
    fun `opening the fetch level loads its fixed parts and its palette`() {
        val open = open("1-1-fetch")
        assertEquals(setOf("pc", "instructionMemory"), open.circuit.placements.keys)
        assertTrue(open.circuit.placements.values.all { it.locked })
        assertEquals(mapOf("Adder" to 1, "Constant" to 1), open.circuit.palette)
        assertFalse(open.circuit.canUndo)
        assertTrue(open.state.contractOpen)
        open.session.send(SessionEvent.StartWork)
        assertFalse(open.state.contractOpen)
        open.session.send(SessionEvent.ShowContract)
        assertTrue(open.state.contractOpen)
        assertEquals("add t0, t1, t2\nsub t3, t4, t5\nand s1, s2, s3\nor a0, a1, a2", open.run.state.value.source)
    }

    @Test
    fun `running the untouched fetch board fails on the PC`() {
        val open = open("1-1-fetch")
        open.session.send(SessionEvent.RunTests)
        val verdict = assertIs<Verdict.Fail>(open.state.verdict)
        assertEquals(Difference.Pc(4, null), verdict.difference)
        assertEquals(0, open.state.selectedTest)
        assertEquals(setOf("pc"), open.state.failedBlocks)
        assertEquals(verdict.cycle, open.run.state.value.cycle)
        assertFalse(open.state.completed)
    }

    @Test
    fun `wiring the fetch loop passes and is recorded on disk`() {
        val open = open("1-1-fetch")
        open.solveFetch()
        open.session.send(SessionEvent.RunTests)
        val verdict = assertIs<Verdict.Pass>(open.state.verdict)
        assertTrue(open.state.completed)
        assertEquals(verdict.score, open.state.best)
        assertEquals(4, verdict.score.cycles)
        assertEquals(4, verdict.score.parts)
        val saved = store.load().levels.getValue("1-1-fetch")
        assertTrue(saved.completed)
        assertEquals(verdict.score, saved.best)
        assertNotNull(saved.board)
        assertTrue(open.state.failedBlocks.isEmpty())
    }

    @Test
    fun `an edit clears the verdict`() {
        val open = open("1-1-fetch")
        open.session.send(SessionEvent.RunTests)
        assertNotNull(open.state.verdict)
        open.board.send(BoardEvent.PlaceComponent("Adder", Cell(30, 2)))
        assertNull(open.state.verdict)
        assertTrue(open.state.failedBlocks.isEmpty())

        open.session.send(SessionEvent.RunTests)
        assertNotNull(open.state.verdict)
        open.board.send(BoardEvent.Select(Selection.Block("pc")))
        assertNotNull(open.state.verdict)
    }

    @Test
    fun `reopening the level restores the saved board`() {
        val first = open("1-1-fetch")
        first.solveFetch()
        first.session.send(SessionEvent.Leave)
        runBlocking { first.session.awaitSaved() }

        val again = open("1-1-fetch")
        assertEquals(first.circuit.placements.keys, again.circuit.placements.keys)
        assertEquals(first.circuit.wires, again.circuit.wires)
        assertTrue(again.state.completed.not())
        assertFalse(again.circuit.canUndo)
    }

    @Test
    fun `hints appear one at a time`() {
        val open = open("1-1-fetch")
        repeat(5) { open.session.send(SessionEvent.ShowHint) }
        assertEquals(2, open.state.hintsShown)
    }

    @Test
    fun `selecting a test loads it`() {
        val open = open("3-4-sum-array")
        open.session.send(SessionEvent.SelectTest(1))
        assertEquals(1, open.state.selectedTest)
        assertEquals(0x200, open.run.state.value.machine.registers!![10])
        open.session.send(SessionEvent.SelectTest(9))
        assertEquals(1, open.state.selectedTest)
    }

    private val solution = levels.first { it.id == "3-4-sum-array" }.program!!.solution

    @Test
    fun `a program level starts with the starter text and passes with the solution`() {
        val open = open("3-4-sum-array")
        assertEquals(levels.first { it.id == "3-4-sum-array" }.program!!.starter, open.run.state.value.source)
        open.run.send(RunEvent.LoadProgram(solution))
        open.session.send(SessionEvent.RunTests)
        assertIs<Verdict.Pass>(open.state.verdict)
        assertEquals(solution, store.load().levels.getValue("3-4-sum-array").program)

        val again = open("3-4-sum-array")
        assertEquals(solution, again.run.state.value.source)
    }

    @Test
    fun `a wrong program fails with the register sentence`() {
        val open = open("3-4-sum-array")
        open.run.send(RunEvent.EditProgram("addi a0, x0, 7"))
        open.session.send(SessionEvent.RunTests)
        val verdict = assertNotNull(open.state.verdict)
        assertEquals(
            "Test \"three positive words\": at the end of the program register a0 (x10) should be 0x00000015 but is 0x00000007.",
            describe(verdict, assertNotNull(open.state.level)),
        )
        assertEquals(setOf("registers"), open.state.failedBlocks)
    }

    @Test
    fun `a disallowed instruction is reported`() {
        val open = open("3-4-sum-array")
        open.run.send(RunEvent.EditProgram("addi a0, x0, 1\nslli a0, a0, 2"))
        open.session.send(SessionEvent.RunTests)
        assertEquals(
            "`slli` is not allowed in this level (line 2).",
            describe(assertNotNull(open.state.verdict), assertNotNull(open.state.level)),
        )
    }

    @Test
    fun `the sandbox session saves nothing`() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val board = BoardStateHolder()
        val session = SessionHolder(null, board, RunStateHolder(board.state, scope), store, scope, Dispatchers.Unconfined)
        session.send(SessionEvent.RunTests)
        session.send(SessionEvent.Leave)
        assertNull(session.state.value.level)
        assertFalse(session.state.value.contractOpen)
        assertTrue(store.load().levels.isEmpty())
    }
}
