package io.github.xkazm04.dp.ui.table

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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

/** The tag itself: warm drafting paper, dark ink, an amber band along the top. */
@Composable
fun PaperTag(tag: TagInfo) {
    Column(
        Modifier.width(280.dp).clip(RoundedCornerShape(4.dp)).background(PAPER)
            .border(1.dp, Color(0xFFB9A57E), RoundedCornerShape(4.dp))
    ) {
        Box(Modifier.fillMaxWidth().height(5.dp).background(Palette.amber))
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text("${tag.code}  ·  RISK ${tag.risk}", fontSize = 18.sp, fontFamily = Type.mono, fontWeight = FontWeight.Medium, letterSpacing = 0.06.em, color = INK, maxLines = 1, softWrap = false)
            Text(tag.feature, fontSize = 15.sp, fontFamily = Type.sans, fontWeight = FontWeight.Medium, color = INK.copy(alpha = 0.75f), maxLines = 1)
        }
    }
}

private val PAPER = Color(0xFFF3E9D2)
private val INK = Color(0xFF2B2417)
