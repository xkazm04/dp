package io.github.xkazm04.dp.ui.table

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.design.Badge
import com.pico.spatial.ui.design.BadgeDefaults
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.dsl.registerSystem
import com.pico.spatial.ui.foundation.dsl.unregisterSystem
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialDragGesture
import com.pico.spatial.ui.foundation.gesture.detectSpatialPointerEvent
import com.pico.spatial.ui.foundation.gesture.detectSpatialScaleGesture
import io.github.xkazm04.dp.state.BlueprintStore
import io.github.xkazm04.dp.ui.common.Fixed
import io.github.xkazm04.dp.ui.common.Palette
import io.github.xkazm04.dp.ui.standup.GlimRig
import io.github.xkazm04.dp.ui.standup.GlimSystem

/**
 * The light table: the same plan as the sheet, in the volumetric window, with the stand-up's table at desk scale: the
 * drawn paper, fixtures, pins with tags, the scan curtain, and Glim on open paper looking at the focused room. The
 * one label is the focused room's name. Drag to rotate, pinch to scale, tap a room to focus it everywhere.
 */
@Composable
fun LightTable(modifier: Modifier = Modifier, span: Float = 0.9f, interactive: Boolean = true) {
    val site by BlueprintStore.site.collectAsState()
    val lens by BlueprintStore.lens.collectAsState()
    val focus by BlueprintStore.focus.collectAsState()
    val decided by BlueprintStore.decided.collectAsState()
    val scan by BlueprintStore.scan.collectAsState()
    val atId by BlueprintStore.at.collectAsState()
    val compare by BlueprintStore.compare.collectAsState()
    val preview by BlueprintStore.preview.collectAsState()
    val context = LocalContext.current
    val s = site ?: return
    var view by remember { mutableStateOf<SpatialViewContent?>(null) }
    var scene by remember { mutableStateOf<TableScene?>(null) }
    var glimRig by remember { mutableStateOf<GlimRig?>(null) }
    // Scenes a change of theme has replaced, closed once their panels hang on the new one.
    val replaced = remember { mutableListOf<TableScene>() }
    val glim by BlueprintStore.glim.collectAsState()
    val deferred by BlueprintStore.deferred.collectAsState()
    val tags = tagsFor(s, s.queue(decided, deferred).map { it.decision!!.proposal }, focus?.tileId, lens)
    var yaw by remember { mutableFloatStateOf(-20f) }
    var scale by remember { mutableFloatStateOf(1f) }
    var scaling by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        registerSystem<GlimSystem>()
        onDispose {
            unregisterSystem<GlimSystem>()
            replaced.forEach { it.close() }
            scene?.close()
        }
    }

    // The scene keeps the colours it was built with, so each theme gets its own. The view and its panels stay: the
    // system now and then fails to show a panel made just as others are let go.
    LaunchedEffect(view, Palette.theme) {
        val content = view ?: return@LaunchedEffect
        val built = TableScene(context, s, span)
        built.tilt = TILT
        built.tagScale = 0.55f
        built.labelScale = 0.42f
        content.addEntity(built.root)
        built.publish(content, onRoom = { BlueprintStore.focusRoom(it) }, onTile = { BlueprintStore.focusTile(it) })
        scene?.let { replaced += it }
        glimRig = null
        // Before the models load, so a table closed meanwhile is let go.
        scene = built
        built.dress()
        built.furnish()
        // Glim at desk scale, floating over the table's far left. It stays inside the table's footprint: the window clips
        // anything outside its volume. A child of the table, so it turns and scales with it; its aim is in the table's
        // own space.
        val rig = GlimRig.build(Vector3(-span * 0.32f, span * 0.24f, -built.depth * 0.3f), Vector3(0f, 0f, 0f), span * 0.5f)
        if (built.closed) return@LaunchedEffect
        built.root.addChild(rig.root)
        glimRig = rig
    }

    Box(modifier) {
        SpatialView(
            modifier = if (!interactive) Modifier else Modifier
                .pointerInput(scene) {
                    detectSpatialPointerEvent(context = context, targetedToEntity = TargetEntity.any(), onEvent = { events ->
                        events.filter { it.isUpEvent() }.forEach { e -> scene?.roomOf(e.targetedEntity)?.let { BlueprintStore.focusRoom(it) } }
                        true
                    })
                }
                .pointerInput(Unit) {
                    detectSpatialDragGesture(context = context, onDrag = { v -> if (!scaling) yaw += v.dragAmount.x * DRAG_DEGREES })
                }
                .pointerInput(Unit) {
                    detectSpatialScaleGesture(
                        context = context,
                        onScaleStart = { scaling = true },
                        onScaleEnd = { scaling = false },
                        onScale = { v -> scale = (scale * v.scaleValue).coerceIn(0.5f, 1.8f) },
                    )
                },
            initial = { content, _ -> view = content },
            update = { content, attachments ->
                scene?.let { sc ->
                    sc.apply(lens, focus, decided, scan, if (compare) null else site?.snapshot(atId), if (compare) site?.snapshot(atId)?.since?.get(lens) else null, preview)
                    tags.forEach { t -> attachments.entity("tag-${t.featureId}")?.let { sc.placeTag(t.featureId, it) } }
                    sc.keepTags(tags.map { it.featureId }.toSet())
                    s.wings.forEach { w -> attachments.entity("wing-${w.id}")?.let { sc.placeWingLabel(w.id, it) } }
                    attachments.entity(LABEL_ID)?.let { sc.placeSign(it, Vector3(0f, span * 0.42f, 0f)) }
                    glimRig?.let { rig ->
                        rig.aim(sc.placeTop(focus?.roomId))
                        rig.mood(glim.mood)
                    }
                    sc.root.components[TransformComponent::class.java]?.apply {
                        setEulerAngles(EulerAngles(TILT, yaw, 0f))
                        setScaleVector(Vector3(scale))
                        // A little toward the viewer: the window opens deep beside the sheet, and the front half of the
                        // volume is otherwise empty. Not so far that a turned table leaves the volume.
                        setPosition(Vector3(0f, -span * 0.12f, span * 0.12f))
                    }
                    replaced.forEach { content.removeEntity(it.root); it.close() }
                    replaced.clear()
                }
            },
            attachments = {
                tags.forEach { t -> AttachmentPanel(id = "tag-${t.featureId}") { PaperTag(t) } }
                s.wings.forEach { w -> AttachmentPanel(id = "wing-${w.id}") { WingLabel(w.letter, w.name) { BlueprintStore.focusWing(w.id) } } }
                AttachmentPanel(id = LABEL_ID) {
                    val roomId = focus?.roomId
                    val name = roomId?.let { s.room(it)?.name }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (name != null) {
                            Badge(
                                badgeColor = BadgeDefaults.badgeColors(backgroundColor = Palette.paper.copy(alpha = 0.85f), contentColor = Palette.ink),
                                radius = 40.dp,
                                contentPadding = PaddingValues(horizontal = 40.dp, vertical = 18.dp),
                            ) {
                                Text("$name · ${s.trouble(roomId!!, lens, decided, scan.revealed(lens))} in trouble", fontSize = 40.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        // The hint rides with the table, where it reads at the table's distance, with the room behind it.
                        if (interactive) {
                            Spacer(Modifier.height(10.dp))
                            Text("Drag to rotate · pinch to scale · tap a room", fontSize = 32.sp, color = Fixed.air2)
                        }
                    }
                }
            },
        )
    }
}

private const val LABEL_ID = "table_label"
private const val DRAG_DEGREES = 0.15f
private const val TILT = 18f
