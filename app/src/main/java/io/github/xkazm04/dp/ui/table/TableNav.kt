package io.github.xkazm04.dp.ui.table

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.state.BlueprintStore
import io.github.xkazm04.dp.state.Focus
import io.github.xkazm04.dp.ui.common.Palette
import io.github.xkazm04.dp.ui.common.Type

/**
 * The table's way round the product, lying on the paper's near band under your hands. The crumbs say where the table
 * is (the site, a wing, a room, a feature) and each goes back there; below them, the rooms of the wing in view, each
 * opening its plan; and the key plan, the whole site in small, where any room opens with a tap and the one in view is
 * lit. The table itself answers taps too: a room opens its plan, a wing's name lights the wing, a feature on a room's
 * plan comes into focus.
 */
@Composable
fun TableNav(site: Site, focus: Focus?) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.clip(shape).background(GLASS).border(1.dp, Palette.glassEdge.copy(alpha = 0.6f), shape).padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(640.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val wing = focus?.wingId?.let { site.wing(it) }
                val room = focus?.roomId?.let { site.room(it) }
                val tile = focus?.tileId?.let { site.tile(it) }
                Crumb("Site plan", current = focus == null) { BlueprintStore.focusSite() }
                if (wing != null) { Sep(); Crumb("${wing.letter}  ${wing.name}", current = room == null) { BlueprintStore.focusWing(wing.id) } }
                if (room != null) { Sep(); Crumb(room.name, current = tile == null) { BlueprintStore.focusRoom(room.id) } }
                if (tile != null) { Sep(); Crumb(tile.name, current = true) {} }
            }
            Spacer(Modifier.height(10.dp))
            val wingId = focus?.wingId
            if (wingId == null) {
                Text("Tap a room on the table to open its plan, or a wing's name to light the wing", fontSize = 17.sp, fontFamily = Type.sans, color = Palette.ink2, maxLines = 2)
            } else {
                Text("ROOMS OF WING ${site.wing(wingId)?.letter ?: ""}", fontSize = 13.sp, fontFamily = Type.mono, letterSpacing = 0.12.em, color = Palette.ink2)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    site.roomsIn(wingId).forEach { r -> RoomChip(r.name, selected = r.id == focus.roomId) { BlueprintStore.focusRoom(r.id) } }
                }
            }
        }
        KeyPlan(site, focus)
    }
}

/** A crumb: the place it names, as a button; the current one lit and not a button. */
@Composable
private fun Crumb(label: String, current: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier.clip(shape)
            .background(if (current) Palette.accent.copy(alpha = 0.16f) else Color.Transparent)
            .border(1.dp, if (current) Palette.accent.copy(alpha = 0.7f) else Palette.ink2.copy(alpha = 0.6f), shape)
            .then(if (current) Modifier else Modifier.clickable(role = Role.Button, onClickLabel = label, onClick = onClick))
            .clearAndSetSemantics { contentDescription = label; if (!current) role = Role.Button }
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) { Text(label, fontSize = 19.sp, fontFamily = Type.sans, fontWeight = FontWeight.SemiBold, color = if (current) Palette.accent else Palette.inkHi, maxLines = 1) }
}

@Composable
private fun Sep() = Text("›", fontSize = 22.sp, color = Palette.ink2)

/** A room of the wing in view: tap to open its plan. */
@Composable
private fun RoomChip(name: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier.clip(shape)
            .background(if (selected) Palette.accent.copy(alpha = 0.22f) else Palette.paper.copy(alpha = 0.6f))
            .border(1.dp, if (selected) Palette.accent else Palette.glassEdge.copy(alpha = 0.5f), shape)
            .clickable(role = Role.Button, onClickLabel = name, onClick = onClick)
            .clearAndSetSemantics { contentDescription = name; role = Role.Button }
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) { Text(name, fontSize = 16.sp, fontFamily = Type.sans, fontWeight = FontWeight.Medium, color = if (selected) Palette.inkHi else Palette.ink, maxLines = 1) }
}

/**
 * The key plan: every wing outlined and every room a cell at its place on the site, in small; the room in view lit,
 * the wing in view brighter. A room opens with a tap. Places come from the plan, scaled to fit.
 */
@Composable
private fun KeyPlan(site: Site, focus: Focus?) {
    val w = 240f
    val h = 120f
    val k = minOf(w / site.width.toFloat(), h / site.depth.toFloat())
    val ox = (w - site.width.toFloat() * k) / 2
    val oy = (h - site.depth.toFloat() * k) / 2
    Column {
        Text("KEY PLAN", fontSize = 13.sp, fontFamily = Type.mono, letterSpacing = 0.12.em, color = Palette.ink2)
        Spacer(Modifier.height(6.dp))
        Box(Modifier.size(w.dp, h.dp)) {
            site.wings.forEach { wg ->
                Box(
                    Modifier.offset((ox + wg.box.x.toFloat() * k).dp, (oy + wg.box.y.toFloat() * k).dp)
                        .size((wg.box.w.toFloat() * k).dp, (wg.box.h.toFloat() * k).dp)
                        .border(1.5.dp, if (wg.id == focus?.wingId) Palette.inkHi else Palette.glassEdge.copy(alpha = 0.6f))
                )
            }
            site.rooms.forEach { r ->
                val lit = r.id == focus?.roomId
                Box(
                    Modifier.offset((ox + r.box.x.toFloat() * k + 1).dp, (oy + r.box.y.toFloat() * k + 1).dp)
                        .size((r.box.w.toFloat() * k - 2).dp, (r.box.h.toFloat() * k - 2).dp)
                        .background(if (lit) Palette.accent.copy(alpha = 0.75f) else Palette.accent.copy(alpha = 0.10f))
                        .border(1.dp, Palette.accent.copy(alpha = if (lit) 1f else 0.5f))
                        .clickable(role = Role.Button, onClickLabel = r.name) { BlueprintStore.focusRoom(r.id) }
                        .clearAndSetSemantics { contentDescription = "Key plan: ${r.name}"; role = Role.Button }
                )
            }
        }
    }
}

private val GLASS = Color(0xE6081A38)
