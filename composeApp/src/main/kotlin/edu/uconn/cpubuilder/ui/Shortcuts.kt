package edu.uconn.cpubuilder.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import edu.uconn.cpubuilder.game.bench.Verdict
import edu.uconn.cpubuilder.game.level.LevelKind
import edu.uconn.cpubuilder.state.BoardEvent
import edu.uconn.cpubuilder.state.RunEvent
import edu.uconn.cpubuilder.state.Selection
import edu.uconn.cpubuilder.state.SessionEvent
import edu.uconn.cpubuilder.state.SessionState
import edu.uconn.cpubuilder.state.encodeSolved
import edu.uconn.cpubuilder.ui.board.removeBlock
import edu.uconn.cpubuilder.ui.scale.UiScaleState

/** The level is solved, so its results card is due. */
val SessionState.solved: Boolean
    get() = if (level?.kind == LevelKind.ENCODE) encodeSolved else result?.verdict is Verdict.Pass

/** One key combination the handlers act on, so a test can press what the help sheet lists. */
data class KeyPress(val key: Key, val ctrl: Boolean = false, val shift: Boolean = false)

/** A line of the help sheet's Keys section. [presses] are the combinations that do it; none for a key the window handles by itself. [levelSelectOnly] keys work on the level select screen and not on a workbench. */
data class ShortcutDoc(val keys: String, val does: String, val presses: List<KeyPress>, val levelSelectOnly: Boolean = false)

val SHORTCUT_DOCS = listOf(
    ShortcutDoc("Esc", "Cancel a drag, close a menu or card, leave the program editor, clear the selection.", listOf(KeyPress(Key.Escape))),
    ShortcutDoc("Delete or Backspace", "Remove the selected part or wire.", listOf(KeyPress(Key.Delete), KeyPress(Key.Backspace))),
    ShortcutDoc("L", "Unlock or lock the selected level part.", listOf(KeyPress(Key.L))),
    ShortcutDoc("Space", "Run or pause.", listOf(KeyPress(Key.Spacebar))),
    ShortcutDoc("Right arrow or F10", "Step.", listOf(KeyPress(Key.DirectionRight), KeyPress(Key.F10))),
    ShortcutDoc("Left arrow or Shift+F10", "Step back.", listOf(KeyPress(Key.DirectionLeft), KeyPress(Key.F10, shift = true))),
    ShortcutDoc("Ctrl+R", "Restart at cycle 0.", listOf(KeyPress(Key.R, ctrl = true))),
    ShortcutDoc("Ctrl+Enter", "Run the level's tests, also from the program editor.", listOf(KeyPress(Key.Enter, ctrl = true))),
    ShortcutDoc("Ctrl+Z", "Undo.", listOf(KeyPress(Key.Z, ctrl = true))),
    ShortcutDoc("Ctrl+Y or Ctrl+Shift+Z", "Redo.", listOf(KeyPress(Key.Y, ctrl = true), KeyPress(Key.Z, ctrl = true, shift = true))),
    ShortcutDoc("Ctrl+0", "Fit the circuit to the board.", listOf(KeyPress(Key.Zero, ctrl = true))),
    ShortcutDoc("Ctrl+1", "Show the board at 100%.", listOf(KeyPress(Key.One, ctrl = true))),
    ShortcutDoc("Ctrl+= and Ctrl+-", "Make the interface larger or smaller.", listOf(KeyPress(Key.Equals, ctrl = true), KeyPress(Key.Plus, ctrl = true), KeyPress(Key.Minus, ctrl = true))),
    ShortcutDoc("Enter", "Close the contract card. On the results card, go to the next level.", listOf(KeyPress(Key.Enter))),
    ShortcutDoc("F1", "Open or close this help.", listOf(KeyPress(Key.F1))),
    ShortcutDoc("Ctrl+Shift+U", "Open every level, or lock them again (level select).", listOf(KeyPress(Key.U, ctrl = true, shift = true)), levelSelectOnly = true),
    ShortcutDoc("Tab", "Move to the next control. In the program editor it indents; press Esc to leave the editor.", emptyList()),
)

private val Workspace.resultsShowing get() = session?.state?.value?.let { it.solved && !ui.resultsDismissed } == true

private val Workspace.contractShowing get() = session?.state?.value?.contractOpen == true

private fun Workspace.toggleHelp() {
    ui.helpOpen = !ui.helpOpen
}

private fun Workspace.keepBuilding() {
    ui.resultsDismissed = true
}

private fun Workspace.startWork() {
    session?.send(SessionEvent.StartWork)
}

/** Esc does the first of these that applies and stops; false when none does. */
private fun Workspace.escape(): Boolean {
    val state = board.state.value
    when {
        ui.gesture != Gesture.Idle || ui.partDrag != null -> ui.cancel()
        ui.loadMenuOpen -> ui.loadMenuOpen = false
        ui.helpOpen -> ui.helpOpen = false
        resultsShowing -> keepBuilding()
        contractShowing -> startWork()
        ui.textFocused -> ui.clearFocus()
        ui.message != null || state.notice != null || run.state.value.programReset != null -> {
            ui.message = null
            board.send(BoardEvent.DismissNotice)
            run.send(RunEvent.DismissProgramReset)
        }
        state.selection != null -> board.send(BoardEvent.Select(null))
        else -> return false
    }
    return true
}

private fun Workspace.enter(): Boolean {
    when {
        ui.helpOpen -> ui.helpOpen = false
        resultsShowing -> next?.invoke() ?: keepBuilding()
        contractShowing -> startWork()
        else -> return false
    }
    return true
}

private fun Workspace.deleteSelection(): Boolean {
    when (val selected = board.state.value.selection) {
        is Selection.Block -> removeBlock(board, ui, selected.id)
        is Selection.Connection -> board.send(BoardEvent.RemoveWire(selected.wire))
        null -> return false
    }
    return true
}

private fun Workspace.toggleLock(): Boolean {
    val selected = (board.state.value.selection as? Selection.Block)?.id ?: return false
    if (board.state.value.placements[selected]?.locked != true) return false
    board.send(BoardEvent.ToggleLock(selected))
    return true
}

private fun Workspace.runKey(event: KeyEvent): Boolean {
    val run = run.state.value
    val canStep = run.canStep
    val shift = event.isShiftPressed
    val action = when {
        event.key == Key.Spacebar && canStep || event.key == Key.Spacebar && run.running -> RunEvent.Run(!run.running)
        event.key == Key.DirectionRight && canStep || event.key == Key.F10 && !shift && canStep -> RunEvent.Step
        event.key == Key.DirectionLeft && run.canStepBack || event.key == Key.F10 && shift && run.canStepBack -> RunEvent.StepBack
        else -> return false
    }
    this.run.send(action)
    return true
}

/** Sends the window's key events to the workbench on screen; true when the event was used. */
fun handleShortcut(event: KeyEvent, workspace: Workspace): Boolean = workspace.shortcut(event).also { if (it) workspace.origin.keyboard = true }

/** F1, Esc and Enter for the help sheet, and Ctrl+Shift+U ([toggleUnlockAll]), on the level select screen; false while a workbench is on screen, which handles them itself. */
fun handleLevelSelectShortcut(event: KeyEvent, current: CurrentWorkspace, toggleUnlockAll: () -> Unit): Boolean {
    if (current.value != null || event.type != KeyEventType.KeyDown) return false
    when {
        event.key == Key.U && event.isCtrlPressed && event.isShiftPressed && !event.isAltPressed -> toggleUnlockAll()
        event.key == Key.F1 -> current.levelSelectHelp = !current.levelSelectHelp
        current.levelSelectHelp && (event.key == Key.Escape || event.key == Key.Enter) -> current.levelSelectHelp = false
        else -> return false
    }
    current.origin.keyboard = true
    return true
}

/** Keys that must reach the workbench before a focused text field sees them: Ctrl+Enter runs the level's tests. */
fun handlePreviewShortcut(event: KeyEvent, workspace: Workspace): Boolean {
    val command = event.isCtrlPressed || event.isMetaPressed
    return (event.type == KeyEventType.KeyDown && command && event.key == Key.Enter && workspace.runTests()).also { if (it) workspace.origin.keyboard = true }
}

/** Ctrl+= (also Ctrl++) and Ctrl+- change the UI scale on every screen, even while a text field has focus; true when the event was used. */
fun handleScaleShortcut(event: KeyEvent, scale: UiScaleState): Boolean {
    if (event.type != KeyEventType.KeyDown || !(event.isCtrlPressed || event.isMetaPressed) || event.isAltPressed) return false
    when (event.key) {
        Key.Equals, Key.Plus, Key.NumPadAdd -> scale.up()
        Key.Minus, Key.NumPadSubtract -> scale.down()
        else -> return false
    }
    return true
}

private fun Workspace.shortcut(event: KeyEvent): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val command = event.isCtrlPressed || event.isMetaPressed
    val plain = !command && !event.isAltPressed
    val key = event.key
    return when {
        key == Key.Escape -> escape()
        key == Key.F1 && plain -> toggleHelp().let { true }
        ui.textFocused -> false
        key == Key.Enter && plain -> enter()
        command && key == Key.Z && !event.isShiftPressed -> ui.undo(board).let { true }
        command && (key == Key.Y || key == Key.Z && event.isShiftPressed) -> ui.redo(board).let { true }
        command && key == Key.Zero -> ui.fitView().let { true }
        command && key == Key.One -> ui.actualSize().let { true }
        ui.helpOpen || resultsShowing || contractShowing -> false
        (key == Key.Delete || key == Key.Backspace) && plain -> deleteSelection()
        key == Key.L && plain && toggleLock() -> true
        command && key == Key.R -> run.send(RunEvent.Reset).let { true }
        plain -> runKey(event)
        else -> false
    }
}

private fun Workspace.runTests(): Boolean {
    val session = session ?: return false
    if (session.state.value.level?.kind == LevelKind.ENCODE || resultsShowing || contractShowing) return false
    session.send(SessionEvent.RunTests)
    return true
}
