package com.yaga.gamebooster

import kotlin.math.PI
import kotlin.math.sin

enum class VoiceEffect(val label: String, val pitch: Float, val robot: Boolean = false,
                       val echo: Boolean = false, val radio: Boolean = false, val alien: Boolean = false,
                       val tremolo: Boolean = false) {
    NORMAL("Normal", 1.0f),
    BABY("Baby 👶", 1.9f),
    GIRL("Girl ✨", 1.45f),
    DEEP("Deep 🔥", 0.65f),
    HORROR("Horror 👹", 0.55f, echo = true),
    ROBOT("Robot 🤖", 0.85f, robot = true),
    CHIPMUNK("Chipmunk 🐿", 2.2f),
    RADIO("Radio 📻", 1.0f, radio = true),
    ALIEN("Alien 👽", 1.3f, echo = true, alien = true),
    BRIGHT("Bright 🌟", 1.25f),
    // Generic style presets (kisi asli celebrity ki copy NAHI, sirf style)
    DEEP_HERO("Deep Hero 🦸", 0.78f, echo = true),
    VILLAIN("Villain 😈", 0.52f, echo = true),
    ANNOUNCER("Announcer 🎤", 0.88f, radio = true),
    ANIME_HERO("Anime Hero ⚔", 1.35f),
    RADIO_RJ("Radio RJ 🎙", 0.96f, radio = true),
    OLD_MAN("Old Man 👴", 0.72f, tremolo = true)
}

object AudioFx {
    const val SAMPLE_RATE = 44100

    /** Pitch shift by resampling (duration changes). Robot = ring modulation. Horror adds echo. */
    fun process(input: ShortArray, effect: VoiceEffect, phaseStart: Double = 0.0): ShortArray {
        if (input.isEmpty()) return input
        var data = if (effect.pitch != 1.0f) resample(input, effect.pitch) else input.copyOf()
        if (effect.robot) data = ringMod(data, 50.0, phaseStart)
        if (effect.alien) data = ringMod(data, 120.0, phaseStart)
        if (effect.radio) data = radioFilter(data)
        if (effect.tremolo) data = tremolo(data, phaseStart)
        if (effect.echo) data = addEcho(data, SAMPLE_RATE / 4, 0.45f)
        return data
    }

    private fun resample(input: ShortArray, pitch: Float): ShortArray {
        val outLen = (input.size / pitch).toInt().coerceAtLeast(1)
        val out = ShortArray(outLen)
        for (i in 0 until outLen) {
            val pos = i * pitch
            val idx = pos.toInt()
            val frac = pos - idx
            val a = input[idx.coerceIn(0, input.size - 1)].toFloat()
            val b = input[(idx + 1).coerceIn(0, input.size - 1)].toFloat()
            out[i] = (a + (b - a) * frac).toInt().coerceIn(-32768, 32767).toShort()
        }
        return out
    }

    fun ringMod(input: ShortArray, freqHz: Double, phaseStart: Double): ShortArray {
        val out = ShortArray(input.size)
        for (i in input.indices) {
            val t = (phaseStart + i) / SAMPLE_RATE
            val carrier = sin(2 * PI * freqHz * t)
            out[i] = (input[i] * carrier).toInt().coerceIn(-32768, 32767).toShort()
        }
        return out
    }

    private fun addEcho(input: ShortArray, delaySamples: Int, mix: Float): ShortArray {
        val out = ShortArray(input.size + delaySamples)
        for (i in input.indices) {
            out[i] = (out[i] + input[i]).coerceIn(-32768, 32767).toShort()
            val e = i + delaySamples
            out[e] = (out[e] + input[i] * mix).toInt().coerceIn(-32768, 32767).toShort()
        }
        return out
    }

    /** Radio/walkie-talkie: band-limit (high+low pass) + halki distortion + crackle-free. */
    private fun radioFilter(input: ShortArray): ShortArray {
        val out = ShortArray(input.size)
        var lp = 0f; var prevIn = 0f; var hp = 0f
        for (i in input.indices) {
            val x = input[i].toFloat()
            hp = 0.92f * (hp + x - prevIn); prevIn = x      // high-pass ~ bass hatao
            lp += 0.35f * (hp - lp)                          // low-pass ~ treble hatao
            var y = lp * 1.6f
            y = y.coerceIn(-14000f, 14000f)                  // halki clipping = radio feel
            out[i] = y.toInt().coerceIn(-32768, 32767).toShort()
        }
        return out
    }

    /** Buddhe wali kaanpti awaaz: 6Hz amplitude tremolo. */
    private fun tremolo(input: ShortArray, phaseStart: Double): ShortArray {
        val out = ShortArray(input.size)
        for (i in input.indices) {
            val t = (phaseStart + i) / SAMPLE_RATE
            val mod = 0.72 + 0.28 * sin(2 * PI * 6.0 * t)
            out[i] = (input[i] * mod).toInt().coerceIn(-32768, 32767).toShort()
        }
        return out
    }

    fun toWavBytes(pcm: ShortArray): ByteArray {
        val dataSize = pcm.size * 2
        val out = ByteArray(44 + dataSize)
        fun putStr(off: Int, s: String) { s.toByteArray(Charsets.US_ASCII).copyInto(out, off) }
        fun putInt(off: Int, v: Int) { for (i in 0..3) out[off + i] = (v shr (8 * i)).toByte() }
        fun putShort(off: Int, v: Int) { for (i in 0..1) out[off + i] = (v shr (8 * i)).toByte() }
        putStr(0, "RIFF"); putInt(4, 36 + dataSize); putStr(8, "WAVE")
        putStr(12, "fmt "); putInt(16, 16); putShort(20, 1); putShort(22, 1)
        putInt(24, SAMPLE_RATE); putInt(28, SAMPLE_RATE * 2); putShort(32, 2); putShort(34, 16)
        putStr(36, "data"); putInt(40, dataSize)
        for (i in pcm.indices) {
            out[44 + i * 2] = (pcm[i].toInt() and 0xFF).toByte()
            out[44 + i * 2 + 1] = ((pcm[i].toInt() shr 8) and 0xFF).toByte()
        }
        return out
    }
}
