package com.openroads.physics

import com.openroads.procgen.RoadSpline
import kotlin.math.abs

data class VehicleInput(
    val throttle: Float = 0f,
    val brake: Float = 0f,
    val steer: Float = 0f,
    val autopilot: Boolean = false
)

data class VehicleState(
    var s: Float = 0f,
    var lateralOffset: Float = 0f,
    var speedMs: Float = 0f,
    var steerAngle: Float = 0f,
    var bodyPitch: Float = 0f,
    var bodyRoll: Float = 0f,
    var headlightsOn: Boolean = false
) {
    val speedKmh: Float get() = speedMs * 3.6f
}

/**
 * Arcade-sim suspension & steering solver with wet-road grip modulation
 * and smooth cruise/autopilot lane tracking.
 */
class SuspensionPhysics(private val roadSpline: RoadSpline) {
    fun step(
        state: VehicleState,
        spec: VehicleType,
        input: VehicleInput,
        dt: Float,
        wetness: Float = 0f
    ) {
        val clampedDt = dt.coerceIn(0.001f, 0.05f)
        val gripMultiplier = 1f - wetness * 0.28f

        val targetSteer: Float
        val effThrottle: Float
        val effBrake: Float

        if (input.autopilot) {
            targetSteer = (-state.lateralOffset * 0.26f).coerceIn(-0.6f, 0.6f)
            val cruiseSpeedMs = 24f
            effThrottle = if (state.speedMs < cruiseSpeedMs) 0.55f else 0.1f
            effBrake = if (state.speedMs > cruiseSpeedMs + 2f) 0.35f else 0f
        } else {
            targetSteer = input.steer.coerceIn(-1f, 1f)
            effThrottle = input.throttle.coerceIn(0f, 1f)
            effBrake = input.brake.coerceIn(0f, 1f)
        }

        state.steerAngle += (targetSteer - state.steerAngle) * (clampedDt * 7.5f).coerceAtMost(1f)

        val maxMs = spec.maxSpeedKmh / 3.6f
        val drag = 0.26f + abs(state.steerAngle) * 0.12f
        state.speedMs += (effThrottle * spec.accelRate * gripMultiplier - effBrake * spec.brakeRate - drag * (state.speedMs / 12f)) * clampedDt
        state.speedMs = state.speedMs.coerceIn(0f, maxMs)

        state.s += state.speedMs * clampedDt

        val road = roadSpline.sample(state.s)
        val lateralVel = state.steerAngle * state.speedMs * 0.34f * spec.grip * gripMultiplier
        state.lateralOffset += lateralVel * clampedDt
        val maxLat = road.halfWidth - 1.0f
        state.lateralOffset = state.lateralOffset.coerceIn(-maxLat, maxLat)

        // Smooth pitch & roll for suspension feel
        val targetPitch = (-effThrottle * 0.032f + effBrake * 0.048f)
        val targetRoll = -state.steerAngle * (state.speedMs / maxMs) * 0.075f
        state.bodyPitch += (targetPitch - state.bodyPitch) * (clampedDt * 6.0f).coerceAtMost(1f)
        state.bodyRoll += (targetRoll - state.bodyRoll) * (clampedDt * 6.0f).coerceAtMost(1f)
    }
}
