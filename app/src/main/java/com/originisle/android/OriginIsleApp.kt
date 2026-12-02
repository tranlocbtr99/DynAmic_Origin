package com.originisle.android

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import com.originisle.android.island.OriginIslandBuilder
import com.originisle.android.service.NotificationCastListener
import com.originisle.android.sports.SportsFeed
import java.io.File

class OriginIsleApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val prevHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val outDir = getExternalFilesDir(null) ?: filesDir
                File(outDir, "last_crash.txt").writeText(
                    "Thread: ${thread.name}\n${throwable.stackTraceToString()}",
                )
            }
            prevHandler?.uncaughtException(thread, throwable)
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
