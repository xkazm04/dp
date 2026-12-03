package io.github.xkazm04.dp.ui.standup

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Text
import io.github.xkazm04.dp.contract.bake.Pack
import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.ui.common.Palette
import io.github.xkazm04.dp.ui.common.Type

/**
 * The packs tray at the table's left: what the swarm built overnight, one ring per pack. A ring fills with the items
 * that came out done, in mint; the failed ones show in red and those sent back in amber; the rest of the ring is
 * still to come. Every count is the bake's.
 */
@Composable
fun PacksTray(site: Site) {
    Column(
        Modifier.width(360.dp).clip(RoundedCornerShape(14.dp))
            .background(Brush.verticalGradient(listOf(Palette.paperHi, Palette.paper)))
            .border(1.dp, Palette.glassEdge.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Text("THE NIGHT'S PACKS", fontSize = 13.sp, fontFamily = Type.mono, letterSpacing = 0.12.em, color = Palette.ink2)
        val built = site.packs.sumOf { it.done }
        val items = site.packs.sumOf { it.items }
        Text("$built of $items fixes built", fontSize = 15.sp, fontFamily = Type.sans, color = Palette.ink)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            site.packs.forEach { PackRing(site, it) }
        }
    }
}

@Composable
private fun PackRing(site: Site, pack: Pack) {
    val lens = site.lens(pack.lens)?.name ?: pack.lens
    val said = "${pack.id}, $lens: ${pack.done} of ${pack.items} done" +
        (if (pack.failed > 0) ", ${pack.failed} failed" else "") + (if (pack.rework > 0) ", ${pack.rework} sent back" else "")
    Column(Modifier.width(92.dp).semantics { contentDescription = said }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(76.dp)) {
                val w = 7.dp.toPx()
                val inset = w / 2 + 2.dp.toPx()
                val box = Size(size.width - inset * 2, size.height - inset * 2)
                val at = Offset(inset, inset)
                drawArc(Palette.ink3.copy(alpha = 0.35f), 0f, 360f, false, at, box, style = Stroke(w))
                val gap = if (pack.items > 1) 4f else 0f
                var start = -90f
                fun part(n: Int, c: Color) {
                    if (n == 0) return
                    val sweep = 360f * n / pack.items
                    drawArc(c, start + gap / 2, sweep - gap, false, at, box, style = Stroke(w, cap = StrokeCap.Butt))
                    start += sweep
                }
                part(pack.done, Palette.mint)
                part(pack.rework, Palette.amber)
                part(pack.failed, Palette.red)
            }
            Text("${pack.done}/${pack.items}", fontSize = 17.sp, fontFamily = Type.mono, fontWeight = FontWeight.Medium, color = Palette.inkHi)
        }
        Spacer(Modifier.height(6.dp))
        Text(lens.uppercase(), fontSize = 11.sp, fontFamily = Type.mono, letterSpacing = 0.08.em, color = Palette.ink, maxLines = 1)
        Text(pack.id, fontSize = 11.sp, fontFamily = Type.mono, color = Palette.ink3)
    }
}
