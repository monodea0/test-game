package com.openroads.procgen

import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class WildlifeSpecies {
    SOARING_BIRD,
    GRAZING_DEER,
    HIGHLAND_FOX
}

data class WildlifeEntity(
    val id: String,
    val species: WildlifeSpecies,
    var position: Vec3,
    val anchor: Vec3,
    val orbitRadius: Float,
    var phase: Float,
    val headingOffset: Float
)

/**
 * Spawns strictly subtle ambient wildlife (zero other cars or traffic).
 */
class WildlifeSpawner(private val roadSpline: RoadSpline, private val biomeSystem: BiomeSystem) {
    fun spawnForChunk(chunkIndex: Int, seed: Long = 1337L): List<WildlifeEntity> {
        val rng = Random(seed + chunkIndex * 97L)
        val midS = (chunkIndex + 0.5f) * 80f
        val rs = roadSpline.sample(midS)
        val entities = mutableListOf<WildlifeEntity>()

        // Soaring birds gently circling above the valley
        val birdCount = if (biomeSystem.activeBiome == BiomeType.DESERT_CANYON) 1 else 2
        for (i in 0 until birdCount) {
            val anchor = Vec3(
                rs.center.x + rng.nextFloat() * 36f - 18f,
                rs.center.y + 18f + rng.nextFloat() * 14f,
                rs.center.z + rng.nextFloat() * 36f - 18f
            )
            entities += WildlifeEntity(
                id = "bird_${chunkIndex}_$i",
                species = WildlifeSpecies.SOARING_BIRD,
                position = anchor,
                anchor = anchor,
                orbitRadius = 10f + rng.nextFloat() * 12f,
                phase = rng.nextFloat() * 6.283f,
                headingOffset = 0f
            )
        }

        // Occasional deer or fox grazing well clear of the asphalt
        if (rs.structure == RoadStructure.NORMAL && rng.nextFloat() < 0.7f) {
            val side = if (rng.nextBoolean()) 1f else -1f
            val dist = rs.halfWidth + 14f + rng.nextFloat() * 20f
            val px = rs.center.x + rs.right.x * side * dist
            val pz = rs.center.z + rs.right.z * side * dist
            val py = biomeSystem.sampleTerrainHeight(px, pz)
            val species = if (biomeSystem.activeBiome == BiomeType.AUTUMN_FOREST) {
                WildlifeSpecies.HIGHLAND_FOX
            } else {
                WildlifeSpecies.GRAZING_DEER
            }
            val pos = Vec3(px, py, pz)
            entities += WildlifeEntity(
                id = "ground_${chunkIndex}",
                species = species,
                position = pos,
                anchor = pos,
                orbitRadius = 0f,
                phase = rng.nextFloat() * 6.283f,
                headingOffset = rng.nextFloat() * 6.283f
            )
        }

        return entities
    }

    fun step(entity: WildlifeEntity, dt: Float) {
        if (entity.species == WildlifeSpecies.SOARING_BIRD) {
            entity.phase += dt * 0.42f
            entity.position = Vec3(
                entity.anchor.x + cos(entity.phase) * entity.orbitRadius,
                entity.anchor.y + sin(entity.phase * 1.5f) * 1.4f,
                entity.anchor.z + sin(entity.phase) * entity.orbitRadius
            )
        }
    }
}
