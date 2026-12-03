package io.github.xkazm04.dp.ui.standup

import androidx.compose.ui.graphics.Color
import com.pico.spatial.core.ecs.DirectionalLightComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import io.github.xkazm04.dp.ui.table.MeshKit
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import io.github.xkazm04.dp.ui.common.Palette.toColor4

/**
 * The stand-up's set around the table: what stands in the room and the light that falls on it. The table's own light is
 * emissive and needs none; the lights here are for the metal, the lamp and the studio, which are physically shaded.
 */
object StageSet {
    /**
     * The drafting stand under the table: a model 1.0 high at its top rail, scaled to [topY], [width] wide and [depth]
     * deep, standing on the floor under [at].
     */
    suspend fun stand(at: Vector3, width: Float, depth: Float, topY: Float): Entity {
        val stand = Entity.loadSuspend("asset://art/drafting_stand.glb")
        stand.components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(at.x, 0f, at.z))
            setScaleVector(Vector3(width, topY, depth / STAND_DEPTH))
        }
        return stand
    }

    /**
     * A cool key light from above and behind the table. The warm light is Glim's own ([GlimRig]), so the stage keeps to
     * two lights.
     */
    fun lights(table: Vector3): Entity {
        val rig = Entity().apply { components.set(TransformComponent()) }
        rig.addChild(Entity().apply {
            components.set(TransformComponent().apply { setEulerAngles(EulerAngles(-55f, 25f, 0f)) })
            components.set(DirectionalLightComponent(Color(0xFFBFD8FF).toColor4(), 1.6f))
        })
        return rig
    }

    /** Glim's plinth: a slim dark column from the floor to [top], the point its foot stands on. */
    fun plinth(top: Vector3): Entity {
        val r = 0.11f
        val mesh = MeshKit().box(Vector3(-r, 0f, -r), Vector3(r, top.y, r)).build("glim-plinth")
        val m = UnlitMaterial.create(BlendingMode.OPAQUE).apply { setBaseColor(Color(0xFF0B1220).toColor4()); toGlobal() }
        val lip = MeshKit().ring(r * 2, r * 2, 0.004f, top.y - 0.004f, top.y).build("glim-plinth-lip")
        val l = UnlitMaterial.create(BlendingMode.OPAQUE).apply { setBaseColor(Color(0xFF2A3A55).toColor4()); toGlobal() }
        return Entity().apply {
            components.set(TransformComponent().apply { setPosition(Vector3(top.x, 0f, top.z)) })
            addChild(ModelEntity(mesh, m))
            addChild(ModelEntity(lip, l))
        }
    }

    /** The stand model's depth for a width of 1.0 (tools/art/light_table.py). */
    private const val STAND_DEPTH = 0.5103f
}
