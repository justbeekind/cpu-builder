package edu.uconn.cpubuilder.ui.theme

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.max

/**
 * How far a surface is into its entrance or exit. [alpha] runs 0 to 1 on the way in and back to 0 on the way out; [settle] drives scale and
 * travel and stays at 1 on the way out, so a leaving surface fades without shrinking. Both are read inside graphics layers only.
 */
@Stable
class PresenceProgress internal constructor() {
    var alpha by mutableFloatStateOf(1f)
        internal set
    var settle by mutableFloatStateOf(1f)
        internal set

    /** The surface is on its way out and no longer takes pointer input. */
    var exiting by mutableStateOf(false)
        internal set
}

/** The progress of the nearest [Presence] around this composition; null outside one. */
val LocalPresence = compositionLocalOf<PresenceProgress?> { null }

private class PresenceHolder {
    val progress = PresenceProgress()
    var wasVisible = false
    var lingering by mutableStateOf(false)
}

/**
 * Shows [content] while [visible], and keeps it on screen through an exit animation when it goes away.
 * It enters over [enterMs] unless [enter] is false (then it simply appears). It exits over [exitMs] only when [fadeOut] is true,
 * motion is on and the last action was not a key press; otherwise it is removed in the same frame.
 * [content] puts [layerMotion] (through [presenceMotion]) on the surface that should move; Presence adds no layout of its own.
 */
@Composable
fun Presence(
    visible: Boolean,
    enter: Boolean = true,
    fadeOut: Boolean = true,
    enterMs: Int = Motion.ENTER,
    exitMs: Int = Motion.EXIT,
    content: @Composable () -> Unit,
) {
    val level = LocalMotion.current
    val origin = LocalActionOrigin.current
    val holder = remember { PresenceHolder() }
    val progress = holder.progress
    if (visible) {
        if (!holder.wasVisible && !holder.lingering) {
            val from = if (enter && level != MotionLevel.Off) 0f else 1f
            progress.alpha = from
            progress.settle = from
        }
        holder.lingering = false
        progress.exiting = false
    } else if (holder.wasVisible) {
        holder.lingering = fadeOut && level != MotionLevel.Off && !origin.keyboard
        progress.exiting = holder.lingering
    }
    holder.wasVisible = visible

    LaunchedEffect(visible, level) {
        if (visible) {
            if (progress.alpha < 1f || progress.settle < 1f) {
                if (level == MotionLevel.Off) {
                    progress.alpha = 1f
                    progress.settle = 1f
                } else {
                    animate(progress.alpha, 1f, animationSpec = tween(enterMs, easing = Motion.EaseOut)) { value, _ ->
                        progress.alpha = value
                        progress.settle = max(progress.settle, value)
                    }
                }
            }
        } else if (holder.lingering) {
            animate(progress.alpha, 0f, animationSpec = tween(exitMs, easing = Motion.EaseOut)) { value, _ -> progress.alpha = value }
            holder.lingering = false
        }
    }

    if (visible || holder.lingering) {
        CompositionLocalProvider(LocalPresence provides progress, content = content)
    }
}

/** [Presence] for a value that comes and goes: [content] gets the last non-null [value], so it can still draw it while it fades out. */
@Composable
fun <T : Any> PresenceOf(
    value: T?,
    enter: Boolean = true,
    fadeOut: Boolean = true,
    enterMs: Int = Motion.ENTER,
    exitMs: Int = Motion.EXIT,
    content: @Composable (T) -> Unit,
) {
    val last = remember { arrayOfNulls<Any>(1) }
    if (value != null) last[0] = value
    @Suppress("UNCHECKED_CAST")
    val shown = (value ?: last[0]) as T?
    Presence(value != null, enter, fadeOut, enterMs, exitMs) {
        if (shown != null) content(shown)
    }
}

/** Fade in and (at full motion) scale and rise with the nearest [Presence]; swallows pointer input once it is leaving. */
@Composable
fun Modifier.presenceMotion(
    scaleFrom: Float = 1f,
    riseDp: Float = 0f,
    origin: TransformOrigin = TransformOrigin.Center,
): Modifier {
    val progress = LocalPresence.current ?: return this
    val moving = layerMotion({ progress.alpha }, { progress.settle }, scaleFrom, riseDp, origin)
    return if (progress.exiting) moving.then(Modifier.swallowsPointer()) else moving
}

private fun Modifier.swallowsPointer(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}

private class SwitchHolder<T>(var current: T) {
    var outgoing by mutableStateOf<T?>(null)
    var fade by mutableFloatStateOf(1f)
}

/**
 * Shows [content] for [target]. When [target] changes by pointer the new content fades in over the old, which is then removed;
 * by key, or with motion off, the new content replaces the old in the same frame.
 */
@Composable
fun <T : Any> Crossfade(target: T, content: @Composable (T) -> Unit) {
    val level = LocalMotion.current
    if (level == MotionLevel.Off) {
        content(target)
        return
    }
    val origin = LocalActionOrigin.current
    val holder = remember { SwitchHolder(target) }
    if (holder.current != target) {
        holder.outgoing = if (origin.keyboard) null else holder.current
        holder.current = target
        holder.fade = if (holder.outgoing != null) 0f else 1f
    }
    LaunchedEffect(target) {
        if (holder.outgoing != null) {
            animate(holder.fade, 1f, animationSpec = tween(Motion.EXIT, easing = Motion.EaseOut)) { v, _ -> holder.fade = v }
            holder.outgoing = null
        }
    }
    Box(Modifier.fillMaxSize()) {
        holder.outgoing?.let { old -> key(old) { Box(Modifier.fillMaxSize().swallowsPointer()) { content(old) } } }
        key(holder.current) { Box(Modifier.fillMaxSize().layerMotion({ holder.fade })) { content(holder.current) } }
    }
}
