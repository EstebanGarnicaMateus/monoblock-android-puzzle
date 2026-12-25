package com.studio.monoblock.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.studio.monoblock.core.materials.MaterialType
import kotlin.math.pow

/**
 * Gestor de audio reactivo al combo (escala pentatónica mayor siempre consonante)
 * y háptica sutil diferenciada por material.
 */
class ComboAudioHapticsEngine(context: Context) {
    private val appContext = context.applicationContext
    private val pentatonicSemitones = intArrayOf(0, 2, 4, 7, 9, 12, 14, 16, 19, 21, 24)

    private val soundPool = SoundPool.Builder()
        .setMaxStreams(8)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val vibrator: Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }.getOrNull()

    private var placeId = 0
    private var gameOverId = 0
    private var victoryId = 0
    private val materialSampleIds = mutableMapOf<MaterialType, Int>()
    private var lastHoverCellKey = -1

    @Volatile
    private var initialized = false

    fun initializeAsync() {
        if (initialized) return
        Thread {
            runCatching {
                val files = ProceduralSoundSynth.ensureGenerated(appContext)
                placeId = soundPool.load(files.place.absolutePath, 1)
                materialSampleIds[MaterialType.WOOL] = soundPool.load(files.wool.absolutePath, 1)
                materialSampleIds[MaterialType.MARBLE] = soundPool.load(files.marble.absolutePath, 1)
                materialSampleIds[MaterialType.SLIME] = soundPool.load(files.slime.absolutePath, 1)
                gameOverId = soundPool.load(files.gameOver.absolutePath, 1)
                victoryId = soundPool.load(files.victory.absolutePath, 1)
                initialized = true
            }
        }.start()
    }

    fun onHoverCellChanged(row: Int, col: Int, hapticsEnabled: Boolean) {
        val key = row * 8 + col
        if (key == lastHoverCellKey) return
        lastHoverCellKey = key
        if (!hapticsEnabled) return

        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val effect = VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.22f)
                    .compose()
                v.vibrate(effect)
            }
        }
    }

    fun resetHover() {
        lastHoverCellKey = -1
    }

    fun onPiecePlaced(soundEnabled: Boolean, hapticsEnabled: Boolean) {
        if (soundEnabled && placeId != 0) {
            soundPool.play(placeId, 0.7f, 0.7f, 1, 0, 1.0f)
        }
        if (hapticsEnabled) {
            val v = vibrator ?: return
            if (!v.hasVibrator()) return
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    v.vibrate(
                        VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.42f)
                            .compose()
                    )
                } else {
                    v.vibrate(VibrationEffect.createOneShot(12L, 64))
                }
            }
        }
    }

    fun onClearLines(
        material: MaterialType,
        comboStreak: Int,
        linesCleared: Int,
        soundEnabled: Boolean,
        hapticsEnabled: Boolean
    ) {
        if (soundEnabled) {
            val sampleId = materialSampleIds[material] ?: placeId
            if (sampleId != 0) {
                val noteIdx = (comboStreak - 1).coerceIn(0, pentatonicSemitones.lastIndex)
                val semitones = pentatonicSemitones[noteIdx]
                val rate = 2.0.pow(semitones / 12.0).toFloat().coerceIn(0.5f, 2.0f)
                soundPool.play(sampleId, 0.85f, 0.85f, 2, 0, rate)

                // Armónico de quinta justa (+7 semitonos) en limpiezas multilínea
                if (linesCleared >= 2) {
                    val fifthRate = (rate * 1.4983f).coerceAtMost(2.0f)
                    soundPool.play(sampleId, 0.50f, 0.50f, 1, 0, fifthRate)
                }
            }
        }
        if (hapticsEnabled) {
            playMaterialHaptic(material, linesCleared)
        }
    }

    fun onGameOver(soundEnabled: Boolean, hapticsEnabled: Boolean) {
        if (soundEnabled && gameOverId != 0) {
            soundPool.play(gameOverId, 0.75f, 0.75f, 2, 0, 1.0f)
        }
        if (hapticsEnabled) {
            vibrator?.takeIf { it.hasVibrator() }?.let {
                runCatching { it.vibrate(VibrationEffect.createOneShot(60L, 120)) }
            }
        }
    }

    fun onVictory(soundEnabled: Boolean, hapticsEnabled: Boolean) {
        if (soundEnabled && victoryId != 0) {
            soundPool.play(victoryId, 0.85f, 0.85f, 3, 0, 1.0f)
        }
        if (hapticsEnabled) {
            val v = vibrator ?: return
            if (!v.hasVibrator()) return
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    v.vibrate(
                        VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.75f, 0)
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.9f, 90)
                            .compose()
                    )
                } else {
                    v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 25, 45, 40), -1))
                }
            }
        }
    }

    private fun playMaterialHaptic(material: MaterialType, linesCleared: Int) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                v.vibrate(VibrationEffect.createOneShot(20L, 95))
                return
            }
            val intensity = (0.45f + linesCleared * 0.12f).coerceAtMost(1.0f)
            val comp = VibrationEffect.startComposition()
            when (material) {
                MaterialType.WOOL -> comp
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, intensity, 0)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, intensity * 0.7f, 45)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, intensity * 0.4f, 45)
                MaterialType.MARBLE -> comp
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, intensity, 0)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, intensity * 0.6f, 35)
                MaterialType.SLIME -> comp
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, intensity * 0.85f, 0)
            }
            v.vibrate(comp.compose())
        }
    }

    fun release() {
        runCatching { soundPool.release() }
    }
}
