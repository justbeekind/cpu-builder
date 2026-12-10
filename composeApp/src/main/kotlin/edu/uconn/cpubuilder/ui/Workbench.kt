package edu.uconn.cpubuilder.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.uconn.cpubuilder.board.Placement
import edu.uconn.cpubuilder.board.Shapes
import edu.uconn.cpubuilder.core.circuit.Port
import edu.uconn.cpubuilder.core.components.Catalog
import edu.uconn.cpubuilder.core.machine.PipelineStatus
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
import edu.uconn.cpubuilder.state.describe
import edu.uconn.cpubuilder.state.encodeSolved
import edu.uconn.cpubuilder.state.remaining
import edu.uconn.cpubuilder.ui.board.Board
import edu.uconn.cpubuilder.ui.board.PartsList
import edu.uconn.cpubuilder.ui.board.ViewTransform
import edu.uconn.cpubuilder.ui.board.fitPlacements
import edu.uconn.cpubuilder.ui.board.formatValue
import edu.uconn.cpubuilder.ui.board.placementOrigin
import edu.uconn.cpubuilder.ui.board.portValue
import edu.uconn.cpubuilder.ui.dock.Dock
import edu.uconn.cpubuilder.ui.levels.ContractCard
import edu.uconn.cpubuilder.ui.levels.ContractPanel
import edu.uconn.cpubuilder.ui.levels.EncodePanel
import edu.uconn.cpubuilder.ui.levels.Results
import edu.uconn.cpubuilder.ui.theme.BoardFont
import edu.uconn.cpubuilder.ui.theme.Palette

object WorkbenchLayout {
    val topBarHeight = 48.dp
    val partsWidth = 190.dp

    private data class BarItem(val label: String, val width: Int)

    private const val EDGE = 12
    private const val GAP = 8
    const val TITLE = "CPU Builder"
    const val LEVEL_TITLE = "Level"
    const val LEVELS = "Levels"
    const val CYCLE = "Cycle"
    const val RUN = "Run"
    const val SPEED = "Speed"
    const val LOAD = "Load…"
    const val CLEAR_BOARD = "Clear board"
    const val RESET_LEVEL = "Reset level"

    const val LOAD_MENU_WIDTH = 260
    const val LOAD_MENU_EDGE = 12
    const val LOAD_MENU_PADDING = 4
    const val LOAD_ROW_HEIGHT = 32

    /** Centre of the sandbox Load menu's row [index], from the window's top left (x from the right edge). */
    fun loadMenuRowCenterFromRight() = LOAD_MENU_EDGE + LOAD_MENU_WIDTH / 2f

    fun loadMenuRowCenterY(index: Int) = 48f + LOAD_MENU_PADDING + index * LOAD_ROW_HEIGHT + LOAD_ROW_HEIGHT / 2f

    private val sandboxLeft = listOf(BarItem(LEVELS, 72), BarItem(TITLE, 116), BarItem("Undo", 64), BarItem("Redo", 64))
    private val levelLeft = listOf(BarItem(LEVELS, 72), BarItem(LEVEL_TITLE, 220), BarItem("Undo", 64), BarItem("Redo", 64))
    private val controls = listOf(
        BarItem("Step back", 88),
        BarItem("Step", 60),
        BarItem(RUN, 64),
        BarItem(SPEED, 52),
        BarItem("Reset", 60),
        BarItem(CYCLE, 120),
    )
    private val sandboxRight = controls + listOf(BarItem(LOAD, 80), BarItem(CLEAR_BOARD, 104))
    private val levelRight = controls + BarItem(RESET_LEVEL, 104)

    private fun left(levelMode: Boolean) = if (levelMode) levelLeft else sandboxLeft

    private fun right(levelMode: Boolean) = if (levelMode) levelRight else sandboxRight

    fun itemWidth(label: String): Dp = (sandboxLeft + levelLeft + sandboxRight + levelRight).first { it.label == label }.width.dp

    fun leftButtonCenterX(label: String, levelMode: Boolean = false): Float {
        val items = left(levelMode)
        val index = items.indexOfFirst { it.label == label }
        val before = items.take(index).sumOf { it.width + GAP }
        return EDGE + before + items[index].width / 2f
    }

    /** Distance from the window's right edge to the centre of a right-hand top bar item. */
    fun rightButtonCenterFromRight(label: String, levelMode: Boolean = false): Float {
        val items = right(levelMode)
        val index = items.indexOfFirst { it.label == label }
        val after = items.drop(index + 1).sumOf { it.width + GAP }
        return EDGE + after + items[index].width / 2f
    }

    val dockHeight = 230.dp
    val dockTabHeight = 32.dp
    val dockTabWidth = 110.dp
    val dockTableTabWidth = 140.dp
    const val DOCK_PROGRAM_TAB_CENTER_X = 12 + 55
    const val DOCK_REGISTERS_TAB_CENTER_X = 12 + 110 + 8 + 55
    const val DOCK_PIPELINE_TAB_CENTER_X = 12 + 2 * (110 + 8) + 55
}

/** A block with more ports than this lists inputs and outputs side by side, and its card keeps away from the block. */
private const val WIDE_CARD_PORTS = 12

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

    val boardReady = !ui.boardBounds.isEmpty
    LaunchedEffect(boardReady) {
        if (boardReady && level != null) fitPlacements(state.placements.values, ui.boardBounds.size, unit)?.let(ui::apply)
    }

    val levelDef = session?.level
    val parts = levelDef?.palette?.map { entry -> Catalog.parts.first { it.name == entry.part } } ?: Catalog.parts
    CompositionLocalProvider(LocalTextFocus provides ui::textFocusChanged) {
        Box(modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().background(Palette.panelBackground)) {
                TopBar(state, holder, runState, run, ui, levelDef?.title, levelDef?.kind == LevelKind.ENCODE, onBack = { if (level != null) level.onLeave() else onBack() })
                if (levelDef?.kind == LevelKind.ENCODE) {
                    EncodePanel(levelDef, session, level.session::send, Modifier.weight(1f).fillMaxWidth())
                } else Row(Modifier.weight(1f).fillMaxWidth()) {
                    PartsList(parts, ui, ::drop, Modifier.width(WorkbenchLayout.partsWidth).fillMaxHeight().clearsFocusOnPress(), remaining = state::remaining)
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        Board(
                            holder, state, runState, ui, unit,
                            Modifier.fillMaxSize().clearsFocusOnPress().onGloballyPositioned { ui.boardBounds = it.boundsInWindow() },
                            failed = session?.result?.failedBlocks.orEmpty(),
                            highlighted = setOfNotNull(levelDef?.table?.block),
                        )
                        val banner = runState.wiringErrors.firstOrNull()
                        if (banner != null) WiringBanner(banner, Modifier.align(Alignment.TopStart))
                        Column(
                            Modifier.align(Alignment.TopCenter).padding(top = if (banner != null) 52.dp else 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val message = ui.message
                            if (message != null) {
                                NoticeChip(message, null, Modifier)
                            } else {
                                state.notice?.let { NoticeChip(it, holder, Modifier, ui) }
                            }
                            val pipeline = runState.pipeline
                            val runNotice = if (pipeline is PipelineStatus.Incomplete) describe(pipeline) else runState.notice
                            runNotice?.let { NoticeChip(it, null, Modifier) }
                        }
                        val selected = (state.selection as? Selection.Block)?.let { state.placements[it.id] }
                        val wide = selected != null && selected.component.inputs.size + selected.component.outputs.size > WIDE_CARD_PORTS
                        val blockInLeftHalf = selected != null &&
                            ui.transform(unit).toPx(selected.origin.x + Shapes.of(selected.component).width / 2f, 0f).x < ui.boardBounds.width / 2
                        InfoCard(
                            state, runState, selected,
                            Modifier.align(if (wide && blockInLeftHalf) Alignment.BottomEnd else Alignment.BottomStart).padding(12.dp),
                        )
                    }
                    if (levelDef != null) ContractPanel(levelDef, session, level.session::send)
                }
                if (levelDef?.kind != LevelKind.ENCODE) {
                    val testProgram = if (levelDef != null && (levelDef.kind == LevelKind.WIRE || levelDef.kind == LevelKind.TABLE)) {
                        "Test program: ${levelDef.tests.getOrNull(session.selectedTest)?.name}"
                    } else {
                        null
                    }
                    Dock(
                        runState, run::send, editable = testProgram == null, programLabel = testProgram,
                        starter = levelDef?.takeIf { it.kind == LevelKind.PROGRAM }?.program?.starter,
                        table = session?.table?.view, onCycleCell = { row, column -> level?.session?.send(SessionEvent.CycleCell(row, column)) },
                    )
                }
            }
            session?.saveNotice?.let {
                val bottom = if (levelDef?.kind == LevelKind.ENCODE) 12.dp else WorkbenchLayout.dockHeight + 12.dp
                NoticeChip(it, null, Modifier.align(Alignment.BottomCenter).padding(bottom = bottom))
            }
            if (levelDef != null) LevelOverlays(levelDef, session, level)
            if (levelDef == null && ui.loadMenuOpen) {
                LoadMenu(
                    onPick = { layout ->
                        ui.loadMenuOpen = false
                        holder.send(BoardEvent.Load(layout))
                        ui.apply(fitPlacements(layout.placements, ui.boardBounds.size, unit) ?: ViewTransform(unit = unit))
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

@Composable
private fun LevelOverlays(level: Level, session: SessionState, mode: LevelMode) {
    val verdict = session.result?.verdict
    val solved = if (level.kind == LevelKind.ENCODE) session.encodeSolved else verdict is Verdict.Pass
    var dismissed by remember(verdict, session.encodeSolved) { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    LaunchedEffect(solved) { if (solved) focus.clearFocus() }
    if (solved && !dismissed) {
        Results((verdict as? Verdict.Pass)?.score, onNext = mode.onNext, onKeepBuilding = { dismissed = true })
    }
    if (session.contractOpen) {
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
    Row(
        Modifier.fillMaxWidth().height(WorkbenchLayout.topBarHeight).clearsFocusOnPress().padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BarButton(WorkbenchLayout.LEVELS, WorkbenchLayout.LEVELS, true, onBack)
        val inLevel = levelTitle != null
        Text(
            levelTitle ?: WorkbenchLayout.TITLE,
            Modifier.width(WorkbenchLayout.itemWidth(if (inLevel) WorkbenchLayout.LEVEL_TITLE else WorkbenchLayout.TITLE)),
            Palette.text, fontFamily = BoardFont, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (encode) return@Row
        BarButton("Undo", "Undo", state.canUndo) { ui.undo(holder) }
        BarButton("Redo", "Redo", state.canRedo) { ui.redo(holder) }
        Box(Modifier.weight(1f))
        val canStep = runState.program != null && runState.wiringErrors.isEmpty() && !runState.halted
        BarButton("Step back", "Step back", runState.canStepBack) { run.send(RunEvent.StepBack) }
        BarButton("Step", "Step", canStep) { run.send(RunEvent.Step) }
        BarButton(WorkbenchLayout.RUN, if (runState.running) "Pause" else "Run", canStep || runState.running) {
            run.send(RunEvent.Run(!runState.running))
        }
        BarButton(WorkbenchLayout.SPEED, "${runState.speed}×", true) {
            run.send(RunEvent.SetSpeed(RUN_SPEEDS[(RUN_SPEEDS.indexOf(runState.speed) + 1) % RUN_SPEEDS.size]))
        }
        BarButton("Reset", "Reset", true) { run.send(RunEvent.Reset) }
        Text(
            if (runState.halted) "Cycle ${runState.cycle} · halted" else "Cycle ${runState.cycle}",
            Modifier.width(WorkbenchLayout.itemWidth(WorkbenchLayout.CYCLE)), Palette.text,
            fontFamily = BoardFont, fontSize = 13.sp, textAlign = TextAlign.Center,
        )
        if (!inLevel) {
            BarButton(WorkbenchLayout.LOAD, WorkbenchLayout.LOAD, true) { ui.loadMenuOpen = !ui.loadMenuOpen }
        }
        if (inLevel) {
            BarButton(WorkbenchLayout.RESET_LEVEL, "Reset level", !state.atBaseline) { holder.send(BoardEvent.ResetLevel) }
        } else {
            BarButton(WorkbenchLayout.CLEAR_BOARD, "Clear board", state.placements.isNotEmpty() || state.wires.isNotEmpty()) {
                holder.send(BoardEvent.Clear)
            }
        }
    }
}

@Composable
private fun BarButton(item: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    val color = if (enabled) Palette.text else Palette.secondaryText.copy(alpha = 0.4f)
    Box(
        Modifier
            .width(WorkbenchLayout.itemWidth(item))
            .height(30.dp)
            .border(BorderStroke(1.dp, color), RoundedCornerShape(4.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = color, fontFamily = BoardFont, fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun NoticeChip(notice: String, holder: BoardStateHolder?, modifier: Modifier, ui: WorkbenchUi? = null) {
    Row(
        modifier
            .background(Palette.panelBackground, RoundedCornerShape(16.dp))
            .border(1.dp, Palette.blockStroke, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(notice, color = Palette.text, fontFamily = BoardFont, fontSize = 13.sp)
        if (holder != null && ui != null) {
            Text(
                "Undo", Modifier.clickable { ui.undo(holder) },
                Palette.data, fontFamily = BoardFont, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            )
            Text(
                "×", Modifier.clickable { holder.send(BoardEvent.DismissNotice) },
                Palette.secondaryText, fontFamily = BoardFont, fontSize = 15.sp,
            )
        }
    }
}

@Composable
private fun InfoCard(state: BoardState, run: RunState, selected: Placement?, modifier: Modifier) {
    if (selected == null) return
    val shape = Shapes.of(selected.component)
    Column(
        modifier
            .background(Palette.panelBackground, RoundedCornerShape(6.dp))
            .border(1.dp, Palette.blockStroke, RoundedCornerShape(6.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            shape.name,
            color = Palette.text, fontFamily = BoardFont, fontSize = 14.sp, fontWeight = FontWeight.Bold,
        )
        Text(selected.component.type, color = Palette.secondaryText, fontFamily = BoardFont, fontSize = 12.sp)
        val ports = selected.component.inputs.map { it to false } + selected.component.outputs.map { it to true }
        val columns = if (ports.size > WIDE_CARD_PORTS) ports.partition { !it.second }.toList() else listOf(ports)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            for (column in columns) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for ((port, isOutput) in column) PortLine(port, portValue(state, run, selected.id, port.name, isOutput))
                }
            }
        }
    }
}

@Composable
private fun PortLine(port: Port, value: Int?) {
    val bits = if (port.width == 1) "1 bit" else "${port.width} bits"
    Text("${port.name}  $bits  ${formatValue(value, port.width)}", color = Palette.text, fontFamily = BoardFont, fontSize = 12.sp)
}
