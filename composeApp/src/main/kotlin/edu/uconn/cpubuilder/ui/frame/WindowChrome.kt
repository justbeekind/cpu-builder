package edu.uconn.cpubuilder.ui.frame

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/** What the custom title bar needs from the real window. A null chrome means the OS draws the frame and no custom bar is shown. */
class WindowChrome(
    val minimize: () -> Unit,
    val toggleMaximize: () -> Unit,
    val close: () -> Unit,
    val maximized: () -> Boolean,
    /** Wraps the title bar so that dragging it moves the window (WindowDraggableArea in the real window; a plain Box in tests). */
    val dragArea: @Composable (content: @Composable () -> Unit) -> Unit,
)

val LocalWindowChrome = staticCompositionLocalOf<WindowChrome?> { null }

object FrameLayout {
    const val BORDER = 1
    const val TITLE_BAR = 36
    const val WINDOW_BUTTON_WIDTH = 42
    const val WINDOW_BUTTON_CENTER_Y = BORDER + TITLE_BAR / 2f

    /** Distance from the window's right edge to the centre of window button [index] (0 = minimize, 1 = maximize, 2 = close). */
    fun windowButtonCenterFromRight(index: Int): Float = BORDER + WINDOW_BUTTON_WIDTH * (2 - index) + WINDOW_BUTTON_WIDTH / 2f
}

/** The custom frame is on unless the JVM property `cpubuilder.frame` or the environment variable `CPUBUILDER_FRAME` is `native` (any case). */
fun useCustomFrame(property: String?, env: String?): Boolean =
    !"native".equals(property, ignoreCase = true) && !"native".equals(env, ignoreCase = true)
