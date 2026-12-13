package edu.uconn.cpubuilder.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager

/** Which control has keyboard focus right now, as far as the interactive controls report it; the window provides one. */
class FocusMemory {
    internal var current: FocusRequester? = null
}

val LocalFocusMemory = compositionLocalOf<FocusMemory?> { null }

/**
 * Hides the keyboard focus ring of every control below it while [hidden]. A surface that moves focus by itself (a card that opens under the pointer)
 * starts hidden, so the ring appears only once the player uses the keyboard.
 */
@Stable
class FocusRingGate(hidden: Boolean) {
    var hidden by mutableStateOf(hidden)
        private set

    fun reveal() {
        hidden = false
    }
}

val LocalFocusRingGate = compositionLocalOf<FocusRingGate?> { null }

/** Hands focus back to the control that had it when the surface opened; [restore] does it once. */
class FocusReturn internal constructor(private val previous: FocusRequester?, private val focus: FocusManager) {
    private var done = false

    /** Focuses the control that had focus at the start, or clears focus when there was none or it is gone. */
    fun restore() {
        if (done) return
        done = true
        val back = previous?.let { runCatching { it.requestFocus() }.getOrDefault(false) } ?: false
        if (!back) focus.clearFocus()
    }
}

/** Remembers the focused control when it first composes and gives focus back to it when it starts to leave or is removed. */
@Composable
fun rememberFocusReturn(): FocusReturn {
    val memory = LocalFocusMemory.current
    val focus = LocalFocusManager.current
    val back = remember { FocusReturn(memory?.current, focus) }
    val leaving = LocalPresence.current?.exiting == true
    LaunchedEffect(leaving) { if (leaving) back.restore() }
    DisposableEffect(Unit) { onDispose { back.restore() } }
    return back
}
