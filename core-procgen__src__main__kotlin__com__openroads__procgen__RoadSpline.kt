package com.openroads.procgen

import kotlin.math.abs
import kotlin.math.sin

enum class RoadStructure {
    NORMAL,
    BRIDGE,
    TUNNEL
}

data class RoadSample(
    val s: Float,
    val center: Vec3,
    val tangent: Vec3,
    val right: Vec3,
    val halfWidth: Float,
    val bankAngle: Float,
    val structure: RoadStructure
)

/**
 * Generates an endless, smooth scenic highway along negative Z with gentle curves,
 * rolling elevation, arched bridges, and mountain tunnels.
 */
class RoadSpline(
    private val seed: Long,
    val roadHalfWidth: Float = 5.4f,
    private val noise: SimplexNoise = SimplexNoise(seed)
) {
    fun sample(s: Float): RoadSample {
        val z = -s
        val x = centerlineX(s)
        val y = centerlineY(s)

        val eps = 1.0f
        val xNext = centerlineX(s + eps)
        val yNext = centerlineY(s + eps)
        val zNext = -(s + eps)

        val tangent = Vec3(xNext - x, yNext - y, zNext - z).normalized()
        val worldUp = Vec3(0f, 1f, 0f)
        val right = tangent.cross(worldUp).normalized()

        val xPrev = centerlineX(s - eps)
        val curvature = (xNext - 2f * x + xPrev) / (eps * eps)
        val bankAngle = (-curvature * 2.4f).coerceIn(-0.14f, 0.14f)

        val structure = classifyStructure(s)

        return RoadSample(
            s = s,
            center = Vec3(x, y, z),
            tangent = tangent,
            right = right,
            halfWidth = roadHalfWidth,
            bankAngle = bankAngle,
            structure = structure
        )
    }

    private fun centerlineX(s: Float): Float {
        val sweep1 = sin(s * 0.0068f + (seed and 0xFF) * 0.02f) * 34f
        val sweep2 = sin(s * 0.0175f + 1.3f) * 14f
        val organic = noise.fbm(s * 0.003f, 12.4f, octaves = 3) * 28f
        return sweep1 + sweep2 + organic
    }

    private fun centerlineY(s: Float): Float {
        val hills1 = sin(s * 0.009f + 0.5f) * 9.5f
        val hills2 = sin(s * 0.021f) * 3.8f
        val micro = noise.fbm(s * 0.004f, -4.1f, octaves = 2) * 5.0f
        return (hills1 + hills2 + micro).coerceAtLeast(-2f)
    }

    private fun classifyStructure(s: Float): RoadStructure {
        val cycle = ((s % 520f) + 520f) % 520f
        return when {
            cycle in 190f..255f -> RoadStructure.BRIDGE
            cycle in 380f..440f -> RoadStructure.TUNNEL
            else -> RoadStructure.NORMAL
        }
    }

    fun signedDistanceToRoad(worldX: Float, worldZ: Float): Pair<Float, RoadSample> {
        val approxS = -worldZ
        val sample = sample(approxS)
        val dx = worldX - sample.center.x
        return abs(dx) to sample
    }
}
