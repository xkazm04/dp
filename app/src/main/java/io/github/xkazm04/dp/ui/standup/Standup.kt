package io.github.xkazm04.dp.ui.standup

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.dsl.registerSystem
import com.pico.spatial.ui.foundation.dsl.unregisterSystem
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.containers.SpatialNavigator
import io.github.xkazm04.dp.SHEET_ID
import io.github.xkazm04.dp.app.LaunchActivity
import io.github.xkazm04.dp.state.BlueprintStore
import io.github.xkazm04.dp.ui.table.RiseSystem
import io.github.xkazm04.dp.ui.table.PaperTag
import io.github.xkazm04.dp.ui.table.TableScene
import io.github.xkazm04.dp.ui.table.tagsFor
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The stand-up stage: a dark drafting studio at night, and you standing at the near edge of a large light table.
 * Glim, a lamp past the far corner, walks the morning deck card by card on its card floating above the far edge, its
 * shade turned to the place it talks about; decisions are answered on that card. Back, next and exit lie on the near
 * frame; exit returns to the same windows.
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
            val built = TableScene(context, s, TABLE_SPAN, TABLE_RISE, zooms = true)
            breathe()
            built.root.components[TransformComponent::class.java]?.apply {
                setPosition(TABLE_AT)
                setEulerAngles(EulerAngles(TABLE_TILT, 0f, 0f))
            }
            built.tilt = TABLE_TILT
            built.tagScale = TAG_SCALE
            content.addEntity(built.root)
            scene = built
            place(attachments.entity(CARD_ID), CARD_AT, EulerAngles(CARD_TILT, CARD_YAW, 0f), CARD_SCALE)?.let { content.addEntity(it) }
            place(attachments.entity(STRIP_ID), STRIP_AT, EulerAngles(STRIP_TILT, 0f, 0f), STRIP_SCALE)?.let { content.addEntity(it) }
            place(attachments.entity(PACKS_ID), PACKS_AT, EulerAngles(PACKS_TILT, PACKS_YAW, 0f), PACKS_SCALE)?.let { content.addEntity(it) }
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
            val tilt = Math.toRadians(TABLE_TILT.toDouble())
            content.addEntity(StageSet.stand(TABLE_AT, TABLE_SPAN * 0.92f, built.depth * 0.85f, TABLE_AT.y - (built.depth / 2 * kotlin.math.sin(tilt)).toFloat() - 0.08f)); breathe()
            // Glim stands on its plinth past the table's far left corner and leans over it.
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
            AttachmentPanel(id = CARD_ID) { GlimCard(s, card, index, cards.size, decided, onDecided = { BlueprintStore.standupStep(1, cards.size) }) }
            AttachmentPanel(id = STRIP_ID) { DeckStrip(index, cards.size, onExit = { scope.launch { leave(navigator, context, closing = true) } }) }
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

/** A short pause between model loads, so the main thread handles input in between. */
private suspend fun breathe() = delay(50)

private const val CARD_ID = "standup_card"
private const val STRIP_ID = "standup_strip"
private const val PACKS_ID = "standup_packs"

/** Sets an attachment's place, turn and size, and hands it back to be added; null when it is not there. */
private fun place(e: com.pico.spatial.core.ecs.Entity?, at: Vector3, turn: EulerAngles, scale: Float) = e?.apply {
    components[TransformComponent::class.java]?.apply {
        setPosition(at)
        setEulerAngles(turn)
        setScaleVector(Vector3(scale))
    }
}

/** A point on the table, in the table's own space, in stage space: tipped by [TABLE_TILT] about X, then moved to [TABLE_AT]. */
private fun onTable(p: Vector3): Vector3 {
    val a = Math.toRadians(TABLE_TILT.toDouble())
    val y = (p.y * kotlin.math.cos(a) - p.z * kotlin.math.sin(a)).toFloat()
    val z = (p.y * kotlin.math.sin(a) + p.z * kotlin.math.cos(a)).toFloat()
    return Vector3(TABLE_AT.x + p.x, TABLE_AT.y + y, TABLE_AT.z + z)
}

/*
 * Laid out for standing at the table's near edge, the eye about 1.7 m up, looking down at the glass: the table fills
 * the lower part of the view at arm's reach, Glim and its card float above the far edge at eye height, and the deck's
 * controls and the packs lie on the near frame under your hands.
 */

/**
 * The table: 1.8 m wide at waist height, its near edge 0.65 m ahead so it stays in view, tipped up 8° at the far edge
 * like a drafting table. Read from this close, the rooms stand lower than in the window: the tallest about 16 cm.
 */
private const val TABLE_SPAN = 1.8f
private val TABLE_AT = Vector3(0f, 0.98f, -1.11f)
private const val TABLE_TILT = 8f
private const val TABLE_RISE = 0.09f

/** Glim's card: above the far edge, right of centre, at eye height, turned a little toward you and tipped back. */
private val CARD_AT = Vector3(0.38f, 1.64f, -1.85f)
private const val CARD_YAW = -8f
private const val CARD_TILT = -6f
private const val CARD_SCALE = 1.1f

/** The deck's controls: on the near frame in the middle, tipped up toward the eye. */
private val STRIP_AT = Vector3(0f, 0.99f, -0.6f)
private const val STRIP_TILT = -62f
private const val STRIP_SCALE = 0.95f

/** The packs: on the near frame at the left, like a panel at the wrist. */
private val PACKS_AT = Vector3(-0.74f, 0.99f, -0.56f)
private const val PACKS_TILT = -55f
private const val PACKS_YAW = 18f
private const val PACKS_SCALE = 0.75f

/** Glim's foot: on a plinth past the far left corner, its arm reaching in over the paper. */
private val GLIM_AT = Vector3(-1.08f, 1.0f, -1.8f)
private const val GLIM_SCALE = 1.5f

/** Paper tags at about 15 cm across: the table is at arm's length now. */
private const val TAG_SCALE = 0.6f
