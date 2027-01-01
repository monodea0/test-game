package com.openroads.procgen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class RoadSplineTest {
    @Test
    fun `spline produces unit length tangent and right vectors`() {
        val spline = RoadSpline(seed = 42L)
        val s = spline.sample(120f)
        assertEquals(1f, s.tangent.length(), 1e-3f)
        assertEquals(1f, s.right.length(), 1e-3f)
        assertTrue(abs(s.tangent.dot(s.right)) < 1e-2f)
    }

    @Test
    fun `spline classifies bridges and tunnels deterministically`() {
        val spline = RoadSpline(seed = 42L)
        assertEquals(RoadStructure.BRIDGE, spline.sample(220f).structure)
        assertEquals(RoadStructure.TUNNEL, spline.sample(400f).structure)
        assertEquals(RoadStructure.NORMAL, spline.sample(60f).structure)
    }
}
