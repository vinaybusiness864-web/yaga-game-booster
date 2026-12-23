package com.yaga.gamebooster

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Choreographer
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView

/**
 * Floating FPS counter. Measures display vsync frame callbacks of this process,
 * which tracks the panel refresh rate. It is an ESTIMATE of display smoothness,
 * not Roblox's internal FPS (Android does not expose another app's frame stats
 * to normal apps). Labeled honestly in the overlay itself.
 */
class OverlayService : Service() {
    private var wm: WindowManager? = null
    private var view: TextView? = null
    private var frames = 0
    private var lastTime = 0L
    private var running = true

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            frames++
            if (lastTime == 0L) lastTime = frameTimeNanos
            val elapsedMs = (frameTimeNanos - lastTime) / 1_000_000
            if (elapsedMs >= 500) {
                val fps = (frames * 1000f / elapsedMs).toInt()
                val hz = try { display?.refreshRate?.toInt() ?: 60 } catch (e: Exception) { 60 }
                view?.text = "⚡ FPS ~$fps  •  ${hz}Hz\n(display estimate)"
                frames = 0
                lastTime = frameTimeNanos
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val tv = TextView(this).apply {
            text = "⚡ FPS …"
            setTextColor(Color.parseColor("#FFD700"))
            textSize = 13f
            setPadding(28, 16, 28, 16)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CC0A0A0F"))
                cornerRadius = 28f
                setStroke(2, Color.parseColor("#D4AF37"))
            }
        }
        val type = if (Build.VERSION.SDK_INT >= 26)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24; y = 120
        }
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var downAt = 0L
        tv.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX; downY = ev.rawY
                    startX = params.x; startY = params.y
                    downAt = System.currentTimeMillis(); true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (ev.rawX - downX).toInt()
                    params.y = startY + (ev.rawY - downY).toInt()
                    wm?.updateViewLayout(tv, params); true
                }
                MotionEvent.ACTION_UP -> {
                    if (System.currentTimeMillis() - downAt > 700) stopSelf() // long-press band
                    true
                }
                else -> false
            }
        }
        view = tv
        wm?.addView(tv, params)
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    override fun onDestroy() {
        running = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        view?.let { try { wm?.removeView(it) } catch (e: Exception) {} }
        view = null
        super.onDestroy()
    }
}
