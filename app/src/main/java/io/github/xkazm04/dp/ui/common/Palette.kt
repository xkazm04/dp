package io.github.xkazm04.dp.ui.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import io.github.xkazm04.dp.contract.plan.PlanTileHealthValue as Health
import com.pico.spatial.core.math.Color4

/** One palette for sheet and table. A lens changes marks and heights, never the theme. */
object Palette {
    val ink = Color(0xFFF2F3F5)
    val inkQuiet = Color(0xFFA9ADB8)
    val paper = Color(0xFF15171C)
    val wingEdge = Color(0xFF4A4F5C)
    val roomFill = Color(0xFF262A33)
    val accent = Color(0xFF6CB4FF)
    val scan = Color(0xFF7CF0D2)
    val pin = Color(0xFFFFD166)

    val bad = Color(0xFFE5484D)
    val watch = Color(0xFFF5A524)
    val good = Color(0xFF3FB68B)
    val unmeasured = Color(0xFF6E7280)
    val na = Color(0xFF3A3D45)

    fun health(h: Health): Color =
        when (h) {
            Health.BAD -> bad
            Health.WATCH -> watch
            Health.GOOD -> good
            Health.UNMEASURED -> unmeasured
            Health.NA -> na
        }

    /** A room's fill: neutral when calm, toward red as more of its features are in trouble. */
    fun trouble(count: Int, max: Int): Color {
        if (count <= 0) return lerp(roomFill, good, 0.25f)
        val t = (count.toFloat() / max).coerceIn(0f, 1f)
        return if (t < 0.5f) lerp(watch, bad, t * 2f).copy(alpha = 0.55f + t * 0.4f) else bad.copy(alpha = 0.55f + t * 0.4f)
    }

    fun Color.toColor4(): Color4 = Color4(red, green, blue, alpha)
}
