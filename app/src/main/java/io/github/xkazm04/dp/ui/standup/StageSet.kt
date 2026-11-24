package io.github.xkazm04.dp.ui.standup

import androidx.compose.ui.graphics.Color
import com.pico.spatial.core.ecs.DirectionalLightComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.PointLightComponent
import com.pico.spatial.core.ecs.TransformComponent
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

    /** A cool key light from above and behind the table, and the warm practical light where Glim hangs. */
    fun lights(table: Vector3): Entity {
        val rig = Entity().apply { components.set(TransformComponent()) }
        rig.addChild(Entity().apply {
            components.set(TransformComponent().apply { setEulerAngles(EulerAngles(-55f, 25f, 0f)) })
            components.set(DirectionalLightComponent(Color(0xFFBFD8FF).toColor4(), 1.6f))
        })
        rig.addChild(Entity().apply {
            components.set(TransformComponent().apply { setPosition(Vector3(table.x + 0.55f, table.y + 0.75f, table.z + 0.15f)) })
            components.set(PointLightComponent(Color(0xFFFFC27A).toColor4(), 18f, 3.5f))
        })
        return rig
    }

    /** The stand model's depth for a width of 1.0 (tools/art/light_table.py). */
    private const val STAND_DEPTH = 0.5103f
}
