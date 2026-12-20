package com.floatclip.app.util

import android.content.Context
import android.content.SharedPreferences

object FloatClipSettings {

    private const val PREFS_NAME = "floatclip_settings"
    private const val KEY_BUBBLE_SIZE_DP = "bubble_size_dp"
    private const val KEY_BUBBLE_OPACITY = "bubble_opacity_percent"
    private const val KEY_AUTO_SNAP = "auto_snap"
    private const val KEY_SERVICE_RUNNING = "service_running"
    private const val KEY_SCRATCHPAD = "scratchpad_text"

    fun prefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun bubbleSizeDp(context: Context): Int {
        return prefs(context).getInt(KEY_BUBBLE_SIZE_DP, 52).coerceIn(44, 60)
    }

    fun setBubbleSizeDp(context: Context, sizeDp: Int) {
        prefs(context).edit().putInt(KEY_BUBBLE_SIZE_DP, sizeDp.coerceIn(44, 60)).apply()
    }

    fun bubbleOpacityPercent(context: Context): Int {
        return prefs(context).getInt(KEY_BUBBLE_OPACITY, 100).coerceIn(60, 100)
    }

    fun setBubbleOpacityPercent(context: Context, opacityPercent: Int) {
        prefs(context).edit()
            .putInt(KEY_BUBBLE_OPACITY, opacityPercent.coerceIn(60, 100))
            .apply()
    }

    fun autoSnap(context: Context): Boolean {
        return prefs(context).getBoolean(KEY_AUTO_SNAP, true)
    }

    fun setAutoSnap(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_SNAP, enabled).apply()
    }

    fun isServiceRunning(context: Context): Boolean {
        return prefs(context).getBoolean(KEY_SERVICE_RUNNING, false)
    }

    fun setServiceRunning(context: Context, running: Boolean) {
        prefs(context).edit().putBoolean(KEY_SERVICE_RUNNING, running).apply()
    }

    fun scratchpadText(context: Context): String {
        return prefs(context).getString(KEY_SCRATCHPAD, "").orEmpty()
    }

    fun setScratchpadText(context: Context, text: String) {
        prefs(context).edit().putString(KEY_SCRATCHPAD, text).apply()
    }
}
