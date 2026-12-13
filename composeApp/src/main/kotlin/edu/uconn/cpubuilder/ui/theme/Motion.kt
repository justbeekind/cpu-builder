package edu.uconn.cpubuilder.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput

/** How much the interface moves. [Reduced] keeps colour changes and fades and drops all scaling and travel; [Off] changes everything at once. */
enum class MotionLevel { Full, Reduced, Off }

/** The motion level for this window. It is [MotionLevel.Off] unless something provides one, so test scenes keep their exact timing. */
val LocalMotion = compositionLocalOf { MotionLevel.Off }

/** An easing curve with its control points kept, so a test can check which curve a duration uses. */
class Curve(val x1: Float, val y1: Float, val x2: Float, val y2: Float) {
    val easing: Easing = CubicBezierEasing(x1, y1, x2, y2)
}

/** Every duration, curve and scale the interface animates with. Nothing else in the app names a number of milliseconds. */
object Motion {
    const val HOVER = 120
    const val PRESS_RELEASE = 160
    const val ENTER = 200
    const val EXIT = 150
    const val MENU_ENTER = 150
    const val MENU_EXIT = 100
    /** A value flash: full brightness for [FLASH_HOLD], then the ease-out decay over the rest, [FLASH] in all. */
    const val FLASH = 190
    const val FLASH_HOLD = 40
    const val STAGGER = 60
    const val STAGGER_ITEM = 250

    /** Where the results items start: the moment a card eased with [EaseOut] over [ENTER] is about 60 percent in. */
    const val ITEMS_START = 33

    const val PRESS_SCALE = 0.97f
    const val CARD_PRESS_SCALE = 0.985f
    const val ENTER_SCALE = 0.97f

    /** How much of the outline colour a value tag takes at the start of its flash. */
    const val FLASH_MIX = 0.35f

    const val NOTICE_RISE_DP = 4f
    const val ITEM_RISE_DP = 6f

    /** A strong ease-out for anything that enters or responds. */
    val OutCurve = Curve(0.23f, 1f, 0.32f, 1f)

    /** Plain ease, for hover colour. */
    val HoverCurve = Curve(0.25f, 0.1f, 0.25f, 1f)

    val EaseOut: Easing = OutCurve.easing
    val EaseHover: Easing = HoverCurve.easing

    /** How bright a value flash is [elapsedMs] after it started: 1 through the hold, then eased down to 0 at [FLASH]. */
    fun flashLevel(elapsedMs: Float): Float {
        val decay = ((elapsedMs - FLASH_HOLD) / (FLASH - FLASH_HOLD)).coerceIn(0f, 1f)
        return 1f - EaseOut.transform(decay)
    }

    val durations = mapOf(
        "hover" to HOVER, "pressRelease" to PRESS_RELEASE, "enter" to ENTER, "exit" to EXIT, "menuEnter" to MENU_ENTER,
        "menuExit" to MENU_EXIT, "flash" to FLASH, "stagger" to STAGGER, "staggerItem" to STAGGER_ITEM,
    )

    val curves = listOf(OutCurve, HoverCurve)
}

/** [ms] unless motion is off. */
fun MotionLevel.ms(ms: Int) = if (this == MotionLevel.Off) 0 else ms

/** Whether scaling and travel are allowed. */
val MotionLevel.moves get() = this == MotionLevel.Full

/**
 * Whether the last thing the player did was a key press. A surface that closes reads it to decide between an exit animation (a pointer
 * closed it) and none (a key did). The key handlers set it; the next pointer press clears it.
 */
class ActionOrigin {
    var keyboard = false
}

/** The window's [ActionOrigin]. */
val LocalActionOrigin = compositionLocalOf { ActionOrigin() }

/**
 * A graphics layer that fades with [alpha] and, at full motion, scales from [scaleFrom] and rises [riseDp] by [settle]. Both are read inside the layer,
 * never in composition. Nothing is applied when motion is off.
 */
@Composable
fun Modifier.layerMotion(
    alpha: () -> Float,
    settle: () -> Float = alpha,
    scaleFrom: Float = 1f,
    riseDp: Float = 0f,
    origin: TransformOrigin = TransformOrigin.Center,
): Modifier {
    val level = LocalMotion.current
    if (level == MotionLevel.Off) return this
    val moves = level.moves
    return graphicsLayer {
        this.alpha = alpha()
        if (moves) {
            val t = settle()
            val s = scaleFrom + (1f - scaleFrom) * t
            scaleX = s
            scaleY = s
            transformOrigin = origin
            translationY = (1f - t) * riseDp * density
        }
    }
}

/** Records in [origin] whether the last thing the player did was a key press (any key) or a pointer press. */
fun Modifier.tracksActionOrigin(origin: ActionOrigin): Modifier = this
    .onPreviewKeyEvent {
        if (it.type == KeyEventType.KeyDown) origin.keyboard = true
        false
    }
    .pointerInput(origin) {
        awaitPointerEventScope {
            while (true) {
                if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) origin.keyboard = false
            }
        }
    }
