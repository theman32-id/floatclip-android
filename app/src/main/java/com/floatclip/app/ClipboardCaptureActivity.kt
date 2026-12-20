package com.floatclip.app

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.floatclip.app.data.FloatClipRepository
import com.floatclip.app.service.FloatingOverlayService
import com.floatclip.app.util.ClipboardTextReader
import kotlinx.coroutines.launch

/**
 * Invisible trampoline activity used when the bubble is tapped.
 *
 * Android 10+ only lets the focused app (or the default IME) read the
 * clipboard. The overlay service is not focused and its panel window starts
 * FLAG_NOT_FOCUSABLE, so reading from the service returns an empty clip.
 * This activity briefly takes real window focus, captures the clipboard once
 * focus arrives, asks the service to show the panel, and finishes.
 */
class ClipboardCaptureActivity : ComponentActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private var completed = false

    private val fallback = Runnable { complete(capture = false) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // If focus never arrives (OEM quirk, interrupted launch), still open
        // the panel instead of leaving the bubble tap feeling dead.
        handler.postDelayed(fallback, FOCUS_TIMEOUT_MS)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            complete(capture = true)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(fallback)
        super.onDestroy()
    }

    private fun complete(capture: Boolean) {
        if (completed || isFinishing || isDestroyed) return
        completed = true
        handler.removeCallbacks(fallback)

        val text = if (capture) ClipboardTextReader.readText(this) else null
        if (text.isNullOrBlank()) {
            showPanelAndFinish()
            return
        }

        lifecycleScope.launch {
            runCatching {
                FloatClipRepository(this@ClipboardCaptureActivity)
                    .captureClipboardText(text)
            }
            showPanelAndFinish()
        }
    }

    private fun showPanelAndFinish() {
        FloatingOverlayService.showPopup(this)
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    private companion object {
        const val FOCUS_TIMEOUT_MS = 900L
    }
}
