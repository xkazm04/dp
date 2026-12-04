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
import io.github.xkazm04.dp.ui.common.Fixed
import io.github.xkazm04.dp.ui.common.Palette.toColor4
import kotlin.math.atan2
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Glim floating over the table: a helmet head with a glowing face, a tapering body and two thin arms, from the models
 * in tools/art/glim_float.py. It bobs where it floats; its head turns to look at the place it talks about, and while it
 * talks its right arm points there; its face's halo and a warm light breathe, and pulse red when it warns.
 *
 * Only the pose and the glow move, by [GlimSystem]; what to look at and the mood are set through [aim] and [mood].
 */
class GlimRig private constructor(val root: Entity, private val state: GlimComponent) {

    /** Turns the head toward [world], a point in the same space as the rig's root position. */
    fun aim(world: Vector3) {
        state.target = state.local(world)
    }

    /** Glows for [mood]: warm and steady at rest, breathing while it talks, cool while it reads, red when it warns. */
    fun mood(mood: Mood) {
        if (state.mood == mood) return
        state.mood = mood
        state.halo.components.set(ModelComponent(state.haloMesh, haloMaterial(mood)))
        state.light.components[PointLightComponent::class.java]?.color = lightColour(mood).toColor4()
    }

    companion object {
        /**
         * Builds Glim with its head's centre at [at], [scale] times its real size, first looking toward [toward] (a point
         * in the same space). Add [GlimRig.root] to the scene and register [GlimSystem].
         */
        suspend fun build(at: Vector3, toward: Vector3, scale: Float = 1f): GlimRig {
            val root = Entity().apply {
                setName("glim")
                components.set(TransformComponent().apply { setPosition(at); setScaleVector(Vector3(scale)) })
            }
            // The body hangs under the head; it turns a little with the head, never fully.
            val body = joint(Vector3(0f, -NECK, 0f))
            root.addChild(body)
            body.addChild(Entity.loadSuspend("asset://art/glim_body.glb"))
            val arm = Entity.loadSuspend("asset://art/glim_arm.glb")
            val left = joint(Vector3(-SHOULDER_X, -SHOULDER_Y, 0f))
            left.addChild(arm)
            val right = joint(Vector3(SHOULDER_X, -SHOULDER_Y, 0f))
            // The right arm is the same model turned round, so its fingers face the same way.
            right.addChild(Entity().apply {
                components.set(TransformComponent().apply { setEulerAngles(EulerAngles(0f, 180f, 0f)) })
                addChild(arm.clone(Entity.CloneOptions(true, true)) ?: Entity())
            })
            body.addChild(left)
            body.addChild(right)

            // The head: a yaw joint, then a pitch joint, the face looking along +Z.
            val headYaw = joint(Vector3(0f, 0f, 0f))
            root.addChild(headYaw)
            val headPitch = joint(Vector3(0f, 0f, 0f))
            headYaw.addChild(headPitch)
            headPitch.addChild(Entity.loadSuspend("asset://art/glim_head.glb"))
            val halo = ModelEntity(haloMesh, haloMaterial(Mood.IDLE)).apply { components[TransformComponent::class.java]?.setPosition(Vector3(0f, 0f, 0.07f)) }
            headPitch.addChild(halo)
            val light = Entity().apply {
                components.set(TransformComponent().apply { setPosition(Vector3(0f, 0f, 0.2f)) })
                components.set(PointLightComponent(lightColour(Mood.IDLE).toColor4(), LIGHT, 2.2f))
            }
            headPitch.addChild(light)

            val state = GlimComponent(at, scale, body, left, right, headYaw, headPitch, halo, haloMesh, light)
            state.target = state.local(toward)
            root.components.set(state)
            return GlimRig(root, state)
        }

        private fun joint(at: Vector3) = Entity().apply { components.set(TransformComponent().apply { setPosition(at) }) }

        // Made once and shared by every Glim, as the materials are.
        private val haloMesh by lazy { MeshResource.createSphere(0.11f).apply { toGlobal() } }

        // Kept for the life of the process: the lamp's colours are fixed, so no theme change leaves one stale.
        private val materials = mutableMapOf<String, Material>()
        private fun unlit(key: String, c: Color, opacity: Float) = materials.getOrPut(key) {
            UnlitMaterial.create(BlendingMode.ADD).apply {
                setBaseColor(c.toColor4())
                setOpacity(opacity)
                setDepthWrite(false)
                setCullingMode(MaterialCullingMode.NONE)
                setApplyToneMapping(false)
                toGlobal()
            }
        }

        private fun lightColour(mood: Mood) = when (mood) {
            Mood.ALERT -> Fixed.lampAlert
            Mood.SCANNING -> Fixed.lampScanning
            else -> Fixed.lampIdle
        }

        private fun haloMaterial(mood: Mood) = unlit("glim-halo-$mood", lightColour(mood), 0.11f)

        internal const val NECK = 0.11f
        internal const val SHOULDER_X = 0.078f
        internal const val SHOULDER_Y = 0.18f
        internal const val LIGHT = 10f
    }
}

/** Glim's pose and glow, eased each frame by [GlimSystem]. Angles in degrees. */
class GlimComponent(
    val at: Vector3,
    val scale: Float,
    val body: Entity,
    val left: Entity,
    val right: Entity,
    val headYaw: Entity,
    val headPitch: Entity,
    val halo: Entity,
    val haloMesh: MeshResource,
    val light: Entity,
) : Component() {
    var target = Vector3(0f, -0.5f, 0.5f)
    var mood = Mood.IDLE
    var time = 0f
    var yaw = Float.NaN
    var pitch = Float.NaN
    var point = 0f
    override fun clone(): GlimComponent = this

    /** A point of the scene in Glim's own space, its head's centre at the origin. */
    fun local(world: Vector3) = Vector3((world.x - at.x) / scale, (world.y - at.y) / scale, (world.z - at.z) / scale)
}

/**
 * Moves Glim: it bobs where it floats, its head eases toward its target, its right arm rises to point there while it
 * talks, and the halo and the light breathe while it talks and pulse when it warns.
 */
class GlimSystem : System() {
    override fun update(context: SceneUpdateContext) {
        context.scene.queryEntity(EntityQueryCondition.hasComponent(GlimComponent::class.java)).forEach { e ->
            val g = e.components[GlimComponent::class.java] ?: return@forEach
            g.time += context.deltaTime
            val t = g.time
            val bob = 0.012f * sin(t * 1.3f)
            e.components[TransformComponent::class.java]?.setPosition(Vector3(g.at.x, g.at.y + bob * g.scale, g.at.z))

            // The head looks at the target: a turn about Y, then a nod about X (the face is +Z).
            val d = g.target
            val h = sqrt(d.x * d.x + d.z * d.z)
            val wantYaw = Math.toDegrees(atan2(d.x.toDouble(), d.z.toDouble())).toFloat() + 3f * sin(t * 0.7f)
            val wantPitch = Math.toDegrees(atan2(-d.y.toDouble(), h.toDouble())).toFloat().coerceIn(-20f, 55f)
            g.yaw = if (g.yaw.isNaN()) wantYaw else g.yaw + wrap(wantYaw - g.yaw) * EASE
            g.pitch = if (g.pitch.isNaN()) wantPitch else g.pitch + (wantPitch - g.pitch) * EASE
            g.headYaw.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(0f, g.yaw, 0f))
            g.headPitch.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(g.pitch, 0f, 0f))
            // The body follows the head's turn by a third, and leans a touch into the bob.
            g.body.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(4f * sin(t * 1.3f + 0.6f), g.yaw * 0.33f, 0f))

            // Arms: a slow idle swing; while Glim talks, the right arm rises toward what it looks at.
            val talking = g.mood == Mood.SPEAKING || g.mood == Mood.ALERT
            g.point += ((if (talking) 1f else 0f) - g.point) * 0.04f
            val swing = 6f * sin(t * 0.9f)
            g.left.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(-8f + swing, 0f, -12f))
            g.right.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(-8f - swing - 62f * g.point, 0f, 12f + 10f * g.point))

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
