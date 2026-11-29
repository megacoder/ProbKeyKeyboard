package com.probkey.ime.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import com.probkey.ime.model.KeySoundStyle
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Low-latency classical typing sound synthesizer & player.
 * Generates authentic mechanical typewriter and crisp tactile click WAV samples
 * in app cache (zero external audio dependencies) and plays them via [SoundPool].
 */
class KeySoundPlayer(context: Context) {

    enum class SoundKind { STANDARD, SPACE, BACKSPACE, ENTER }

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(6)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val typewriterIds = HashMap<SoundKind, Int>()
    private val clickIds = HashMap<SoundKind, Int>()
    private var released = false

    init {
        prepareSynthesizedSounds()
    }

    private fun prepareSynthesizedSounds() {
        val dir = File(appContext.cacheDir, "probkey_sfx").apply { mkdirs() }

        // Classical mechanical typewriter sounds (metallic strike + woody body resonance)
        loadSample(dir, "tw_std.wav", typewriterIds, SoundKind.STANDARD) {
            synthesizeTypewriterStrike(durationMs = 42, bodyHz = 360.0, clackHz = 2150.0, decay = 95.0, bell = false)
        }
        loadSample(dir, "tw_space.wav", typewriterIds, SoundKind.SPACE) {
            synthesizeTypewriterStrike(durationMs = 52, bodyHz = 210.0, clackHz = 1350.0, decay = 78.0, bell = false)
        }
        loadSample(dir, "tw_back.wav", typewriterIds, SoundKind.BACKSPACE) {
            synthesizeTypewriterStrike(durationMs = 34, bodyHz = 480.0, clackHz = 2650.0, decay = 115.0, bell = false)
        }
        loadSample(dir, "tw_enter.wav", typewriterIds, SoundKind.ENTER) {
            synthesizeTypewriterStrike(durationMs = 150, bodyHz = 240.0, clackHz = 1600.0, decay = 32.0, bell = true)
        }

        // Crisp tactile click sounds (shorter, cleaner modern mechanical switch click)
        loadSample(dir, "ck_std.wav", clickIds, SoundKind.STANDARD) {
            synthesizeCrispClick(durationMs = 20, freqHz = 1850.0, decay = 210.0)
        }
        loadSample(dir, "ck_space.wav", clickIds, SoundKind.SPACE) {
            synthesizeCrispClick(durationMs = 26, freqHz = 1100.0, decay = 165.0)
        }
        loadSample(dir, "ck_back.wav", clickIds, SoundKind.BACKSPACE) {
            synthesizeCrispClick(durationMs = 18, freqHz = 2300.0, decay = 230.0)
        }
        loadSample(dir, "ck_enter.wav", clickIds, SoundKind.ENTER) {
            synthesizeCrispClick(durationMs = 30, freqHz = 1420.0, decay = 150.0)
        }
    }

    private fun loadSample(
        dir: File,
        filename: String,
        targetMap: MutableMap<SoundKind, Int>,
        kind: SoundKind,
        generator: () -> ByteArray
    ) {
        try {
            val file = File(dir, filename)
            if (!file.exists() || file.length() < 64L) {
                FileOutputStream(file).use { it.write(generator()) }
            }
            val id = soundPool.load(file.absolutePath, 1)
            if (id > 0) {
                targetMap[kind] = id
            }
        } catch (_: Exception) {
            // Gracefully fall back to system sound effect if file/soundpool fails
        }
    }

    fun play(style: KeySoundStyle, kind: SoundKind) {
        if (released || style == KeySoundStyle.OFF) return
        when (style) {
            KeySoundStyle.OFF -> Unit
            KeySoundStyle.SYSTEM -> playSystemEffect(kind)
            KeySoundStyle.TYPEWRITER -> {
                val id = typewriterIds[kind]
                if (id != null && id > 0) {
                    // Slight natural pitch variation on standard keys for authentic typewriter realism
                    val rate = if (kind == SoundKind.STANDARD) {
                        0.96f + Random.nextFloat() * 0.08f
                    } else {
                        1.0f
                    }
                    soundPool.play(id, 0.72f, 0.72f, 1, 0, rate)
                } else {
                    playSystemEffect(kind)
                }
            }
            KeySoundStyle.CLASSIC_CLICK -> {
                val id = clickIds[kind]
                if (id != null && id > 0) {
                    val rate = if (kind == SoundKind.STANDARD) {
                        0.97f + Random.nextFloat() * 0.06f
                    } else {
                        1.0f
                    }
                    soundPool.play(id, 0.65f, 0.65f, 1, 0, rate)
                } else {
                    playSystemEffect(kind)
                }
            }
        }
    }

    private fun playSystemEffect(kind: SoundKind) {
        val effect = when (kind) {
            SoundKind.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
            SoundKind.BACKSPACE -> AudioManager.FX_KEYPRESS_DELETE
            SoundKind.ENTER -> AudioManager.FX_KEYPRESS_RETURN
            SoundKind.STANDARD -> AudioManager.FX_KEYPRESS_STANDARD
        }
        audioManager?.playSoundEffect(effect, -1f)
    }

    fun release() {
        if (!released) {
            released = true
            soundPool.release()
        }
    }

    private fun synthesizeTypewriterStrike(
        durationMs: Int,
        bodyHz: Double,
        clackHz: Double,
        decay: Double,
        bell: Boolean
    ): ByteArray {
        val sampleCount = (SAMPLE_RATE * durationMs) / 1000
        val pcm = ShortArray(sampleCount)
        val rng = Random(bodyHz.toInt() * 31 + durationMs)
        var prevNoise = 0.0

        for (i in 0 until sampleCount) {
            val t = i.toDouble() / SAMPLE_RATE
            val white = rng.nextDouble(-1.0, 1.0)
            // High-pass transient for sharp metal hammer strike
            val sharpNoise = white - 0.65 * prevNoise
            prevNoise = white

            val attackEnv = exp(-t * 280.0)
            val bodyEnv = exp(-t * decay)
            val strike = sharpNoise * attackEnv * 0.72
            val metal = sin(2.0 * PI * clackHz * t) * exp(-t * 190.0) * 0.38
            val body = sin(2.0 * PI * bodyHz * t) * bodyEnv * 0.42
            // Subtle secondary mechanical rebound at ~11ms
            val rebound = if (t > 0.011) {
                sin(2.0 * PI * (bodyHz * 1.45) * (t - 0.011)) * exp(-(t - 0.011) * 160.0) * 0.24
            } else {
                0.0
            }
            // Classic carriage return bell overtone on Enter
            val bellTone = if (bell && t > 0.018) {
                val tb = t - 0.018
                (sin(2.0 * PI * 2640.0 * tb) * 0.28 + sin(2.0 * PI * 5280.0 * tb) * 0.10) * exp(-tb * 22.0)
            } else {
                0.0
            }

            val sample = (strike + metal + body + rebound + bellTone).coerceIn(-0.98, 0.98)
            pcm[i] = (sample * Short.MAX_VALUE).toInt().toShort()
        }
        return encodeWav(pcm)
    }

    private fun synthesizeCrispClick(durationMs: Int, freqHz: Double, decay: Double): ByteArray {
        val sampleCount = (SAMPLE_RATE * durationMs) / 1000
        val pcm = ShortArray(sampleCount)
        val rng = Random(freqHz.toInt() * 17 + durationMs)

        for (i in 0 until sampleCount) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * decay)
            val noise = rng.nextDouble(-1.0, 1.0) * exp(-t * 420.0) * 0.55
            val tone = sin(2.0 * PI * freqHz * t) * env * 0.55
            val sub = sin(2.0 * PI * (freqHz * 0.35) * t) * exp(-t * (decay * 0.7)) * 0.25
            val sample = (noise + tone + sub).coerceIn(-0.98, 0.98)
            pcm[i] = (sample * Short.MAX_VALUE).toInt().toShort()
        }
        return encodeWav(pcm)
    }

    private fun encodeWav(pcm: ShortArray): ByteArray {
        val dataBytes = pcm.size * 2
        val out = ByteArrayOutputStream(44 + dataBytes)
        fun writeAscii(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))
        fun writeIntLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
            out.write((v shr 16) and 0xFF)
            out.write((v shr 24) and 0xFF)
        }
        fun writeShortLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
        }

        writeAscii("RIFF")
        writeIntLE(36 + dataBytes)
        writeAscii("WAVE")
        writeAscii("fmt ")
        writeIntLE(16) // PCM chunk size
        writeShortLE(1) // PCM format
        writeShortLE(1) // Mono
        writeIntLE(SAMPLE_RATE)
        writeIntLE(SAMPLE_RATE * 2)
        writeShortLE(2) // Block align
        writeShortLE(16) // Bits per sample
        writeAscii("data")
        writeIntLE(dataBytes)
        for (sample in pcm) {
            writeShortLE(sample.toInt())
        }
        return out.toByteArray()
    }

    companion object {
        private const val SAMPLE_RATE = 44100
    }
}
