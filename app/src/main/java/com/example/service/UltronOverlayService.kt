package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ui.theme.UltronPalettes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class UltronOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var overlayView: HoloOverlayView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasMic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            stopSelf()
            return
        }
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        _isOverlayActive.value = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_STOP) {
            removeOverlayView()
            _isOverlayActive.value = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val opacityPct = intent?.getIntExtra(EXTRA_OPACITY_PERCENT, 50) ?: 50
        val themeId = intent?.getStringExtra(EXTRA_THEME_ID) ?: "AMBER_CYAN"
        val showVisual = intent?.getBooleanExtra(EXTRA_SHOW_VISUAL, true) ?: true

        if (showVisual && Settings.canDrawOverlays(this)) {
            showOrUpdateOverlay(opacityPct, themeId)
        } else if (!showVisual) {
            removeOverlayView()
        }
        return START_STICKY
    }

    private fun showOrUpdateOverlay(opacityPercent: Int, themeId: String) {
        val wm = windowManager ?: (getSystemService(Context.WINDOW_SERVICE) as WindowManager).also {
            windowManager = it
        }
        val alphaFloat = (opacityPercent.coerceIn(10, 100) / 100f)
        val palette = UltronPalettes.fromId(themeId)

        if (overlayView == null) {
            val view = HoloOverlayView(this).apply {
                setPaletteColors(
                    android.graphics.Color.parseColor(palette.primaryHex),
                    android.graphics.Color.parseColor(palette.secondaryHex)
                )
                alpha = alphaFloat
            }

            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }

            val density = resources.displayMetrics.density
            val boxPx = (148 * density).toInt()
            val params = WindowManager.LayoutParams(
                boxPx,
                boxPx,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER
                x = 0
                y = 0
            }

            var initialX = 0
            var initialY = 0
            var initialTouchX = 0f
            var initialTouchY = 0f
            var moved = false

            view.setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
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
                        if (kotlin.math.abs(dx) > 10 || kotlin.math.abs(dy) > 10) moved = true
                        params.x = initialX + dx
                        params.y = initialY + dy
                        wm.updateViewLayout(view, params)
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved) {
                            val launch = Intent(this, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            }
                            startActivity(launch)
                        }
                        true
                    }
                    else -> false
                }
            }

            wm.addView(view, params)
            overlayView = view
            layoutParams = params
        } else {
            overlayView?.apply {
                setPaletteColors(
                    android.graphics.Color.parseColor(palette.primaryHex),
                    android.graphics.Color.parseColor(palette.secondaryHex)
                )
                alpha = alphaFloat
            }
        }
    }

    private fun removeOverlayView() {
        overlayView?.let { v ->
            try {
                windowManager?.removeView(v)
            } catch (_: Exception) {
            }
        }
        overlayView = null
        layoutParams = null
    }

    override fun onDestroy() {
        removeOverlayView()
        _isOverlayActive.value = false
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.ultron_service_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setSound(null, null)
                enableVibration(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.ultron_service_notification_title))
            .setContentText(getString(R.string.ultron_service_notification_text))
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(openIntent)
            .setSilent(true)
            .setOngoing(true)
            .build()
    }

    private class HoloOverlayView(context: Context) : View(context) {
        private var primaryColor = 0xFFFFB300.toInt()
        private var secondaryColor = 0xFF00E5FF.toInt()
        private var angle = 0f

        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.5f
        }
        private val wirePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            strokeCap = Paint.Cap.ROUND
        }
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x9904070D.toInt()
            style = Paint.Style.FILL
        }

        private val cubeVerts = arrayOf(
            floatArrayOf(-1f, -1f, -1f), floatArrayOf(1f, -1f, -1f),
            floatArrayOf(1f, 1f, -1f), floatArrayOf(-1f, 1f, -1f),
            floatArrayOf(-1f, -1f, 1f), floatArrayOf(1f, -1f, 1f),
            floatArrayOf(1f, 1f, 1f), floatArrayOf(-1f, 1f, 1f)
        )
        private val cubeEdges = arrayOf(
            intArrayOf(0, 1), intArrayOf(1, 2), intArrayOf(2, 3), intArrayOf(3, 0),
            intArrayOf(4, 5), intArrayOf(5, 6), intArrayOf(6, 7), intArrayOf(7, 4),
            intArrayOf(0, 4), intArrayOf(1, 5), intArrayOf(2, 6), intArrayOf(3, 7)
        )

        fun setPaletteColors(primary: Int, secondary: Int) {
            primaryColor = primary
            secondaryColor = secondary
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val cx = w / 2f
            val cy = h / 2f
            val r = min(w, h) * 0.44f

            canvas.drawCircle(cx, cy, r, bgPaint)
            ringPaint.color = secondaryColor
            canvas.drawCircle(cx, cy, r * 0.94f, ringPaint)
            ringPaint.color = primaryColor
            canvas.drawOval(cx - r * 0.72f, cy + r * 0.36f, cx + r * 0.72f, cy + r * 0.64f, ringPaint)

            val scale = r * 0.36f
            val cosY = cos(angle)
            val sinY = sin(angle)
            val cosX = cos(0.45f)
            val sinX = sin(0.45f)

            val pts = Array(8) { i ->
                val v = cubeVerts[i]
                val y1 = v[1] * cosX - v[2] * sinX
                val z1 = v[1] * sinX + v[2] * cosX
                val x2 = v[0] * cosY + z1 * sinY
                val z2 = -v[0] * sinY + z1 * cosY
                val zf = 3.2f / (3.2f - z2)
                floatArrayOf(cx + x2 * scale * zf, cy + y1 * scale * zf)
            }

            wirePaint.color = primaryColor
            cubeEdges.forEach { e ->
                canvas.drawLine(pts[e[0]][0], pts[e[0]][1], pts[e[1]][0], pts[e[1]][1], wirePaint)
            }

            angle += 0.045f
            postInvalidateDelayed(33L)
        }
    }

    companion object {
        private const val CHANNEL_ID = "ultron_neural_channel"
        private const val NOTIFICATION_ID = 4096
        const val ACTION_STOP = "com.example.ultron.STOP_OVERLAY"
        const val EXTRA_OPACITY_PERCENT = "opacity_percent"
        const val EXTRA_THEME_ID = "theme_id"
        const val EXTRA_SHOW_VISUAL = "show_visual"

        private val _isOverlayActive = MutableStateFlow(false)
        val isOverlayActive: StateFlow<Boolean> = _isOverlayActive.asStateFlow()

        fun startOrUpdate(
            context: Context,
            opacityPercent: Int = 50,
            themeId: String = "AMBER_CYAN",
            showVisual: Boolean = true
        ) {
            val intent = Intent(context, UltronOverlayService::class.java).apply {
                putExtra(EXTRA_OPACITY_PERCENT, opacityPercent)
                putExtra(EXTRA_THEME_ID, themeId)
                putExtra(EXTRA_SHOW_VISUAL, showVisual)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, UltronOverlayService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
