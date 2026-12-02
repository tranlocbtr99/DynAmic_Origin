package com.originisle.android.banner

import android.app.KeyguardManager
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.OvershootInterpolator
import com.originisle.android.ui.PREFS_NAME
import kotlin.math.min

/**
 * Manages the transient presentation of the Apple-style Liquid Glass Heads-up Banner.
 * Purely transient: Attached only during presentation and completely detached
 * from WindowManager immediately after, consuming 0 background RAM or CPU.
 *
 * Upgraded features:
 * - Respects screen-off and lockscreen state (never leaks private content over lockscreen).
 * - Landscape & fullscreen safe positioning via WindowMetrics + status bar WindowInsets.
 * - Coalesces rapid bursts from the same app with a "+N" badge and spring pulse.
 * - Supports Quick Action pills (e.g. Copy OTP, Mark as Read, Reply).
 * - Configurable theme presets (crystal, obsidian, dynamic_tint) & duration.
 */
object LiquidGlassBannerManager {
    private const val TAG = "LiquidGlassBanner"
    const val DEFAULT_DURATION_MS = 4500L

    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeView: LiquidGlassBannerView? = null
    private var activePkg: String? = null
    private var coalesceCount: Int = 1
    private var lastDurationMs: Long = DEFAULT_DURATION_MS
    private var windowManager: WindowManager? = null
    private var autoDismissRunnable: Runnable? = null
    private var isDismissing = false

    fun pauseAutoDismiss() {
        autoDismissRunnable?.let { mainHandler.removeCallbacks(it) }
        activeView?.pauseCountdown()
    }

    fun resumeAutoDismiss() {
        if (activeView != null && !isDismissing) {
            scheduleAutoDismiss(lastDurationMs)
            activeView?.resumeCountdown(lastDurationMs)
        }
    }

    fun isBannerEnabled(context: Context): Boolean {
        if (!Settings.canDrawOverlays(context)) return false
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val style = prefs.getString("notif_banner_style", "liquid_glass")
        return style == "liquid_glass"
    }

    fun show(
        context: Context,
        title: String,
        text: String,
        appLabel: String,
        avatarIcon: Icon? = null,
        appIcon: Icon? = null,
        contentIntent: PendingIntent? = null,
        packageName: String? = null,
        actions: List<Notification.Action> = emptyList(),
        thumbnailBitmap: Bitmap? = null,
        durationMs: Long = -1L,
        forceShowForPreview: Boolean = false,
    ) {
        if (!forceShowForPreview && !isBannerEnabled(context)) return
        if (!Settings.canDrawOverlays(context)) return

        // Never draw floating overlay while screen is off or locked (unless explicit in-app preview)
        if (!forceShowForPreview) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm != null && !pm.isInteractive) return
            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            if (km != null && km.isKeyguardLocked) return
        }

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val resolvedDuration = if (durationMs > 0L) durationMs
        else prefs.getLong("liquid_glass_duration_ms", DEFAULT_DURATION_MS).coerceIn(2500L, 10_000L)
        lastDurationMs = resolvedDuration

        mainHandler.post {
            try {
                showInternal(
                    context.applicationContext,
                    title,
                    text,
                    appLabel,
                    avatarIcon,
                    appIcon,
                    contentIntent,
                    packageName,
                    actions,
                    thumbnailBitmap,
                    resolvedDuration,
                )
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to display Liquid Glass banner", t)
            }
        }
    }

    private fun showInternal(
        context: Context,
        title: String,
        text: String,
        appLabel: String,
        avatarIcon: Icon?,
        appIcon: Icon?,
        contentIntent: PendingIntent?,
        packageName: String?,
        actions: List<Notification.Action>,
        thumbnailBitmap: Bitmap?,
        durationMs: Long,
    ) {
        val wm = (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager) ?: return
        windowManager = wm

        // Cancel existing dismiss timer
        autoDismissRunnable?.let { mainHandler.removeCallbacks(it) }

        val currentView = activeView
        if (currentView != null && !isDismissing && currentView.isAttachedToWindow) {
            if (packageName != null && packageName == activePkg) {
                coalesceCount++
            } else {
                coalesceCount = 1
                activePkg = packageName
            }
            // Already showing -> update content in-place and snap back cleanly if mid-drag
            currentView.bind(title, text, appLabel, avatarIcon, appIcon, contentIntent, packageName, actions, coalesceCount, thumbnailBitmap)
            currentView.playEntranceMotion(durationMs)
            currentView.animate()
                .translationX(0f).translationY(0f).rotation(0f).alpha(1f)
                .scaleX(1.03f).scaleY(1.03f)
                .setDuration(110)
                .withEndAction {
                    currentView.animate().scaleX(1.0f).scaleY(1.0f).setDuration(140).start()
                }.start()

            scheduleAutoDismiss(durationMs)
            return
        }

        // If previous view was in the process of dismissing, clean it up
        if (currentView != null) {
            runCatching { wm.removeViewImmediate(currentView) }
            activeView = null
            isDismissing = false
        }

        coalesceCount = 1
        activePkg = packageName

        val bannerView = LiquidGlassBannerView(context)
        bannerView.bind(title, text, appLabel, avatarIcon, appIcon, contentIntent, packageName, actions, coalesceCount, thumbnailBitmap)
        bannerView.onDismissRequested = { dismiss(0f) }
        bannerView.onSwipeDismissRequested = { dirX -> dismiss(dirX) }
        bannerView.onTouchHoldChanged = { held ->
            if (held) pauseAutoDismiss() else resumeAutoDismiss()
        }

        val dm = context.resources.displayMetrics
        val (screenWidth, statusBarTop) = computeWindowMetrics(wm, context)
        val targetWidth = min((screenWidth * 0.88f).toInt(), (376 * dm.density).toInt())
        // Offset cleanly below the status bar when visible, or hug top edge in fullscreen landscape
        val topMargin = if (statusBarTop > 0) {
            statusBarTop + Math.round(12 * dm.density)
        } else {
            Math.round(10 * dm.density)
        }

        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED

        val params = WindowManager.LayoutParams(
            targetWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = topMargin
        }

        // Initial entrance state (expanding outward directly from the punch-hole camera)
        bannerView.translationY = -dp(context, 30f)
        bannerView.scaleX = 0.45f
        bannerView.scaleY = 0.25f
        bannerView.alpha = 0f

        wm.addView(bannerView, params)
        activeView = bannerView

        // Spring entrance animation expanding smoothly from the camera cutout
        bannerView.animate()
            .translationY(0f)
            .scaleX(1.0f)
            .scaleY(1.0f)
            .alpha(1.0f)
            .setInterpolator(OvershootInterpolator(0.9f))
            .setDuration(320)
            .start()
        bannerView.playEntranceMotion(durationMs)

        scheduleAutoDismiss(durationMs)
    }

    private fun computeWindowMetrics(wm: WindowManager, context: Context): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = wm.currentWindowMetrics
            val width = metrics.bounds.width()
            val insets = metrics.windowInsets
            val statusVisible = insets.isVisible(WindowInsets.Type.statusBars())
            val topInset = if (statusVisible) {
                insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
            } else {
                0
            }
            width to topInset
        } else {
            val dm = context.resources.displayMetrics
            dm.widthPixels to getStatusBarHeight(context)
        }
    }

    private fun scheduleAutoDismiss(durationMs: Long) {
        val runnable = Runnable { dismiss() }
        autoDismissRunnable = runnable
        mainHandler.postDelayed(runnable, durationMs)
    }

    fun dismiss(swipeDirX: Float = 0f) {
        mainHandler.post {
            val view = activeView ?: return@post
            if (isDismissing) return@post
            isDismissing = true

            autoDismissRunnable?.let { mainHandler.removeCallbacks(it) }
            autoDismissRunnable = null

            val anim = if (swipeDirX != 0f) {
                val targetX = if (swipeDirX > 0f) view.resources.displayMetrics.widthPixels * 0.9f
                else -view.resources.displayMetrics.widthPixels * 0.9f
                view.animate()
                    .translationX(targetX)
                    .rotation(if (swipeDirX > 0f) 5f else -5f)
                    .alpha(0f)
                    .setInterpolator(AccelerateInterpolator(1.3f))
                    .setDuration(200)
            } else {
                val exitTargetY = -dp(view.context, 35f)
                view.animate()
                    .translationY(exitTargetY)
                    .scaleX(0.45f)
                    .scaleY(0.25f)
                    .alpha(0f)
                    .setInterpolator(AccelerateInterpolator(1.5f))
                    .setDuration(220)
            }

            anim.withEndAction {
                try {
                    if (view.isAttachedToWindow) {
                        windowManager?.removeViewImmediate(view)
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "Error removing banner view", t)
                }
                if (activeView === view) {
                    activeView = null
                    activePkg = null
                    coalesceCount = 1
                }
                isDismissing = false
            }.start()
        }
    }

    private fun getStatusBarHeight(context: Context): Int {
        val resourceId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resourceId > 0) context.resources.getDimensionPixelSize(resourceId)
        else Math.round(32 * context.resources.displayMetrics.density)
    }

    private fun dp(context: Context, v: Float): Float = v * context.resources.displayMetrics.density
}
