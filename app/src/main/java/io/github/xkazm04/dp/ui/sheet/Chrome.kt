package io.github.xkazm04.dp.ui.sheet

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.Text
import io.github.xkazm04.dp.contract.morning.CardTone
import io.github.xkazm04.dp.contract.plan.PlanBox
import io.github.xkazm04.dp.model.LEVELS
import io.github.xkazm04.dp.model.Sheet
import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.model.Verdict
import io.github.xkazm04.dp.state.BlueprintStore
import io.github.xkazm04.dp.state.Focus
import io.github.xkazm04.dp.ui.common.LensGlyphIcon
import io.github.xkazm04.dp.ui.common.Palette
import io.github.xkazm04.dp.ui.common.Type

/**
 * The sheet's title, as a drawing set heads a sheet: the sheet number and the project in small capitals (the number
 * first, so a narrow header never cuts it), the sheet's title (which names the place), then the lens and what the
 * sheet holds.
 */
@Composable
fun SheetTitle(sheet: Sheet, lens: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text("SHEET ${sheet.number}  ·  PROJECT KETTLE  ·  DRAWING SET", fontSize = 11.sp, fontFamily = Type.mono, letterSpacing = 0.12.em, color = Palette.ink3, maxLines = 1)
        Text(sheet.title, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = Type.sans, letterSpacing = 0.06.em, color = Palette.inkHi, maxLines = 1)
        Text("$lens  ·  ${sheet.holds}", fontSize = 12.sp, fontFamily = Type.mono, letterSpacing = 0.08.em, color = Palette.ink2, maxLines = 1)
    }
}

/**
 * The level strip: L0 site to L4 feature, the level you are on lit, the ones above it a tap away, the ones below it
 * faint. The bay is a level of the set, not a stop: from a feature, the bay goes back to its room.
 */
@Composable
fun LevelStrip(sheet: Sheet, focus: Focus?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("LEVEL", fontSize = 11.sp, fontFamily = Type.mono, letterSpacing = 0.12.em, color = Palette.ink3)
        Spacer(Modifier.width(6.dp))
        LEVELS.forEachIndexed { i, name ->
            if (i > 0) Text("›", fontSize = 12.sp, fontFamily = Type.mono, color = Palette.ink4)
            val here = i == sheet.level
            val above = i < sheet.level && !(i == 3 && sheet.level < 3)
            val go: (() -> Unit)? = when {
                !above -> null
                i == 0 -> ({ BlueprintStore.focusSite() })
                i == 1 -> focus?.let { f -> { BlueprintStore.focusWing(f.wingId) } }
                else -> focus?.roomId?.let { r -> { BlueprintStore.focusRoom(r) } }
            }
            val shape = RoundedCornerShape(6.dp)
            Box(
                Modifier.clip(shape)
                    .background(if (here) Palette.accent.copy(alpha = 0.16f) else Palette.paperLo.copy(alpha = 0f))
                    .then(if (go != null) Modifier.clickable(onClick = go) else Modifier)
                    .clearAndSetSemantics {
                        contentDescription = "Level $i, ${name.lowercase()}" + if (here) ", here" else ""
                        if (go != null) role = Role.Button
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    "L$i $name", fontSize = 12.sp, fontFamily = Type.mono, letterSpacing = 0.08.em,
                    fontWeight = if (here) FontWeight.SemiBold else FontWeight.Normal,
                    color = when { here -> Palette.accent; go != null -> Palette.ink; else -> Palette.ink4 },
                )
            }
        }
    }
}

/**
 * The key plan: the whole site in miniature, wings outlined, the place you are on filled, so a zoomed sheet still says
 * where in the building it is.
 */
@Composable
fun KeyPlan(site: Site, focus: Focus?) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics { contentDescription = "Key plan" }) {
        Text("KEY PLAN", fontSize = 11.sp, fontFamily = Type.mono, letterSpacing = 0.12.em, color = Palette.ink3)
        Spacer(Modifier.width(10.dp))
        Canvas(Modifier.size(width = 132.dp, height = 40.dp)) {
            val s = minOf(size.width / site.width.toFloat(), size.height / site.depth.toFloat())
            val ox = (size.width - site.width.toFloat() * s) / 2
            val oy = (size.height - site.depth.toFloat() * s) / 2
            fun r(b: PlanBox) = Rect(ox + b.x.toFloat() * s, oy + b.y.toFloat() * s, ox + (b.x + b.w).toFloat() * s, oy + (b.y + b.h).toFloat() * s)
            val here = focus?.roomId?.let { site.room(it)?.box } ?: focus?.wingId?.let { site.wing(it)?.box }
            site.rooms.forEach { drawRect(Palette.ink4.copy(alpha = 0.5f), r(it.box).topLeft, r(it.box).size, style = Stroke(0.8f)) }
            site.wings.forEach { drawRect(Palette.ink2, r(it.box).topLeft, r(it.box).size, style = Stroke(1.2f)) }
            here?.let { drawRect(Palette.accent.copy(alpha = 0.55f), r(it).topLeft, r(it).size) }
            if (here == null) drawRect(Palette.accent.copy(alpha = 0.18f), Offset(ox, oy), androidx.compose.ui.geometry.Size(site.width.toFloat() * s, site.depth.toFloat() * s))
        }
    }
}

/**
 * At site level, beside the plan: the decisions waiting for you, in queue order. Each names its lens, what it is, where
 * and how risky; tap one to open its feature on the sheet, or open the decision card.
 */
@Composable
fun QueuePanel(site: Site, decided: Map<String, Verdict>, onOpenCard: () -> Unit, modifier: Modifier = Modifier) {
    val deferred by BlueprintStore.deferred.collectAsState()
    val queue = site.queue(decided, deferred)
    SidePanel(modifier) {
        Column {
            Text("DECISIONS WAITING", fontSize = 12.sp, fontFamily = Type.mono, letterSpacing = 0.12.em, color = Palette.amber)
            Text(if (queue.isEmpty()) "The queue is clear." else "${queue.size} for you, most urgent first", fontSize = 14.sp, fontFamily = Type.sans, color = Palette.ink2)
            Spacer(Modifier.height(12.dp))
            queue.forEachIndexed { i, card ->
                val d = card.decision!!
                val finding = site.ledger.firstOrNull { it.id == d.proposal }
                val lens = finding?.lens?.let { site.lens(it) }
                val urgent = card.tone == CardTone.BAD
                val room = site.roomOfCard(card)?.let { site.room(it)?.name }
                val feature = site.featureOfCard(card)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(Palette.paper.copy(alpha = 0.7f))
                        .clickable(enabled = feature != null) { feature?.let { BlueprintStore.focusTile(it) } }
                        .semantics(mergeDescendants = true) { contentDescription = "Decision ${i + 1}: ${card.headline}" }
                        .padding(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    lens?.let { LensGlyphIcon(it.glyph, if (urgent) Palette.red else Palette.amber, 16.dp, heavy = urgent) }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        val kicker = listOfNotNull(d.proposal.uppercase(), finding?.let { "RISK ${it.risk}" }, if (urgent) "STOP-SHIP" else null)
                        Text(kicker.joinToString("  ·  "), fontSize = 11.sp, fontFamily = Type.mono, letterSpacing = 0.08.em, color = if (urgent) Palette.redText else Palette.ink2)
                        Text(card.headline, fontSize = 15.sp, fontFamily = Type.sans, fontWeight = FontWeight.Medium, color = Palette.inkHi, maxLines = 2)
                        room?.let { Text("in $it", fontSize = 12.sp, fontFamily = Type.sans, color = Palette.ink2, maxLines = 1) }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            if (queue.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Button(onClick = onOpenCard, modifier = Modifier.fillMaxWidth()) { Text("Decide") }
            }
        }
    }
}
