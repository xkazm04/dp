package io.github.xkazm04.dp.ui.card

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.Text
import io.github.xkazm04.dp.contract.morning.CardTone
import io.github.xkazm04.dp.model.Verdict
import io.github.xkazm04.dp.state.BlueprintStore
import io.github.xkazm04.dp.ui.common.LensGlyphIcon
import io.github.xkazm04.dp.ui.common.Palette
import io.github.xkazm04.dp.ui.common.Type

/** The decision card: Glim with the one decision the swarm needs from you, and the queue behind it. */
@Composable
fun DecisionCard(modifier: Modifier = Modifier) {
    val site by BlueprintStore.site.collectAsState()
    val decided by BlueprintStore.decided.collectAsState()
    val s = site ?: return
    val card = BlueprintStore.currentDecision(s, decided)
    val waiting = s.decisionCards.count { it.decision!!.proposal !in decided }
    val position = s.decisionCards.size - waiting + 1
    val urgent = card?.tone == CardTone.BAD
    val edge = if (urgent) Palette.red else Palette.amber

    Column(
        modifier
            .background(Brush.verticalGradient(listOf(Palette.paperHi, Palette.paper, Palette.paperLo)))
    ) {
        Box(Modifier.fillMaxWidth().height(4.dp).background(edge))
        Column(Modifier.fillMaxSize().padding(start = 28.dp, end = 28.dp, top = 22.dp, bottom = 22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlimMark()
                Spacer(Modifier.size(14.dp))
                Column {
                    Text("GLIM", fontSize = 18.sp, fontFamily = Type.sans, fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.em, color = Palette.inkHi)
                    Text(if (card == null) "Nothing waits for you." else "One decision needs you.", fontSize = 14.sp, fontFamily = Type.sans, color = Palette.ink2)
                }
            }
            Spacer(Modifier.height(20.dp))
            if (card == null) {
                Text("The queue is clear. The swarm carries on with what you approved.", fontSize = 18.sp, fontFamily = Type.sans, color = Palette.ink)
                return@Column
            }
            val d = card.decision!!
            val lens = s.openFindings.firstOrNull { it.id == d.proposal }?.lens?.let { s.lens(it) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                lens?.let { LensGlyphIcon(it.glyph, edge, 15.dp, heavy = urgent); Spacer(Modifier.width(8.dp)) }
                val kicker = listOfNotNull("DECISION $position OF ${s.decisionCards.size}", lens?.name?.uppercase(), if (urgent) "STOP-SHIP" else null)
                Text(kicker.joinToString("  ·  "), fontSize = 12.sp, fontFamily = Type.mono, letterSpacing = 0.08.em, color = edge)
            }
            Spacer(Modifier.height(8.dp))
            Text(card.headline, fontSize = 24.sp, fontFamily = Type.sans, fontWeight = FontWeight.SemiBold, color = Palette.inkHi)
            s.roomOfCard(card)?.let { s.room(it)?.name }?.let {
                Text("in ${it}", fontSize = 15.sp, fontFamily = Type.sans, color = Palette.ink2)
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
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Button(onClick = { BlueprintStore.decide(card, Verdict.APPROVED) }, modifier = Modifier.weight(1f), size = ButtonDefaults.Max) { Text("Approve") }
                Button(onClick = { BlueprintStore.decide(card, Verdict.DECLINED) }, modifier = Modifier.weight(1f), size = ButtonDefaults.Max) { Text("Decline") }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                if (waiting > 1) "${waiting - 1} more behind it" else "The last one in the queue",
                fontSize = 12.sp, fontFamily = Type.mono, letterSpacing = 0.06.em, color = Palette.ink3,
            )
        }
    }
}

/** Glim as the warm head of a drafting lamp: the one warm light in the scene. */
@Composable
fun GlimMark(size: Float = 44f) {
    Canvas(Modifier.size(size.dp)) {
        val r = this.size.minDimension / 2f
        drawCircle(Brush.radialGradient(listOf(Palette.amber.copy(alpha = 0.55f), Color.Transparent), center, r), r, center)
        drawCircle(Palette.amber, r * 0.42f, center)
        drawCircle(Color(0xFFFFF1D6), r * 0.18f, center)
    }
}

private fun tone(t: CardTone?): Color =
    when (t) {
        CardTone.BAD -> Palette.redText
        CardTone.WARN -> Palette.amber
        CardTone.GOOD -> Palette.mint
        else -> Palette.ink
    }
