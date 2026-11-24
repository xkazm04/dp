package io.github.xkazm04.dp.ui.common

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Text
import io.github.xkazm04.dp.state.GlimLine
import io.github.xkazm04.dp.state.Mood

/**
 * Glim, drawn as the head of a drafting lamp: the one warm light in the scene. Its light says what it is doing:
 * a steady glow at rest, a beam sweeping round while it reads the site, a slow breath while it talks, and a red pulse
 * when it warns.
 */
@Composable
fun GlimLamp(mood: Mood, size: Dp = 44.dp) {
    val t = rememberInfiniteTransition(label = "glim")
    val breath by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "breath")
    val turn by t.animateFloat(0f, 360f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "turn")
    val ring by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "ring")
    Canvas(Modifier.size(size).semantics { contentDescription = "Glim, ${mood.name.lowercase()}" }) {
        val r = this.size.minDimension / 2f
        val warm = if (mood == Mood.ALERT) Palette.red else Palette.amber
        val halo = when (mood) {
            Mood.IDLE -> 0.45f
            Mood.SCANNING -> 0.5f
            Mood.SPEAKING -> 0.45f + 0.3f * breath
            Mood.ALERT -> 0.55f + 0.3f * breath
        }
        drawCircle(Brush.radialGradient(listOf(warm.copy(alpha = halo), Color.Transparent), center, r), r, center)
        if (mood == Mood.ALERT) drawCircle(Palette.red.copy(alpha = 0.8f * (1f - ring)), r * (0.45f + 0.5f * ring), center, style = Stroke(1.6f))
        if (mood == Mood.SCANNING) {
            drawArc(Palette.scan, turn, 70f, false, Offset(center.x - r * 0.72f, center.y - r * 0.72f), Size(r * 1.44f, r * 1.44f), style = Stroke(r * 0.1f, cap = StrokeCap.Round))
        }
        // The shade: a lit rim over the bulb.
        drawArc(Palette.glassEdge.copy(alpha = 0.8f), 200f, 140f, false, Offset(center.x - r * 0.56f, center.y - r * 0.56f), Size(r * 1.12f, r * 1.12f), style = Stroke(r * 0.08f, cap = StrokeCap.Round))
        drawCircle(warm, r * 0.4f, center)
        drawCircle(Color(0xFFFFF1D6), r * (0.16f + if (mood == Mood.SPEAKING) 0.04f * breath else 0f), center)
    }
}

/**
 * The lamp with its latest line beside it. The line fades over when Glim says something new, and is announced to
 * accessibility as it changes.
 */
@Composable
fun GlimCaption(line: GlimLine, modifier: Modifier = Modifier, lamp: Dp = 40.dp, textSize: TextUnit = 16.sp) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        GlimLamp(line.mood, lamp)
        Spacer(Modifier.width(12.dp))
        AnimatedContent(line, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) }, label = "glim-line") { l ->
            Text(
                l.text,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                fontSize = textSize,
                fontFamily = Type.sans,
                fontWeight = FontWeight.Medium,
                color = if (l.mood == Mood.ALERT) Palette.redText else Palette.inkHi,
                maxLines = 2,
            )
        }
    }
}
