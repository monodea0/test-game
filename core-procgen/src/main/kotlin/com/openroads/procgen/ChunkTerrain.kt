package com.openroads.procgen

import kotlin.math.abs

data class PropInstance(
    val type: PropType,
    val position: Vec3,
    val scale: Float,
    val yawRadians: Float
)

enum class PropType {
    TREE_PINE,
    TREE_BROADLEAF,
    ROCK_BOULDER,
    GUARDRAIL_POST,
    BRIDGE_PIER,
    TUNNEL_ARCH,
    MILEPOST
}

data class TerrainChunk(
    val index: Int,
    val startS: Float,
    val endS: Float,
    val terrainMesh: MeshData,
    val roadMesh: MeshData,
    val props: List<PropInstance>
)

/**
 * Builds high-poly road & terrain chunks with roadbed flattening, shoulder skirts,
 * guardrails, bridge piers, and tunnel arches.
 */
class ChunkTerrainBuilder(
    private val roadSpline: RoadSpline,
    private val biomeSystem: BiomeSystem,
    val chunkLength: Float = 80f,
    val lengthSegments: Int = 32,
    val terrainHalfWidth: Float = 96f,
    val crossSegments: Int = 28
) {
    fun buildChunk(chunkIndex: Int): TerrainChunk {
        val startS = chunkIndex * chunkLength
        val endS = startS + chunkLength
        val samples = Array(lengthSegments + 1) { i ->
            roadSpline.sample(startS + (i.toFloat() / lengthSegments) * chunkLength)
        }

        val roadMesh = buildRoadRibbon(samples)
        val terrainMesh = buildTerrainGrid(samples)
        val props = placeProps(samples, chunkIndex)

        return TerrainChunk(
            index = chunkIndex,
            startS = startS,
            endS = endS,
            terrainMesh = terrainMesh,
            roadMesh = roadMesh,
            props = props
        )
    }

    private fun buildRoadRibbon(samples: Array<RoadSample>): MeshData {
        val rows = samples.size
        val positions = FloatArray(rows * 2 * 3)
        val normals = FloatArray(rows * 2 * 3)
        val uvs = FloatArray(rows * 2 * 2)
        val colors = FloatArray(rows * 2 * 3)
        val indices = IntArray((rows - 1) * 6)
        val roadRgb = biomeSystem.activeBiome.roadRgb

        for (i in 0 until rows) {
            val rs = samples[i]
            val hw = rs.halfWidth
            val left = rs.center - rs.right * hw
            val right = rs.center + rs.right * hw
            val vBase = i * 2
            val pIdx = vBase * 3
            val uvIdx = vBase * 2

            positions[pIdx] = left.x; positions[pIdx + 1] = left.y + 0.04f; positions[pIdx + 2] = left.z
            positions[pIdx + 3] = right.x; positions[pIdx + 4] = right.y + 0.04f; positions[pIdx + 5] = right.z

            normals[pIdx] = 0f; normals[pIdx + 1] = 1f; normals[pIdx + 2] = 0f
            normals[pIdx + 3] = 0f; normals[pIdx + 4] = 1f; normals[pIdx + 5] = 0f

            uvs[uvIdx] = 0f; uvs[uvIdx + 1] = rs.s * 0.1f
            uvs[uvIdx + 2] = 1f; uvs[uvIdx + 3] = rs.s * 0.1f

            for (side in 0..1) {
                val c = pIdx + side * 3
                colors[c] = roadRgb[0]; colors[c + 1] = roadRgb[1]; colors[c + 2] = roadRgb[2]
            }
        }

        var idx = 0
        for (i in 0 until rows - 1) {
            val a = i * 2
            val b = a + 1
            val c = a + 2
            val d = a + 3
            indices[idx++] = a; indices[idx++] = c; indices[idx++] = b
            indices[idx++] = b; indices[idx++] = c; indices[idx++] = d
        }

        return MeshData(positions, normals, uvs, colors, indices)
    }

    private fun buildTerrainGrid(samples: Array<RoadSample>): MeshData {
        val rows = samples.size
        val cols = crossSegments + 1
        val positions = FloatArray(rows * cols * 3)
        val normals = FloatArray(rows * cols * 3)
        val uvs = FloatArray(rows * cols * 2)
        val colors = FloatArray(rows * cols * 3)
        val indices = IntArray((rows - 1) * (cols - 1) * 6)

        for (r in 0 until rows) {
            val rs = samples[r]
            for (c in 0 until cols) {
                val t = c.toFloat() / crossSegments
                val lateral = (t * 2f - 1f) * terrainHalfWidth
                val worldX = rs.center.x + rs.right.x * lateral
                val worldZ = rs.center.z + rs.right.z * lateral
                val dist = abs(lateral)

                val naturalH = biomeSystem.sampleTerrainHeight(worldX, worldZ)
                val roadH = when (rs.structure) {
                    RoadStructure.BRIDGE -> rs.center.y - 7.5f
                    RoadStructure.TUNNEL -> rs.center.y + 11.0f
                    RoadStructure.NORMAL -> rs.center.y - 0.14f
                }

                val blendStart = rs.halfWidth + 1.2f
                val blendEnd = rs.halfWidth + 24f
                val blend = smoothstep(blendStart, blendEnd, dist)
                val y = if (rs.structure == RoadStructure.BRIDGE && dist < rs.halfWidth + 14f) {
                    roadH + (naturalH - roadH) * blend * 0.45f
                } else {
                    roadH + (naturalH - roadH) * blend
                }

                val v = r * cols + c
                positions[v * 3] = worldX
                positions[v * 3 + 1] = y
                positions[v * 3 + 2] = worldZ

                uvs[v * 2] = t * 6f
                uvs[v * 2 + 1] = rs.s * 0.05f

                val slope = abs(y - naturalH) / 25f
                val rgb = biomeSystem.blendSurfaceColor(y, slope)
                colors[v * 3] = rgb[0]; colors[v * 3 + 1] = rgb[1]; colors[v * 3 + 2] = rgb[2]

                normals[v * 3] = 0f; normals[v * 3 + 1] = 1f; normals[v * 3 + 2] = 0f
            }
        }

        var idx = 0
        for (r in 0 until rows - 1) {
            for (c in 0 until cols - 1) {
                val a = r * cols + c
                val b = a + 1
                val d = (r + 1) * cols + c
                val e = d + 1
                indices[idx++] = a; indices[idx++] = d; indices[idx++] = b
                indices[idx++] = b; indices[idx++] = d; indices[idx++] = e
            }
        }

        return MeshData(positions, normals, uvs, colors, indices)
    }

    private fun placeProps(samples: Array<RoadSample>, chunkIndex: Int): List<PropInstance> {
        val props = mutableListOf<PropInstance>()
        for (i in samples.indices step 2) {
            val rs = samples[i]
            when (rs.structure) {
                RoadStructure.BRIDGE -> {
                    props += PropInstance(PropType.GUARDRAIL_POST, rs.center - rs.right * (rs.halfWidth + 0.35f), 1f, 0f)
                    props += PropInstance(PropType.GUARDRAIL_POST, rs.center + rs.right * (rs.halfWidth + 0.35f), 1f, 0f)
                    if (i % 8 == 0) {
                        props += PropInstance(PropType.BRIDGE_PIER, Vec3(rs.center.x, rs.center.y - 4f, rs.center.z), 1f, 0f)
                    }
                }
                RoadStructure.TUNNEL -> {
                    if (i % 4 == 0) {
                        props += PropInstance(PropType.TUNNEL_ARCH, rs.center, 1f, 0f)
                    }
                }
                RoadStructure.NORMAL -> {
                    if (i % 6 == 0) {
                        val side = if (((chunkIndex + i) % 2) == 0) -1f else 1f
                        val offset = rs.halfWidth + 9f + ((i * 7 + chunkIndex * 3) % 22)
                        val px = rs.center.x + rs.right.x * side * offset
                        val pz = rs.center.z + rs.right.z * side * offset
                        val py = biomeSystem.sampleTerrainHeight(px, pz)
                        val treeType = if (biomeSystem.activeBiome == BiomeType.AUTUMN_FOREST) {
                            PropType.TREE_BROADLEAF
                        } else {
                            PropType.TREE_PINE
                        }
                        props += PropInstance(treeType, Vec3(px, py, pz), 0.85f + (i % 5) * 0.14f, (i * 0.7f))
                    }
                }
            }
        }
        return props
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
