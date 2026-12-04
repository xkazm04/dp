package io.github.xkazm04.dp.ui.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Text
import io.github.xkazm04.dp.contract.bake.FeatureStage
import io.github.xkazm04.dp.contract.bake.Reading
import io.github.xkazm04.dp.contract.bake.Snapshot
import io.github.xkazm04.dp.contract.plan.PlanTileHealthValue as Health
import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.model.Verdict
import io.github.xkazm04.dp.state.BlueprintStore
import io.github.xkazm04.dp.ui.common.LensGlyphIcon
import io.github.xkazm04.dp.ui.common.Palette
import io.github.xkazm04.dp.ui.common.Type

/** The panel beside the plan: a plate of the paper's deepest tone, with a thin edge. */
@Composable
fun SidePanel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(14.dp))
            .background(Palette.paperLo.copy(alpha = 0.92f))
            .border(1.dp, Palette.glassEdge.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(18.dp)
    ) { content() }
}

/** At wing level: the wing's rooms with their trouble under the lens. Tap one to walk in. */
@Composable
fun WingPanel(site: Site, wingId: String, lens: String, decided: Map<String, Verdict>, revealed: Float, shown: Snapshot? = null, modifier: Modifier = Modifier) {
    val wing = site.wing(wingId) ?: return
    SidePanel(modifier) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Kicker("WING ${wing.letter}  ·  ${site.lens(lens).name.uppercase()}")
            Text(wing.name, fontSize = 24.sp, fontFamily = Type.sans, fontWeight = FontWeight.SemiBold, color = Palette.inkHi)
            Spacer(Modifier.height(14.dp))
            site.roomsIn(wingId).forEach { room ->
                val n = site.trouble(room.id, lens, decided, revealed, shown)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) { BlueprintStore.focusRoom(room.id) }
                        .semantics(mergeDescendants = true) { contentDescription = "${room.name}, $n in trouble" }
                        .padding(vertical = 10.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(room.name, fontSize = 17.sp, fontFamily = Type.sans, fontWeight = FontWeight.Medium, color = Palette.ink)
                        Text("${site.tilesInRoom(room.id).size} features", fontSize = 12.sp, fontFamily = Type.mono, color = Palette.ink3)
                    }
                    Text(if (n > 0) "$n in trouble" else "calm", fontSize = 14.sp, fontFamily = Type.sans, fontWeight = FontWeight.SemiBold, color = if (n > 0) Palette.redText else Palette.ink3)
                }
            }
        }
    }
}

/**
 * At feature level: the feature's sheet. Its stage, what the current lens reads and why, what would clear it, every
 * lens at a glance, and what it depends on and what depends on it. Every place named is a way in.
 */
@Composable
fun FeatureSheet(site: Site, tileId: String, lens: String, decided: Map<String, Verdict>, revealed: Float, shown: Snapshot? = null, modifier: Modifier = Modifier) {
    val tile = site.tile(tileId) ?: return
    val f = site.feature(tileId)
    val room = site.roomOfTile(tileId)?.let { site.room(it) }
    val bay = site.bayOfTile(tileId)
    val l = site.lens(lens)
    val health = site.health(tile, lens, shown)
    val reading = site.reading(tileId, lens)
    val cleared = shown == null && site.cleared(tileId, lens, decided)
    // While a scan replays under this lens, the reading waits for the line, as it does on the plan.
    val read = site.swept(tileId, revealed)
    SidePanel(modifier) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Kicker(listOfNotNull("FEATURE", bay?.name?.uppercase(), room?.name?.uppercase()).joinToString("  ·  "))
            Text(tile.name, fontSize = 24.sp, fontFamily = Type.sans, fontWeight = FontWeight.SemiBold, color = Palette.inkHi)
            f?.let { StageLine(it.stage, it.progress, it.rollout) }

            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                LensGlyphIcon(l.glyph, Palette.mark(health), 16.dp, heavy = health == Health.BAD)
                Spacer(Modifier.width(8.dp))
                Kicker("UNDER ${l.name.uppercase()}  ·  ${if (read) word(health) else "SCANNING"}", color = if (!read) Palette.scan else if (cleared) Palette.mint else Palette.mark(health))
            }
            Spacer(Modifier.height(6.dp))
            when {
                shown != null -> Text("This is how it read on ${shown.date}. Today it reads ${word(site.health(tile, lens)).lowercase()}.", fontSize = 15.sp, fontFamily = Type.sans, color = Palette.amber)
                !read -> Text("The scan line has not reached it yet.", fontSize = 15.sp, fontFamily = Type.sans, color = Palette.ink2)
                cleared -> Text("Cleared by your approval. It leaves trouble once the swarm has built it.", fontSize = 15.sp, fontFamily = Type.sans, color = Palette.mint)
                reading != null -> Why(reading)
                health == Health.GOOD -> Text("Reads good.", fontSize = 15.sp, fontFamily = Type.sans, color = Palette.ink)
                else -> Text(if (health == Health.NA) "This lens does not apply here." else "Not measured yet under this lens.", fontSize = 15.sp, fontFamily = Type.sans, color = Palette.ink2)
            }

            Spacer(Modifier.height(18.dp))
            Kicker("EVERY LENS")
            Spacer(Modifier.height(4.dp))
            site.lenses.forEach { each ->
                val on = each.id == lens
                val h = if (on && !read) Health.UNMEASURED else site.health(tile, each.id, shown)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                        .background(if (on) Palette.accent.copy(alpha = 0.10f) else Color.Transparent)
                        .clickable(role = Role.Button) { BlueprintStore.setLens(each.id) }
                        .semantics(mergeDescendants = true) { contentDescription = "${each.name} lens, ${word(h).lowercase()}" }
                        .padding(vertical = 5.dp, horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LensGlyphIcon(each.glyph, Palette.mark(h), 14.dp, heavy = h == Health.BAD)
                    Spacer(Modifier.width(10.dp))
                    Text(each.name, Modifier.weight(1f), fontSize = 14.sp, fontFamily = Type.sans, color = if (on) Palette.accent else Palette.ink)
                    Text(word(h), fontSize = 11.sp, fontFamily = Type.mono, letterSpacing = 0.06.em, color = Palette.mark(h))
                }
            }

            val d = site.depends(tileId)
            if (d.on.isNotEmpty()) { Spacer(Modifier.height(16.dp)); Kicker("DEPENDS ON"); Places(site, d.on) }
            if (d.by.isNotEmpty()) { Spacer(Modifier.height(16.dp)); Kicker("NEEDED BY"); Places(site, d.by) }
        }
    }
}

@Composable
private fun Why(r: Reading) {
    Text("${r.why}.", fontSize = 15.sp, fontFamily = Type.sans, color = Palette.ink)
    Spacer(Modifier.height(12.dp))
    Kicker("WHAT CLEARS IT")
    Spacer(Modifier.height(4.dp))
    if (r.clears.isEmpty()) {
        Text("Nothing is proposed yet. The next scan may raise a finding.", fontSize = 14.sp, fontFamily = Type.sans, color = Palette.ink2)
    }
    r.clears.forEach { c ->
        Row(Modifier.height(IntrinsicSize.Min).padding(vertical = 4.dp)) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(Palette.mint))
            Spacer(Modifier.width(10.dp))
            Column {
                Text(c.title, fontSize = 14.sp, fontFamily = Type.sans, fontWeight = FontWeight.Medium, color = Palette.mint)
                if (c.impact.isNotBlank()) Text(c.impact, fontSize = 13.sp, fontFamily = Type.sans, color = Palette.ink2)
            }
        }
    }
}

/** Features named as places to go: tap one to open its sheet. */
@Composable
private fun Places(site: Site, ids: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        ids.forEach { id ->
            val name = site.tile(id)?.name ?: id
            val where = site.roomOfTile(id)?.let { site.room(it)?.name }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button) { BlueprintStore.focusTile(id) }
                    .semantics(mergeDescendants = true) { contentDescription = "Go to $name" }
                    .padding(vertical = 5.dp, horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("→", fontSize = 14.sp, fontFamily = Type.mono, color = Palette.accent)
                Spacer(Modifier.width(8.dp))
                Text(name, Modifier.weight(1f), fontSize = 14.sp, fontFamily = Type.sans, color = Palette.ink)
                where?.let { Text(it, fontSize = 11.sp, fontFamily = Type.sans, color = Palette.ink3) }
            }
        }
    }
}

@Composable
private fun StageLine(stage: FeatureStage, progress: Int?, rollout: Int?) {
    val pct = progress ?: rollout
    Spacer(Modifier.height(6.dp))
    Text(stageWord(stage, progress, rollout), fontSize = 12.sp, fontFamily = Type.mono, letterSpacing = 0.08.em, color = Palette.ink2)
    if (pct != null) {
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(4.dp).background(Palette.ink.copy(alpha = 0.12f))) {
            Box(Modifier.fillMaxWidth(pct / 100f).height(4.dp).background(if (stage == FeatureStage.IN_DEV) Palette.mint else Palette.ink2))
        }
    }
}

@Composable
private fun Kicker(text: String, color: Color = Palette.ink2) {
    Text(text, fontSize = 11.sp, fontFamily = Type.mono, letterSpacing = 0.08.em, color = color)
}

private fun word(h: Health): String =
    when (h) {
        Health.BAD -> "BAD"
        Health.WATCH -> "WATCH"
        Health.GOOD -> "GOOD"
        Health.UNMEASURED -> "NOT MEASURED"
        Health.NA -> "N/A"
    }
