package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.game.bench.Difference
import edu.uconn.cpubuilder.game.bench.Verdict
import edu.uconn.cpubuilder.game.level.LevelLoader
import edu.uconn.cpubuilder.game.progress.LevelProgress
import edu.uconn.cpubuilder.game.progress.SaveFile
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
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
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

    private fun open(id: String, saves: SaveStore = store, delay: suspend (Long) -> Unit = { awaitCancellation() }): Open {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val board = BoardStateHolder()
        val run = RunStateHolder(board.state, scope, initialSource = "")
        return Open(board, run, SessionHolder(levels.first { it.id == id }, board, run, saves, scope, Dispatchers.Unconfined, delay))
    }

    /** A save delay that lasts until [release] is called; counts the waits that started and the ones that ended. */
    private class Gate {
        private val ticks = Channel<Unit>(Channel.UNLIMITED)
        var started = 0
        var finished = 0
        val delay: suspend (Long) -> Unit = { started++; ticks.receive(); finished++ }

        fun release() {
            ticks.trySend(Unit)
        }
    }

    private fun savedWires(id: String = "1-1-fetch") = store.load().levels[id]?.board?.wires?.size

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
        val verdict = assertIs<Verdict.Fail>(open.state.result?.verdict)
        assertEquals(Difference.Pc(4, null), verdict.difference)
        assertEquals(0, open.state.selectedTest)
        assertEquals(setOf("pc"), open.state.result?.failedBlocks)
        assertEquals(verdict.cycle, open.run.state.value.cycle)
        assertFalse(open.state.completed)
    }

    @Test
    fun `wiring the fetch loop passes and is recorded on disk`() {
        val open = open("1-1-fetch")
        open.solveFetch()
        open.session.send(SessionEvent.RunTests)
        val verdict = assertIs<Verdict.Pass>(open.state.result?.verdict)
        assertTrue(open.state.completed)
        assertEquals(verdict.score, open.state.best)
        assertEquals(4, verdict.score.cycles)
        assertEquals(4, verdict.score.parts)
        val saved = store.load().levels.getValue("1-1-fetch")
        assertTrue(saved.completed)
        assertEquals(verdict.score, saved.best)
        assertNotNull(saved.board)
        assertEquals(emptySet(), open.state.result?.failedBlocks)
    }

    @Test
    fun `an edit clears the verdict`() {
        val open = open("1-1-fetch")
        open.session.send(SessionEvent.RunTests)
        assertNotNull(open.state.result?.verdict)
        open.board.send(BoardEvent.PlaceComponent("Adder", Cell(30, 2)))
        assertNull(open.state.result)

        open.session.send(SessionEvent.RunTests)
        assertNotNull(open.state.result?.verdict)
        open.board.send(BoardEvent.Select(Selection.Block("pc")))
        assertNotNull(open.state.result?.verdict)
    }

    @Test
    fun `the verdict sentence is worked out once and kept with the verdict`() {
        val open = open("1-1-fetch")
        assertNull(open.state.result?.text)
        open.session.send(SessionEvent.RunTests)
        assertEquals(describe(assertNotNull(open.state.result?.verdict), assertNotNull(open.state.level)), open.state.result?.text)
        open.board.send(BoardEvent.PlaceComponent("Adder", Cell(30, 2)))
        assertNull(open.state.result?.text)
    }

    @Test
    fun `moving a block keeps the verdict and rewiring clears it`() {
        val open = open("1-1-fetch")
        open.board.send(BoardEvent.PlaceComponent("Adder", Cell(30, 2)))
        open.session.send(SessionEvent.RunTests)
        assertNotNull(open.state.result?.verdict)
        open.board.send(BoardEvent.MoveComponent("adder1", Cell(30, 8)))
        assertNotNull(open.state.result?.verdict)
        open.connect("pc.Out", "adder1.A")
        assertNull(open.state.result?.verdict)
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
        assertIs<Verdict.Pass>(open.state.result?.verdict)
        assertEquals(solution, store.load().levels.getValue("3-4-sum-array").program)

        val again = open("3-4-sum-array")
        assertEquals(solution, again.run.state.value.source)
    }

    @Test
    fun `a wrong program fails with the register sentence`() {
        val open = open("3-4-sum-array")
        open.run.send(RunEvent.EditProgram("addi a0, x0, 7"))
        open.session.send(SessionEvent.RunTests)
        val verdict = assertNotNull(open.state.result?.verdict)
        assertEquals(
            "Test \"three positive words\": at the end of the program register a0 (x10) should be 0x00000015 but is 0x00000007.",
            describe(verdict, assertNotNull(open.state.level)),
        )
        assertEquals(setOf("registers"), open.state.result?.failedBlocks)
    }

    @Test
    fun `a disallowed instruction is reported`() {
        val open = open("3-4-sum-array")
        open.run.send(RunEvent.EditProgram("addi a0, x0, 1\nslli a0, a0, 2"))
        open.session.send(SessionEvent.RunTests)
        assertEquals(
            "`slli` is not allowed in this level (line 2).",
            describe(assertNotNull(open.state.result?.verdict), assertNotNull(open.state.level)),
        )
    }

    @Test
    fun `an edit is saved once the delay has passed, without running or leaving`() {
        val gate = Gate()
        val open = open("1-1-fetch", delay = gate.delay)
        assertNull(savedWires())
        open.solveFetch()
        assertNull(savedWires())
        gate.release()
        assertEquals(4, savedWires())
        assertEquals(open.circuit.wires.size, savedWires())
    }

    @Test
    fun `many edits within the delay write once`() {
        val gate = Gate()
        val open = open("1-1-fetch", delay = gate.delay)
        open.solveFetch()
        assertTrue(gate.started >= 6)
        gate.release()
        assertEquals(1, gate.finished)
        assertEquals(4, savedWires())
    }

    @Test
    fun `moving a block saves the new place`() {
        val gate = Gate()
        val open = open("1-1-fetch", delay = gate.delay)
        open.board.send(BoardEvent.PlaceComponent("Adder", Cell(30, 2)))
        open.board.send(BoardEvent.MoveComponent("adder1", Cell(30, 8)))
        gate.release()
        val saved = store.load().levels.getValue("1-1-fetch").board!!.parts.first { it.id == "adder1" }
        assertEquals(8, saved.y)
    }

    @Test
    fun `leaving writes immediately`() {
        val gate = Gate()
        val open = open("1-1-fetch", delay = gate.delay)
        open.solveFetch()
        assertNull(savedWires())
        open.session.send(SessionEvent.Leave)
        runBlocking { open.session.awaitSaved() }
        assertEquals(4, savedWires())
        assertEquals(0, gate.finished)
    }

    @Test
    fun `typing in a program level is saved too`() {
        val gate = Gate()
        val open = open("3-4-sum-array", delay = gate.delay)
        open.run.send(RunEvent.EditProgram("addi a0, x0, 7"))
        gate.release()
        assertEquals("addi a0, x0, 7", store.load().levels.getValue("3-4-sum-array").program)
    }

    @Test
    fun `a store that cannot write sets the notice once and does not crash`() {
        val blocker = Files.createTempFile("cpu-builder-blocker", "")
        val failing = SaveStore(blocker.resolve("save.json"))
        val gate = Gate()
        val open = open("1-1-fetch", failing, gate.delay)
        assertNull(open.state.saveNotice)
        open.solveFetch()
        gate.release()
        assertEquals(SAVE_FAILED_NOTICE, open.state.saveNotice)
        open.board.send(BoardEvent.PlaceComponent("Mux", Cell(40, 2)))
        open.session.send(SessionEvent.Leave)
        runBlocking { open.session.awaitSaved() }
        assertEquals(SAVE_FAILED_NOTICE, open.state.saveNotice)
    }

    @Test
    fun `a level saved with its wires removed still opens, and reset level brings them back`() {
        val sum = levels.first { it.id == "3-4-sum-array" }
        val bare = BoardState(placements = sum.toBoardLayout().placements.associateBy { it.id })
        store.save(SaveFile(mapOf(sum.id to LevelProgress(board = bare.toSavedBoard(), program = "addi a0, x0, 1"))))
        val open = open(sum.id)
        assertEquals(18, open.circuit.placements.size)
        assertTrue(open.circuit.wires.isEmpty())
        assertFalse(open.circuit.atBaseline)
        open.board.send(BoardEvent.ResetLevel)
        assertEquals(42, open.circuit.wires.size)
        assertTrue(open.circuit.atBaseline)
        assertEquals("addi a0, x0, 1", open.run.state.value.source)
    }

    @Test
    fun `the sandbox session saves nothing`() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val board = BoardStateHolder()
        val session = SessionHolder(null, board, RunStateHolder(board.state, scope), store, scope, Dispatchers.Unconfined)
        session.send(SessionEvent.RunTests)
        board.send(BoardEvent.PlaceComponent("Adder", Cell(30, 2)))
        session.send(SessionEvent.Leave)
        runBlocking { session.awaitSaved() }
        assertNull(session.state.value.level)
        assertFalse(session.state.value.contractOpen)
        assertTrue(store.load().levels.isEmpty())
    }

    @Test
    fun `a program level that was only opened and stepped writes nothing`() {
        val gate = Gate()
        val open = open("3-4-sum-array", delay = gate.delay)
        open.session.send(SessionEvent.StartWork)
        open.run.send(RunEvent.Step)
        assertEquals(0, gate.started)
        assertTrue(store.load().levels.isEmpty())
    }

    @Test
    fun `the save notice comes back when a later write fails again`() {
        val directory = Files.createTempDirectory("cpu-builder-flaky")
        val blocker = directory.resolve("saves")
        val flaky = SaveStore(blocker.resolve("save.json"))
        val open = open("1-1-fetch", flaky)
        fun leave() {
            open.session.send(SessionEvent.Leave)
            runBlocking { open.session.awaitSaved() }
        }
        Files.createFile(blocker)
        leave()
        assertEquals(SAVE_FAILED_NOTICE, open.state.saveNotice)
        Files.delete(blocker)
        leave()
        assertNull(open.state.saveNotice)
        Files.walk(blocker).sorted(Comparator.reverseOrder()).forEach(Files::delete)
        Files.createFile(blocker)
        leave()
        assertEquals(SAVE_FAILED_NOTICE, open.state.saveNotice)
    }
}
