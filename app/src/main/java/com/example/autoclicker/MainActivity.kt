package com.example.autoclicker

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var tvAccessibilityStatus: TextView
    private lateinit var tvOverlayStatus: TextView
    private lateinit var btnStartFloating: Button

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            // Hasil tidak diperlukan; layanan tetap berjalan meski notifikasi ditolak.
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvAccessibilityStatus = findViewById(R.id.tvAccessibilityStatus)
        tvOverlayStatus = findViewById(R.id.tvOverlayStatus)
        btnStartFloating = findViewById(R.id.btnStartFloating)

        findViewById<Button>(R.id.btnOpenAccessibility).setOnClickListener {
            openSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        findViewById<Button>(R.id.btnOpenOverlay).setOnClickListener {
            openSettings(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        }

        findViewById<Button>(R.id.btnCheckStatus).setOnClickListener {
            refreshStatus()
            val message = if (isAccessibilityEnabled() && isOverlayGranted()) {
                R.string.toast_status_ok
            } else {
                R.string.toast_status_missing
            }
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }

        btnStartFloating.setOnClickListener {
            if (!isAccessibilityEnabled() || !isOverlayGranted()) {
                Toast.makeText(this, R.string.toast_need_permissions, Toast.LENGTH_SHORT).show()
                refreshStatus()
                return@setOnClickListener
            }
            ContextCompat.startForegroundService(this, Intent(this, FloatingService::class.java))
            moveTaskToBack(true)
        }

        findViewById<Button>(R.id.btnStopFloating).setOnClickListener {
            stopService(Intent(this, FloatingService::class.java))
        }

        requestNotificationPermissionIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun openSettings(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, R.string.toast_cannot_open_settings, Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshStatus() {
        val accessibilityOn = isAccessibilityEnabled()
        val overlayOn = isOverlayGranted()

        applyStatus(tvAccessibilityStatus, accessibilityOn)
        applyStatus(tvOverlayStatus, overlayOn)
        btnStartFloating.isEnabled = accessibilityOn && overlayOn
    }

    private fun applyStatus(textView: TextView, enabled: Boolean) {
        textView.setText(if (enabled) R.string.status_enabled else R.string.status_disabled)
        textView.setTextColor(
            ContextCompat.getColor(this, if (enabled) R.color.status_ok else R.color.status_bad)
        )
    }

    private fun isOverlayGranted(): Boolean = Settings.canDrawOverlays(this)

    private fun isAccessibilityEnabled(): Boolean {
        if (AutoClickAccessibilityService.instance != null) return true

        val expected = ComponentName(this, AutoClickAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val component = ComponentName.unflattenFromString(splitter.next())
            if (component != null && component == expected) {
                return true
            }
        }
        return false
    }
}
