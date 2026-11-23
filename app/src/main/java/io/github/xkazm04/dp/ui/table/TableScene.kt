package io.github.xkazm04.dp.ui.table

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
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Vector3
import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.state.Focus
import io.github.xkazm04.dp.state.ScanPlayback
import io.github.xkazm04.dp.model.Verdict
import io.github.xkazm04.dp.ui.common.Palette
import io.github.xkazm04.dp.ui.common.Palette.toColor4

/**
 * The light table as entities: one box per room on a thin slab, wings left to right, rooms rising with trouble. Built from
 * primitives in code. [span] is the table's width in metres, so the same scene serves the volume and the stand-up stage.
 */
class TableScene(private val site: Site, private val span: Float) {
    val root = Entity().apply { setName("table") }
    private val rooms = mutableMapOf<String, RoomEntity>()
    private val byUuid = mutableMapOf<Long, String>()
    private val materials = mutableMapOf<Int, Material>()
    private val scanLine: Entity
    private val unitPerMetre = site.width.toFloat() / span
    private val maxRise = span * 0.32f

    private class RoomEntity(val box: Entity, val pin: Entity, val mesh: MeshResource, var colour: Int = 0)

    init {
        root.components.set(TransformComponent())
        val depth = site.depth.toFloat() / unitPerMetre
        val slab = ModelEntity(MeshResource.createBox(Vector3(span + 0.04f, 0.006f, depth + 0.04f), 0.003f), material(Palette.roomFill))
        slab.components[TransformComponent::class.java]?.setPosition(Vector3(0f, -0.003f, 0f))
        root.addChild(slab)

        for (room in site.rooms) {
            val w = room.box.w.toFloat() / unitPerMetre * 0.94f
            val d = room.box.h.toFloat() / unitPerMetre * 0.94f
            val cx = (room.box.x + room.box.w / 2).toFloat() / unitPerMetre - span / 2
            val cz = (room.box.y + room.box.h / 2).toFloat() / unitPerMetre - depth / 2
            // A unit-high box scaled on Y by the rise system, so the height animates without new meshes.
            // Global: replacing a ModelComponent releases the resources it held, and apply() reuses this mesh.
            val mesh = MeshResource.createBox(Vector3(w, 1f, d), 0f).apply { toGlobal() }
            val box = ModelEntity(mesh, material(Palette.roomFill))
            box.setName(room.id)
            box.components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(cx, MIN_RISE / 2, cz))
                setScaleVector(Vector3(1f, MIN_RISE, 1f))
            }
            box.components.set(InteractableComponent())
            box.components.set(HoverEffectComponent())
            box.components.set(CollisionComponent(collisionShape = listOf(ShapeResource.createBox(Vector3(w, 1f, d))), physicsMaterial = PhysicsMaterialResource()))
            val pin = ModelEntity(MeshResource.createSphere(span * 0.012f), material(Palette.pin))
            pin.enabled = false
            pin.components[TransformComponent::class.java]?.setPosition(Vector3(cx, MIN_RISE + span * 0.03f, cz))
            box.components.set(RiseComponent(cx, cz, target = MIN_RISE, current = MIN_RISE, pin = pin, pinGap = span * 0.03f))
            root.addChild(box)
            root.addChild(pin)
            rooms[room.id] = RoomEntity(box, pin, mesh)
            byUuid[box.getUUID()] = room.id
        }

        scanLine = ModelEntity(MeshResource.createBox(Vector3(0.003f, maxRise + 0.03f, depth + 0.03f), 0f), material(Palette.scan))
        scanLine.enabled = false
        root.addChild(scanLine)
    }

    /** The room a tapped entity stands for, if any. */
    fun roomOf(entity: Entity?): String? = entity?.let { byUuid[it.getUUID()] }

    /** Applies the shared state: heights and colours under the lens, the focused room, pins behind the scan line. */
    fun apply(lens: String, focus: Focus?, decided: Map<String, Verdict>, scan: ScanPlayback) {
        for (room in site.rooms) {
            val e = rooms[room.id] ?: continue
            val count = site.trouble(room.id, lens, decided)
            e.box.components[RiseComponent::class.java]?.target = MIN_RISE + maxRise * count / site.maxTrouble
            val colour = if (focus?.roomId == room.id) Palette.accent else Palette.trouble(count, site.maxTrouble).copy(alpha = 1f)
            val key = colour.hashCode()
            if (e.colour != key) {
                e.colour = key
                e.box.components.set(ModelComponent(e.mesh, material(colour)))
            }
            val swept = scan.started && site.findingsIn(room.id, lens, decided).any { f ->
                site.tile(f.feature)?.let { (it.box.x / site.width) <= scan.progress } == true
            }
            e.pin.enabled = swept
        }
        scanLine.enabled = scan.running
        if (scan.running) {
            scanLine.components[TransformComponent::class.java]?.setPosition(Vector3(scan.progress * span - span / 2, (maxRise + 0.03f) / 2, 0f))
        }
    }

    /**
     * One shared material per colour. Global, because swapping a box's ModelComponent closes the material the old
     * component held, and the cache would otherwise hand that closed material to the next box of the same colour.
     */
    private fun material(c: Color): Material =
        materials.getOrPut(c.hashCode()) { UnlitMaterial.create(BlendingMode.OPAQUE).apply { setBaseColor(c.toColor4()); toGlobal() } }

    companion object {
        const val MIN_RISE = 0.008f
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
) : Component() {
    override fun clone(): RiseComponent = RiseComponent(x, z, target, current, pin, pinGap)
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
        }
    }
}
