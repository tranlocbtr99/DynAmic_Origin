package com.originisle.android.cards

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Handler
import android.os.Looper
import com.originisle.android.R
import com.originisle.android.banner.LiquidGlassBannerManager
import com.originisle.android.island.OriginIslandConstants
import com.originisle.android.island.PlaygroundService
import com.originisle.android.ui.Lang
import java.util.concurrent.ConcurrentHashMap

/**
 * Apple-Pay / Smart Bank Balance card for the OriginIsland & Liquid Glass.
 * Distinguishes Incoming money (Green) vs Outgoing transfer/payment (Coral/Blue),
 * respects Liquid Glass banner mode (no double popup) and hides duplicate shade entries.
 */
object PaymentCard {

    private const val GREEN = "#FF34C759"
    private const val OUTGOING_ACCENT = "#FFFF6B5E"
    private const val WHITE = "#FFFFFFFF"

    private const val PROCESS_MS = 750L
    private const val HOLD_MS = 6000L

    private val handler = Handler(Looper.getMainLooper())
    private val pendingTasks = ConcurrentHashMap<Int, List<Runnable>>()

    fun post(
        context: Context,
        id: Int,
        appIcon: Icon?,
        amount: String,
        merchant: String,
        appLabel: String,
        clickResp: PendingIntent?,
        isIncoming: Boolean = false,
        packageName: String? = null,
    ) {
        val app = context.applicationContext
        val isVi = Lang.isVi(app)
        val accent = if (isIncoming) GREEN else OUTGOING_ACCENT
        val doneTitle = amount.ifBlank {
            if (isVi) (if (isIncoming) "Đã nhận tiền" else "Đã thanh toán")
            else (if (isIncoming) "Received" else "Paid")
        }
        val sub = if (isVi) {
            if (isIncoming) "Nhận tiền · $appLabel" else "Chuyển khoản · $appLabel"
        } else {
            if (isIncoming) "Received · $appLabel" else "Paid with $appLabel"
        }

        // Cancel any previous animations/dismiss timers for this same card id
        pendingTasks.remove(id)?.forEach { handler.removeCallbacks(it) }

        val bannerHandled = LiquidGlassBannerManager.isBannerEnabled(app)
        if (bannerHandled) {
            LiquidGlassBannerManager.show(
                context = app,
                title = "$doneTitle · $appLabel",
                text = merchant.ifBlank { sub },
                appLabel = appLabel,
                avatarIcon = appIcon,
                appIcon = appIcon,
                contentIntent = clickResp,
                packageName = packageName,
            )
        }

        // Phase 1 — processing (spinner)
        startService(
            app, id,
            title = if (isVi) "Đang xử lý…" else "Processing…",
            content = amount.ifBlank { merchant },
            subtext = sub,
            appIcon = appIcon,
            clickResp = clickResp,
            generating = 1,
            iconStatus = -1,
            rightTemplate = OriginIslandConstants.TEMPLATE_RIGHT_ISLAND_LOADING,
            chip = "",
            accentColor = accent,
            bannerHandled = bannerHandled,
        )

        // Phase 2 — done (tick + colored glow)
        val phase2 = Runnable {
            startService(
                app, id,
                title = doneTitle,
                content = merchant,
                subtext = sub,
                appIcon = appIcon,
                clickResp = clickResp,
                generating = 0,
                iconStatus = OriginIslandConstants.ICON_STATUS_SUCCESS,
                rightTemplate = OriginIslandConstants.TEMPLATE_RIGHT_ISLAND_CAPSULE_TEXT,
                chip = if (isIncoming) "↓" else "✓",
                accentColor = accent,
                bannerHandled = bannerHandled,
            )
        }

        val dismiss = Runnable {
            pendingTasks.remove(id)
            PlaygroundService.safeStart(
                app,
                Intent(app, PlaygroundService::class.java)
                    .setAction(PlaygroundService.ACTION_CANCEL)
                    .putExtra("id", id)
                    .putExtra("oi_scene", "NAVIGATION"),
            )
        }

        pendingTasks[id] = listOf(phase2, dismiss)
        handler.postDelayed(phase2, PROCESS_MS)
        handler.postDelayed(dismiss, PROCESS_MS + HOLD_MS)
    }

    private fun startService(
        context: Context,
        id: Int,
        title: String,
        content: String,
        subtext: String,
        appIcon: Icon?,
        clickResp: PendingIntent?,
        generating: Int,
        iconStatus: Int,
        rightTemplate: Int,
        chip: String,
        accentColor: String,
        bannerHandled: Boolean,
    ) {
        val intent = Intent(context, PlaygroundService::class.java).apply {
            action = PlaygroundService.ACTION_START
            putExtra("id", id)
            putExtra("ltmori_message_card", true)
            putExtra("is_liquid_glass_handled", bannerHandled)
            putExtra("oi_scene", "NAVIGATION")
            putExtra("oi_template", OriginIslandConstants.TEMPLATE_BASE)
            putExtra("oi_right_template", rightTemplate)
            putExtra("title", title)
            putExtra("text", content)
            putExtra("subtext", subtext)
            putExtra("oi_left_content", title)
            putExtra("oi_right_content", chip)
            putExtra("status_chip_text", chip)
            appIcon?.let {
                putExtra("oi_large_icon", it)
                putExtra("oi_left_icon", it)
            }
            putExtra("icon_res", R.drawable.ic_payment)
            putExtra("oi_generating_status", generating)
            putExtra("oi_icon_status_type", iconStatus)
            putExtra("oi_bg_color", accentColor)
            putExtra("oi_fg_color", if (chip.isNotEmpty()) WHITE else accentColor)
            putExtra("oi_light_color", accentColor)
            putExtra("oi_force_show", !bannerHandled)
            putExtra("oi_dismiss_when_kill", true)
            clickResp?.let { putExtra("click_resp", it) }
        }
        PlaygroundService.safeStart(context, intent)
    }
}
