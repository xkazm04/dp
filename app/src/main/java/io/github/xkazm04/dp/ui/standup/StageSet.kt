package io.github.xkazm04.dp.ui.standup

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.pico.spatial.core.ecs.DirectionalLightComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.PointLightComponent
import com.pico.spatial.core.ecs.SpotLightComponent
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
import io.github.xkazm04.dp.ui.common.Fixed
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
            components.set(DirectionalLightComponent(Fixed.keyLight.toColor4(), 0.9f))
        })
        // The room's practical lights (tools/art/studio.py): the pendant over the bookcase and the lamp on the desk.
        rig.addChild(point(PENDANT, Fixed.pendant, 16f, 3.2f))
        rig.addChild(point(DESK_LAMP, Fixed.deskLamp, 7f, 2.2f))
        // The pendant's cone, down over the bookcase, so the books themselves catch its light.
        rig.addChild(Entity().apply {
            components.set(TransformComponent().apply { setPosition(PENDANT); setEulerAngles(EulerAngles(-90f, 0f, 0f)) })
            components.set(SpotLightComponent(Fixed.pendantCone.toColor4(), 30f, 3.2f, 25f, 60f))
        })
        // The light box's own light: cool, rising off the glass onto Glim, the frame and whatever leans over the table.
        rig.addChild(point(Vector3(table.x, table.y + 0.45f, table.z), Fixed.lightBox, 6f, 1.6f))
        // What they would bounce, painted on: a warm wash over the bookcase's books, and pools on the floor.
        rig.addChild(glow(Vector3(PENDANT.x, 1.25f, -2.58f), 2.2f, 2.6f, Fixed.lampWash, 0.45f, upright = true))
        rig.addChild(glow(Vector3(PENDANT.x, 0.006f, -2.2f), 2.4f, 1.6f, Fixed.lampWash, 0.45f, upright = false))
        rig.addChild(glow(Vector3(DESK_LAMP.x - 0.1f, 0.76f, DESK_LAMP.z + 0.1f), 1.1f, 0.6f, Fixed.pendant, 0.6f, upright = false))
        rig.addChild(glow(Vector3(DESK_LAMP.x, 1.3f, -4.03f), 1.6f, 1.5f, Fixed.lampWash, 0.35f, upright = true))
        return rig
    }

    private fun point(at: Vector3, c: Color, intensity: Float, radius: Float) = Entity().apply {
        components.set(TransformComponent().apply { setPosition(at) })
        components.set(PointLightComponent(c.toColor4(), intensity, radius))
    }

    /**
     * A painted pool of light: a soft radial glow, additive, [w] by [h] metres round [at], standing facing the viewer
     * ([upright]) or lying on the floor or a desk. There is no bounce light on the headset, so a lamp's light on the
     * things round it is drawn in.
     */
    fun glow(at: Vector3, w: Float, h: Float, c: Color, opacity: Float, upright: Boolean): Entity {
        val tex = glowTexture ?: glowGradient().also { glowTexture = it }
        val m = UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(c.toColor4())
            setBaseColorTexture(tex)
            setOpacity(opacity)
            setApplyToneMapping(false)
            setDepthWrite(false)
            setCullingMode(MaterialCullingMode.NONE)
        }
        val mesh = if (upright) MeshKit().wall(-w / 2, w / 2, -h / 2, h / 2, 0f).build("glow-wall") else MeshKit().plane(-w / 2, -h / 2, w / 2, h / 2, 0f).build("glow-floor")
        return ModelEntity(mesh, m).apply {
            components[TransformComponent::class.java]?.apply {
                setPosition(at)
                // A wall quad is built facing +X; turned a quarter it faces the viewer (+Z).
                if (upright) setEulerAngles(EulerAngles(0f, -90f, 0f))
            }
        }
    }

    /** The pendant's bulb and the desk lamp's, in stage space (tools/art/studio.py). */
    private val PENDANT = Vector3(-2.0f, 2.25f, -2.3f)
    private val DESK_LAMP = Vector3(3.55f, 1.12f, -3.55f)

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
            setBaseColor(Fixed.untinted.toColor4())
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
            startColor = ParticleColorVaryingProperty(ParticleVaryingPropertyType.RANDOM, Fixed.dustCool.toColor4(), Fixed.dustWarm.toColor4())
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
            setBaseColor(Fixed.untinted.toColor4())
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
    private var glowTexture: TextureResource? = null

    /** A white radial falloff for the painted pools; the pool's colour tints it. Made once. */
    private fun glowGradient(): TextureResource {
        val n = 128
        val px = IntArray(n * n)
        for (y in 0 until n) for (x in 0 until n) {
            val dx = (x - n / 2f) / (n / 2f)
            val dy = (y - n / 2f) / (n / 2f)
            val v = (255 * (1f - kotlin.math.sqrt(dx * dx + dy * dy)).coerceIn(0f, 1f).let { it * it }).toInt()
            px[y * n + x] = android.graphics.Color.argb(255, v, v, v)
        }
        return TextureResource.create(android.graphics.Bitmap.createBitmap(px, n, n, android.graphics.Bitmap.Config.ARGB_8888)).apply { toGlobal() }
    }

    /** A soft cool radial pool, bright in the middle, black at the rim; made once. */
    private fun spillGradient(): TextureResource {
        val c = Fixed.spill.toArgb()
        val (r, g, b) = Triple(android.graphics.Color.red(c), android.graphics.Color.green(c), android.graphics.Color.blue(c))
        val n = 128
        val px = IntArray(n * n)
        for (y in 0 until n) for (x in 0 until n) {
            val dx = (x - n / 2f) / (n / 2f)
            val dy = (y - n / 2f) / (n / 2f)
            val k = (1f - kotlin.math.sqrt(dx * dx + dy * dy)).coerceIn(0f, 1f).let { it * it }
            px[y * n + x] = android.graphics.Color.argb(255, (r * k).toInt(), (g * k).toInt(), (b * k).toInt())
        }
        return TextureResource.create(android.graphics.Bitmap.createBitmap(px, n, n, android.graphics.Bitmap.Config.ARGB_8888)).apply { toGlobal() }
    }

    /** A slim lectern post from the floor up to [top]: a dark column on a square foot, for the packs tray to rest on. */
    fun post(top: Vector3): Entity {
        val m = UnlitMaterial.create(BlendingMode.OPAQUE).apply { setBaseColor(Fixed.post.toColor4()); toGlobal() }
        val edge = UnlitMaterial.create(BlendingMode.OPAQUE).apply { setBaseColor(Fixed.postEdge.toColor4()); toGlobal() }
        val r = 0.018f
        return Entity().apply {
            components.set(TransformComponent().apply { setPosition(Vector3(top.x, 0f, top.z)) })
            addChild(ModelEntity(MeshKit().box(Vector3(-r, 0f, -r), Vector3(r, top.y, r)).build("tray-post"), m))
            addChild(ModelEntity(MeshKit().box(Vector3(-0.12f, 0f, -0.09f), Vector3(0.12f, 0.02f, 0.09f)).build("tray-foot"), m))
            addChild(ModelEntity(MeshKit().box(Vector3(-0.1f, top.y - 0.012f, -0.02f), Vector3(0.1f, top.y, 0.02f)).build("tray-bracket"), edge))
        }
    }

    /** A standing eye's height, which the stage is laid out for. */
    private const val EYE = 1.7f

    /** The stand model's depth for a width of 1.0 (tools/art/light_table.py). */
    private const val STAND_DEPTH = 0.5103f
}
