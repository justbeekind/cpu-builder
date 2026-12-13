package edu.uconn.cpubuilder.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Palette {
    val bgChrome = Color(0xFF07090E)
    val bgWindow = Color(0xFF0A0D14)
    val bgPanel = Color(0xFF0D1119)
    val bgBoard = Color(0xFF0B0F17)
    val bgWell = Color(0xFF080B11)
    val bgReadout = Color(0xFF05070B)
    val bgControl = Color(0xFF121824)
    val bgControlHover = Color(0xFF1E2839)
    val bgPart = Color(0xFF1A2130)
    val bgCurrent = Color(0xFF12233A)
    val line = Color(0xFF232B3A)
    val lineStrong = Color(0xFF323C4F)
    val lineFrame = Color(0xFF3A4458)
    val cornerMark = Color(0xFF9FB0CC)
    val gridMinor = Color(0xFF10151F)
    val gridMajor = Color(0xFF151B28)
    val text = Color(0xFFDFE5EF)
    val textSoft = Color(0xFFB9C2D2)
    val textDim = Color(0xFF8D97A9)
    val textGutter = Color(0xFF8590A3)
    val textDisabled = Color(0xFF758299)
    val data = Color(0xFF3B9EEA)
    val dataText = Color(0xFF5FB4F5)
    val control = Color(0xFFF0A63A)
    val onData = Color(0xFF06101C)
    val glyphStroke = Color(0xFF6B7A95)
    val glyphFill = Color(0xFF1B2231)
    val glyphStrokeDimmed = glyphStroke.copy(alpha = 0.5f)
    val wireIdle = Color(0xFF3A4458)
    val valid = Color(0xFF4FD08A)
    val invalid = Color(0xFFF26D6D)
    val selected = Color(0xFFDFE5EF)

    val bgScrim = bgChrome.copy(alpha = 0.7f)
    val dataWash = data.copy(alpha = 0.14f)
    val controlWash = control.copy(alpha = 0.18f)

    /** The brighter stage colour used for stage names in the pipeline summary line. Neither blue (data) nor orange (control). */
    val stageColors = listOf(
        Color(0xFFA58BF0),
        Color(0xFF3FD1B0),
        Color(0xFFE86FB5),
        Color(0xFFA8D34A),
        Color(0xFFA9B4C6),
    )

    /** One quiet tint per stage (IF, ID, EX, MEM, WB) for the pipeline diagram; stage names sit on them in [text]. */
    val stageTints = stageColors.map { it.copy(alpha = 0.3f) }
}

val BoardFont = FontFamily(
    Font(resource = "font/IBMPlexMono-Regular.ttf", weight = FontWeight.Normal),
    Font(resource = "font/IBMPlexMono-Medium.ttf", weight = FontWeight.Medium),
    Font(resource = "font/IBMPlexMono-SemiBold.ttf", weight = FontWeight.SemiBold),
)

/** The type scale. Every style already carries [BoardFont]; screens pick a role and never set a size or family themselves. */
object Type {
    /** Section labels, drawn uppercase with 0.10 em tracking. */
    val label = TextStyle(fontFamily = BoardFont, fontSize = 10.5.sp, letterSpacing = (10.5 * 0.10).sp)

    /** Status strip, small notes, secondary lines. */
    val caption = TextStyle(fontFamily = BoardFont, fontSize = 11.5.sp)

    /** Two or three lines of small explanatory text. */
    val note = caption.copy(lineHeight = 16.sp)

    /** Button labels, list rows, tabs. */
    val control = TextStyle(fontFamily = BoardFont, fontSize = 11.5.sp)
    val controlStrong = control.copy(fontWeight = FontWeight.SemiBold)

    /** Editor, listing, registers, table cells. */
    val body = TextStyle(fontFamily = BoardFont, fontSize = 12.sp)
    val bodyStrong = body.copy(fontWeight = FontWeight.SemiBold)

    /** Register rows keep their 18 sp rhythm. */
    val bodyRow = body.copy(lineHeight = 18.sp)

    /** Body copy that wraps over several lines. */
    val prose = body.copy(lineHeight = 19.sp)

    val editor = prose.copy(lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))

    /** The window title, drawn uppercase with 0.08 em tracking. */
    val title = TextStyle(fontFamily = BoardFont, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (12.5 * 0.08).sp)

    /** The cycle value and similar readouts. */
    val value = TextStyle(fontFamily = BoardFont, fontSize = 13.sp, fontWeight = FontWeight.Medium)

    /** Card titles. */
    val heading = TextStyle(fontFamily = BoardFont, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)

    /** Reserved for the results title. */
    val display = TextStyle(fontFamily = BoardFont, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
}

/** The three corner radii of the look: readouts and wells, value tags and cards, controls. */
enum class Corner(val radius: Dp) {
    Well(2.dp),
    Tag(3.dp),
    Control(4.dp);

    val shape = RoundedCornerShape(radius)
}
