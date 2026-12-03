package io.github.xkazm04.dp.ui.standup

import androidx.compose.ui.graphics.Color
import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.PointLightComponent
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.System
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import io.github.xkazm04.dp.state.Mood
import io.github.xkazm04.dp.ui.common.Palette
import io.github.xkazm04.dp.ui.common.Palette.toColor4
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Glim as a lamp standing beside the table: a weighted foot, two arm segments and a shade, from the models in
 * tools/art/glim_lamp.py, posed joint by joint. The arm leans over toward the table and sways a little; the shade turns
 * to the place Glim is talking about; the bulb, its halo and a warm point light glow by Glim's mood.
 *
 * Only the pose and the glow move, by [GlimSystem]; what to look at and the mood are set through [aim] and [mood].
 */
class GlimRig private constructor(val root: Entity, private val state: GlimComponent) {

    /** Turns the shade toward [world], a point in the same space as the rig's root position. */
    fun aim(world: Vector3) {
        state.target = state.local(world)
    }

    /** Glows for [mood]: warm and steady at rest, breathing while it talks, cool while it reads, red when it warns. */
    fun mood(mood: Mood) {
        if (state.mood == mood) return
        state.mood = mood
        state.bulb.components.set(ModelComponent(state.bulbMesh, bulbMaterial(mood)))
        state.halo.components.set(ModelComponent(state.haloMesh, haloMaterial(mood)))
        state.light.components[PointLightComponent::class.java]?.color = lightColour(mood).toColor4()
    }

    companion object {
        /**
         * The joints' rest pose, in degrees about Z (positive leans back, away from the table): the lower segment leans
         * back a little, the upper reaches forward over the table.
         */
        const val LOWER_REST = 12f
        const val UPPER_REST = -80f

        /**
         * Builds the lamp with its foot on [at], [scale] times its real size, its arm's plane turned toward [toward] (a
         * point in the same space). Add [GlimRig.root] to the scene and register [GlimSystem].
         */
        suspend fun build(at: Vector3, toward: Vector3, scale: Float = 1f): GlimRig {
            val root = Entity().apply {
                setName("glim")
                components.set(TransformComponent().apply { setPosition(at); setScaleVector(Vector3(scale)) })
            }
            root.addChild(Entity.loadSuspend("asset://art/glim_base.glb"))

            // The arm's plane faces the table: its local +X points there.
            val chainYaw = Math.toDegrees(atan2(-(toward.z - at.z).toDouble(), (toward.x - at.x).toDouble())).toFloat()
            val chain = Entity().apply { components.set(TransformComponent().apply { setEulerAngles(yaw(chainYaw)) }) }
            root.addChild(chain)
            val shoulder = joint(Vector3(0f, SHOULDER, 0f))
            chain.addChild(shoulder)
            // One arm model, loaded once; the upper segment is a clone sharing its meshes and materials.
            val arm = Entity.loadSuspend("asset://art/glim_arm.glb")
            shoulder.addChild(arm)
            val elbow = joint(Vector3(0f, ARM, 0f))
            shoulder.addChild(elbow)
            elbow.addChild(arm.clone(Entity.CloneOptions(true, true)) ?: Entity.loadSuspend("asset://art/glim_arm.glb"))

            // The head hangs from the wrist but is placed in the root's space each frame, so it can turn freely: a yaw
            // joint, then a pitch joint, then the shade with its mouth along -Y.
            val headYaw = joint(Vector3(0f, 0f, 0f))
            root.addChild(headYaw)
            val headPitch = joint(Vector3(0f, 0f, 0f))
            headYaw.addChild(headPitch)
            headPitch.addChild(Entity.loadSuspend("asset://art/glim_head.glb"))

            val bulbAt = Vector3(SHADE_OFFSET, -0.055f, 0f)
            val bulbMesh = MeshResource.createSphere(0.022f).apply { toGlobal() }
            val haloMesh = MeshResource.createSphere(0.05f).apply { toGlobal() }
            val bulb = ModelEntity(bulbMesh, bulbMaterial(Mood.IDLE)).apply { components[TransformComponent::class.java]?.setPosition(bulbAt) }
            val halo = ModelEntity(haloMesh, haloMaterial(Mood.IDLE)).apply { components[TransformComponent::class.java]?.setPosition(Vector3(SHADE_OFFSET, -0.1f, 0f)) }
            val light = Entity().apply {
                components.set(TransformComponent().apply { setPosition(Vector3(SHADE_OFFSET, -0.12f, 0f)) })
                components.set(PointLightComponent(lightColour(Mood.IDLE).toColor4(), LIGHT, 1.6f))
            }
            headPitch.addChild(bulb)
            headPitch.addChild(halo)
            headPitch.addChild(light)

            val state = GlimComponent(at, scale, chainYaw, shoulder, elbow, headYaw, headPitch, bulb, bulbMesh, halo, haloMesh, light)
            state.target = state.local(toward)
            root.components.set(state)
            return GlimRig(root, state)
        }

        /** A turn about +Y by [degrees], counter-clockwise seen from above (+X toward -Z), as [EulerAngles] takes it. */
        internal fun yaw(degrees: Float) = EulerAngles(0f, degrees, 0f)

        private fun joint(at: Vector3) = Entity().apply { components.set(TransformComponent().apply { setPosition(at) }) }

        private val materials = mutableMapOf<String, Material>()
        private fun unlit(key: String, c: Color, blend: BlendingMode, opacity: Float) = materials.getOrPut(key) {
            UnlitMaterial.create(blend).apply {
                setBaseColor(c.toColor4())
                if (blend != BlendingMode.OPAQUE) { setOpacity(opacity); setDepthWrite(false) }
                setCullingMode(MaterialCullingMode.NONE)
                setApplyToneMapping(false)
                toGlobal()
            }
        }

        private fun lightColour(mood: Mood) = when (mood) {
            Mood.ALERT -> Palette.red
            Mood.SCANNING -> Color(0xFFD9F4FF)
            else -> Color(0xFFFFC27A)
        }

        private fun bulbMaterial(mood: Mood) = unlit("bulb-$mood", if (mood == Mood.ALERT) Color(0xFFFFB3A6) else Color(0xFFFFF4DC), BlendingMode.OPAQUE, 1f)
        private fun haloMaterial(mood: Mood) = unlit("halo-$mood", lightColour(mood), BlendingMode.ADD, 0.28f)

        internal const val SHOULDER = 0.075f
        internal const val ARM = 0.30f
        internal const val SHADE_OFFSET = 0.045f
        internal const val LIGHT = 14f
    }
}

/** The lamp's pose and glow, eased each frame by [GlimSystem]. Angles in degrees. */
class GlimComponent(
    val at: Vector3,
    val scale: Float,
    val chainYaw: Float,
    val shoulder: Entity,
    val elbow: Entity,
    val headYaw: Entity,
    val headPitch: Entity,
    val bulb: Entity,
    val bulbMesh: MeshResource,
    val halo: Entity,
    val haloMesh: MeshResource,
    val light: Entity,
) : Component() {
    var target = Vector3(0.5f, 0f, 0f)
    var mood = Mood.IDLE
    var time = 0f
    var yaw = Float.NaN
    var pitch = Float.NaN
    override fun clone(): GlimComponent = this

    /** A point of the scene in the lamp's own space. */
    fun local(world: Vector3) = Vector3((world.x - at.x) / scale, (world.y - at.y) / scale, (world.z - at.z) / scale)
}

/**
 * Moves Glim: the arm sways slowly about its rest pose, the shade eases toward its target, and the halo and the light
 * breathe while Glim talks and pulse when it warns.
 */
class GlimSystem : System() {
    override fun update(context: SceneUpdateContext) {
        context.scene.queryEntity(EntityQueryCondition.hasComponent(GlimComponent::class.java)).forEach { e ->
            val g = e.components[GlimComponent::class.java] ?: return@forEach
            g.time += context.deltaTime
            val t = g.time
            val lower = GlimRig.LOWER_REST + 2.2f * sin(t * 0.55f)
            val upper = GlimRig.UPPER_REST + 1.6f * sin(t * 0.55f + 1.3f)
            g.shoulder.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(0f, 0f, lower))
            g.elbow.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(0f, 0f, upper))

            // The wrist, in the root's space: up the two segments in the arm's plane, then turned with the plane.
            val a1 = Math.toRadians(lower.toDouble())
            val a2 = Math.toRadians((lower + upper).toDouble())
            val px = (-GlimRig.ARM * sin(a1) - GlimRig.ARM * sin(a2)).toFloat()
            val py = (GlimRig.SHOULDER + GlimRig.ARM * cos(a1) + GlimRig.ARM * cos(a2)).toFloat()
            val cy = Math.toRadians(g.chainYaw.toDouble())
            val wrist = Vector3((px * cos(cy)).toFloat(), py, (-px * sin(cy)).toFloat())
            g.headYaw.components[TransformComponent::class.java]?.setPosition(wrist)

            // The shade's mouth (-Y) toward the target: a yaw about Y, then a pitch about the turned Z.
            val dx = g.target.x - wrist.x
            val dy = g.target.y - wrist.y
            val dz = g.target.z - wrist.z
            val h = sqrt(dx * dx + dz * dz)
            val wantYaw = Math.toDegrees(atan2(-dz.toDouble(), dx.toDouble())).toFloat()
            val wantPitch = Math.toDegrees(atan2(h.toDouble(), -dy.toDouble())).toFloat() + 1.5f * sin(t * 0.9f)
            g.yaw = if (g.yaw.isNaN()) wantYaw else g.yaw + wrap(wantYaw - g.yaw) * EASE
            g.pitch = if (g.pitch.isNaN()) wantPitch else g.pitch + (wantPitch - g.pitch) * EASE
            g.headYaw.components[TransformComponent::class.java]?.setEulerAngles(GlimRig.yaw(g.yaw))
            g.headPitch.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(0f, 0f, g.pitch))

            val glow = when (g.mood) {
                Mood.IDLE -> 1f
                Mood.SCANNING -> 0.9f + 0.1f * sin(t * 6f)
                Mood.SPEAKING -> 1f + 0.18f * sin(t * 3.2f)
                Mood.ALERT -> 1f + 0.35f * (0.5f + 0.5f * sin(t * 7f))
            }
            g.halo.components[TransformComponent::class.java]?.setScaleVector(Vector3(glow))
            g.light.components[PointLightComponent::class.java]?.intensity = GlimRig.LIGHT * glow
        }
    }

    private fun wrap(d: Float): Float = ((d + 540f) % 360f) - 180f

    private companion object {
        const val EASE = 0.06f
    }
}
