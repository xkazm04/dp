package io.github.xkazm04.dp.ui.standup

import androidx.compose.ui.graphics.Color
import com.pico.spatial.core.ecs.DirectionalLightComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import io.github.xkazm04.dp.ui.table.MeshKit
import android.content.Context
import android.graphics.BitmapFactory
import com.pico.spatial.core.ecs.ParticleComponent
import com.pico.spatial.core.ecs.particle.ParticleBlendingMode
import com.pico.spatial.core.ecs.particle.ParticleColorVaryingProperty
import com.pico.spatial.core.ecs.particle.ParticleEmissionLocation
import com.pico.spatial.core.ecs.particle.ParticleEmitterShape
import com.pico.spatial.core.ecs.particle.ParticleEmitterShapeType
import com.pico.spatial.core.ecs.particle.ParticleVaryingPropertyType
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.TextureResource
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

    /**
     * The studio round the stage (tools/art/studio.py): a dark loft with three tall windows in the back wall, shelving,
     * a pinboard and a desk, modelled in stage space, so it is placed as it is.
     */
    suspend fun studio(): Entity = Entity.loadSuspend("asset://art/studio.glb")

    /**
     * The night city through the windows: an arc 11 m out round the room, wrapped in the skyline drawn by
     * tools/art/skyline.py. Its horizon (78% down the image) sits at standing eye height, as it would seen from a high
     * floor. Unlit, so the city keeps its own light; the texture is set before the material is used.
     */
    fun skyline(context: Context): Entity {
        // Made once per process: the stage opens many times, and each texture held by the runtime costs memory.
        val tex = skylineTexture ?: run {
            // Decoded at half size (2048 wide): the city is seen through windows, and the full size took seconds.
            val bitmap = context.assets.open("art/skyline_night.jpg").use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 2 }) }!!
            TextureResource.create(bitmap).apply { toGlobal() }.also { skylineTexture = it }
        }
        val material = UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(Color.White.toColor4())
            setBaseColorTexture(tex)
            setCullingMode(MaterialCullingMode.NONE)
            setApplyToneMapping(false)
        }
        val height = 10f
        // The horizon is 78% down the image, so 22% up from the arc's foot.
        val bottom = EYE - 0.22f * height
        val mesh = MeshKit().arc(0f, -0.5f, 11f, -80f, 80f, bottom, bottom + height, 48).build("skyline")
        return ModelEntity(mesh, material)
    }

    /**
     * Dust in the table's light: a few hundred faint motes drifting slowly in a box over the table, the haze the lamp
     * and the paper would light in a real room.
     */
    fun dust(table: Vector3): Entity = Entity().apply {
        components.set(TransformComponent().apply { setPosition(Vector3(table.x, table.y + 0.45f, table.z)) })
        components.set(ParticleComponent().apply {
            emitterShape = ParticleEmitterShape(ParticleEmitterShapeType.BOX, Vector3(2.2f, 1.1f, 1.4f), ParticleEmissionLocation.VOLUME, 0f, 0f)
            blendingMode = ParticleBlendingMode.ADDITIVE
            maxParticleCount = 260
            birthRate = 28f
            lifetime = 9f
            startSize = 0.0035f
            startSpeed = 0.012f
            emitSpreadingAngle = 180f
            startColor = ParticleColorVaryingProperty(ParticleVaryingPropertyType.RANDOM, Color(0xFF3A4A5E).toColor4(), Color(0xFF6A5A44).toColor4())
            isLoop = true
            isEmitting = true
            warmupDuration = 6f
        })
    }

    /**
     * The table's light on the floor: a soft cool pool under the stand, brightest under the glass and fading out, so
     * the light box reads as lighting the room. Additive, so black is nothing; the texture is set before use.
     */
    fun spill(table: Vector3, span: Float): Entity {
        val tex = spillTexture ?: spillGradient().also { spillTexture = it }
        val material = UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color.White.toColor4())
            setBaseColorTexture(tex)
            setApplyToneMapping(false)
            setDepthWrite(false)
        }
        val w = span * 1.9f
        val d = span * 1.3f
        return ModelEntity(MeshKit().plane(table.x - w / 2, table.z - d / 2, table.x + w / 2, table.z + d / 2, 0.004f).build("table-spill"), material)
    }

    private var skylineTexture: TextureResource? = null
    private var spillTexture: TextureResource? = null

    /** A soft cool radial pool, bright in the middle, black at the rim; made once. */
    private fun spillGradient(): TextureResource {
        val n = 128
        val px = IntArray(n * n)
        for (y in 0 until n) for (x in 0 until n) {
            val dx = (x - n / 2f) / (n / 2f)
            val dy = (y - n / 2f) / (n / 2f)
            val k = (1f - kotlin.math.sqrt(dx * dx + dy * dy)).coerceIn(0f, 1f).let { it * it }
            px[y * n + x] = android.graphics.Color.argb(255, (60 * k).toInt(), (120 * k).toInt(), (190 * k).toInt())
        }
        return TextureResource.create(android.graphics.Bitmap.createBitmap(px, n, n, android.graphics.Bitmap.Config.ARGB_8888)).apply { toGlobal() }
    }

    /** A slim lectern post from the floor up to [top]: a dark column on a square foot, for the packs tray to rest on. */
    fun post(top: Vector3): Entity {
        val m = UnlitMaterial.create(BlendingMode.OPAQUE).apply { setBaseColor(Color(0xFF0B1220).toColor4()); toGlobal() }
        val edge = UnlitMaterial.create(BlendingMode.OPAQUE).apply { setBaseColor(Color(0xFF2A3A55).toColor4()); toGlobal() }
        val r = 0.018f
        return Entity().apply {
            components.set(TransformComponent().apply { setPosition(Vector3(top.x, 0f, top.z)) })
            addChild(ModelEntity(MeshKit().box(Vector3(-r, 0f, -r), Vector3(r, top.y, r)).build("tray-post"), m))
            addChild(ModelEntity(MeshKit().box(Vector3(-0.12f, 0f, -0.09f), Vector3(0.12f, 0.02f, 0.09f)).build("tray-foot"), m))
            addChild(ModelEntity(MeshKit().box(Vector3(-0.1f, top.y - 0.012f, -0.02f), Vector3(0.1f, top.y, 0.02f)).build("tray-bracket"), edge))
        }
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

    /** A standing eye's height, which the stage is laid out for. */
    private const val EYE = 1.7f

    /** The stand model's depth for a width of 1.0 (tools/art/light_table.py). */
    private const val STAND_DEPTH = 0.5103f
}
