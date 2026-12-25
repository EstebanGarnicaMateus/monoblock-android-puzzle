package com.studio.monoblock.core.audio

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Síntesis procedural de efectos de sonido 16-bit PCM WAV en cacheDir/sfx/
 * para no depender de binarios externos y mantener el APK ultraligero.
 */
object ProceduralSoundSynth {
    private const val SAMPLE_RATE = 44100

    data class SoundFiles(
        val place: File,
        val wool: File,
        val marble: File,
        val slime: File,
        val gameOver: File,
        val victory: File
    )

    fun ensureGenerated(context: Context): SoundFiles {
        val dir = File(context.cacheDir, "sfx_v1").apply { mkdirs() }
        val place = File(dir, "place.wav").also { if (!it.exists()) writeWav(it, synthPlace()) }
        val wool = File(dir, "wool.wav").also { if (!it.exists()) writeWav(it, synthWool()) }
        val marble = File(dir, "marble.wav").also { if (!it.exists()) writeWav(it, synthMarble()) }
        val slime = File(dir, "slime.wav").also { if (!it.exists()) writeWav(it, synthSlime()) }
        val gameOver = File(dir, "gameover.wav").also { if (!it.exists()) writeWav(it, synthGameOver()) }
        val victory = File(dir, "victory.wav").also { if (!it.exists()) writeWav(it, synthVictory()) }
        return SoundFiles(place, wool, marble, slime, gameOver, victory)
    }

    private fun synthPlace(): ShortArray {
        val n = (SAMPLE_RATE * 0.085).toInt()
        return ShortArray(n) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val freq = 180.0 * exp(-t * 14.0) + 85.0
            val env = exp(-t * 42.0) * (1.0 - exp(-t * 900.0))
            val sample = sin(2.0 * PI * freq * t) * env * 0.55
            (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    /** Lana: tono cálido tipo marimba / fieltro suave (C4 = 261.63 Hz). */
    private fun synthWool(): ShortArray {
        val n = (SAMPLE_RATE * 0.34).toInt()
        return ShortArray(n) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val f0 = 261.63
            val env = exp(-t * 7.5) * (1.0 - exp(-t * 320.0))
            val s = (0.72 * sin(2.0 * PI * f0 * t) + 0.22 * sin(2.0 * PI * f0 * 2.0 * t)) * env * 0.65
            (s * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    /** Mármol: campana mineral nítida con sobretonos armónicos ligeros (C4 base). */
    private fun synthMarble(): ShortArray {
        val n = (SAMPLE_RATE * 0.38).toInt()
        return ShortArray(n) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val f0 = 261.63
            val env1 = exp(-t * 6.5) * (1.0 - exp(-t * 900.0))
            val env2 = exp(-t * 14.0)
            val s = (0.58 * sin(2.0 * PI * f0 * t) * env1 +
                0.28 * sin(2.0 * PI * f0 * 2.76 * t) * env2 +
                0.14 * sin(2.0 * PI * f0 * 4.07 * t) * env2) * 0.62
            (s * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    /** Gelatina: "pop" resonante ascendente orgánico (barrido de frecuencia C4). */
    private fun synthSlime(): ShortArray {
        val n = (SAMPLE_RATE * 0.28).toInt()
        var phase = 0.0
        return ShortArray(n) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val f = 220.0 + 180.0 * (1.0 - exp(-t * 18.0))
            phase += 2.0 * PI * f / SAMPLE_RATE
            val env = exp(-t * 9.5) * (1.0 - exp(-t * 500.0))
            val s = (0.80 * sin(phase) + 0.16 * sin(phase * 2.0)) * env * 0.62
            (s * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun synthGameOver(): ShortArray {
        val n = (SAMPLE_RATE * 0.45).toInt()
        return ShortArray(n) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val f = 240.0 * exp(-t * 2.1)
            val env = exp(-t * 4.2) * (1.0 - exp(-t * 200.0))
            val s = sin(2.0 * PI * f * t) * env * 0.45
            (s * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun synthVictory(): ShortArray {
        val notes = doubleArrayOf(523.25, 659.25, 783.99, 1046.50) // C5 E5 G5 C6
        val noteLen = (SAMPLE_RATE * 0.11).toInt()
        val total = noteLen * notes.size + (SAMPLE_RATE * 0.28).toInt()
        val out = ShortArray(total)
        for ((idx, freq) in notes.withIndex()) {
            val start = idx * noteLen
            val dur = total - start
            for (j in 0 until dur) {
                val t = j.toDouble() / SAMPLE_RATE
                val env = exp(-t * 6.5) * (1.0 - exp(-t * 500.0))
                val v = sin(2.0 * PI * freq * t) * env * 0.35
                val prev = out[start + j] / 32768.0
                val mixed = (prev + v).coerceIn(-0.98, 0.98)
                out[start + j] = (mixed * Short.MAX_VALUE).toInt().toShort()
            }
        }
        return out
    }

    private fun writeWav(file: File, pcm: ShortArray) {
        val byteDataLen = pcm.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + byteDataLen)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1) // AudioFormat PCM
            putShort(1) // Mono
            putInt(SAMPLE_RATE)
            putInt(SAMPLE_RATE * 2) // ByteRate
            putShort(2) // BlockAlign
            putShort(16) // BitsPerSample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(byteDataLen)
        }
        val dataBuf = ByteBuffer.allocate(byteDataLen).order(ByteOrder.LITTLE_ENDIAN)
        for (s in pcm) dataBuf.putShort(s)
        FileOutputStream(file).use { out ->
            out.write(header.array())
            out.write(dataBuf.array())
        }
    }
}
