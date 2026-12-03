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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import io.github.xkazm04.dp.contract.bake.FeatureStage
import io.github.xkazm04.dp.contract.bake.Snapshot
import io.github.xkazm04.dp.contract.plan.PlanBox
import io.github.xkazm04.dp.contract.plan.PlanTile
import io.github.xkazm04.dp.contract.plan.PlanTileHealthValue as Health
import io.github.xkazm04.dp.model.Look
import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.model.Verdict
import io.github.xkazm04.dp.state.BlueprintStore
import io.github.xkazm04.dp.state.Focus
import io.github.xkazm04.dp.state.ScanPlayback
import io.github.xkazm04.dp.ui.common.Palette
import io.github.xkazm04.dp.ui.common.scaleBar
import io.github.xkazm04.dp.ui.common.Type
import io.github.xkazm04.dp.ui.common.changeMark
import io.github.xkazm04.dp.ui.common.draftingGrid
import io.github.xkazm04.dp.ui.common.grow
import io.github.xkazm04.dp.ui.common.healthMark
import io.github.xkazm04.dp.ui.common.lensGlyph
import io.github.xkazm04.dp.ui.common.stageFill

/**
 * The plan as a drawing: walls as lit lines on navy paper, rooms as glass, features as fixtures whose fill shows their
 * stage. Health never fills anything; it shows as marks: a red cloud around a bad feature, amber ticks on a watched one.
 *
 * Four levels, following [focus]: the whole site (rooms with a ribbon of their features), a wing (its rooms drawn with
 * their fixtures, the other wings dimmed), a room (its bays and fixtures, large and named), and a feature (the room,
 * with the feature selected; its sheet opens beside the plan). While a scan replays under the lens, readings appear
 * only behind the scan line. Under a [preview] of an approval not yet made, the plan counts and marks that after-state:
 * a room's count reads before and after, and the feature it clears carries the better chevron.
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
    preview: String? = null,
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
    val look = Look(site, lens, if (compare) null else at, revealed, if (compare) at?.since?.get(lens) else null, decided, preview)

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

        draftingGrid(
            -40.0, -40.0, site.width + 40.0, site.depth + 40.0, { v.screenX(it.toFloat()) }, { v.screenY(it.toFloat()) },
            fine = Palette.grid.copy(alpha = 0.06f), bold = Palette.glassEdge.copy(alpha = 0.11f), boldWidth = 1.2f,
        )

        site.wings.forEach { w ->
            val r = v.rect(w.box)
            val dim = wingId != null && w.id != wingId
            wall(r, (v.scale * 6f).coerceIn(1.6f, 4f), if (dim) Palette.ink3 else Palette.ink)
            if (roomId == null && !dim) wingLabel(pen, w.letter, w.name, r, site.roomsIn(w.id).sumOf { look.trouble(it.id) })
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
                    val labelBottom = roomLabel(pen, room.name, site.tilesInRoom(room.id).size, look.trouble(room.id), r, before = look.troubleBefore(room.id))
                    ribbon(look, room.id, r, labelBottom)
                    if (scan.started && look.shown == null) {
                        val pins = site.findingsIn(room.id, lens, decided).count { site.swept(it.feature, scan.progress) }
                        if (pins > 0) findingFlag(pen, Offset(r.right - 10f, r.top + 10f), pins)
                    }
                }
                // Wing level: the wing's rooms with their bays and fixtures, the label in the room's top band.
                roomId == null && inWing -> {
                    roomLabel(pen, room.name, site.tilesInRoom(room.id).size, look.trouble(room.id), r, counts = false)
                    roomDetail(pen, look, v, room.id, null, decided, scan)
                }
                else -> Unit
            }
        }

        if (roomId != null) roomDetail(pen, look, v, roomId, focus.tileId, decided, scan)

        if (scan.running) scanLine(v.screenX(scan.progress * site.width.toFloat()))
        // A scale bar in the bottom left: four blocks of 100 plan units at the view's scale.
        val unit = 100f * v.scale
        if (unit in 18f..140f) {
            val o = Offset(14f, size.height - 30f)
            scaleBar(o, unit, 4, Palette.ink2, height = 6f)
            text(pen, "0", Offset(o.x - 3f, o.y + 8f), 40f, 10f, Palette.ink3, mono = true)
            text(pen, "400 UNITS", Offset(o.x + 4 * unit + 8f, o.y - 4f), 240f, 10f, Palette.ink3, mono = true, tracking = 0.08f)
        }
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
        val m = look.mark(t)
        stageFill(cell, m, Palette.tileBase, Palette.ink, fine = true)
        changeMark(m.change, cell, fine = true)
        when (m.health) {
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
    val m = look.mark(t)
    val a = if (m.faded) 0.35f else 1f
    stageFill(r, m, Palette.tileBase, Palette.ink, fine = false, alpha = a)
    drawRect(Palette.ink.copy(alpha = 0.9f * a), r.topLeft, r.size, style = Stroke(1.5f, pathEffect = if (m.dashed) PathEffect.dashPathEffect(floatArrayOf(6f, 4f)) else null))
    healthMark(r, m.health)
    if (look.read(t)) lensStrip(site, t, lens, look.shown, Offset(r.left + 8f, r.top + 10f), a)
    changeMark(m.change, r, fine = false)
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

/**
 * A wing's letter in a ringed bubble, then its name in spaced capitals, above the wing's wall, and at the wall's right
 * end the wing's trouble under the lens, in red, when there is any.
 */
private fun DrawScope.wingLabel(pen: Pen, letter: String, name: String, r: Rect, trouble: Int) {
    val c = Offset(r.left + 13f, r.top - 20f)
    drawCircle(Palette.labelPlate, 12f, c)
    drawCircle(Palette.ink, 12f, c, style = Stroke(1.3f))
    val l = pen.m.measure(letter, pen.style(12f, Palette.ink, FontWeight.Medium, mono = true, tracking = 0f))
    drawText(l, topLeft = Offset(c.x - l.size.width / 2f, c.y - l.size.height / 2f))
    var room = r.width - 32f
    if (trouble > 0) {
        val n = pen.m.measure("$trouble", pen.style(13f, Palette.redText, FontWeight.SemiBold, mono = true, tracking = 0f))
        val at = Offset(r.right - n.size.width, r.top - 29f)
        drawText(n, topLeft = at)
        // A small survey flag before the count, as the rooms mark trouble.
        val fx = at.x - 9f
        drawLine(Palette.redText, Offset(fx, at.y + 2f), Offset(fx, at.y + n.size.height - 2f), 1.4f)
        drawRect(Palette.redText, Offset(fx, at.y + 2f), androidx.compose.ui.geometry.Size(6f, 5f))
        room -= n.size.width + 16f
    }
    text(pen, name.uppercase(), Offset(r.left + 32f, r.top - 31f), room, 14f, Palette.ink, FontWeight.SemiBold, tracking = 0.06f)
}

/**
 * A room's name on a plate, in spaced capitals, and under it its counts: features, then "N in trouble" in red. Under a
 * preview that moves the room, the count reads "N → M in trouble", the after-count in mint. The counts show only when
 * the room is tall enough for both lines. Returns the y below the label.
 */
private fun DrawScope.roomLabel(pen: Pen, name: String, features: Int, trouble: Int, r: Rect, counts: Boolean = true, before: Int? = null): Float {
    val maxW = r.width - 20f
    if (maxW < 24f) return r.top + 8f
    val title = pen.measure(AnnotatedString(name.uppercase()), maxW, pen.style(13.5f, Palette.inkHi, FontWeight.SemiBold, false, 0.05f), 2)
    drawRect(Palette.labelPlate.copy(alpha = 0.92f), Offset(r.left + 6f, r.top + 6f), Size(title.size.width + 10f, title.size.height + 4f))
    drawText(title, topLeft = Offset(r.left + 10f, r.top + 8f))
    var y = r.top + 8f + title.size.height + 4f
    if (counts && y + 22f < r.bottom) {
        val counts = buildAnnotatedString {
            withStyle(SpanStyle(color = Palette.ink2)) { append("$features features") }
            if (before != null && before != trouble) {
                withStyle(SpanStyle(color = Palette.ink3)) { append("  ·  ") }
                withStyle(SpanStyle(color = Palette.redText, fontWeight = FontWeight.SemiBold)) { append("$before → ") }
                withStyle(SpanStyle(color = Palette.mint, fontWeight = FontWeight.SemiBold)) { append("$trouble in trouble") }
            } else if (trouble > 0) {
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
