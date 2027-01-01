package com.openroads.procgen

import kotlin.math.floor
import kotlin.random.Random

/**
 * Deterministic seeded value/gradient noise for endless procedural terrain.
 */
class SimplexNoise(seed: Long) {
    private val perm = IntArray(512)

    init {
        val base = IntArray(256) { it }
        val rng = Random(seed)
        for (i in 255 downTo 1) {
            val j = rng.nextInt(i + 1)
            val tmp = base[i]
            base[i] = base[j]
            base[j] = tmp
        }
        for (i in 0 until 512) {
            perm[i] = base[i and 255]
        }
    }

    fun noise2D(x: Float, y: Float): Float {
        val xi = floor(x).toInt() and 255
        val yi = floor(y).toInt() and 255
        val xf = x - floor(x)
        val yf = y - floor(y)

        val u = fade(xf)
        val v = fade(yf)

        val aa = perm[perm[xi] + yi]
        val ab = perm[perm[xi] + yi + 1]
        val ba = perm[perm[xi + 1] + yi]
        val bb = perm[perm[xi + 1] + yi + 1]

        val x1 = lerp(grad(aa, xf, yf), grad(ba, xf - 1f, yf), u)
        val x2 = lerp(grad(ab, xf, yf - 1f), grad(bb, xf - 1f, yf - 1f), u)
        return lerp(x1, x2, v)
    }

    fun fbm(x: Float, y: Float, octaves: Int = 5, lacunarity: Float = 2.0f, gain: Float = 0.5f): Float {
        var sum = 0f
        var amp = 0.5f
        var freq = 1f
        var norm = 0f
        for (i in 0 until octaves) {
            sum += amp * noise2D(x * freq, y * freq)
            norm += amp
            freq *= lacunarity
            amp *= gain
        }
        return if (norm > 0f) sum / norm else 0f
    }

    private fun fade(t: Float): Float = t * t * t * (t * (t * 6f - 15f) + 10f)
    private fun lerp(a: Float, b: Float, t: Float): Float = a + t * (b - a)

    private fun grad(hash: Int, x: Float, y: Float): Float {
        return when (hash and 7) {
            0 -> x + y
            1 -> -x + y
            2 -> x - y
            3 -> -x - y
            4 -> x
            5 -> -x
            6 -> y
            else -> -y
        }
    }
}
