package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.board.Placement
import edu.uconn.cpubuilder.core.circuit.Wire
import edu.uconn.cpubuilder.core.components.DataMemory
import edu.uconn.cpubuilder.core.components.Pc
import edu.uconn.cpubuilder.core.components.RegisterFile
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

/** One play of a level (or the sandbox, when [level] is null): loads and saves the board, runs the tests, keeps the verdict. */
class SessionHolder(
    private val level: Level?,
    private val board: BoardStateHolder,
    private val run: RunStateHolder,
    private val saves: SaveStore,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private data class EditKey(val placements: Map<String, Placement>, val wires: List<Wire>, val source: String)

    private val saveLock = Mutex()
    private val jobs = mutableListOf<Job>()
    private var verdictKey: EditKey? = null
    private var ownChange = false

    private val progress = level?.let { saves.load().levels[it.id] }

    private val mutableState = MutableStateFlow(
        SessionState(
            level = level,
            contractOpen = level != null,
            selectedTest = 0,
            verdict = null,
            failedBlocks = emptySet(),
            hintsShown = 0,
            completed = progress?.completed == true,
            best = progress?.best,
        ),
    )
    val state: StateFlow<SessionState> = mutableState

    init {
        if (level != null) {
            val layout = progress?.board?.toBoardLayout(level) ?: level.toBoardLayout()
            board.send(BoardEvent.Open(layout, level.paletteCounts()))
            if (level.kind == LevelKind.PROGRAM) {
                run.send(RunEvent.LoadProgram(progress?.program ?: level.program!!.starter))
            }
            loadTest(0)
            scope.launch { board.state.collect { clearIfEdited() } }
            scope.launch { run.state.collect { clearIfEdited() } }
        }
    }

    private fun editKey() = EditKey(board.state.value.placements, board.state.value.wires, run.state.value.source)

    private fun clearIfEdited() {
        if (ownChange || mutableState.value.verdict == null || verdictKey == editKey()) return
        mutableState.update { it.copy(verdict = null, failedBlocks = emptySet()) }
    }

    private fun loadTest(index: Int) {
        val level = level ?: return
        val test = level.tests.getOrNull(index) ?: return
        ownChange = true
        run.send(RunEvent.SetStart(test.startState()))
        if (level.kind != LevelKind.PROGRAM) run.send(RunEvent.LoadProgram(test.program))
        ownChange = false
        if (mutableState.value.verdict != null) verdictKey = editKey()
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
            SessionEvent.RunTests -> runTests()
            SessionEvent.ShowHint -> mutableState.update {
                it.copy(hintsShown = minOf(it.hintsShown + 1, level?.hints?.size ?: 0))
            }
            SessionEvent.Leave -> {
                run.send(RunEvent.Run(false))
                if (level != null) jobs += scope.launch { write(null) }
            }
        }
    }

    /** Suspends until every save started so far has been written. */
    suspend fun awaitSaved() = jobs.toList().joinAll()

    private fun runTests() {
        val level = level ?: return
        mutableState.update { it.copy(verdict = null, failedBlocks = emptySet()) }
        val key = editKey()
        val circuit = board.state.value.toCircuit()
        val source = run.state.value.source
        jobs += scope.launch {
            val verdict = withContext(io) { TestBench.run(level, circuit, source) }
            if (editKey() != key) return@launch
            show(verdict, level)
            if (verdict is Verdict.Pass) {
                val progress = write(verdict.score)
                mutableState.update { it.copy(completed = true, best = progress.best) }
            } else {
                write(null)
            }
        }
    }

    private fun show(verdict: Verdict, level: Level) {
        var failed = emptySet<String>()
        if (verdict is Verdict.Fail) {
            val index = level.tests.indexOfFirst { it.name == verdict.test }
            loadTest(index)
            run.send(RunEvent.GoTo(verdict.cycle))
            mutableState.update { it.copy(selectedTest = index) }
            failed = blocksFor(verdict.difference)
        }
        verdictKey = editKey()
        mutableState.update { it.copy(verdict = verdict, failedBlocks = failed) }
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
                val progress = (file.levels[level.id] ?: LevelProgress()).copy(
                    board = board.state.value.toSavedBoard(),
                    program = if (level.kind == LevelKind.PROGRAM) run.state.value.source else null,
                )
                saves.save(SaveFile(file.levels + (level.id to progress)))
                progress
            }
        }
    }
}
