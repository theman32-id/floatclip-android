package com.floatclip.app.service

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.floatclip.app.ClipboardCaptureActivity
import com.floatclip.app.MainActivity
import com.floatclip.app.R
import com.floatclip.app.data.FloatClipRepository
import com.floatclip.app.ui.overlay.BubbleContent
import com.floatclip.app.ui.overlay.OverlayComposeHelper
import com.floatclip.app.ui.overlay.OverlayComposeView
import com.floatclip.app.ui.overlay.PopupPanelContent
import com.floatclip.app.util.FloatClipSettings
import kotlin.math.abs
import kotlin.math.hypot
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class FloatingOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var repository: FloatClipRepository

    private val serviceScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main + CoroutineExceptionHandler { _, error ->
            // A database hiccup must never force-close the overlay.
            Log.e(TAG, "FloatClip background work failed", error)
        }
    )

    private var bubbleView: OverlayComposeView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    private var popupView: OverlayComposeView? = null
    private var popupParams: WindowManager.LayoutParams? = null

    private var closeTargetView: TextView? = null
    private var closeTargetParams: WindowManager.LayoutParams? = null

    private var snapAnimator: ValueAnimator? = null

    private var downRawX = 0f
    private var downRawY = 0f
    private var downParamX = 0
    private var downParamY = 0
    private var isDragging = false

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        repository = FloatClipRepository(this)

        createNotificationChannel()
        if (!startForegroundCompat()) {
            Toast.makeText(
                this,
                "FloatClip could not start its foreground service",
                Toast.LENGTH_LONG
            ).show()
            stopSelf()
            return
        }
        FloatClipSettings.setServiceRunning(this, true)

        serviceScope.launch {
            repository.ensureSampleSnippets()
        }

        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(
                this,
                "FloatClip needs overlay permission",
                Toast.LENGTH_LONG
            ).show()
            stopSelf()
            return
        }

        showBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE_SETTINGS -> applyBubbleSettings()
            ACTION_SHOW_POPUP -> {
                if (bubbleView == null && Settings.canDrawOverlays(this)) {
                    showBubble()
                }
                showPopup()
            }
            else -> {
                if (bubbleView == null && Settings.canDrawOverlays(this)) {
                    showBubble()
                }
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        snapAnimator?.cancel()
        closePopup()
        hideCloseTarget()
        removeViewSafely(bubbleView)
        OverlayComposeHelper.destroyView(bubbleView)
        bubbleView = null
        bubbleParams = null
        FloatClipSettings.setServiceRunning(this, false)
        serviceScope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun showBubble() {
        if (bubbleView != null) return

        val sizePx = dp(FloatClipSettings.bubbleSizeDp(this))
        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (screenWidth() - sizePx - dp(14)).coerceAtLeast(0)
            y = dp(176)
            alpha = FloatClipSettings.bubbleOpacityPercent(this@FloatingOverlayService) / 100f
        }

        val view = OverlayComposeHelper.createView(this) {
            BubbleContent()
        }
        view.setOnTouchListener { _, event -> handleBubbleTouch(event) }

        try {
            windowManager.addView(view, params)
            bubbleView = view
            bubbleParams = params
        } catch (error: RuntimeException) {
            OverlayComposeHelper.destroyView(view)
            Toast.makeText(
                this,
                "Could not show the FloatClip bubble",
                Toast.LENGTH_LONG
            ).show()
            stopSelf()
        }
    }

    private fun applyBubbleSettings() {
        val view = bubbleView ?: return
        val params = bubbleParams ?: return
        val sizePx = dp(FloatClipSettings.bubbleSizeDp(this))

        params.width = sizePx
        params.height = sizePx
        params.alpha = FloatClipSettings.bubbleOpacityPercent(this) / 100f
        params.x = params.x.coerceIn(0, (screenWidth() - sizePx).coerceAtLeast(0))
        params.y = params.y.coerceIn(0, (screenHeight() - sizePx).coerceAtLeast(0))

        runCatching { windowManager.updateViewLayout(view, params) }

        if (FloatClipSettings.autoSnap(this) && popupView == null) {
            snapBubbleToEdge()
        }
    }

    private fun handleBubbleTouch(event: MotionEvent): Boolean {
        val view = bubbleView ?: return false
        val params = bubbleParams ?: return false

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                snapAnimator?.cancel()
                downRawX = event.rawX
                downRawY = event.rawY
                downParamX = params.x
                downParamY = params.y
                isDragging = false
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val deltaX = event.rawX - downRawX
                val deltaY = event.rawY - downRawY

                if (!isDragging && hypot(deltaX.toDouble(), deltaY.toDouble()) >= TAP_SLOP_PX) {
                    isDragging = true
                    showCloseTarget()
                }

                if (isDragging) {
                    params.x = (downParamX + deltaX.toInt()).coerceIn(
                        0,
                        (screenWidth() - params.width).coerceAtLeast(0)
                    )
                    params.y = (downParamY + deltaY.toInt()).coerceIn(
                        0,
                        (screenHeight() - params.height).coerceAtLeast(0)
                    )
                    runCatching { windowManager.updateViewLayout(view, params) }
                    updateCloseTargetHighlight(event.rawX, event.rawY)
                }
                return true
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                val wasDragging = isDragging
                val releasedInCloseZone = wasDragging &&
                    isInsideCloseZone(event.rawX, event.rawY)
                isDragging = false
                hideCloseTarget()

                when {
                    releasedInCloseZone -> stopSelf()
                    !wasDragging && event.actionMasked == MotionEvent.ACTION_UP -> {
                        togglePopup()
                    }
                    FloatClipSettings.autoSnap(this) -> snapBubbleToEdge()
                }
                return true
            }
        }
        return false
    }

    private fun snapBubbleToEdge() {
        val view = bubbleView ?: return
        val params = bubbleParams ?: return
        val margin = dp(8)
        val bubbleCenterX = params.x + params.width / 2
        val targetX = if (bubbleCenterX < screenWidth() / 2) {
            margin
        } else {
            (screenWidth() - params.width - margin).coerceAtLeast(margin)
        }

        if (params.x == targetX) return

        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofInt(params.x, targetX).apply {
            duration = 220L
            interpolator = DecelerateInterpolator()
            addUpdateListener { animator ->
                params.x = animator.animatedValue as Int
                runCatching { windowManager.updateViewLayout(view, params) }
            }
            start()
        }
    }

    private fun showCloseTarget() {
        if (closeTargetView != null) return

        val target = TextView(this).apply {
            text = "✕  Close"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 16f
            setPadding(dp(18), dp(12), dp(18), dp(12))
            background = closeTargetBackground(active = false)
            alpha = 0.94f
        }

        val params = WindowManager.LayoutParams(
            dp(176),
            dp(58),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(28)
        }

        try {
            windowManager.addView(target, params)
            closeTargetView = target
            closeTargetParams = params
        } catch (_: RuntimeException) {
            closeTargetView = null
            closeTargetParams = null
        }
    }

    private fun hideCloseTarget() {
        removeViewSafely(closeTargetView)
        closeTargetView = null
        closeTargetParams = null
    }

    private fun updateCloseTargetHighlight(rawX: Float, rawY: Float) {
        val target = closeTargetView ?: return
        target.background = closeTargetBackground(
            active = isInsideCloseZone(rawX, rawY)
        )
    }

    private fun closeTargetBackground(active: Boolean): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(999).toFloat()
            setColor(if (active) Color.rgb(220, 38, 38) else Color.rgb(31, 41, 55))
            setStroke(dp(1), Color.argb(150, 255, 255, 255))
        }
    }

    private fun isInsideCloseZone(rawX: Float, rawY: Float): Boolean {
        val centerX = screenWidth() / 2f
        return abs(rawX - centerX) <= dp(104) &&
            rawY >= screenHeight() - dp(150)
    }

    private fun togglePopup() {
        if (popupView != null) {
            closePopup()
            return
        }

        // Android 10+ blocks clipboard reads from this unfocused service.
        // Route through the invisible capture activity, which takes window
        // focus, saves the clip, then sends ACTION_SHOW_POPUP back here.
        val captureIntent = Intent(this, ClipboardCaptureActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            )
        }
        runCatching { startActivity(captureIntent) }
            .onFailure { error ->
                Log.e(TAG, "Could not start clipboard capture activity", error)
                showPopup()
            }
    }

    private fun showPopup() {
        if (popupView != null) return

        val width = (screenWidth() * 0.85f).toInt()
        val height = (screenHeight() * 0.48f).toInt()
        val params = WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = maxOf(dp(52), (screenHeight() * 0.07f).toInt())
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        val view = OverlayComposeHelper.createView(
            context = this,
            onOutsideTouch = { closePopup() }
        ) {
            PopupPanelContent(
                repository = repository,
                onClose = { closePopup() },
                onRequestKeyboardFocus = { enabled ->
                    setPopupKeyboardFocus(enabled)
                },
                onCopyText = { text, label -> copyText(text, label) },
                onOpenUrl = { url -> openUrl(url) }
            )
        }

        try {
            windowManager.addView(view, params)
            popupView = view
            popupParams = params
        } catch (_: RuntimeException) {
            OverlayComposeHelper.destroyView(view)
            Toast.makeText(
                this,
                "Could not open the FloatClip panel",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun closePopup() {
        val view = popupView ?: return
        val params = popupParams
        if (params != null) {
            params.flags = params.flags or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            runCatching { windowManager.updateViewLayout(view, params) }
        }
        removeViewSafely(view)
        OverlayComposeHelper.destroyView(view)
        popupView = null
        popupParams = null
    }

    /**
     * The panel starts non-focusable so it behaves like a lightweight overlay.
     * Only an explicit tap/focus inside a text field makes the window focusable
     * for the soft keyboard. Outside touches still collapse the panel because
     * FLAG_NOT_TOUCH_MODAL and FLAG_WATCH_OUTSIDE_TOUCH remain set.
     */
    private fun setPopupKeyboardFocus(enabled: Boolean) {
        val view = popupView ?: return
        val params = popupParams ?: return

        params.flags = if (enabled) {
            params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        } else {
            params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        params.flags = params.flags or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH

        runCatching { windowManager.updateViewLayout(view, params) }
        if (enabled) {
            view.post { view.requestFocus() }
        }
    }

    private fun copyText(text: String, label: String) {
        val clipboard = getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText("FloatClip", text))
        serviceScope.launch {
            repository.captureClipboardText(text)
        }
        Toast.makeText(this, label, Toast.LENGTH_SHORT).show()
    }

    private fun openUrl(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            startActivity(intent)
            closePopup()
        } catch (_: RuntimeException) {
            Toast.makeText(this, "No app can open this link", Toast.LENGTH_SHORT).show()
        }
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_description)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun startForegroundCompat(): Boolean {
        val openAppIntent = PendingIntent.getActivity(
            this,
            REQUEST_OPEN_APP,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            REQUEST_STOP,
            Intent(this, FloatingOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = Notification.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bubble_clip)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(
                Notification.Action.Builder(
                    null,
                    getString(R.string.notification_stop),
                    stopIntent
                ).build()
            )
            .build()

        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure { error ->
            Log.e(TAG, "startForeground failed", error)
        }.isSuccess
    }

    private fun removeViewSafely(view: View?) {
        if (view == null) return
        runCatching { windowManager.removeView(view) }
    }

    private fun screenWidth(): Int = resources.displayMetrics.widthPixels

    private fun screenHeight(): Int = resources.displayMetrics.heightPixels

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    companion object {
        private const val TAG = "FloatClip"
        private const val ACTION_STOP = "com.floatclip.app.action.STOP"
        private const val ACTION_SHOW_POPUP = "com.floatclip.app.action.SHOW_POPUP"
        private const val ACTION_UPDATE_SETTINGS =
            "com.floatclip.app.action.UPDATE_SETTINGS"
        private const val NOTIFICATION_CHANNEL_ID = "floatclip_bubble"
        private const val NOTIFICATION_ID = 1001
        private const val REQUEST_OPEN_APP = 1002
        private const val REQUEST_STOP = 1003
        private const val TAP_SLOP_PX = 10f

        fun start(context: Context) {
            val intent = Intent(context, FloatingOverlayService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, FloatingOverlayService::class.java)
                .setAction(ACTION_STOP)
            // startService is enough for an already-running service. If it is
            // not running, Android may briefly create it only to stop it.
            runCatching { context.startService(intent) }
                .onFailure { context.stopService(intent) }
        }

        fun showPopup(context: Context) {
            val intent = Intent(context, FloatingOverlayService::class.java)
                .setAction(ACTION_SHOW_POPUP)
            runCatching { context.startService(intent) }
                .onFailure { ContextCompat.startForegroundService(context, intent) }
        }

        fun updateSettings(context: Context) {
            if (!FloatClipSettings.isServiceRunning(context)) return
            val intent = Intent(context, FloatingOverlayService::class.java)
                .setAction(ACTION_UPDATE_SETTINGS)
            runCatching { context.startService(intent) }
        }
    }
}
