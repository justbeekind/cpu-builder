package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.game.bench.Score
import edu.uconn.cpubuilder.game.bench.Verdict
import edu.uconn.cpubuilder.game.level.Level

/** A verdict with what the UI shows for it, worked out once when it arrives. */
data class VerdictView(
    val verdict: Verdict,
    /** [verdict] in plain language. */
    val text: String,
    /** Placement ids to ring in red for the current failure. */
    val failedBlocks: Set<String>,
    /** For a failed test: the instruction the failure belongs to, as a source line and a program address; null when it has none. */
    val failure: FailurePoint? = null,
)

/** Where a failed test points in the program, and the cycle that shows it. */
data class FailurePoint(val cycle: Int, val line: Int?, val address: Int?)

data class SessionState(
    /** Null in the sandbox. */
    val level: Level?,
    /** The contract card is showing. */
    val contractOpen: Boolean,
    /** Index into `level.tests`. */
    val selectedTest: Int,
    /** Result of the last run of the tests; null before the first run or after an edit. */
    val result: VerdictView? = null,
    val hintsShown: Int,
    val completed: Boolean,
    val best: Score?,
    /** The control table being filled in, in a TABLE level. */
    val table: ControlTable? = null,
    /** What the player typed for each task of an ENCODE level. */
    val answers: List<String> = emptyList(),
    /** Per task: true correct, false wrong, null not checked since the last edit. */
    val answerMarks: List<Boolean?> = emptyList(),
    /** Shown while the last write of the save file failed; cleared by the next one that succeeds. */
    val saveNotice: String? = null,
)

/** Every task of an ENCODE level is answered correctly. */
val SessionState.encodeSolved get() = answerMarks.isNotEmpty() && answerMarks.all { it == true }

sealed interface SessionEvent {
    data object StartWork : SessionEvent
    data object ShowContract : SessionEvent
    data class SelectTest(val index: Int) : SessionEvent
    data object RunTests : SessionEvent
    data object ShowHint : SessionEvent

    /** Opens the failing test at the cycle where the last verdict found the wrong value. */
    data object ShowFailure : SessionEvent

    /** Advances one cell of the control table. */
    data class CycleCell(val row: Int, val column: Int) : SessionEvent
    data class EditAnswer(val index: Int, val text: String) : SessionEvent
    data class CheckAnswer(val index: Int) : SessionEvent

    /** Save right away and stop running. */
    data object Leave : SessionEvent
}

/** Per test: true passed, false failed, null not reached. Tests run in order and stop at the first failure. */
fun testMarks(level: Level, verdict: Verdict?): List<Boolean?> {
    val failed = when (verdict) {
        is Verdict.Fail -> verdict.test
        is Verdict.DidNotFinish -> verdict.test
        is Verdict.TooSlow -> verdict.test
        else -> null
    }
    return when {
        verdict is Verdict.Pass -> level.tests.map { true }
        failed != null -> {
            val at = level.tests.indexOfFirst { it.name == failed }
            level.tests.indices.map { if (it < at) true else if (it == at) false else null }
        }
        else -> level.tests.map { null }
    }
}
