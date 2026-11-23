package io.github.xkazm04.dp.ui.sheet

import android.os.Bundle
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.windows.TabBar
import com.pico.spatial.ui.platform.ViewPoint
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.containers.StageStyle
import io.github.xkazm04.dp.CARD_ID
import io.github.xkazm04.dp.SHEET_ID
import io.github.xkazm04.dp.STAGE_ID
import io.github.xkazm04.dp.TABLE_ID
import io.github.xkazm04.dp.contract.plan.PlanBox
import io.github.xkazm04.dp.model.LENSES
import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.state.BlueprintStore
import io.github.xkazm04.dp.ui.common.Palette
import kotlinx.coroutines.launch

/**
 * The site sheet: the plan as a crisp 2D drawing in the planar window. Text lives here, where it is sharpest. Two zoom
 * levels: the whole site (wings and rooms), and one room (its bays and features).
 */
@Composable
fun SiteSheet(modifier: Modifier = Modifier) {
    val site by BlueprintStore.site.collectAsState()
    val lens by BlueprintStore.lens.collectAsState()
    val focus by BlueprintStore.focus.collectAsState()
    val decided by BlueprintStore.decided.collectAsState()
    val scan by BlueprintStore.scan.collectAsState()
    val navigator = LocalSpatialNavigator.current
    val scope = rememberCoroutineScope()
    val stageOpen by BlueprintStore.stageOpen.collectAsState()
    val s = site ?: return

    // The stand-up stage gets the room to itself: the windows step aside while it is open and come back after.
    // Only what was minimized is listed, so the stage never brings back a window that was not open.
    LaunchedEffect(stageOpen) {
        if (stageOpen) {
            val others = listOf(TABLE_ID, CARD_ID).filter { navigator.minimizeWindowContainer(it, it) }
            BlueprintStore.hiddenForStage = others + listOfNotNull(SHEET_ID.takeIf { navigator.minimizeWindowContainer() })
        }
    }

    Box(modifier.background(Palette.paper)) {
        Column(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Kettle", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Palette.ink)
                    val where = focus?.let { f -> s.room(f.roomId)?.name } ?: "Whole site"
                    Text("$where · ${LENSES.first { it.id == lens }.label} lens", fontSize = 16.sp, color = Palette.inkQuiet)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (focus != null) Button(onClick = { BlueprintStore.focusRoom(null) }) { Text("Site") }
                    Button(onClick = { navigator.openWindowContainer(TABLE_ID, TABLE_ID, Bundle()) }) { Text("Light table") }
                    Button(onClick = { BlueprintStore.runScan() }, enabled = !scan.running) { Text("Run scan") }
                    Button(onClick = { navigator.openWindowContainer(CARD_ID, CARD_ID, Bundle()) }) { Text("Decisions") }
                    Button(onClick = {
                        BlueprintStore.standupReset()
                        BlueprintStore.setStageOpen(true)
                        scope.launch { navigator.openStage(id = STAGE_ID, style = StageStyle.Full) }
                    }) { Text("Stand-up") }
                }
            }
            Spacer(Modifier.padding(top = 12.dp))
            PlanCanvas(s, lens, focus?.roomId, focus?.tileId, decided, scan.progress, scan.started, Modifier.weight(1f).fillMaxWidth())
            Spacer(Modifier.padding(top = 8.dp))
            StatusLine(s, lens, focus?.roomId, decided)
        }
        LensBar(lens)
    }
}

@Composable
private fun LensBar(lens: String) {
    TabBar(followViewpoints = setOf(ViewPoint.Front, ViewPoint.Left)) {
        LENSES.forEach { l ->
            item(
                selected = l.id == lens,
                onClick = { BlueprintStore.setLens(l.id) },
                mainContent = { Text(l.short, fontSize = 18.sp, fontWeight = FontWeight.Bold) },
                supportContent = { Text(l.label) },
            )
        }
    }
}

@Composable
private fun StatusLine(site: Site, lens: String, roomId: String?, decided: Map<String, io.github.xkazm04.dp.model.Verdict>) {
    val rooms = roomId?.let { listOfNotNull(site.room(it)) } ?: site.rooms
    val trouble = rooms.sumOf { site.trouble(it.id, lens, decided) }
    val findings = rooms.sumOf { site.findingsIn(it.id, lens, decided).size }
    val waiting = site.decisionCards.count { it.decision!!.proposal !in decided }
    Row(Modifier.fillMaxWidth()) {
        Text("$trouble features in trouble", fontSize = 15.sp, color = Palette.ink)
        Spacer(Modifier.width(24.dp))
        Text("$findings open findings", fontSize = 15.sp, color = Palette.inkQuiet)
        Spacer(Modifier.width(24.dp))
        Text("$waiting decisions wait for you", fontSize = 15.sp, color = if (waiting > 0) Palette.watch else Palette.inkQuiet)
    }
}

@Composable
private fun PlanCanvas(
    site: Site,
    lens: String,
    roomId: String?,
    tileId: String?,
    decided: Map<String, io.github.xkazm04.dp.model.Verdict>,
    scanProgress: Float,
    scanStarted: Boolean,
    modifier: Modifier,
) {
    val measurer = rememberTextMeasurer()
    val target = roomId?.let { site.room(it)?.box } ?: PlanBox(0.0, 0.0, site.width, site.depth)
    val pad = if (roomId == null) 60.0 else 24.0
    val anim = tween<Float>(durationMillis = 450)
    val vx by animateFloatAsState((target.x - pad).toFloat(), anim, label = "vx")
    val vy by animateFloatAsState((target.y - pad).toFloat(), anim, label = "vy")
    val vw by animateFloatAsState((target.w + 2 * pad).toFloat(), anim, label = "vw")
    val vh by animateFloatAsState((target.h + 2 * pad).toFloat(), anim, label = "vh")

    Canvas(
        // Clipped: zoomed in, the neighbouring rooms extend past the canvas and would draw over the header.
        modifier.clipToBounds().pointerInput(site, roomId) {
            detectTapGestures { pos ->
                val v = View.fit(Size(size.width.toFloat(), size.height.toFloat()), Rect(vx, vy, vx + vw, vy + vh))
                val wx = v.worldX(pos.x)
                val wy = v.worldY(pos.y)
                if (roomId != null) {
                    val tile = site.tilesInRoom(roomId).firstOrNull { it.box.contains(wx, wy) }
                    when {
                        tile != null -> BlueprintStore.focusTile(tile.id)
                        site.room(roomId)?.box?.contains(wx, wy) == true -> BlueprintStore.focusRoom(roomId)
                        else -> BlueprintStore.focusRoom(site.rooms.firstOrNull { it.box.contains(wx, wy) }?.id)
                    }
                } else {
                    BlueprintStore.focusRoom(site.rooms.firstOrNull { it.box.contains(wx, wy) }?.id)
                }
            }
        }
    ) {
        val v = View.fit(size, Rect(vx, vy, vx + vw, vy + vh))
        val zoomed = roomId != null
        // Wings: outlines and their letter + name above
        site.wings.forEach { w ->
            val r = v.rect(w.box)
            drawRoundRect(Palette.wingEdge, r.topLeft, r.size, CornerRadius(10f), style = Stroke(width = 2f))
            label(measurer, "${w.letter}  ${w.name}", Offset(r.left + 4f, r.top - 26f), r.width, 15, Palette.inkQuiet, bold = true)
        }
        // Rooms: fill by trouble under the lens
        site.rooms.forEach { room ->
            val r = v.rect(room.box).deflate(3f)
            val count = site.trouble(room.id, lens, decided)
            val dim = zoomed && room.id != roomId
            drawRoundRect(Palette.trouble(count, site.maxTrouble).let { if (dim) it.copy(alpha = it.alpha * 0.35f) else it }, r.topLeft, r.size, CornerRadius(8f))
            if (room.id == roomId) drawRoundRect(Palette.accent, r.topLeft, r.size, CornerRadius(8f), style = Stroke(width = 4f))
            if (!zoomed) {
                // The counts line sits under the measured title, and only when the room is tall enough for both.
                val titleH = label(measurer, room.name, Offset(r.left + 10f, r.top + 8f), r.width - 20f, 15, Palette.ink, bold = true)
                val countsY = r.top + 8f + titleH + 2f
                if (titleH > 0 && countsY + 20f < r.bottom) {
                    label(measurer, if (count == 0) "calm" else "$count in trouble", Offset(r.left + 10f, countsY), r.width - 20f, 13, Palette.ink)
                }
            }
            if (scanStarted) {
                val pins = site.findingsIn(room.id, lens, decided).count { f -> site.tile(f.feature)?.let { (it.box.x / site.width) <= scanProgress } == true }
                if (pins > 0 && !zoomed) pinBadge(measurer, Offset(r.right - 16f, r.top + 16f), pins)
            }
        }
        // One room: its bays and features, with names
        if (zoomed) {
            site.bays(roomId!!).forEach { bay ->
                val r = v.rect(bay.box)
                drawRoundRect(Palette.wingEdge, r.topLeft, r.size, CornerRadius(6f), style = Stroke(width = 1.5f))
                label(measurer, bay.name, Offset(r.left + 6f, r.top + 4f), r.width - 12f, 14, Palette.inkQuiet, bold = true)
                site.tiles(bay.id).forEach { t ->
                    val tr = v.rect(t.box).deflate(2f)
                    val h = site.health(t, lens)
                    drawRoundRect(Palette.health(h).copy(alpha = 0.85f), tr.topLeft, tr.size, CornerRadius(5f))
                    if (t.id == tileId) drawRoundRect(Palette.accent, tr.topLeft, tr.size, CornerRadius(5f), style = Stroke(width = 3f))
                    label(measurer, t.name, Offset(tr.left + 6f, tr.top + 6f), tr.width - 12f, 13, Palette.paper, bold = true, lines = 2)
                }
            }
            if (scanStarted) {
                site.findingsIn(roomId, lens, decided).filter { f -> site.tile(f.feature)?.let { (it.box.x / site.width) <= scanProgress } == true }
                    .groupBy { it.feature }
                    .forEach { (feature, list) -> site.tile(feature)?.let { t -> val tr = v.rect(t.box); pinBadge(measurer, Offset(tr.right - 12f, tr.top + 12f), list.size) } }
            }
        }
        // The scan line
        if (scanStarted && scanProgress < 1f) {
            val x = v.screenX(scanProgress * site.width.toFloat())
            drawLine(Palette.scan, Offset(x, 0f), Offset(x, size.height), strokeWidth = 4f)
        }
    }
}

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

/** Draws [text] at [at], fitted to [maxWidth]; returns the drawn height in px (0 when there was no room to draw). */
private fun DrawScope.label(m: TextMeasurer, text: String, at: Offset, maxWidth: Float, sizeSp: Int, color: androidx.compose.ui.graphics.Color, bold: Boolean = false, lines: Int = 1): Float {
    if (maxWidth < 24f) return 0f
    val layout = m.measure(
        text,
        TextStyle(color = color, fontSize = sizeSp.sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal),
        overflow = TextOverflow.Ellipsis,
        maxLines = lines,
        constraints = Constraints(maxWidth = maxWidth.toInt()),
    )
    drawText(layout, topLeft = at)
    return layout.size.height.toFloat()
}

private fun DrawScope.pinBadge(m: TextMeasurer, center: Offset, n: Int) {
    drawCircle(Palette.pin, radius = 13f, center = center)
    val layout = m.measure("$n", TextStyle(color = Palette.paper, fontSize = 12.sp, fontWeight = FontWeight.Bold))
    drawText(layout, topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f))
}
