package io.github.xkazm04.dp.ui.card

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.Text
import io.github.xkazm04.dp.contract.morning.CardTone
import io.github.xkazm04.dp.model.Verdict
import io.github.xkazm04.dp.state.BlueprintStore
import io.github.xkazm04.dp.ui.common.Palette

/** The decision card: Glim with the one decision the swarm needs from you, and the queue behind it. */
@Composable
fun DecisionCard(modifier: Modifier = Modifier) {
    val site by BlueprintStore.site.collectAsState()
    val decided by BlueprintStore.decided.collectAsState()
    val s = site ?: return
    val card = BlueprintStore.currentDecision(s, decided)
    val behind = s.decisionCards.count { it.decision!!.proposal !in decided } - 1

    Column(modifier.background(Palette.paper).padding(28.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlimMark()
            Spacer(Modifier.size(14.dp))
            Column {
                Text("Glim", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Palette.ink)
                Text(if (card == null) "Nothing waits for you." else "One decision needs you.", fontSize = 15.sp, color = Palette.inkQuiet)
            }
        }
        Spacer(Modifier.height(20.dp))
        if (card == null) {
            Text("The queue is clear. The swarm carries on with what you approved.", fontSize = 18.sp, color = Palette.ink)
            return@Column
        }
        val d = card.decision!!
        Text(card.headline, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Palette.ink)
        Spacer(Modifier.height(10.dp))
        card.lines.forEach { line ->
            Text(line.text, fontSize = 15.sp, color = tone(line.tone))
        }
        Spacer(Modifier.height(14.dp))
        d.brief?.let { brief ->
            brief.lines.forEach { Text("· $it", fontSize = 15.sp, color = Palette.inkQuiet) }
            brief.recommend?.let {
                Spacer(Modifier.height(10.dp))
                Text("Glim: $it", fontSize = 16.sp, color = Palette.accent)
            }
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(
                onClick = { BlueprintStore.decide(card, Verdict.APPROVED) },
                modifier = Modifier.weight(1f),
                size = ButtonDefaults.Max,
            ) { Text("Approve") }
            Button(
                onClick = { BlueprintStore.decide(card, Verdict.DECLINED) },
                modifier = Modifier.weight(1f),
                size = ButtonDefaults.Max,
            ) { Text("Decline") }
        }
        Spacer(Modifier.height(10.dp))
        Text(if (behind > 0) "$behind more behind it" else "The last one in the queue", fontSize = 14.sp, color = Palette.inkQuiet)
    }
}

@Composable
private fun GlimMark() {
    Column(Modifier.size(44.dp).clip(CircleShape).background(Palette.pin)) {}
}

private fun tone(t: CardTone?): Color =
    when (t) {
        CardTone.BAD -> Palette.bad
        CardTone.WARN -> Palette.watch
        CardTone.GOOD -> Palette.good
        else -> Palette.ink
    }
