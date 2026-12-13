package edu.uconn.cpubuilder.ui.board

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import edu.uconn.cpubuilder.core.circuit.PortRef
import edu.uconn.cpubuilder.state.Advance
import edu.uconn.cpubuilder.state.RunState
import edu.uconn.cpubuilder.ui.theme.Motion

/** The fastest automatic run speed at which a changed value still flashes; faster than this the board just changes. */
const val FLASH_MAX_SPEED = 4

/**
 * The brief brightening of a value tag whose value a step changed. The changed outputs are worked out once per step by [changed];
 * [play] runs a frame clock while any tag is still settling, and [mix] reads it while the board draws, so nothing recomposes
 * and the label plan stays cached.
 */
class ValueFlash {
    private var previous: Map<PortRef, Int> = emptyMap()
    private val started = HashMap<PortRef, Long>()
    private var now by mutableLongStateOf(0L)

    /** The outputs whose value differs from the last state seen, or none when [run] did not come from a step that should flash. */
    fun changed(run: RunState): Set<PortRef> {
        val before = previous
        previous = run.values
        val flashes = run.advance == Advance.Manual || run.advance == Advance.Auto && run.speed <= FLASH_MAX_SPEED
        if (!flashes) return emptySet()
        return (before.keys + run.values.keys).filterTo(HashSet()) { before[it] != run.values[it] }
    }

    /** Starts (or restarts) the flash of [ports] and keeps the clock running until every flash has settled. */
    suspend fun play(ports: Set<PortRef>) {
        if (ports.isEmpty() && started.isEmpty()) return
        val start = withFrameNanos { it }
        for (port in ports) started[port] = start
        now = start
        while (started.isNotEmpty()) {
            val time = withFrameNanos { it }
            started.values.removeAll { time - it >= Motion.FLASH * NANOS_PER_MS }
            now = time
        }
    }

    /** Makes the drawing that calls it redraw on every frame of a flash. */
    fun watch() {
        now
    }

    /** How much of its outline colour the tag for [port] shows right now, 0 at rest. */
    fun mix(port: PortRef): Float {
        val start = started[port] ?: return 0f
        return Motion.FLASH_MIX * Motion.flashLevel((now - start) / NANOS_PER_MS.toFloat())
    }

    private companion object {
        const val NANOS_PER_MS = 1_000_000L
    }
}
