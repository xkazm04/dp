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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.xkazm04.dp.contract.bake.Change
import io.github.xkazm04.dp.contract.bake.Snapshot
import io.github.xkazm04.dp.model.FeatureMark
import io.github.xkazm04.dp.model.Look
import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.model.paperKey
import io.github.xkazm04.dp.model.Verdict
import io.github.xkazm04.dp.ui.common.Palette
import io.github.xkazm04.dp.ui.common.Type
import io.github.xkazm04.dp.ui.common.changeMark
import io.github.xkazm04.dp.ui.common.draftingGrid
import io.github.xkazm04.dp.ui.common.healthMark
import io.github.xkazm04.dp.ui.common.scaleBar
import io.github.xkazm04.dp.ui.common.stageFill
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
    // A cache big enough for every label on the sheet, so a redraw reuses the text it measured last time.
    private val measurer = TextMeasurer(createFontFamilyResolver(context), Density(1f), LayoutDirection.Ltr, cacheSize = 512)

    /**
     * What the paper shows. Equal states draw the same paper, so the texture is redrawn only when this changes.
     *
     * [revealed] is how far a running scan has read (1 when none runs); a caller that follows the scan should build a new
     * state only when what it reveals changes ([paperKey]), or in coarser steps, never once per frame: a drawing is slow. [since] is
     * the baseline compare's change set (null when compare is off; [at] is then null too, as on the sheet). [preview] is
     * the approval previewed before its verdict, whose cleared features the paper marks better. [room], when set, zooms
     * the whole sheet to that room's plan ([window]).
     */
    data class State(
        val lens: String,
        val roomId: String?,
        val tileId: String?,
        val decided: Map<String, Verdict>,
        val at: Snapshot?,
        val revealed: Float = 1f,
        val since: Change? = null,
        val preview: String? = null,
        val room: String? = null,
    )

    /**
     * What a zoomed sheet shows, in the room plan's own units ([io.github.xkazm04.dp.model.Site.roomPlan]): [width] by
     * [height], always the sheet's shape; a plan point (u, v) lands at (u - [left], v - [top]).
     */
    data class Window(val left: Double, val top: Double, val width: Double, val height: Double)

    /**
     * The window on a room's baked plan: the plan across the sheet with a margin, under a 7% margin at the top, and the band
     * below it for the title block, the breadcrumb and the key plan. Null for a room with no plan.
     */
    fun window(roomId: String): Window? {
        val plan = site.roomPlan(roomId) ?: return null
        val aspect = layout.width / layout.height
        var width = plan.width * 1.05
        var height = width / aspect
        if (height < plan.height / 0.75) {
            height = plan.height / 0.75
            width = height * aspect
        }
        return Window(-(width - plan.width) / 2, -height * 0.07, width, height)
    }

    /** Draws the paper for [state] into a new bitmap of [WIDTH] pixels across. */
    fun draw(state: State): Bitmap {
        val w = WIDTH
        val h = (WIDTH * layout.height / layout.width).toInt()
        val image = ImageBitmap(w, h)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(w.toFloat(), h.toFloat())) {
            val room = state.room?.let { site.room(it) }
            val win = room?.let { window(it.id) }
            if (room != null && win != null) paintRoom(state, room, win) else paint(state, (w / layout.width).toFloat())
        }
        return image.asAndroidBitmap()
    }

    private fun DrawScope.paint(st: State, s: Float) {
        fun x(u: Double) = ((u - layout.left) * s).toFloat()
        fun y(u: Double) = ((u - layout.top) * s).toFloat()
        fun rect(bx: Double, by: Double, bw: Double, bh: Double) = Rect(x(bx), y(by), x(bx + bw), y(by + bh))

        // Paper: deep blueprint blue, a little lighter at the centre where the table's light is strongest.
        drawRect(Brush.radialGradient(listOf(PAPER_HI, PAPER, PAPER_LO), center, size.maxDimension * 0.62f))
        draftingGrid(
            layout.left, layout.top, layout.left + layout.width, layout.top + layout.height, { x(it) }, { y(it) },
            fine = LINE.copy(alpha = 0.08f), bold = LINE.copy(alpha = 0.2f), boldWidth = 1.6f,
        )

        // The sheet's border: a double rule with a margin.
        val border = Rect(18f, 18f, size.width - 18f, size.height - 18f)
        drawRect(LINE.copy(alpha = 0.55f), border.topLeft, border.size, style = Stroke(2.2f))
        drawRect(LINE.copy(alpha = 0.25f), Offset(border.left + 9f, border.top + 9f), Size(border.width - 18f, border.height - 18f), style = Stroke(1f))

        // Wings: double walls, a lettered bubble and the name in spaced capitals below, on the near side: the paper is
        // read from the table's near edge, and names on the far side hide behind the rooms standing on them.
        site.wings.forEach { wg ->
            val r = rect(wg.box.x, wg.box.y, wg.box.w, wg.box.h)
            drawRect(GLOW.copy(alpha = 0.22f), r.topLeft, r.size, style = Stroke(10f))
            drawRect(LINE, r.topLeft, r.size, style = Stroke(3f))
            drawRect(LINE.copy(alpha = 0.45f), Offset(r.left - 7f, r.top - 7f), Size(r.width + 14f, r.height + 14f), style = Stroke(1.2f))
            val c = Offset(r.left + 20f, r.bottom + 44f)
            drawCircle(PAPER_LO, 17f, c)
            drawCircle(LINE, 17f, c, style = Stroke(2f))
            label(wg.letter, c, 19f, LINE, FontWeight.Medium, mono = true, centred = true)
            // Large enough to read from the stand-up, a step back from the table; the bubble carries the letter.
            label(wg.name.uppercase(), Offset(r.left + 46f, r.bottom + 22f), 32f, INK, FontWeight.SemiBold, tracking = 0.1f, maxWidth = r.width - 46f)
        }

        // Rooms: outlines, the name, and every feature as a fixture footprint, marked as the sheet marks it.
        val marks = paperMarks(site, st)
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
                    fixture(tr, marks.getValue(t.id), t.id == st.tileId)
                }
            }
        }

        compass(Offset(x(-layout.marginX / 2 + 10), size.height - 150f), 62f)
        titleBlock(st, s)
    }

    /**
     * A feature's footprint as a drawn fixture: a desk-like outline with a work surface line, filled by its stage, its
     * health as a mark (a red revision cloud for bad, amber ticks for watch) and, in compare, a change chevron. What each
     * mark means is [m], from the same model the sheet draws; only the ink and the weight are the paper's.
     */
    private fun DrawScope.fixture(r: Rect, m: FeatureMark, selected: Boolean) {
        val a = if (m.faded) 0.35f else 1f
        stageFill(r, m, base = LINE.copy(alpha = 0.06f), ink = LINE.copy(alpha = STAGE_INK), fine = false, alpha = a)
        drawRect(LINE.copy(alpha = 0.85f * a), r.topLeft, r.size, style = Stroke(1.4f, pathEffect = if (m.dashed) PathEffect.dashPathEffect(floatArrayOf(6f, 4f)) else null))
        // The furniture reading: a work surface along the top and two chair marks below it.
        val inner = r.deflate(r.height * 0.22f)
        if (inner.width > 8f && inner.height > 8f) {
            drawLine(LINE.copy(alpha = 0.45f * a), Offset(inner.left, inner.top), Offset(inner.right, inner.top), 1.2f)
            val cr = (inner.height * 0.18f).coerceIn(2f, 7f)
            drawCircle(LINE.copy(alpha = 0.4f * a), cr, Offset(inner.left + inner.width * 0.3f, inner.bottom - cr), style = Stroke(1f))
            drawCircle(LINE.copy(alpha = 0.4f * a), cr, Offset(inner.left + inner.width * 0.7f, inner.bottom - cr), style = Stroke(1f))
        }
        healthMark(r, m.health, k = MARK_WEIGHT)
        changeMark(m.change, r, fine = false)
        if (selected) drawRect(ACCENT, Offset(r.left - 9f, r.top - 9f), Size(r.width + 18f, r.height + 18f), style = Stroke(2.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))))
    }

    /**
     * One room's plan across the whole sheet, read from the table's edge: the room's walls, each bay outlined with its
     * name, and every feature with its name in large type and, when findings wait on it, how many ("2 OPEN"). Below: the
     * title block (room plan, wing, bays, features and open findings), the breadcrumb and the key plan.
     */
    private fun DrawScope.paintRoom(st: State, room: io.github.xkazm04.dp.contract.plan.PlanRoom, win: Window) {
        val s = (size.width / win.width).toFloat()
        val plan = site.roomPlan(room.id)!!
        fun rect(b: io.github.xkazm04.dp.contract.bake.RoomBox) = Rect(((b.x - win.left) * s).toFloat(), ((b.y - win.top) * s).toFloat(), ((b.x + b.w - win.left) * s).toFloat(), ((b.y + b.h - win.top) * s).toFloat())
        val tileBox = plan.tiles.associate { it.id to it.box }

        drawRect(Brush.radialGradient(listOf(PAPER_HI, PAPER, PAPER_LO), center, size.maxDimension * 0.62f))
        draftingGrid(0.0, 0.0, win.width, win.height, { (it * s).toFloat() }, { (it * s).toFloat() },
            fine = LINE.copy(alpha = 0.07f), bold = LINE.copy(alpha = 0.16f), boldWidth = 1.6f)
        val border = Rect(18f, 18f, size.width - 18f, size.height - 18f)
        drawRect(LINE.copy(alpha = 0.55f), border.topLeft, border.size, style = Stroke(2.2f))

        // The room's walls round all its bays: a wide glow, a double line.
        val rr = rect(io.github.xkazm04.dp.contract.bake.RoomBox(-24.0, -24.0, plan.width + 48, plan.height + 48))
        drawRect(GLOW.copy(alpha = 0.25f), rr.topLeft, rr.size, style = Stroke(18f))
        drawRect(LINE, rr.topLeft, rr.size, style = Stroke(5f))
        drawRect(LINE.copy(alpha = 0.4f), Offset(rr.left - 12f, rr.top - 12f), Size(rr.width + 24f, rr.height + 24f), style = Stroke(1.4f))

        val open = site.findingsIn(room.id, st.lens, st.decided).filter { st.at == null && site.swept(it.feature, st.revealed) }.groupingBy { it.feature }.eachCount()
        val marks = paperMarks(site, st)
        val bayBox = plan.bays.associate { it.id to it.box }
        site.bays(room.id).forEach { bay ->
            val br = rect(bayBox[bay.id] ?: return@forEach).deflate(10f)
            drawRect(GLOW.copy(alpha = 0.16f), br.topLeft, br.size, style = Stroke(9f))
            drawRect(LINE.copy(alpha = 0.9f), br.topLeft, br.size, style = Stroke(2.6f))
            label(bay.name.uppercase(), Offset(br.left + 22f, br.top + 40f), 32f, INK, FontWeight.SemiBold, tracking = 0.12f, maxWidth = br.width - 36f)
            site.tiles(bay.id).forEach { t ->
                val tr = rect(tileBox[t.id] ?: return@forEach).deflate(14f)
                val m = marks.getValue(t.id)
                if (t.id == st.tileId) {
                    drawRect(ACCENT.copy(alpha = 0.12f), tr.topLeft, tr.size)
                    drawRect(ACCENT, tr.topLeft, tr.size, style = Stroke(3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 9f))))
                } else {
                    drawRect(LINE.copy(alpha = 0.22f), tr.topLeft, tr.size, style = Stroke(1.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))))
                }
                // The feature's stage as a slim bar along the top of its footprint, as the sheet fills it.
                stageFill(Rect(tr.left + tr.width * 0.2f, tr.top + 10f, tr.right - tr.width * 0.2f, tr.top + 22f), m, base = LINE.copy(alpha = 0.1f), ink = LINE.copy(alpha = STAGE_INK), fine = false)
                healthMark(Rect(tr.left + tr.width * 0.2f, tr.top + 10f, tr.right - tr.width * 0.2f, tr.top + 22f), m.health, k = MARK_WEIGHT)
                // The name in the lower half, under the fixture standing on it; the open count under the name.
                val name = measurer.measure(
                    t.name, TextStyle(color = INK, fontSize = 30.sp, fontWeight = FontWeight.Medium, fontFamily = Type.sans, textAlign = TextAlign.Center),
                    overflow = TextOverflow.Ellipsis, maxLines = 2, constraints = Constraints(minWidth = tr.width.toInt().coerceAtLeast(1), maxWidth = tr.width.toInt().coerceAtLeast(1)),
                )
                val ny = tr.top + tr.height * 0.56f
                drawText(name, topLeft = Offset(tr.left, ny))
                open[t.id]?.let { n -> label("$n OPEN", Offset(tr.center.x, ny + name.size.height + 16f), 22f, AMBER, FontWeight.SemiBold, mono = true, tracking = 0.1f, centred = true) }
            }
        }

        // The band below the room: the title block on the left, the breadcrumb, the key plan on the right.
        val bandTop = rr.bottom + 46f
        val wing = site.wing(room.parentId)
        val tb = Rect(60f, bandTop, minOf(size.width * 0.46f, 1180f), bandTop + 150f)
        drawRect(PAPER_LO.copy(alpha = 0.6f), tb.topLeft, tb.size)
        drawRect(LINE.copy(alpha = 0.8f), tb.topLeft, tb.size, style = Stroke(1.8f))
        drawLine(LINE.copy(alpha = 0.5f), Offset(tb.left, tb.top + 70f), Offset(tb.right, tb.top + 70f), 1f)
        label("ROOM PLAN — ${room.name.uppercase()}", Offset(tb.left + 24f, tb.top + 14f), 40f, INK, FontWeight.SemiBold, tracking = 0.08f, maxWidth = tb.width - 48f)
        val features = site.tilesInRoom(room.id).size
        val findings = open.values.sum()
        label("WING ${wing?.letter ?: ""}  ·  ${site.bays(room.id).size} BAYS  ·  $features FEATURES  ·  $findings OPEN FINDINGS  ·  ${site.lens(st.lens).name.uppercase()} LENS",
            Offset(tb.left + 24f, tb.top + 92f), 22f, INK2, FontWeight.Medium, mono = true, tracking = 0.1f, maxWidth = tb.width - 48f)
        wing?.let { label("${it.letter}  ${it.name}   ›   ${room.name}", Offset(tb.right + 60f, tb.top + 48f), 40f, INK, FontWeight.Medium, maxWidth = size.width - tb.right - 520f) }
        keyPlan(Rect(size.width - 420f, bandTop + 6f, size.width - 60f, bandTop + 150f), room.id)
    }

    /** The key plan: the whole site in miniature, wings outlined, [roomId] filled, so a zoomed sheet says where it is. */
    private fun DrawScope.keyPlan(box: Rect, roomId: String) {
        label("KEY PLAN", Offset(box.left, box.top - 30f), 18f, INK2, FontWeight.Medium, mono = true, tracking = 0.12f)
        val k = minOf(box.width / site.width.toFloat(), box.height / site.depth.toFloat())
        val ox = box.left + (box.width - site.width.toFloat() * k) / 2
        val oy = box.top + (box.height - site.depth.toFloat() * k) / 2
        fun r(b: io.github.xkazm04.dp.contract.plan.PlanBox) = Rect(ox + b.x.toFloat() * k, oy + b.y.toFloat() * k, ox + (b.x + b.w).toFloat() * k, oy + (b.y + b.h).toFloat() * k)
        site.rooms.forEach { val rr = r(it.box); drawRect(if (it.id == roomId) ACCENT.copy(alpha = 0.7f) else LINE.copy(alpha = 0.08f), rr.topLeft, rr.size); drawRect(LINE.copy(alpha = 0.5f), rr.topLeft, rr.size, style = Stroke(1f)) }
        site.wings.forEach { val wr = r(it.box); drawRect(LINE, wr.topLeft, wr.size, style = Stroke(2f)) }
    }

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
        scaleBar(Offset(bx, by), unit, 4, LINE.copy(alpha = 0.8f))
        for (k in 0 until 4) label("${k * 100}", Offset(bx + k * unit, by + 14f), 13f, INK2, FontWeight.Normal, mono = true)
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
     * Where the site sits on the paper, in plan units: the site's extent plus a margin above, the compass on the left,
     * and the wing names and the title block below. The frame model is cut to this shape (tools/art/light_table.py).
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
        // Backlit: a luminous blueprint blue, brightest where the light box sits under the middle of the sheet.
        val PAPER = Color(0xFF1B57B4)
        val PAPER_HI = Color(0xFF2F78D8)
        val PAPER_LO = Color(0xFF113D86)
        val LINE = Color(0xFFBFE6FF)
        val GLOW = Color(0xFF6FD3FF)
        val INK = Color(0xFFE9F6FF)
        val INK2 = Color(0xFFA8CDEB)
        val ACCENT = Palette.accent
        val AMBER = Palette.amber

        /** The stage fills' ink on the paper: lighter than on the sheet, as the table's light shines through it. */
        const val STAGE_INK = 0.6f

        /** The health marks a little heavier than on the sheet: the paper is read from a step away. */
        const val MARK_WEIGHT = 1.3f
    }
}

/**
 * Every feature's mark as the paper draws it for [st], by tile id: the same [Look] the sheet draws from, so the paper
 * and the sheet agree on stage fills, scan gating, compare and lens fades. Pure: no Context, no drawing.
 */
fun paperMarks(site: Site, st: Paper.State): Map<String, FeatureMark> {
    val look = Look(site, st.lens, st.at, st.revealed, st.since, st.decided, st.preview)
    return site.plan.tiles.associate { it.id to look.mark(it) }
}
