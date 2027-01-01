package com.openroads.app

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.openroads.physics.SuspensionPhysics
import com.openroads.physics.VehicleInput
import com.openroads.physics.VehicleState
import com.openroads.physics.VehicleType
import com.openroads.procgen.BiomeSystem
import com.openroads.procgen.BiomeType
import com.openroads.procgen.ChunkTerrainBuilder
import com.openroads.procgen.MeshData
import com.openroads.procgen.PropInstance
import com.openroads.procgen.PropType
import com.openroads.procgen.RoadSpline
import com.openroads.procgen.RoadStructure
import com.openroads.procgen.Vec3
import com.openroads.procgen.WildlifeEntity
import com.openroads.procgen.WildlifeSpawner
import com.openroads.procgen.WildlifeSpecies
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class HudSnapshot(
    val speedKmh: Int,
    val distanceKm: Float,
    val timeHours: Float,
    val structure: String,
    val biomeName: String,
    val weatherName: String,
    val vehicleName: String,
    val cameraName: String,
    val autopilot: Boolean
)

private class GpuMesh(
    val posBuf: FloatBuffer,
    val normBuf: FloatBuffer,
    val colBuf: FloatBuffer,
    val idxBuf: IntBuffer,
    val indexCount: Int
)

private class ChunkRenderData(
    val terrain: GpuMesh,
    val road: GpuMesh,
    val props: List<PropInstance>,
    val dashes: List<Pair<Vec3, Float>>,
    val wildlife: List<WildlifeEntity>
)

class OpenRoadsRenderer(
    private val audioEngine: ProceduralAudioEngine,
    private val onHudUpdate: (HudSnapshot) -> Unit
) : GLSurfaceView.Renderer {

    private val roadSpline = RoadSpline(seed = 2027L)
    private val biomeSystem = BiomeSystem(seed = 2027L, BiomeType.HIGHLAND_MEADOW)
    private val chunkBuilder = ChunkTerrainBuilder(roadSpline, biomeSystem, chunkLength = 72f, lengthSegments = 24, terrainHalfWidth = 88f, crossSegments = 22)
    private val wildlifeSpawner = WildlifeSpawner(roadSpline, biomeSystem)
    private val physics = SuspensionPhysics(roadSpline)
    private val weatherAndTime = WeatherAndTimeController(timeOfDayHours = 16.5f, autoCycle = true)
    private val cameraRig = CameraRig(CameraMode.CHASE)

    private val vehicleState = VehicleState(speedMs = 16f, headlightsOn = true)
    private val chunks = LinkedHashMap<Int, ChunkRenderData>()

    @Volatile var activeVehicle: VehicleType = VehicleType.GT_COUPE
    @Volatile var throttleInput: Float = 0f
    @Volatile var brakeInput: Float = 0f
    @Volatile var steerInput: Float = 0f
    @Volatile var autopilot: Boolean = true
    @Volatile private var rebuildChunksFlag = false

    private var program = 0
    private var uMvp = 0
    private var uModel = 0
    private var uSunDir = 0
    private var uSunColor = 0
    private var uAmbientColor = 0
    private var uFogColor = 0
    private var uFogDensity = 0
    private var uCamPos = 0
    private var uSpecPower = 0
    private var uSpecStrength = 0
    private var uUseSolidColor = 0
    private var uSolidColor = 0

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private lateinit var unitBox: GpuMesh
    private lateinit var unitCone: GpuMesh
    private var lastFrameNanos = 0L
    private var hudAccum = 0f
    private var animTime = 0f

    // Rain / snow particles relative to camera
    private val particleCount = 120
    private val particleOffsets = FloatArray(particleCount * 3) { i ->
        when (i % 3) {
            0 -> ((i * 37 % 100) / 100f - 0.5f) * 38f
            1 -> ((i * 53 % 100) / 100f) * 20f
            else -> ((i * 71 % 100) / 100f - 0.5f) * 38f
        }
    }

    fun cycleBiome() {
        val list = BiomeType.entries
        val next = list[(list.indexOf(biomeSystem.activeBiome) + 1) % list.size]
        biomeSystem.activeBiome = next
        rebuildChunksFlag = true
    }

    fun cycleWeather() {
        val list = WeatherMode.entries
        weatherAndTime.weatherMode = list[(list.indexOf(weatherAndTime.weatherMode) + 1) % list.size]
    }

    fun cycleVehicle() {
        val list = VehicleType.entries
        activeVehicle = list[(list.indexOf(activeVehicle) + 1) % list.size]
    }

    fun cycleCamera() {
        val list = listOf(CameraMode.CHASE, CameraMode.COCKPIT, CameraMode.HOOD)
        cameraRig.mode = list[(list.indexOf(cameraRig.mode) + 1) % list.size]
    }

    fun toggleAutopilot() {
        autopilot = !autopilot
    }

    fun toggleMute(): Boolean {
        audioEngine.muted = !audioEngine.muted
        return audioEngine.muted
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_CULL_FACE)

        program = createProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        uMvp = GLES30.glGetUniformLocation(program, "uMvp")
        uModel = GLES30.glGetUniformLocation(program, "uModel")
        uSunDir = GLES30.glGetUniformLocation(program, "uSunDir")
        uSunColor = GLES30.glGetUniformLocation(program, "uSunColor")
        uAmbientColor = GLES30.glGetUniformLocation(program, "uAmbientColor")
        uFogColor = GLES30.glGetUniformLocation(program, "uFogColor")
        uFogDensity = GLES30.glGetUniformLocation(program, "uFogDensity")
        uCamPos = GLES30.glGetUniformLocation(program, "uCamPos")
        uSpecPower = GLES30.glGetUniformLocation(program, "uSpecPower")
        uSpecStrength = GLES30.glGetUniformLocation(program, "uSpecStrength")
        uUseSolidColor = GLES30.glGetUniformLocation(program, "uUseSolidColor")
        uSolidColor = GLES30.glGetUniformLocation(program, "uSolidColor")

        unitBox = buildUnitBox()
        unitCone = buildUnitCone(8)
        chunks.clear()
        updateChunks()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width.coerceAtLeast(1), height.coerceAtLeast(1))
        val aspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 58f, aspect, 0.3f, 420f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = if (lastFrameNanos == 0L) 1f / 60f else ((now - lastFrameNanos) / 1e9f).coerceIn(0.001f, 0.05f)
        lastFrameNanos = now
        animTime += dt

        if (rebuildChunksFlag) {
            chunks.clear()
            rebuildChunksFlag = false
        }

        val weather = weatherAndTime.weatherMode
        weatherAndTime.update(dt)
        physics.step(
            vehicleState,
            activeVehicle,
            VehicleInput(throttleInput, brakeInput, steerInput, autopilot),
            dt,
            weather.wetness
        )
        updateChunks()

        val sun = weatherAndTime.computeSunState()
        val sky = computeSkyColor(sun, biomeSystem.activeBiome, weather)
        GLES30.glClearColor(sky[0], sky[1], sky[2], 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        val road = roadSpline.sample(vehicleState.s)
        val cam = cameraRig.compute(road, vehicleState, activeVehicle)

        Matrix.setLookAtM(
            viewMatrix, 0,
            cam.eye.x, cam.eye.y, cam.eye.z,
            cam.target.x, cam.target.y, cam.target.z,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES30.glUseProgram(program)

        val sunLen = sqrt(sun.dirX * sun.dirX + sun.dirY * sun.dirY + sun.dirZ * sun.dirZ).coerceAtLeast(0.001f)
        GLES30.glUniform3f(uSunDir, -sun.dirX / sunLen, -sun.dirY / sunLen, -sun.dirZ / sunLen)
        if (sun.isNight) {
            GLES30.glUniform3f(uSunColor, 0.25f, 0.32f, 0.48f)
            GLES30.glUniform3f(uAmbientColor, 0.16f, 0.20f, 0.30f)
        } else {
            GLES30.glUniform3f(uSunColor, 1.0f, 0.94f, 0.84f)
            GLES30.glUniform3f(uAmbientColor, 0.42f, 0.48f, 0.54f)
        }
        GLES30.glUniform3f(uFogColor, sky[0], sky[1], sky[2])
        GLES30.glUniform1f(uFogDensity, biomeSystem.activeBiome.fogDensity * weather.fogScale * 1.15f)
        GLES30.glUniform3f(uCamPos, cam.eye.x, cam.eye.y, cam.eye.z)

        // Draw terrain, road, dashes, props, and subtle wildlife
        val b = biomeSystem.activeBiome
        val treeColor = when (b) {
            BiomeType.AUTUMN_FOREST -> floatArrayOf(0.76f, 0.36f, 0.17f)
            BiomeType.DESERT_CANYON -> floatArrayOf(0.36f, 0.46f, 0.24f)
            BiomeType.ALPINE_PASS -> floatArrayOf(0.15f, 0.28f, 0.22f)
            else -> floatArrayOf(0.19f, 0.38f, 0.20f)
        }

        for (ch in chunks.values) {
            Matrix.setIdentityM(modelMatrix, 0)
            GLES30.glUniform1i(uUseSolidColor, 0)
            GLES30.glUniform1f(uSpecStrength, 0.0f)
            drawMesh(ch.terrain, modelMatrix)

            GLES30.glUniform1f(uSpecPower, 28f)
            GLES30.glUniform1f(uSpecStrength, if (weather == WeatherMode.RAIN) 0.55f else 0.08f)
            drawMesh(ch.road, modelMatrix)

            // Center dashed line
            GLES30.glUniform1i(uUseSolidColor, 1)
            GLES30.glUniform1f(uSpecStrength, 0.0f)
            GLES30.glUniform3f(uSolidColor, 0.94f, 0.80f, 0.36f)
            for ((pos, yaw) in ch.dashes) {
                drawBox(pos.x, pos.y + 0.08f, pos.z, 0.22f, 0.04f, 2.2f, yaw)
            }

            // Props (trees, guardrails, bridge piers, tunnel arches)
            for (p in ch.props) {
                when (p.type) {
                    PropType.TREE_PINE, PropType.TREE_BROADLEAF -> {
                        GLES30.glUniform3f(uSolidColor, 0.35f, 0.24f, 0.16f)
                        drawBox(p.position.x, p.position.y + 1.0f * p.scale, p.position.z, 0.35f * p.scale, 2.0f * p.scale, 0.35f * p.scale, 0f)
                        GLES30.glUniform3f(uSolidColor, treeColor[0], treeColor[1], treeColor[2])
                        drawCone(p.position.x, p.position.y + 2.1f * p.scale, p.position.z, 1.8f * p.scale, 3.6f * p.scale)
                        drawCone(p.position.x, p.position.y + 3.8f * p.scale, p.position.z, 1.3f * p.scale, 2.8f * p.scale)
                    }
                    PropType.GUARDRAIL_POST -> {
                        GLES30.glUniform3f(uSolidColor, 0.72f, 0.76f, 0.82f)
                        drawBox(p.position.x, p.position.y + 0.55f, p.position.z, 0.22f, 1.0f, 0.22f, 0f)
                    }
                    PropType.BRIDGE_PIER -> {
                        GLES30.glUniform3f(uSolidColor, 0.48f, 0.51f, 0.55f)
                        drawBox(p.position.x, p.position.y - 3.5f, p.position.z, 1.4f, 14f, 1.4f, 0f)
                    }
                    PropType.TUNNEL_ARCH -> {
                        GLES30.glUniform3f(uSolidColor, 0.32f, 0.34f, 0.38f)
                        drawBox(p.position.x - 5.9f, p.position.y + 3.0f, p.position.z, 1.2f, 6.2f, 2.0f, 0f)
                        drawBox(p.position.x + 5.9f, p.position.y + 3.0f, p.position.z, 1.2f, 6.2f, 2.0f, 0f)
                        drawBox(p.position.x, p.position.y + 6.4f, p.position.z, 13.0f, 1.4f, 2.2f, 0f)
                    }
                    else -> Unit
                }
            }

            // Subtle solo-world wildlife (zero other cars!)
            for (w in ch.wildlife) {
                wildlifeSpawner.step(w, dt)
                if (w.species == WildlifeSpecies.SOARING_BIRD) {
                    val flap = sin(animTime * 6f + w.phase) * 0.25f
                    GLES30.glUniform3f(uSolidColor, 0.14f, 0.17f, 0.22f)
                    drawBox(w.position.x - 0.55f, w.position.y + flap, w.position.z, 1.0f, 0.08f, 0.25f, 0f)
                    drawBox(w.position.x + 0.55f, w.position.y + flap, w.position.z, 1.0f, 0.08f, 0.25f, 0f)
                } else {
                    val fur = if (w.species == WildlifeSpecies.HIGHLAND_FOX) floatArrayOf(0.76f, 0.38f, 0.17f) else floatArrayOf(0.60f, 0.46f, 0.32f)
                    GLES30.glUniform3f(uSolidColor, fur[0], fur[1], fur[2])
                    drawBox(w.position.x, w.position.y + 0.9f, w.position.z, 0.7f, 0.65f, 1.3f, w.headingOffset)
                    drawBox(w.position.x, w.position.y + 1.5f, w.position.z - 0.6f, 0.35f, 0.35f, 0.4f, w.headingOffset)
                    drawBox(w.position.x - 0.22f, w.position.y + 0.35f, w.position.z, 0.12f, 0.7f, 0.12f, w.headingOffset)
                    drawBox(w.position.x + 0.22f, w.position.y + 0.35f, w.position.z, 0.12f, 0.7f, 0.12f, w.headingOffset)
                }
            }
        }

        // Draw player vehicle (hidden in cockpit mode so view stays clear)
        if (cameraRig.mode != CameraMode.COCKPIT) {
            drawVehicle(road, activeVehicle)
        }

        // Draw rain / snow particles
        if (weather == WeatherMode.RAIN || weather == WeatherMode.SNOW) {
            val isRain = weather == WeatherMode.RAIN
            GLES30.glUniform1i(uUseSolidColor, 1)
            GLES30.glUniform3f(uSolidColor, if (isRain) 0.78f else 0.96f, if (isRain) 0.88f else 0.97f, 1.0f)
            val fall = if (isRain) 28f else 5.5f
            for (i in 0 until particleCount) {
                val base = i * 3
                particleOffsets[base + 1] -= fall * dt
                if (particleOffsets[base + 1] < -1.5f) particleOffsets[base + 1] = 18f
                val px = cam.eye.x + particleOffsets[base]
                val py = cam.eye.y + particleOffsets[base + 1] - 4f
                val pz = cam.eye.z + particleOffsets[base + 2] - 12f
                drawBox(px, py, pz, if (isRain) 0.04f else 0.14f, if (isRain) 0.9f else 0.14f, if (isRain) 0.04f else 0.14f, 0f)
            }
        }

        audioEngine.targetSpeedRatio = (vehicleState.speedKmh / activeVehicle.maxSpeedKmh).coerceIn(0f, 1f)
        audioEngine.targetRainIntensity = if (weather == WeatherMode.RAIN) 1f else 0f

        hudAccum += dt
        if (hudAccum >= 0.08f) {
            hudAccum = 0f
            val structLabel = when (road.structure) {
                RoadStructure.BRIDGE -> "Bridge"
                RoadStructure.TUNNEL -> "Tunnel"
                RoadStructure.NORMAL -> "Open Road"
            }
            onHudUpdate(
                HudSnapshot(
                    speedKmh = vehicleState.speedKmh.toInt(),
                    distanceKm = vehicleState.s / 1000f,
                    timeHours = weatherAndTime.timeOfDayHours,
                    structure = structLabel,
                    biomeName = biomeSystem.activeBiome.displayName,
                    weatherName = weather.displayName,
                    vehicleName = activeVehicle.displayName,
                    cameraName = cameraRig.mode.displayName,
                    autopilot = autopilot
                )
            )
        }
    }

    private fun drawVehicle(road: com.openroads.procgen.RoadSample, spec: VehicleType) {
        val cx = road.center.x + road.right.x * vehicleState.lateralOffset
        val cy = road.center.y
        val cz = road.center.z + road.right.z * vehicleState.lateralOffset
        val yawDeg = (atan2(-road.tangent.x, -road.tangent.z) * 180.0 / PI).toFloat()

        val hex = spec.bodyColorHex
        val r = ((hex shr 16) and 0xFF) / 255f
        val g = ((hex shr 8) and 0xFF) / 255f
        val bl = (hex and 0xFF) / 255f

        val bodyH = if (spec == VehicleType.ALPINE_SUV) 0.72f else 0.50f
        val roofH = when (spec) {
            VehicleType.ALPINE_SUV -> 0.72f
            VehicleType.VINTAGE_ROADSTER -> 0.18f
            else -> 0.44f
        }
        val roofLen = if (spec == VehicleType.ALPINE_SUV) 2.7f else 1.85f

        GLES30.glUniform1i(uUseSolidColor, 1)
        GLES30.glUniform1f(uSpecPower, 36f)
        GLES30.glUniform1f(uSpecStrength, 0.35f)

        // Chassis
        GLES30.glUniform3f(uSolidColor, r, g, bl)
        drawCarPart(cx, cy, cz, yawDeg, 0f, 0.52f + bodyH * 0.5f, 0f, 2.02f, bodyH, 4.4f)
        // Cabin
        drawCarPart(cx, cy, cz, yawDeg, 0f, 0.52f + bodyH + roofH * 0.45f, 0.25f, 1.72f, roofH, roofLen)

        // Wheels
        GLES30.glUniform1f(uSpecStrength, 0.0f)
        GLES30.glUniform3f(uSolidColor, 0.09f, 0.10f, 0.12f)
        for ((wx, wz) in listOf(-1.02f to -1.35f, 1.02f to -1.35f, -1.02f to 1.35f, 1.02f to 1.35f)) {
            drawCarPart(cx, cy, cz, yawDeg, wx, 0.42f, wz, 0.32f, 0.82f, 0.82f)
        }

        // Headlights
        GLES30.glUniform3f(uSolidColor, 1.0f, 0.96f, 0.82f)
        drawCarPart(cx, cy, cz, yawDeg, -0.68f, 0.76f, -2.22f, 0.38f, 0.14f, 0.08f)
        drawCarPart(cx, cy, cz, yawDeg, 0.68f, 0.76f, -2.22f, 0.38f, 0.14f, 0.08f)

        // Brake taillights
        val brakeGlow = if (brakeInput > 0.1f) 1.0f else 0.65f
        GLES30.glUniform3f(uSolidColor, brakeGlow, 0.10f, 0.10f)
        drawCarPart(cx, cy, cz, yawDeg, 0f, 0.78f, 2.22f, 1.76f, 0.14f, 0.08f)
    }

    private fun drawCarPart(cx: Float, cy: Float, cz: Float, yawDeg: Float, lx: Float, ly: Float, lz: Float, sx: Float, sy: Float, sz: Float) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, cx, cy, cz)
        Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, (vehicleState.bodyPitch * 180.0 / PI).toFloat(), 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, (vehicleState.bodyRoll * 180.0 / PI).toFloat(), 0f, 0f, 1f)
        Matrix.translateM(modelMatrix, 0, lx, ly, lz)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        drawMesh(unitBox, modelMatrix)
    }

    private fun drawBox(x: Float, y: Float, z: Float, sx: Float, sy: Float, sz: Float, yawRad: Float) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        if (yawRad != 0f) Matrix.rotateM(modelMatrix, 0, (yawRad * 180.0 / PI).toFloat(), 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        drawMesh(unitBox, modelMatrix)
    }

    private fun drawCone(x: Float, y: Float, z: Float, radius: Float, height: Float) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.scaleM(modelMatrix, 0, radius, height, radius)
        drawMesh(unitCone, modelMatrix)
    }

    private fun drawMesh(mesh: GpuMesh, model: FloatArray) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, model, 0)
        GLES30.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(uModel, 1, false, model, 0)

        mesh.posBuf.position(0)
        mesh.normBuf.position(0)
        mesh.colBuf.position(0)
        mesh.idxBuf.position(0)

        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 0, mesh.posBuf)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 0, mesh.normBuf)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 3, GLES30.GL_FLOAT, false, 0, mesh.colBuf)

        GLES30.glDrawElements(GLES30.GL_TRIANGLES, mesh.indexCount, GLES30.GL_UNSIGNED_INT, mesh.idxBuf)
    }

    private fun updateChunks() {
        val cur = (vehicleState.s / chunkBuilder.chunkLength).toInt()
        for (i in (cur - 1)..(cur + 5)) {
            if (!chunks.containsKey(i)) {
                val c = chunkBuilder.buildChunk(i)
                val terrainGpu = uploadMeshWithComputedNormals(c.terrainMesh)
                val roadGpu = uploadMeshWithComputedNormals(c.roadMesh)
                val dashes = mutableListOf<Pair<Vec3, Float>>()
                var s = c.startS
                while (s < c.endS) {
                    val rs = roadSpline.sample(s)
                    dashes += rs.center to atan2(-rs.tangent.x, -rs.tangent.z)
                    s += 8f
                }
                val wildlife = wildlifeSpawner.spawnForChunk(i)
                chunks[i] = ChunkRenderData(terrainGpu, roadGpu, c.props, dashes, wildlife)
            }
        }
        val iter = chunks.entries.iterator()
        while (iter.hasNext()) {
            val k = iter.next().key
            if (k < cur - 2 || k > cur + 6) iter.remove()
        }
    }

    private fun uploadMeshWithComputedNormals(mesh: MeshData): GpuMesh {
        val norms = FloatArray(mesh.positions.size)
        val p = mesh.positions
        val idx = mesh.indices
        var i = 0
        while (i < idx.size) {
            val a = idx[i] * 3
            val b = idx[i + 1] * 3
            val c = idx[i + 2] * 3
            val e1x = p[b] - p[a]; val e1y = p[b + 1] - p[a + 1]; val e1z = p[b + 2] - p[a + 2]
            val e2x = p[c] - p[a]; val e2y = p[c + 1] - p[a + 1]; val e2z = p[c + 2] - p[a + 2]
            var nx = e1y * e2z - e1z * e2y
            var ny = e1z * e2x - e1x * e2z
            var nz = e1x * e2y - e1y * e2x
            if (ny < 0f) { nx = -nx; ny = -ny; nz = -nz }
            norms[a] += nx; norms[a + 1] += ny; norms[a + 2] += nz
            norms[b] += nx; norms[b + 1] += ny; norms[b + 2] += nz
            norms[c] += nx; norms[c + 1] += ny; norms[c + 2] += nz
            i += 3
        }
        var v = 0
        while (v < norms.size) {
            val len = sqrt(norms[v] * norms[v] + norms[v + 1] * norms[v + 1] + norms[v + 2] * norms[v + 2])
            if (len > 1e-5f) {
                norms[v] /= len; norms[v + 1] /= len; norms[v + 2] /= len
            } else {
                norms[v] = 0f; norms[v + 1] = 1f; norms[v + 2] = 0f
            }
            v += 3
        }
        return GpuMesh(toFloatBuffer(p), toFloatBuffer(norms), toFloatBuffer(mesh.colors), toIntBuffer(idx), idx.size)
    }

    private fun computeSkyColor(sun: SunState, biome: BiomeType, weather: WeatherMode): FloatArray {
        val hex = biome.skyHorizonHex
        var r = ((hex shr 16) and 0xFF) / 255f
        var g = ((hex shr 8) and 0xFF) / 255f
        var b = (hex and 0xFF) / 255f
        if (sun.isNight) {
            r = 0.05f; g = 0.08f; b = 0.14f
        } else {
            val warm = (1f - (-sun.dirY).coerceIn(0f, 1f)) * 0.45f
            r = (r + warm * 0.35f).coerceAtMost(1f)
            g = (g + warm * 0.06f).coerceAtMost(1f)
            b = (b - warm * 0.18f).coerceAtLeast(0.15f)
        }
        if (weather == WeatherMode.RAIN || weather == WeatherMode.SNOW) {
            r = r * 0.68f + 0.22f
            g = g * 0.68f + 0.24f
            b = b * 0.68f + 0.28f
        }
        return floatArrayOf(r, g, b)
    }

    private fun buildUnitBox(): GpuMesh {
        val p = floatArrayOf(
            -0.5f, -0.5f,  0.5f,  0.5f, -0.5f,  0.5f,  0.5f,  0.5f,  0.5f, -0.5f,  0.5f,  0.5f,
            -0.5f, -0.5f, -0.5f, -0.5f,  0.5f, -0.5f,  0.5f,  0.5f, -0.5f,  0.5f, -0.5f, -0.5f,
            -0.5f,  0.5f, -0.5f, -0.5f,  0.5f,  0.5f,  0.5f,  0.5f,  0.5f,  0.5f,  0.5f, -0.5f,
            -0.5f, -0.5f, -0.5f,  0.5f, -0.5f, -0.5f,  0.5f, -0.5f,  0.5f, -0.5f, -0.5f,  0.5f,
             0.5f, -0.5f, -0.5f,  0.5f,  0.5f, -0.5f,  0.5f,  0.5f,  0.5f,  0.5f, -0.5f,  0.5f,
            -0.5f, -0.5f, -0.5f, -0.5f, -0.5f,  0.5f, -0.5f,  0.5f,  0.5f, -0.5f,  0.5f, -0.5f
        )
        val n = floatArrayOf(
            0f,0f,1f, 0f,0f,1f, 0f,0f,1f, 0f,0f,1f,
            0f,0f,-1f, 0f,0f,-1f, 0f,0f,-1f, 0f,0f,-1f,
            0f,1f,0f, 0f,1f,0f, 0f,1f,0f, 0f,1f,0f,
            0f,-1f,0f, 0f,-1f,0f, 0f,-1f,0f, 0f,-1f,0f,
            1f,0f,0f, 1f,0f,0f, 1f,0f,0f, 1f,0f,0f,
            -1f,0f,0f, -1f,0f,0f, -1f,0f,0f, -1f,0f,0f
        )
        val c = FloatArray(p.size) { 1f }
        val idx = intArrayOf(
            0,1,2, 0,2,3,  4,5,6, 4,6,7,  8,9,10, 8,10,11,
            12,13,14, 12,14,15,  16,17,18, 16,18,19,  20,21,22, 20,22,23
        )
        return GpuMesh(toFloatBuffer(p), toFloatBuffer(n), toFloatBuffer(c), toIntBuffer(idx), idx.size)
    }

    private fun buildUnitCone(segments: Int): GpuMesh {
        val pos = mutableListOf<Float>()
        val norm = mutableListOf<Float>()
        val col = mutableListOf<Float>()
        val idx = mutableListOf<Int>()
        // Apex at index 0
        pos.addAll(listOf(0f, 1f, 0f)); norm.addAll(listOf(0f, 1f, 0f)); col.addAll(listOf(1f, 1f, 1f))
        for (i in 0 until segments) {
            val a = (i.toFloat() / segments) * (2f * PI.toFloat())
            val x = cos(a); val z = sin(a)
            pos.addAll(listOf(x, 0f, z))
            norm.addAll(listOf(x * 0.8f, 0.55f, z * 0.8f))
            col.addAll(listOf(1f, 1f, 1f))
            val cur = i + 1
            val next = if (i + 1 == segments) 1 else i + 2
            idx.addAll(listOf(0, cur, next))
        }
        return GpuMesh(toFloatBuffer(pos.toFloatArray()), toFloatBuffer(norm.toFloatArray()), toFloatBuffer(col.toFloatArray()), toIntBuffer(idx.toIntArray()), idx.size)
    }

    private fun toFloatBuffer(arr: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(arr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(arr); position(0)
        }

    private fun toIntBuffer(arr: IntArray): IntBuffer =
        ByteBuffer.allocateDirect(arr.size * 4).order(ByteOrder.nativeOrder()).asIntBuffer().apply {
            put(arr); position(0)
        }

    private fun createProgram(vs: String, fs: String): Int {
        val v = compileShader(GLES30.GL_VERTEX_SHADER, vs)
        val f = compileShader(GLES30.GL_FRAGMENT_SHADER, fs)
        return GLES30.glCreateProgram().also { prog ->
            GLES30.glAttachShader(prog, v)
            GLES30.glAttachShader(prog, f)
            GLES30.glLinkProgram(prog)
        }
    }

    private fun compileShader(type: Int, src: String): Int =
        GLES30.glCreateShader(type).also { s ->
            GLES30.glShaderSource(s, src)
            GLES30.glCompileShader(s)
        }

    companion object {
        private const val VERTEX_SHADER = """#version 300 es
            layout(location = 0) in vec3 aPos;
            layout(location = 1) in vec3 aNorm;
            layout(location = 2) in vec3 aCol;
            uniform mat4 uMvp;
            uniform mat4 uModel;
            out vec3 vWorldPos;
            out vec3 vNorm;
            out vec3 vCol;
            void main() {
                vec4 wp = uModel * vec4(aPos, 1.0);
                vWorldPos = wp.xyz;
                vNorm = normalize(mat3(uModel) * aNorm);
                vCol = aCol;
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """

        private const val FRAGMENT_SHADER = """#version 300 es
            precision mediump float;
            in vec3 vWorldPos;
            in vec3 vNorm;
            in vec3 vCol;
            uniform vec3 uSunDir;
            uniform vec3 uSunColor;
            uniform vec3 uAmbientColor;
            uniform vec3 uFogColor;
            uniform float uFogDensity;
            uniform vec3 uCamPos;
            uniform float uSpecPower;
            uniform float uSpecStrength;
            uniform int uUseSolidColor;
            uniform vec3 uSolidColor;
            out vec4 fragColor;
            void main() {
                vec3 base = uUseSolidColor == 1 ? uSolidColor : vCol;
                vec3 N = normalize(vNorm);
                vec3 L = normalize(uSunDir);
                vec3 V = normalize(uCamPos - vWorldPos);
                vec3 H = normalize(L + V);
                float diff = max(dot(N, L), 0.0);
                float spec = uSpecStrength > 0.0 ? pow(max(dot(N, H), 0.0), uSpecPower) * uSpecStrength : 0.0;
                vec3 lit = base * (uAmbientColor + uSunColor * diff) + uSunColor * spec;
                float dist = length(vWorldPos - uCamPos);
                float fogFactor = clamp(1.0 - exp(-pow(dist * uFogDensity, 2.0)), 0.0, 1.0);
                vec3 finalCol = mix(lit, uFogColor, fogFactor);
                fragColor = vec4(finalCol, 1.0);
            }
        """
    }
}
