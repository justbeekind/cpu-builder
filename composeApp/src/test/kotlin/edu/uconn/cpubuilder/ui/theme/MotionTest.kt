package edu.uconn.cpubuilder.ui.theme

import edu.uconn.cpubuilder.board.lectureDatapathLayout
import edu.uconn.cpubuilder.state.Advance
import edu.uconn.cpubuilder.state.BoardEvent
import edu.uconn.cpubuilder.state.BoardStateHolder
import edu.uconn.cpubuilder.state.RunEvent
import edu.uconn.cpubuilder.state.RunStateHolder
import edu.uconn.cpubuilder.ui.board.ValueFlash
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

class MotionTest {
    @Test
    fun `every duration is at most 300 ms and the named values are the decided ones`() {
        assertTrue(Motion.durations.values.all { it in 1..300 }, "${Motion.durations}")
        assertEquals(
            mapOf(
                "hover" to 120, "pressRelease" to 160, "enter" to 200, "exit" to 150, "menuEnter" to 150,
                "menuExit" to 100, "flash" to 190, "stagger" to 60, "staggerItem" to 250,
            ),
            Motion.durations,
        )
        assertTrue(Motion.EXIT < Motion.ENTER && Motion.MENU_EXIT < Motion.MENU_ENTER, "exit is faster than enter")
        assertEquals(0.97f, Motion.PRESS_SCALE)
        assertEquals(0.97f, Motion.ENTER_SCALE)
    }

    @Test
    fun `the only curves are the strong ease-out and the plain ease, and neither eases in`() {
        assertEquals(listOf(listOf(0.23f, 1f, 0.32f, 1f), listOf(0.25f, 0.1f, 0.25f, 1f)), Motion.curves.map { listOf(it.x1, it.y1, it.x2, it.y2) })
        for (curve in Motion.curves) {
            assertTrue(curve.easing.transform(0.5f) > 0.5f, "front-loaded: past halfway by half the time, which an ease-in never is")
        }
        assertTrue(Motion.EaseOut.transform(0.1f) > 0.3f, "the strong ease-out moves at once")
    }

    @Test
    fun `the results items start when the card is about 60 percent in`() {
        val progress = Motion.EaseOut.transform(Motion.ITEMS_START / Motion.ENTER.toFloat())
        assertTrue(progress in 0.55f..0.65f, "$progress")
    }

    @Test
    fun `the whole results entrance is over in under a second`() {
        val last = Motion.ITEMS_START + 5 * Motion.STAGGER + Motion.STAGGER_ITEM
        assertTrue(last < 700, "$last")
    }

    @Test
    fun `motion level resolves from the environment first, then the stored value, then full`() {
        assertEquals(MotionLevel.Off, resolveMotion("off", MotionLevel.Full))
        assertEquals(MotionLevel.Reduced, resolveMotion("Reduced", null))
        assertEquals(MotionLevel.Full, resolveMotion(" full ", MotionLevel.Reduced))
        assertEquals(MotionLevel.Reduced, resolveMotion(null, MotionLevel.Reduced))
        assertEquals(MotionLevel.Reduced, resolveMotion("sideways", MotionLevel.Reduced))
        assertEquals(MotionLevel.Full, resolveMotion(null, null))
    }

    @Test
    fun `changing the setting stores it and an env override is not stored until then`() {
        val preference = MemoryMotionPreference()
        val setting = MotionState(preference, "off")
        assertEquals(MotionLevel.Off, setting.level)
        assertEquals(null, preference.load())
        setting.set(MotionLevel.Reduced)
        assertEquals(MotionLevel.Reduced, setting.level)
        assertEquals(MotionLevel.Reduced, preference.load())
        assertEquals(MotionLevel.Reduced, MotionState(preference, null).level)
        assertEquals(MotionLevel.Off, MotionState(preference, "off").level)
    }
}

class FlashCurveTest {
    @Test
    fun `a flash holds full brightness for 40 ms, then decays with the ease-out and ends at the total`() {
        assertEquals(40, Motion.FLASH_HOLD)
        assertEquals(1f, Motion.flashLevel(0f))
        assertEquals(1f, Motion.flashLevel(Motion.FLASH_HOLD.toFloat()))
        val levels = (Motion.FLASH_HOLD..Motion.FLASH).step(10).map { Motion.flashLevel(it.toFloat()) }
        assertTrue(levels.zipWithNext().all { (a, b) -> b <= a }, "$levels")
        assertTrue(Motion.flashLevel(Motion.FLASH_HOLD + 10f) < 1f, "it starts to fade right after the hold")
        assertEquals(0f, Motion.flashLevel(Motion.FLASH.toFloat()), 1e-6f)
        assertEquals(0f, Motion.flashLevel(Motion.FLASH + 50f))
        assertTrue(Motion.flashLevel(Motion.FLASH_HOLD + 20f) > 0.4f, "still clearly visible 20 ms into the decay")
    }
}

class ValueFlashTest {
    private val board = BoardStateHolder()
    private val gate = Channel<Unit>(Channel.UNLIMITED)
    private val run = RunStateHolder(board.state, CoroutineScope(Dispatchers.Unconfined), tick = { gate.receive() })
    private val state get() = run.state.value
    private val flash = ValueFlash()

    init {
        board.send(BoardEvent.Load(lectureDatapathLayout()))
        flash.changed(state)
    }

    private fun stepManually(): Pair<Set<edu.uconn.cpubuilder.core.circuit.PortRef>, Set<edu.uconn.cpubuilder.core.circuit.PortRef>> {
        val before = state.values
        run.send(RunEvent.Step)
        val changed = flash.changed(state)
        val unchanged = state.values.keys.filter { before[it] == state.values[it] }.toSet()
        return changed to unchanged
    }

    @Test
    fun `a manual step flashes exactly the outputs whose value changed`() {
        val before = state.values
        run.send(RunEvent.Step)
        assertEquals(Advance.Manual, state.advance)
        val changed = flash.changed(state)
        assertTrue(changed.isNotEmpty())
        assertEquals((before.keys + state.values.keys).filter { before[it] != state.values[it] }.toSet(), changed)
        assertTrue(state.values.keys.any { it !in changed }, "some output kept its value")
    }

    @Test
    fun `a value going from undefined to defined or back counts as a change`() {
        val before = state.values
        run.send(RunEvent.Step)
        val changed = flash.changed(state)
        val appeared = state.values.keys - before.keys
        val vanished = before.keys - state.values.keys
        assertTrue((appeared + vanished).all { it in changed })
        run.send(RunEvent.StepBack)
        assertEquals(Advance.Manual, state.advance)
        val back = flash.changed(state)
        assertEquals(changed, back, "stepping back flashes the same tags")
    }

    @Test
    fun `the first trace after Restart does not flash`() {
        stepManually()
        stepManually()
        run.send(RunEvent.Reset)
        assertEquals(Advance.None, state.advance)
        assertTrue(flash.changed(state).isEmpty())
        val (changed, _) = stepManually()
        assertTrue(changed.isNotEmpty())
    }

    @Test
    fun `an automatic run flashes at 1x and 4x and not at 16x or 64x`() {
        for ((speed, flashes) in listOf(1 to true, 4 to true, 16 to false, 64 to false)) {
            run.send(RunEvent.Reset)
            flash.changed(state)
            run.send(RunEvent.SetSpeed(speed))
            run.send(RunEvent.Run(true))
            gate.trySend(Unit)
            assertEquals(Advance.Auto, state.advance, "speed $speed")
            assertEquals(flashes, flash.changed(state).isNotEmpty(), "speed $speed")
            run.send(RunEvent.Run(false))
        }
    }

    @Test
    fun `a manual step flashes at any speed`() {
        run.send(RunEvent.SetSpeed(64))
        val (changed, _) = stepManually()
        assertTrue(changed.isNotEmpty())
    }
}
