package com.originisle.android.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import com.aikeybridge.guard.BankGuard
import com.aikeybridge.service.AssistantAccessibilityService
import com.aikeybridge.shell.ShizukuShell
import com.originisle.android.ui.PREFS_NAME
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Manages incoming call handling for LTMori Dynamic Island.
 * Allows displaying incoming calls on the island without disrupting the user with a full-screen takeover.
 */
object LtmCallManager {
    private const val TAG = "LtmCallManager"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeCalls = ConcurrentHashMap.newKeySet<String>()
    private val suppressedCalls = ConcurrentHashMap.newKeySet<String>()

    fun onNotificationPosted(context: Context, sbn: StatusBarNotification, isCall: Boolean) {
        if (!isCall) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val suppressFullScreen = prefs.getBoolean("cast_call_island_only", false)

        activeCalls.add(sbn.key)

        // Never minimize an already-answered ongoing call (indicated by a ticking call chronometer)
        val isAnsweredCall = sbn.notification.extras.getBoolean(NotificationCompat.EXTRA_SHOW_CHRONOMETER, false)
        if (isAnsweredCall) return

        // Suppress at most ONCE per incoming call notification key so we never kick the user back
        // to Home if they intentionally tap the island to open the call UI.
        if (!suppressedCalls.add(sbn.key)) return

        Log.i(TAG, "Incoming call detected from ${sbn.packageName}. suppressFullScreen=$suppressFullScreen")

        if (suppressFullScreen) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val isScreenInteractive = pm?.isInteractive ?: true

            // If the user is actively using their phone (screen is unlocked / on), suppress the full-screen popup
            if (isScreenInteractive) {
                mainHandler.postDelayed({
                    val accessibility = AssistantAccessibilityService.activeService
                    val callPkgs = setOf(
                        sbn.packageName,
                        "com.android.incallui",
                        "com.android.phone",
                        "com.google.android.dialer",
                        "com.vivo.incallui",
                        "com.bbk.incallui",
                        "com.vivo.telecom",
                        "com.zing.zalo",
                        "com.facebook.orca",
                        "org.telegram.messenger",
                        "com.whatsapp"
                    )

                    val currentTop = AssistantAccessibilityService.lastWindowPackage
                        ?: BankGuard.getForegroundPackage(context)

                    // Only minimize if we positively know a call package is in the foreground.
                    // If currentTop is null or another app, NEVER press HOME (would exit user's active app/game).
                    if (currentTop == null || currentTop !in callPkgs) {
                        Log.i(TAG, "Full-screen call not in foreground (currentTop=$currentTop). Skipping HOME.")
                        return@postDelayed
                    }

                    // If the call app DID pop up into the foreground, minimize it back to the island
                    if (accessibility != null) {
                        Log.i(TAG, "Suppressing full-screen call window ($currentTop) via AccessibilityService HOME action")
                        accessibility.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                    } else if (LtmVivoOptimizer.isShizukuAvailable(context)) {
                        Log.i(TAG, "Suppressing full-screen call window ($currentTop) via Shizuku shell HOME keyevent")
                        scope.launch {
                            ShizukuShell(context).exec("input keyevent 3")
                        }
                    }
                }, 300)
            }
        }
    }

    fun onNotificationRemoved(context: Context, sbn: StatusBarNotification) {
        activeCalls.remove(sbn.key)
        suppressedCalls.remove(sbn.key)
    }

    fun hasActiveCall(): Boolean = activeCalls.isNotEmpty()
}
