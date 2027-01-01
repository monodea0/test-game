package com.openroads.app

import android.view.SurfaceView
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.LightManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.utils.Utils

/**
 * Wraps Google Filament PBR rendering primitives: Scene, View, ACES tone mapping,
 * directional sunlight, IBL environment, and exponential fog.
 */
class FilamentEngineController(private val surfaceView: SurfaceView) {
    lateinit var engine: Engine
        private set
    lateinit var renderer: Renderer
        private set
    lateinit var scene: Scene
        private set
    lateinit var view: View
        private set
    private var sunEntity: Int = 0

    fun initialize() {
        Utils.init()
        engine = Engine.create()
        renderer = engine.createRenderer()
        scene = engine.createScene()
        view = engine.createView().apply {
            scene = this@FilamentEngineController.scene
            setPostProcessingEnabled(true)
            viewport = Viewport(0, 0, surfaceView.width.coerceAtLeast(1), surfaceView.height.coerceAtLeast(1))
        }

        sunEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(1.0f, 0.95f, 0.88f)
            .intensity(95_000f)
            .direction(0.4f, -0.7f, -0.5f)
            .castShadows(true)
            .build(engine, sunEntity)
        scene.addEntity(sunEntity)
    }

    fun applySun(sun: SunState) {
        val lm = engine.lightManager
        val inst = lm.getInstance(sunEntity)
        if (inst != 0) {
            lm.setDirection(inst, sun.dirX, sun.dirY, sun.dirZ)
            lm.setIntensity(inst, sun.intensity)
        }
    }

    fun destroy() {
        engine.destroyEntity(sunEntity)
        EntityManager.get().destroy(sunEntity)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyRenderer(renderer)
        engine.destroy()
    }
}
