package com.openroads.app

import kotlin.math.cos
import kotlin.math.sin

enum class WeatherMode(val displayName: String, val wetness: Float, val fogScale: Float) {
    CLEAR("Clear", wetness = 0.0f, fogScale = 1.0f),
    MIST("Mist", wetness = 0.25f, fogScale = 2.6f),
    RAIN("Rain", wetness = 0.95f, fogScale = 1.9f),
    SNOW("Snow", wetness = 0.45f, fogScale = 2.2f)
}

data class SunState(
    val dirX: Float,
    val dirY: Float,
    val dirZ: Float,
    val intensity: Float,
    val isNight: Boolean
)

class WeatherAndTimeController(
    var timeOfDayHours: Float = 16.5f,
    var weatherMode: WeatherMode = WeatherMode.CLEAR,
    var autoCycle: Boolean = true
) {
    fun update(dt: Float) {
        if (autoCycle) {
            timeOfDayHours = (timeOfDayHours + dt * 0.06f) % 24f
        }
    }

    fun computeSunState(): SunState {
        val angle = ((timeOfDayHours - 6f) / 12f) * Math.PI.toFloat()
        val elev = sin(angle)
        val azim = cos(angle)
        val isNight = elev < 0.08f
        val intensity = if (isNight) 4_000f else (25_000f + elev * 85_000f)
        return SunState(
            dirX = azim * 0.7f,
            dirY = -elev.coerceAtLeast(0.12f),
            dirZ = -0.5f,
            intensity = intensity,
            isNight = isNight
        )
    }
}
