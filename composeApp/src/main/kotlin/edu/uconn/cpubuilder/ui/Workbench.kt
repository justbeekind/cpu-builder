package edu.uconn.cpubuilder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import edu.uconn.cpubuilder.board.Placement
import edu.uconn.cpubuilder.board.Shapes
import edu.uconn.cpubuilder.core.components.Catalog
import edu.uconn.cpubuilder.core.components.DataMemory
import edu.uconn.cpubuilder.core.machine.PipelineStatus
import edu.uconn.cpubuilder.game.bench.Score
import edu.uconn.cpubuilder.game.bench.Verdict
import edu.uconn.cpubuilder.game.level.Level
import edu.uconn.cpubuilder.game.level.LevelKind
import edu.uconn.cpubuilder.state.BoardEvent
import edu.uconn.cpubuilder.state.BoardState
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.RUN_SPEEDS
import edu.uconn.cpubuilder.state.RunEvent
import edu.uconn.cpubuilder.state.RunState
import edu.uconn.cpubuilder.state.RunStateHolder
import edu.uconn.cpubuilder.state.Selection
import edu.uconn.cpubuilder.state.SessionEvent
import edu.uconn.cpubuilder.state.SessionHolder
import edu.uconn.cpubuilder.state.SessionState
import edu.uconn.cpubuilder.state.WiringProblem
import edu.uconn.cpubuilder.state.describe
import edu.uconn.cpubuilder.state.boardNames
import edu.uconn.cpubuilder.state.encodeSolved
import edu.uconn.cpubuilder.state.wiringProblems
import edu.uconn.cpubuilder.state.remaining
import edu.uconn.cpubuilder.ui.board.Board
import edu.uconn.cpubuilder.ui.board.PartsList
import edu.uconn.cpubuilder.ui.board.ViewTransform
import edu.uconn.cpubuilder.ui.board.actualSizeView
import edu.uconn.cpubuilder.ui.board.fitPlacements
import edu.uconn.cpubuilder.ui.board.shouldRefit
import edu.uconn.cpubuilder.ui.board.tagReserve
import edu.uconn.cpubuilder.ui.board.formatValue
import edu.uconn.cpubuilder.ui.board.placementOrigin
import edu.uconn.cpubuilder.ui.board.portValue
import edu.uconn.cpubuilder.ui.dock.Dock
import edu.uconn.cpubuilder.ui.frame.LocalWindowChrome
import edu.uconn.cpubuilder.ui.levels.ContractCard
import edu.uconn.cpubuilder.ui.levels.ContractPanel
import edu.uconn.cpubuilder.ui.levels.ContractPanelLayout
import edu.uconn.cpubuilder.ui.levels.EncodePanel
import edu.uconn.cpubuilder.ui.levels.Results
import edu.uconn.cpubuilder.ui.theme.BarIcon
import edu.uconn.cpubuilder.ui.theme.ControlButton
import edu.uconn.cpubuilder.ui.theme.ControlStyle
import edu.uconn.cpubuilder.ui.theme.Corner
import edu.uconn.cpubuilder.ui.theme.Motion
import edu.uconn.cpubuilder.ui.theme.Presence
import edu.uconn.cpubuilder.ui.theme.PresenceOf
import edu.uconn.cpubuilder.ui.theme.presenceMotion
import edu.uconn.cpubuilder.ui.theme.Palette
import edu.uconn.cpubuilder.ui.theme.SectionLabel
import edu.uconn.cpubuilder.ui.theme.SegmentedGroup
import edu.uconn.cpubuilder.ui.theme.Type
import edu.uconn.cpubuilder.ui.theme.interactive
import edu.uconn.cpubuilder.ui.theme.rememberInteractionState
import edu.uconn.cpubuilder.ui.theme.tooltip

const val PROGRAM_RESET_NOTICE = "Program reset"

object WorkbenchLayout {
    val topBarHeight = 44.dp
    val statusStripHeight = 24.dp
    val partsWidth = 188.dp

    const val PIPELINE_TAB = "Pipeline"
    const val LEVELS = "Levels"
    const val CYCLE = "Cycle"
    const val RUN = "Run"
    const val RESTART = "Restart"
    const val SPEED = "Speed"
    const val LOAD_LABEL = "Load datapath"
    const val LOAD = "Load…"
    const val CLEAR_BOARD = "Clear board"
    const val RESET_LEVEL = "Reset level"

    const val LOAD_MENU_WIDTH = 260
    const val LOAD_MENU_EDGE = 12
    const val LOAD_MENU_PADDING = 4
    const val LOAD_ROW_HEIGHT = 32

    /** Centre of the sandbox Load menu's row [index], from the window's top left (x from the right edge). */
    fun loadMenuRowCenterFromRight() = LOAD_MENU_EDGE + LOAD_MENU_WIDTH / 2f

    fun loadMenuRowCenterY(index: Int) = topBarHeight.value + LOAD_MENU_PADDING + index * LOAD_ROW_HEIGHT + LOAD_ROW_HEIGHT / 2f

    /** Centre x of the toolbar item labelled [label] in a window [windowWidth] dp wide; [levelMode] picks the level or sandbox set. */
    fun buttonCenterX(label: String, levelMode: Boolean, windowWidth: Float): Float {
        val control = ToolbarControl.entries.first { it.label == label }
        return checkNotNull(ToolbarLayout.centerX(control, levelMode, windowWidth)) { "$label is not on the toolbar at $windowWidth dp" }
    }

    /** The dock's default height; it is capped at [DOCK_DEFAULT_SHARE] of the content height, [DOCK_SHORT_SHARE] on a short window. */
    val dockHeight = 210.dp
    val dockTabHeight = 30.dp
    const val DOCK_DEFAULT_SHARE = 0.34f

    /** On a content area shorter than this the dock's default share is [DOCK_SHORT_SHARE]. */
    val SHORT_WINDOW = 640.dp
    const val DOCK_SHORT_SHARE = 0.26f
    const val DOCK_MAX_SHARE = 0.6f

    fun dockDefault(content: Dp): Dp = minOf(dockHeight, content * if (content < SHORT_WINDOW) DOCK_SHORT_SHARE else DOCK_DEFAULT_SHARE)

    fun dockMax(content: Dp): Dp = maxOf(dockTabHeight, content * DOCK_MAX_SHARE)

    /** The dock's height in a window whose content is [content] tall: the tab row when [collapsed], else [requested] (default when null) kept between the tab row and 60%. */
    fun dockHeightFor(content: Dp, requested: Dp?, collapsed: Boolean): Dp =
        if (collapsed) dockTabHeight else (requested ?: dockDefault(content)).coerceIn(dockTabHeight, dockMax(content))
    const val DOCK_SIDE_PADDING = 12

    /** Tab title to width in dp: 7 dp a character at 11.5 sp plus 14 dp padding each side. */
    val dockTabs = listOf("Control table", "Program", "Registers", "Pipeline", "Memory").associateWith { it.length * 7 + 28 }
    val dockDefaultTabs = listOf("Program", "Registers", "Pipeline")

    /** Centre x of a dock tab, in dp, when the row shows [tabs] in order. */
    fun dockTabCenterX(title: String, tabs: List<String> = dockDefaultTabs): Float =
        DOCK_SIDE_PADDING + tabs.takeWhile { it != title }.sumOf { dockTabs.getValue(it) } + dockTabs.getValue(title) / 2f
}

/** What the workbench needs on top of the boards when it shows a level. */
class LevelMode(val session: SessionHolder, val onLeave: () -> Unit, val onNext: () -> Unit)

@Composable
fun Workbench(
    holder: BoardStateHolder,
    run: RunStateHolder,
    ui: WorkbenchUi,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    level: LevelMode? = null,
) {
    val state by holder.state.collectAsState()
    val runState by run.state.collectAsState()
    val session = level?.session?.state?.collectAsState()?.value
    val unit = 16f * LocalDensity.current.density

    fun drop(part: String, windowPos: Offset) {
        val origin = placementOrigin(part, windowPos, ui.boardBounds, ui.transform(unit)) ?: return
        holder.send(BoardEvent.PlaceComponent(part, origin))
    }

    LaunchedEffect(state) { ui.reconcile(state) }

    val reserve = tagReserve(LocalDensity.current)

    fun fitTo(placements: Collection<Placement>) {
        val size = ui.boardBounds.size
        ui.fit(fitPlacements(placements, size, unit, reserve) ?: ViewTransform(unit = unit), size)
    }

    SideEffect {
        ui.fitView = { fitTo(holder.state.value.placements.values) }
        ui.actualSize = {
            val size = ui.boardBounds.size
            ui.fit(actualSizeView(holder.state.value.placements.values, size, unit), size)
        }
    }
    LaunchedEffect(unit) { ui.unitChanged(unit) }

    val boardReady = !ui.boardBounds.isEmpty
    LaunchedEffect(boardReady) {
        if (boardReady && level != null) fitPlacements(state.placements.values, ui.boardBounds.size, unit, reserve)?.let { ui.fit(it, ui.boardBounds.size) }
    }
    val currentUnit by rememberUpdatedState(unit)
    LaunchedEffect(ui) {
        snapshotFlow { ui.boardBounds.size }.collect { size ->
            if (shouldRefit(ui.fittedSize, size, ui.viewTouched, currentUnit / 2)) ui.fitView()
        }
    }

    val levelDef = session?.level
    val parts = levelDef?.palette?.map { entry -> Catalog.parts.first { it.name == entry.part } } ?: Catalog.parts
    val focus = LocalFocusManager.current
    SideEffect { ui.clearFocus = focus::clearFocus }
    val pipeline = runState.pipeline
    val runNotice = if (pipeline is PipelineStatus.Incomplete) describe(pipeline) else runState.notice
    val raised = setOfNotNull(runNotice, session?.saveNotice)
    LaunchedEffect(raised) { ui.noticesRaised(raised) }
    val encode = levelDef?.kind == LevelKind.ENCODE
    CompositionLocalProvider(LocalTextFocus provides ui::textFocusChanged, LocalTextPress provides ui::textFieldPressed) {
        BoxWithConstraints(modifier.fillMaxSize().clearsFocusUnlessTextField(ui)) {
            val contentHeight = maxHeight
            val panelWidth = ContractPanelLayout.widthFor(maxWidth.value)
            Column(Modifier.fillMaxSize().background(Palette.bgPanel)) {
                TopBar(state, holder, runState, run, ui, levelDef?.title, encode, onBack = { if (level != null) level.onLeave() else onBack() })
                if (encode) {
                    EncodePanel(levelDef, session, level.session::send, Modifier.weight(1f).fillMaxWidth())
                } else Row(Modifier.weight(1f).fillMaxWidth()) {
                    if (parts.isNotEmpty()) {
                        PartsList(parts, ui, ::drop, Modifier.width(WorkbenchLayout.partsWidth).fillMaxHeight().clearsFocusOnPress(), remaining = state::remaining)
                    }
                    BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                        val boardHeight = maxHeight
                        val problems = remember(runState.wiringErrors, state.placements, state.wires) {
                            wiringProblems(runState.wiringErrors, state.wires, boardNames(state.placements))
                        }
                        val banner = problems.firstOrNull()
                        LaunchedEffect(state.wires.isNotEmpty()) { if (state.wires.isNotEmpty()) ui.wired = true }
                        Board(
                            holder, state, runState, ui, unit,
                            Modifier.fillMaxSize().clearsFocusOnPress().onGloballyPositioned { ui.boardBounds = it.boundsInWindow() },
                            failed = session?.result?.failedBlocks.orEmpty() + problems.flatMap { it.blocks },
                            highlighted = setOfNotNull(levelDef?.table?.block),
                            invalidWires = problems.flatMapTo(mutableSetOf()) { it.wires },
                        )
                        val wired = ui.wired || state.wires.isNotEmpty()
                        Presence(!wired && ui.gesture == Gesture.Idle && ui.partDrag == null, enter = false, fadeOut = wired) {
                            EmptyBoardHint(parts.isNotEmpty(), Modifier.align(if (state.placements.isEmpty()) Alignment.Center else Alignment.BottomCenter))
                        }
                        PresenceOf(banner?.let { Banner(it, problems.size - 1) }) { shown ->
                            WiringBanner(
                                shown.problem, shown.more,
                                { shown.problem.blocks.firstOrNull()?.let { holder.send(BoardEvent.Select(Selection.Block(it))) } },
                                Modifier.align(Alignment.TopStart),
                            )
                        }
                        Column(
                            Modifier.align(Alignment.TopCenter).padding(top = if (banner != null) 52.dp else 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val message = ui.message
                            val notice = if (message != null) {
                                NoticeSpec(message, { ui.message = null })
                            } else {
                                state.notice?.let { NoticeSpec(it, { holder.send(BoardEvent.DismissNotice) }, { ui.undo(holder) }) }
                                    ?: runState.programReset?.let {
                                        NoticeSpec(PROGRAM_RESET_NOTICE, { run.send(RunEvent.DismissProgramReset) }, { run.send(RunEvent.UndoProgramReset) })
                                    }
                            }
                            PresenceOf(notice) { NoticeChip(it.text, it.onDismiss, Modifier, it.onUndo) }
                        }
                        val selected = (state.selection as? Selection.Block)?.let { state.placements[it.id] }
                        if (selected != null) {
                            val density = LocalDensity.current
                            val margin = InspectorLayout.margin
                            val shape = Shapes.of(selected.component)
                            val view = ui.transform(unit)
                            val block = Rect(
                                view.toPx(selected.origin.x.toFloat(), selected.origin.y.toFloat()),
                                view.toPx((selected.origin.x + shape.width).toFloat(), (selected.origin.y + shape.height).toFloat()),
                            )
                            val cardHeight = boardHeight * InspectorLayout.MAX_HEIGHT_SHARE
                            val card = with(density) {
                                Size(minOf(InspectorLayout.maxWidth, maxWidth - margin * 2).toPx(), cardHeight.toPx())
                            }
                            val corner = inspectorCorner(block, ui.boardBounds.size, card, with(density) { margin.toPx() })
                            BlockInspector(state, runState, selected, cardHeight, { holder.send(BoardEvent.ToggleLock(selected.id)) }, Modifier.align(corner.alignment).padding(margin))
                        }
                    }
                    if (levelDef != null) {
                        ContractPanel(
                            levelDef, session, level.session::send, width = panelWidth,
                            instructions = runState.program?.words?.size ?: 0, parts = state.placements.size,
                            canRunTests = runState.assemblyErrors.isEmpty(),
                            offerNext = session.solved && ui.resultsDismissed, onNext = level.onNext,
                            compact = contentHeight < WorkbenchLayout.SHORT_WINDOW,
                        )
                    }
                }
                if (!encode) {
                    val testProgram = if (levelDef != null && (levelDef.kind == LevelKind.WIRE || levelDef.kind == LevelKind.TABLE)) {
                        "Test program: ${levelDef.tests.getOrNull(session.selectedTest)?.name}"
                    } else {
                        null
                    }
                    Dock(
                        runState, run::send, editable = testProgram == null, programLabel = testProgram,
                        starter = levelDef?.takeIf { it.kind == LevelKind.PROGRAM }?.program?.starter,
                        failure = session?.result?.failure,
                        table = session?.table?.view, onCycleCell = { row, column -> level?.session?.send(SessionEvent.CycleCell(row, column)) },
                        ui = ui, contentHeight = contentHeight,
                        hasMemory = state.placements.values.any { it.component is DataMemory },
                    )
                }
                val inPipelineTab = ui.openDockTab == WorkbenchLayout.PIPELINE_TAB && pipeline is PipelineStatus.Incomplete
                val stripNotices = listOfNotNull(runNotice).filter { ui.noticeVisible(it) && !inPipelineTab }.map { StripNotice(it) { ui.dismissNotice(it) } }
                StatusStrip(state, runState, ui, showMachine = !encode, notices = stripNotices, showBoard = !encode, showCounts = levelDef == null)
            }
            PresenceOf(session?.saveNotice?.takeIf(ui::noticeVisible)) {
                val strip = WorkbenchLayout.statusStripHeight
                val bottom = if (encode) strip + 12.dp else ui.dockHeightIn(contentHeight) + strip + 12.dp
                NoticeChip(it, { ui.dismissNotice(it) }, Modifier.align(Alignment.BottomCenter).padding(bottom = bottom))
            }
            if (levelDef != null) LevelOverlays(levelDef, session, level, ui)
            Presence(ui.helpOpen) { HelpSheet { ui.helpOpen = false } }
            Presence(levelDef == null && ui.loadMenuOpen, enterMs = Motion.MENU_ENTER, exitMs = Motion.MENU_EXIT) {
                LoadMenu(
                    onPick = { layout ->
                        ui.loadMenuOpen = false
                        holder.send(BoardEvent.Load(layout))
                        fitTo(layout.placements)
                    },
                    onClose = { ui.loadMenuOpen = false },
                )
            }
        }
    }
}

@Composable
fun Modifier.clearsFocusOnPress(): Modifier {
    val focus = LocalFocusManager.current
    return pointerInput(focus) {
        awaitPointerEventScope {
            while (true) {
                if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) focus.clearFocus()
            }
        }
    }
}

/** Takes keyboard focus off a text field when the pointer is pressed anywhere but on a text field, so the shortcuts are not left disabled. */
@Composable
private fun Modifier.clearsFocusUnlessTextField(ui: WorkbenchUi): Modifier {
    val focus = LocalFocusManager.current
    return pointerInput(focus, ui) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Final)
                if (event.type == PointerEventType.Press && ui.pressOutsideTextField()) focus.clearFocus()
            }
        }
    }
}

private class Banner(val problem: WiringProblem, val more: Int)

private class NoticeSpec(val text: String, val onDismiss: () -> Unit, val onUndo: (() -> Unit)? = null)

private class ResultsView(val score: Score?, val best: Score?)

@Composable
private fun LevelOverlays(level: Level, session: SessionState, mode: LevelMode, ui: WorkbenchUi) {
    val verdict = session.result?.verdict
    val solved = session.solved
    LaunchedEffect(verdict, session.encodeSolved) { ui.resultsDismissed = false }
    val focus = LocalFocusManager.current
    LaunchedEffect(solved) { if (solved) focus.clearFocus() }
    PresenceOf(if (solved && !ui.resultsDismissed) ResultsView((verdict as? Verdict.Pass)?.score, session.best) else null) {
        Results(level, it.score, it.best, onNext = mode.onNext, onStay = { ui.resultsDismissed = true })
    }
    Presence(session.contractOpen) {
        ContractCard(level, onStart = { mode.session.send(SessionEvent.StartWork) }, onBack = mode.onLeave)
    }
}

@Composable
private fun TopBar(
    state: BoardState,
    holder: BoardStateHolder,
    runState: RunState,
    run: RunStateHolder,
    ui: WorkbenchUi,
    levelTitle: String?,
    encode: Boolean,
    onBack: () -> Unit,
) {
    val inLevel = levelTitle != null
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(WorkbenchLayout.topBarHeight).clearsFocusOnPress()
            .drawBehind { drawRect(Palette.line, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) },
    ) {
        val form = ToolbarLayout.form(maxWidth.value, inLevel)
        fun width(control: ToolbarControl) = ToolbarLayout.width(control, form).dp
        Row(
            Modifier.fillMaxSize().padding(horizontal = ToolbarLayout.EDGE.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ToolbarLayout.GAP.dp),
        ) {
            ControlButton(WorkbenchLayout.LEVELS, true, onBack, icon = BarIcon.Levels, width = width(ToolbarControl.Levels))
            if (encode) {
                Spacer(Modifier.weight(1f))
                HelpButton(ui, width(ToolbarControl.Help))
                return@Row
            }
            SegmentedGroup {
                segment("Undo", state.canUndo, { ui.undo(holder) }, BarIcon.Undo, width = width(ToolbarControl.Undo), iconOnly = form.iconOnly, shortcut = "Ctrl+Z")
                segment("Redo", state.canRedo, { ui.redo(holder) }, BarIcon.Redo, width = width(ToolbarControl.Redo), iconOnly = form.iconOnly, shortcut = "Ctrl+Y")
            }
            val canStep = runState.canStep
            SegmentedGroup {
                segment(
                    "Step back", runState.canStepBack, { run.send(RunEvent.StepBack) }, BarIcon.StepBack,
                    width = width(ToolbarControl.StepBack), iconOnly = form.iconOnly, shortcut = "Left arrow",
                )
                segment("Step", canStep, { run.send(RunEvent.Step) }, BarIcon.Step, width = width(ToolbarControl.Step))
                segment(
                    if (runState.running) "Pause" else "Run", canStep || runState.running,
                    { run.send(RunEvent.Run(!runState.running)) },
                    if (runState.running) BarIcon.Pause else BarIcon.Run,
                    primary = !inLevel, iconTint = if (inLevel) Palette.data else null, width = width(ToolbarControl.Run),
                )
            }
            ControlButton(WorkbenchLayout.RESTART, true, { run.send(RunEvent.Reset) }, icon = BarIcon.Reset, width = width(ToolbarControl.Restart), iconOnly = form.shortReadouts, shortcut = "Ctrl+R")
            CycleReadout(runState, form.shortReadouts, Modifier.padding(start = 8.dp).width(width(ToolbarControl.Cycle)))
            ControlButton(
                if (form.shortReadouts) "${runState.speed}×" else "Speed ${runState.speed}×", true,
                { run.send(RunEvent.SetSpeed(RUN_SPEEDS[(RUN_SPEEDS.indexOf(runState.speed) + 1) % RUN_SPEEDS.size])) },
                width = width(ToolbarControl.Speed), description = "Speed ${runState.speed}×, change", tooltip = "Change speed",
            )
            if (LocalWindowChrome.current == null) {
                Text(
                    levelTitle.orEmpty(), Modifier.weight(1f).padding(start = 8.dp), Palette.text,
                    style = Type.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (inLevel) {
                ControlButton(
                    WorkbenchLayout.RESET_LEVEL, !state.atBaseline, { holder.send(BoardEvent.ResetLevel) },
                    style = ControlStyle.Dashed, width = width(ToolbarControl.ResetLevel),
                )
            } else {
                if (form.loadLabel) {
                    SectionLabel(
                        WorkbenchLayout.LOAD_LABEL,
                        Modifier.width(width(ToolbarControl.LoadLabel)).wrapContentWidth(Alignment.End),
                    )
                }
                ControlButton(
                    WorkbenchLayout.LOAD, true, { ui.loadMenuOpen = !ui.loadMenuOpen }, width = width(ToolbarControl.Load),
                )
                ControlButton(
                    WorkbenchLayout.CLEAR_BOARD, state.placements.isNotEmpty() || state.wires.isNotEmpty(), { holder.send(BoardEvent.Clear) },
                    style = ControlStyle.Dashed, width = width(ToolbarControl.ClearBoard),
                )
            }
            HelpButton(ui, width(ToolbarControl.Help))
        }
    }
}

@Composable
private fun HelpButton(ui: WorkbenchUi, width: Dp) {
    ControlButton("?", true, { ui.helpOpen = !ui.helpOpen }, width = width, description = "Help (F1)", tooltip = "Help", shortcut = "F1")
}

/** What to do on an empty board. It takes no pointer events, so the board underneath still gets them. */
@Composable
private fun EmptyBoardHint(hasParts: Boolean, modifier: Modifier) {
    val place = if (hasParts) "Drag a part from the list onto the board. " else ""
    Text(
        place + "Drag from an output dot to an input to wire it. Right-click removes a part or wire.",
        modifier.presenceMotion().widthIn(max = 420.dp).padding(24.dp), Palette.textDim, style = Type.body, textAlign = TextAlign.Center,
    )
}

@Composable
private fun CycleReadout(run: RunState, short: Boolean, modifier: Modifier = Modifier) {
    val tag = runTag(run)
    Row(
        modifier.height(28.dp)
            .background(Palette.bgReadout, Corner.Well.shape)
            .border(1.dp, Palette.line, Corner.Well.shape)
            .padding(horizontal = 10.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!short) SectionLabel("Cycle", Modifier.alignByBaseline())
        Text(
            run.cycle.toString(), Modifier.width(ToolbarLayout.CYCLE_DIGITS_WIDTH.dp).alignByBaseline().semantics { if (short) contentDescription = "Cycle ${run.cycle}" },
            Palette.control, style = Type.value, textAlign = TextAlign.End, maxLines = 1,
        )
        SectionLabel(tag.label, Modifier.width(ToolbarLayout.TAG_WIDTH.dp).alignByBaseline(), if (tag == RunTag.Running) Palette.dataText else Palette.textDim)
    }
}

@Composable
private fun NoticeChip(notice: String, onDismiss: () -> Unit, modifier: Modifier = Modifier, onUndo: (() -> Unit)? = null) {
    Row(
        modifier
            .presenceMotion(riseDp = Motion.NOTICE_RISE_DP)
            .background(Palette.bgPanel, Corner.Tag.shape)
            .border(1.dp, Palette.lineFrame, Corner.Tag.shape)
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(notice, color = Palette.text, style = Type.caption)
        if (onUndo != null) {
            val undo = rememberInteractionState()
            Box(
                Modifier.heightIn(min = 24.dp).interactive(undo, onUndo, Corner.Well.radius)
                    .background(undo.fill(Color.Transparent), Corner.Well.shape).padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Undo", color = Palette.dataText, style = Type.controlStrong)
            }
        }
        val dismiss = rememberInteractionState()
        Box(
            Modifier.size(24.dp).tooltip("Dismiss notice", "Esc", dismiss.focused).interactive(dismiss, onDismiss, Corner.Well.radius, description = "Dismiss notice")
                .background(dismiss.fill(Color.Transparent), Corner.Well.shape),
            contentAlignment = Alignment.Center,
        ) {
            Text("×", color = Palette.textDim, style = Type.value.copy(fontWeight = FontWeight.Normal))
        }
    }
}

/** The toolbar's Step and Run buttons are enabled. */
val RunState.canStep get() = program != null && assemblyErrors.isEmpty() && wiringErrors.isEmpty() && !halted
