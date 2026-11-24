package io.github.xkazm04.dp.ui.sheet

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.xkazm04.dp.contract.bake.Change
import io.github.xkazm04.dp.contract.bake.FeatureStage
import io.github.xkazm04.dp.contract.bake.Snapshot
import io.github.xkazm04.dp.contract.plan.PlanBox
import io.github.xkazm04.dp.contract.plan.PlanTile
import io.github.xkazm04.dp.contract.plan.PlanTileHealthValue as Health
import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.model.Verdict
import io.github.xkazm04.dp.state.BlueprintStore
import io.github.xkazm04.dp.state.Focus
import io.github.xkazm04.dp.state.ScanPlayback
import io.github.xkazm04.dp.ui.common.Palette
import io.github.xkazm04.dp.ui.common.Type
import io.github.xkazm04.dp.ui.common.grow
import io.github.xkazm04.dp.ui.common.lensGlyph

/**
 * The plan as a drawing: walls as lit lines on navy paper, rooms as glass, features as fixtures whose fill shows their
 * stage. Health never fills anything; it shows as marks: a red cloud around a bad feature, amber ticks on a watched one.
 *
 * Four levels, following [focus]: the whole site (rooms with a ribbon of their features), a wing (its rooms drawn with
 * their fixtures, the other wings dimmed), a room (its bays and fixtures, large and named), and a feature (the room,
 * with the feature selected; its sheet opens beside the plan). While a scan replays under the lens, readings appear
 * only behind the scan line.
 */
@Composable
fun PlanCanvas(
    site: Site,
    lens: String,
    focus: Focus?,
    decided: Map<String, Verdict>,
    scan: ScanPlayback,
    at: Snapshot?,
    compare: Boolean,
    modifier: Modifier,
) {
    val measurer = rememberTextMeasurer()
    val roomId = focus?.roomId
    val wingId = focus?.wingId
    val target = roomId?.let { site.room(it)?.box } ?: wingId?.let { site.wing(it)?.box } ?: PlanBox(0.0, 0.0, site.width, site.depth)
    val pad = when { roomId != null -> 24.0; wingId != null -> 70.0; else -> 60.0 }
    var canvas by remember { mutableStateOf(Size.Zero) }
    val fullW = (target.w + 2 * pad).toFloat()
    val fullH = (target.h + 2 * pad).toFloat()
    // A wing is tall and the sheet is wide, so fitting the whole wing would barely enlarge it. At wing level the view
    // fits the wing's width instead (at most WING_ZOOM times the whole-wing fit) and the plan scrolls up and down.
    val wingLevel = wingId != null && roomId == null && canvas.width > 0f
    val fitBoth = if (canvas.width > 0f) minOf(canvas.width / fullW, canvas.height / fullH) else 1f
    val scale = if (wingLevel) minOf(canvas.width / fullW, fitBoth * WING_ZOOM).coerceAtLeast(fitBoth) else fitBoth
    val viewW = if (wingLevel) canvas.width / scale else fullW
    val viewH = if (wingLevel) canvas.height / scale else fullH
    val maxPan = if (wingLevel) (fullH - viewH).coerceAtLeast(0f) else 0f
    var pan by remember(wingId, roomId) { mutableFloatStateOf(0f) }
    val panLimit by rememberUpdatedState(maxPan)
    val anim = tween<Float>(durationMillis = 450)
    val vx by animateFloatAsState((target.x + target.w / 2).toFloat() - viewW / 2, anim, label = "vx")
    val vy by animateFloatAsState((target.y - pad).toFloat(), anim, label = "vy")
    val vw by animateFloatAsState(viewW, anim, label = "vw")
    val vh by animateFloatAsState(viewH, anim, label = "vh")
    val revealed = scan.revealed(lens)
    val look = Look(site, lens, if (compare) null else at, revealed, if (compare) at?.since?.get(lens) else null)

    Canvas(
        // Clipped: zoomed in, the neighbouring rooms extend past the canvas and would draw over the header.
        modifier.clipToBounds().onSizeChanged { canvas = Size(it.width.toFloat(), it.height.toFloat()) }
            .pointerInput(wingId, roomId) {
                detectVerticalDragGestures { _, dy -> pan = (pan - dy * vh / size.height).coerceIn(0f, panLimit) }
            }
            .pointerInput(site, focus) {
            detectTapGestures { pos ->
                val v = View.fit(Size(size.width.toFloat(), size.height.toFloat()), Rect(vx, vy + pan, vx + vw, vy + pan + vh))
                val wx = v.worldX(pos.x)
                val wy = v.worldY(pos.y)
                val room = site.rooms.firstOrNull { it.box.contains(wx, wy) }
                val wing = site.wings.firstOrNull { it.box.contains(wx, wy) }
                when {
                    // The whole site: a tap walks into a wing.
                    wingId == null -> wing?.let { BlueprintStore.focusWing(it.id) }
                    // A wing: a tap walks into a room; off the building, back out to the site.
                    roomId == null -> when {
                        room != null -> BlueprintStore.focusRoom(room.id)
                        wing != null -> BlueprintStore.focusWing(wing.id)
                        else -> BlueprintStore.focusSite()
                    }
                    // A room or a feature: a tap opens a feature, or moves to the room or wing tapped.
                    else -> {
                        val tile = site.tilesInRoom(roomId).firstOrNull { it.box.contains(wx, wy) }
                        when {
                            tile != null -> BlueprintStore.focusTile(tile.id)
                            room != null -> BlueprintStore.focusRoom(room.id)
                            wing != null -> BlueprintStore.focusWing(wing.id)
                            else -> BlueprintStore.focusSite()
                        }
                    }
                }
            }
        }
    ) {
        val v = View.fit(size, Rect(vx, vy + pan, vx + vw, vy + pan + vh))
        val pen = Pen(measurer)

        grid(v, site)

        site.wings.forEach { w ->
            val r = v.rect(w.box)
            val dim = wingId != null && w.id != wingId
            wall(r, (v.scale * 6f).coerceIn(1.6f, 4f), if (dim) Palette.ink3 else Palette.ink)
            if (roomId == null && !dim) wingLabel(pen, w.letter, w.name, r)
            if (roomId == null && w.id == wingId) selection(r)
        }

        site.rooms.forEach { room ->
            val r = v.rect(room.box).deflate(3f)
            val inWing = wingId == null || room.parentId == wingId
            val dim = if (roomId != null) room.id != roomId else !inWing
            glass(r, if (dim) 0.35f else 1f)
            when {
                // Site level: label, counts and the ribbon of features.
                wingId == null -> {
                    val count = site.trouble(room.id, lens, decided, revealed, look.shown)
                    val labelBottom = roomLabel(pen, room.name, site.tilesInRoom(room.id).size, count, r)
                    ribbon(look, room.id, r, labelBottom)
                    if (scan.started && look.shown == null) {
                        val pins = site.findingsIn(room.id, lens, decided).count { site.swept(it.feature, scan.progress) }
                        if (pins > 0) findingFlag(pen, Offset(r.right - 10f, r.top + 10f), pins)
                    }
                }
                // Wing level: the wing's rooms with their bays and fixtures, the label in the room's top band.
                roomId == null && inWing -> {
                    roomLabel(pen, room.name, site.tilesInRoom(room.id).size, site.trouble(room.id, lens, decided, revealed, look.shown), r, counts = false)
                    roomDetail(pen, look, v, room.id, null, decided, scan)
                }
                else -> Unit
            }
        }

        if (roomId != null) roomDetail(pen, look, v, roomId, focus.tileId, decided, scan)

        if (scan.running) scanLine(v.screenX(scan.progress * site.width.toFloat()))
        if (maxPan > 0f) scrollBar(pan / maxPan, vh / (maxPan + vh))
    }
}

/** How much closer than a whole-wing fit the wing level may come. */
private const val WING_ZOOM = 2.4f

/** A thin bar on the right edge: where the view is in a plan taller than the canvas. Drag the plan to move it. */
private fun DrawScope.scrollBar(at: Float, share: Float) {
    val track = Rect(size.width - 8f, 10f, size.width - 4f, size.height - 10f)
    drawRoundRect(Palette.ink.copy(alpha = 0.12f), track.topLeft, track.size, androidx.compose.ui.geometry.CornerRadius(2f))
    val h = (track.height * share).coerceAtLeast(30f)
    drawRoundRect(Palette.accent.copy(alpha = 0.7f), Offset(track.left, track.top + (track.height - h) * at), Size(track.width, h), androidx.compose.ui.geometry.CornerRadius(2f))
}

/** A room's bays and fixtures, and the findings the scan has reached in it. */
private fun DrawScope.roomDetail(
    pen: Pen, look: Look, v: View, roomId: String, tileId: String?,
    decided: Map<String, Verdict>, scan: ScanPlayback, named: Boolean = true,
) {
    val site = look.site
    val lens = look.lens
    site.bays(roomId).forEach { bay ->
        val r = v.rect(bay.box)
        bayFrame(r)
        site.tiles(bay.id).forEach { t -> fixture(pen, look, t, v.rect(t.box).deflate(3f), t.id == tileId) }
        if (named) bayTag(pen, bay.name, r)
    }
    if (scan.started && look.shown == null) {
        site.findingsIn(roomId, lens, decided).filter { site.swept(it.feature, scan.progress) }
            .groupBy { it.feature }
            .forEach { (feature, list) -> site.tile(feature)?.let { t -> val tr = v.rect(t.box); findingFlag(pen, Offset(tr.right - 8f, tr.top - 4f), list.size) } }
    }
}

// ---- What is shown ----------------------------------------------------------------------------------------------

/**
 * What the plan shows: the lens; the readings of a past snapshot ([shown]) or of today (null); how far a running scan
 * has revealed them; and, in baseline compare, what got better or worse since the baseline.
 */
private class Look(val site: Site, val lens: String, val shown: Snapshot?, val revealed: Float, since: Change?) {
    private val better = since?.better?.toSet().orEmpty()
    private val worse = since?.worse?.toSet().orEmpty()

    fun read(t: PlanTile) = site.swept(t.id, revealed)
    fun health(t: PlanTile): Health = if (read(t)) site.health(t, lens, shown) else Health.UNMEASURED
    fun change(id: String): Int = if (id in better) 1 else if (id in worse) -1 else 0
}

/**
 * Baseline compare: a mint chevron pointing up on what got better since the baseline, a red one pointing down on what
 * got worse. In a ribbon cell it sits at the bottom of the cell; on a fixture, in its bottom right corner.
 */
private fun DrawScope.change(dir: Int, r: Rect, fine: Boolean) {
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

// ---- Geometry -------------------------------------------------------------------------------------------------------

/** Plan units to screen pixels: fit a world rectangle into the canvas, centred. */
private class View(val scale: Float, val ox: Float, val oy: Float) {
    fun screenX(x: Float) = ox + x * scale
    fun screenY(y: Float) = oy + y * scale
    fun worldX(px: Float) = ((px - ox) / scale).toDouble()
    fun worldY(py: Float) = ((py - oy) / scale).toDouble()
    fun rect(b: PlanBox) = Rect(screenX(b.x.toFloat()), screenY(b.y.toFloat()), screenX((b.x + b.w).toFloat()), screenY((b.y + b.h).toFloat()))

    companion object {
        fun fit(canvas: Size, world: Rect): View {
            val s = minOf(canvas.width / world.width, canvas.height / world.height)
            return View(s, (canvas.width - world.width * s) / 2f - world.left * s, (canvas.height - world.height * s) / 2f - world.top * s)
        }
    }
}

private fun PlanBox.contains(px: Double, py: Double) = px >= x && px <= x + w && py >= y && py <= y + h

// ---- Paper, walls, glass ---------------------------------------------------------------------------------------------

/** The drafting grid: fine lines every 40 plan units, bold every 200, over the site and a margin around it. */
private fun DrawScope.grid(v: View, site: Site) {
    val left = v.screenX(-40f); val right = v.screenX(site.width.toFloat() + 40f)
    val top = v.screenY(-40f); val bottom = v.screenY(site.depth.toFloat() + 40f)
    var u = -40f
    while (u <= maxOf(site.width, site.depth) + 40f) {
        val bold = (u.toInt() % 200) == 0
        val c = if (bold) Palette.glassEdge.copy(alpha = 0.11f) else Palette.grid.copy(alpha = 0.06f)
        val w = if (bold) 1.2f else 1f
        if (u <= site.width + 40f) { val x = v.screenX(u); drawLine(c, Offset(x, top), Offset(x, bottom), w) }
        if (u <= site.depth + 40f) { val y = v.screenY(u); drawLine(c, Offset(left, y), Offset(right, y), w) }
        u += 40f
    }
}

/** A wall: a soft glow under a crisp line. */
private fun DrawScope.wall(r: Rect, width: Float, color: Color) {
    drawRect(Palette.glow.copy(alpha = 0.16f), r.topLeft, r.size, style = Stroke(width * 4f))
    drawRect(color, r.topLeft, r.size, style = Stroke(width))
}

/** A room as glass: almost no fill, a lit band along its top, lit edges. */
private fun DrawScope.glass(r: Rect, alpha: Float) {
    drawRect(Palette.ink.copy(alpha = 0.035f * alpha), r.topLeft, r.size)
    val band = minOf(r.height * 0.4f, 120f)
    drawRect(Brush.verticalGradient(listOf(Palette.glow.copy(alpha = 0.14f * alpha), Color.Transparent), r.top, r.top + band), r.topLeft, Size(r.width, band))
    drawRect(Palette.glow.copy(alpha = 0.18f * alpha), r.topLeft, r.size, style = Stroke(4f))
    drawRect(Palette.glassEdge.copy(alpha = 0.85f * alpha), r.topLeft, r.size, style = Stroke(1.4f))
}

/** A bay: a double frame, a soft glow around a fine lit line. */
private fun DrawScope.bayFrame(r: Rect) {
    drawRect(Palette.glow.copy(alpha = 0.22f), r.topLeft, r.size, style = Stroke(5f))
    drawRect(Palette.glassEdge, r.topLeft, r.size, style = Stroke(1.4f))
    val inner = r.deflate(4f)
    drawRect(Palette.glassEdge.copy(alpha = 0.3f), inner.topLeft, inner.size, style = Stroke(1f))
}

/** The selected place: a dashed accent frame standing off the shape. */
private fun DrawScope.selection(r: Rect) {
    val s = r.grow((r.width * 0.04f).coerceIn(5f, 12f))
    drawRect(Palette.accent, s.topLeft, s.size, style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f))))
}

private fun DrawScope.scanLine(x: Float) {
    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Palette.scan.copy(alpha = 0.18f)), x - 60f, x), Offset(x - 60f, 0f), Size(60f, size.height))
    drawLine(Palette.scan, Offset(x, 0f), Offset(x, size.height), strokeWidth = 3f)
}

// ---- Features ---------------------------------------------------------------------------------------------------------

/**
 * At site zoom: one cell per feature in the room, in plan order, wrapped to the room's width. The cell's fill is its
 * stage; a red bar on top marks a bad feature under the lens, an amber bar a watched one.
 */
private fun DrawScope.ribbon(look: Look, roomId: String, r: Rect, top: Float) {
    val site = look.site
    val cw = 18f; val ch = 28f; val gap = 5f
    val left = r.left + 12f
    val perRow = ((r.width - 24f + gap) / (cw + gap)).toInt().coerceAtLeast(1)
    site.tilesInRoom(roomId).forEachIndexed { i, t ->
        val x = left + (i % perRow) * (cw + gap)
        val y = top + 10f + (i / perRow) * (ch + gap)
        if (y + ch > r.bottom - 6f) return
        val cell = Rect(x, y, x + cw, y + ch)
        stage(cell, site.feature(t.id)?.stage, site.feature(t.id)?.progress, site.feature(t.id)?.rollout, fine = true)
        change(look.change(t.id), cell, fine = true)
        when (look.health(t)) {
            Health.BAD -> drawRect(Palette.red, cell.topLeft, Size(cw, 3.5f))
            Health.WATCH -> drawRect(Palette.amber, cell.topLeft, Size(cw, 2.5f))
            else -> drawLine(Palette.glassEdge.copy(alpha = 0.7f), cell.topLeft, Offset(cell.right, cell.top), 1.2f)
        }
    }
}

/** A feature at room zoom: stage fill, outline, health mark, the lens strip, its name and its stage word. */
private fun DrawScope.fixture(pen: Pen, look: Look, t: PlanTile, r: Rect, selected: Boolean) {
    val site = look.site
    val lens = look.lens
    val f = site.feature(t.id)
    val h = look.health(t)
    val faded = h == Health.NA && lens != "general"
    val a = if (faded) 0.35f else 1f
    stage(r, f?.stage, f?.progress, f?.rollout, fine = false, alpha = a)
    val dashed = f?.stage == FeatureStage.SPECIFIED || f?.stage == FeatureStage.IDEA
    drawRect(Palette.ink.copy(alpha = 0.9f * a), r.topLeft, r.size, style = Stroke(1.5f, pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(6f, 4f)) else null))
    healthMark(r, h)
    if (look.read(t)) lensStrip(site, t, lens, look.shown, Offset(r.left + 8f, r.top + 10f), a)
    change(look.change(t.id), r, fine = false)
    if (r.width > 90f && r.height > 50f) {
        // Name under the lens strip; the stage word sits clear of the bottom edge, and the name keeps to one line
        // when the fixture is too short for two lines and the stage word.
        // As many name lines (up to two) as fit between the lens strip and the stage word.
        val stageH = 26f
        val lineH = 15.sp.toPx() * 1.25f
        val nameLines = ((r.height - 20f - (if (r.height > 76f) stageH else 6f)) / lineH).toInt().coerceIn(1, 2)
        text(pen, t.name, Offset(r.left + 8f, r.top + 20f), r.width - 16f, 15f, Palette.inkHi.copy(alpha = a), FontWeight.Medium, lines = nameLines)
        if (r.height > 76f) f?.let { text(pen, stageWord(it.stage, it.progress, it.rollout), Offset(r.left + 8f, r.bottom - stageH), r.width - 16f, 10.5f, Palette.ink2.copy(alpha = a), mono = true, tracking = 0.08f) }
    }
    if (selected) selection(r)
}

/** The stage as a fill pattern; the same under every lens. */
private fun DrawScope.stage(r: Rect, stage: FeatureStage?, progress: Int?, rollout: Int?, fine: Boolean, alpha: Float = 1f) {
    drawRect(Palette.tileBase, r.topLeft, r.size)
    val ink = Palette.ink
    clipRect(r.left, r.top, r.right, r.bottom) {
        when (stage) {
            FeatureStage.LIVE, null -> drawRect(ink.copy(alpha = 0.20f * alpha), r.topLeft, r.size)
            FeatureStage.FLAGGED -> {
                drawRect(ink.copy(alpha = 0.30f * alpha), r.topLeft, Size(r.width * (rollout ?: 50) / 100f, r.height))
                if (!fine) drawRect(ink.copy(alpha = 0.8f * alpha), r.topLeft, r.size, style = Stroke(1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 3f))))
            }
            FeatureStage.IN_REVIEW -> { hatch(r, if (fine) 4f else 7f, ink.copy(alpha = 0.5f * alpha), 1f); hatch(r, if (fine) 4f else 7f, ink.copy(alpha = 0.5f * alpha), -1f) }
            FeatureStage.IN_DEV -> {
                hatch(r, if (fine) 4f else 9f, ink.copy(alpha = 0.55f * alpha), 1f)
                if (!fine) drawRect(Palette.mint.copy(alpha = 0.9f * alpha), Offset(r.left, r.bottom - 4f), Size(r.width * (progress ?: 0) / 100f, 4f))
            }
            FeatureStage.DEPRECATED -> {
                drawLine(ink.copy(alpha = 0.6f * alpha), r.topLeft, r.bottomRight, 1.2f)
                drawLine(ink.copy(alpha = 0.6f * alpha), Offset(r.right, r.top), Offset(r.left, r.bottom), 1.2f)
            }
            FeatureStage.SPECIFIED, FeatureStage.IDEA -> Unit
        }
    }
}

private fun DrawScope.hatch(r: Rect, step: Float, color: Color, dir: Float) {
    var x = r.left - r.height
    while (x < r.right + r.height) {
        if (dir > 0) drawLine(color, Offset(x, r.bottom), Offset(x + r.height, r.top), 1f)
        else drawLine(color, Offset(x, r.top), Offset(x + r.height, r.bottom), 1f)
        x += step
    }
}

/** Bad: a red revision cloud around the feature. Watch: two amber ticks in its top right corner. */
private fun DrawScope.healthMark(r: Rect, h: Health) {
    when (h) {
        Health.BAD -> drawPath(cloud(r.grow(4f), 9f), Palette.red, style = Stroke(1.8f))
        Health.WATCH -> {
            drawLine(Palette.amber, Offset(r.right - 16f, r.top + 4f), Offset(r.right - 12f, r.top + 14f), 2.4f)
            drawLine(Palette.amber, Offset(r.right - 9f, r.top + 4f), Offset(r.right - 5f, r.top + 14f), 2.4f)
        }
        else -> Unit
    }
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

/**
 * The lens strip along a feature's top edge. Under General: one glyph per lens, its colour that lens's reading. Under
 * one lens: that lens's glyph alone, larger.
 */
private fun DrawScope.lensStrip(site: Site, t: PlanTile, lens: String, shown: Snapshot?, at: Offset, alpha: Float) {
    if (lens == "general") {
        site.lenses.drop(1).forEachIndexed { i, l ->
            val h = site.health(t, l.id, shown)
            lensGlyph(l.glyph, Offset(at.x + 4f + i * 12f, at.y), 9f, Palette.mark(h).copy(alpha = Palette.mark(h).alpha * alpha), heavy = h == Health.BAD)
        }
    } else {
        val l = site.lens(lens)
        val h = site.health(t, lens, shown)
        lensGlyph(l.glyph, Offset(at.x + 6f, at.y + 1f), 13f, Palette.mark(h).copy(alpha = Palette.mark(h).alpha * alpha), heavy = h == Health.BAD)
    }
}

internal fun stageWord(stage: FeatureStage, progress: Int?, rollout: Int?): String =
    when (stage) {
        FeatureStage.IDEA -> "IDEA"
        FeatureStage.SPECIFIED -> "SPECIFIED"
        FeatureStage.IN_DEV -> "IN DEV ${progress ?: 0}%"
        FeatureStage.IN_REVIEW -> "IN REVIEW"
        FeatureStage.FLAGGED -> "FLAGGED ${rollout ?: 0}%"
        FeatureStage.LIVE -> "LIVE"
        FeatureStage.DEPRECATED -> "DEPRECATED"
    }

// ---- Labels -----------------------------------------------------------------------------------------------------------

/** Draws text fitted to a width; sizes are in sp. Returns the drawn height in px, 0 when there was no room. */
private class Pen(val m: TextMeasurer) {
    fun measure(text: AnnotatedString, maxWidth: Float, style: TextStyle, lines: Int) =
        m.measure(text, style, overflow = TextOverflow.Ellipsis, maxLines = lines, constraints = Constraints(maxWidth = maxWidth.toInt().coerceAtLeast(1)))

    fun style(sizeSp: Float, color: Color, weight: FontWeight, mono: Boolean, tracking: Float) =
        TextStyle(color = color, fontSize = sizeSp.sp, fontWeight = weight, fontFamily = if (mono) Type.mono else Type.sans, letterSpacing = tracking.em)
}

private fun DrawScope.text(
    pen: Pen, text: String, at: Offset, maxWidth: Float, sizeSp: Float, color: Color,
    weight: FontWeight = FontWeight.Normal, lines: Int = 1, mono: Boolean = false, tracking: Float = 0f,
): Float = text(pen, AnnotatedString(text), at, maxWidth, pen.style(sizeSp, color, weight, mono, tracking), lines)

private fun DrawScope.text(pen: Pen, text: AnnotatedString, at: Offset, maxWidth: Float, style: TextStyle, lines: Int = 1): Float {
    if (maxWidth < 24f) return 0f
    val layout = pen.measure(text, maxWidth, style, lines)
    drawText(layout, topLeft = at)
    return layout.size.height.toFloat()
}

/** A wing's letter in a ringed bubble, then its name in spaced capitals, above the wing's wall. */
private fun DrawScope.wingLabel(pen: Pen, letter: String, name: String, r: Rect) {
    val c = Offset(r.left + 13f, r.top - 20f)
    drawCircle(Palette.labelPlate, 12f, c)
    drawCircle(Palette.ink, 12f, c, style = Stroke(1.3f))
    val l = pen.m.measure(letter, pen.style(12f, Palette.ink, FontWeight.Medium, mono = true, tracking = 0f))
    drawText(l, topLeft = Offset(c.x - l.size.width / 2f, c.y - l.size.height / 2f))
    text(pen, name.uppercase(), Offset(r.left + 32f, r.top - 31f), r.width - 32f, 14f, Palette.ink, FontWeight.SemiBold, tracking = 0.06f)
}

/**
 * A room's name on a plate, in spaced capitals, and under it its counts: features, then "N in trouble" in red.
 * The counts show only when the room is tall enough for both lines. Returns the y below the label.
 */
private fun DrawScope.roomLabel(pen: Pen, name: String, features: Int, trouble: Int, r: Rect, counts: Boolean = true): Float {
    val maxW = r.width - 20f
    if (maxW < 24f) return r.top + 8f
    val title = pen.measure(AnnotatedString(name.uppercase()), maxW, pen.style(13.5f, Palette.inkHi, FontWeight.SemiBold, false, 0.05f), 2)
    drawRect(Palette.labelPlate.copy(alpha = 0.92f), Offset(r.left + 6f, r.top + 6f), Size(title.size.width + 10f, title.size.height + 4f))
    drawText(title, topLeft = Offset(r.left + 10f, r.top + 8f))
    var y = r.top + 8f + title.size.height + 4f
    if (counts && y + 22f < r.bottom) {
        val counts = buildAnnotatedString {
            withStyle(SpanStyle(color = Palette.ink2)) { append("$features features") }
            if (trouble > 0) {
                withStyle(SpanStyle(color = Palette.ink3)) { append("  ·  ") }
                withStyle(SpanStyle(color = Palette.redText, fontWeight = FontWeight.SemiBold)) { append("$trouble in trouble") }
            } else {
                withStyle(SpanStyle(color = Palette.ink3)) { append("  ·  calm") }
            }
        }
        y += text(pen, counts, Offset(r.left + 10f, y), maxW, pen.style(12f, Palette.ink2, FontWeight.Medium, false, 0.02f))
    }
    return y
}

/** A bay's name on a plate across its top edge. */
private fun DrawScope.bayTag(pen: Pen, name: String, r: Rect) {
    val l = pen.measure(AnnotatedString(name.uppercase()), r.width - 24f, pen.style(11.5f, Palette.ink, FontWeight.SemiBold, false, 0.08f), 1)
    drawRect(Palette.labelPlate, Offset(r.left + 10f, r.top - l.size.height / 2f - 2f), Size(l.size.width + 12f, l.size.height + 4f))
    drawRect(Palette.ink.copy(alpha = 0.7f), Offset(r.left + 10f, r.top - l.size.height / 2f - 2f), Size(l.size.width + 12f, l.size.height + 4f), style = Stroke(1f))
    drawText(l, topLeft = Offset(r.left + 16f, r.top - l.size.height / 2f))
}

/** Findings the scan has reached: an amber flag with their count. */
private fun DrawScope.findingFlag(pen: Pen, at: Offset, n: Int) {
    val l = pen.m.measure("$n", pen.style(11f, Palette.paper, FontWeight.Medium, mono = true, tracking = 0f))
    val w = maxOf(22f, l.size.width + 12f)
    val box = Rect(at.x - w, at.y, at.x, at.y + 20f)
    drawRoundRect(Palette.paper, box.grow(2.5f).topLeft, box.grow(2.5f).size, androidx.compose.ui.geometry.CornerRadius(6f))
    drawRoundRect(Palette.amber, box.topLeft, box.size, androidx.compose.ui.geometry.CornerRadius(4f))
    drawText(l, topLeft = Offset(box.center.x - l.size.width / 2f, box.center.y - l.size.height / 2f))
}
