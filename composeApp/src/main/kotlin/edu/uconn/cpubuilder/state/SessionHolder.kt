package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.board.BoardLayout
import edu.uconn.cpubuilder.board.Placement
import edu.uconn.cpubuilder.core.asm.AssemblyResult
import edu.uconn.cpubuilder.core.asm.assemble
import edu.uconn.cpubuilder.core.circuit.Circuit
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.core.components.DataMemory
import edu.uconn.cpubuilder.core.components.Pc
import edu.uconn.cpubuilder.core.components.RegisterFile
import edu.uconn.cpubuilder.core.cpu.ReferenceCpu
import edu.uconn.cpubuilder.game.bench.Difference
import edu.uconn.cpubuilder.game.bench.Score
import edu.uconn.cpubuilder.game.bench.TestBench
import edu.uconn.cpubuilder.game.bench.Verdict
import edu.uconn.cpubuilder.game.level.Level
import edu.uconn.cpubuilder.game.level.LevelKind
import edu.uconn.cpubuilder.game.level.startState
import edu.uconn.cpubuilder.game.progress.LevelProgress
import edu.uconn.cpubuilder.game.progress.SaveFile
import edu.uconn.cpubuilder.game.progress.SaveStore
import edu.uconn.cpubuilder.game.progress.complete
import edu.uconn.cpubuilder.game.progress.record
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

const val SAVE_DELAY_MS = 500L

const val SAVE_FAILED_NOTICE = "Could not save your progress: the save file could not be written."

/**
 * One play of a level (or the sandbox, when [level] is null): loads the board, saves it a moment after each edit
 * ([delay] waits that long and is replaced in tests), runs the tests, keeps the verdict.
 */
class SessionHolder(
    private val level: Level?,
    private val board: BoardStateHolder,
    private val run: RunStateHolder,
    private val saves: SaveStore,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val delay: suspend (Long) -> Unit = DEFAULT_TICK,
) {
    /** What the player can edit that changes the circuit's behaviour; a verdict is only valid for one key. */
    private data class EditKey(val circuit: Circuit, val source: String?)

    private data class SaveKey(val placements: Map<String, Placement>, val wires: List<Wire>, val table: List<String>?, val source: String?)

    private val saveLock = Mutex()
    private var saveJob: Job? = null
    private var testJob: Job? = null
    private var verdictKey: EditKey? = null
    private var savedKey: SaveKey? = null

    private val tableBlock = level?.table?.block
    private val progress = level?.let { saves.load().levels[it.id] }
    private val editsProgram = level?.kind == LevelKind.PROGRAM

    private val mutableState = MutableStateFlow(
        SessionState(
            level = level,
            contractOpen = level != null,
            selectedTest = 0,
            hintsShown = 0,
            completed = progress?.completed == true,
            best = progress?.best,
            answers = level?.encode.orEmpty().map { "" },
            answerMarks = level?.encode.orEmpty().map { null },
        ),
    )
    val state: StateFlow<SessionState> = mutableState

    init {
        if (level != null) {
            val fresh = level.toBoardLayout()
            val saved = progress?.board?.toBoardLayout(level) ?: fresh
            val table = level.tableFor(saved, progress?.table)
            mutableState.update { it.copy(table = table) }
            val startTable = level.tableFor(fresh, null)
            val start = fresh.withTable(startTable)
            val layout = saved.withTable(table)
            board.send(BoardEvent.Open(layout, level.paletteCounts(), baseline = start, tableSaved = table?.saved(), baselineTableSaved = startTable?.saved()))
            if (level.kind == LevelKind.PROGRAM) {
                run.send(RunEvent.LoadProgram(progress?.program ?: level.program!!.starter))
            }
            loadTest(0)
            savedKey = saveKey()
            scope.launch { board.state.collect { onEdited(); syncTable() } }
            scope.launch { run.state.collect { onEdited() } }
        }
    }

    /** The level's table for the control block in this layout: blanked, or the [saved] rows if they still fit; null if the level has none. */
    private fun Level.tableFor(layout: BoardLayout, saved: List<String>?): ControlTable? {
        val task = table ?: return null
        val block = layout.placements.first { it.id == task.block }
        return checkNotNull(openTable(block.component, task.blank, saved)) { "`${task.block}` is not a control block." }
    }

    /** This layout with the table block holding [table]'s component. */
    private fun BoardLayout.withTable(table: ControlTable?): BoardLayout {
        if (table == null) return this
        return copy(placements = placements.map { if (it.id == tableBlock) it.copy(component = table.component) else it })
    }

    private fun currentTable(): ControlTable? = board.state.value.tableSaved?.let { mutableState.value.table?.withSaved(it) }

    private fun syncTable() {
        val table = currentTable() ?: return
        mutableState.update { it.copy(table = table) }
    }

    private fun editKey() = EditKey(board.state.value.toCircuit(), run.state.value.source.takeIf { editsProgram })

    private fun saveKey() = SaveKey(board.state.value.placements, board.state.value.wires, board.state.value.tableSaved, run.state.value.source.takeIf { editsProgram })

    private fun onEdited() {
        if (mutableState.value.result != null && verdictKey != editKey()) {
            mutableState.update { it.copy(result = null) }
        }
        val key = saveKey()
        if (key == savedKey) return
        savedKey = key
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(SAVE_DELAY_MS)
            write(null)
        }
    }

    private fun loadTest(index: Int) {
        val level = level ?: return
        val test = level.tests.getOrNull(index) ?: return
        run.send(RunEvent.SetStart(test.startState()))
        if (level.kind != LevelKind.PROGRAM) run.send(RunEvent.LoadProgram(test.program))
    }

    fun send(event: SessionEvent) {
        when (event) {
            SessionEvent.StartWork -> mutableState.update { it.copy(contractOpen = false) }
            SessionEvent.ShowContract -> mutableState.update { it.copy(contractOpen = true) }
            is SessionEvent.SelectTest -> {
                val tests = level?.tests ?: return
                if (event.index !in tests.indices) return
                loadTest(event.index)
                mutableState.update { it.copy(selectedTest = event.index) }
            }
            is SessionEvent.CycleCell -> {
                val block = tableBlock ?: return
                val table = currentTable()?.cycle(event.row, event.column) ?: return
                mutableState.update { it.copy(table = table) }
                board.send(BoardEvent.ReplaceComponent(block, table.component, table.saved()))
            }
            is SessionEvent.EditAnswer -> {
                if (event.index !in mutableState.value.answers.indices) return
                mutableState.update {
                    it.copy(answers = it.answers.with(event.index, event.text), answerMarks = it.answerMarks.with(event.index, null))
                }
            }
            is SessionEvent.CheckAnswer -> checkAnswer(event.index)
            SessionEvent.RunTests -> runTests()
            SessionEvent.ShowFailure -> showFailure()
            SessionEvent.ShowHint -> mutableState.update {
                it.copy(hintsShown = minOf(it.hintsShown + 1, level?.hints?.size ?: 0))
            }
            SessionEvent.Leave -> {
                run.send(RunEvent.Run(false))
                if (level != null) flush()
            }
        }
    }

    /** Writes the board now instead of when the delay ends. */
    private fun flush() {
        saveJob?.cancel()
        saveJob = scope.launch { write(null) }
    }

    /** Suspends until every save started so far has been written. */
    suspend fun awaitSaved() = listOfNotNull(testJob, saveJob).joinAll()

    private fun checkAnswer(index: Int) {
        val level = level ?: return
        val task = level.encode.getOrNull(index) ?: return
        val correct = TestBench.check(task, mutableState.value.answers[index])
        mutableState.update { it.copy(answerMarks = it.answerMarks.with(index, correct)) }
        if (mutableState.value.encodeSolved) {
            mutableState.update { it.copy(completed = true) }
            flush()
        }
    }

    private fun runTests() {
        val level = level ?: return
        if (run.state.value.assemblyErrors.isNotEmpty()) return
        mutableState.update { it.copy(result = null) }
        flush()
        val key = editKey()
        val source = run.state.value.source
        testJob?.cancel()
        testJob = scope.launch {
            val verdict = withContext(io) { TestBench.run(level, key.circuit, source) }
            if (editKey() != key) return@launch
            show(verdict, level)
            if (verdict is Verdict.Pass) {
                saveJob?.cancel()
                val progress = write(verdict.score)
                mutableState.update { it.copy(completed = true, best = progress.best) }
            }
        }
    }

    private fun show(verdict: Verdict, level: Level) {
        var failed = emptySet<String>()
        var failure: FailurePoint? = null
        if (verdict is Verdict.Fail) {
            showTest(level, verdict)
            failed = blocksFor(verdict.difference)
            failure = failurePoint(level, verdict)
        }
        verdictKey = editKey()
        val text = describe(verdict, level, boardNames(board.state.value.placements))
        mutableState.update { it.copy(result = VerdictView(verdict, text, failed, failure)) }
    }

    private fun showTest(level: Level, fail: Verdict.Fail) {
        val index = level.tests.indexOfFirst { it.name == fail.test }
        if (index != mutableState.value.selectedTest) loadTest(index)
        run.send(RunEvent.GoTo(fail.cycle))
        mutableState.update { it.copy(selectedTest = index) }
    }

    private fun showFailure() {
        val level = level ?: return
        val fail = mutableState.value.result?.verdict as? Verdict.Fail ?: return
        showTest(level, fail)
    }

    /** The instruction the reference CPU is at in the failing cycle, found the same way the verdict text names it. */
    private fun failurePoint(level: Level, fail: Verdict.Fail): FailurePoint {
        if (fail.atEnd || fail.difference is Difference.MissingPart || level.kind == LevelKind.PROGRAM) return FailurePoint(fail.cycle, null, null)
        val test = level.tests.first { it.name == fail.test }
        val program = (assemble(test.program) as AssemblyResult.Success).program
        val pc = ReferenceCpu.run(program, test.startState(), level.limits.maxCycles).states.getOrNull(fail.cycle)?.pc
        val word = program.words.firstOrNull { it.address == pc }
        return FailurePoint(fail.cycle, word?.line, word?.address)
    }

    private fun blocksFor(difference: Difference): Set<String> {
        val placements = board.state.value.placements.values
        val ids = when (difference) {
            is Difference.Pc -> placements.filter { it.component is Pc }
            is Difference.Register -> placements.filter { it.component is RegisterFile }
            is Difference.MemoryWord -> placements.filter { it.component is DataMemory }
            is Difference.MissingPart -> emptyList()
        }
        return ids.map { it.id }.toSet()
    }

    private suspend fun write(score: Score?): LevelProgress {
        val level = checkNotNull(level)
        return saveLock.withLock {
            withContext(io) {
                var file = saves.load()
                if (score != null) file = file.record(level.id, score)
                if (mutableState.value.completed) file = file.complete(level.id)
                val progress = (file.levels[level.id] ?: LevelProgress()).copy(
                    board = board.state.value.toSavedBoard().takeIf { level.kind != LevelKind.ENCODE },
                    program = if (level.kind == LevelKind.PROGRAM) run.state.value.source else null,
                    table = currentTable()?.saved(),
                )
                val saved = saves.save(SaveFile(file.levels + (level.id to progress)))
                mutableState.update { it.copy(saveNotice = if (saved) null else SAVE_FAILED_NOTICE) }
                progress
            }
        }
    }
}

private fun <T> List<T>.with(index: Int, value: T) = mapIndexed { i, old -> if (i == index) value else old }
