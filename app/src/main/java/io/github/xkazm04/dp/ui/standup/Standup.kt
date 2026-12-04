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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialPointerEvent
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
import io.github.xkazm04.dp.ui.table.PaperTag
import io.github.xkazm04.dp.ui.table.TableNav
import io.github.xkazm04.dp.ui.table.TableScene
import io.github.xkazm04.dp.ui.table.WingLabel
import io.github.xkazm04.dp.ui.table.tagsFor
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The stand-up stage: a dark drafting studio at night, and you standing at the near edge of a large light table.
 * Glim floats above the far edge and walks the morning deck card by card on its card beside it, looking (and, while it
 * talks, pointing) at the place it talks about; decisions are answered on that card. Back, next and exit lie on the near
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
        registerSystem<GlimSystem>()
        onDispose {
            unregisterSystem<GlimSystem>()
            scene?.close()
            BlueprintStore.setStageOpen(false)
            // Closed by the system rather than by Exit to desk: the windows still come back. Exit to desk has already
            // brought them back and emptied the list, so this does nothing then.
            if (BlueprintStore.hiddenForStage.isNotEmpty()) MainScope().launch { leave(navigator, context, closing = false) }
        }
    }

    SpatialView(
        // A room tapped on the table comes into focus, and the table opens its plan; a feature tapped on a room's plan
        // comes into focus there.
        modifier = Modifier.fillMaxSize().pointerInput(scene) {
            detectSpatialPointerEvent(context = context, targetedToEntity = TargetEntity.any(), onEvent = { events ->
                events.filter { it.isUpEvent() }.forEach { e ->
                    val sc = scene ?: return@forEach
                    sc.tileOf(e.targetedEntity)?.let { BlueprintStore.focusTile(it) } ?: sc.roomOf(e.targetedEntity)?.let { BlueprintStore.focusRoom(it) }
                }
                true
            })
        },
        initial = { content, attachments ->
            // What you read and answer comes first: the table's paper and rooms, the deck, Glim's card and the tray,
            // so the stage is usable at once. The models load after.
            val built = TableScene(context, s, TABLE_SPAN, TABLE_WALL, zooms = true)
            breathe()
            built.root.components[TransformComponent::class.java]?.apply {
                setPosition(TABLE_AT)
                setEulerAngles(EulerAngles(TABLE_TILT, 0f, 0f))
            }
            built.tilt = TABLE_TILT
            built.tagScale = TAG_SCALE
            built.labelScale = LABEL_SCALE
            content.addEntity(built.root)
            built.publish(content, onRoom = { BlueprintStore.focusRoom(it) }, onTile = { BlueprintStore.focusTile(it) })
            scene = built
            place(attachments.entity(CARD_ID), CARD_AT, EulerAngles(CARD_TILT, CARD_YAW, 0f), CARD_SCALE)?.let { content.addEntity(it) }
            place(attachments.entity(STRIP_ID), STRIP_AT, EulerAngles(STRIP_TILT, 0f, 0f), STRIP_SCALE)?.let { content.addEntity(it) }
            place(attachments.entity(NAV_ID), NAV_AT, EulerAngles(NAV_TILT, NAV_YAW, 0f), NAV_SCALE)?.let { content.addEntity(it) }
            place(attachments.entity(PACKS_ID), PACKS_AT, EulerAngles(PACKS_TILT, PACKS_YAW, 0f), PACKS_SCALE)?.let { content.addEntity(it) }
            content.addEntity(StageSet.lights(TABLE_AT))
            // The place: the city through the windows, the table's light on the floor and dust in it.
            content.addEntity(StageSet.skyline(context)); breathe()
            content.addEntity(StageSet.spill(TABLE_AT, TABLE_SPAN))
            content.addEntity(StageSet.dust(TABLE_AT))
            // One model at a time, with a breath between them: loading parses on the main thread, and back to back
            // the loads starve input long enough for the system to call the app unresponsive.
            built.dress(); breathe()
            built.furnish(); breathe()
            // The stand reaches the underside of the tipped table's near edge; the top hinges up from there.
            val tilt = Math.toRadians(TABLE_TILT.toDouble())
            content.addEntity(StageSet.stand(TABLE_AT, TABLE_SPAN * 0.92f, built.depth * 0.85f, TABLE_AT.y - (built.depth / 2 * kotlin.math.sin(tilt)).toFloat() - 0.08f)); breathe()
            // Glim floats above the table's far edge, left of its card, looking down at the table.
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
                s.wings.forEach { w -> attachments.entity("wing-${w.id}")?.let { sc.placeWingLabel(w.id, it) } }
                // Glim looks at the place on the table it is talking about, else the table's middle.
                glimRig?.let { rig ->
                    rig.aim(onTable(sc.placeTop(focus?.roomId)))
                    rig.mood(glim.mood)
                }
            }
        },
        attachments = {
            tags.forEach { t -> AttachmentPanel(id = "tag-${t.featureId}") { PaperTag(t) } }
            s.wings.forEach { w -> AttachmentPanel(id = "wing-${w.id}") { WingLabel(w.letter, w.name) { BlueprintStore.focusWing(w.id) } } }
            AttachmentPanel(id = PACKS_ID) { PacksTray(s) }
            AttachmentPanel(id = CARD_ID) { GlimCard(s, card, index, cards.size, decided, onDecided = { BlueprintStore.standupStep(1, cards.size) }) }
            AttachmentPanel(id = NAV_ID) { TableNav(s, focus) }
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
private const val NAV_ID = "standup_nav"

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
 * like a drafting table. Read from this close, the rooms' glass walls stand about 6 cm.
 */
private const val TABLE_SPAN = 1.8f
private val TABLE_AT = Vector3(0f, 0.98f, -1.11f)
private const val TABLE_TILT = 8f
private const val TABLE_WALL = 0.032f

/** Glim's card: above the far edge, right of centre, at eye height, turned a little toward you and tipped back. */
private val CARD_AT = Vector3(0.44f, 1.66f, -1.82f)
private const val CARD_YAW = -8f
private const val CARD_TILT = -6f
private const val CARD_SCALE = 1.35f

/** The deck's controls: on the near frame in the middle, tipped up toward the eye. */
private val STRIP_AT = Vector3(0f, 0.99f, -0.6f)
private const val STRIP_TILT = -62f
private const val STRIP_SCALE = 0.95f

/** The way round the product: on the near frame right of the deck's controls, tipped up toward the eye as they are. */
private val NAV_AT = Vector3(0.5f, 0.995f, -0.6f)
private const val NAV_YAW = 0f
private const val NAV_TILT = -62f
private const val NAV_SCALE = 0.6f

/** The packs: on the near frame at the left, like a panel at the wrist. */
private val PACKS_AT = Vector3(-0.74f, 0.99f, -0.56f)
private const val PACKS_TILT = -55f
private const val PACKS_YAW = 18f
private const val PACKS_SCALE = 0.75f

/** Glim's head: floating above the table's far edge, left of its card, a little below eye height. */
private val GLIM_AT = Vector3(-0.42f, 1.74f, -2.0f)
private const val GLIM_SCALE = 1.6f

/** Paper tags at about 8 cm across, the wing names over the far edge about a wing wide: the table is at arm's length. */
private const val TAG_SCALE = 0.6f
private const val LABEL_SCALE = 0.95f
