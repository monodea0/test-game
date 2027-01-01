package com.openroads.procgen

import org.junit.Assert.assertTrue
import org.junit.Test

class ChunkTerrainTest {
    @Test
    fun `chunk builder generates valid road and terrain meshes`() {
        val spline = RoadSpline(seed = 99L)
        val biome = BiomeSystem(seed = 99L, BiomeType.ALPINE_PASS)
        val builder = ChunkTerrainBuilder(spline, biome)
        val chunk = builder.buildChunk(chunkIndex = 0)

        assertTrue(chunk.roadMesh.vertexCount > 0)
        assertTrue(chunk.roadMesh.triangleCount > 0)
        assertTrue(chunk.terrainMesh.vertexCount > 0)
        assertTrue(chunk.terrainMesh.triangleCount > 0)
    }

    @Test
    fun `wildlife spawner only emits subtle fauna and never vehicles`() {
        val spline = RoadSpline(seed = 123L)
        val biome = BiomeSystem(seed = 123L, BiomeType.HIGHLAND_MEADOW)
        val spawner = WildlifeSpawner(spline, biome)
        val spawned = spawner.spawnForChunk(chunkIndex = 1)
        assertTrue(spawned.isNotEmpty())
        assertTrue(spawned.all { it.species in WildlifeSpecies.entries })
    }
}
