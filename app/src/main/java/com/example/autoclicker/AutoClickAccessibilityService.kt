package com.example.autoclicker

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent

/**
 * Layanan aksesibilitas yang mensimulasikan ketukan lewat dispatchGesture().
 * Layanan ini tidak membaca isi layar; event aksesibilitas diabaikan.
 */
class AutoClickAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: AutoClickAccessibilityService? = null
            private set
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Tidak digunakan.
    }

    override fun onInterrupt() {
        // Tidak digunakan.
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    /**
     * Melakukan ketukan pada koordinat layar (x, y) dengan durasi sentuhan tertentu.
     * [onDone] dipanggil di main thread dengan nilai true jika gesture selesai,
     * false jika dibatalkan atau gagal dikirim.
     */
    fun tap(x: Float, y: Float, durationMs: Long, onDone: (Boolean) -> Unit) {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(
            path,
            0L,
            durationMs.coerceAtLeast(1L)
        )
        val gesture = GestureDescription.Builder().addStroke(stroke).build()

        val dispatched = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    onDone(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    onDone(false)
                }
            },
            null
        )

        if (!dispatched) {
            onDone(false)
        }
    }
}
