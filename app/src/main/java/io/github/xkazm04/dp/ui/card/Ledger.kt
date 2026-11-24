package io.github.xkazm04.dp.ui.card

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.pico.spatial.ui.design.ToggleButton
import io.github.xkazm04.dp.contract.bake.LedgerEntry
import io.github.xkazm04.dp.contract.bake.LedgerEntryStatus as S
import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.model.Verdict
import io.github.xkazm04.dp.state.BlueprintStore
import io.github.xkazm04.dp.ui.common.LensGlyphIcon
import io.github.xkazm04.dp.ui.common.Palette
import io.github.xkazm04.dp.ui.common.Type

/** The ledger's filters: which statuses each one shows. */
private enum class Shelf(val label: String, val statuses: Set<S>) {
    OPEN("Open", setOf(S.PROPOSED)),
    FLIGHT("In flight", setOf(S.APPROVED, S.EXECUTING, S.REWORK)),
    DONE("Done", setOf(S.DONE)),
    STOPPED("Failed", setOf(S.FAILED)),
    DECLINED("Declined", setOf(S.DECLINED)),
}

/**
 * The findings ledger: every proposal the swarm raised, read only, in the baked order. Filtered by where it got and by
 * the lens on the sheet (General shows every lens). A row names its feature; tap it to go there. What you answered
 * this session shows on the row.
 */
@Composable
fun Ledger(site: Site, lens: String, decided: Map<String, Verdict>, modifier: Modifier = Modifier) {
    var shelf by remember { mutableStateOf(Shelf.OPEN) }
    val rows = site.ledger.filter { it.status in shelf.statuses && (lens == "general" || it.lens == lens) }
    Column(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Shelf.entries.forEach { sh ->
                val n = site.ledger.count { it.status in sh.statuses && (lens == "general" || it.lens == lens) }
                ToggleButton(checked = sh == shelf, onCheckedChange = { shelf = sh }, modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "${sh.label}, $n" }) {
                    Text("${sh.label} $n", fontSize = 12.sp, fontFamily = Type.sans, fontWeight = FontWeight.Medium, color = if (sh == shelf) Palette.accent else Palette.ink2)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            (if (lens == "general") "EVERY LENS" else "UNDER ${site.lens(lens).name.uppercase()}") + "  ·  READ ONLY  ·  TAP A ROW TO GO THERE",
            fontSize = 11.sp, fontFamily = Type.mono, letterSpacing = 0.08.em, color = Palette.ink3,
        )
        Spacer(Modifier.height(8.dp))
        if (rows.isEmpty()) Text("Nothing here under this lens.", fontSize = 15.sp, fontFamily = Type.sans, color = Palette.ink2)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(rows, key = { it.id }) { e -> LedgerRow(site, e, decided[e.id]) }
        }
    }
}

@Composable
private fun LedgerRow(site: Site, e: LedgerEntry, verdict: Verdict?) {
    val name = site.tile(e.feature)?.name ?: e.feature
    val l = site.lens(e.lens)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(Palette.paperLo.copy(alpha = 0.6f))
            .clickable(role = Role.Button) { BlueprintStore.focusTile(e.feature) }
            .semantics(mergeDescendants = true) { contentDescription = "${e.title}, ${e.status.name.lowercase()}, on $name" }
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(statusColor(e.status)))
            Spacer(Modifier.width(8.dp))
            Text(e.status.name, fontSize = 11.sp, fontFamily = Type.mono, letterSpacing = 0.08.em, color = statusColor(e.status))
            Spacer(Modifier.width(10.dp))
            LensGlyphIcon(l.glyph, Palette.ink2, 12.dp)
            Spacer(Modifier.width(5.dp))
            Text("${l.name}  ·  SIZE ${e.size}  ·  RISK ${e.risk}  ·  ${e.raised}", fontSize = 11.sp, fontFamily = Type.mono, letterSpacing = 0.04.em, color = Palette.ink3, maxLines = 1)
        }
        Spacer(Modifier.height(3.dp))
        Text(e.title, fontSize = 15.sp, fontFamily = Type.sans, fontWeight = FontWeight.Medium, color = Palette.inkHi)
        Text(name, fontSize = 13.sp, fontFamily = Type.sans, color = Palette.accent)
        if (e.impact.isNotBlank()) Text(e.impact, fontSize = 12.sp, fontFamily = Type.sans, color = Palette.ink2, maxLines = 2)
        verdict?.let { Text("YOU ${it.name} THIS TODAY", fontSize = 11.sp, fontFamily = Type.mono, letterSpacing = 0.08.em, color = if (it == Verdict.APPROVED) Palette.mint else Palette.amber) }
    }
}

private fun statusColor(s: S): Color =
    when (s) {
        S.PROPOSED -> Palette.amber
        S.APPROVED, S.EXECUTING, S.REWORK -> Palette.accent
        S.DONE -> Palette.mint
        S.FAILED -> Palette.red
        S.DECLINED -> Palette.ink3
    }
