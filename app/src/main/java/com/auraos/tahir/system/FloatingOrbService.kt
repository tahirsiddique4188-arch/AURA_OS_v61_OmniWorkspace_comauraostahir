package com.auraos.tahir.system

import android.animation.ValueAnimator
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import com.auraos.tahir.MainActivity
import kotlin.math.abs
import kotlin.math.sin

class FloatingOrbService : Service() {

    companion object {
        @Volatile
        private var instance: FloatingOrbService? = null

        fun notifyAction(label: String, targetX: Float? = null, targetY: Float? = null) {
            instance?.onExternalAction(label, targetX, targetY)
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var orbView: RoboticOrbView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var moveAnimator: ValueAnimator? = null
    private var resetRunnable: Runnable? = null

    private var restX = 0
    private var restY = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        instance = this
        if (orbView == null) {
            attachRoboticOrb()
        }
        return START_STICKY
    }

    private fun attachRoboticOrb() {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        windowManager = wm
        val density = resources.displayMetrics.density
        val widthPx = (96 * density).toInt()
        val heightPx = (92 * density).toInt()

        restX = resources.displayMetrics.widthPixels - widthPx - (12 * density).toInt()
        restY = (170 * density).toInt()

        val view = RoboticOrbView(this)

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            widthPx,
            heightPx,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = restX
            y = restY
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    moveAnimator?.cancel()
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > 6 || abs(dy) > 6) moved = true
                    params.x = initialX + dx
                    params.y = initialY + dy
                    restX = params.x
                    restY = params.y
                    wm.updateViewLayout(view, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val openIntent = Intent(this, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                        startActivity(openIntent)
                    }
                    true
                }
                else -> false
            }
        }

        wm.addView(view, params)
        orbView = view
        layoutParams = params
    }

    private fun onExternalAction(label: String, targetX: Float?, targetY: Float?) {
        mainHandler.post {
            val view = orbView ?: return@post
            val params = layoutParams ?: return@post
            val wm = windowManager ?: return@post

            view.triggerAction(label)

            if (targetX != null && targetY != null) {
                val destX = (targetX - view.width / 2f).toInt().coerceIn(0, (resources.displayMetrics.widthPixels - view.width).coerceAtLeast(0))
                val destY = (targetY - view.height / 2f).toInt().coerceIn(0, (resources.displayMetrics.heightPixels - view.height).coerceAtLeast(0))
                animateOrbTo(params.x, params.y, destX, destY, wm, view, params)
            }

            resetRunnable?.let { mainHandler.removeCallbacks(it) }
            val r = Runnable {
                view.triggerAction("AURA Ready")
                if (targetX != null && targetY != null) {
                    animateOrbTo(params.x, params.y, restX, restY, wm, view, params)
                }
            }
            resetRunnable = r
            mainHandler.postDelayed(r, 1500L)
        }
    }

    private fun animateOrbTo(
        fromX: Int,
        fromY: Int,
        toX: Int,
        toY: Int,
        wm: WindowManager,
        view: RoboticOrbView,
        params: WindowManager.LayoutParams
    ) {
        moveAnimator?.cancel()
        moveAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 380L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                params.x = (fromX + (toX - fromX) * f).toInt()
                params.y = (fromY + (toY - fromY) * f).toInt()
                runCatching { wm.updateViewLayout(view, params) }
            }
            start()
        }
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        moveAnimator?.cancel()
        resetRunnable?.let { mainHandler.removeCallbacks(it) }
        orbView?.stopAnim()
        orbView?.let {
            try {
                windowManager?.removeView(it)
            } catch (_: Exception) {
            }
        }
        orbView = null
        super.onDestroy()
    }
}

private class RoboticOrbView(context: Context) : View(context) {

    private val density = resources.displayMetrics.density
    private var phase = 0f
    private var rippleProgress = 1f
    private var actionLabel = "AURA Ready"

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(45, 15, 23, 42)
    }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
    }
    private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.6f * density
    }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val visorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F172A")
    }
    private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val footPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#8B8CF8")
    }
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(232, 15, 23, 42)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 9.5f * density
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private val loopAnimator = ValueAnimator.ofFloat(0f, (2f * Math.PI).toFloat()).apply {
        duration = 2600L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    private var rippleAnimator: ValueAnimator? = null

    init {
        loopAnimator.start()
    }

    fun triggerAction(label: String) {
        actionLabel = label.take(14)
        rippleAnimator?.cancel()
        rippleAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 650L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                rippleProgress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    fun stopAnim() {
        loopAnimator.cancel()
        rippleAnimator?.cancel()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val bobY = sin(phase) * (3f * density)
        val cy = (33f * density) + bobY
        val radius = 21f * density

        // Tap Ripple Ring
        if (rippleProgress < 1f) {
            val rRadius = radius + (18f * density * rippleProgress)
            ripplePaint.color = Color.argb(((1f - rippleProgress) * 200).toInt(), 56, 189, 248)
            canvas.drawCircle(cx, cy, rRadius, ripplePaint)
        }

        // Ambient Shadow
        canvas.drawOval(
            RectF(cx - 14f * density, 57f * density, cx + 14f * density, 62f * density),
            shadowPaint
        )

        // Tiny Walking Hover-Feet
        val leftFootY = 53f * density + sin(phase * 2f) * (2.5f * density)
        val rightFootY = 53f * density - sin(phase * 2f) * (2.5f * density)
        canvas.drawRoundRect(
            RectF(cx - 10f * density, leftFootY, cx - 3f * density, leftFootY + 5f * density),
            3f * density, 3f * density, footPaint
        )
        canvas.drawRoundRect(
            RectF(cx + 3f * density, rightFootY, cx + 10f * density, rightFootY + 5f * density),
            3f * density, 3f * density, footPaint
        )

        // 3D-Shaded Glossy Ceramic-Pearl Orb Body
        bodyPaint.shader = RadialGradient(
            cx - radius * 0.35f,
            cy - radius * 0.35f,
            radius * 1.45f,
            intArrayOf(Color.WHITE, Color.parseColor("#EDEFFE"), Color.parseColor("#A5B4FC")),
            floatArrayOf(0f, 0.6f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius, bodyPaint)

        // Outer Aurora Halo Stroke
        haloPaint.shader = LinearGradient(
            cx - radius, cy - radius, cx + radius, cy + radius,
            Color.parseColor("#38BDF8"),
            Color.parseColor("#5B5CE6"),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius, haloPaint)

        // Dark Glass Robotic Visor
        val visorRect = RectF(cx - 13f * density, cy - 6.5f * density, cx + 13f * density, cy + 5.5f * density)
        canvas.drawRoundRect(visorRect, 6f * density, 6f * density, visorPaint)

        // Blinking Glowing Cyan Eyes
        val blink = sin(phase * 2f) > 0.94f
        val eyeRadius = if (blink) 1f * density else 2.8f * density
        val eyeColor = if (actionLabel == "AURA Ready") Color.parseColor("#7DD3FC") else Color.parseColor("#38BDF8")
        eyePaint.color = eyeColor
        val lookX = sin(phase) * (1.8f * density)
        canvas.drawCircle(cx - 5f * density + lookX, cy - 0.5f * density, eyeRadius, eyePaint)
        canvas.drawCircle(cx + 5f * density + lookX, cy - 0.5f * density, eyeRadius, eyePaint)

        // Floating Action Pill Below Orb
        val pillTop = 65f * density
        val pillWidth = (textPaint.measureText(actionLabel) + 14f * density).coerceAtLeast(52f * density)
        val pillRect = RectF(cx - pillWidth / 2f, pillTop, cx + pillWidth / 2f, pillTop + 17f * density)
        canvas.drawRoundRect(pillRect, 9f * density, 9f * density, pillPaint)
        canvas.drawText(actionLabel, cx, pillTop + 12f * density, textPaint)
    }
}
