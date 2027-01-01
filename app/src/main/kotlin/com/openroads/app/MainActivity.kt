package com.openroads.app

import android.os.Bundle
import android.view.Choreographer
import android.view.SurfaceView
import androidx.appcompat.app.AppCompatActivity
import com.openroads.physics.SuspensionPhysics
import com.openroads.physics.VehicleInput
import com.openroads.physics.VehicleState
import com.openroads.physics.VehicleType
import com.openroads.procgen.BiomeSystem
import com.openroads.procgen.BiomeType
import com.openroads.procgen.ChunkTerrainBuilder
import com.openroads.procgen.RoadSpline
import com.openroads.procgen.WildlifeSpawner

class MainActivity : AppCompatActivity(), Choreographer.FrameCallback {
    private lateinit var surfaceView: SurfaceView
    private lateinit var filamentController: FilamentEngineController
    private val audioEngine = ProceduralAudioEngine()

    private val roadSpline = RoadSpline(seed = 2027L)
    private val biomeSystem = BiomeSystem(seed = 2027L, BiomeType.HIGHLAND_MEADOW)
    private val chunkBuilder = ChunkTerrainBuilder(roadSpline, biomeSystem)
    private val wildlifeSpawner = WildlifeSpawner(roadSpline, biomeSystem)
    private val physics = SuspensionPhysics(roadSpline)
    private val weatherAndTime = WeatherAndTimeController()
    private val cameraRig = CameraRig()

    private var activeVehicle = VehicleType.GT_COUPE
    private val vehicleState = VehicleState(headlightsOn = true)
    private var currentInput = VehicleInput(autopilot = true)
    private var lastFrameNanos = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        surfaceView = SurfaceView(this)
        setContentView(surfaceView)

        filamentController = FilamentEngineController(surfaceView)
        filamentController.initialize()
        // Pre-warm first chunks & wildlife (solo world, no other vehicles)
        for (i in 0..3) {
            chunkBuilder.buildChunk(i)
            wildlifeSpawner.spawnForChunk(i)
        }
    }

    override fun onResume() {
        super.onResume()
        lastFrameNanos = 0L
        audioEngine.start()
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun onPause() {
        super.onPause()
        Choreographer.getInstance().removeFrameCallback(this)
        audioEngine.stop()
    }

    override fun onDestroy() {
        super.onDestroy()
        filamentController.destroy()
    }

    override fun doFrame(frameTimeNanos: Long) {
        val dt = if (lastFrameNanos == 0L) 1f / 60f else ((frameTimeNanos - lastFrameNanos) / 1e9f).coerceIn(0.001f, 0.05f)
        lastFrameNanos = frameTimeNanos

        weatherAndTime.update(dt)
        physics.step(vehicleState, activeVehicle, currentInput, dt, weatherAndTime.weatherMode.wetness)
        filamentController.applySun(weatherAndTime.computeSunState())

        val road = roadSpline.sample(vehicleState.s)
        cameraRig.compute(road, vehicleState, activeVehicle)

        audioEngine.targetSpeedRatio = (vehicleState.speedKmh / activeVehicle.maxSpeedKmh).coerceIn(0f, 1f)
        audioEngine.targetRainIntensity = if (weatherAndTime.weatherMode == WeatherMode.RAIN) 1f else 0f

        Choreographer.getInstance().postFrameCallback(this)
    }
}
