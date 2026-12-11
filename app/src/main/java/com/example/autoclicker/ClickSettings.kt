package com.example.autoclicker

import android.content.Context

/**
 * Penyimpanan pengaturan klik (SharedPreferences).
 */
object ClickSettings {

    private const val PREFS_NAME = "auto_clicker_prefs"
    private const val KEY_INTERVAL_MS = "interval_ms"
    private const val KEY_DURATION_MS = "duration_ms"
    private const val KEY_RANDOM_DELAY = "random_delay"

    const val DEFAULT_INTERVAL_MS = 500L
    const val DEFAULT_DURATION_MS = 50L
    const val MIN_INTERVAL_MS = 10L
    const val MIN_DURATION_MS = 1L

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getIntervalMs(context: Context): Long =
        prefs(context).getLong(KEY_INTERVAL_MS, DEFAULT_INTERVAL_MS)

    fun getDurationMs(context: Context): Long =
        prefs(context).getLong(KEY_DURATION_MS, DEFAULT_DURATION_MS)

    fun isRandomDelayEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_RANDOM_DELAY, true)

    fun save(context: Context, intervalMs: Long, durationMs: Long, randomDelay: Boolean) {
        prefs(context).edit()
            .putLong(KEY_INTERVAL_MS, intervalMs)
            .putLong(KEY_DURATION_MS, durationMs)
            .putBoolean(KEY_RANDOM_DELAY, randomDelay)
            .apply()
    }
}
