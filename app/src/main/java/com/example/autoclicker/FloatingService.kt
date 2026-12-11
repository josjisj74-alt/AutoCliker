package com.example.autoclicker

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import kotlin.random.Random

/**
 * Foreground service yang memegang floating panel, target klik, dan loop auto click.
 */
class FloatingService : Service() {

    companion object {
        const val ACTION_STOP = "com.example.autoclicker.action.STOP"
        private const val CHANNEL_ID = "auto_clicker_channel"
        private const val NOTIFICATION_ID = 1001
        private const val MAX_TARGETS = 20
        private const val RANDOM_DELAY_MIN_MS = 10
        private const val RANDOM_DELAY_MAX_MS = 30
        private const val OVERLAY_ALPHA = 0.8f

        @Volatile
        var isRunning: Boolean = false
            private set
    }

    private class TargetHolder(
        val view: View,
        val params: WindowManager.LayoutParams
    )

    private lateinit var windowManager: WindowManager
    private val handler = Handler(Looper.getMainLooper())

    private var panelView: View? = null
    private var settingsView: View? = null
    private val targets = mutableListOf<TargetHolder>()

    private lateinit var btnPlay: ImageButton
    private lateinit var btnAdd: ImageButton
    private lateinit var btnRemove: ImageButton
    private lateinit var btnSettings: ImageButton

    private var clicking = false
    private var loopId = 0

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        createNotificationChannel()
        startForegroundCompat(buildNotification(false))

        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, R.string.toast_overlay_missing, Toast.LENGTH_SHORT).show()
            stopSelf()
            return
        }

        showPanel()
        addTarget()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        clicking = false
        loopId++
        handler.removeCallbacksAndMessages(null)

        hideSettings()
        for (holder in targets) {
            removeViewSafely(holder.view)
        }
        targets.clear()
        panelView?.let { removeViewSafely(it) }
        panelView = null

        isRunning = false
        super.onDestroy()
    }

    // ------------------------------------------------------------------
    // Notification
    // ------------------------------------------------------------------

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(active: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_play)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(
                getString(if (active) R.string.notif_text_running else R.string.notif_text_idle)
            )
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.notif_action_stop), stopIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification() {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(clicking))
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    private fun toast(resId: Int) {
        Toast.makeText(this, resId, Toast.LENGTH_SHORT).show()
    }

    private fun removeViewSafely(view: View) {
        try {
            windowManager.removeView(view)
        } catch (e: Exception) {
            // View sudah dilepas.
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun makeDraggable(
        touchSource: View,
        window: View,
        params: WindowManager.LayoutParams
    ) {
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f

        touchSource.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (event.rawX - touchX).toInt()
                    params.y = startY + (event.rawY - touchY).toInt()
                    try {
                        windowManager.updateViewLayout(window, params)
                    } catch (e: Exception) {
                        // View sudah dilepas.
                    }
                    true
                }
                else -> true
            }
        }
    }

    // ------------------------------------------------------------------
    // Floating panel
    // ------------------------------------------------------------------

    private fun showPanel() {
        val view = LayoutInflater.from(this).inflate(R.layout.floating_panel, null)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(120)
            alpha = OVERLAY_ALPHA
        }

        btnPlay = view.findViewById(R.id.btnPlay)
        btnAdd = view.findViewById(R.id.btnAdd)
        btnRemove = view.findViewById(R.id.btnRemove)
        btnSettings = view.findViewById(R.id.btnSettings)
        val btnClose = view.findViewById<ImageButton>(R.id.btnClose)

        btnPlay.setOnClickListener {
            if (clicking) stopClicking() else startClicking()
        }
        btnAdd.setOnClickListener { addTarget() }
        btnRemove.setOnClickListener { removeLastTarget() }
        btnSettings.setOnClickListener { showSettings() }
        btnClose.setOnClickListener { stopSelf() }

        makeDraggable(view.findViewById(R.id.ivDrag), view, params)
        makeDraggable(view.findViewById(R.id.panelRoot), view, params)

        windowManager.addView(view, params)
        panelView = view
    }

    private fun updatePanelState() {
        btnPlay.setImageResource(if (clicking) R.drawable.ic_pause else R.drawable.ic_play)
        val editAlpha = if (clicking) 0.35f else 1f
        btnAdd.isEnabled = !clicking
        btnRemove.isEnabled = !clicking
        btnSettings.isEnabled = !clicking
        btnAdd.alpha = editAlpha
        btnRemove.alpha = editAlpha
        btnSettings.alpha = editAlpha
    }

    // ------------------------------------------------------------------
    // Target
    // ------------------------------------------------------------------

    private val targetFlags: Int
        get() = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN

    private fun addTarget() {
        if (targets.size >= MAX_TARGETS) {
            toast(R.string.toast_max_target)
            return
        }

        val view = LayoutInflater.from(this).inflate(R.layout.floating_target, null)
        val number = targets.size + 1
        view.findViewById<TextView>(R.id.tvTargetNumber).text = number.toString()

        val size = dp(48)
        val metrics = resources.displayMetrics
        val offset = (targets.size % 5) * dp(24)

        val params = WindowManager.LayoutParams(
            size,
            size,
            overlayType(),
            targetFlags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = metrics.widthPixels / 2 - size / 2 + offset
            y = metrics.heightPixels / 2 - size / 2 + offset
            alpha = OVERLAY_ALPHA
        }

        makeDraggable(view, view, params)
        windowManager.addView(view, params)
        targets.add(TargetHolder(view, params))
    }

    private fun removeLastTarget() {
        if (targets.isEmpty()) return
        val holder = targets.removeAt(targets.lastIndex)
        removeViewSafely(holder.view)
    }

    /**
     * Saat auto click berjalan, target dibuat tembus sentuhan (FLAG_NOT_TOUCHABLE)
     * agar gesture dari AccessibilityService mengenai aplikasi di bawahnya.
     */
    private fun setTargetsTouchable(touchable: Boolean) {
        for (holder in targets) {
            holder.params.flags = if (touchable) {
                holder.params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            } else {
                holder.params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            }
            try {
                windowManager.updateViewLayout(holder.view, holder.params)
            } catch (e: Exception) {
                // View sudah dilepas.
            }
        }
    }

    // ------------------------------------------------------------------
    // Settings dialog (overlay)
    // ------------------------------------------------------------------

    private fun showSettings() {
        if (clicking) {
            toast(R.string.toast_pause_first)
            return
        }
        if (settingsView != null) return

        val view = LayoutInflater.from(this).inflate(R.layout.dialog_settings, null)
        val etInterval = view.findViewById<EditText>(R.id.etInterval)
        val etDuration = view.findViewById<EditText>(R.id.etDuration)
        val cbRandom = view.findViewById<CheckBox>(R.id.cbRandomDelay)

        etInterval.setText(ClickSettings.getIntervalMs(this).toString())
        etDuration.setText(ClickSettings.getDurationMs(this).toString())
        cbRandom.isChecked = ClickSettings.isRandomDelayEnabled(this)

        view.findViewById<View>(R.id.btnCancel).setOnClickListener { hideSettings() }
        view.findViewById<View>(R.id.btnSave).setOnClickListener {
            val interval = etInterval.text.toString().trim().toLongOrNull()
            val duration = etDuration.text.toString().trim().toLongOrNull()

            if (interval == null || duration == null ||
                interval < ClickSettings.MIN_INTERVAL_MS ||
                duration < ClickSettings.MIN_DURATION_MS
            ) {
                toast(R.string.toast_invalid_input)
            } else {
                ClickSettings.save(this, interval, duration, cbRandom.isChecked)
                toast(R.string.toast_saved)
                hideSettings()
            }
        }

        val width = minOf((resources.displayMetrics.widthPixels * 0.9f).toInt(), dp(340))
        val params = WindowManager.LayoutParams(
            width,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_DIM_BEHIND,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            dimAmount = 0.5f
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        }

        windowManager.addView(view, params)
        settingsView = view
    }

    private fun hideSettings() {
        settingsView?.let { removeViewSafely(it) }
        settingsView = null
    }

    // ------------------------------------------------------------------
    // Click loop
    // ------------------------------------------------------------------

    private fun startClicking() {
        if (AutoClickAccessibilityService.instance == null) {
            toast(R.string.toast_accessibility_off)
            return
        }
        if (targets.isEmpty()) {
            toast(R.string.toast_no_target)
            return
        }

        clicking = true
        loopId++
        setTargetsTouchable(false)
        updatePanelState()
        updateNotification()

        clickAt(0, loopId)
    }

    private fun stopClicking() {
        clicking = false
        loopId++
        handler.removeCallbacksAndMessages(null)
        setTargetsTouchable(true)
        updatePanelState()
        updateNotification()
    }

    /**
     * Mengetuk target ke-[index], lalu menjadwalkan target berikutnya.
     * Setelah target terakhir, siklus kembali ke target pertama.
     */
    private fun clickAt(index: Int, id: Int) {
        if (!clicking || id != loopId) return

        val service = AutoClickAccessibilityService.instance
        if (service == null) {
            toast(R.string.toast_service_lost)
            stopClicking()
            return
        }
        if (targets.isEmpty()) {
            stopClicking()
            return
        }

        val safeIndex = index % targets.size
        val view = targets[safeIndex].view

        val location = IntArray(2)
        view.getLocationOnScreen(location)
        val centerX = location[0] + view.width / 2f
        val centerY = location[1] + view.height / 2f

        service.tap(centerX, centerY, ClickSettings.getDurationMs(this)) {
            if (clicking && id == loopId) {
                handler.postDelayed({ clickAt(safeIndex + 1, id) }, nextDelayMs())
            }
        }
    }

    private fun nextDelayMs(): Long {
        var delay = ClickSettings.getIntervalMs(this)
        if (ClickSettings.isRandomDelayEnabled(this)) {
            val jitter = Random.nextInt(RANDOM_DELAY_MIN_MS, RANDOM_DELAY_MAX_MS + 1)
            delay += if (Random.nextBoolean()) jitter else -jitter
        }
        return delay.coerceAtLeast(1L)
    }
}
