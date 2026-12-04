package io.github.xkazm04.dp.ui.sheet

import android.content.Context
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.ToggleButton
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.containers.StageStyle
import io.github.xkazm04.dp.CARD_ID
import io.github.xkazm04.dp.SHEET_ID
import io.github.xkazm04.dp.STAGE_ID
import io.github.xkazm04.dp.TABLE_ID
import io.github.xkazm04.dp.contract.bake.Snapshot
import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.model.sheetOf
import io.github.xkazm04.dp.model.Verdict
import io.github.xkazm04.dp.state.BlueprintStore
import io.github.xkazm04.dp.state.Focus
import io.github.xkazm04.dp.state.GlimLine
import io.github.xkazm04.dp.state.Mode
import io.github.xkazm04.dp.ui.common.GlimCaption
import io.github.xkazm04.dp.ui.common.LensGlyphIcon
import io.github.xkazm04.dp.ui.common.Palette
import io.github.xkazm04.dp.ui.common.Theme
import io.github.xkazm04.dp.ui.common.Type
import kotlinx.coroutines.launch

/**
 * The site sheet: the plan as a crisp 2D drawing in the planar window, headed as a sheet of a drawing set. Text lives
 * here, where it is sharpest. The sheet's number and title with where you are and the lens; the lens picker and time;
 * the level strip and the key plan; the plan with a panel beside it (the decision queue at site level, the wing or the
 * feature when zoomed); and Glim along the bottom with the counts, or the tour while it runs.
 */
@Composable
fun SiteSheet(modifier: Modifier = Modifier) {
    val site by BlueprintStore.site.collectAsState()
    val lens by BlueprintStore.lens.collectAsState()
    val focus by BlueprintStore.focus.collectAsState()
    val decided by BlueprintStore.decided.collectAsState()
    val scan by BlueprintStore.scan.collectAsState()
    val glim by BlueprintStore.glim.collectAsState()
    val mode by BlueprintStore.mode.collectAsState()
    val atId by BlueprintStore.at.collectAsState()
    val compare by BlueprintStore.compare.collectAsState()
    val preview by BlueprintStore.preview.collectAsState()
    val navigator = LocalSpatialNavigator.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val stageOpen by BlueprintStore.stageOpen.collectAsState()
    val s = site ?: return
    val at = s.snapshot(atId)
    // What the readings are as of: a past snapshot, or today (also in baseline compare, which marks the change).
    val shown = if (compare) null else at
    val sheet = sheetOf(s, focus)

    // The stand-up stage gets the room to itself: the windows step aside while it is open and come back after.
    // Only what was minimized is listed, so the stage never brings back a window that was not open.
    LaunchedEffect(stageOpen) {
        if (stageOpen) {
            val others = listOf(TABLE_ID, CARD_ID).filter { navigator.minimizeWindowContainer(it, it) }
            BlueprintStore.hiddenForStage = others + listOfNotNull(SHEET_ID.takeIf { navigator.minimizeWindowContainer() })
        }
    }

    // The tour plays by itself on the first launch only; after that it waits under Tour.
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(TOURED, false)) {
            prefs.edit().putBoolean(TOURED, true).apply()
            BlueprintStore.startTour()
        }
    }

    Box(modifier.background(Brush.radialGradient(listOf(Palette.paperHi, Palette.paper, Palette.paperLo)))) {
        Column(Modifier.fillMaxSize().padding(start = 28.dp, end = 24.dp, top = 22.dp, bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SheetTitle(sheet, "${s.lens(lens).name.uppercase()} LENS", Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (focus != null) Button(onClick = { BlueprintStore.up() }, modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "Zoom out" }) { Text("Up") }
                    Button(onClick = { BlueprintStore.nextInTrouble() }) { Text("Next in trouble") }
                    Button(onClick = { BlueprintStore.runScan() }, enabled = mode !is Mode.Scan) { Text("Scan") }
                    Button(onClick = { BlueprintStore.playNight() }, enabled = mode !is Mode.Night, modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "Replay the night" }) { Text("Night") }
                    Button(onClick = { navigator.openWindowContainer(TABLE_ID, TABLE_ID, Bundle()) }) { Text("Table") }
                    Button(onClick = { navigator.openWindowContainer(CARD_ID, CARD_ID, Bundle()) }) { Text("Decisions") }
                    Button(onClick = {
                        BlueprintStore.standupReset()
                        BlueprintStore.setStageOpen(true)
                        scope.launch { navigator.openStage(id = STAGE_ID, style = StageStyle.Full) }
                    }) { Text("Stand-up") }
                    Button(onClick = { BlueprintStore.startTour() }, enabled = mode !is Mode.Tour) { Text("Tour") }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                LensPicker(s, lens)
                Spacer(Modifier.weight(1f))
                TimeBar(s, atId, compare)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                LevelStrip(sheet, focus)
                Spacer(Modifier.weight(1f))
                Button(
                    size = ButtonDefaults.Small,
                    onClick = { Palette.choose(context, Theme.entries[(Palette.theme.ordinal + 1) % Theme.entries.size]) },
                    modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "Change theme, now ${Palette.theme.label}" },
                ) { Text(Palette.theme.label) }
                Spacer(Modifier.width(20.dp))
                KeyPlan(s, focus)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.weight(1f).fillMaxWidth()) {
                PlanCanvas(s, lens, focus, decided, scan, at, compare, Modifier.weight(1f).fillMaxHeight(), preview)
                val f = focus
                when {
                    f?.tileId != null -> { Spacer(Modifier.width(14.dp)); FeatureSheet(s, f.tileId, lens, decided, scan.revealed(lens), shown, Modifier.width(PANEL_W).fillMaxHeight()) }
                    f != null && f.roomId == null -> { Spacer(Modifier.width(14.dp)); WingPanel(s, f.wingId, lens, decided, scan.revealed(lens), shown, Modifier.width(PANEL_W).fillMaxHeight()) }
                    // The whole site: the decision queue beside the plan, as on a desk.
                    f == null -> { Spacer(Modifier.width(14.dp)); QueuePanel(s, decided, { navigator.openWindowContainer(CARD_ID, CARD_ID, Bundle()) }, Modifier.width(QUEUE_W).fillMaxHeight()) }
                }
            }
            Spacer(Modifier.height(10.dp))
            GlimBar(s, glim, mode, lens, focus, decided, scan.revealed(lens), shown, preview)
        }
    }
}

/**
 * Every lens, General first, as toggles carrying the lens's glyph and short code. Each announces itself to
 * accessibility by its name, so it can be driven by name.
 */
@Composable
private fun LensPicker(site: Site, lens: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        site.lenses.forEach { l ->
            val on = l.id == lens
            ToggleButton(
                checked = on,
                onCheckedChange = { BlueprintStore.setLens(l.id) },
                modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "${l.name} lens" },
            ) {
                LensGlyphIcon(l.glyph, if (on) Palette.accent else Palette.ink2, 16.dp, heavy = on)
                Spacer(Modifier.width(6.dp))
                Text(l.short, fontSize = 13.sp, fontFamily = Type.mono, fontWeight = FontWeight.Medium, color = if (on) Palette.accent else Palette.ink2)
            }
        }
    }
}

/**
 * Time: the past snapshots, oldest on the left, then today. Picking one shows the site as it read then; Compare shows
 * today instead, marking what got better or worse since the snapshot picked.
 */
@Composable
private fun TimeBar(site: Site, atId: String?, compare: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        site.snapshots.reversed().forEachIndexed { _, snap ->
            val on = snap.id == atId
            val weeks = site.snapshots.indexOf(snap) + 1
            ToggleButton(
                checked = on,
                onCheckedChange = { BlueprintStore.setAt(if (on) null else snap.id) },
                modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = snap.label },
            ) { Text("-${weeks}w", fontSize = 13.sp, fontFamily = Type.mono, fontWeight = FontWeight.Medium, color = if (on) Palette.amber else Palette.ink2) }
        }
        ToggleButton(
            checked = atId == null,
            onCheckedChange = { BlueprintStore.setAt(null) },
            modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "Today" },
        ) { Text("Now", fontSize = 13.sp, fontFamily = Type.mono, fontWeight = FontWeight.Medium, color = if (atId == null) Palette.accent else Palette.ink2) }
        Spacer(Modifier.width(6.dp))
        ToggleButton(
            checked = compare,
            enabled = atId != null,
            onCheckedChange = { BlueprintStore.setCompare(it) },
            modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "Baseline compare" },
        ) { Text("Compare", fontSize = 13.sp, fontFamily = Type.sans, fontWeight = FontWeight.Medium, color = if (compare) Palette.mint else if (atId != null) Palette.ink2 else Palette.ink4) }
    }
}

/**
 * Glim's latest line, and beside it the counts where you are, the tour's controls while it runs, or the night's
 * progress while it replays. One replay runs at a time, so the bar shows the controls of the one that runs.
 */
@Composable
private fun GlimBar(
    site: Site, glim: GlimLine, mode: Mode, lens: String, focus: Focus?,
    decided: Map<String, Verdict>, revealed: Float, shown: Snapshot?, preview: String?,
) {
    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        GlimCaption(glim, Modifier.weight(1f))
        Spacer(Modifier.width(20.dp))
        when (mode) {
            is Mode.Tour -> {
                val tour = mode.step
                Text("TOUR  ${tour + 1} OF ${site.tour.size}", fontSize = 12.sp, fontFamily = Type.mono, letterSpacing = 0.08.em, color = Palette.amber)
                Spacer(Modifier.width(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { BlueprintStore.tourStep(-1) }, enabled = tour > 0, modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "Previous tour step" }) { Text("Back") }
                    Button(onClick = { BlueprintStore.tourStep(1) }, modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "Tour step forward" }) { Text(if (tour + 1 < site.tour.size) "Next" else "Done") }
                    Button(onClick = { BlueprintStore.endTour() }) { Text("End tour") }
                }
            }
            is Mode.Night -> {
                Text("NIGHT  ${mode.event + 1} OF ${site.night.size}", fontSize = 12.sp, fontFamily = Type.mono, letterSpacing = 0.08.em, color = Palette.scan)
                Spacer(Modifier.width(14.dp))
                Button(onClick = { BlueprintStore.stopNight() }, modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "Stop the night" }) { Text("Stop") }
            }
            Mode.Idle, is Mode.Scan -> Counts(site, lens, focus, decided, revealed, shown, preview)
        }
    }
}

/**
 * The counts where you are. Under a preview of an approval not yet made (today only), trouble reads before and after
 * and the second line says nothing is decided yet.
 */
@Composable
private fun Counts(site: Site, lens: String, focus: Focus?, decided: Map<String, Verdict>, revealed: Float, shown: Snapshot?, preview: String?) {
    val rooms = focus?.roomId?.let { listOfNotNull(site.room(it)) } ?: focus?.wingId?.let { site.roomsIn(it) } ?: site.rooms
    val trouble = rooms.sumOf { site.trouble(it.id, lens, decided, revealed, shown) }
    if (shown == null && preview != null) {
        val after = rooms.sumOf { site.trouble(it.id, lens, site.previewing(decided, preview), revealed) }
        Column(horizontalAlignment = Alignment.End) {
            Text("$trouble → $after in trouble", fontSize = 14.sp, fontFamily = Type.sans, fontWeight = FontWeight.SemiBold, color = if (after < trouble) Palette.mint else Palette.ink2)
            Text("PREVIEW  ·  IF APPROVED  ·  NOTHING DECIDED", fontSize = 12.sp, fontFamily = Type.mono, letterSpacing = 0.08.em, color = Palette.mint)
        }
        return
    }
    val deferred by BlueprintStore.deferred.collectAsState()
    Column(horizontalAlignment = Alignment.End) {
        if (shown != null) {
            // The past: trouble as it was; findings and decisions belong to today.
            Text("$trouble in trouble", fontSize = 14.sp, fontFamily = Type.sans, fontWeight = FontWeight.SemiBold, color = if (trouble > 0) Palette.redText else Palette.ink2)
            Text("AS OF ${shown.date}", fontSize = 12.sp, fontFamily = Type.mono, letterSpacing = 0.08.em, color = Palette.amber)
        } else {
            val findings = rooms.sumOf { site.findingsIn(it.id, lens, decided).size }
            val waiting = site.queue(decided, deferred).size
            Text("$trouble in trouble  ·  $findings findings", fontSize = 14.sp, fontFamily = Type.sans, fontWeight = FontWeight.SemiBold, color = if (trouble > 0) Palette.redText else Palette.ink2)
            Text(if (waiting > 0) "$waiting decisions wait for you" else "No decision waits", fontSize = 13.sp, fontFamily = Type.sans, color = if (waiting > 0) Palette.amber else Palette.ink2)
        }
    }
}

private val PANEL_W = 340.dp
/** Narrower than the zoomed panels: at site level the plan needs the width for thirteen rooms' names. */
private val QUEUE_W = 270.dp
private const val PREFS = "dp"
private const val TOURED = "toured"
