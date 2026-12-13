package edu.uconn.cpubuilder.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertTrue

private fun channel(c: Float) = if (c <= 0.03928f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)

private fun luminance(c: Color) = 0.2126f * channel(c.red) + 0.7152f * channel(c.green) + 0.0722f * channel(c.blue)

/** The WCAG 2.x contrast ratio of [text] drawn on [background]; translucent colours are composited over [floor] first. */
fun contrast(text: Color, background: Color, floor: Color = Palette.bgWell): Double {
    val bg = background.compositeOver(floor)
    val fg = text.compositeOver(bg)
    val a = luminance(fg).toDouble()
    val b = luminance(bg).toDouble()
    return (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
}

class ContrastTest {
    private val rests = listOf(
        Palette.bgChrome, Palette.bgWindow, Palette.bgPanel, Palette.bgWell, Palette.bgControl, Palette.bgReadout,
    )
    private val hoverAndPress = listOf(Palette.bgControlHover, Palette.bgReadout)
    private val washedWell = Palette.dataWash.compositeOver(Palette.bgWell)

    /** Every text colour with the backgrounds it is drawn on. */
    private val uses: List<Triple<String, Color, List<Color>>> = listOf(
        Triple("text", Palette.text, rests + hoverAndPress + listOf(Palette.bgCurrent, washedWell, Palette.bgBoard, Palette.bgPart)),
        Triple("textSoft", Palette.textSoft, rests + hoverAndPress + listOf(Palette.bgCurrent)),
        Triple("textDim", Palette.textDim, rests + hoverAndPress + listOf(Palette.bgCurrent, washedWell, Palette.bgBoard)),
        Triple("textGutter", Palette.textGutter, listOf(Palette.bgWell, Palette.bgCurrent)),
        Triple("textDisabled", Palette.textDisabled, listOf(Palette.bgControl, Palette.bgPanel, Palette.bgWell, Palette.bgWindow, Palette.bgChrome)),
        Triple("dataText", Palette.dataText, rests + hoverAndPress + listOf(Palette.bgCurrent, washedWell)),
        Triple("data (current cycle number)", Palette.data, listOf(Palette.bgWell)),
        Triple("control", Palette.control, listOf(Palette.bgPanel, Palette.bgWell, Palette.bgCurrent, Palette.bgReadout, Palette.bgBoard)),
        Triple("valid", Palette.valid, rests + hoverAndPress),
        Triple("invalid", Palette.invalid, rests + hoverAndPress + listOf(Palette.bgCurrent)),
        Triple("onData", Palette.onData, listOf(
            Palette.data, lerp(Palette.data, Color.White, 0.12f), lerp(Palette.data, Color.Black, 0.14f),
        )),
    )

    @Test
    fun `every text colour reaches 4_5 to 1 on every background it is used on`() {
        val failures = uses.flatMap { (name, color, backgrounds) ->
            backgrounds.mapNotNull { bg ->
                val ratio = contrast(color, bg)
                if (ratio < 4.5) "$name on $bg is %.2f".format(ratio) else null
            }
        }
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }

    @Test
    fun `stage names in text colour reach 4_5 to 1 on every stage tint, also in the highlighted column`() {
        val failures = Palette.stageTints.withIndex().flatMap { (stage, tint) ->
            listOf(Palette.bgWell, washedWell).mapNotNull { under ->
                val ratio = contrast(Palette.text, tint.compositeOver(under))
                if (ratio < 4.5) "stage $stage on $under is %.2f".format(ratio) else null
            }
        }
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }

    @Test
    fun `stage names in the summary line reach 4_5 to 1 on the well`() {
        for ((stage, color) in Palette.stageColors.withIndex()) {
            assertTrue(contrast(color, Palette.bgWell) >= 4.5, "stage $stage")
        }
    }

    @Test
    fun `the focus ring and block outlines reach 3 to 1 on the surfaces they touch`() {
        for (bg in rests + Palette.bgBoard) assertTrue(contrast(Palette.data, bg) >= 3.0, "ring on $bg")
        for (bg in listOf(Palette.bgBoard, Palette.bgPart)) assertTrue(contrast(Palette.glyphStroke, bg) >= 3.0, "outline on $bg")
    }

    @Test
    fun `the close glyph reaches 3 to 1 on the hovered and pressed danger fill`() {
        for (bg in listOf(Palette.invalid, lerp(Palette.invalid, Color.Black, 0.14f))) {
            assertTrue(contrast(Palette.onData, bg) >= 3.0, "glyph on $bg")
        }
    }

    @Test
    fun `the stage tints use neither the data nor the control hue`() {
        fun hue(c: Color): Float {
            val max = maxOf(c.red, c.green, c.blue)
            val min = minOf(c.red, c.green, c.blue)
            val d = max - min
            if (d == 0f) return -1f
            val h = when (max) {
                c.red -> ((c.green - c.blue) / d) % 6f
                c.green -> (c.blue - c.red) / d + 2f
                else -> (c.red - c.green) / d + 4f
            } * 60f
            return if (h < 0) h + 360f else h
        }
        fun apart(a: Float, b: Float) = minOf(kotlin.math.abs(a - b), 360f - kotlin.math.abs(a - b))
        for (color in Palette.stageColors) {
            val h = hue(color)
            val saturation = (maxOf(color.red, color.green, color.blue) - minOf(color.red, color.green, color.blue)) / maxOf(color.red, color.green, color.blue)
            if (h < 0 || saturation < 0.2f) continue
            assertTrue(apart(h, hue(Palette.data)) >= 30f, "too close to data: $h")
            assertTrue(apart(h, hue(Palette.control)) >= 30f, "too close to control: $h")
        }
    }
}
