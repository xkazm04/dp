package io.github.xkazm04.dp.ui.table

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.AccessibilityComponent
import com.pico.spatial.ui.foundation.content.setAccessibilityActions
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.ParticleComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.particle.ParticleBlendingMode
import com.pico.spatial.core.ecs.particle.ParticleColorVaryingProperty
import com.pico.spatial.core.ecs.particle.ParticleEmissionLocation
import com.pico.spatial.core.ecs.particle.ParticleEmitterShape
import com.pico.spatial.core.ecs.particle.ParticleEmitterShapeType
import com.pico.spatial.core.ecs.particle.ParticleSpace
import com.pico.spatial.core.ecs.particle.ParticleVaryingPropertyType
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.Resource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import io.github.xkazm04.dp.contract.bake.Change
import io.github.xkazm04.dp.contract.bake.FeatureFixture
import io.github.xkazm04.dp.contract.bake.RoomBox
import io.github.xkazm04.dp.contract.bake.Snapshot
import io.github.xkazm04.dp.contract.plan.PlanBox
import io.github.xkazm04.dp.contract.plan.PlanTile
import io.github.xkazm04.dp.contract.plan.PlanTileHealthValue as Health
import io.github.xkazm04.dp.model.Look
import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.model.Verdict
import io.github.xkazm04.dp.model.cell
import io.github.xkazm04.dp.state.Focus
import io.github.xkazm04.dp.state.ScanPlayback
import io.github.xkazm04.dp.ui.common.Fixed
import io.github.xkazm04.dp.ui.common.Palette
import io.github.xkazm04.dp.ui.common.Palette.toColor4
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The light table as entities. A backlit sheet of blueprint paper (the site drawn as a texture by [Paper]) inside a lit
 * white rim; on it the site as an architect's glass model: every room's walls standing low in thin lit glass, open at
 * the top, each bay inside it walled off a little lower, and every feature a low open cell in the bay's grid. A cell
 * whose reading is bad glows red, watch amber, so trouble reads as lit cells across the plan; the cells a previewed
 * approval would clear glow mint. Each bay holds one white fixture, the furniture most of its features stand as. The
 * room in focus rises as a lit glass column and the other wings dim. [span] is the paper's width in metres, so the same
 * scene serves the volume window and the stand-up stage; [wall] is the rooms' height, as a share of the span.
 *
 * A table that [zooms] shows the focused room's own plan across the whole paper instead ([RoomView]).
 *
 * There is no bloom on the headset, so every bright edge carries a wider, faint twin: the glow is drawn, not
 * post-processed. It is added light on dark paper and a see-through tint on light paper ([glowBlend]).
 *
 * The materials keep the colours they were made with: after a change of theme, [close] this table and build another.
 */
class TableScene(context: Context, private val site: Site, private val span: Float, wall: Float = 0.04f, private val zooms: Boolean = false) {
    val root = Entity().apply { setName("table") }
    /** Everything of the whole-site view: rooms, cells, glyphs and pins. Hidden while the table shows one room's plan. */
    private val siteGroup = Entity().apply { setName("site"); components.set(TransformComponent()) }
    /** One room's plan per room the table has zoomed to, built the first time. */
    private val roomViews = mutableMapOf<String, RoomView>()
    /** The room the table shows, or null for the whole site. */
    private var shownRoom: String? = null
    /** The fixture kit, once [furnish] has loaded it; room plans clone from it. */
    private var templates: Map<FeatureFixture, Entity> = emptyMap()
    private val paper = Paper(context, site)
    private val layout = paper.layout
    private val unitPerMetre = (layout.width / span).toFloat()
    /** The paper's depth in metres. */
    val depth = (layout.height / unitPerMetre).toFloat()
    private val materials = mutableMapOf<String, Material>()
    /** Everything made global ([keep]): nothing else lets it go, so [close] does. */
    private val globals = mutableListOf<Resource>()
    private val scanLine: Entity
    private val pins = mutableMapOf<String, Pin>()
    private val tags = mutableMapOf<String, Entity>()
    private val wingLabels = mutableMapOf<String, Entity>()
    private val paperMesh: MeshResource
    private val paperEntity: ModelEntity
    private var paperTexture: TextureResource? = null
    private var paperState: Paper.State? = null
    private var paperRevealed = 1f
    /** Where the paper is drawn: started on the main thread, the drawing itself on a background thread. */
    private val drawing = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val paperLock = Mutex()

    /** The rooms' walls, the bays' partitions, the cells' height and the edge light's width, in metres. */
    private val wallH = span * wall
    private val partitionH = wallH * PARTITION
    private val cellH = wallH * CELL
    private val e = span * EDGE_SHARE
    /** Where a pin's bead floats, over its cell, and where a tagged pin's tag hangs, high over the walls. */
    private val beadY = cellH + span * 0.009f
    private val tagY = wallH * TAG_RISE

    /** Each wing's lit edges and their glow, merged: dimmed together when another wing or room is in focus. */
    private val wingEdges = mutableMapOf<String, Pair<ModelEntity, ModelEntity>>()
    private val wingEdgeMesh = mutableMapOf<String, Pair<MeshResource, MeshResource>>()
    private var dimmedWings: Set<String>? = null
    /** Each room's glass: what a tap or a hover lands on. */
    private val roomGlass = mutableMapOf<String, Entity>()
    private val byUuid = mutableMapOf<Long, String>()
    /** The lit column a focused room rises as, built the first time it is focused. */
    private val columns = mutableMapOf<String, Entity>()
    private var columnShown: String? = null
    /** The cells lit for their reading: one merged overlay per light, rebuilt when what is lit changes. */
    private val overlays = mutableMapOf<String, ModelEntity>()
    private var litKey: Map<String, String>? = null

    /** A survey pin: its bead and halo over the cell, and for a tagged pin a hairline stem to its tag and a head bead. */
    private class Pin(val entity: Entity, val x: Float, val z: Float, val stem: Entity)

    /** Plan units to table metres, the table's centre at the origin. */
    private fun mx(u: Double) = ((u - layout.left) / unitPerMetre).toFloat() - span / 2
    private fun mz(v: Double) = ((v - layout.top) / unitPerMetre).toFloat() - depth / 2
    private fun len(u: Double) = (u / unitPerMetre).toFloat()

    /** A plan box's centre on the table, and its width and depth, drawn [inset] plan units in from its edges. */
    private data class Rect(val x: Float, val z: Float, val w: Float, val d: Float)
    private fun rect(b: PlanBox, inset: Double = 0.0) = Rect(mx(b.x + b.w / 2), mz(b.y + b.h / 2), len(b.w - inset * 2), len(b.h - inset * 2))

    init {
        root.components.set(TransformComponent())
        root.addChild(siteGroup)

        // The body under the paper: a dark slab a little larger than the sheet.
        val rim = span * 0.022f
        root.addChild(ModelEntity(MeshKit().box(Vector3(-span / 2 - rim, -0.03f, -depth / 2 - rim), Vector3(span / 2 + rim, -0.002f, depth / 2 + rim)).mesh("table-body"), material("body", Fixed.tableBody)))

        // The paper, backlit: an unlit texture, no tone mapping, so the drawing keeps its colours. Until the first
        // drawing it is plain paper; apply() gives it a new material for each drawing.
        paperMesh = MeshKit().plane(-span / 2, -depth / 2, span / 2, depth / 2, 0f).mesh("table-paper")
        paperEntity = ModelEntity(paperMesh, material("paper-blank", Palette.tableBlank))
        root.addChild(paperEntity)

        // The lit rim: a bright white strip round the sheet where the light box shows past the paper, and its glow.
        val t = span * 0.006f
        root.addChild(ModelEntity(MeshKit().ring(span + t * 2, depth + t * 2, t, -0.001f, t * 0.8f).mesh("table-rim"), material("rim", Palette.rim)))
        root.addChild(ModelEntity(MeshKit().ring(span + t * 2, depth + t * 2, t * 5, 0f, t * 0.3f).mesh("table-rim-glow"), material("rim-glow", Palette.rim, BlendingMode.ADD, 0.32f)))
        // The edge light's bloom: a wider, fainter band round the sheet, as the light box spills past the frame.
        root.addChild(ModelEntity(MeshKit().ring(span + t * 14, depth + t * 14, t * 12, t * 0.2f, t * 0.4f).mesh("table-rim-bloom"), material("rim-bloom", Palette.rim, BlendingMode.ADD, 0.08f)))

        buildRooms()

        // The scan band: a curtain of light sweeping across (a bright core, a soft wide glow trailing it), and its
        // light on the paper. See-through, so it never reads as a solid wall.
        scanLine = Entity().apply { components.set(TransformComponent()) }
        val bandH = wallH * 2.2f
        scanLine.addChild(ModelEntity(MeshKit().wall(-depth / 2, depth / 2, 0f, bandH, 0f).mesh("scan-curtain"), curtainMaterial()))
        scanLine.addChild(ModelEntity(MeshKit().box(Vector3(-span * 0.0012f, 0f, -depth / 2), Vector3(span * 0.0012f, span * 0.004f, depth / 2)).mesh("scan-foot"), material("scan-foot", Palette.scanCore)))
        scanLine.addChild(ModelEntity(MeshKit().plane(-span * 0.06f, -depth / 2, span * 0.004f, depth / 2, 0.0015f).mesh("scan-floor"), material("scan-floor", Palette.scan, glowBlend, glow(0.30f, 0.20f))))
        scanLine.addChild(scanMotes(bandH))
        scanLine.enabled = false
        root.addChild(scanLine)

        // A survey pin for every feature a finding names: a warm bead floating over its cell, with a soft halo. The pins
        // that carry a tag ([keepTags]) also show a hairline stem up to it. Which pins stand is decided in apply().
        val beadMesh = keep(MeshResource.createSphere(span * 0.0042f))
        val haloMesh = keep(MeshResource.createSphere(span * 0.0085f))
        val headMesh = keep(MeshResource.createSphere(span * 0.0055f))
        val stemMesh = MeshKit().box(Vector3(-span * 0.00035f, beadY, -span * 0.00035f), Vector3(span * 0.00035f, tagY, span * 0.00035f)).mesh("pin-stem")
        val found = site.ledger.map { it.feature }.toSet()
        for (tile in site.plan.tiles.filter { it.id in found }) {
            val r = rect(tile.box)
            val pin = Entity().apply { components.set(TransformComponent().apply { setPosition(Vector3(r.x, 0f, r.z)) }) }
            pin.addChild(ModelEntity(beadMesh, material("pin-bead", Palette.pinBead)).apply { components[TransformComponent::class.java]?.setPosition(Vector3(0f, beadY, 0f)) })
            pin.addChild(ModelEntity(haloMesh, material("pin-halo", Palette.pinHalo, glowBlend, glow(0.30f, 0.22f))).apply { components[TransformComponent::class.java]?.setPosition(Vector3(0f, beadY, 0f)) })
            val stem = Entity().apply { components.set(TransformComponent()) }
            stem.addChild(ModelEntity(stemMesh, material("pin-stem", Palette.pinStem)))
            stem.addChild(ModelEntity(headMesh, material("pin-head", Palette.amber)).apply { components[TransformComponent::class.java]?.setPosition(Vector3(0f, tagY, 0f)) })
            stem.addChild(ModelEntity(haloMesh, material("pin-halo", Palette.pinHalo, glowBlend, glow(0.30f, 0.22f))).apply { components[TransformComponent::class.java]?.setPosition(Vector3(0f, tagY, 0f)) })
            stem.enabled = false
            pin.addChild(stem)
            pin.enabled = false
            siteGroup.addChild(pin)
            pins[tile.id] = Pin(pin, r.x, r.z, stem)
        }
    }

    /**
     * The rooms at rest, in glass. Per wing, every room's walls (corner posts, a top rail and a foot rail), every bay's
     * partition (posts and a rail, lower) and every feature's open cell (a rail at cell height) are merged into one mesh
     * of lit edges and one of their glow, so a wing dims as one. Each room's glass walls stand on their own: a tap or a
     * hover lands on them.
     */
    private fun buildRooms() {
        for (wing in site.plan.wings) {
            val edges = MeshKit()
            val glow = MeshKit()
            val glass = MeshKit()
            for (room in site.roomsIn(wing.id)) {
                val r = rect(room.box, ROOM_INSET)
                edges.at(r.x, r.z).ring(r.w, r.d, e, wallH - e, wallH).ring(r.w, r.d, e, 0f, e).posts(r.w, r.d, e, 0f, wallH)
                glow.at(r.x, r.z).ring(r.w, r.d, e * 4f, wallH - e, wallH).posts(r.w, r.d, e * 3f, 0f, wallH)
                for (bay in site.bays(room.id)) {
                    val b = rect(bay.box, BAY_INSET)
                    edges.at(b.x, b.z).ring(b.w, b.d, e * 0.7f, partitionH - e * 0.7f, partitionH).posts(b.w, b.d, e * 0.7f, 0f, partitionH)
                    glow.at(b.x, b.z).ring(b.w, b.d, e * 2.8f, partitionH - e, partitionH)
                    glass.at(b.x, b.z).ring(b.w, b.d, e * 0.25f, 0f, partitionH)
                    for (tile in site.tiles(bay.id)) {
                        val c = rect(tile.box, CELL_INSET)
                        edges.at(c.x, c.z).ring(c.w, c.d, e * 0.5f, cellH - e * 0.5f, cellH)
                    }
                }
                // The room's own glass, which a tap or a hover finds. Its entity stands half a wall up: the collision box
                // is centred on it.
                val faceMesh = MeshKit().ring(r.w, r.d, e * 0.3f, -wallH / 2, wallH / 2).mesh("room-glass-${room.id}")
                val faces = ModelEntity(faceMesh, material("glass", Palette.glass, BlendingMode.TRANSPARENT, 0.07f))
                faces.setName(room.id)
                faces.components[TransformComponent::class.java]?.setPosition(Vector3(r.x, wallH / 2, r.z))
                faces.components.set(InteractableComponent())
                faces.components.set(HoverEffectComponent())
                faces.components.set(CollisionComponent(collisionShape = listOf(ShapeResource.createBox(Vector3(r.w, wallH, r.d))), physicsMaterial = PhysicsMaterialResource()))
                faces.components.set(AccessibilityComponent("Room: ${room.name}", "${site.tilesInRoom(room.id).size} features; opens its plan").apply { isAccessibilityElement = true })
                siteGroup.addChild(faces)
                roomGlass[room.id] = faces
                byUuid[faces.getUUID()] = room.id
            }
            if (edges.isEmpty) continue
            val edgeMesh = edges.mesh("wing-edges-${wing.id}")
            val glowMesh = glow.mesh("wing-glow-${wing.id}")
            val lit = ModelEntity(edgeMesh, material("edge", Palette.edge))
            val halo = ModelEntity(glowMesh, material("edge-glow", Palette.glass, glowBlend, glow(0.20f, 0.10f)))
            siteGroup.addChild(lit)
            siteGroup.addChild(halo)
            if (!glass.isEmpty) siteGroup.addChild(ModelEntity(glass.mesh("wing-glass-${wing.id}"), material("partition-glass", Palette.glass, BlendingMode.TRANSPARENT, 0.035f)))
            wingEdges[wing.id] = lit to halo
            wingEdgeMesh[wing.id] = edgeMesh to glowMesh
        }
    }

    /**
     * Motes riding the scan band: fine sparks born along the band's whole depth that drift up and fade, left behind
     * in world space as the band moves on, so the sweep reads as light passing over the paper.
     */
    private fun scanMotes(bandH: Float): Entity = Entity().apply {
        components.set(TransformComponent().apply { setPosition(Vector3(0f, bandH * 0.15f, 0f)) })
        components.set(ParticleComponent().apply {
            emitterShape = ParticleEmitterShape(ParticleEmitterShapeType.BOX, Vector3(span * 0.006f, bandH * 0.3f, depth), ParticleEmissionLocation.VOLUME, 0f, 0f)
            blendingMode = if (Palette.glowAdds) ParticleBlendingMode.ADDITIVE else ParticleBlendingMode.ALPHA
            maxParticleCount = 400
            birthRate = 140f
            lifetime = 1.4f
            startSize = span * 0.005f
            startSpeed = span * 0.02f
            emitSpreadingAngle = 35f
            startColor = ParticleColorVaryingProperty(ParticleVaryingPropertyType.RANDOM, Palette.scan.toColor4(), Palette.scanCore.toColor4())
            mainSimulation.simulationSpace = ParticleSpace.WORLD
            mainSimulation.acceleration = Vector3(0f, span * 0.01f, 0f)
            isLoop = true
            isEmitting = true
        })
    }

    /**
     * The scan curtain's light: black is nothing where glows add; where they tint, its alpha fades it. Brightest where it meets the paper and fading to nothing
     * above the rooms, and softer toward the table's near and far edges. The texture is set before the material is
     * used, which is the only way a texture reaches the renderer.
     */
    private fun curtainMaterial(): Material {
        val w = 32; val h = 128
        val px = IntArray(w * h)
        val c = Palette.scan
        for (y in 0 until h) for (x in 0 until w) {
            // The image's bottom is the curtain's foot (the engine reads V from the bottom). Two empty rows at each end
            // keep the sampler's wrap from drawing a line along the top; the bright foot bar covers the bottom.
            val low = ((y - 2) / (h - 5f)).coerceIn(0f, 1f)
            val glow = if (y < 2 || y > h - 3) 0f else low * low
            val ends = 1f - kotlin.math.abs(x / (w - 1f) * 2f - 1f).let { it * it * it * it }
            val k = (glow * ends).coerceIn(0f, 1f)
            fun ch(v: Float) = (v * 255 * k + 40 * k * k).toInt().coerceAtMost(255)
            px[y * w + x] = if (Palette.glowAdds) android.graphics.Color.argb(255, ch(c.red), ch(c.green), ch(c.blue)) else c.copy(alpha = k * CURTAIN_TINT).toArgb()
        }
        val tex = keep(TextureResource.create(Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)))
        return keep(UnlitMaterial.create(glowBlend).apply {
            setBaseColor(Fixed.untinted.toColor4())
            setBaseColorTexture(tex)
            setCullingMode(MaterialCullingMode.NONE)
            setApplyToneMapping(false)
            setDepthWrite(false)
        })
    }

    /**
     * Dresses the table in its physical parts: the aluminium frame and the light box under the glass, a model made for
     * a sheet 1.0 wide ([FRAME_DEPTH] deep), scaled to this table's span and depth.
     */
    suspend fun dress() {
        val frame = Entity.loadSuspend("asset://art/light_table_frame.glb")
        if (closed) return
        frame.components[TransformComponent::class.java]?.setScaleVector(Vector3(span, span, span * (depth / span) / FRAME_DEPTH))
        root.addChild(frame)
    }

    /**
     * Furnishes the plan: each bay holds one white fixture from the kit (tools/art/fixtures.py), the kind most of its
     * features stand as (baked), standing in the middle of the bay over its cells. Each kind loads once; the rest are
     * clones sharing its meshes and materials. The room plans clone each feature's own fixture from the same kit.
     */
    suspend fun furnish() {
        val kinds = site.plan.tiles.mapNotNull { site.feature(it.id)?.fixture }.toSet()
        val templates = kinds.associateWith { k -> Entity.loadSuspend("asset://art/fixture_${k.name.lowercase()}.glb") }
        if (closed) return
        this.templates = templates
        for (bay in site.plan.bays) {
            val kind = site.bayGlyph(bay.id)?.let { site.feature(it)?.fixture } ?: continue
            val fixture = templates[kind]?.clone(Entity.CloneOptions(true, true)) ?: continue
            // The kit is made for a 1.0 by 0.5 footprint, up to 0.32 high; a bay's glyph fills most of its bay, no
            // taller than the partitions.
            val b = rect(bay.box, BAY_INSET)
            val s = minOf(b.w * GLYPH_FILL, b.d * GLYPH_FILL * 2f, partitionH * 1.3f / 0.32f)
            fixture.components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(b.x, 0.0015f, b.z))
                setScaleVector(Vector3(s, s, s))
            }
            siteGroup.addChild(fixture)
        }
    }

    private var content: SpatialViewContent? = null
    private var onRoom: (String) -> Unit = {}
    private var onTile: (String) -> Unit = {}

    /**
     * Publishes the table's places to Accessibility, so a screen reader or automation can do what a tap does: each
     * room's glass opens its plan ([onRoom]) and each feature on a room's plan, built later, focuses it ([onTile]).
     * Call once, on the main thread, from the view's initial block.
     */
    fun publish(content: SpatialViewContent, onRoom: (String) -> Unit, onTile: (String) -> Unit) {
        this.content = content
        this.onRoom = onRoom
        this.onTile = onTile
        roomGlass.forEach { (id, glass) ->
            content.setAccessibilityActions(glass, "table.room.$id") { onClick(label = "Open plan") { onRoom(id); true } }
        }
    }

    private fun publishTile(target: Entity, tileId: String) {
        content?.setAccessibilityActions(target, "table.feature.$tileId") { onClick(label = "Focus") { onTile(tileId); true } }
    }

    /** The room a tapped entity stands for, if any. */
    fun roomOf(entity: Entity?): String? = entity?.let { byUuid[it.getUUID()] }

    /** The feature a tapped entity stands for on the room's plan in view, if any. */
    fun tileOf(entity: Entity?): String? = entity?.let { e -> roomViews[standing]?.tileByUuid?.get(e.getUUID()) }

    /**
     * Applies the shared state, read as the sheet reads it ([Look]): the paper as drawn for the lens, place, decisions,
     * time, scan, compare ([since]) and preview; each feature's cell lit for its reading (as of [shown] when a past
     * snapshot is on) and mint where a [preview]ed approval would clear it; the focused room's column and the dimmed
     * wings; pins behind the scan line.
     */
    fun apply(lens: String, focus: Focus?, decided: Map<String, Verdict>, scan: ScanPlayback, shown: Snapshot? = null, since: Change? = null, preview: String? = null) {
        // The paper follows the scan in steps, not once per frame.
        val revealed = scan.revealed(lens)
        if (revealStep(revealed) != revealStep(paperRevealed)) paperRevealed = revealed
        val look = Look(site, lens, shown, revealed, since, decided, preview)
        // A table that zooms shows the focused room's plan; otherwise, and with no room in focus, the whole site.
        last = { apply(lens, focus, decided, scan, shown, since, preview) }
        val wanted = if (zooms) focus?.roomId?.takeIf { site.roomPlan(it) != null } else null
        // Into a room from the whole site, the room first rises as its lit column and holds a moment, so you see which
        // room the table goes into; then the paper becomes its plan. Between rooms, and back out, it changes at once.
        if (wanted != requested) {
            requested = wanted
            if (wanted != null && shownRoom == null) {
                drawing.launch {
                    kotlinx.coroutines.delay(LIFT_HOLD_MS)
                    if (requested == wanted) { show(wanted); last?.invoke() }
                }
            } else show(wanted)
        }
        val zoom = shownRoom
        val state = Paper.State(lens, focus?.roomId, focus?.tileId, decided, shown, paperRevealed, since, look.preview, room = zoom)
        if (state != paperState) {
            paperState = state
            drawing.launch {
                // Drawing the sheet and making its texture both take long (the texture measured 2.6–3.3 s in the
                // emulator; on the main thread it stalled the scan), so both happen off the main thread, one sheet at a
                // time, and a sheet a newer state has overtaken is dropped before its texture is made.
                val next = paperLock.withLock {
                    if (paperState != state) return@withLock null
                    val bitmap = withContext(Dispatchers.Default) { paper.draw(state) }
                    if (paperState != state) null else texture(bitmap)
                } ?: return@launch
                // A texture set on a material already in use does not reach the renderer, so each drawing gets its own
                // material, set before the material is attached. Swapping the component closes the old material.
                val drawn = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
                    setBaseColor(Fixed.untinted.toColor4())
                    setBaseColorTexture(next)
                    setApplyToneMapping(false)
                }
                paperEntity.components.set(ModelComponent(paperMesh, drawn))
                paperTexture?.close()
                paperTexture = next
                reveal(state.room)
            }
        }
        if (zoom == null) {
            light(look)
            // The focused room rises as a lit column; with a room or a wing in focus, the other wings step back.
            val column = focus?.roomId
            if (column != columnShown) {
                columnShown?.let { columns[it]?.enabled = false }
                column?.let { columnOf(it).enabled = true }
                columnShown = column
            }
            dim(focus?.wingId?.let { w -> site.plan.wings.map { it.id }.filter { it != w }.toSet() } ?: emptySet())
        }
        // Pins stand on the features with open findings under the lens: today only, and behind a running scan line.
        val open = if (shown != null) emptySet() else site.rooms.flatMap { site.findingsIn(it.id, lens, decided) }.map { it.feature }
            .filter { !scan.running || site.swept(it, scan.progress) }.toSet()
        pins.forEach { (id, p) -> p.entity.enabled = id in open }
        openPins = open
        // The scan line crosses the site; on a room's plan it shows only while it crosses that room.
        val view = zoom?.let { roomView(it) }
        view?.let { v ->
            if (v.fixtures.isEmpty() && templates.isNotEmpty()) v.furnish()
            v.orbs.forEach { (id, o) -> o.enabled = id in open }
            v.focus(focus?.tileId)
        }
        val scanX = (scan.progress * site.width).let { u -> if (view != null) view.x(u) else mx(u) }
        scanLine.enabled = scan.running && scanX != null && scanX in -span / 2..span / 2
        if (scanLine.enabled) {
            scanLine.components[TransformComponent::class.java]?.setPosition(Vector3(scanX!!, 0f, 0f))
        }
    }

    /** A drawing's texture, made off the main thread, and let go again if the table closes while it is made. */
    private suspend fun texture(drawn: Bitmap): TextureResource {
        var made: TextureResource? = null
        try {
            withContext(Dispatchers.Default) { made = TextureResource.create(drawn) }
        } catch (c: CancellationException) {
            made?.close()
            throw c
        }
        return made!!
    }

    /** The room the table has been asked to show, which [shownRoom] follows after the lift. */
    private var requested: String? = null
    /** The last [apply], run again when a delayed change lands. */
    private var last: (() -> Unit)? = null

    /**
     * Shows [room]'s plan across the table, or the whole site for null: the paper is redrawn for it at once, and what
     * stands on the paper follows when that drawing lands ([reveal]), so a room's walls never stand on the site's paper.
     */
    private fun show(room: String?) {
        if (room == shownRoom) return
        shownRoom = room
    }

    /** What stands on the paper, for the drawing that has just landed: [room]'s plan, or the whole site. */
    private var standing: String? = null
    private fun reveal(room: String?) {
        if (room == standing) return
        standing = room
        wingLabels.values.forEach { it.enabled = room == null }
        siteGroup.enabled = room == null
        roomViews.forEach { (id, v) -> v.group.enabled = id == room }
        room?.let { roomView(it).group.enabled = true }
        // The tags hang over what stands: placed again for it, as their owner placed them last.
        tags.toList().forEach { (id, panel) -> placeTag(id, panel) }
        keepTags(kept)
    }

    /**
     * Lights each feature's cell for what [look] reads there: bad red, watch amber, and mint where the previewed approval
     * would clear it. One overlay per light (a bright rail at the cell's top, its glow, its glass and a wash on the paper
     * under it), rebuilt only when which cells are lit changes: at most once per scan step, lens or decision.
     */
    private fun light(look: Look) {
        val lit = site.plan.tiles.mapNotNull { t ->
            val c = look.cell(t)
            val k = when {
                c.ghost -> GHOST
                c.level == Health.BAD -> BAD
                c.level == Health.WATCH -> WATCH
                else -> return@mapNotNull null
            }
            t.id to k
        }.toMap()
        if (lit == litKey) return
        litKey = lit
        // Bad and the previewed clearing glow in full: a bright rail, its glow, tinted glass and a wash on the paper. Watch
        // is a quieter amber rail, so the few bad cells read first among the many that only want watching.
        for ((k, c) in listOf(BAD to Palette.red, GHOST to Palette.mint)) {
            val tiles = lit.filterValues { it == k }.keys.mapNotNull { site.tile(it) }
            overlay("$k-rail", tiles, c, BlendingMode.OPAQUE, 1f) { m, r -> m.at(r.x, r.z).ring(r.w, r.d, e * 0.9f, cellH - e * 0.9f, cellH + e * 0.3f) }
            overlay("$k-glow", tiles, c, glowBlend, glow(0.30f, 0.20f)) { m, r -> m.at(r.x, r.z).ring(r.w, r.d, e * 3.5f, cellH - e, cellH) }
            overlay("$k-glass", tiles, c, BlendingMode.TRANSPARENT, 0.14f) { m, r -> m.at(r.x, r.z).ring(r.w, r.d, e * 0.3f, 0f, cellH) }
            overlay("$k-wash", tiles, c, glowBlend, glow(0.14f, 0.16f)) { m, r -> m.plane(r.x - r.w / 2, r.z - r.d / 2, r.x + r.w / 2, r.z + r.d / 2, 0.0012f) }
        }
        val watched = lit.filterValues { it == WATCH }.keys.mapNotNull { site.tile(it) }
        overlay("$WATCH-rail", watched, Palette.amber, BlendingMode.TRANSPARENT, 0.7f) { m, r -> m.at(r.x, r.z).ring(r.w, r.d, e * 0.6f, cellH - e * 0.6f, cellH) }
        overlay("$WATCH-glow", watched, Palette.amber, glowBlend, glow(0.10f, 0.08f)) { m, r -> m.at(r.x, r.z).ring(r.w, r.d, e * 2.5f, cellH - e, cellH) }
    }

    /** One light's overlay over [tiles], drawn by [draw] per cell: rebuilt and swapped in, or hidden when none is lit. */
    private fun overlay(key: String, tiles: List<PlanTile>, c: Color, blend: BlendingMode, opacity: Float, draw: (MeshKit, Rect) -> Unit) {
        val entity = overlays[key]
        if (tiles.isEmpty()) { entity?.enabled = false; return }
        val kit = MeshKit()
        tiles.forEach { draw(kit, rect(it.box, CELL_INSET)) }
        val mesh = kit.build("cells-$key", global = false)
        val mat = material("cells-$key", c, blend, opacity)
        if (entity == null) {
            ModelEntity(mesh, mat).also { overlays[key] = it; siteGroup.addChild(it) }
        } else {
            entity.components.set(ModelComponent(mesh, mat))
            entity.enabled = true
        }
    }

    /** Dims every wing in [wings] and brings the rest back: their edges fade and their glow all but goes. */
    private fun dim(wings: Set<String>) {
        if (wings == dimmedWings) return
        dimmedWings = wings
        wingEdges.forEach { (id, pair) ->
            val (edgeMesh, glowMesh) = wingEdgeMesh.getValue(id)
            val dimmed = id in wings
            pair.first.components.set(ModelComponent(edgeMesh, if (dimmed) material("edge-dim", Palette.edge, BlendingMode.TRANSPARENT, 0.2f) else material("edge", Palette.edge)))
            pair.second.components.set(ModelComponent(glowMesh, if (dimmed) material("edge-glow-dim", Palette.glass, glowBlend, glow(0.03f, 0.02f)) else material("edge-glow", Palette.glass, glowBlend, glow(0.20f, 0.10f))))
        }
    }

    /**
     * The lit column a focused room rises as: its walls carried on up past the rest in accent glass, a bright rail at
     * the top and a faint lid, as if the room were lifted out of the model to be looked at.
     */
    private fun columnOf(roomId: String): Entity = columns.getOrPut(roomId) {
        val room = site.room(roomId)!!
        val r = rect(room.box, ROOM_INSET)
        val top = wallH * COLUMN
        Entity().apply {
            components.set(TransformComponent().apply { setPosition(Vector3(r.x, 0f, r.z)) })
            addChild(ModelEntity(MeshKit().ring(r.w, r.d, e * 1.3f, top - e * 1.3f, top).posts(r.w, r.d, e * 1.3f, 0f, top).ring(r.w, r.d, e * 1.3f, wallH - e, wallH).mesh("column-edges-$roomId"), material("column-edge", Palette.accent)))
            addChild(ModelEntity(MeshKit().ring(r.w, r.d, e * 5f, top - e, top).posts(r.w, r.d, e * 4f, 0f, top).mesh("column-glow-$roomId"), material("column-glow", Palette.accent, glowBlend, glow(0.24f, 0.14f))))
            addChild(ModelEntity(MeshKit().ring(r.w, r.d, e * 0.3f, 0f, top).mesh("column-glass-$roomId"), material("column-glass", Palette.accent, BlendingMode.TRANSPARENT, 0.12f)))
            addChild(ModelEntity(MeshKit().plane(-r.w / 2, -r.d / 2, r.w / 2, r.d / 2, top).mesh("column-lid-$roomId"), material("column-lid", Palette.accent, glowBlend, glow(0.05f, 0.05f))))
            enabled = false
            siteGroup.addChild(this)
        }
    }

    /**
     * Where Glim looks when it talks about [roomId], in the table's own space: the top of the room's column, the
     * focused feature on a room's plan, or the paper's centre when no room is named.
     */
    fun placeTop(roomId: String?): Vector3 {
        roomViews[standing]?.let { return it.lookAt() }
        val room = roomId?.let { site.room(it) } ?: return Vector3(0f, 0f, 0f)
        val r = rect(room.box)
        return Vector3(r.x, wallH * COLUMN, r.z)
    }

    /**
     * The scan's progress in the steps the paper is redrawn at: twelve across the sweep, and a last one when it is
     * done. Drawing the paper is slow (a whole sheet of text), so it follows the line in steps, not per feature.
     */
    private fun revealStep(revealed: Float): Int = if (revealed >= 1f) PAPER_STEPS + 1 else (revealed * PAPER_STEPS).toInt()

    /** Whether the table has been let go: what loads after that is dropped. */
    var closed = false
        private set

    /**
     * Lets go of the table when the view that holds it closes: a drawing in flight, its entities, the last texture and
     * everything global. The panels still hung on it belong to the view, so they are taken off first.
     */
    fun close() {
        if (closed) return
        closed = true
        drawing.cancel()
        (tags.values + wingLabels.values + listOfNotNull(sign)).forEach { if (it.valid && it.getParent() === root) it.removeFromParent() }
        root.destroy()
        templates.values.forEach { it.destroy() }
        paperTexture?.close()
        paperTexture = null
        globals.forEach { it.close() }
        globals.clear()
    }

    /**
     * One room's plan on the table, mapped through the paper's [Paper.Window] for the room: the room's walls and each
     * bay's, low and lit; a fixture on every feature, cloned from the kit once it has loaded; and over each feature an
     * amber bead that shows while a finding waits on it.
     */
    private inner class RoomView(val roomId: String) {
        val group = Entity().apply { setName("room-$roomId"); components.set(TransformComponent()) }
        private val win = paper.window(roomId)!!
        private val plan = site.roomPlan(roomId)!!
        private val upm = (win.width / span).toFloat()
        /** A room-plan point on the table. */
        fun at(u: Double, v: Double, y: Float = 0f) = Vector3(((u - win.left) / upm).toFloat() - span / 2, y, ((v - win.top) / upm).toFloat() - depth / 2)
        /** The site's scan line never crosses a room's own sheet. */
        fun x(@Suppress("UNUSED_PARAMETER") u: Double): Float? = null
        private val tileBox = plan.tiles.associate { it.id to it.box }
        val orbs = mutableMapOf<String, Entity>()
        val orbAt = mutableMapOf<String, Vector3>()
        val fixtures = mutableListOf<Entity>()
        /** Each feature's footprint as a tap target, by entity. */
        val tileByUuid = mutableMapOf<Long, String>()

        init {
            val h = span * 0.022f
            val t = span * 0.0018f
            val edges = MeshKit()
            val glow = MeshKit()
            fun walls(b: RoomBox, inset: Float, wh: Float, th: Float) {
                val w = (b.w / upm).toFloat() - inset * 2
                val d = (b.h / upm).toFloat() - inset * 2
                val c = at(b.x + b.w / 2, b.y + b.h / 2)
                edges.at(c.x, c.z).ring(w, d, th, wh - th, wh).ring(w, d, th, 0f, th).posts(w, d, th, 0f, wh)
                glow.at(c.x, c.z).ring(w, d, th * 4f, wh - th, wh).ring(w, d, th * 5f, 0f, th)
            }
            walls(RoomBox(-24.0, -24.0, plan.width + 48, plan.height + 48), 0f, h, t)
            plan.bays.forEach { bay -> walls(bay.box, span * 0.006f, h * 0.6f, t * 0.7f) }
            group.addChild(ModelEntity(edges.mesh("plan-edges-$roomId"), material("edge", Palette.edge)))
            group.addChild(ModelEntity(glow.mesh("plan-glow-$roomId"), material("edge-glow", Palette.glass, glowBlend, glow(0.20f, 0.10f))))
            val orbMesh = keep(MeshResource.createSphere(span * 0.005f))
            val haloMesh = keep(MeshResource.createSphere(span * 0.011f))
            for (tile in site.tilesInRoom(roomId)) {
                val p = fixtureAt(tile)
                val at = Vector3(p.x, span * 0.036f, p.z)
                val orb = Entity().apply { components.set(TransformComponent().apply { setPosition(at) }) }
                orb.addChild(ModelEntity(orbMesh, material("pin-bead", Palette.pinBead)))
                orb.addChild(ModelEntity(haloMesh, material("pin-halo", Palette.pinHalo, glowBlend, glow(0.30f, 0.22f))))
                orb.enabled = false
                group.addChild(orb)
                orbs[tile.id] = orb
                orbAt[tile.id] = at
                // The footprint answers a tap: an invisible box over it, as high as the fixture on it.
                tileBox[tile.id]?.let { b ->
                    val c = at(b.x + b.w / 2, b.y + b.h / 2, h / 2)
                    val target = Entity().apply {
                        components.set(TransformComponent().apply { setPosition(c) })
                        components.set(InteractableComponent())
                        components.set(CollisionComponent(collisionShape = listOf(ShapeResource.createBox(Vector3((b.w / upm).toFloat(), h, (b.h / upm).toFloat()))), physicsMaterial = PhysicsMaterialResource()))
                        components.set(AccessibilityComponent("Feature: ${tile.name}", "focuses it").apply { isAccessibilityElement = true })
                    }
                    group.addChild(target)
                    tileByUuid[target.getUUID()] = tile.id
                    publishTile(target, tile.id)
                }
            }
            group.enabled = false
            root.addChild(group)
        }

        /** The fixtures, at plan scale: each feature's kit piece in the upper part of its footprint, under its bead. */
        fun furnish() {
            for (tile in site.tilesInRoom(roomId)) {
                val kind = site.feature(tile.id)?.fixture ?: continue
                val f = templates[kind]?.clone(Entity.CloneOptions(true, true)) ?: continue
                val box = tileBox[tile.id] ?: continue
                val s = minOf((box.w / upm).toFloat() * 0.45f, (box.h / upm).toFloat() * 0.42f * 2f)
                f.components[TransformComponent::class.java]?.apply {
                    setPosition(fixtureAt(tile).let { Vector3(it.x, 0.002f, it.z) })
                    setScaleVector(Vector3(s))
                }
                group.addChild(f)
                fixtures += f
            }
        }

        /**
         * Where a feature's fixture stands: centred across its footprint, in the upper third of it as the sheet reads
         * (the name is drawn below it).
         */
        private fun fixtureAt(tile: PlanTile): Vector3 =
            tileBox[tile.id]?.let { at(it.x + it.w / 2, it.y + it.h * 0.32) } ?: at(0.0, 0.0)

        /** The feature in focus on this plan: Glim looks at it, and the paper marks it. */
        fun focus(tileId: String?) {
            val next = tileId?.takeIf { it in orbAt }
            if (next == focused) return
            focused?.let { lit[it]?.enabled = false }
            next?.let { litCell(it).enabled = true }
            focused = next
        }

        /** The lit cells of focused features, built the first time each is focused. */
        private val lit = mutableMapOf<String, Entity>()

        /**
         * The focused feature's footprint as a lit glass cell: accent walls a little higher than the fixture's foot, a
         * bright rail along their top, their glow and a wash on the paper, so the feature Glim talks about stands out.
         */
        private fun litCell(tileId: String): Entity = lit.getOrPut(tileId) {
            val b = tileBox.getValue(tileId)
            val c = at(b.x + b.w / 2, b.y + b.h / 2)
            val w = (b.w / upm).toFloat()
            val d = (b.h / upm).toFloat()
            val ch = span * 0.012f
            val t = span * 0.0016f
            Entity().apply {
                components.set(TransformComponent().apply { setPosition(Vector3(c.x, 0f, c.z)) })
                addChild(ModelEntity(MeshKit().ring(w, d, t, ch - t, ch).posts(w, d, t, 0f, ch).mesh("lit-rail-$tileId"), material("column-edge", Palette.accent)))
                addChild(ModelEntity(MeshKit().ring(w, d, t * 4f, ch - t, ch).mesh("lit-glow-$tileId"), material("column-glow", Palette.accent, glowBlend, glow(0.24f, 0.14f))))
                addChild(ModelEntity(MeshKit().ring(w, d, t * 0.3f, 0f, ch).mesh("lit-glass-$tileId"), material("column-glass", Palette.accent, BlendingMode.TRANSPARENT, 0.12f)))
                addChild(ModelEntity(MeshKit().plane(-w / 2, -d / 2, w / 2, d / 2, 0.0012f).mesh("lit-wash-$tileId"), material("lit-wash", Palette.accent, glowBlend, glow(0.10f, 0.12f))))
                group.addChild(this)
            }
        }
        private var focused: String? = null

        /** Where Glim looks on this plan: the focused feature, else the room's middle. */
        fun lookAt(): Vector3 = focused?.let { orbAt[it] } ?: at(plan.width / 2, plan.height / 2)
    }

    private fun roomView(id: String): RoomView = roomViews.getOrPut(id) { RoomView(id) }

    /**
     * Hangs a paper tag on a feature's pin: [panel] is the tag's attachment entity, drawn by the composable that owns
     * the view. The tag stands upright to the viewer at the top of the pin's stem; a tag whose pin is down is hidden.
     */
    fun placeTag(featureId: String, panel: Entity) {
        if (tags[featureId] !== panel) { tags[featureId] = panel; root.addChild(panel) }
        val (at, up) = roomViews[standing]?.let { v -> v.orbAt[featureId]?.let { it to (v.orbs[featureId]?.enabled == true) } }
            ?: pins[featureId]?.let { Vector3(it.x, tagY, it.z) to (standing == null && featureId in openPins) }
            ?: (null to false)
        if (at == null) { panel.enabled = false; return }
        panel.components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(at.x, at.y + span * 0.022f, at.z))
            setEulerAngles(EulerAngles(-tilt, 0f, 0f))
            setScaleVector(Vector3(tagScale))
        }
        panel.enabled = up
    }

    private var kept: Set<String> = emptySet()
    /** The features whose pins stand, as [apply] last decided: an entity under a hidden group reads as disabled. */
    private var openPins: Set<String> = emptySet()

    /** Hides every tag but those of [ids]; the pins that carry one stand their stem up to it. */
    fun keepTags(ids: Set<String>) {
        kept = ids
        tags.forEach { (id, e) -> if (id !in ids) e.enabled = false }
        pins.forEach { (id, p) -> p.stem.enabled = id in ids }
    }

    /**
     * Stands a wing's name over the far edge of its wing, upright to the viewer: [panel] is the label's attachment
     * entity. Shown over the whole site, not over a room's plan.
     */
    fun placeWingLabel(wingId: String, panel: Entity) {
        val wing = site.wing(wingId) ?: return
        if (wingLabels[wingId] !== panel) { wingLabels[wingId] = panel; root.addChild(panel) }
        panel.components[TransformComponent::class.java]?.apply {
            // Its left edge over the wing's left wall, as a drawing letters a wing: the label runs right from there.
            setPosition(Vector3(mx(wing.box.x) + LABEL_WIDTH_M * labelScale / 2, wallH * 2.3f, mz(wing.box.y) - span * 0.012f))
            setEulerAngles(EulerAngles(-tilt, 0f, 0f))
            setScaleVector(Vector3(labelScale))
        }
        panel.enabled = standing == null
    }

    private var sign: Entity? = null
    /** Hangs [panel], an attachment entity, over the table at [at]. */
    fun placeSign(panel: Entity, at: Vector3) {
        if (sign !== panel) { sign = panel; root.addChild(panel) }
        panel.components[TransformComponent::class.java]?.setPosition(at)
    }

    /** The tilt the table's owner gives it, so tags can stand upright against it. */
    var tilt = 0f

    /** The tags' and the wing labels' size: attachment panels are sized in dp; the owner sets what reads well. */
    var tagScale = 1f
    var labelScale = 1f

    /**
     * One shared material per look. Global, because swapping a ModelComponent closes the material the old component
     * held, and the cache would otherwise hand that closed material to the next entity.
     */
    private fun material(key: String, c: Color, blend: BlendingMode = BlendingMode.OPAQUE, opacity: Float = 1f): Material =
        materials.getOrPut(key) {
            keep(UnlitMaterial.create(blend).apply {
                setBaseColor(c.toColor4())
                if (blend != BlendingMode.OPAQUE) setOpacity(opacity)
                setCullingMode(MaterialCullingMode.NONE)
                setApplyToneMapping(false)
                if (blend == BlendingMode.ADD || blend == BlendingMode.TRANSPARENT) setDepthWrite(false)
            })
        }

    /** A glow lying over the paper: added light, or a tint where added light would vanish. [glow] picks its opacity. */
    private val glowBlend get() = if (Palette.glowAdds) BlendingMode.ADD else BlendingMode.TRANSPARENT
    private fun glow(added: Float, tint: Float) = if (Palette.glowAdds) added else tint

    /** Makes [r] global, so swapping a component never closes it while it is shared, and notes it for [close]. */
    private fun <R : Resource> keep(r: R): R = r.also { it.toGlobal(); globals += it }
    private fun MeshKit.mesh(name: String): MeshResource = keep(build(name, global = false))

    companion object {
        /** How long a room stands lifted as its column before the table opens its plan. */
        private const val LIFT_HOLD_MS = 700L
        /** How many times the paper is redrawn across one scan. */
        private const val PAPER_STEPS = 12
        /** The bays' partitions and the features' cells, as shares of the rooms' walls. */
        private const val PARTITION = 0.8f
        private const val CELL = 0.28f
        /** A focused room's column, as a multiple of the walls. */
        private const val COLUMN = 2.4f
        /** Where a tagged pin's tag hangs, as a multiple of the walls. */
        private const val TAG_RISE = 2.9f
        /** The lit edges' width, as a share of the span. */
        private const val EDGE_SHARE = 0.0013f
        /** How far in from its box each outline is drawn, in plan units: rooms, bays and cells never share a wall. */
        private const val ROOM_INSET = 4.0
        private const val BAY_INSET = 6.0
        private const val CELL_INSET = 7.0
        /** A wing label's width at scale 1, in metres: [WingLabel]'s 360 dp. */
        private const val LABEL_WIDTH_M = 360 * 0.00089f
        /** A bay's glyph fills at most this share of its bay. */
        private const val GLYPH_FILL = 0.72f
        /** The frame model's sheet depth for a width of 1.0 (tools/art/light_table.py). */
        private const val FRAME_DEPTH = 0.5103f
        /** The scan curtain's opacity at its foot where it is a tint. */
        private const val CURTAIN_TINT = 0.6f
        private const val BAD = "bad"
        private const val WATCH = "watch"
        private const val GHOST = "ghost"
    }
}
