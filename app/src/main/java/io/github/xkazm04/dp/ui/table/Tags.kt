package io.github.xkazm04.dp.ui.table

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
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
import io.github.xkazm04.dp.ui.common.Palette
import io.github.xkazm04.dp.ui.common.Type

/** A paper tag on a survey pin: what the finding is called, how risky the change is, and on which feature. */
data class TagInfo(val featureId: String, val code: String, val risk: Int, val feature: String)

/**
 * The pins that carry a tag: the decisions waiting for you, in queue order, and the focused feature's first open
 * finding. Everything else stands as a bare pin.
 */
fun tagsFor(site: Site, queueProposals: List<String>, focusTile: String?, lens: String): List<TagInfo> {
    val byId = site.ledger.associateBy { it.id }
    val fromQueue = queueProposals.mapNotNull { byId[it] }
    val focused = focusTile?.let { t -> site.ledger.firstOrNull { it.feature == t && it.status.name == "PROPOSED" && (lens == "general" || it.lens == lens) } }
    return (fromQueue + listOfNotNull(focused)).distinctBy { it.feature }.map {
        TagInfo(it.feature, it.id.uppercase(), it.risk, site.tile(it.feature)?.name ?: it.feature)
    }
}

/**
 * The tag itself: a white card of drafting paper hung at the top of the pin's stem, read from the table's edge: the
 * finding's code over its risk, the risk in red from [URGENT_RISK] up.
 */
@Composable
fun PaperTag(tag: TagInfo) {
    Column(
        Modifier.clip(RoundedCornerShape(3.dp)).background(PAPER)
            .border(1.dp, Color(0xFFB9A57E), RoundedCornerShape(3.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(tag.code, fontSize = 30.sp, fontFamily = Type.mono, fontWeight = FontWeight.Medium, letterSpacing = 0.04.em, color = INK, maxLines = 1, softWrap = false)
        Text("RISK ${tag.risk}", fontSize = 28.sp, fontFamily = Type.mono, fontWeight = FontWeight.Medium, letterSpacing = 0.04.em, color = if (tag.risk >= URGENT_RISK) RISK_RED else INK, maxLines = 1, softWrap = false)
    }
}

/**
 * A wing's name standing over the far edge of its wing, as lettering on the table's light: "WING B" small and spaced,
 * the name large below it. No panel behind it: it is light, not a sign. Tapped, it brings the wing into focus.
 */
@Composable
fun WingLabel(letter: String, name: String, onClick: () -> Unit) {
    val said = "Wing $letter, $name"
    Column(
        Modifier.width(360.dp).clickable(role = Role.Button, onClickLabel = said, onClick = onClick)
            .clearAndSetSemantics { contentDescription = said; role = Role.Button }
    ) {
        Text("WING $letter", fontSize = 26.sp, fontFamily = Type.mono, fontWeight = FontWeight.Medium, letterSpacing = 0.16.em, color = Palette.ink2, maxLines = 1)
        Text(name.uppercase(), fontSize = 40.sp, fontFamily = Type.sans, fontWeight = FontWeight.SemiBold, letterSpacing = 0.06.em, color = Palette.inkHi, maxLines = 2)
    }
}

/** From this risk up a tag prints it in red. */
const val URGENT_RISK = 7

private val PAPER = Color(0xFFF6F1E4)
private val INK = Color(0xFF2B2417)
private val RISK_RED = Color(0xFFC8321F)
