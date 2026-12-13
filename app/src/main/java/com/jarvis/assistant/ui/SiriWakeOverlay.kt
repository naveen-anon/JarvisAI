package com.jarvis.assistant.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Siri-style activation card shown when "Hey Jarvis" is detected while the app is
 * not in front. It is deliberately non-interactive: the underlying app keeps its
 * focus, while a floating orb + status caption visualises listening/thinking/
 * speaking until the command finishes.
 *
 * Requires the "Display over other apps" permission. When the permission is not
 * granted (or JARVIS is already in the foreground, where the home orb does the
 * same job) the overlay stays out of the way.
 */
object SiriWakeOverlay {

    private val main = Handler(Looper.getMainLooper())

    @Volatile
    private var view: OrbView? = null

    @Volatile
    private var appVisible = false

    @Volatile
    private var listenerAttached = false

    private val hudListener = object : HudController.Listener {
        override fun onHudState(state: HudState) {
            main.post {
                val v = view ?: return@post
                v.setHudState(state)
                when (state) {
                    HudState.DONE -> main.postDelayed({
                        if (view === v && v.hudState == HudState.DONE) hideNow()
                    }, 1600L)
                    HudState.IDLE -> main.postDelayed({
                        if (view === v && v.hudState == HudState.IDLE) hideNow()
                    }, 900L)
                    else -> Unit
                }
            }
        }
    }

    /** Called by MainActivity so the in-app Siri orb is not duplicated by an overlay. */
    fun setAppVisible(visible: Boolean) {
        appVisible = visible
        if (visible) main.post { hideNow() }
    }

    /** True while the main JARVIS screen is visible, where background-launch rules are relaxed. */
    fun isAppVisible(): Boolean = appVisible

    fun show(context: Context) {
        main.post {
            val app = context.applicationContext
            if (appVisible) return@post
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(app)) {
                return@post
            }

            val existing = view
            if (existing != null) {
                existing.setHudState(HudState.LISTENING)
                existing.bringToFront()
                return@post
            }

            try {
                val wm = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                val v = OrbView(app)
                val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }
                val lp = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    type,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                        WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                    PixelFormat.TRANSLUCENT
                )
                lp.gravity = Gravity.TOP or Gravity.START

                // Cross-window blur gives the same "frosted behind" feel as Siri on
                // Android 12+. It is best-effort: devices/OEMs may ignore it.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    try {
                        lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                        lp.blurBehindRadius = 52
                    } catch (_: Throwable) {
                    }
                }

                wm.addView(v, lp)
                view = v
                if (!listenerAttached) {
                    HudController.addListener(hudListener)
                    listenerAttached = true
                }
                v.setHudState(HudState.LISTENING)
                if (ValueAnimator.areAnimatorsEnabled()) {
                    v.alpha = 0f
                    v.animate().alpha(1f).setDuration(180L).start()
                } else {
                    v.alpha = 1f
                }
            } catch (_: Exception) {
                view = null
            }
        }
    }

    fun hide() {
        main.post { hideNow() }
    }

    /** True while the floating orb is on screen (used to close it after TTS). */
    fun isShowing(): Boolean = view != null

    private fun hideNow() {
        val v = view ?: return
        view = null
        if (listenerAttached) {
            try { HudController.removeListener(hudListener) } catch (_: Exception) {}
            listenerAttached = false
        }
        // Respect "Remove animations": skip the fade and detach immediately.
        if (!ValueAnimator.areAnimatorsEnabled()) {
            removeView(v)
            return
        }
        try {
            v.animate().cancel()
            v.animate().alpha(0f).setDuration(160L).setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    removeView(v)
                }
            }).start()
        } catch (_: Exception) {
            removeView(v)
        }
        // Safety net in case the animation listener never fires.
        main.postDelayed({ removeView(v) }, 500L)
    }

    private fun removeView(v: View) {
        if (v.parent == null) return
        try {
            val wm = v.context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            wm.removeView(v)
        } catch (_: Exception) {
        }
    }

    /* ───────────── Siri orb ───────────── */

    private class OrbView(context: Context) : View(context) {

        var hudState: HudState = HudState.IDLE
            private set

        private var time = 0f
        private var spin = 0f
        private val animationsEnabled = ValueAnimator.areAnimatorsEnabled()
        private val density = resources.displayMetrics.density
        private val scaledDensity = resources.displayMetrics.scaledDensity

        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            color = 0xF2FFFFFF.toInt()
            textSize = 18f * scaledDensity
        }
        private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            color = 0x8CFFFFFF.toInt()
            textSize = 11f * scaledDensity
        }

        init {
            setBackgroundColor(Color.TRANSPARENT)
        }

        fun setHudState(state: HudState) {
            hudState = state
            invalidate()
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            time = 0f
            spin = 0f
            postInvalidateOnAnimation()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (width == 0 || height == 0) return
            if (animationsEnabled) {
                time += 0.045f
                spin = (spin + 0.85f) % 360f
            }

            val w = width.toFloat()
            val h = height.toFloat()
            val cx = w / 2f
            val cy = h * 0.68f
            val r = min(w * 0.30f, h * 0.135f).coerceAtLeast(72f * density)
            val palette = paletteFor(hudState)
            val active = hudState == HudState.LISTENING || hudState == HudState.SPEAKING
            val thinking = hudState == HudState.THINKING || hudState == HudState.EXECUTING

            drawScrim(canvas, w, h)
            drawHalo(canvas, cx, cy, r, palette)
            drawOrb(canvas, cx, cy, r, palette)
            drawReactiveRing(canvas, cx, cy, r, palette, active)
            drawThinkingDots(canvas, cx, cy, r, thinking)
            drawCaption(canvas, cx, cy, r)
            drawHint(canvas, cx, cy, r)

            if (animationsEnabled && isAttachedToWindow) postInvalidateOnAnimation()
        }

        private fun drawScrim(canvas: Canvas, w: Float, h: Float) {
            fill.shader = LinearGradient(
                0f, 0f, 0f, h,
                intArrayOf(0x7305060B.toInt(), 0xA605060B.toInt(), 0xE605060B.toInt()),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, fill)
            fill.shader = null
        }

        private fun drawHalo(canvas: Canvas, cx: Float, cy: Float, r: Float, p: Palette) {
            fill.shader = RadialGradient(
                cx, cy, r * 2.15f,
                intArrayOf(
                    withAlpha(p.glow, 0.18f),
                    withAlpha(p.b, 0.08f),
                    0x00000000
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, r * 2.15f, fill)
            fill.shader = null
        }

        private fun drawOrb(canvas: Canvas, cx: Float, cy: Float, r: Float, p: Palette) {
            canvas.save()
            canvas.rotate(spin, cx, cy)

            val blobs = listOf(
                Triple(p.a, 0f, 0.62f),
                Triple(p.b, 120f, 0.56f),
                Triple(p.c, 240f, 0.52f)
            )
            blobs.forEach { (color, deg, rf) ->
                val rad = Math.toRadians(deg.toDouble())
                val ox = cx + cos(rad).toFloat() * r * 0.18f
                val oy = cy + sin(rad).toFloat() * r * 0.18f
                val breathe = 0.94f + 0.06f * sin(time * 0.9f + deg)
                fill.shader = RadialGradient(
                    ox, oy, r * rf * breathe,
                    intArrayOf(withAlpha(color, 0.96f), withAlpha(color, 0.42f), 0x00000000),
                    null,
                    Shader.TileMode.CLAMP
                )
                canvas.drawCircle(ox, oy, r * rf * breathe, fill)
            }
            canvas.restore()

            // Bright Siri core.
            fill.shader = RadialGradient(
                cx, cy, r * 0.38f,
                intArrayOf(0xFFFFFFFF.toInt(), withAlpha(p.a, 0.55f), 0x00000000),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, r * 0.38f, fill)

            // Glass rim.
            stroke.shader = null
            stroke.color = 0x2EFFFFFF
            stroke.strokeWidth = 1.1f * density
            canvas.drawCircle(cx, cy, r * 0.92f, stroke)
        }

        private fun drawReactiveRing(
            canvas: Canvas,
            cx: Float,
            cy: Float,
            r: Float,
            p: Palette,
            active: Boolean
        ) {
            if (!active) return
            val n = 52
            stroke.strokeWidth = 2.1f * density
            stroke.color = withAlpha(p.a, 0.95f)
            for (i in 0 until n) {
                val angle = (i.toFloat() / n) * 2f * Math.PI.toFloat() + spin * (Math.PI.toFloat() / 180f) * 0.35f
                val amp = 0.5f + 0.5f * sin(i * 0.52f + time * 4.4f)
                val inner = r * 1.02f
                val outer = r * (1.06f + 0.17f * amp)
                stroke.color = withAlpha(if (i % 3 == 0) p.c else p.a, 0.35f + 0.6f * amp)
                canvas.drawLine(
                    cx + cos(angle) * inner, cy + sin(angle) * inner,
                    cx + cos(angle) * outer, cy + sin(angle) * outer,
                    stroke
                )
            }
        }

        private fun drawThinkingDots(
            canvas: Canvas,
            cx: Float,
            cy: Float,
            r: Float,
            thinking: Boolean
        ) {
            if (!thinking) return
            fill.shader = null
            fill.color = 0xF2FFFFFF.toInt()
            for (i in 0 until 3) {
                val angle = spin * (Math.PI.toFloat() / 180f) * 2f + i * (2f * Math.PI.toFloat() / 3f)
                val rad = 3.1f * density
                canvas.drawCircle(
                    cx + cos(angle) * r * 1.10f,
                    cy + sin(angle) * r * 1.10f,
                    rad,
                    fill
                )
            }
        }

        private fun drawCaption(canvas: Canvas, cx: Float, cy: Float, r: Float) {
            val label = when (hudState) {
                HudState.LISTENING -> "Listening…"
                HudState.THINKING, HudState.EXECUTING -> "Thinking…"
                HudState.SPEAKING -> "Speaking…"
                HudState.DONE -> "Done"
                HudState.ERROR -> "Couldn't catch that"
                HudState.IDLE -> "Standing by"
            }
            canvas.drawText(label, cx, cy + r * 1.48f, textPaint)
        }

        private fun drawHint(canvas: Canvas, cx: Float, cy: Float, r: Float) {
            val hint = when (hudState) {
                HudState.LISTENING -> "Hey JARVIS"
                HudState.THINKING, HudState.EXECUTING -> "Processing"
                HudState.SPEAKING -> "Responding"
                else -> ""
            }
            if (hint.isNotEmpty()) {
                canvas.drawText(hint, cx, cy + r * 1.48f + 22f * scaledDensity, hintPaint)
            }
        }

        private fun withAlpha(color: Int, alpha: Float): Int = Color.argb(
            (alpha.coerceIn(0f, 1f) * 255f).toInt(),
            Color.red(color),
            Color.green(color),
            Color.blue(color)
        )

        private data class Palette(val a: Int, val b: Int, val c: Int, val glow: Int)

        private fun paletteFor(state: HudState): Palette = when (state) {
            HudState.LISTENING -> Palette(0xFF3AD6FF.toInt(), 0xFF1F7BFF.toInt(), 0xFF8A5CFF.toInt(), 0xFF3AD6FF.toInt())
            HudState.THINKING, HudState.EXECUTING -> Palette(0xFF8A5CFF.toInt(), 0xFFFF4FA3.toInt(), 0xFF2E9BFF.toInt(), 0xFF8A5CFF.toInt())
            HudState.SPEAKING -> Palette(0xFF3BF0B0.toInt(), 0xFF2E9BFF.toInt(), 0xFF8A5CFF.toInt(), 0xFF3BF0B0.toInt())
            HudState.DONE -> Palette(0xFF3BF0B0.toInt(), 0xFF3AD6FF.toInt(), 0xFF8A5CFF.toInt(), 0xFF3BF0B0.toInt())
            HudState.ERROR -> Palette(0xFFFF5D6C.toInt(), 0xFFFF9F43.toInt(), 0xFFFF4FA3.toInt(), 0xFFFF5D6C.toInt())
            HudState.IDLE -> Palette(0xFF2E9BFF.toInt(), 0xFF8A5CFF.toInt(), 0xFF3AD6FF.toInt(), 0xFF2E9BFF.toInt())
        }
    }
}
