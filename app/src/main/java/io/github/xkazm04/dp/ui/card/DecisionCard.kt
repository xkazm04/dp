package io.github.xkazm04.dp.ui.card

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.pico.spatial.ui.design.ToggleButton
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.Text
import io.github.xkazm04.dp.contract.morning.CardTone
import io.github.xkazm04.dp.contract.morning.MorningCard
import io.github.xkazm04.dp.model.Impact
import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.model.Verdict
import io.github.xkazm04.dp.state.BlueprintStore
import io.github.xkazm04.dp.state.Mood
import io.github.xkazm04.dp.ui.common.GlimCaption
import io.github.xkazm04.dp.ui.common.GlimLamp
import io.github.xkazm04.dp.ui.common.LensGlyphIcon
import io.github.xkazm04.dp.ui.common.Palette
import io.github.xkazm04.dp.ui.common.Type

/** The decision card: Glim with the one decision the swarm needs from you, and the queue behind it. */
@Composable
fun DecisionCard(modifier: Modifier = Modifier) {
    val site by BlueprintStore.site.collectAsState()
    val decided by BlueprintStore.decided.collectAsState()
    val deferred by BlueprintStore.deferred.collectAsState()
    val glim by BlueprintStore.glim.collectAsState()
    val lensId by BlueprintStore.lens.collectAsState()
    val preview by BlueprintStore.preview.collectAsState()
    var ledger by remember { mutableStateOf(false) }
    val s = site ?: return
    val queue = s.queue(decided, deferred)
    val card = queue.firstOrNull()
    val urgent = card?.tone == CardTone.BAD
    val edge = if (urgent) Palette.red else Palette.amber

    Column(modifier.background(Brush.verticalGradient(listOf(Palette.paperHi, Palette.paper, Palette.paperLo)))) {
        Box(Modifier.fillMaxWidth().height(4.dp).background(if (card == null) Palette.mint else edge))
        Column(Modifier.fillMaxSize().padding(start = 28.dp, end = 28.dp, top = 22.dp, bottom = 22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlimLamp(if (urgent) Mood.ALERT else Mood.IDLE)
                Spacer(Modifier.size(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("GLIM", fontSize = 18.sp, fontFamily = Type.sans, fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.em, color = Palette.inkHi)
                    Text(if (card == null) "Nothing waits for you." else "One decision needs you.", fontSize = 14.sp, fontFamily = Type.sans, color = Palette.ink2)
                }
                // Two faces: the one decision on top of the queue, and the ledger of every finding, read only.
                ToggleButton(checked = !ledger, onCheckedChange = { ledger = false }) {
                    Text("Decide", fontSize = 13.sp, fontFamily = Type.sans, color = if (!ledger) Palette.accent else Palette.ink2)
                }
                Spacer(Modifier.width(6.dp))
                ToggleButton(checked = ledger, onCheckedChange = { ledger = true }) {
                    Text("Ledger", fontSize = 13.sp, fontFamily = Type.sans, color = if (ledger) Palette.accent else Palette.ink2)
                }
            }
            Spacer(Modifier.height(20.dp))
            if (ledger) {
                Ledger(s, lensId, decided, Modifier.weight(1f))
                return@Column
            }
            if (card == null) {
                Text("The queue is clear. The swarm carries on with what you approved.", fontSize = 18.sp, fontFamily = Type.sans, color = Palette.ink)
                Spacer(Modifier.height(16.dp))
                Tally(decided)
                Spacer(Modifier.weight(1f))
                GlimCaption(glim, lamp = 28.dp, textSize = 14.sp)
                return@Column
            }
            val d = card.decision!!
            val lens = s.openFindings.firstOrNull { it.id == d.proposal }?.lens?.let { s.lens(it) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                lens?.let { LensGlyphIcon(it.glyph, edge, 15.dp, heavy = urgent); Spacer(Modifier.width(8.dp)) }
                val position = s.decisionCards.indexOf(card) + 1
                val kicker = listOfNotNull("DECISION $position OF ${s.decisionCards.size}", lens?.name?.uppercase(), if (urgent) "STOP-SHIP" else null)
                Text(kicker.joinToString("  ·  "), fontSize = 12.sp, fontFamily = Type.mono, letterSpacing = 0.08.em, color = edge)
            }
            // The decision and what Approve would change scroll when they outgrow the card; the answers stay put below.
            val scroll = remember(d.proposal) { ScrollState(0) }
            Column(Modifier.weight(1f).verticalScroll(scroll)) {
                Spacer(Modifier.height(8.dp))
                Text(card.headline, fontSize = 24.sp, fontFamily = Type.sans, fontWeight = FontWeight.SemiBold, color = Palette.inkHi)
                s.roomOfCard(card)?.let { s.room(it)?.name }?.let {
                    Text("in $it", fontSize = 15.sp, fontFamily = Type.sans, color = Palette.ink2)
                }
                Spacer(Modifier.height(10.dp))
                // The deck's first line repeats the queue position and room shown above, so the card starts at the second.
                card.lines.drop(1).forEach { line -> Text(line.text, fontSize = 15.sp, fontFamily = Type.sans, color = tone(line.tone)) }
                Spacer(Modifier.height(14.dp))
                d.brief?.let { brief ->
                    brief.lines.forEach { Text("·  $it", fontSize = 14.sp, fontFamily = Type.sans, color = Palette.ink2) }
                    brief.recommend?.let {
                        Spacer(Modifier.height(14.dp))
                        Row(Modifier.height(IntrinsicSize.Min)) {
                            Box(Modifier.width(3.dp).fillMaxHeight().background(Palette.mint))
                            Spacer(Modifier.width(10.dp))
                            Text(it, fontSize = 16.sp, fontFamily = Type.sans, fontWeight = FontWeight.Medium, color = Palette.mint)
                        }
                    }
                }
                s.impact(d.proposal, decided)?.let {
                    Spacer(Modifier.height(16.dp))
                    ApproveChanges(s, it, showing = preview == d.proposal)
                }
            }
            Spacer(Modifier.height(12.dp))
            if (d.proposal in deferred) {
                Text("DEFERRED  ·  BACK AGAIN", fontSize = 11.sp, fontFamily = Type.mono, letterSpacing = 0.08.em, color = Palette.amber)
                Spacer(Modifier.height(8.dp))
            }
            Verdicts(card)
            Spacer(Modifier.height(10.dp))
            Text(
                if (queue.size > 1) "${queue.size - 1} more behind it" else "The last one in the queue",
                fontSize = 12.sp, fontFamily = Type.mono, letterSpacing = 0.06.em, color = Palette.ink3,
            )
        }
    }
}

/**
 * What Approve would change, read before the verdict: the lenses it clears on the feature, each room's trouble before
 * and after, the site's, the lenses where the feature stays in trouble, and what needs it. Every figure is counted from
 * the bake ([Site.impact]). Show on plan puts that after-state on the sheet without deciding anything.
 */
@Composable
private fun ApproveChanges(site: Site, impact: Impact, showing: Boolean) {
    fun lenses(ids: List<String>) = ids.joinToString("  ·  ") { site.lens(it).name }
    fun moves(rows: List<Triple<String, Int, Int>>) = rows.joinToString("   ") { (l, b, a) -> "${site.lens(l).name} $b → $a" }
    val line = Modifier.padding(top = 3.dp)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("WHAT APPROVE CHANGES", modifier = Modifier.weight(1f), fontSize = 12.sp, fontFamily = Type.mono, letterSpacing = 0.08.em, color = Palette.ink2)
        ToggleButton(
            checked = showing,
            onCheckedChange = { BlueprintStore.preview(if (it) impact.proposal else null) },
            modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "Show on plan" },
        ) { Text("Show on plan", fontSize = 13.sp, fontFamily = Type.sans, color = if (showing) Palette.mint else Palette.ink2) }
    }
    val feature = site.tile(impact.feature)?.name ?: impact.feature
    if (impact.rows.isEmpty()) {
        Text("$feature: an earlier approval already cleared it under ${lenses(impact.clears)}. Nothing more drops.", modifier = line, fontSize = 14.sp, fontFamily = Type.sans, color = Palette.ink2)
        return
    }
    Text("Clears $feature under ${lenses(impact.clears)}", modifier = line, fontSize = 14.sp, fontFamily = Type.sans, fontWeight = FontWeight.Medium, color = Palette.mint)
    impact.rows.groupBy { it.room }.forEach { (room, rows) ->
        Text("${site.room(room)?.name ?: room}   ${moves(rows.map { Triple(it.lens, it.before, it.after) })}", modifier = line, fontSize = 13.sp, fontFamily = Type.mono, color = Palette.ink)
    }
    val siteMoves = site.lenses.map { it.id }.filter { impact.siteAfter[it] != impact.siteBefore[it] }
        .map { Triple(it, impact.siteBefore[it] ?: 0, impact.siteAfter[it] ?: 0) }
    Text("Site   ${moves(siteMoves)}", modifier = line, fontSize = 13.sp, fontFamily = Type.mono, color = Palette.ink)
    if (impact.stillIn.isNotEmpty()) {
        Text("Stays in trouble under ${lenses(impact.stillIn)}", modifier = line, fontSize = 14.sp, fontFamily = Type.sans, color = Palette.amber)
    }
    if (impact.neededBy.isNotEmpty()) {
        Text("Needed by ${impact.neededBy.joinToString(", ") { site.tile(it)?.name ?: it }}", modifier = line, fontSize = 14.sp, fontFamily = Type.sans, color = Palette.ink2)
    }
}

/**
 * The four answers to a decision. Approve and Decline are final; Defer sends it to the back of the queue; Hold parks it
 * with the finding left open. Decline is always there and always free.
 */
@Composable
fun Verdicts(card: MorningCard, modifier: Modifier = Modifier, large: Boolean = true, onDecided: () -> Unit = {}) {
    fun pick(v: Verdict) { BlueprintStore.decide(card, v); onDecided() }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Answer("Approve", large) { pick(Verdict.APPROVED) }
            Answer("Decline", large) { pick(Verdict.DECLINED) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { pick(Verdict.DEFERRED) }, modifier = Modifier.weight(1f)) { Text("Defer") }
            Button(onClick = { pick(Verdict.HELD) }, modifier = Modifier.weight(1f)) { Text("Hold") }
        }
    }
}

@Composable
private fun RowScope.Answer(label: String, large: Boolean, onClick: () -> Unit) {
    if (large) Button(onClick = onClick, modifier = Modifier.weight(1f), size = ButtonDefaults.Max) { Text(label) }
    else Button(onClick = onClick, modifier = Modifier.weight(1f)) { Text(label) }
}

/** What you decided this session, by verdict. */
@Composable
fun Tally(decided: Map<String, Verdict>) {
    fun n(v: Verdict) = decided.values.count { it == v }
    Text(
        "APPROVED ${n(Verdict.APPROVED)}  ·  HELD ${n(Verdict.HELD)}  ·  DECLINED ${n(Verdict.DECLINED)}",
        fontSize = 12.sp, fontFamily = Type.mono, letterSpacing = 0.08.em, color = Palette.ink2,
    )
}

private fun tone(t: CardTone?): Color =
    when (t) {
        CardTone.BAD -> Palette.redText
        CardTone.WARN -> Palette.amber
        CardTone.GOOD -> Palette.mint
        else -> Palette.ink
    }
