package io.github.xkazm04.dp.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.xkazm04.dp.contract.bake.LensGlyph

/**
 * A lens's mark, drawn as line work in a square of side [size] around [center]. [heavy] draws a thicker line, for a
 * bad reading, so trouble reads by weight as well as by colour.
 */
fun DrawScope.lensGlyph(glyph: LensGlyph, center: Offset, size: Float, color: Color, heavy: Boolean = false) {
    val s = size / 2f
    val w = (size * if (heavy) 0.16f else 0.10f).coerceAtLeast(1f)
    val stroke = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun p(x: Float, y: Float) = Offset(center.x + x * s, center.y + y * s)
    fun poly(pts: List<Offset>) = drawPath(Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }, color, style = stroke)
    when (glyph) {
        LensGlyph.PLAN -> {
            drawRect(color, p(-0.8f, -0.8f), Size(1.6f * s, 1.6f * s), style = stroke)
            poly(listOf(p(-0.8f, 0.1f), p(0.1f, 0.1f), p(0.1f, -0.8f)))
        }
        LensGlyph.BARS -> {
            poly(listOf(p(-0.6f, 0.8f), p(-0.6f, 0.2f)))
            poly(listOf(p(0f, 0.8f), p(0f, -0.3f)))
            poly(listOf(p(0.6f, 0.8f), p(0.6f, -0.8f)))
        }
        LensGlyph.SET_SQUARE -> {
            poly(listOf(p(-0.8f, -0.8f), p(-0.8f, 0.8f), p(0.8f, 0.8f), p(-0.8f, -0.8f)))
            poly(listOf(p(-0.45f, 0.1f), p(-0.45f, 0.45f), p(-0.1f, 0.45f), p(-0.45f, 0.1f)))
        }
        LensGlyph.BRACKETS -> {
            poly(listOf(p(-0.3f, -0.8f), p(-0.8f, 0f), p(-0.3f, 0.8f)))
            poly(listOf(p(0.3f, -0.8f), p(0.8f, 0f), p(0.3f, 0.8f)))
        }
        LensGlyph.PULSE -> poly(listOf(p(-0.9f, 0.1f), p(-0.45f, 0.1f), p(-0.2f, -0.7f), p(0.15f, 0.7f), p(0.4f, 0.1f), p(0.9f, 0.1f)))
        LensGlyph.PADLOCK -> {
            drawRect(color, p(-0.7f, -0.1f), Size(1.4f * s, 0.95f * s), style = stroke)
            drawArc(color, 180f, 180f, false, p(-0.42f, -0.85f), Size(0.84f * s, 1.3f * s), style = stroke)
        }
        LensGlyph.CHECK -> poly(listOf(p(-0.75f, 0.05f), p(-0.2f, 0.6f), p(0.8f, -0.6f)))
        LensGlyph.STOPWATCH -> {
            drawCircle(color, 0.65f * s, p(0f, 0.15f), style = stroke)
            poly(listOf(p(0f, -0.5f), p(0f, -0.85f)))
            poly(listOf(p(-0.25f, -0.85f), p(0.25f, -0.85f)))
            poly(listOf(p(0f, 0.15f), p(0.3f, -0.15f)))
        }
        LensGlyph.COIN -> {
            drawCircle(color, 0.8f * s, center, style = stroke)
            drawCircle(color, 0.4f * s, center, style = stroke)
        }
    }
}

/** The glyph as a small composable, for buttons and cards. */
@Composable
fun LensGlyphIcon(glyph: LensGlyph, color: Color, size: Dp = 18.dp, heavy: Boolean = false) {
    Canvas(Modifier.size(size)) { lensGlyph(glyph, center, this.size.minDimension, color, heavy) }
}

/** A rectangle grown by [d] on every side. */
fun Rect.grow(d: Float) = Rect(left - d, top - d, right + d, bottom + d)
