package edu.uconn.cpubuilder.ui.scale

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import edu.uconn.cpubuilder.PREFS_NODE_PATH
import java.util.prefs.Preferences

val SCALE_STEPS = listOf(100, 125, 150, 200)

const val MIN_WINDOW_WIDTH = 960
const val MIN_WINDOW_HEIGHT = 540

/** The steps whose window minimum (960 x 540 dp at that scale) fits [usableWidth] x [usableHeight] screen units; 100 is always offered. */
fun allowedScales(usableWidth: Int, usableHeight: Int): List<Int> =
    SCALE_STEPS.filter { it == 100 || usableWidth * 100 >= MIN_WINDOW_WIDTH * it && usableHeight * 100 >= MIN_WINDOW_HEIGHT * it }

/** The window minimum in AWT units: 960 x 540 dp at [percent]. */
fun minimumWindowSize(percent: Int): Pair<Int, Int> = MIN_WINDOW_WIDTH * percent / 100 to MIN_WINDOW_HEIGHT * percent / 100

/** The size a window of [width] x [height] should take so it meets the [percent] minimum without exceeding the usable screen area. */
fun grownWindowSize(width: Int, height: Int, percent: Int, usableWidth: Int, usableHeight: Int): Pair<Int, Int> {
    val (minWidth, minHeight) = minimumWindowSize(percent)
    return maxOf(width, minWidth).coerceAtMost(maxOf(usableWidth, minWidth)) to maxOf(height, minHeight).coerceAtMost(maxOf(usableHeight, minHeight))
}

/** Where the chosen scale is kept between runs. */
interface ScalePreference {
    fun load(): Int?
    fun store(percent: Int)
}

class PrefsScalePreference(private val node: Preferences = Preferences.userRoot().node(PREFS_NODE_PATH)) : ScalePreference {
    override fun load(): Int? = node.getInt(KEY, 0).takeIf { it in SCALE_STEPS }

    override fun store(percent: Int) {
        node.putInt(KEY, percent)
        runCatching { node.flush() }
    }

    private companion object {
        const val KEY = "uiScale"
    }
}

class MemoryScalePreference(private var value: Int? = null) : ScalePreference {
    override fun load() = value

    override fun store(percent: Int) {
        value = percent
    }
}

/** The scale for this run: [env] if it names a step, else [stored], never above the largest of [allowed]. */
fun resolveScale(env: String?, stored: Int?, allowed: List<Int>): Int {
    val wanted = env?.trim()?.toIntOrNull()?.takeIf { it in SCALE_STEPS } ?: stored?.takeIf { it in SCALE_STEPS } ?: 100
    return allowed.filter { it <= wanted }.maxOrNull() ?: 100
}

/** The UI scale in percent. Changing it stores it; an override from the environment is only stored once the player changes it. */
class UiScaleState(private val preference: ScalePreference, env: String?, val allowed: List<Int> = SCALE_STEPS) {
    var percent by mutableIntStateOf(resolveScale(env, preference.load(), allowed))
        private set

    val factor: Float get() = percent / 100f

    fun set(value: Int) {
        if (value !in allowed) return
        percent = value
        preference.store(value)
    }

    fun cycle() = set(allowed[(allowed.indexOf(percent) + 1) % allowed.size])

    fun up() = allowed.firstOrNull { it > percent }?.let(::set)

    fun down() = allowed.lastOrNull { it < percent }?.let(::set)
}

/** The scale state for the status strip's button; null where nothing scales the window (most tests). */
val LocalUiScale = compositionLocalOf<UiScaleState?> { null }

/** Lays out [content] at the chosen scale: every dp and sp inside is multiplied by it. */
@Composable
fun ScaledContent(scale: UiScaleState, content: @Composable () -> Unit) {
    val base = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(base.density * scale.factor, base.fontScale),
        LocalUiScale provides scale,
        content = content,
    )
}
