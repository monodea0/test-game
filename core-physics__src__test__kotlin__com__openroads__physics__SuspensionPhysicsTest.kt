package com.openroads.physics

import com.openroads.procgen.RoadSpline
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SuspensionPhysicsTest {
    @Test
    fun `vehicle accelerates under throttle and stays within road bounds`() {
        val spline = RoadSpline(seed = 7L)
        val physics = SuspensionPhysics(spline)
        val state = VehicleState()

        repeat(120) {
            physics.step(state, VehicleType.GT_COUPE, VehicleInput(throttle = 1f, steer = 0.4f), dt = 1f / 60f)
        }

        assertTrue(state.speedKmh > 30f)
        assertTrue(state.s > 10f)
        assertTrue(abs(state.lateralOffset) <= spline.roadHalfWidth)
    }

    @Test
    fun `autopilot converges vehicle toward centerline`() {
        val spline = RoadSpline(seed = 7L)
        val physics = SuspensionPhysics(spline)
        val state = VehicleState(lateralOffset = 3.2f, speedMs = 20f)

        repeat(180) {
            physics.step(state, VehicleType.ALPINE_SUV, VehicleInput(autopilot = true), dt = 1f / 60f)
        }

        assertTrue(abs(state.lateralOffset) < 0.8f)
    }
}
