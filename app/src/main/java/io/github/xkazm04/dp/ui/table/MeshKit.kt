package io.github.xkazm04.dp.ui.table

import com.pico.spatial.core.ecs.BoundingBox
import com.pico.spatial.core.ecs.resource.MeshModel
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.math.Vector2
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.core.math.Vector4

/**
 * Builds meshes from axis-aligned boxes, merged into one mesh: a room's edge bars, a table rim, a fixture. One mesh per
 * object keeps the draw count low.
 */
class MeshKit {
    private val positions = mutableListOf<Vector3>()
    private val normals = mutableListOf<Vector3>()
    private val tangents = mutableListOf<Vector4>()
    private val uvs = mutableListOf<Vector2>()
    private val indices = mutableListOf<Int>()
    private var lo = Vector3(Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE)
    private var hi = Vector3(-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
    private var ox = 0f
    private var oz = 0f

    /** Moves what is added next to ([x], [z]) on the floor plane: many outlines merged into one mesh. */
    fun at(x: Float, z: Float): MeshKit {
        ox = x; oz = z
        return this
    }

    /** Whether nothing has been added. */
    val isEmpty get() = positions.isEmpty()

    /** A box from [a] to [b] (any two opposite corners). */
    fun box(a: Vector3, b: Vector3): MeshKit {
        val x0 = minOf(a.x, b.x); val x1 = maxOf(a.x, b.x)
        val y0 = minOf(a.y, b.y); val y1 = maxOf(a.y, b.y)
        val z0 = minOf(a.z, b.z); val z1 = maxOf(a.z, b.z)
        // Each face: normal, then its four corners counter-clockwise seen from outside.
        face(Vector3(0f, 1f, 0f), Vector3(x0, y1, z1), Vector3(x1, y1, z1), Vector3(x1, y1, z0), Vector3(x0, y1, z0))
        face(Vector3(0f, -1f, 0f), Vector3(x0, y0, z0), Vector3(x1, y0, z0), Vector3(x1, y0, z1), Vector3(x0, y0, z1))
        face(Vector3(0f, 0f, 1f), Vector3(x0, y0, z1), Vector3(x1, y0, z1), Vector3(x1, y1, z1), Vector3(x0, y1, z1))
        face(Vector3(0f, 0f, -1f), Vector3(x1, y0, z0), Vector3(x0, y0, z0), Vector3(x0, y1, z0), Vector3(x1, y1, z0))
        face(Vector3(1f, 0f, 0f), Vector3(x1, y0, z1), Vector3(x1, y0, z0), Vector3(x1, y1, z0), Vector3(x1, y1, z1))
        face(Vector3(-1f, 0f, 0f), Vector3(x0, y0, z0), Vector3(x0, y0, z1), Vector3(x0, y1, z1), Vector3(x0, y1, z0))
        return this
    }

    /** A flat rectangle on the XZ plane at height [y], facing up, with UVs from 0 to 1 (u along X, v along Z). */
    fun plane(x0: Float, z0: Float, x1: Float, z1: Float, y: Float): MeshKit {
        // The engine reads V from the bottom of the image, so the far edge (-Z) takes the image's top.
        face(Vector3(0f, 1f, 0f), Vector3(x0, y, z1), Vector3(x1, y, z1), Vector3(x1, y, z0), Vector3(x0, y, z0))
        return this
    }

    /**
     * An upright rectangle on the YZ plane at [x], facing +X, with UVs from 0 to 1 (u along Z, v up: the image's top is
     * the wall's top). Seen from both sides when its material does not cull.
     */
    fun wall(z0: Float, z1: Float, y0: Float, y1: Float, x: Float): MeshKit {
        face(Vector3(1f, 0f, 0f), Vector3(x, y0, z1), Vector3(x, y0, z0), Vector3(x, y1, z0), Vector3(x, y1, z1))
        return this
    }

    /**
     * An upright arc facing its centre ([cx], [cz]): [radius] out, from angle [a0] to [a1] in degrees (0 straight ahead
     * along -Z, positive toward +X), from height [y0] to [y1], in [segments] flat strips. U runs 0 to 1 from [a0] to [a1],
     * V from the bottom to the top (the image's top at the arc's top).
     */
    fun arc(cx: Float, cz: Float, radius: Float, a0: Float, a1: Float, y0: Float, y1: Float, segments: Int): MeshKit {
        fun at(a: Float, y: Float): Vector3 {
            val r = Math.toRadians(a.toDouble())
            return Vector3(cx + radius * kotlin.math.sin(r).toFloat(), y, cz - radius * kotlin.math.cos(r).toFloat())
        }
        for (i in 0 until segments) {
            val t0 = i / segments.toFloat(); val t1 = (i + 1) / segments.toFloat()
            val b0 = a0 + (a1 - a0) * t0; val b1 = a0 + (a1 - a0) * t1
            val mid = Math.toRadians(((b0 + b1) / 2).toDouble())
            val n = Vector3(-kotlin.math.sin(mid).toFloat(), 0f, kotlin.math.cos(mid).toFloat())
            face(n, at(b0, y0), at(b1, y0), at(b1, y1), at(b0, y1), u0 = t0, u1 = t1)
        }
        return this
    }

    /**
     * The rectangle outline of a w by d footprint as four bars of [t] thick, from height [y0] to [y1]: a ring when the
     * heights are close, a frame of walls when they are apart.
     */
    fun ring(w: Float, d: Float, t: Float, y0: Float, y1: Float): MeshKit {
        val hx = w / 2; val hz = d / 2
        box(Vector3(-hx - t / 2, y0, -hz - t / 2), Vector3(hx + t / 2, y1, -hz + t / 2))
        box(Vector3(-hx - t / 2, y0, hz - t / 2), Vector3(hx + t / 2, y1, hz + t / 2))
        box(Vector3(-hx - t / 2, y0, -hz + t / 2), Vector3(-hx + t / 2, y1, hz - t / 2))
        box(Vector3(hx - t / 2, y0, -hz + t / 2), Vector3(hx + t / 2, y1, hz - t / 2))
        return this
    }

    /** Four corner posts of [t] square for a w by d footprint, from [y0] to [y1]. */
    fun posts(w: Float, d: Float, t: Float, y0: Float, y1: Float): MeshKit {
        for (sx in listOf(-1f, 1f)) for (sz in listOf(-1f, 1f)) {
            val cx = sx * w / 2; val cz = sz * d / 2
            box(Vector3(cx - t / 2, y0, cz - t / 2), Vector3(cx + t / 2, y1, cz + t / 2))
        }
        return this
    }

    private fun face(n: Vector3, a: Vector3, b: Vector3, c: Vector3, d: Vector3, flipV: Boolean = false, u0: Float = 0f, u1: Float = 1f) {
        val base = positions.size
        listOf(a, b, c, d).forEach { q ->
            val p = Vector3(q.x + ox, q.y, q.z + oz)
            positions += p; normals += n
            lo = Vector3(minOf(lo.x, p.x), minOf(lo.y, p.y), minOf(lo.z, p.z))
            hi = Vector3(maxOf(hi.x, p.x), maxOf(hi.y, p.y), maxOf(hi.z, p.z))
        }
        val t = if (n.y != 0f) Vector4(1f, 0f, 0f, 1f) else Vector4(n.z, 0f, -n.x, 1f)
        repeat(4) { tangents += t }
        uvs += if (flipV) listOf(Vector2(0f, 1f), Vector2(1f, 1f), Vector2(1f, 0f), Vector2(0f, 0f))
        else listOf(Vector2(u0, 0f), Vector2(u1, 0f), Vector2(u1, 1f), Vector2(u0, 1f))
        indices += listOf(base, base + 1, base + 2, base, base + 2, base + 3)
    }

    /**
     * The merged mesh, global by default so swapping a component never closes it while it is still shared. A mesh
     * rebuilt as the state changes is not [global]: swapping it out lets it go.
     */
    fun build(name: String, global: Boolean = true): MeshResource {
        val model = MeshModel(positions, indices, normals, tangents, uvs, uvs)
        return MeshResource.createWithMeshModel(model, BoundingBox(lo, hi), name).apply { if (global) toGlobal() }
    }
}
