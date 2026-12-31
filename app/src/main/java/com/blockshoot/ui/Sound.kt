package com.blockshoot.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.blockshoot.core.Sfx
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Random
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Effects are synthesised into the cache at start, so the game ships no audio files. */
class Sound(context: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(10)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build()).build()
    private val ids = HashMap<Sfx, Int>()
    var volume = 0.7f

    init {
        for (sfx in Sfx.values()) {
            val file = File(context.cacheDir, "sfx_${sfx.name}.wav")
            file.writeBytes(wav(synth(sfx)))
            ids[sfx] = pool.load(file.path, 1)
        }
    }

    fun play(sfx: Sfx) {
        val id = ids[sfx] ?: return
        pool.play(id, volume, volume, 1, 0, 1f)
    }

    fun release() = pool.release()

    private fun synth(sfx: Sfx): FloatArray {
        val random = Random(sfx.ordinal.toLong())
        fun make(seconds: Float, f: (Float) -> Float) = FloatArray((seconds * RATE).toInt()) { f(it / RATE.toFloat()) }
        fun noise() = random.nextFloat() * 2f - 1f
        fun tone(hz: Float, t: Float) = sin(2f * PI.toFloat() * hz * t)
        return when (sfx) {
            Sfx.SHOT -> make(0.18f) { (noise() * 0.7f + tone(110f, it) * 0.4f) * exp(-it * 28f) }
            Sfx.HEAVY_SHOT -> make(0.4f) { (noise() * 0.7f + tone(65f, it) * 0.6f) * exp(-it * 11f) }
            Sfx.RELOAD -> make(0.3f) { if (it < 0.04f || it in 0.2f..0.25f) noise() * 0.35f else 0f }
            Sfx.HIT -> make(0.07f) { tone(1500f, it) * 0.5f * exp(-it * 40f) }
            Sfx.KILL -> make(0.25f) { tone(if (it < 0.1f) 660f else 990f, it) * 0.4f * exp(-it * 6f) }
            Sfx.BEEP -> make(0.1f) { tone(1900f, it) * 0.3f }
            Sfx.BOOM -> make(0.9f) { (noise() * 0.6f + tone(45f, it) * 0.7f) * exp(-it * 4f) }
            Sfx.FLASH -> make(0.7f) { tone(3200f, it) * 0.3f * exp(-it * 4f) }
            Sfx.KNIFE -> make(0.15f) { noise() * 0.25f * sin(PI.toFloat() * it / 0.15f) }
        }
    }

    private fun wav(samples: FloatArray): ByteArray {
        val size = samples.size * 2
        val b = ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray())
        b.putInt(16).putShort(1).putShort(1).putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
        b.put("data".toByteArray()).putInt(size)
        for (s in samples) b.putShort((s.coerceIn(-1f, 1f) * 32000).toInt().toShort())
        return b.array()
    }

    private companion object { const val RATE = 22050 }
}
