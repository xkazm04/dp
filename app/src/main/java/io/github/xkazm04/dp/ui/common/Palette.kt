package io.github.xkazm04.dp.ui.common

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.pico.spatial.core.math.Color4
import io.github.xkazm04.dp.R
import io.github.xkazm04.dp.contract.plan.PlanTileHealthValue as Health

/*
 * Every colour the app draws is in this file, and nowhere else (PaletteTest checks). To try a new palette, add a [Theme]
 * with its own [Colors]: the compiler asks for every role. Code names a role and never asks which theme is on.
 */

/** One complete palette. No role has a default, so no theme can leave one out. */
class Colors(
    // Paper: the ground of the sheet and the cards, lightest in the middle.
    val paper: Color,
    val paperHi: Color,
    val paperLo: Color,
    // Ink: lines and text, strongest first.
    val inkHi: Color,
    val ink: Color,
    val ink2: Color,
    val ink3: Color,
    val ink4: Color,
    // Lit edges, the grid, and the plates and panels things sit on.
    val glow: Color,
    val glassEdge: Color,
    val gridFine: Color,
    val gridBold: Color,
    val labelPlate: Color,
    val tileBase: Color,
    val panel: Color,
    val panelHi: Color,
    // Attention: the only colours that carry meaning. Each also reads as text on the paper.
    val accent: Color,
    val mint: Color,
    val amber: Color,
    val onAmber: Color,
    val red: Color,
    val redText: Color,
    val redMark: Color,
    /** Not measured, or not applicable. */
    val markNone: Color,
    /** Glim's lamp where it is drawn rather than lit. */
    val lampGlow: Color,
    // The light table's sheet of drafting paper, lit from below.
    val tablePaper: Color,
    val tablePaperHi: Color,
    val tablePaperLo: Color,
    val tableBlank: Color,
    val tableLine: Color,
    val tableGlow: Color,
    val tableInk: Color,
    val tableInk2: Color,
    // The glass model standing on it, and its pins.
    val rim: Color,
    val edge: Color,
    val glass: Color,
    val scanCore: Color,
    val pinStem: Color,
    val pinBead: Color,
    val pinHalo: Color,
    /**
     * True where glows are added light, as on dark paper. Added light vanishes on light paper, so there a glow is a
     * see-through tint of the same colour.
     */
    val glowAdds: Boolean,
)

/** The palettes to choose from, in the order the sheet's theme button steps through them. */
enum class Theme(val label: String, val colors: Colors) {
    /** Light ink on navy paper: the blueprint. */
    NAVY("Navy", Colors(
        paper = Color(0xFF0B2346), paperHi = Color(0xFF173F78), paperLo = Color(0xFF06142C),
        inkHi = Color(0xFFFFFFFF), ink = Color(0xFFE2F0FF), ink2 = Color(0xBDE2F0FF), ink3 = Color(0x66E2F0FF), ink4 = Color(0x29E2F0FF),
        glow = Color(0xFF5CCBFF), glassEdge = Color(0xFFC8EEFF), gridFine = Color(0x0F8FD8FF), gridBold = Color(0x1CC8EEFF), labelPlate = Color(0xFF0C2B50), tileBase = Color(0x4D031228), panel = Color(0xEE07142C), panelHi = Color(0xF00E2148),
        accent = Color(0xFF86DCFF), mint = Color(0xFF74EEC6), amber = Color(0xFFFFC05C), onAmber = Color(0xFF2B1D05), red = Color(0xFFFF6F5C), redText = Color(0xFFFF9C8E), redMark = Color(0xFFE0362B), markNone = Color(0x4DE2F0FF), lampGlow = Color(0xFFFFC05C),
        tablePaper = Color(0xFF1B57B4), tablePaperHi = Color(0xFF2F78D8), tablePaperLo = Color(0xFF113D86), tableBlank = Color(0xFF0B2A55), tableLine = Color(0xFFBFE6FF), tableGlow = Color(0xFF6FD3FF), tableInk = Color(0xFFE9F6FF), tableInk2 = Color(0xFFA8CDEB),
        rim = Color(0xFFF4FAFF), edge = Color(0xFFC8ECFF), glass = Color(0xFF6FD3FF), scanCore = Color(0xFFE6FFF6), pinStem = Color(0xFFFFD9A0), pinBead = Color(0xFFFFE9B8), pinHalo = Color(0xFFFFD98A),
        glowAdds = true,
    )),
    /** Blue ink on white paper. */
    WHITE("White", Colors(
        paper = Color(0xFFF4F7FB), paperHi = Color(0xFFFFFFFF), paperLo = Color(0xFFE3E9F1),
        inkHi = Color(0xFF06204A), ink = Color(0xFF0F3470), ink2 = Color(0xD10F3470), ink3 = Color(0x9E0F3470), ink4 = Color(0x400F3470),
        glow = Color(0xFF3D8FD6), glassEdge = Color(0xFF1B57B4), gridFine = Color(0x242F78D8), gridBold = Color(0x3D1B57B4), labelPlate = Color(0xFFFFFFFF), tileBase = Color(0x14103A7A), panel = Color(0xF2EDF2F8), panelHi = Color(0xF5FFFFFF),
        accent = Color(0xFF0B5FA8), mint = Color(0xFF0A6B4D), amber = Color(0xFF8A4B00), onAmber = Color(0xFFFFFFFF), red = Color(0xFFC8321F), redText = Color(0xFFB3261A), redMark = Color(0xFFD02A1E), markNone = Color(0x9E0F3470), lampGlow = Color(0xFFE08A1E),
        tablePaper = Color(0xFFEDF3FA), tablePaperHi = Color(0xFFFFFFFF), tablePaperLo = Color(0xFFD6E0EC), tableBlank = Color(0xFFE3E9F1), tableLine = Color(0xFF1B57B4), tableGlow = Color(0xFF5B9BE0), tableInk = Color(0xFF0B2F66), tableInk2 = Color(0xFF3A5F96),
        rim = Color(0xFFF4FAFF), edge = Color(0xFF1B57B4), glass = Color(0xFF2F78D8), scanCore = Color(0xFF0A6B4D), pinStem = Color(0xFF8A4B00), pinBead = Color(0xFFB86400), pinHalo = Color(0xFFE08A1E),
        glowAdds = false,
    )),
    /** Deep blue ink on gray tracing paper. */
    VELLUM("Vellum", Colors(
        paper = Color(0xFFCDD4DD), paperHi = Color(0xFFDCE2E9), paperLo = Color(0xFFBCC5D0),
        inkHi = Color(0xFF041B40), ink = Color(0xFF0A2A5E), ink2 = Color(0xDB0A2A5E), ink3 = Color(0xB30A2A5E), ink4 = Color(0x4D0A2A5E),
        glow = Color(0xFF2F78B8), glassEdge = Color(0xFF164A94), gridFine = Color(0x2E1F5CA8), gridBold = Color(0x4D164A94), labelPlate = Color(0xFFDCE2E9), tileBase = Color(0x1F0A2A5E), panel = Color(0xF2C6CED8), panelHi = Color(0xF5DCE2E9),
        accent = Color(0xFF084A88), mint = Color(0xFF07523A), amber = Color(0xFF6B3900), onAmber = Color(0xFFFFFFFF), red = Color(0xFFA82818), redText = Color(0xFF8F1C12), redMark = Color(0xFF941A10), markNone = Color(0xB30A2A5E), lampGlow = Color(0xFFC07010),
        tablePaper = Color(0xFFB4BFCC), tablePaperHi = Color(0xFFC9D2DD), tablePaperLo = Color(0xFF9DAAB9), tableBlank = Color(0xFFA8B4C2), tableLine = Color(0xFF164A94), tableGlow = Color(0xFF4A86C4), tableInk = Color(0xFF08264F), tableInk2 = Color(0xFF1B3762),
        rim = Color(0xFFF4FAFF), edge = Color(0xFF164A94), glass = Color(0xFF1F5CA8), scanCore = Color(0xFF07523A), pinStem = Color(0xFF6B3900), pinBead = Color(0xFF8F4C00), pinHalo = Color(0xFFC07010),
        glowAdds = false,
    )),
    /** Indigo ink on warm white paper. */
    WARM("Warm", Colors(
        paper = Color(0xFFF7F1E6), paperHi = Color(0xFFFDFAF3), paperLo = Color(0xFFEADFCC),
        inkHi = Color(0xFF1A1950), ink = Color(0xFF2B2A72), ink2 = Color(0xD12B2A72), ink3 = Color(0x9E2B2A72), ink4 = Color(0x402B2A72),
        glow = Color(0xFF6C70D0), glassEdge = Color(0xFF4347A8), gridFine = Color(0x245A5EC0), gridBold = Color(0x3D4347A8), labelPlate = Color(0xFFFDFAF3), tileBase = Color(0x142B2A72), panel = Color(0xF2F2EADB), panelHi = Color(0xF5FDFAF3),
        accent = Color(0xFF3F43B0), mint = Color(0xFF0A664A), amber = Color(0xFF864700), onAmber = Color(0xFFFFFFFF), red = Color(0xFFC0301E), redText = Color(0xFFAD2418), redMark = Color(0xFFC82C1E), markNone = Color(0x9E2B2A72), lampGlow = Color(0xFFD88420),
        tablePaper = Color(0xFFF6EEDF), tablePaperHi = Color(0xFFFFFBF2), tablePaperLo = Color(0xFFE6D9C2), tableBlank = Color(0xFFEADFCC), tableLine = Color(0xFF4347A8), tableGlow = Color(0xFF8488DC), tableInk = Color(0xFF25246A), tableInk2 = Color(0xFF504F94),
        rim = Color(0xFFFFF8EA), edge = Color(0xFF4347A8), glass = Color(0xFF5A5EC0), scanCore = Color(0xFF0A664A), pinStem = Color(0xFF864700), pinBead = Color(0xFFB05E00), pinHalo = Color(0xFFD88420),
        glowAdds = false,
    )),
}

/**
 * The colours in use, for sheet, card, stage and table alike. Colour carries meaning only where something needs attention:
 * red for bad, amber for watch and for findings, mint for what is recommended or done. A lens changes marks and heights,
 * never the theme.
 *
 * Reading a role in a composable or a Canvas follows the theme by itself. A 3D material keeps the colour it was made with,
 * so a scene is rebuilt when [theme] changes.
 */
object Palette {
    var theme by mutableStateOf(Theme.NAVY)
        private set

    private val c get() = theme.colors

    val paper: Color get() = c.paper
    val paperHi: Color get() = c.paperHi
    val paperLo: Color get() = c.paperLo
    val inkHi: Color get() = c.inkHi
    val ink: Color get() = c.ink
    val ink2: Color get() = c.ink2
    val ink3: Color get() = c.ink3
    val ink4: Color get() = c.ink4
    val glow: Color get() = c.glow
    val glassEdge: Color get() = c.glassEdge
    val gridFine: Color get() = c.gridFine
    val gridBold: Color get() = c.gridBold
    val labelPlate: Color get() = c.labelPlate
    val tileBase: Color get() = c.tileBase
    val panel: Color get() = c.panel
    val panelHi: Color get() = c.panelHi
    val accent: Color get() = c.accent
    val mint: Color get() = c.mint
    val amber: Color get() = c.amber
    val onAmber: Color get() = c.onAmber
    val red: Color get() = c.red
    val redText: Color get() = c.redText
    val redMark: Color get() = c.redMark
    val markNone: Color get() = c.markNone
    val lampGlow: Color get() = c.lampGlow
    val tablePaper: Color get() = c.tablePaper
    val tablePaperHi: Color get() = c.tablePaperHi
    val tablePaperLo: Color get() = c.tablePaperLo
    val tableBlank: Color get() = c.tableBlank
    val tableLine: Color get() = c.tableLine
    val tableGlow: Color get() = c.tableGlow
    val tableInk: Color get() = c.tableInk
    val tableInk2: Color get() = c.tableInk2
    val rim: Color get() = c.rim
    val edge: Color get() = c.edge
    val glass: Color get() = c.glass
    val scanCore: Color get() = c.scanCore
    val pinStem: Color get() = c.pinStem
    val pinBead: Color get() = c.pinBead
    val pinHalo: Color get() = c.pinHalo
    val glowAdds: Boolean get() = c.glowAdds

    val scan: Color get() = mint

    /** Changes the theme everywhere at once and remembers it for the next launch. */
    fun choose(context: Context, next: Theme) {
        theme = next
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(THEME, next.name).apply()
    }

    /** Brings back the theme chosen last. Called before anything is drawn, so no window opens in the wrong one. */
    fun restore(context: Context) {
        val name = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(THEME, null)
        theme = Theme.entries.firstOrNull { it.name == name } ?: Theme.NAVY
    }

    /** The colour a health reading's mark takes. Good reads as plain ink: only trouble is coloured. */
    fun mark(h: Health): Color =
        when (h) {
            Health.BAD -> redMark
            Health.WATCH -> amber
            Health.GOOD -> ink.copy(alpha = 0.82f)
            Health.UNMEASURED -> markNone
            Health.NA -> markNone
        }

    fun Color.toColor4(): Color4 = Color4(red, green, blue, alpha)

    private const val PREFS = "dp"
    private const val THEME = "theme"
}

/**
 * Colours no theme changes: the night studio and its lamps, Glim's own light, the paper tags, the table's dark body, and
 * text that floats with no plate behind it, over whatever the room holds.
 */
object Fixed {
    /** A texture drawn in its own colours. */
    val untinted = Color(0xFFFFFFFF)

    // Text in the air.
    val air = Color(0xFFFFFFFF)
    val air2 = Color(0xBDE2F0FF)

    // The studio.
    val keyLight = Color(0xFFBFD8FF)
    val pendant = Color(0xFFFFB866)
    val pendantCone = Color(0xFFFFB45C)
    val deskLamp = Color(0xFFFFC27A)
    val lampWash = Color(0xFFFFA64D)
    val lightBox = Color(0xFF8CCBFF)
    val spill = Color(0xFF3C78BE)
    val dustCool = Color(0xFF3A4A5E)
    val dustWarm = Color(0xFF6A5A44)
    val post = Color(0xFF0B1220)
    val postEdge = Color(0xFF2A3A55)
    val tableBody = Color(0xFF050B18)

    // Glim's lamp.
    val bulb = Color(0xFFFFF1D6)
    val lampIdle = Color(0xFFFFB45A)
    val lampScanning = Color(0xFFD9F4FF)
    val lampAlert = Color(0xFFFF6F5C)

    // Paper tags.
    val tagPaper = Color(0xFFF6F1E4)
    val tagEdge = Color(0xFFB9A57E)
    val tagInk = Color(0xFF2B2417)
    val tagRisk = Color(0xFFC8321F)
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
