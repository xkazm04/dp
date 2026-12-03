package io.github.xkazm04.dp.ui.table

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.ParticleComponent
import com.pico.spatial.core.ecs.particle.ParticleBlendingMode
import com.pico.spatial.core.ecs.particle.ParticleColorVaryingProperty
import com.pico.spatial.core.ecs.particle.ParticleEmissionLocation
import com.pico.spatial.core.ecs.particle.ParticleEmitterShape
import com.pico.spatial.core.ecs.particle.ParticleEmitterShapeType
import com.pico.spatial.core.ecs.particle.ParticleSpace
import com.pico.spatial.core.ecs.particle.ParticleVaryingPropertyType
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.System
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Vector3
import io.github.xkazm04.dp.contract.bake.Change
import io.github.xkazm04.dp.contract.bake.Snapshot
import io.github.xkazm04.dp.model.Look
import io.github.xkazm04.dp.model.ghostCap
import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.model.Verdict
import io.github.xkazm04.dp.state.Focus
import io.github.xkazm04.dp.state.ScanPlayback
import io.github.xkazm04.dp.ui.common.Palette
import io.github.xkazm04.dp.ui.common.Palette.toColor4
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
 * white rim; on it, each room stands as a paper-thin volume with glowing edges, rising with its trouble under the lens.
 * [span] is the paper's width in metres, so the same scene serves the volume window and the stand-up stage; [rise] is
 * how tall the tallest room stands, as a share of the span.
 *
 * There is no bloom on the headset, so every bright edge carries a wider, faint additive twin: the glow is drawn, not
 * post-processed.
 */
class TableScene(context: Context, private val site: Site, private val span: Float, rise: Float = 0.20f, private val zooms: Boolean = false) {
    val root = Entity().apply { setName("table") }
    /** Everything of the whole-site view: rooms, pins and fixtures. Hidden while the table shows one room's plan. */
    private val siteGroup = Entity().apply { setName("site"); components.set(TransformComponent()) }
    /** One room's plan per room the table has zoomed to, built the first time. */
    private val roomViews = mutableMapOf<String, RoomView>()
    /** The room the table shows, or null for the whole site. */
    private var shownRoom: String? = null
    /** The fixture kit, once [furnish] has loaded it; room plans clone from it. */
    private var templates: Map<io.github.xkazm04.dp.contract.bake.FeatureFixture, Entity> = emptyMap()
    private val paper = Paper(context, site)
    private val layout = paper.layout
    private val unitPerMetre = (layout.width / span).toFloat()
    /** The paper's depth in metres. */
    val depth = (layout.height / unitPerMetre).toFloat()
    private val rooms = mutableMapOf<String, RoomEntity>()
    private val byUuid = mutableMapOf<Long, String>()
    private val materials = mutableMapOf<String, Material>()
    private val scanLine: Entity
    private val pins = mutableMapOf<String, Pin>()
    private val tags = mutableMapOf<String, Entity>()
    private val pinTop get() = maxRise + span * 0.05f
    /** The tallest room, as a share of the span: [rise]. Lower where the table is read up close. */
    private val maxRise = span * rise
    private val paperMesh: MeshResource
    private val paperEntity: ModelEntity
    private var paperTexture: TextureResource? = null
    private var paperState: Paper.State? = null
    private var paperRevealed = 1f
    /** Where the paper is drawn: started on the main thread, the drawing itself on a background thread. */
    private val drawing = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val paperLock = Mutex()

    private class RoomEntity(val id: String, val w: Float, val d: Float, val e: Float, val faces: Entity, val ring: Entity, val faceMesh: MeshResource, val edgeMesh: MeshResource, val ringMesh: MeshResource, var focused: Boolean? = null) {
        /** The ghost cap, built the first time a preview lowers the room: most rooms never need one. */
        var ghost: Entity? = null
        lateinit var edges: Entity
        lateinit var ringLines: Entity
    }

    /** Plan units to table metres, the table's centre at the origin. */
    private fun mx(u: Double) = ((u - layout.left) / unitPerMetre).toFloat() - span / 2
    private fun mz(v: Double) = ((v - layout.top) / unitPerMetre).toFloat() - depth / 2

    init {
        root.components.set(TransformComponent())
        root.addChild(siteGroup)

        // The body under the paper: a dark slab a little larger than the sheet.
        val rim = span * 0.022f
        root.addChild(ModelEntity(MeshKit().box(Vector3(-span / 2 - rim, -0.03f, -depth / 2 - rim), Vector3(span / 2 + rim, -0.002f, depth / 2 + rim)).build("table-body"), material("body", BODY)))

        // The paper, backlit: an unlit texture, no tone mapping, so the drawing keeps its colours. Until the first
        // drawing it is plain paper blue; apply() gives it a new material for each drawing.
        paperMesh = MeshKit().plane(-span / 2, -depth / 2, span / 2, depth / 2, 0f).build("table-paper")
        paperEntity = ModelEntity(paperMesh, material("paper-blank", PAPER_BLANK))
        root.addChild(paperEntity)

        // The lit rim: a bright white bar around the sheet, and its glow.
        val t = span * 0.006f
        root.addChild(ModelEntity(MeshKit().ring(span + t * 2, depth + t * 2, t, -0.001f, t * 0.8f).build("table-rim"), material("rim", RIM)))
        root.addChild(ModelEntity(MeshKit().ring(span + t * 2, depth + t * 2, t * 5, 0f, t * 0.3f).build("table-rim-glow"), material("rim-glow", GLOW, BlendingMode.ADD, 0.30f)))
        // The edge light's bloom: a wider, fainter band round the sheet, as the light box spills past the frame.
        root.addChild(ModelEntity(MeshKit().ring(span + t * 14, depth + t * 14, t * 12, t * 0.2f, t * 0.4f).build("table-rim-bloom"), material("rim-bloom", RIM, BlendingMode.ADD, 0.07f)))

        for (room in site.rooms) {
            val w = (room.box.w / unitPerMetre).toFloat() * 0.97f
            val d = (room.box.h / unitPerMetre).toFloat() * 0.97f
            val cx = mx(room.box.x + room.box.w / 2)
            val cz = mz(room.box.y + room.box.h / 2)
            val e = span * 0.0028f
            // The faces: a unit-high box the rise system scales on Y, so heights animate without new meshes. The edges
            // and their glow are its children and scale with it; the roof ring rides on top at full thickness.
            val faceMesh = MeshKit().box(Vector3(-w / 2, -0.5f, -d / 2), Vector3(w / 2, 0.5f, d / 2)).build("room-${room.id}")
            val faces = ModelEntity(faceMesh, faceMaterial(false))
            faces.setName(room.id)
            faces.components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(cx, MIN_RISE / 2, cz))
                setScaleVector(Vector3(1f, MIN_RISE, 1f))
            }
            faces.components.set(InteractableComponent())
            faces.components.set(HoverEffectComponent())
            faces.components.set(CollisionComponent(collisionShape = listOf(ShapeResource.createBox(Vector3(w, 1f, d))), physicsMaterial = PhysicsMaterialResource()))
            val edgeMesh = MeshKit().posts(w, d, e, -0.5f, 0.5f).build("room-edges-${room.id}")
            val edges = ModelEntity(edgeMesh, edgeMaterial(false))
            faces.addChild(edges)
            faces.addChild(ModelEntity(MeshKit().posts(w, d, e * 4f, -0.5f, 0.5f).build("room-edge-glow-${room.id}"), material("edge-glow", GLOW, BlendingMode.ADD, 0.22f)))

            val ringMesh = MeshKit().ring(w, d, e, -e / 2, e / 2).build("room-ring-${room.id}")
            val ring = Entity().apply { components.set(TransformComponent()) }
            val ringLines = ModelEntity(ringMesh, edgeMaterial(false))
            ring.addChild(ringLines)
            ring.addChild(ModelEntity(MeshKit().ring(w, d, e * 5f, -e / 2, e / 2).build("room-ring-glow-${room.id}"), material("ring-glow", GLOW, BlendingMode.ADD, 0.20f)))
            ring.addChild(ModelEntity(MeshKit().plane(-w / 2, -d / 2, w / 2, d / 2, 0f).build("room-roof-${room.id}"), material("roof", GLOW, BlendingMode.ADD, 0.06f)))
            ring.components[TransformComponent::class.java]?.setPosition(Vector3(cx, MIN_RISE, cz))

            faces.components.set(RiseComponent(cx, cz, target = MIN_RISE, current = MIN_RISE, pin = null, pinGap = 0f, cap = ring))
            siteGroup.addChild(faces)
            siteGroup.addChild(ring)
            rooms[room.id] = RoomEntity(room.id, w, d, e, faces, ring, faceMesh, edgeMesh, ringMesh).also { it.edges = edges; it.ringLines = ringLines }
            byUuid[faces.getUUID()] = room.id
        }

        // The scan band: a curtain of light sweeping across (a bright additive core, a soft wide glow trailing it), and its
        // light on the paper. Additive throughout, so it never reads as a solid wall.
        scanLine = Entity().apply { components.set(TransformComponent()) }
        val bandH = maxRise + span * 0.06f
        scanLine.addChild(ModelEntity(MeshKit().wall(-depth / 2, depth / 2, 0f, bandH, 0f).build("scan-curtain"), curtainMaterial()))
        scanLine.addChild(ModelEntity(MeshKit().box(Vector3(-span * 0.0012f, 0f, -depth / 2), Vector3(span * 0.0012f, span * 0.004f, depth / 2)).build("scan-foot"), material("scan-foot", SCAN_CORE)))
        scanLine.addChild(ModelEntity(MeshKit().plane(-span * 0.06f, -depth / 2, span * 0.004f, depth / 2, 0.0015f).build("scan-floor"), material("scan-floor", Palette.scan, BlendingMode.ADD, 0.30f)))
        scanLine.addChild(scanMotes(bandH))
        scanLine.enabled = false
        root.addChild(scanLine)

        // A survey pin for every feature that has a finding under any lens: a thin stem from the paper to above the
        // tallest room, an amber head and its glow. Which pins stand is decided in apply(). Features no finding names
        // never carry a pin, so they get none: each pin is four entities, and a pin for all of them was slow to build.
        val stemMesh = MeshKit().box(Vector3(-span * 0.0008f, 0f, -span * 0.0008f), Vector3(span * 0.0008f, pinTop, span * 0.0008f)).build("pin-stem")
        val headMesh = MeshResource.createSphere(span * 0.0065f).apply { toGlobal() }
        val haloMesh = MeshResource.createSphere(span * 0.016f).apply { toGlobal() }
        val found = site.ledger.map { it.feature }.toSet()
        for (t in site.plan.tiles.filter { it.id in found }) {
            val px = mx(t.box.x + t.box.w * 0.82)
            val pz = mz(t.box.y + t.box.h * 0.3)
            val pin = Entity().apply { components.set(TransformComponent().apply { setPosition(Vector3(px, 0f, pz)) }) }
            pin.addChild(ModelEntity(stemMesh, material("pin-stem", PIN_STEM)))
            pin.addChild(ModelEntity(headMesh, material("pin-head", Palette.amber)).apply { components[TransformComponent::class.java]?.setPosition(Vector3(0f, pinTop, 0f)) })
            pin.addChild(ModelEntity(haloMesh, material("pin-halo", Palette.amber, BlendingMode.ADD, 0.22f)).apply { components[TransformComponent::class.java]?.setPosition(Vector3(0f, pinTop, 0f)) })
            pin.enabled = false
            siteGroup.addChild(pin)
            pins[t.id] = Pin(pin, px, pz)
        }
    }

    /**
     * Motes riding the scan band: fine cyan sparks born along the band's whole depth that drift up and fade, left behind
     * in world space as the band moves on, so the sweep reads as light passing over the paper.
     */
    private fun scanMotes(bandH: Float): Entity = Entity().apply {
        components.set(TransformComponent().apply { setPosition(Vector3(0f, bandH * 0.15f, 0f)) })
        components.set(ParticleComponent().apply {
            emitterShape = ParticleEmitterShape(ParticleEmitterShapeType.BOX, Vector3(span * 0.006f, bandH * 0.3f, depth), ParticleEmissionLocation.VOLUME, 0f, 0f)
            blendingMode = ParticleBlendingMode.ADDITIVE
            maxParticleCount = 400
            birthRate = 140f
            lifetime = 1.4f
            startSize = span * 0.005f
            startSpeed = span * 0.02f
            emitSpreadingAngle = 35f
            startColor = ParticleColorVaryingProperty(ParticleVaryingPropertyType.RANDOM, Palette.scan.toColor4(), SCAN_CORE.toColor4())
            mainSimulation.simulationSpace = ParticleSpace.WORLD
            mainSimulation.acceleration = Vector3(0f, span * 0.01f, 0f)
            isLoop = true
            isEmitting = true
        })
    }

    /**
     * The scan curtain's light: additive, so black is nothing. Brightest where it meets the paper and fading to nothing
     * above the rooms, and softer toward the table's near and far edges. The texture is set before the material is
     * used, which is the only way a texture reaches the renderer.
     */
    private fun curtainMaterial(): Material {
        val w = 32; val h = 128
        val px = IntArray(w * h)
        val c = Palette.scan
        for (y in 0 until h) for (x in 0 until w) {
            // The image's bottom is the curtain's foot (the engine reads V from the bottom). Two black rows at each end
            // keep the sampler's wrap from drawing a line along the top; the bright foot bar covers the bottom.
            val low = ((y - 2) / (h - 5f)).coerceIn(0f, 1f)
            val glow = if (y < 2 || y > h - 3) 0f else low * low
            val ends = 1f - kotlin.math.abs(x / (w - 1f) * 2f - 1f).let { it * it * it * it }
            val k = (glow * ends).coerceIn(0f, 1f)
            fun ch(v: Float) = (v * 255 * k + 40 * k * k).toInt().coerceAtMost(255)
            px[y * w + x] = android.graphics.Color.argb(255, ch(c.red), ch(c.green), ch(c.blue))
        }
        val tex = TextureResource.create(android.graphics.Bitmap.createBitmap(px, w, h, android.graphics.Bitmap.Config.ARGB_8888)).apply { toGlobal() }
        return UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color.White.toColor4())
            setBaseColorTexture(tex)
            setCullingMode(MaterialCullingMode.NONE)
            setApplyToneMapping(false)
            setDepthWrite(false)
            toGlobal()
        }
    }

    /** A survey pin and where it stands on the table. */
    private class Pin(val entity: Entity, val x: Float, val z: Float)


    /**
     * Dresses the table in its physical parts: the aluminium frame and the light box under the glass, a model made for
     * a sheet 1.0 wide ([FRAME_DEPTH] deep), scaled to this table's span and depth.
     */
    suspend fun dress() {
        val frame = Entity.loadSuspend("asset://art/light_table_frame.glb")
        frame.components[TransformComponent::class.java]?.setScaleVector(Vector3(span, span, span * (depth / span) / FRAME_DEPTH))
        root.addChild(frame)
    }

    /**
     * Furnishes the plan: every feature stands on its footprint as a small white fixture from the kit
     * (tools/art/fixtures.py), the kind the bake chose for it. Each kind loads once; the rest are clones sharing its
     * meshes and materials. The fixtures stand on the paper inside the rooms' glass.
     */
    suspend fun furnish() {
        val kinds = site.plan.tiles.mapNotNull { site.feature(it.id)?.fixture }.toSet()
        val templates = kinds.associateWith { k -> Entity.loadSuspend("asset://art/fixture_${k.name.lowercase()}.glb") }
        this.templates = templates
        for (t in site.plan.tiles) {
            val kind = site.feature(t.id)?.fixture ?: continue
            val fixture = templates[kind]!!.clone(Entity.CloneOptions(true, true)) ?: continue
            // The kit is made for a 1.0 by 0.5 footprint; a feature's is its tile, less a margin.
            val w = (t.box.w / unitPerMetre).toFloat() * 0.72f
            val d = (t.box.h / unitPerMetre).toFloat() * 0.72f
            val s = minOf(w, d * 2f)
            fixture.components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(mx(t.box.x + t.box.w / 2), 0.0015f, mz(t.box.y + t.box.h / 2)))
                setScaleVector(Vector3(s, s, s))
            }
            siteGroup.addChild(fixture)
        }
    }


    /** The room a tapped entity stands for, if any. */
    fun roomOf(entity: Entity?): String? = entity?.let { byUuid[it.getUUID()] }

    /**
     * Applies the shared state, read as the sheet reads it ([Look]): the paper as drawn for the lens, place, decisions,
     * time, scan, compare ([since]) and preview; heights under the lens (as of [shown] when a past snapshot is on); the
     * focused room's light; a ghost cap where a [preview]ed approval would lower a room; pins behind the scan line.
     */
    fun apply(lens: String, focus: Focus?, decided: Map<String, Verdict>, scan: ScanPlayback, shown: Snapshot? = null, since: Change? = null, preview: String? = null) {
        // The paper follows the scan in steps, not once per frame.
        val revealed = scan.revealed(lens)
        if (revealStep(revealed) != revealStep(paperRevealed)) paperRevealed = revealed
        val look = Look(site, lens, shown, revealed, since, decided, preview)
        // A table that zooms shows the focused room's plan; otherwise, and with no room in focus, the whole site.
        val zoom = if (zooms) focus?.roomId?.takeIf { site.roomPlan(it) != null } else null
        if (zoom != shownRoom) {
            shownRoom = zoom
            siteGroup.enabled = zoom == null
            roomViews.forEach { (id, v) -> v.group.enabled = id == zoom }
            zoom?.let { roomView(it).group.enabled = true }
        }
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
                    if (paperState != state) null else withContext(Dispatchers.Default) { TextureResource.create(bitmap) }
                } ?: return@launch
                // A texture set on a material already in use does not reach the renderer, so each drawing gets its own
                // material, set before the material is attached. Swapping the component closes the old material.
                val drawn = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
                    setBaseColor(Color.White.toColor4())
                    setBaseColorTexture(next)
                    setApplyToneMapping(false)
                }
                paperEntity.components.set(ModelComponent(paperMesh, drawn))
                paperTexture?.close()
                paperTexture = next
            }
        }
        for (room in site.rooms) {
            val e = rooms[room.id] ?: continue
            // The room stands at today's trouble; a preview shows its after-height as a ghost cap, not by moving it.
            val height = e.faces.components[RiseComponent::class.java] ?: continue
            height.target = rise(look.troubleBefore(room.id) ?: look.trouble(room.id))
            // The focused room floats a little off the paper, as if lifted to look at; its height still says trouble.
            height.liftTarget = if (focus?.roomId == room.id) span * LIFT else 0f
            val after = look.ghostCap(room.id)
            if (after != null) ghostOf(e).apply {
                enabled = true
                components[TransformComponent::class.java]?.setPosition(Vector3(height.x, height.liftTarget + rise(after), height.z))
            } else e.ghost?.enabled = false
            // Height carries the trouble; light marks the focused room.
            val focused = focus?.roomId == room.id
            if (e.focused != focused) {
                e.focused = focused
                e.faces.components.set(ModelComponent(e.faceMesh, faceMaterial(focused)))
                e.edges.components.set(ModelComponent(e.edgeMesh, edgeMaterial(focused)))
                e.ringLines.components.set(ModelComponent(e.ringMesh, edgeMaterial(focused)))
            }
        }
        // Pins stand on the features with open findings under the lens: today only, and behind a running scan line.
        val open = if (shown != null) emptySet() else site.rooms.flatMap { site.findingsIn(it.id, lens, decided) }.map { it.feature }
            .filter { !scan.running || site.swept(it, scan.progress) }.toSet()
        pins.forEach { (id, p) -> p.entity.enabled = id in open }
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

    /**
     * The top of a room's volume, in the table's own space, or the paper's centre when [roomId] is null: where Glim
     * looks when it talks about the room.
     */
    fun placeTop(roomId: String?): Vector3 {
        roomViews[shownRoom]?.let { return it.lookAt() }
        val h = roomId?.let { rooms[it]?.faces?.components?.get(RiseComponent::class.java) } ?: return Vector3(0f, 0f, 0f)
        return Vector3(h.x, h.lift + h.current, h.z)
    }

    /**
     * Open paper for something to stand on, in the table's own space: under the wing that leaves the most of the site's
     * depth free below it, in the middle of that gap.
     */
    fun openGround(): Vector3 {
        val wing = site.wings.maxBy { site.depth - (it.box.y + it.box.h) }
        val bottom = wing.box.y + wing.box.h
        return Vector3(mx(wing.box.x + wing.box.w / 2), 0f, mz(bottom + (site.depth - bottom) * 0.55))
    }

    /**
     * The scan's progress in the steps the paper is redrawn at: twelve across the sweep, and a last one when it is
     * done. Drawing the paper is slow (a whole sheet of text), so it follows the line in steps, not per feature.
     */
    private fun revealStep(revealed: Float): Int = if (revealed >= 1f) PAPER_STEPS + 1 else (revealed * PAPER_STEPS).toInt()

    /** Lets go of the paper when the view that holds the table closes: a drawing in flight, and the last texture. */
    fun close() {
        drawing.cancel()
        paperTexture?.close()
        paperTexture = null
    }

    /**
     * A room's ghost cap: where the room would stand if the previewed approval were made, an amber ring and a faint amber
     * lid inside the glass. Built on first use.
     */
    private fun ghostOf(r: RoomEntity): Entity = r.ghost ?: Entity().apply {
        components.set(TransformComponent())
        addChild(ModelEntity(MeshKit().ring(r.w * 0.98f, r.d * 0.98f, r.e * 1.4f, -r.e / 2, r.e / 2).build("room-ghost-${r.id}"), material("ghost", Palette.amber)))
        addChild(ModelEntity(MeshKit().ring(r.w * 0.98f, r.d * 0.98f, r.e * 6f, -r.e / 2, r.e / 2).build("room-ghost-glow-${r.id}"), material("ghost-glow", Palette.amber, BlendingMode.ADD, 0.22f)))
        addChild(ModelEntity(MeshKit().plane(-r.w / 2, -r.d / 2, r.w / 2, r.d / 2, 0f).build("room-ghost-lid-${r.id}"), material("ghost-lid", Palette.amber, BlendingMode.ADD, 0.10f)))
        siteGroup.addChild(this)
        r.ghost = this
    }

    /**
     * One room's plan on the table, mapped through the paper's [Paper.Window] for the room: the room's walls and each
     * bay's, low and lit; a fixture on every feature, cloned from the kit once it has loaded; and over each feature an
     * amber orb that shows while a finding waits on it.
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

        init {
            val wallH = span * 0.03f
            val t = span * 0.004f
            fun walls(b: io.github.xkazm04.dp.contract.bake.RoomBox, inset: Float, h: Float, th: Float, key: String) {
                val w = (b.w / upm).toFloat() - inset * 2
                val d = (b.h / upm).toFloat() - inset * 2
                val e = Entity().apply { components.set(TransformComponent().apply { setPosition(at(b.x + b.w / 2, b.y + b.h / 2)) }) }
                e.addChild(ModelEntity(MeshKit().ring(w, d, th, 0f, h).build("plan-wall-$key"), material("edge", EDGE)))
                e.addChild(ModelEntity(MeshKit().ring(w, d, th * 3f, 0f, h * 0.6f).build("plan-wall-glow-$key"), material("edge-glow", GLOW, BlendingMode.ADD, 0.22f)))
                group.addChild(e)
            }
            walls(io.github.xkazm04.dp.contract.bake.RoomBox(-24.0, -24.0, plan.width + 48, plan.height + 48), 0f, wallH, t, roomId)
            plan.bays.forEach { bay -> walls(bay.box, span * 0.006f, wallH * 0.55f, t * 0.7f, bay.id) }
            val orbMesh = MeshResource.createSphere(span * 0.0055f).apply { toGlobal() }
            val haloMesh = MeshResource.createSphere(span * 0.012f).apply { toGlobal() }
            for (tile in site.tilesInRoom(roomId)) {
                val p = fixtureAt(tile)
                val at = Vector3(p.x, span * 0.04f, p.z)
                val orb = Entity().apply { components.set(TransformComponent().apply { setPosition(at) }) }
                orb.addChild(ModelEntity(orbMesh, material("orb", ORB)))
                orb.addChild(ModelEntity(haloMesh, material("pin-halo", Palette.amber, BlendingMode.ADD, 0.22f)))
                orb.enabled = false
                group.addChild(orb)
                orbs[tile.id] = orb
                orbAt[tile.id] = at
            }
            group.enabled = false
            root.addChild(group)
        }

        /** The fixtures, at plan scale: each feature's kit piece in the upper part of its footprint, under its orb. */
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
        private fun fixtureAt(tile: io.github.xkazm04.dp.contract.plan.PlanTile): Vector3 =
            tileBox[tile.id]?.let { at(it.x + it.w / 2, it.y + it.h * 0.32) } ?: at(0.0, 0.0)

        /** The feature in focus on this plan: Glim looks at it, and the paper marks it. */
        fun focus(tileId: String?) {
            focused = tileId?.takeIf { it in orbAt }
        }
        private var focused: String? = null

        /** Where Glim looks on this plan: the focused feature, else the room's middle. */
        fun lookAt(): Vector3 = focused?.let { orbAt[it] } ?: at(plan.width / 2, plan.height / 2)
    }

    private fun roomView(id: String): RoomView = roomViews.getOrPut(id) { RoomView(id) }

    /** A room's height for a trouble count. */
    private fun rise(count: Int) = MIN_RISE + maxRise * count / site.maxTrouble

    /**
     * Hangs a paper tag on a feature's pin: [panel] is the tag's attachment entity, drawn by the composable that owns
     * the view. The tag stands upright to the viewer above the pin's head; a tag whose pin is down is hidden.
     */
    fun placeTag(featureId: String, panel: Entity) {
        roomViews[shownRoom]?.let { v ->
            val at = v.orbAt[featureId]
            if (tags[featureId] !== panel) { tags[featureId] = panel; root.addChild(panel) }
            if (at == null) { panel.enabled = false; return }
            panel.components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(at.x, at.y + span * 0.03f, at.z))
                setEulerAngles(EulerAngles(-tilt, 0f, 0f))
                setScaleVector(Vector3(tagScale))
            }
            panel.enabled = v.orbs[featureId]?.enabled == true
            return
        }
        val p = pins[featureId] ?: return
        if (tags[featureId] !== panel) {
            tags[featureId] = panel
            root.addChild(panel)
        }
        panel.components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(p.x, pinTop + span * 0.035f, p.z))
            setEulerAngles(EulerAngles(-tilt, 0f, 0f))
            setScaleVector(Vector3(tagScale))
        }
        panel.enabled = p.entity.enabled
    }

    /**
     * Hides every tag but those of [ids]. A tagged pin stands at full height; the rest stand smaller and lower, so the
     * few findings that wait on you read first among the many.
     */
    fun keepTags(ids: Set<String>) {
        tags.forEach { (id, e) -> if (id !in ids) e.enabled = false }
        pins.forEach { (id, p) -> p.entity.components[TransformComponent::class.java]?.setScaleVector(Vector3(if (id in ids) 1f else BARE_PIN)) }
    }

    /** The tilt the table's owner gives it, so tags can stand upright against it. */
    var tilt = 0f

    /** The tags' size: attachment panels are sized in dp, and the table is small; the owner sets what reads well. */
    var tagScale = 1f


    /**
     * One shared material per look. Global, because swapping a ModelComponent closes the material the old component
     * held, and the cache would otherwise hand that closed material to the next entity.
     */
    private fun material(key: String, c: Color, blend: BlendingMode = BlendingMode.OPAQUE, opacity: Float = 1f): Material =
        materials.getOrPut(key) {
            UnlitMaterial.create(blend).apply {
                setBaseColor(c.toColor4())
                if (blend != BlendingMode.OPAQUE) setOpacity(opacity)
                setCullingMode(MaterialCullingMode.NONE)
                setApplyToneMapping(false)
                if (blend == BlendingMode.ADD || blend == BlendingMode.TRANSPARENT) setDepthWrite(false)
                toGlobal()
            }
        }

    /** A room's glass: barely there, so the paper reads through it; stronger and accent-tinted when focused. */
    private fun faceMaterial(focused: Boolean): Material =
        if (focused) material("face-focus", Palette.accent, BlendingMode.TRANSPARENT, 0.18f) else material("face", GLOW, BlendingMode.TRANSPARENT, 0.08f)

    /** A room's edges: cyan-white light, accent when focused. */
    private fun edgeMaterial(focused: Boolean): Material =
        if (focused) material("edge-focus", Palette.accent) else material("edge", EDGE)

    companion object {
        const val MIN_RISE = 0.008f
        /** How many times the paper is redrawn across one scan. */
        private const val PAPER_STEPS = 12
        /** How far the focused room floats off the paper, as a share of the span. */
        private const val LIFT = 0.025f
        /** The frame model's sheet depth for a width of 1.0 (tools/art/light_table.py). */
        private const val FRAME_DEPTH = 0.5103f
        private val BODY = Color(0xFF050B18)
        private val RIM = Color(0xFFF4FAFF)
        private val EDGE = Color(0xFFBFE8FF)
        private val GLOW = Color(0xFF6FD3FF)
        private val SCAN_CORE = Color(0xFFE6FFF6)
        private val PIN_STEM = Color(0xFFFFD9A0)
        /** A pin without a tag, as a share of a tagged one. */
        private const val BARE_PIN = 0.55f
        private val PAPER_BLANK = Color(0xFF0B2A55)
        private val ORB = Color(0xFFFFE3A6)
    }
}

/**
 * A room's height, eased toward its target each frame by [RiseSystem], and how far it floats off the paper ([lift]),
 * eased the same way; its pin and cap ride on top.
 */
class RiseComponent(
    val x: Float,
    val z: Float,
    var target: Float,
    var current: Float,
    val pin: Entity?,
    val pinGap: Float,
    val cap: Entity? = null,
    var liftTarget: Float = 0f,
    var lift: Float = 0f,
) : Component() {
    override fun clone(): RiseComponent = RiseComponent(x, z, target, current, pin, pinGap, cap, liftTarget, lift)
}

class RiseSystem : System() {
    override fun update(context: SceneUpdateContext) {
        context.scene.queryEntity(EntityQueryCondition.hasComponent(RiseComponent::class.java)).forEach { e ->
            val rise = e.components[RiseComponent::class.java] ?: return@forEach
            if (kotlin.math.abs(rise.target - rise.current) < 0.0002f && kotlin.math.abs(rise.liftTarget - rise.lift) < 0.0002f) return@forEach
            rise.current += (rise.target - rise.current) * 0.12f
            rise.lift += (rise.liftTarget - rise.lift) * 0.12f
            e.components[TransformComponent::class.java]?.apply {
                setScaleVector(Vector3(1f, rise.current, 1f))
                setPosition(Vector3(rise.x, rise.lift + rise.current / 2, rise.z))
            }
            rise.pin?.components?.get(TransformComponent::class.java)?.setPosition(Vector3(rise.x, rise.lift + rise.current + rise.pinGap, rise.z))
            rise.cap?.components?.get(TransformComponent::class.java)?.setPosition(Vector3(rise.x, rise.lift + rise.current, rise.z))
        }
    }
}
