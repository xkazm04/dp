package io.github.xkazm04.dp.ui.common

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import io.github.xkazm04.dp.contract.plan.PlanTileHealthValue as Health
import io.github.xkazm04.dp.model.FeatureMark
import io.github.xkazm04.dp.model.Fill
import kotlin.math.ceil

/*
 * The drafting kit: the strokes every drawing of the plan shares (the sheet's canvas and the light table's paper). What a
 * mark means comes from [io.github.xkazm04.dp.model.Look]; this only draws it, in the caller's ink.
 */

/**
 * The stage as a fill pattern, the same under every lens: [base] under it all, then [m]'s fill in [ink] (a [fine] cell
 * drops the dashed flagged outline and the progress bar), crossed out when deprecated. [alpha] dims the whole mark; a
 * translucent [ink] dims the linework but not the progress bar.
 */
fun DrawScope.stageFill(r: Rect, m: FeatureMark, base: Color, ink: Color, fine: Boolean, alpha: Float = 1f) {
    drawRect(base, r.topLeft, r.size)
    clipRect(r.left, r.top, r.right, r.bottom) {
        when (m.fill) {
            Fill.SOLID -> drawRect(ink.copy(alpha = ink.alpha * 0.20f * alpha), r.topLeft, r.size)
            Fill.PARTIAL -> {
                drawRect(ink.copy(alpha = ink.alpha * 0.30f * alpha), r.topLeft, Size(r.width * m.share, r.height))
                if (!fine) drawRect(ink.copy(alpha = ink.alpha * 0.8f * alpha), r.topLeft, r.size, style = Stroke(1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 3f))))
            }
            Fill.CROSS_HATCH -> {
                hatch(r, if (fine) 4f else 7f, ink.copy(alpha = ink.alpha * 0.5f * alpha), 1f)
                hatch(r, if (fine) 4f else 7f, ink.copy(alpha = ink.alpha * 0.5f * alpha), -1f)
            }
            Fill.HATCH -> {
                hatch(r, if (fine) 4f else 9f, ink.copy(alpha = ink.alpha * 0.55f * alpha), 1f)
                if (!fine) drawRect(Palette.mint.copy(alpha = 0.9f * alpha), Offset(r.left, r.bottom - 4f), Size(r.width * m.share, 4f))
            }
            Fill.NONE -> Unit
        }
        if (m.crossed) {
            drawLine(ink.copy(alpha = ink.alpha * 0.6f * alpha), r.topLeft, r.bottomRight, 1.2f)
            drawLine(ink.copy(alpha = ink.alpha * 0.6f * alpha), Offset(r.right, r.top), Offset(r.left, r.bottom), 1.2f)
        }
    }
}

/** Diagonal hatching across [r] every [step] pixels, rising left to right when [dir] > 0. Draw it inside a clip. */
fun DrawScope.hatch(r: Rect, step: Float, color: Color, dir: Float) {
    var x = r.left - r.height
    while (x < r.right + r.height) {
        if (dir > 0) drawLine(color, Offset(x, r.bottom), Offset(x + r.height, r.top), 1f)
        else drawLine(color, Offset(x, r.top), Offset(x + r.height, r.bottom), 1f)
        x += step
    }
}

/**
 * Bad: a red revision cloud around the feature. Watch: two amber ticks in its top right corner. [k] scales the marks
 * for a drawing seen from further away (the table's paper).
 */
fun DrawScope.healthMark(r: Rect, h: Health, k: Float = 1f) {
    when (h) {
        Health.BAD -> drawPath(cloud(r.grow(4f * k), 9f * k), Palette.red, style = Stroke(1.8f * k))
        Health.WATCH -> {
            drawLine(Palette.amber, Offset(r.right - 16f * k, r.top + 4f * k), Offset(r.right - 12f * k, r.top + 14f * k), 2.4f * k)
            drawLine(Palette.amber, Offset(r.right - 9f * k, r.top + 4f * k), Offset(r.right - 5f * k, r.top + 14f * k), 2.4f * k)
        }
        else -> Unit
    }
}

/**
 * Baseline compare: a mint chevron pointing up on what got better since the baseline, a red one pointing down on what
 * got worse. In a [fine] cell it sits at the bottom of the cell; on a fixture, in its bottom right corner.
 */
fun DrawScope.changeMark(dir: Int, r: Rect, fine: Boolean) {
    if (dir == 0) return
    val c = if (dir > 0) Palette.mint else Palette.red
    val w = if (fine) 7f else 11f
    val cx = if (fine) r.center.x else r.right - w - 6f
    val cy = if (fine) r.bottom - w else r.bottom - w - 6f
    val tip = Offset(cx, cy - dir * w * 0.5f)
    val path = Path().apply {
        moveTo(cx - w, cy + dir * w * 0.5f); lineTo(tip.x, tip.y); lineTo(cx + w, cy + dir * w * 0.5f)
    }
    drawPath(path, c, style = Stroke(if (fine) 2f else 2.6f))
}

/** A scalloped outline: arcs bulging out along every side, like a reviewer's cloud on a drawing. */
fun cloud(r: Rect, bump: Float): Path = Path().apply {
    moveTo(r.left, r.top)
    fun side(x0: Float, y0: Float, x1: Float, y1: Float, nx: Float, ny: Float) {
        val len = kotlin.math.hypot(x1 - x0, y1 - y0)
        val n = (len / (bump * 2f)).toInt().coerceAtLeast(1)
        for (i in 0 until n) {
            val a = i / n.toFloat(); val b = (i + 1) / n.toFloat(); val m = (a + b) / 2f
            quadraticTo(x0 + (x1 - x0) * m + nx * bump, y0 + (y1 - y0) * m + ny * bump, x0 + (x1 - x0) * b, y0 + (y1 - y0) * b)
        }
    }
    side(r.left, r.top, r.right, r.top, 0f, -1f)
    side(r.right, r.top, r.right, r.bottom, 1f, 0f)
    side(r.right, r.bottom, r.left, r.bottom, 0f, 1f)
    side(r.left, r.bottom, r.left, r.top, -1f, 0f)
    close()
}

/**
 * The drafting grid over the plan-unit rectangle [left], [top], [right], [bottom]: [fine] lines every 40 plan units,
 * [bold] ones (of width [boldWidth]) every 200. [sx] and [sy] take plan units to pixels.
 */
fun DrawScope.draftingGrid(
    left: Double, top: Double, right: Double, bottom: Double,
    sx: (Double) -> Float, sy: (Double) -> Float,
    fine: Color, bold: Color, boldWidth: Float,
) {
    var u = ceil(minOf(left, top) / GRID) * GRID
    while (u <= maxOf(right, bottom)) {
        val major = Math.floorMod(Math.round(u), 200L) == 0L
        val c = if (major) bold else fine
        val w = if (major) boldWidth else 1f
        if (u >= left && u <= right) { val x = sx(u); drawLine(c, Offset(x, sy(top)), Offset(x, sy(bottom)), w) }
        if (u >= top && u <= bottom) { val y = sy(u); drawLine(c, Offset(sx(left), y), Offset(sx(right), y), w) }
        u += GRID
    }
}

private const val GRID = 40.0

/**
 * A scale bar from [origin]: [blocks] cells of [unit] pixels each, [height] tall, alternately filled and outlined in
 * [color]. The caller labels it.
 */
fun DrawScope.scaleBar(origin: Offset, unit: Float, blocks: Int, color: Color, height: Float = 10f) {
    for (k in 0 until blocks) {
        val cell = Rect(origin.x + k * unit, origin.y, origin.x + (k + 1) * unit, origin.y + height)
        if (k % 2 == 0) drawRect(color, cell.topLeft, cell.size) else drawRect(color, cell.topLeft, cell.size, style = Stroke(1.2f))
    }
}
