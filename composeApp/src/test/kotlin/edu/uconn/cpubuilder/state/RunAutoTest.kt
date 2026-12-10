package edu.uconn.cpubuilder.state

import edu.uconn.cpubuilder.board.Cell
import edu.uconn.cpubuilder.board.lectureDatapathLayout
import edu.uconn.cpubuilder.board.pipelinedDatapathLayout
import edu.uconn.cpubuilder.core.asm.AssemblyResult
import edu.uconn.cpubuilder.core.asm.assemble
import edu.uconn.cpubuilder.core.cpu.CpuState
import edu.uconn.cpubuilder.core.cpu.ReferenceCpu
import edu.uconn.cpubuilder.core.machine.PipelineStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel

class RunAutoTest {
    private val board = BoardStateHolder().also { it.send(BoardEvent.Load(lectureDatapathLayout())) }
    private val delays = mutableListOf<Long>()
    private val gate = Channel<Unit>()

    private fun holder(tick: suspend (Long) -> Unit) = RunStateHolder(board.state, CoroutineScope(Dispatchers.Unconfined), tick = tick)

    private val program = (assemble(SANDBOX_PROGRAM) as AssemblyResult.Success).program
    private val halt = ReferenceCpu.run(program, SANDBOX_START).states.lastIndex

    private fun gated() = holder { delays += it; gate.receive() }

    @Test
    fun `set start restarts at cycle zero from the new state`() {
        val run = holder { }
        repeat(3) { run.send(RunEvent.Step) }
        run.send(RunEvent.SetStart(CpuState.initial(registers = mapOf(5 to 1, 18 to 3))))
        assertEquals(0, run.state.value.cycle)
        assertEquals(3, run.state.value.machine.registers!![18])
        run.send(RunEvent.GoTo(100))
        assertEquals(3, run.state.value.machine.registers!![9])
    }

    @Test
    fun `go to clamps to zero and to the halting cycle`() {
        val run = holder { }
        run.send(RunEvent.GoTo(5))
        assertEquals(5, run.state.value.cycle)
        run.send(RunEvent.GoTo(-4))
        assertEquals(0, run.state.value.cycle)
        run.send(RunEvent.GoTo(100_000))
        assertEquals(halt, run.state.value.cycle)
        assertTrue(run.state.value.halted)
    }

    @Test
    fun `running steps once per interval and stops at the halt`() {
        val run = holder { delays += it }
        run.send(RunEvent.Run(true))
        assertEquals(halt, run.state.value.cycle)
        assertFalse(run.state.value.running)
        assertEquals(List(halt) { 250L }, delays)
        run.send(RunEvent.Run(true))
        assertFalse(run.state.value.running)
    }

    @Test
    fun `speed sets the interval`() {
        val run = holder { delays += it }
        assertEquals(4, run.state.value.speed)
        for (speed in listOf(1, 16, 64)) {
            run.send(RunEvent.SetSpeed(speed))
            run.send(RunEvent.Reset)
            run.send(RunEvent.Run(true))
        }
        assertEquals(listOf(1000L, 62L, 15L), delays.distinct())
    }

    @Test
    fun `running stops on reset step back and go to`() {
        val run = gated()
        for (stop in listOf(RunEvent.Reset, RunEvent.StepBack, RunEvent.GoTo(2))) {
            run.send(RunEvent.Reset)
            run.send(RunEvent.Run(true))
            assertTrue(run.state.value.running)
            gate.trySend(Unit)
            assertEquals(1, run.state.value.cycle)
            run.send(stop)
            assertFalse(run.state.value.running, "$stop")
            assertFalse(gate.trySend(Unit).isSuccess)
        }
    }

    @Test
    fun `running can be paused`() {
        val run = gated()
        run.send(RunEvent.Run(true))
        gate.trySend(Unit)
        run.send(RunEvent.Run(false))
        assertFalse(run.state.value.running)
        assertEquals(1, run.state.value.cycle)
        assertFalse(gate.trySend(Unit).isSuccess)
    }

    @Test
    fun `running stops when the circuit or program changes`() {
        val run = gated()
        run.send(RunEvent.Run(true))
        board.send(BoardEvent.RemoveWire(board.state.value.wires.first()))
        assertFalse(run.state.value.running)

        board.send(BoardEvent.Undo)
        run.send(RunEvent.Run(true))
        assertTrue(run.state.value.running)
        run.send(RunEvent.EditProgram("add x1, x2, x3"))
        assertFalse(run.state.value.running)
    }

    @Test
    fun `running does not start with a wiring error or without a board`() {
        board.send(BoardEvent.Clear)
        val run = holder { }
        run.send(RunEvent.Run(true))
        assertFalse(run.state.value.running)
    }

    private val endless = "loop: beq x0, x0, loop"

    @Test
    fun `an endless loop stops at the cycle limit with a notice`() {
        val run = holder { }
        run.send(RunEvent.LoadProgram(endless))
        run.send(RunEvent.Run(true))
        assertEquals(RUN_LIMIT, run.state.value.cycle)
        assertFalse(run.state.value.running)
        assertFalse(run.state.value.halted)
        assertEquals("Stopped after 2000 cycles. The program has not finished.", run.state.value.notice)
        run.send(RunEvent.Step)
        assertEquals(RUN_LIMIT + 1, run.state.value.cycle)
    }

    @Test
    fun `the limit counts from where run was pressed and the notice goes away on the next run`() {
        val run = holder { }
        run.send(RunEvent.LoadProgram(endless))
        run.send(RunEvent.GoTo(50))
        run.send(RunEvent.Run(true))
        assertEquals(50 + RUN_LIMIT, run.state.value.cycle)
        run.send(RunEvent.Run(true))
        assertEquals(50 + 2 * RUN_LIMIT, run.state.value.cycle)
        run.send(RunEvent.Reset)
        assertEquals(null, run.state.value.notice)
    }

    @Test
    fun `the stages kept for the diagram are a window that ends at the current cycle`() {
        val pipeline = BoardStateHolder().also { it.send(BoardEvent.Load(pipelinedDatapathLayout())) }
        val run = RunStateHolder(pipeline.state, CoroutineScope(Dispatchers.Unconfined), initialSource = endless, tick = { })
        run.send(RunEvent.Run(true))
        val state = run.state.value
        assertEquals(RUN_LIMIT, state.cycle)
        assertEquals(DIAGRAM_WINDOW, state.stages.size)
        assertEquals(RUN_LIMIT + 1 - DIAGRAM_WINDOW, state.stagesFrom)
        run.send(RunEvent.GoTo(10))
        assertEquals(11, run.state.value.stages.size)
        assertEquals(0, run.state.value.stagesFrom)
    }

    @Test
    fun `an incomplete pipeline that hits the cycle limit gets no run limit notice`() {
        val pipeline = BoardStateHolder().also {
            it.send(BoardEvent.Load(pipelinedDatapathLayout()))
            it.send(BoardEvent.PlaceComponent("IfId", Cell(100, 100)))
        }
        val run = RunStateHolder(pipeline.state, CoroutineScope(Dispatchers.Unconfined), initialSource = endless, tick = { })
        assertTrue(run.state.value.pipeline is PipelineStatus.Incomplete)
        run.send(RunEvent.Run(true))
        assertEquals(RUN_LIMIT, run.state.value.cycle)
        assertEquals(null, run.state.value.notice)
    }
}
