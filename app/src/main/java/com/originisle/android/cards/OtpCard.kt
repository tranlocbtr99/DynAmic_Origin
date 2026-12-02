package com.originisle.android.cards

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Handler
import android.os.Looper
import android.service.notification.StatusBarNotification
import com.originisle.android.R
import com.originisle.android.island.OriginIslandConstants
import com.originisle.android.island.PlaygroundService
import com.originisle.android.service.CopyCodeReceiver
import com.originisle.android.service.IconCache

/**
 * Login / verification code card: the code big on the card and in the pill, and tapping either
 * (or the "Copy" capsule) copies it — see [CopyCodeReceiver], which also takes the card down.
 *
 * Shown even in "Live only" mode, where the plain message carrying it would otherwise be filtered
 * out; it's the one kind of message you're always waiting on.
 */
object OtpCard {

    /** Codes go stale fast; don't leave one sitting on the island. */
    private const val HOLD_MS = 120_000L

    private val handler = Handler(Looper.getMainLooper())

    fun post(context: Context, sbn: StatusBarNotification, code: String, appLabel: String) {
        val app = context.applicationContext
        val id = IconCache.castIdFor(sbn)
        val appIcon = runCatching {
            Icon.createWithResource(sbn.packageName, app.packageManager.getApplicationInfo(sbn.packageName, 0).icon)
        }.getOrNull()

        val copy = PendingIntent.getBroadcast(
            app, id,
            Intent(app, CopyCodeReceiver::class.java)
                .putExtra(CopyCodeReceiver.EXTRA_CODE, code)
                .putExtra("cast_id", id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val isVi = com.originisle.android.ui.Lang.isVi(app)
        val copyAction = Notification.Action.Builder(
            Icon.createWithResource(app, R.drawable.ic_key), if (isVi) "Sao chép mã" else "Copy", copy,
        ).build()

        val bannerHandled = com.originisle.android.banner.LiquidGlassBannerManager.isBannerEnabled(app)
        if (bannerHandled) {
            val bannerTitle = if (isVi) "Mã xác thực: ${spaced(code)}" else "Verification code: ${spaced(code)}"
            val bannerSub = if (isVi) "Chạm để sao chép mã · $appLabel" else "Tap to copy code · $appLabel"
            com.originisle.android.banner.LiquidGlassBannerManager.show(
                context = app,
                title = bannerTitle,
                text = bannerSub,
                appLabel = appLabel,
                avatarIcon = appIcon,
                appIcon = appIcon,
                contentIntent = copy,
                packageName = sbn.packageName,
                actions = listOf(copyAction),
            )
        }

        val intent = Intent(app, PlaygroundService::class.java).apply {
            action = PlaygroundService.ACTION_START
            putExtra("id", id)
            putExtra("ltmori_message_card", true)
            putExtra("is_liquid_glass_handled", bannerHandled)
            putExtra("oi_scene", "NAVIGATION")
            putExtra("oi_template", OriginIslandConstants.TEMPLATE_BUTTONS) // 8 — shows Copy Code button clearly
            putExtra("oi_right_template", OriginIslandConstants.TEMPLATE_RIGHT_ISLAND_CAPSULE_TEXT) // 6
            putExtra("oi_light_color", "#FF34C759")
            putExtra("title", spaced(code))
            putExtra("text", if (isVi) "Mã xác thực · $appLabel" else "Login code · $appLabel")
            putExtra("source_app", appLabel)
            putExtra("source_pkg", sbn.packageName)
            putExtra("oi_left_content", "")
            putExtra("oi_right_content", code)
            putExtra("status_chip_text", code)
            putExtra("icon_res", R.drawable.ic_key)
            appIcon?.let {
                putExtra("oi_left_icon", it)
                putExtra("oi_large_icon", it)
            }
            putParcelableArrayListExtra("actions", arrayListOf(copyAction))
            // The whole card copies: that's the one thing anyone tapping a code wants.
            putExtra("source_content_intent", copy)
            putExtra("oi_force_show", true)
        }
        PlaygroundService.safeStart(app, intent)

        handler.postDelayed({ cancel(app, id) }, HOLD_MS)
    }

    fun cancel(context: Context, id: Int) {
        PlaygroundService.safeStart(context, 
            Intent(context, PlaygroundService::class.java)
                .setAction(PlaygroundService.ACTION_CANCEL)
                .putExtra("id", id)
                .putExtra("oi_scene", "NAVIGATION"),
        )
    }

    /** "482913" -> "482 913", easier to read off the card; 4–5 digit codes stay as they are. */
    private fun spaced(code: String): String =
        if (code.length >= 6) code.chunked((code.length + 1) / 2).joinToString(" ") else code
}
