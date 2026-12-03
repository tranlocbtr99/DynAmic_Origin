package com.originisle.android

import android.app.Application
import android.content.Intent
import android.os.Build
import android.os.Process
import androidx.appcompat.app.AppCompatDelegate
import com.originisle.android.island.OriginIslandBuilder
import com.originisle.android.service.NotificationCastListener
import com.originisle.android.sports.SportsFeed
import com.originisle.android.ui.CrashReportActivity
import java.io.File
import kotlin.system.exitProcess

class OriginIsleApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (getProcessName().endsWith(":crash")) return

        val prevHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val report = buildString {
                appendLine("LTMori 3.3.0-beta9 (code 154)")
                appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
                appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
                appendLine("ROM: ${Build.DISPLAY}")
                appendLine("Thread: ${thread.name}")
                appendLine()
                append(throwable.stackTraceToString())
            }
            runCatching {
                val outDir = getExternalFilesDir(null) ?: filesDir
                File(outDir, "last_crash.txt").writeText(report)
            }
            val launched = runCatching {
                val intent = Intent(this, CrashReportActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    putExtra(CrashReportActivity.EXTRA_REPORT, report.take(24_000))
                }
                startActivity(intent)
                true
            }.getOrDefault(false)

            if (launched) {
                Process.killProcess(Process.myPid())
                exitProcess(10)
            } else {
                prevHandler?.uncaughtException(thread, throwable)
            }
        }
        runCatching { AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES) }
        runCatching { SportsFeed.init(this) }
        runCatching { OriginIslandBuilder.grantScenes(this) }
        // Every process start, not just the UI's: a service restart is the likeliest way back in
        // after the kill that could have left the component half-toggled.
        runCatching { NotificationCastListener.ensureEnabled(this) }
        runCatching { com.aikeybridge.guard.BankGuard.sync(this) }
    }
}
