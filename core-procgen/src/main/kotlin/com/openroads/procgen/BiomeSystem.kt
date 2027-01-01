package com.openroads.procgen

import kotlin.math.abs

enum class BiomeType(
    val displayName: String,
    val baseHeightScale: Float,
    val mountainScale: Float,
    val treeDensity: Float,
    val fogDensity: Float,
    val skyHorizonHex: Int,
    val grassRgb: FloatArray,
    val rockRgb: FloatArray,
    val roadRgb: FloatArray
) {
    HIGHLAND_MEADOW(
        displayName = "Highland Meadow",
        baseHeightScale = 14f,
        mountainScale = 36f,
        treeDensity = 0.65f,
        fogDensity = 0.0028f,
        skyHorizonHex = 0xC9E1F5,
        grassRgb = floatArrayOf(0.29f, 0.48f, 0.25f),
        rockRgb = floatArrayOf(0.45f, 0.45f, 0.42f),
        roadRgb = floatArrayOf(0.16f, 0.17f, 0.19f)
    ),
    ALPINE_PASS(
        displayName = "Alpine Pass",
        baseHeightScale = 22f,
        mountainScale = 64f,
        treeDensity = 0.50f,
        fogDensity = 0.0036f,
        skyHorizonHex = 0xDCE8F2,
        grassRgb = floatArrayOf(0.24f, 0.36f, 0.26f),
        rockRgb = floatArrayOf(0.62f, 0.66f, 0.72f),
        roadRgb = floatArrayOf(0.14f, 0.15f, 0.18f)
    ),
    DESERT_CANYON(
        displayName = "Desert Canyon",
        baseHeightScale = 18f,
        mountainScale = 48f,
        treeDensity = 0.18f,
        fogDensity = 0.0022f,
        skyHorizonHex = 0xF3C89A,
        grassRgb = floatArrayOf(0.76f, 0.54f, 0.34f),
        rockRgb = floatArrayOf(0.64f, 0.36f, 0.24f),
        roadRgb = floatArrayOf(0.19f, 0.18f, 0.17f)
    ),
    AUTUMN_FOREST(
        displayName = "Autumn Forest",
        baseHeightScale = 16f,
        mountainScale = 38f,
        treeDensity = 0.85f,
        fogDensity = 0.0034f,
        skyHorizonHex = 0xE8D2BE,
        grassRgb = floatArrayOf(0.46f, 0.38f, 0.20f),
        rockRgb = floatArrayOf(0.42f, 0.39f, 0.37f),
        roadRgb = floatArrayOf(0.15f, 0.15f, 0.17f)
    )
}

class BiomeSystem(private val seed: Long, var activeBiome: BiomeType = BiomeType.HIGHLAND_MEADOW) {
    private val noise = SimplexNoise(seed xor 0x5A3C9E1L)

    fun sampleTerrainHeight(worldX: Float, worldZ: Float): Float {
        val b = activeBiome
        val macro = noise.fbm(worldX * 0.0026f, worldZ * 0.0026f, octaves = 4)
        val ridge = 1f - abs(noise.fbm(worldX * 0.006f, worldZ * 0.006f, octaves = 3))
        val detail = noise.fbm(worldX * 0.025f, worldZ * 0.025f, octaves = 2) * 2.1f
        return macro * b.baseHeightScale + (ridge * ridge) * b.mountainScale * 0.45f + detail
    }

    fun blendSurfaceColor(elevation: Float, slope: Float): FloatArray {
        val b = activeBiome
        val rockMix = (slope * 2.2f).coerceIn(0f, 1f)
        val snowMix = if (activeBiome == BiomeType.ALPINE_PASS && elevation > 26f) {
            ((elevation - 26f) / 10f).coerceIn(0f, 1f)
        } else 0f

        val r = lerp(b.grassRgb[0], b.rockRgb[0], rockMix)
        val g = lerp(b.grassRgb[1], b.rockRgb[1], rockMix)
        val bl = lerp(b.grassRgb[2], b.rockRgb[2], rockMix)
        return floatArrayOf(
            lerp(r, 0.94f, snowMix),
            lerp(g, 0.96f, snowMix),
            lerp(bl, 0.98f, snowMix)
        )
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
}
