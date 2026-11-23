package io.github.xkazm04.dp.ui.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.pico.spatial.core.math.Color4
import io.github.xkazm04.dp.R
import io.github.xkazm04.dp.contract.plan.PlanTileHealthValue as Health

/**
 * The blueprint look, for sheet, card, stage and table alike: light ink on navy paper, glass rooms with lit edges.
 * Colour carries meaning only where something needs attention: red for bad, amber for watch and for findings, mint for
 * what is recommended or done. A lens changes marks and heights, never the theme.
 */
object Palette {
    // Paper: the drawing's ground, darkest at the edges.
    val paper = Color(0xFF0B2346)
    val paperHi = Color(0xFF173F78)
    val paperLo = Color(0xFF06142C)

    // Ink: lines and text, in four strengths.
    val inkHi = Color(0xFFFFFFFF)
    val ink = Color(0xFFE2F0FF)
    val ink2 = ink.copy(alpha = 0.74f)
    val ink3 = ink.copy(alpha = 0.40f)
    val ink4 = ink.copy(alpha = 0.16f)

    // Light: the lit edges of glass, the grid, the plates labels sit on.
    val glow = Color(0xFF5CCBFF)
    val glassEdge = Color(0xFFC8EEFF)
    val grid = Color(0xFF8FD8FF)
    val labelPlate = Color(0xFF0C2B50)
    val tileBase = Color(0x4D031228)
    val card = Color(0xF50A2142)

    // Attention.
    val accent = Color(0xFF86DCFF)
    val mint = Color(0xFF74EEC6)
    val amber = Color(0xFFFFC05C)
    val red = Color(0xFFFF6F5C)
    val redText = Color(0xFFFF9C8E)
    val redMark = Color(0xFFE0362B)

    val scan = mint
    val pin = amber

    /** The colour a health reading's mark takes. Good reads as plain ink: only trouble is coloured. */
    fun mark(h: Health): Color =
        when (h) {
            Health.BAD -> redMark
            Health.WATCH -> amber
            Health.GOOD -> ink.copy(alpha = 0.82f)
            Health.UNMEASURED -> ink.copy(alpha = 0.30f)
            Health.NA -> ink.copy(alpha = 0.30f)
        }

    /** A lens accent from its manifest ("#RRGGBB"). */
    fun accentOf(hex: String): Color = Color(0xFF000000 or hex.removePrefix("#").toLong(16))

    fun Color.toColor4(): Color4 = Color4(red, green, blue, alpha)
}

/** Type: a condensed sans for names and text, a mono for codes, counts and small capitals. Both OFL; licences ship in assets/licenses. */
object Type {
    val sans = FontFamily(
        Font(R.font.barlow_regular, FontWeight.Normal),
        Font(R.font.barlow_medium, FontWeight.Medium),
        Font(R.font.barlow_semibold, FontWeight.SemiBold),
    )
    val mono = FontFamily(
        Font(R.font.dmmono_regular, FontWeight.Normal),
        Font(R.font.dmmono_medium, FontWeight.Medium),
    )
}
