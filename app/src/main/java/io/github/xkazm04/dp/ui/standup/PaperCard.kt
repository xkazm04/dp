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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Text
import io.github.xkazm04.dp.contract.morning.CardTone
import io.github.xkazm04.dp.contract.morning.MorningCard
import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.model.Verdict
import io.github.xkazm04.dp.state.BlueprintStore
import io.github.xkazm04.dp.ui.common.Palette
import io.github.xkazm04.dp.ui.common.Type

/**
 * Glim's decision card in the stand-up: a sheet of warm drafting paper floating beside the lamp at eye height, in dark
 * ink, with the finding's code and risk, what it is, and the answers. Approve is the amber one; Decline is always there
 * and free, and Defer and Hold sit beside it. Once answered, the card says what you chose.
 */
@Composable
fun PaperDecision(site: Site, card: MorningCard, decided: Map<String, Verdict>, onDecided: () -> Unit) {
    val d = card.decision ?: return
    val finding = site.ledger.firstOrNull { it.id == d.proposal }
    val lens = finding?.lens?.let { site.lens(it) }
    val urgent = card.tone == CardTone.BAD
    val verdict = decided[d.proposal]
    Column(
        Modifier.width(460.dp).clip(RoundedCornerShape(6.dp))
            .background(Brush.verticalGradient(listOf(PAPER_HI, PAPER, PAPER_LO)))
            .border(1.dp, EDGE, RoundedCornerShape(6.dp))
    ) {
        Box(Modifier.fillMaxWidth().height(6.dp).background(if (urgent) Palette.red else Palette.amber))
        Column(Modifier.padding(horizontal = 24.dp, vertical = 18.dp)) {
            val kicker = listOfNotNull(d.proposal.uppercase(), finding?.let { "RISK ${it.risk}" }, lens?.name?.uppercase(), if (urgent) "STOP-SHIP" else null)
            Text(kicker.joinToString("  ·  "), fontSize = 13.sp, fontFamily = Type.mono, letterSpacing = 0.08.em, color = if (urgent) RED_INK else INK_SOFT)
            Spacer(Modifier.height(8.dp))
            Text(card.headline, fontSize = 23.sp, fontFamily = Type.sans, fontWeight = FontWeight.SemiBold, color = INK, maxLines = 3)
            site.roomOfCard(card)?.let { site.room(it)?.name }?.let {
                Text("in $it", fontSize = 15.sp, fontFamily = Type.sans, color = INK_SOFT)
            }
            Spacer(Modifier.height(10.dp))
            card.lines.drop(1).take(2).forEach { Text(it.text, fontSize = 14.sp, fontFamily = Type.sans, color = INK_SOFT, maxLines = 2) }
            d.brief?.recommend?.let {
                Spacer(Modifier.height(10.dp))
                Text("Glim: $it", fontSize = 15.sp, fontFamily = Type.sans, fontWeight = FontWeight.Medium, color = INK, maxLines = 3)
            }
            // A hairline rule, as on a drawing's title block.
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(EDGE))
            Spacer(Modifier.height(14.dp))
            if (verdict == null || verdict == Verdict.DEFERRED) {
                fun pick(v: Verdict) { BlueprintStore.decide(card, v); onDecided() }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Answer("Approve", primary = true) { pick(Verdict.APPROVED) }
                    Answer("Decline") { pick(Verdict.DECLINED) }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Answer("Defer", small = true) { pick(Verdict.DEFERRED) }
                    Answer("Hold", small = true) { pick(Verdict.HELD) }
                }
            } else {
                Text("YOU ${verdict.name} THIS ONE", fontSize = 15.sp, fontFamily = Type.mono, letterSpacing = 0.1.em, color = if (verdict == Verdict.APPROVED) GREEN_INK else INK_SOFT)
            }
        }
    }
}

/** An answer drawn on the paper: the amber stamp for Approve, an inked outline for the rest. */
@Composable
private fun RowScope.Answer(label: String, primary: Boolean = false, small: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        Modifier.weight(1f).height(if (small) 42.dp else 54.dp).clip(shape)
            .background(if (primary) Palette.amber else Color.Transparent)
            .border(if (primary) 0.dp else 1.5.dp, if (primary) Color.Transparent else INK.copy(alpha = 0.6f), shape)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .clearAndSetSemantics { contentDescription = label; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label.uppercase(), fontSize = if (small) 14.sp else 17.sp, fontFamily = Type.sans, fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.1.em, color = INK,
        )
    }
}

private val PAPER_HI = Color(0xFFF8F0DC)
private val PAPER = Color(0xFFF1E5C8)
private val PAPER_LO = Color(0xFFE7D7B3)
private val EDGE = Color(0xFFB9A57E)
private val INK = Color(0xFF2B2417)
private val INK_SOFT = Color(0xFF5A4E38)
private val RED_INK = Color(0xFFA8321F)
private val GREEN_INK = Color(0xFF2F6B3A)
