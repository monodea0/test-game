package com.openroads.app

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.sin

/**
 * Low-latency procedural synthesizer for engine drone, wind rush, and rain noise.
 * Runs purely in memory with zero external audio assets.
 */
class ProceduralAudioEngine {
    private var track: AudioTrack? = null
    @Volatile private var running = false
    @Volatile var targetSpeedRatio = 0f
    @Volatile var targetRainIntensity = 0f
    @Volatile var muted = false

    fun start() {
        if (running) return
        val sampleRate = 22050
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf.coerceAtLeast(2048))
            .build()
        running = true
        track?.play()

        Thread {
            val buf = ShortArray(512)
            var phase = 0.0
            var noiseState = 1234567
            while (running) {
                val freq = 48.0 + targetSpeedRatio * 105.0
                val step = (2.0 * PI * freq) / sampleRate
                for (i in buf.indices) {
                    phase += step
                    // Simple LCG noise for wind / rain ambience
                    noiseState = noiseState * 1103515245 + 12345
                    val white = ((noiseState shr 16) and 0x7FFF) / 16384.0 - 1.0
                    val engine = (sin(phase) * 0.55 + sin(phase * 2.0) * 0.25) * (0.12 + targetSpeedRatio * 0.16)
                    val ambient = white * (0.04 * targetSpeedRatio + 0.10 * targetRainIntensity)
                    val sample = if (muted) 0.0 else (engine + ambient).coerceIn(-0.9, 0.9)
                    buf[i] = (sample * Short.MAX_VALUE).toInt().toShort()
                }
                track?.write(buf, 0, buf.size)
            }
        }.apply { isDaemon = true; start() }
    }

    fun stop() {
        running = false
        track?.stop()
        track?.release()
        track = null
    }
}
