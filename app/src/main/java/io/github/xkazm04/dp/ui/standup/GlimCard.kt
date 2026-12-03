package io.github.xkazm04.dp.ui.standup

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Text
import io.github.xkazm04.dp.contract.morning.CardKind
import io.github.xkazm04.dp.contract.morning.CardTone
import io.github.xkazm04.dp.contract.morning.MorningCard
import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.model.Verdict
import io.github.xkazm04.dp.state.BlueprintStore
import io.github.xkazm04.dp.ui.card.Tally
import io.github.xkazm04.dp.ui.common.GlimCaption
import io.github.xkazm04.dp.ui.common.Palette
import io.github.xkazm04.dp.ui.common.Type

/**
 * Glim's card, floating above the table's far edge at eye height: the one panel of the stand-up. Dark glass with a lit
 * edge. On every card: where you are in the deck, the headline and what Glim says. On a decision: chips for the lens,
 * the risk and stop-ship, what Approve moves (the room's trouble before and after, from the bake), Glim's
 * recommendation and the answers: an amber Approve, a free Decline, and Defer and Hold.
 */
@Composable
fun GlimCard(site: Site, card: MorningCard, index: Int, count: Int, decided: Map<String, Verdict>, onDecided: () -> Unit) {
    val glim by BlueprintStore.glim.collectAsState()
    val d = card.decision
    val urgent = card.tone == CardTone.BAD
    Column(
        Modifier.width(760.dp).clip(RoundedCornerShape(18.dp))
            .background(Brush.verticalGradient(listOf(GLASS_HI, GLASS)))
            .border(1.5.dp, Palette.glassEdge.copy(alpha = 0.75f), RoundedCornerShape(18.dp))
            .padding(horizontal = 30.dp, vertical = 24.dp)
    ) {
        // The chips: where in the deck, then, on a decision, its lens, its risk and whether it stops the ship.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Chip("STAND-UP  ${index + 1} / $count", Palette.ink2)
            d?.let {
                val finding = site.ledger.firstOrNull { f -> f.id == it.proposal }
                finding?.lens?.let { l -> Chip("${site.lens(l).name.uppercase()} LENS", Palette.ink) }
                finding?.let { f -> Chip("RISK ${f.risk} / 10", Palette.amber, filled = true) }
                if (urgent) Chip("STOP-SHIP", Palette.redText)
                Spacer(Modifier.weight(1f))
                Text(it.proposal.uppercase(), fontSize = 14.sp, fontFamily = Type.mono, letterSpacing = 0.08.em, color = Palette.ink2)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(card.headline, fontSize = 30.sp, fontFamily = Type.sans, fontWeight = FontWeight.SemiBold, color = Palette.inkHi, maxLines = 3)
        site.roomOfCard(card)?.let { site.room(it)?.name }?.let {
            Text("in $it", fontSize = 17.sp, fontFamily = Type.sans, color = Palette.ink2)
        }
        Spacer(Modifier.height(10.dp))
        // A decision says what Approve moves; other cards say what Glim saw.
        val impact = d?.let { site.impact(it.proposal, decided) }
        val row = impact?.rows?.firstOrNull { r -> r.room == site.roomOfCard(card) } ?: impact?.rows?.firstOrNull()
        if (row != null) {
            Text("TROUBLE IN ${site.room(row.room)?.name?.uppercase()}  ·  ${site.lens(row.lens).name.uppercase()}", fontSize = 13.sp, fontFamily = Type.mono, letterSpacing = 0.1.em, color = Palette.ink2)
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${row.before}", fontSize = 40.sp, fontFamily = Type.mono, fontWeight = FontWeight.Medium, color = Palette.inkHi)
                Text("  →  ", fontSize = 26.sp, fontFamily = Type.mono, color = Palette.ink2)
                Text("${row.after}", fontSize = 40.sp, fontFamily = Type.mono, fontWeight = FontWeight.Medium, color = Palette.amber)
                Spacer(Modifier.width(14.dp))
                Text("IF APPROVED", fontSize = 13.sp, fontFamily = Type.mono, letterSpacing = 0.1.em, color = Palette.ink2, modifier = Modifier.padding(bottom = 8.dp))
            }
            Spacer(Modifier.height(6.dp))
        } else {
            card.lines.take(3).forEach {
                Text(it.text, fontSize = 18.sp, fontFamily = Type.sans, maxLines = 2, color = when (it.tone) { CardTone.BAD -> Palette.redText; CardTone.WARN -> Palette.amber; else -> Palette.ink })
            }
            if (card.kind == CardKind.CLOSE) { Spacer(Modifier.height(8.dp)); Tally(decided) }
            Spacer(Modifier.height(10.dp))
        }
        d?.brief?.recommend?.let {
            Text("Glim: $it", fontSize = 17.sp, fontFamily = Type.sans, fontWeight = FontWeight.Medium, color = Palette.mint, maxLines = 3)
            Spacer(Modifier.height(10.dp))
        }
        GlimCaption(glim, lamp = 26.dp, textSize = 16.sp)
        if (d != null) {
            Spacer(Modifier.height(16.dp))
            val verdict = decided[d.proposal]
            if (verdict == null || verdict == Verdict.DEFERRED) {
                fun pick(v: Verdict) { BlueprintStore.decide(card, v); onDecided() }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Answer("Approve", primary = true) { pick(Verdict.APPROVED) }
                    Answer("Decline") { pick(Verdict.DECLINED) }
                    Answer("Defer", small = true) { pick(Verdict.DEFERRED) }
                    Answer("Hold", small = true) { pick(Verdict.HELD) }
                }
            } else {
                Text("YOU ${verdict.name} THIS ONE", fontSize = 16.sp, fontFamily = Type.mono, letterSpacing = 0.1.em, color = if (verdict == Verdict.APPROVED) Palette.mint else Palette.ink2)
            }
        }
    }
}

/** A small outlined chip of mono capitals; [filled] tints it, for the one that matters most. */
@Composable
private fun Chip(text: String, color: Color, filled: Boolean = false) {
    Box(
        Modifier.clip(RoundedCornerShape(6.dp))
            .background(if (filled) color.copy(alpha = 0.18f) else Color.Transparent)
            .border(1.dp, color.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) { Text(text, fontSize = 13.sp, fontFamily = Type.mono, letterSpacing = 0.08.em, color = color) }
}

/** An answer: the amber Approve, outlined light for the rest. Each announces its own name. */
@Composable
private fun RowScope.Answer(label: String, primary: Boolean = false, small: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier.weight(if (small) 0.7f else 1f).height(58.dp).clip(shape)
            .background(if (primary) Palette.amber else Color.Transparent)
            .border(if (primary) 0.dp else 1.5.dp, if (primary) Color.Transparent else Palette.ink2, shape)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .clearAndSetSemantics { contentDescription = label; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (primary) "✓  ${label.uppercase()}" else label.uppercase(), fontSize = if (small) 15.sp else 18.sp, fontFamily = Type.sans,
            fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.em, color = if (primary) INK_ON_AMBER else Palette.inkHi,
        )
    }
}

/**
 * The deck's controls, lying on the table's near frame under your hands: where you are, Back, Next and Exit to desk.
 */
@Composable
fun DeckStrip(index: Int, count: Int, onExit: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(14.dp)).background(GLASS.copy(alpha = 0.85f))
            .border(1.dp, Palette.glassEdge.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        StripButton("Back", enabled = index > 0) { BlueprintStore.standupStep(-1, count) }
        Text("${index + 1} / $count", fontSize = 16.sp, fontFamily = Type.mono, color = Palette.ink2, modifier = Modifier.padding(horizontal = 8.dp))
        StripButton("Next", enabled = index < count - 1) { BlueprintStore.standupStep(1, count) }
        Spacer(Modifier.width(18.dp))
        StripButton("Exit to desk", onClick = onExit)
    }
}

@Composable
private fun StripButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier.clip(shape).border(1.dp, if (enabled) Palette.ink2 else Palette.ink4, shape)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .clearAndSetSemantics { contentDescription = label; role = Role.Button }
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) { Text(label.uppercase(), fontSize = 15.sp, fontFamily = Type.sans, fontWeight = FontWeight.SemiBold, letterSpacing = 0.08.em, color = if (enabled) Palette.inkHi else Palette.ink4) }
}

private val GLASS = Color(0xEE07142C)
private val GLASS_HI = Color(0xF00E2148)
private val INK_ON_AMBER = Color(0xFF2B1D05)
