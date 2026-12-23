package com.yaga.gamebooster

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Floating soundboard usable while Roblox is open.
 * HONEST LIMIT: sounds play through the SPEAKER and Roblox's mic picks them up
 * (speaker-to-mic jugaad). This is NOT mic injection — Android does not allow
 * a normal app to inject audio into another app's microphone.
 */
class SoundboardService : Service() {
    private var wm: WindowManager? = null
    private var panel: LinearLayout? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E60A0A0F")); cornerRadius = dp(18).toFloat()
                setStroke(dp(1), Color.parseColor("#D4AF37"))
            }
            setPadding(dp(10), dp(8), dp(10), dp(10))
        }
        val header = TextView(this).apply {
            text = "👑 YAGA Soundboard  ✕"
            setTextColor(Color.parseColor("#FFD700")); textSize = 13f
            gravity = Gravity.CENTER; setPadding(0, dp(2), 0, dp(2))
        }
        root.addView(header)
        root.addView(TextView(this).apply {
            text = "speaker se bajega, mic pakdega"
            setTextColor(Color.parseColor("#9A958A")); textSize = 10f; gravity = Gravity.CENTER
        })

        fun btn(label: String, action: () -> Unit) = Button(this).apply {
            text = label; textSize = 12f; isAllCaps = false
            setTextColor(Color.parseColor("#FFD700"))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E1E2A")); cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.parseColor("#5A4A1A"))
            }
            setPadding(dp(6), dp(4), dp(6), dp(4))
            setOnClickListener { action() }
        }
        fun row(vararg buttons: Button) {
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            buttons.forEach { r.addView(it, LinearLayout.LayoutParams(0, -2, 1f).apply {
                marginStart = dp(2); marginEnd = dp(2); topMargin = dp(6)
            }) }
            root.addView(r)
        }
        row(
            btn("📯 Horn") { playSynth(airHorn()) },
            btn("🥁 Drum") { playSynth(drum()) },
            btn("🔔 Bell") { playSynth(bell()) }
        )
        row(
            btn("🔫 Laser") { playSynth(laser()) },
            btn("🌀 Boing") { playSynth(boing()) },
            btn("👏 Clap") { playSynth(clap()) }
        )
        row(
            btn("🎙 Meri Voice") { playLastVoice() },
            btn("😂 Laugh") { playSynth(laugh()) }
        )

        val type = if (Build.VERSION.SDK_INT >= 26)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(
            dp(240), WindowManager.LayoutParams.WRAP_CONTENT, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = dp(8); y = dp(140) }

        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        header.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX; downY = ev.rawY
                    startX = params.x; startY = params.y; moved = false; true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - downX).toInt(); val dy = (ev.rawY - downY).toInt()
                    if (kotlin.math.abs(dx) + kotlin.math.abs(dy) > dp(8)) moved = true
                    params.x = startX - dx; params.y = startY + dy
                    wm?.updateViewLayout(root, params); true
                }
                MotionEvent.ACTION_UP -> { if (!moved) stopSelf(); true }
                else -> false
            }
        }
        panel = root
        wm?.addView(root, params)
    }

    override fun onDestroy() {
        panel?.let { try { wm?.removeView(it) } catch (e: Exception) {} }
        panel = null
        super.onDestroy()
    }

    // ---- playback ----
    private fun playPcm(pcm: ShortArray) {
        thread {
            try {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(AudioFormat.Builder()
                        .setSampleRate(AudioFx.SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(maxOf(pcm.size * 2, 4096))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                track.play()
                track.write(pcm, 0, pcm.size)
                Thread.sleep(pcm.size * 1000L / AudioFx.SAMPLE_RATE + 150)
                try { track.stop() } catch (e: Exception) {}
                track.release()
            } catch (e: Exception) {}
        }
    }

    private fun playSynth(pcm: ShortArray) = playPcm(pcm)

    private fun playLastVoice() {
        thread {
            try {
                val f = File(filesDir, "last_voice.pcm")
                if (!f.exists() || f.length() < 2) {
                    // chhota beep = pehle app mein record karo
                    playPcm(tone(880.0, 0.18, 0.5)); return@thread
                }
                val bytes = f.readBytes()
                val pcm = ShortArray(bytes.size / 2)
                for (i in pcm.indices) {
                    pcm[i] = ((bytes[i * 2].toInt() and 0xFF) or
                        ((bytes[i * 2 + 1].toInt()) shl 8)).toShort()
                }
                playPcm(pcm)
            } catch (e: Exception) {}
        }
    }

    // ---- synth effects (sab code se bane, koi file nahi) ----
    private fun tone(freq: Double, seconds: Double, vol: Double): ShortArray {
        val n = (AudioFx.SAMPLE_RATE * seconds).toInt()
        return ShortArray(n) { i ->
            val env = exp(-3.0 * i / n)
            (sin(2 * PI * freq * i / AudioFx.SAMPLE_RATE) * vol * env * 32767)
                .toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    private fun airHorn(): ShortArray {
        val n = AudioFx.SAMPLE_RATE * 7 / 10
        return ShortArray(n) { i ->
            val t = i.toDouble() / AudioFx.SAMPLE_RATE
            val env = minOf(1.0, i / 800.0) * exp(-1.2 * t)
            val v = sin(2 * PI * 466.0 * t) + 0.7 * sin(2 * PI * 622.0 * t) +
                0.4 * sin(2 * PI * 932.0 * t)
            (v / 2.1 * 0.9 * env * 32767).toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    private fun drum(): ShortArray {
        val parts = listOf(0.0 to 120.0, 0.22 to 90.0, 0.44 to 150.0)
        val n = AudioFx.SAMPLE_RATE * 8 / 10
        val out = ShortArray(n)
        for ((start, freq) in parts) {
            val s = (start * AudioFx.SAMPLE_RATE).toInt()
            for (i in s until n) {
                val t = (i - s).toDouble() / AudioFx.SAMPLE_RATE
                val f = freq * exp(-6 * t) + 45
                val v = sin(2 * PI * f * t) * exp(-9 * t) * 0.95
                out[i] = (out[i] + v * 32767).toInt().coerceIn(-32768, 32767).toShort()
            }
        }
        return out
    }

    private fun bell(): ShortArray {
        val n = AudioFx.SAMPLE_RATE
        return ShortArray(n) { i ->
            val t = i.toDouble() / AudioFx.SAMPLE_RATE
            val v = (sin(2 * PI * 1568.0 * t) + 0.5 * sin(2 * PI * 2093.0 * t) +
                0.25 * sin(2 * PI * 3136.0 * t)) / 1.75 * exp(-3.5 * t)
            (v * 0.8 * 32767).toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    private fun laser(): ShortArray {
        val n = AudioFx.SAMPLE_RATE / 2
        var phase = 0.0
        return ShortArray(n) { i ->
            val frac = i.toDouble() / n
            val freq = 1800.0 * exp(-3.2 * frac) + 120
            phase += 2 * PI * freq / AudioFx.SAMPLE_RATE
            (sin(phase) * 0.7 * (1 - frac) * 32767).toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    private fun boing(): ShortArray {
        val n = AudioFx.SAMPLE_RATE * 6 / 10
        var phase = 0.0
        return ShortArray(n) { i ->
            val t = i.toDouble() / AudioFx.SAMPLE_RATE
            val freq = 220 + 180 * sin(2 * PI * 7 * t) * exp(-2.5 * t)
            phase += 2 * PI * freq / AudioFx.SAMPLE_RATE
            (sin(phase) * 0.8 * exp(-2.0 * t) * 32767).toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    private fun clap(): ShortArray {
        val n = AudioFx.SAMPLE_RATE * 7 / 10
        val out = ShortArray(n)
        val rnd = java.util.Random(42)
        for (burst in listOf(0.0, 0.13, 0.26, 0.42)) {
            val s = (burst * AudioFx.SAMPLE_RATE).toInt()
            for (i in s until minOf(n, s + AudioFx.SAMPLE_RATE / 8)) {
                val t = (i - s).toDouble() / AudioFx.SAMPLE_RATE
                val v = (rnd.nextDouble() * 2 - 1) * exp(-28 * t) * 0.85
                out[i] = (out[i] + v * 32767).toInt().coerceIn(-32768, 32767).toShort()
            }
        }
        return out
    }

    private fun laugh(): ShortArray {
        // "ha ha ha" jaisi synth hasi — pitch girte hue chhote bursts
        val n = AudioFx.SAMPLE_RATE
        val out = ShortArray(n)
        var burstStart = 0.0
        var baseFreq = 520.0
        while (burstStart < 0.85) {
            val s = (burstStart * AudioFx.SAMPLE_RATE).toInt()
            val len = AudioFx.SAMPLE_RATE / 7
            for (i in 0 until len) {
                val idx = s + i
                if (idx >= n) break
                val t = i.toDouble() / AudioFx.SAMPLE_RATE
                val freq = baseFreq * exp(-4 * t)
                val v = (sin(2 * PI * freq * t) + 0.4 * sin(4 * PI * freq * t)) / 1.4 *
                    sin(PI * i / len) * 0.75
                out[idx] = (out[idx] + v * 32767).toInt().coerceIn(-32768, 32767).toShort()
            }
            burstStart += 0.17; baseFreq *= 0.92
        }
        return out
    }
}
