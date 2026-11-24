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
import io.github.xkazm04.dp.contract.bake.Snapshot
import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.model.Verdict
import io.github.xkazm04.dp.state.Focus
import io.github.xkazm04.dp.state.ScanPlayback
import io.github.xkazm04.dp.ui.common.Palette
import io.github.xkazm04.dp.ui.common.Palette.toColor4

/**
 * The light table as entities. A backlit sheet of blueprint paper (the site drawn as a texture by [Paper]) inside a lit
 * white rim; on it, each room stands as a paper-thin volume with glowing edges, rising with its trouble under the lens.
 * [span] is the paper's width in metres, so the same scene serves the volume window and the stand-up stage.
 *
 * There is no bloom on the headset, so every bright edge carries a wider, faint additive twin: the glow is drawn, not
 * post-processed.
 */
class TableScene(context: Context, private val site: Site, private val span: Float) {
    val root = Entity().apply { setName("table") }
    private val paper = Paper(context, site)
    private val layout = paper.layout
    private val unitPerMetre = (layout.width / span).toFloat()
    /** The paper's depth in metres. */
    val depth = (layout.height / unitPerMetre).toFloat()
    private val rooms = mutableMapOf<String, RoomEntity>()
    private val byUuid = mutableMapOf<Long, String>()
    private val materials = mutableMapOf<String, Material>()
    private val scanLine: Entity
    private val maxRise = span * 0.20f
    private val paperMaterial: UnlitMaterial
    private var paperTexture: TextureResource? = null
    private var paperState: Paper.State? = null

    private class RoomEntity(val faces: Entity, val ring: Entity, val faceMesh: MeshResource, val edgeMesh: MeshResource, val ringMesh: MeshResource, val pin: Entity, var focused: Boolean? = null) {
        lateinit var edges: Entity
        lateinit var ringLines: Entity
    }

    /** Plan units to table metres, the table's centre at the origin. */
    private fun mx(u: Double) = ((u - layout.left) / unitPerMetre).toFloat() - span / 2
    private fun mz(v: Double) = ((v - layout.top) / unitPerMetre).toFloat() - depth / 2

    init {
        root.components.set(TransformComponent())

        // The body under the paper: a dark slab a little larger than the sheet.
        val rim = span * 0.022f
        root.addChild(ModelEntity(MeshKit().box(Vector3(-span / 2 - rim, -0.03f, -depth / 2 - rim), Vector3(span / 2 + rim, -0.002f, depth / 2 + rim)).build("table-body"), material("body", BODY)))

        // The paper, backlit: an unlit texture, no tone mapping, so the drawing keeps its colours.
        paperMaterial = UnlitMaterial.create(BlendingMode.OPAQUE).apply { setBaseColor(Color.White.toColor4()); setApplyToneMapping(false); toGlobal() }
        root.addChild(ModelEntity(MeshKit().plane(-span / 2, -depth / 2, span / 2, depth / 2, 0f).build("table-paper"), paperMaterial))

        // The lit rim: a bright white bar around the sheet, and its glow.
        val t = span * 0.006f
        root.addChild(ModelEntity(MeshKit().ring(span + t * 2, depth + t * 2, t, -0.001f, t * 0.8f).build("table-rim"), material("rim", RIM)))
        root.addChild(ModelEntity(MeshKit().ring(span + t * 2, depth + t * 2, t * 5, 0f, t * 0.3f).build("table-rim-glow"), material("rim-glow", GLOW, BlendingMode.ADD, 0.30f)))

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

            val pin = ModelEntity(MeshResource.createSphere(span * 0.010f), material("pin", Palette.pin))
            pin.enabled = false
            pin.components[TransformComponent::class.java]?.setPosition(Vector3(cx, MIN_RISE + span * 0.03f, cz))

            faces.components.set(RiseComponent(cx, cz, target = MIN_RISE, current = MIN_RISE, pin = pin, pinGap = span * 0.03f, cap = ring))
            root.addChild(faces)
            root.addChild(ring)
            root.addChild(pin)
            rooms[room.id] = RoomEntity(faces, ring, faceMesh, edgeMesh, ringMesh, pin).also { it.edges = edges; it.ringLines = ringLines }
            byUuid[faces.getUUID()] = room.id
        }

        scanLine = ModelEntity(MeshResource.createBox(Vector3(0.003f, maxRise + 0.03f, depth + 0.03f), 0f), material("scan", Palette.scan))
        scanLine.enabled = false
        root.addChild(scanLine)
    }

    /**
     * Dresses the table in its physical parts: the aluminium frame and the light box under the glass, a model made for
     * a sheet 1.0 wide ([FRAME_DEPTH] deep), scaled to this table's span and depth.
     */
    suspend fun dress() {
        val frame = Entity.loadSuspend("asset://art/light_table_frame.glb")
        frame.components[TransformComponent::class.java]?.setScaleVector(Vector3(span, span, span * (depth / span) / FRAME_DEPTH))
        root.addChild(frame)
    }

    /** The room a tapped entity stands for, if any. */
    fun roomOf(entity: Entity?): String? = entity?.let { byUuid[it.getUUID()] }

    /**
     * Applies the shared state: the paper as drawn for the lens, place, decisions and time; heights under the lens (as
     * of [shown] when a past snapshot is on); the focused room's light; pins behind the scan line.
     */
    fun apply(lens: String, focus: Focus?, decided: Map<String, Verdict>, scan: ScanPlayback, shown: Snapshot? = null) {
        val state = Paper.State(lens, focus?.roomId, focus?.tileId, decided, shown)
        if (state != paperState) {
            paperState = state
            val next = TextureResource.create(paper.draw(state))
            paperMaterial.setBaseColorTexture(next)
            paperTexture?.close()
            paperTexture = next
        }
        for (room in site.rooms) {
            val e = rooms[room.id] ?: continue
            val count = site.trouble(room.id, lens, decided, scan.revealed(lens), shown)
            e.faces.components[RiseComponent::class.java]?.target = MIN_RISE + maxRise * count / site.maxTrouble
            // Height carries the trouble; light marks the focused room.
            val focused = focus?.roomId == room.id
            if (e.focused != focused) {
                e.focused = focused
                e.faces.components.set(ModelComponent(e.faceMesh, faceMaterial(focused)))
                e.edges.components.set(ModelComponent(e.edgeMesh, edgeMaterial(focused)))
                e.ringLines.components.set(ModelComponent(e.ringMesh, edgeMaterial(focused)))
            }
            val swept = shown == null && scan.started && site.findingsIn(room.id, lens, decided).any { f ->
                site.swept(f.feature, scan.progress)
            }
            e.pin.enabled = swept
        }
        scanLine.enabled = scan.running
        if (scan.running) {
            scanLine.components[TransformComponent::class.java]?.setPosition(Vector3(scan.progress * span - span / 2, (maxRise + 0.03f) / 2, 0f))
        }
    }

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
        /** The frame model's sheet depth for a width of 1.0 (tools/art/light_table.py). */
        private const val FRAME_DEPTH = 0.5103f
        private val BODY = Color(0xFF050B18)
        private val RIM = Color(0xFFF4FAFF)
        private val EDGE = Color(0xFFBFE8FF)
        private val GLOW = Color(0xFF6FD3FF)
    }
}

/** A room's height, eased toward its target each frame by [RiseSystem]; its pin rides on top. */
class RiseComponent(
    val x: Float,
    val z: Float,
    var target: Float,
    var current: Float,
    val pin: Entity?,
    val pinGap: Float,
    val cap: Entity? = null,
) : Component() {
    override fun clone(): RiseComponent = RiseComponent(x, z, target, current, pin, pinGap, cap)
}

class RiseSystem : System() {
    override fun update(context: SceneUpdateContext) {
        context.scene.queryEntity(EntityQueryCondition.hasComponent(RiseComponent::class.java)).forEach { e ->
            val rise = e.components[RiseComponent::class.java] ?: return@forEach
            if (kotlin.math.abs(rise.target - rise.current) < 0.0002f) return@forEach
            rise.current += (rise.target - rise.current) * 0.12f
            e.components[TransformComponent::class.java]?.apply {
                setScaleVector(Vector3(1f, rise.current, 1f))
                setPosition(Vector3(rise.x, rise.current / 2, rise.z))
            }
            rise.pin?.components?.get(TransformComponent::class.java)?.setPosition(Vector3(rise.x, rise.current + rise.pinGap, rise.z))
            rise.cap?.components?.get(TransformComponent::class.java)?.setPosition(Vector3(rise.x, rise.current, rise.z))
        }
    }
}
