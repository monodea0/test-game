package com.openroads.app

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private lateinit var glView: GLSurfaceView
    private lateinit var renderer: OpenRoadsRenderer
    private val audioEngine = ProceduralAudioEngine()

    private lateinit var speedText: TextView
    private lateinit var metaText: TextView
    private lateinit var btnAuto: Button
    private lateinit var btnCam: Button
    private lateinit var btnBiome: Button
    private lateinit var btnWeather: Button
    private lateinit var btnCar: Button
    private lateinit var btnAudio: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = FrameLayout(this)
        glView = GLSurfaceView(this).apply {
            setEGLContextClientVersion(3)
            renderer = OpenRoadsRenderer(audioEngine) { snap ->
                runOnUiThread { updateHud(snap) }
            }
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
        root.addView(glView, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        // Top HUD pills
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(24, 24, 24, 12)
        }
        btnAuto = makePill("Auto: ON") {
            renderer.toggleAutopilot()
        }
        btnCam = makePill("Chase") {
            renderer.cycleCamera()
        }
        btnBiome = makePill("Meadow") {
            renderer.cycleBiome()
        }
        btnWeather = makePill("Clear") {
            renderer.cycleWeather()
        }
        btnCar = makePill("GT Coupe") {
            renderer.cycleVehicle()
        }
        btnAudio = makePill("Mute") {
            val muted = renderer.toggleMute()
            btnAudio.text = if (muted) "Muted" else "Sound"
        }
        listOf(btnAuto, btnCam, btnBiome, btnWeather, btnCar, btnAudio).forEach {
            topBar.addView(it, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = 10 })
        }
        root.addView(topBar, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP
        ))

        // Bottom left speedometer
        val speedCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = pillBg(0x990D1520.toInt())
            setPadding(30, 18, 30, 18)
        }
        speedText = TextView(this).apply {
            text = "0 km/h"
            textSize = 24f
            setTextColor(Color.WHITE)
        }
        metaText = TextView(this).apply {
            text = "0.0 km · 16:30 · Open Road"
            textSize = 12f
            setTextColor(0xFFD0DAE5.toInt())
        }
        speedCard.addView(speedText)
        speedCard.addView(metaText)
        root.addView(speedCard, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.START
        ).apply { setMargins(28, 0, 0, 28) })

        // Bottom right touch controls
        val touchBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        touchBar.addView(makeHoldBtn("◀") { down ->
            renderer.steerInput = if (down) -1f else 0f
            if (down) renderer.autopilot = false
        })
        touchBar.addView(makeHoldBtn("▼") { down ->
            renderer.brakeInput = if (down) 1f else 0f
        })
        touchBar.addView(makeHoldBtn("▲") { down ->
            renderer.throttleInput = if (down) 1f else 0f
            if (down) renderer.autopilot = false
        })
        touchBar.addView(makeHoldBtn("▶") { down ->
            renderer.steerInput = if (down) 1f else 0f
            if (down) renderer.autopilot = false
        })
        root.addView(touchBar, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.END
        ).apply { setMargins(0, 0, 28, 28) })

        setContentView(root)
    }

    private fun updateHud(s: HudSnapshot) {
        val hh = s.timeHours.toInt() % 24
        val mm = ((s.timeHours - s.timeHours.toInt()) * 60f).toInt()
        speedText.text = "${s.speedKmh} km/h"
        metaText.text = String.format(Locale.US, "%.1f km · %02d:%02d · %s", s.distanceKm, hh, mm, s.structure)
        btnAuto.text = if (s.autopilot) "Auto: ON" else "Auto: OFF"
        btnCam.text = s.cameraName
        btnBiome.text = s.biomeName.substringBefore(" ")
        btnWeather.text = s.weatherName
        btnCar.text = s.vehicleName
    }

    private fun makePill(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 11f
        setTextColor(Color.WHITE)
        background = pillBg(0xAA101824.toInt())
        setPadding(24, 10, 24, 10)
        setOnClickListener { onClick() }
    }

    private fun makeHoldBtn(symbol: String, onHold: (Boolean) -> Unit): Button = Button(this).apply {
        text = symbol
        textSize = 18f
        setTextColor(Color.WHITE)
        background = pillBg(0xAA101824.toInt())
        layoutParams = LinearLayout.LayoutParams(124, 124).apply { marginStart = 12 }
        setOnTouchListener { v: View, ev: MotionEvent ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> { onHold(true); v.alpha = 0.65f; true }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { onHold(false); v.alpha = 1f; true }
                else -> false
            }
        }
    }

    private fun pillBg(color: Int): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        cornerRadius = 26f
        setStroke(2, 0x33FFFFFF)
    }

    override fun onResume() {
        super.onResume()
        glView.onResume()
        audioEngine.start()
    }

    override fun onPause() {
        super.onPause()
        glView.onPause()
        audioEngine.stop()
    }
}
