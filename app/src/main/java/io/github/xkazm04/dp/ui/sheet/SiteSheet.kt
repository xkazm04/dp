package io.github.xkazm04.dp.ui.sheet

import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.ToggleButton
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.containers.StageStyle
import io.github.xkazm04.dp.CARD_ID
import io.github.xkazm04.dp.SHEET_ID
import io.github.xkazm04.dp.STAGE_ID
import io.github.xkazm04.dp.TABLE_ID
import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.model.Verdict
import io.github.xkazm04.dp.state.BlueprintStore
import io.github.xkazm04.dp.ui.common.LensGlyphIcon
import io.github.xkazm04.dp.ui.common.Palette
import io.github.xkazm04.dp.ui.common.Type
import kotlinx.coroutines.launch

/**
 * The site sheet: the plan as a crisp 2D drawing in the planar window. Text lives here, where it is sharpest. A header
 * with the place and the lens, the lens picker, the plan, and a status line.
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

    Box(modifier.background(Brush.radialGradient(listOf(Palette.paperHi, Palette.paper, Palette.paperLo)))) {
        Column(Modifier.fillMaxSize().padding(start = 28.dp, end = 24.dp, top = 22.dp, bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("KETTLE", fontSize = 26.sp, fontWeight = FontWeight.SemiBold, fontFamily = Type.sans, letterSpacing = 0.08.em, color = Palette.inkHi)
                    val where = focus?.let { f -> s.room(f.roomId)?.name } ?: "Whole site"
                    Text("${where.uppercase()}  ·  ${s.lens(lens).name.uppercase()} LENS", fontSize = 12.sp, fontFamily = Type.mono, letterSpacing = 0.08.em, color = Palette.ink2)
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
            Spacer(Modifier.height(14.dp))
            LensPicker(s, lens)
            Spacer(Modifier.height(10.dp))
            PlanCanvas(s, lens, focus?.roomId, focus?.tileId, decided, scan.progress, scan.started, Modifier.weight(1f).fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            StatusLine(s, lens, focus?.roomId, decided)
        }
    }
}

/**
 * Every lens, General first, as toggles carrying the lens's glyph and short code. Each announces itself to
 * accessibility as "<short> <name>", so it can be driven by name.
 */
@Composable
private fun LensPicker(site: Site, lens: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        site.lenses.forEach { l ->
            val on = l.id == lens
            ToggleButton(
                checked = on,
                onCheckedChange = { BlueprintStore.setLens(l.id) },
                modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "${l.short} ${l.name}" },
            ) {
                LensGlyphIcon(l.glyph, if (on) Palette.accent else Palette.ink2, 16.dp, heavy = on)
                Spacer(Modifier.width(6.dp))
                Text(l.short, fontSize = 13.sp, fontFamily = Type.mono, fontWeight = FontWeight.Medium, color = if (on) Palette.accent else Palette.ink2)
            }
        }
    }
}

@Composable
private fun StatusLine(site: Site, lens: String, roomId: String?, decided: Map<String, Verdict>) {
    val rooms = roomId?.let { listOfNotNull(site.room(it)) } ?: site.rooms
    val trouble = rooms.sumOf { site.trouble(it.id, lens, decided) }
    val findings = rooms.sumOf { site.findingsIn(it.id, lens, decided).size }
    val waiting = site.decisionCards.count { it.decision!!.proposal !in decided }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("$trouble features in trouble", fontSize = 15.sp, fontFamily = Type.sans, fontWeight = FontWeight.SemiBold, color = if (trouble > 0) Palette.redText else Palette.ink2)
        Spacer(Modifier.width(24.dp))
        Text("$findings open findings", fontSize = 15.sp, fontFamily = Type.sans, color = Palette.ink2)
        Spacer(Modifier.width(24.dp))
        Text("$waiting decisions wait for you", fontSize = 15.sp, fontFamily = Type.sans, fontWeight = FontWeight.Medium, color = if (waiting > 0) Palette.amber else Palette.ink2)
    }
}
