package io.github.xkazm04.dp

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import io.github.xkazm04.dp.ui.common.Theme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaletteTest {
    /** Palette.kt is the one source of colour: no other file writes one down. */
    @Test
    fun noColourIsWrittenOutsideThePalette() {
        val literal = Regex("""0x[0-9A-Fa-f]{8}\b|\bColor\.(White|Black|Gray|DarkGray|LightGray|Red|Green|Blue|Yellow|Cyan|Magenta)\b|Color4?\(\s*\d|Color\.a?rgb\((255, *)?+\(?\d+ *[,*]|parseColor""")
        val root = File("src/main/java").also { assertTrue("run from the app module", it.isDirectory) }
        val found = root.walk().filter { it.extension == "kt" && it.name != "Palette.kt" && "contract" !in it.path.split(File.separatorChar) }
            .flatMap { f -> f.readLines().mapIndexedNotNull { i, l -> if (literal.containsMatchIn(l)) "${f.name}:${i + 1} ${l.trim()}" else null } }
            .toList()
        assertEquals("colours outside Palette.kt", emptyList<String>(), found)
    }

    /** Text reads in every theme, on every ground it is set on. */
    @Test
    fun textReadsOnEveryGround() {
        val low = Theme.entries.flatMap { t ->
            val c = t.colors
            val text = mapOf("inkHi" to c.inkHi, "ink" to c.ink, "ink2" to c.ink2, "accent" to c.accent, "mint" to c.mint, "amber" to c.amber, "redText" to c.redText)
            val grounds = mapOf("paper" to c.paper, "paperHi" to c.paperHi, "paperLo" to c.paperLo, "labelPlate" to c.labelPlate, "panel" to c.panel.copy(alpha = 1f), "panelHi" to c.panelHi.copy(alpha = 1f))
            val onTable = mapOf("tableInk" to c.tableInk, "tableInk2" to c.tableInk2)
            val table = mapOf("tablePaper" to c.tablePaper, "tablePaperLo" to c.tablePaperLo)
            pairs(text, grounds) + pairs(onTable, table) + listOf(Triple("onAmber", "amber", contrast(c.onAmber, c.amber)))
        }.filter { it.third < 4.0f }
        assertEquals("text too faint to read", emptyList<Any>(), low)
    }

    private fun pairs(text: Map<String, Color>, grounds: Map<String, Color>) =
        text.flatMap { (t, tc) -> grounds.map { (g, gc) -> Triple(t, g, contrast(tc.compositeOver(gc), gc)) } }

    private fun contrast(a: Color, b: Color): Float {
        val (x, y) = a.luminance() to b.luminance()
        return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
    }
}
