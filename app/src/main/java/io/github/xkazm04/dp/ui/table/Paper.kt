package io.github.xkazm04.dp.ui.table

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.xkazm04.dp.contract.bake.Change
import io.github.xkazm04.dp.contract.bake.FeatureStage
import io.github.xkazm04.dp.contract.bake.Snapshot
import io.github.xkazm04.dp.contract.plan.PlanTileHealthValue as Health
import io.github.xkazm04.dp.model.FeatureMark
import io.github.xkazm04.dp.model.Look
import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.model.paperKey
import io.github.xkazm04.dp.model.Verdict
import io.github.xkazm04.dp.ui.common.Palette
import io.github.xkazm04.dp.ui.common.Type
import kotlin.math.cos
import kotlin.math.sin

/**
 * The blueprint paper that lies on the light table: the site drawn in luminous linework, as a texture. Wings as double
 * walls with their names, rooms as outlines, every feature as a small fixture footprint carrying its stage and its
 * health mark, a drafting grid, a compass rose, a scale bar and a title block. The volumes standing on it carry the
 * trouble; the paper carries the detail.
 *
 * The paper covers the site plus margins ([Layout]); the table's entities use the same layout, so a room's volume
 * stands exactly on its outline.
 */
class Paper(context: Context, private val site: Site) {
    val layout = Layout(site)
    private val measurer = TextMeasurer(createFontFamilyResolver(context), Density(1f), LayoutDirection.Ltr)

    /**
     * What the paper shows. Equal states draw the same paper, so the texture is redrawn only when this changes.
     *
     * [revealed] is how far a running scan has read (1 when none runs); a caller that follows the scan should build a new
     * state only when [paperKey] changes, so the paper redraws once per crossed feature, not once per frame. [since] is
     * the baseline compare's change set (null when compare is off; [at] is then null too, as on the sheet).
     */
    data class State(
        val lens: String,
        val roomId: String?,
        val tileId: String?,
        val decided: Map<String, Verdict>,
        val at: Snapshot?,
        val revealed: Float = 1f,
        val since: Change? = null,
    )

    /** Draws the paper for [state] into a new bitmap of [WIDTH] pixels across. */
    fun draw(state: State): Bitmap {
        val w = WIDTH
        val h = (WIDTH * layout.height / layout.width).toInt()
        val image = ImageBitmap(w, h)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(w.toFloat(), h.toFloat())) {
            paint(state, (w / layout.width).toFloat())
        }
        return image.asAndroidBitmap()
    }

    private fun DrawScope.paint(st: State, s: Float) {
        fun x(u: Double) = ((u - layout.left) * s).toFloat()
        fun y(u: Double) = ((u - layout.top) * s).toFloat()
        fun rect(bx: Double, by: Double, bw: Double, bh: Double) = Rect(x(bx), y(by), x(bx + bw), y(by + bh))

        // Paper: deep blueprint blue, a little lighter at the centre where the table's light is strongest.
        drawRect(Brush.radialGradient(listOf(PAPER_HI, PAPER, PAPER_LO), center, size.maxDimension * 0.62f))
        grid(s)

        // The sheet's border: a double rule with a margin.
        val border = Rect(18f, 18f, size.width - 18f, size.height - 18f)
        drawRect(LINE.copy(alpha = 0.55f), border.topLeft, border.size, style = Stroke(2.2f))
        drawRect(LINE.copy(alpha = 0.25f), Offset(border.left + 9f, border.top + 9f), Size(border.width - 18f, border.height - 18f), style = Stroke(1f))

        // Wings: double walls, a lettered bubble and the name in spaced capitals above.
        site.wings.forEach { wg ->
            val r = rect(wg.box.x, wg.box.y, wg.box.w, wg.box.h)
            drawRect(GLOW.copy(alpha = 0.22f), r.topLeft, r.size, style = Stroke(10f))
            drawRect(LINE, r.topLeft, r.size, style = Stroke(3f))
            drawRect(LINE.copy(alpha = 0.45f), Offset(r.left - 7f, r.top - 7f), Size(r.width + 14f, r.height + 14f), style = Stroke(1.2f))
            val c = Offset(r.left + 20f, r.top - 44f)
            drawCircle(PAPER_LO, 17f, c)
            drawCircle(LINE, 17f, c, style = Stroke(2f))
            label(wg.letter, c, 19f, LINE, FontWeight.Medium, mono = true, centred = true)
            label("WING ${wg.letter} · ${wg.name.uppercase()}", Offset(r.left + 46f, r.top - 58f), 24f, INK, FontWeight.SemiBold, tracking = 0.12f, maxWidth = r.width - 46f)
        }

        // Rooms: outlines, the name, and every feature as a fixture footprint.
        site.rooms.forEach { room ->
            val r = rect(room.box.x, room.box.y, room.box.w, room.box.h).deflate(4f)
            val focused = room.id == st.roomId
            drawRect(if (focused) ACCENT.copy(alpha = 0.10f) else LINE.copy(alpha = 0.035f), r.topLeft, r.size)
            drawRect(if (focused) ACCENT else LINE.copy(alpha = 0.8f), r.topLeft, r.size, style = Stroke(if (focused) 3f else 1.6f))
            label(room.name.uppercase(), Offset(r.left + 10f, r.top + 8f), 15f, if (focused) ACCENT else INK, FontWeight.SemiBold, tracking = 0.08f, maxWidth = r.width - 20f)
            site.bays(room.id).forEach { bay ->
                val br = rect(bay.box.x, bay.box.y, bay.box.w, bay.box.h)
                drawRect(LINE.copy(alpha = 0.35f), br.topLeft, br.size, style = Stroke(1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
                site.tiles(bay.id).forEach { t ->
                    val tr = rect(t.box.x, t.box.y, t.box.w, t.box.h).deflate(5f)
                    fixture(tr, site.feature(t.id)?.stage, site.feature(t.id)?.progress, site.health(t, st.lens, st.at), t.id == st.tileId)
                }
            }
        }

        compass(Offset(x(-layout.marginX / 2 + 10), size.height - 150f), 62f)
        titleBlock(st, s)
    }

    /** The drafting grid: fine every 40 plan units, bold every 200. */
    private fun DrawScope.grid(s: Float) {
        val step = 40.0 * s
        var i = 0
        var gx = ((-layout.left) % 40.0 * s).toFloat()
        while (gx < size.width) {
            val bold = ((gx / s + layout.left) / 200.0).let { kotlin.math.abs(it - Math.round(it)) < 0.01 }
            drawLine(LINE.copy(alpha = if (bold) 0.12f else 0.05f), Offset(gx, 0f), Offset(gx, size.height), if (bold) 1.4f else 1f)
            gx += step.toFloat(); i++
        }
        var gy = ((-layout.top) % 40.0 * s).toFloat()
        while (gy < size.height) {
            val bold = ((gy / s + layout.top) / 200.0).let { kotlin.math.abs(it - Math.round(it)) < 0.01 }
            drawLine(LINE.copy(alpha = if (bold) 0.12f else 0.05f), Offset(0f, gy), Offset(size.width, gy), if (bold) 1.4f else 1f)
            gy += step.toFloat()
        }
    }

    /**
     * A feature's footprint as a drawn fixture: a desk-like outline with a work surface line, filled by its stage, and its
     * health as a mark (a red revision cloud for bad, amber ticks for watch).
     */
    private fun DrawScope.fixture(r: Rect, stage: FeatureStage?, progress: Int?, h: Health, selected: Boolean) {
        drawRect(LINE.copy(alpha = 0.06f), r.topLeft, r.size)
        when (stage) {
            FeatureStage.IN_DEV -> { hatch(r, 9f); drawRect(MINT, Offset(r.left, r.bottom - 4f), Size(r.width * (progress ?: 0) / 100f, 4f)) }
            FeatureStage.IN_REVIEW -> { hatch(r, 9f); hatch(r, -9f) }
            FeatureStage.FLAGGED -> drawRect(LINE.copy(alpha = 0.12f), r.topLeft, Size(r.width / 2f, r.height))
            FeatureStage.DEPRECATED -> { drawLine(LINE.copy(alpha = 0.5f), r.topLeft, r.bottomRight, 1.2f); drawLine(LINE.copy(alpha = 0.5f), Offset(r.right, r.top), Offset(r.left, r.bottom), 1.2f) }
            else -> Unit
        }
        val dashed = stage == FeatureStage.IDEA || stage == FeatureStage.SPECIFIED
        drawRect(LINE.copy(alpha = 0.85f), r.topLeft, r.size, style = Stroke(1.4f, pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(6f, 4f)) else null))
        // The furniture reading: a work surface along the top and two chair marks below it.
        val inner = r.deflate(r.height * 0.22f)
        if (inner.width > 8f && inner.height > 8f) {
            drawLine(LINE.copy(alpha = 0.45f), Offset(inner.left, inner.top), Offset(inner.right, inner.top), 1.2f)
            val cr = (inner.height * 0.18f).coerceIn(2f, 7f)
            drawCircle(LINE.copy(alpha = 0.4f), cr, Offset(inner.left + inner.width * 0.3f, inner.bottom - cr), style = Stroke(1f))
            drawCircle(LINE.copy(alpha = 0.4f), cr, Offset(inner.left + inner.width * 0.7f, inner.bottom - cr), style = Stroke(1f))
        }
        when (h) {
            Health.BAD -> drawPath(cloud(Rect(r.left - 6f, r.top - 6f, r.right + 6f, r.bottom + 6f), 10f), RED, style = Stroke(2.6f))
            Health.WATCH -> {
                drawLine(AMBER, Offset(r.right - 18f, r.top + 4f), Offset(r.right - 13f, r.top + 15f), 3f)
                drawLine(AMBER, Offset(r.right - 10f, r.top + 4f), Offset(r.right - 5f, r.top + 15f), 3f)
            }
            else -> Unit
        }
        if (selected) drawRect(ACCENT, Offset(r.left - 9f, r.top - 9f), Size(r.width + 18f, r.height + 18f), style = Stroke(2.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))))
    }

    private fun DrawScope.hatch(r: Rect, step: Float) {
        val c = LINE.copy(alpha = 0.3f)
        var x = r.left - r.height
        while (x < r.right + r.height) {
            val (a, b) = if (step > 0) Offset(x, r.bottom) to Offset(x + r.height, r.top) else Offset(x, r.top) to Offset(x + r.height, r.bottom)
            // Clip by hand: keep the segment inside the rectangle.
            drawLine(c, clamp(a, r), clamp(b, r), 1f)
            x += kotlin.math.abs(step)
        }
    }

    private fun clamp(p: Offset, r: Rect) = Offset(p.x.coerceIn(r.left, r.right), p.y.coerceIn(r.top, r.bottom))

    /** A compass rose: a ring, cardinal ticks and a north needle. */
    private fun DrawScope.compass(c: Offset, r: Float) {
        drawCircle(LINE.copy(alpha = 0.7f), r, c, style = Stroke(1.6f))
        drawCircle(LINE.copy(alpha = 0.35f), r * 0.72f, c, style = Stroke(1f))
        for (k in 0 until 16) {
            val a = Math.toRadians(k * 22.5).toFloat()
            val len = if (k % 4 == 0) 0.2f else 0.09f
            drawLine(LINE.copy(alpha = 0.6f), Offset(c.x + sin(a) * r, c.y - cos(a) * r), Offset(c.x + sin(a) * r * (1 - len), c.y - cos(a) * r * (1 - len)), 1.2f)
        }
        val needle = Path().apply { moveTo(c.x, c.y - r * 0.9f); lineTo(c.x + r * 0.16f, c.y); lineTo(c.x, c.y + r * 0.9f); lineTo(c.x - r * 0.16f, c.y); close() }
        drawPath(needle, LINE.copy(alpha = 0.25f))
        drawPath(needle, LINE, style = Stroke(1.4f))
        label("N", Offset(c.x, c.y - r - 24f), 20f, INK, FontWeight.SemiBold, centred = true)
    }

    /** The title block, bottom right: the sheet's name, what it shows, and a scale bar. */
    private fun DrawScope.titleBlock(st: State, s: Float) {
        val w = 760f
        val h = 150f
        val r = Rect(size.width - 40f - w, size.height - 40f - h, size.width - 40f, size.height - 40f)
        drawRect(PAPER_LO.copy(alpha = 0.6f), r.topLeft, r.size)
        drawRect(LINE.copy(alpha = 0.8f), r.topLeft, r.size, style = Stroke(1.8f))
        drawLine(LINE.copy(alpha = 0.5f), Offset(r.left, r.top + 62f), Offset(r.right, r.top + 62f), 1f)
        label("SITE PLAN — LEVEL 0", Offset(r.left + 22f, r.top + 12f), 36f, INK, FontWeight.SemiBold, tracking = 0.1f)
        label("SHEET G-001", Offset(r.right - 190f, r.top + 22f), 18f, LINE, FontWeight.Medium, mono = true, tracking = 0.08f)
        val lens = site.lens(st.lens).name.uppercase()
        val whenText = st.at?.let { "AS OF ${it.date}" } ?: "TODAY"
        label("KETTLE  ·  $lens LENS  ·  $whenText", Offset(r.left + 22f, r.top + 74f), 20f, INK2, FontWeight.Medium, mono = true, tracking = 0.1f)
        // Scale bar: 0 to 400 plan units in four blocks.
        val bx = r.left + 22f
        val by = r.top + 116f
        val unit = (100.0 * s).toFloat()
        for (k in 0 until 4) {
            val cell = Rect(bx + k * unit, by, bx + (k + 1) * unit, by + 10f)
            if (k % 2 == 0) drawRect(LINE.copy(alpha = 0.8f), cell.topLeft, cell.size) else drawRect(LINE.copy(alpha = 0.8f), cell.topLeft, cell.size, style = Stroke(1.2f))
            label("${k * 100}", Offset(cell.left, by + 14f), 13f, INK2, FontWeight.Normal, mono = true)
        }
        label("400 UNITS  ·  ONE CELL = ONE FEATURE", Offset(bx + 4 * unit + 18f, by - 2f), 14f, INK2, FontWeight.Normal, mono = true, tracking = 0.08f)
    }

    private fun DrawScope.label(
        text: String, at: Offset, px: Float, color: Color, weight: FontWeight,
        mono: Boolean = false, tracking: Float = 0f, centred: Boolean = false, maxWidth: Float = 2000f,
    ) {
        if (maxWidth < 20f) return
        val style = TextStyle(color = color, fontSize = px.sp, fontWeight = weight, fontFamily = if (mono) Type.mono else Type.sans, letterSpacing = tracking.em)
        val layoutResult = measurer.measure(text, style, overflow = TextOverflow.Ellipsis, maxLines = 1, constraints = Constraints(maxWidth = maxWidth.toInt()))
        val topLeft = if (centred) Offset(at.x - layoutResult.size.width / 2f, at.y - layoutResult.size.height / 2f) else at
        drawText(layoutResult, topLeft = topLeft, blendMode = BlendMode.SrcOver)
    }

    /**
     * Where the site sits on the paper, in plan units: the site's extent plus margins for the wing names above, the
     * compass on the left and the title block below.
     */
    class Layout(site: Site) {
        val marginX = 180.0
        val left = -marginX
        val top = -150.0
        val width = site.width + 2 * marginX
        val height = site.depth + 150.0 + 300.0
    }

    private companion object {
        const val WIDTH = 2560
        val PAPER = Color(0xFF0E3172)
        val PAPER_HI = Color(0xFF1A4A9A)
        val PAPER_LO = Color(0xFF09224F)
        val LINE = Color(0xFFBFE6FF)
        val GLOW = Color(0xFF6FD3FF)
        val INK = Color(0xFFE9F6FF)
        val INK2 = Color(0xFFA8CDEB)
        val ACCENT = Palette.accent
        val AMBER = Palette.amber
        val RED = Palette.red
        val MINT = Palette.mint
    }
}

/**
 * Every feature's mark as the paper draws it for [st], by tile id: the same [Look] the sheet draws from, so the paper
 * and the sheet agree on stage fills, scan gating, compare and lens fades. Pure: no Context, no drawing.
 */
fun paperMarks(site: Site, st: Paper.State): Map<String, FeatureMark> {
    val look = Look(site, st.lens, st.at, st.revealed, st.since)
    return site.plan.tiles.associate { it.id to look.mark(it) }
}

/** A scalloped outline: arcs bulging out along every side, like a reviewer's cloud on a drawing. */
private fun cloud(r: Rect, bump: Float): Path = Path().apply {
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
