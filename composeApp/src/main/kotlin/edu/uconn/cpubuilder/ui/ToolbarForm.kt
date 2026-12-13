package edu.uconn.cpubuilder.ui

import edu.uconn.cpubuilder.state.RunState

enum class ToolbarControl(val label: String) {
    Levels("Levels"), Undo("Undo"), Redo("Redo"), StepBack("Step back"), Step("Step"), Run("Run"), Restart("Restart"),
    Cycle("Cycle"), Speed("Speed"), LoadLabel("Load datapath"), Load("Load…"), ClearBoard("Clear board"), ResetLevel("Reset level"), Help("Help"),
}

/** How the toolbar is drawn at a given width: each step drops something the one before it showed. */
data class ToolbarForm(val loadLabel: Boolean, val iconOnly: Boolean, val shortReadouts: Boolean)

/** One toolbar item laid out left to right (or right to left for the right-hand set); [gapBefore] is the space in front of it in dp. */
data class ToolbarSlot(val control: ToolbarControl, val width: Int, val gapBefore: Int)

/**
 * The toolbar's single source of truth: which [ToolbarForm] fits a width, and where every item sits in it.
 * The composable and the tests read the same numbers. All values are dp.
 */
object ToolbarLayout {
    const val EDGE = 12
    const val GAP = 10
    private const val CYCLE_EXTRA_LEFT = 8

    /** Room kept for the level title, which truncates with an ellipsis. */
    const val TITLE_MIN = 96

    private val steps = listOf(
        ToolbarForm(loadLabel = true, iconOnly = false, shortReadouts = false),
        ToolbarForm(loadLabel = false, iconOnly = false, shortReadouts = false),
        ToolbarForm(loadLabel = false, iconOnly = true, shortReadouts = false),
        ToolbarForm(loadLabel = false, iconOnly = true, shortReadouts = true),
    )

    private const val ICON_WIDTH = 34

    /** The cycle readout: padding and border, the "Cycle" label, five digits, and room for the longest tag ([RunTag.NotAssembled]). */
    const val CYCLE_WIDTH = 214
    const val CYCLE_SHORT_WIDTH = 168

    /** The cycle number's column in the readout: five digits at 13 sp. */
    const val CYCLE_DIGITS_WIDTH = 40

    /** The tag's column: 13 letters at 10.5 sp with 0.10 em tracking, [RunTag.NotAssembled]. */
    const val TAG_WIDTH = 98

    fun width(control: ToolbarControl, form: ToolbarForm): Int = when (control) {
        ToolbarControl.Levels -> 88
        ToolbarControl.Undo, ToolbarControl.Redo -> if (form.iconOnly) ICON_WIDTH else 74
        ToolbarControl.StepBack -> if (form.iconOnly) ICON_WIDTH else 110
        ToolbarControl.Step -> 74
        ToolbarControl.Run -> 88
        ToolbarControl.Restart -> if (form.shortReadouts) ICON_WIDTH else 92
        ToolbarControl.Cycle -> if (form.shortReadouts) CYCLE_SHORT_WIDTH else CYCLE_WIDTH
        ToolbarControl.Speed -> if (form.shortReadouts) 52 else 90
        ToolbarControl.LoadLabel -> 98
        ToolbarControl.Load -> 58
        ToolbarControl.ClearBoard -> 106
        ToolbarControl.ResetLevel -> 106
        ToolbarControl.Help -> ICON_WIDTH
    }

    private val leftControls = listOf(
        ToolbarControl.Levels, ToolbarControl.Undo, ToolbarControl.Redo, ToolbarControl.StepBack, ToolbarControl.Step,
        ToolbarControl.Run, ToolbarControl.Restart, ToolbarControl.Cycle, ToolbarControl.Speed,
    )

    private fun inSameGroup(a: ToolbarControl, b: ToolbarControl) = (a to b) in listOf(
        ToolbarControl.Undo to ToolbarControl.Redo,
        ToolbarControl.StepBack to ToolbarControl.Step,
        ToolbarControl.Step to ToolbarControl.Run,
    )

    fun leftSlots(form: ToolbarForm): List<ToolbarSlot> = leftControls.mapIndexed { i, control ->
        val gap = when {
            i == 0 -> 0
            inSameGroup(leftControls[i - 1], control) -> 0
            control == ToolbarControl.Cycle -> GAP + CYCLE_EXTRA_LEFT
            else -> GAP
        }
        ToolbarSlot(control, width(control, form), gap)
    }

    fun rightSlots(form: ToolbarForm, levelMode: Boolean): List<ToolbarSlot> {
        val controls = if (levelMode) {
            listOf(ToolbarControl.ResetLevel)
        } else {
            listOfNotNull(ToolbarControl.LoadLabel.takeIf { form.loadLabel }, ToolbarControl.Load, ToolbarControl.ClearBoard)
        }
        return (controls + ToolbarControl.Help).map { ToolbarSlot(it, width(it, form), GAP) }
    }

    /** Width the toolbar needs in [form]: both edges, every item, the gaps, and the level title's minimum. */
    fun totalWidth(form: ToolbarForm, levelMode: Boolean): Int {
        val flexible = GAP + if (levelMode) TITLE_MIN else 0
        return 2 * EDGE + leftSlots(form).sumOf { it.gapBefore + it.width } + flexible + rightSlots(form, levelMode).sumOf { it.gapBefore + it.width }
    }

    /** The first step that fits [width], or the narrowest one. */
    fun form(width: Float, levelMode: Boolean): ToolbarForm =
        steps.firstOrNull { totalWidth(it, levelMode) <= width } ?: steps.last()

    /** Every control the toolbar shows in [form]. */
    fun controls(form: ToolbarForm, levelMode: Boolean): List<ToolbarControl> =
        (leftSlots(form) + rightSlots(form, levelMode)).map { it.control }

    /** Centre x of [control] in a toolbar [windowWidth] dp wide, or null when that form does not show it. */
    fun centerX(control: ToolbarControl, levelMode: Boolean, windowWidth: Float): Float? {
        val form = form(windowWidth, levelMode)
        val left = leftSlots(form)
        val at = left.indexOfFirst { it.control == control }
        if (at >= 0) {
            return EDGE + left.take(at + 1).sumOf { it.gapBefore } + left.take(at).sumOf { it.width } + left[at].width / 2f
        }
        val right = rightSlots(form, levelMode)
        val index = right.indexOfFirst { it.control == control }
        if (index < 0) return null
        val after = right.drop(index + 1).sumOf { it.gapBefore + it.width }
        return windowWidth - (EDGE + after + right[index].width / 2f)
    }
}

/** What the cycle readout says after the cycle number. */
enum class RunTag(val label: String) {
    Ready("READY"), NotAssembled("NOT ASSEMBLED"), NoProgram("NO PROGRAM"), Running("RUNNING"), Halted("HALTED"),
}

fun runTag(run: RunState): RunTag = when {
    run.assemblyErrors.isNotEmpty() -> RunTag.NotAssembled
    run.running -> RunTag.Running
    run.program?.words.isNullOrEmpty() -> RunTag.NoProgram
    run.halted -> RunTag.Halted
    else -> RunTag.Ready
}
