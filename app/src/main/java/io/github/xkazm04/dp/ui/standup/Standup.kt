package io.github.xkazm04.dp.ui.standup

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.dsl.registerSystem
import com.pico.spatial.ui.foundation.dsl.unregisterSystem
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.containers.SpatialNavigator
import io.github.xkazm04.dp.SHEET_ID
import io.github.xkazm04.dp.app.LaunchActivity
import io.github.xkazm04.dp.contract.morning.CardKind
import io.github.xkazm04.dp.contract.morning.CardTone
import io.github.xkazm04.dp.contract.morning.MorningCard
import io.github.xkazm04.dp.model.Verdict
import io.github.xkazm04.dp.state.BlueprintStore
import io.github.xkazm04.dp.state.Mood
import io.github.xkazm04.dp.ui.card.Tally
import io.github.xkazm04.dp.ui.common.GlimCaption
import io.github.xkazm04.dp.ui.common.GlimLamp
import io.github.xkazm04.dp.ui.common.Palette
import io.github.xkazm04.dp.ui.common.Type
import io.github.xkazm04.dp.ui.table.RiseSystem
import io.github.xkazm04.dp.ui.table.PaperTag
import io.github.xkazm04.dp.ui.table.TableScene
import io.github.xkazm04.dp.ui.table.tagsFor
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The stand-up stage: the room goes dark, a large table stands in front of the viewer, and Glim, a lamp on a plinth by
 * the table, walks the morning deck card by card on a panel just below eye height, its shade turned to the place it
 * talks about. Decisions are answered on Glim's paper card, beside the lamp. Next, back, exit; exit returns to the
 * same windows.
 *
 * Stage space is metres with the origin on the floor under the viewer and +Z toward the viewer, so everything sits at
 * negative Z. Nothing is placed at the origin, or the viewer would stand inside it.
 */
@Composable
fun Standup() {
    val site by BlueprintStore.site.collectAsState()
    val index by BlueprintStore.standup.collectAsState()
    val lens by BlueprintStore.lens.collectAsState()
    val focus by BlueprintStore.focus.collectAsState()
    val decided by BlueprintStore.decided.collectAsState()
    val scan by BlueprintStore.scan.collectAsState()
    val atId by BlueprintStore.at.collectAsState()
    val compare by BlueprintStore.compare.collectAsState()
    val preview by BlueprintStore.preview.collectAsState()
    val s = site ?: return
    val cards = s.bundle.morning.cards
    val card = cards.getOrNull(index) ?: return
    var scene by remember { mutableStateOf<TableScene?>(null) }
    var glimRig by remember { mutableStateOf<GlimRig?>(null) }
    val glim by BlueprintStore.glim.collectAsState()
    val deferred by BlueprintStore.deferred.collectAsState()
    val tags = tagsFor(s, s.queue(decided, deferred).map { it.decision!!.proposal }, focus?.tileId, lens)

    // Each card that names a place focuses it, so the big table shows what Glim is talking about.
    LaunchedEffect(card.id) {
        s.featureOfCard(card)?.let { BlueprintStore.focusTile(it) } ?: s.roomOfCard(card)?.let { BlueprintStore.focusRoom(it) }
    }

    val navigator = LocalSpatialNavigator.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    DisposableEffect(Unit) {
        registerSystem<RiseSystem>()
        registerSystem<GlimSystem>()
        onDispose {
            unregisterSystem<RiseSystem>()
            unregisterSystem<GlimSystem>()
            scene?.close()
            BlueprintStore.setStageOpen(false)
            // Closed by the system rather than by Exit to desk: the windows still come back. Exit to desk has already
            // brought them back and emptied the list, so this does nothing then.
            if (BlueprintStore.hiddenForStage.isNotEmpty()) MainScope().launch { leave(navigator, context, closing = false) }
        }
    }

    SpatialView(
        modifier = Modifier.fillMaxSize(),
        initial = { content, attachments ->
            // What you read and answer comes first: the table's paper and rooms, the deck, Glim's card and the tray,
            // so the stage is usable at once. The models load after.
            val built = TableScene(context, s, TABLE_SPAN)
            breathe()
            built.root.components[TransformComponent::class.java]?.apply {
                setPosition(TABLE_AT)
                setEulerAngles(EulerAngles(TABLE_TILT, 0f, 0f))
            }
            built.tilt = TABLE_TILT
            built.tagScale = TAG_SCALE
            content.addEntity(built.root)
            scene = built
            attachments.entity(DECK_ID)?.let { deck ->
                deck.components[TransformComponent::class.java]?.apply {
                    setPosition(DECK_AT)
                    setEulerAngles(EulerAngles(DECK_TILT, 0f, 0f))
                }
                content.addEntity(deck)
            }
            attachments.entity(PAPER_ID)?.let { paper ->
                paper.components[TransformComponent::class.java]?.apply {
                    setPosition(PAPER_AT)
                    setEulerAngles(EulerAngles(0f, PAPER_YAW, 0f))
                    setScaleVector(Vector3(PAPER_SCALE))
                }
                content.addEntity(paper)
            }
            attachments.entity(PACKS_ID)?.let { tray ->
                tray.components[TransformComponent::class.java]?.apply {
                    setPosition(PACKS_AT)
                    setEulerAngles(EulerAngles(PACKS_TILT, PACKS_YAW, 0f))
                    setScaleVector(Vector3(PACKS_SCALE))
                }
                content.addEntity(tray)
            }
            // The tray rests on a post just under its lower edge.
            content.addEntity(StageSet.post(Vector3(PACKS_AT.x, PACKS_AT.y - 0.085f, PACKS_AT.z + 0.04f)))
            content.addEntity(StageSet.lights(TABLE_AT))
            // The place: the city through the windows, the table's light on the floor, dust in it, and Glim's plinth.
            content.addEntity(StageSet.skyline(context)); breathe()
            content.addEntity(StageSet.spill(TABLE_AT, TABLE_SPAN))
            content.addEntity(StageSet.dust(TABLE_AT))
            content.addEntity(StageSet.plinth(GLIM_AT))
            // One model at a time, with a breath between them: loading parses on the main thread, and back to back
            // the loads starve input long enough for the system to call the app unresponsive.
            built.dress(); breathe()
            built.furnish(); breathe()
            // The stand reaches the underside of the tipped table's near edge; the top hinges up from there.
            content.addEntity(StageSet.stand(TABLE_AT, TABLE_SPAN * 0.92f, built.depth * 0.85f, TABLE_AT.y - built.depth / 2 * 0.342f - 0.08f)); breathe()
            // Glim stands on its plinth by the table's right edge and leans over it.
            val rig = GlimRig.build(GLIM_AT, TABLE_AT, GLIM_SCALE)
            content.addEntity(rig.root)
            glimRig = rig
            breathe()
            content.addEntity(StageSet.studio())
        },
        update = { _, attachments ->
            scene?.let { sc ->
                sc.apply(lens, focus, decided, scan, if (compare) null else site?.snapshot(atId), if (compare) site?.snapshot(atId)?.since?.get(lens) else null, preview)
                tags.forEach { t -> attachments.entity("tag-${t.featureId}")?.let { sc.placeTag(t.featureId, it) } }
                sc.keepTags(tags.map { it.featureId }.toSet())
                // Glim's paper card floats only while the card in front of you is a decision.
                attachments.entity(PAPER_ID)?.enabled = card.decision != null
                // Glim looks at the place on the table it is talking about, else the table's middle.
                glimRig?.let { rig ->
                    rig.aim(onTable(sc.placeTop(focus?.roomId)))
                    rig.mood(glim.mood)
                }
            }
        },
        attachments = {
            tags.forEach { t -> AttachmentPanel(id = "tag-${t.featureId}") { PaperTag(t) } }
            AttachmentPanel(id = PACKS_ID) { PacksTray(s) }
            AttachmentPanel(id = PAPER_ID) { PaperDecision(s, card, decided, onDecided = { BlueprintStore.standupStep(1, cards.size) }) }
            AttachmentPanel(id = DECK_ID) { Deck(card, index, cards.size, s.bundle.morning.sample, decided, onExit = { scope.launch { leave(navigator, context, closing = true) } }) }
        },
    )
}

/**
 * Brings the desk back: restores the windows minimized for the stage, closes the stage when it is still open, and
 * brings the sheet back. A minimized window cannot restore itself, and the sheet is the default container, which the
 * navigator cannot restore by name, so the sheet returns the way the launcher brings it back: by starting the launch
 * activity again.
 */
private suspend fun leave(navigator: SpatialNavigator, context: Context, closing: Boolean) {
    val hidden = BlueprintStore.hiddenForStage
    BlueprintStore.hiddenForStage = emptyList()
    hidden.filter { it != SHEET_ID }.forEach { navigator.restoreWindowContainer(it, it) }
    if (closing) navigator.closeStage()
    if (SHEET_ID in hidden) {
        context.startActivity(
            Intent(context, LaunchActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        )
    }
}

/**
 * Glim's lectern: wide and low, so it sits under the table without hiding it. What Glim says on the left; the answers
 * and the way through the deck on the right.
 */
@Composable
private fun Deck(card: MorningCard, index: Int, count: Int, sample: String?, decided: Map<String, Verdict>, onExit: () -> Unit) {
    val glim by BlueprintStore.glim.collectAsState()
    Row(
        Modifier.width(1060.dp).clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(Palette.paperHi, Palette.paper)))
            .border(1.dp, Palette.glassEdge.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
            .padding(horizontal = 26.dp, vertical = 20.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlimLamp(if (card.tone == CardTone.BAD) Mood.ALERT else Mood.SPEAKING, 32.dp)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("STAND-UP  ·  ${index + 1} OF $count", fontSize = 12.sp, fontFamily = Type.mono, letterSpacing = 0.08.em, color = Palette.ink2)
                    sample?.let { Text(it, fontSize = 11.sp, fontFamily = Type.sans, color = Palette.amber) }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(card.headline, fontSize = 24.sp, fontFamily = Type.sans, fontWeight = FontWeight.SemiBold, color = Palette.inkHi)
            Spacer(Modifier.height(4.dp))
            card.lines.take(3).forEach {
                Text(it.text, fontSize = 15.sp, fontFamily = Type.sans, maxLines = 1, color = if (it.tone == CardTone.BAD) Palette.redText else if (it.tone == CardTone.WARN) Palette.amber else Palette.ink)
            }
            if (card.lines.size > 3) Text("and ${card.lines.size - 3} more", fontSize = 13.sp, fontFamily = Type.sans, color = Palette.ink3)
            if (card.kind == CardKind.CLOSE) { Spacer(Modifier.height(8.dp)); Tally(decided) }
            Spacer(Modifier.height(10.dp))
            GlimCaption(glim, lamp = 24.dp, textSize = 14.sp)
        }
        Spacer(Modifier.width(22.dp))
        Column(Modifier.width(340.dp)) {
            // A decision is answered here with the same four verdicts as the card, and the deck moves on. One already
            // settled shows its verdict instead.
            card.decision?.let { d ->
                val verdict = decided[d.proposal]
                if (verdict == null || verdict == Verdict.DEFERRED) {
                    Text("ANSWER ON GLIM'S CARD  →", fontSize = 13.sp, fontFamily = Type.mono, letterSpacing = 0.08.em, color = Palette.amber)
                } else {
                    Text("YOU ${verdict.name} THIS ONE", fontSize = 13.sp, fontFamily = Type.mono, letterSpacing = 0.08.em, color = if (verdict == Verdict.APPROVED) Palette.mint else Palette.ink2)
                }
                Spacer(Modifier.height(14.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { BlueprintStore.standupStep(-1, count) }, enabled = index > 0) { Text("Back") }
                Button(onClick = { BlueprintStore.standupStep(1, count) }, enabled = index < count - 1) { Text("Next") }
                Button(onClick = onExit) { Text("Exit to desk") }
            }
        }
    }
}

/** A short pause between model loads, so the main thread handles input in between. */
private suspend fun breathe() = delay(50)

private const val DECK_ID = "standup_deck"
private const val PAPER_ID = "standup_paper"
private const val PACKS_ID = "standup_packs"

/** The packs tray: by the table's left edge, opposite Glim, tipped back on its post and turned to the viewer. */
private val PACKS_AT = Vector3(-0.95f, 1.24f, -1.6f)
private const val PACKS_TILT = -30f
private const val PACKS_YAW = 24f
private const val PACKS_SCALE = 1.0f

/** Glim's paper card: beside the lamp, nearer than it, at about eye height, turned toward the viewer. */
private val PAPER_AT = Vector3(1.0f, 1.48f, -1.35f)
private const val PAPER_YAW = -28f
private const val PAPER_SCALE = 0.8f

/** A point on the table, in the table's own space, in stage space: tipped by [TABLE_TILT] about X, then moved to [TABLE_AT]. */
private fun onTable(p: Vector3): Vector3 {
    val a = Math.toRadians(TABLE_TILT.toDouble())
    val y = (p.y * kotlin.math.cos(a) - p.z * kotlin.math.sin(a)).toFloat()
    val z = (p.y * kotlin.math.sin(a) + p.z * kotlin.math.cos(a)).toFloat()
    return Vector3(TABLE_AT.x + p.x, TABLE_AT.y + y, TABLE_AT.z + z)
}

/** Glim's foot: on a plinth just right of the table's right edge, a little nearer than its middle. */
private val GLIM_AT = Vector3(0.92f, 1.02f, -1.85f)
private const val GLIM_SCALE = 1.5f

/** Paper tags at about 25 cm across, readable from the stand-up pose: attachment panels are sized in dp. */
private const val TAG_SCALE = 0.95f

/*
 * Laid out for a standing eye about 1.7 m up (measured in the emulator): the table fills roughly 2°–14° below the
 * horizon, and the deck about 16°–28° below it, so both are in view together and neither hides the other.
 */

/** The table: 1.3 m wide, 2 m ahead, far edge tipped up toward the viewer. */
private const val TABLE_SPAN = 1.3f
private val TABLE_AT = Vector3(0f, 1.2f, -2.0f)
private const val TABLE_TILT = 20f

/** The deck: a wide, low lectern 1 m ahead, about 22° below the horizon and under the table, tipped back to face the eye. */
private val DECK_AT = Vector3(0f, 1.26f, -1.0f)
private const val DECK_TILT = -22f
