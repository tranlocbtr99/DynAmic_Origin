package com.originisle.android.cards

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.service.notification.StatusBarNotification
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.app.NotificationCompat
import com.originisle.android.R
import com.originisle.android.island.OriginIslandConstants
import com.originisle.android.island.PlaygroundService
import com.originisle.android.service.IconCache

/**
 * A one-off message (WhatsApp, Instagram, X, Messenger, Snapchat, SMS…, and any other plain
 * notification) as a chat bubble on the island:
 *
 *  - **Pill**: split around the camera the way Apple's Dynamic Island and OPPO's Fluid Cloud do —
 *    who on the left (avatar + name), what they said on the right (the message, as wide as the
 *    right half allows; vivo ellipsizes past that and scrolls it once when a new one lands).
 *  - **Card**: sender (or group) as the title, the full latest message, the avatar, and
 *    "WhatsApp · 3 new messages" underneath. Tapping opens the conversation.
 *
 * MessagingStyle notifications give the real sender, avatar and group; anything else falls back to
 * title/text, which is how X, Snapchat and Instagram's activity notifications are built.
 */
object MessageCard {

    /** Long enough for the island to ellipsize itself; short enough to keep the parcel small. */
    private const val LINE_MAX_CHARS = 60
    /**
     * Room for the name left of the camera. vivo gives each half 101dp; minus the camera gap,
     * padding, the 20dp avatar and its spacing that leaves ~53dp of 12dp text (SystemUIPlugin
     * dimens). vivo marquees any left text that overflows, which next to a scrolling message is too
     * much motion — so the name is ellipsized to fit here and never scrolls.
     */
    private const val NAME_WIDTH_DP = 48f
    private const val NAME_TEXT_DP = 12f

    internal data class Message(
        val sender: String,
        val text: String,
        val group: String?,
        val avatar: Icon?,
        val count: Int,
    )

    fun post(context: Context, sbn: StatusBarNotification, appLabel: String) {
        val n = sbn.notification
        val id = IconCache.castIdFor(sbn)
        val msg = read(context, sbn, appLabel)

        val appIcon = runCatching {
            Icon.createWithResource(sbn.packageName, context.packageManager.getApplicationInfo(sbn.packageName, 0).icon)
        }.getOrNull()
        val face = parcelSafeIcon(context, msg.avatar) ?: appIcon
        n.smallIcon?.let { IconCache.activeSmallIcons[id] = it }

        val isVi = com.originisle.android.ui.Lang.isVi(context)
        val prefs = context.getSharedPreferences(com.originisle.android.ui.PREFS_NAME, Context.MODE_PRIVATE)
        val privacyLockscreen = prefs.getBoolean("cast_privacy_lockscreen", false)
        val isLocked = context.getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true
        val maskContent = privacyLockscreen && isLocked

        // Group chats keep just the sender on the pill (the group is the card's title).
        val top = msg.sender
        val displayTitle = if (maskContent) appLabel else (msg.group ?: msg.sender)
        val displayBody = if (maskContent) {
            if (isVi) "Có tin nhắn mới" else "New message"
        } else {
            if (msg.group != null) "${msg.sender}: ${msg.text}" else msg.text
        }
        val subtext = if (msg.count > 1) {
            if (isVi) "$appLabel · ${msg.count} tin nhắn mới" else "$appLabel · ${msg.count} new messages"
        } else appLabel

        val baseButtons = if (maskContent) emptyList() else GenericCard.shownActions(context, n)
        val buttons = ArrayList<Notification.Action>()
        if (!maskContent) {
            val remoteReply = n.actions?.firstOrNull { a ->
                a.actionIntent != null && !a.remoteInputs.isNullOrEmpty()
            }
            if (remoteReply != null) {
                IconCache.activeReplyActions[id] = remoteReply
                val replyIntent = Intent(context, com.originisle.android.ui.QuickReplyActivity::class.java).apply {
                    putExtra(com.originisle.android.ui.QuickReplyActivity.EXTRA_CAST_ID, id)
                    putExtra(com.originisle.android.ui.QuickReplyActivity.EXTRA_SENDER, displayTitle)
                    putExtra(com.originisle.android.ui.QuickReplyActivity.EXTRA_PREVIEW, displayBody)
                    putExtra(com.originisle.android.ui.QuickReplyActivity.EXTRA_APP_LABEL, appLabel)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val replyPi = android.app.PendingIntent.getActivity(
                    context,
                    id + 50000,
                    replyIntent,
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
                )
                buttons.add(
                    Notification.Action.Builder(
                        Icon.createWithResource(context, R.drawable.ic_chat),
                        if (isVi) "Trả lời" else "Reply",
                        replyPi,
                    ).build(),
                )
            }
            buttons.addAll(baseButtons)
        }
        val finalButtons = buttons.take(3)
        val clickIntent = n.contentIntent ?: fallbackClickIntent(context, sbn.packageName)

        val pictureBmp = if (!maskContent) {
            runCatching {
                val raw = n.extras.getParcelable(Notification.EXTRA_PICTURE, Bitmap::class.java)
                if (raw != null && !raw.isRecycled) downscaleThumbnail(raw, 160) else null
            }.getOrNull()
        } else null

        val bannerHandled = !maskContent && com.originisle.android.banner.LiquidGlassBannerManager.isBannerEnabled(context)
        if (bannerHandled) {
            com.originisle.android.banner.LiquidGlassBannerManager.show(
                context = context,
                title = displayTitle,
                text = displayBody,
                appLabel = appLabel,
                avatarIcon = face,
                appIcon = appIcon,
                contentIntent = clickIntent,
                packageName = sbn.packageName,
                actions = finalButtons,
                thumbnailBitmap = pictureBmp,
            )
        }

        val edgeGlowOn = prefs.getBoolean("cast_edge_glow_enabled", true)
        val brandColor = if (edgeGlowOn) com.originisle.android.banner.AppBrandColors.hexFor(sbn.packageName) else null

        val intent = Intent(context, PlaygroundService::class.java).apply {
            action = PlaygroundService.ACTION_START
            putExtra("id", id)
            putExtra("is_ongoing", false)
            putExtra("ltmori_message_card", true)
            putExtra("is_liquid_glass_handled", bannerHandled)
            putExtra("oi_scene", "NAVIGATION")
            putExtra("oi_template",
                if (finalButtons.isNotEmpty()) OriginIslandConstants.TEMPLATE_BUTTONS // 8
                else OriginIslandConstants.TEMPLATE_BASE, // 4
            )
            putExtra("title", displayTitle)
            putExtra("text", displayBody)
            putExtra("subtext", subtext)
            putExtra("source_app", appLabel)
            putExtra("source_pkg", sbn.packageName)
            putExtra("oi_force_show", true)
            putExtra("oi_force_show_card", true)
            brandColor?.let { putExtra("oi_light_color", it) }

            putExtra("oi_left_content", if (maskContent) appLabel.clip(10) else shortName(context, top))
            face?.let {
                putExtra("oi_left_icon", it)
                putExtra("oi_large_icon", it)
            }
            putExtra("oi_right_template", OriginIslandConstants.TEMPLATE_RIGHT_ISLAND_TEXT_ICON) // 4
            if (appIcon != null) {
                putExtra("oi_right_icon", appIcon)
                putExtra("oi_show_right_icon", true)
                putExtra("oi_sub_image", appIcon)
            } else {
                putExtra("oi_show_right_icon", false)
            }
            val rightPreview = if (maskContent) {
                if (isVi) "Tin mới" else "New"
            } else if (msg.count > 1) {
                "+${msg.count}"
            } else {
                msg.text.clip(LINE_MAX_CHARS)
            }
            putExtra("oi_right_content", rightPreview)
            putExtra("status_chip_text", rightPreview)
            putExtra("icon_res", R.mipmap.ic_launcher_round)
            putExtra("when", n.`when`)
            putExtra("source_content_intent", clickIntent)
            if (finalButtons.isNotEmpty()) putParcelableArrayListExtra("actions", ArrayList(finalButtons))
        }
        PlaygroundService.safeStart(context, intent)
    }

    /** Sender, text, group and avatar — from MessagingStyle when there is one, else title/text. */
    internal fun read(context: Context, sbn: StatusBarNotification, appLabel: String): Message {
        val n = sbn.notification
        val extras = n.extras
        val title = extras.getCharSequence(NotificationCompat.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val body = (extras.getCharSequence(NotificationCompat.EXTRA_TEXT)?.toString()?.trim().orEmpty())
            .ifBlank { extras.getCharSequence(NotificationCompat.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty() }
            .ifBlank { extras.getCharSequence(NotificationCompat.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty() }
        val largeIcon = when (val large = extras.get(NotificationCompat.EXTRA_LARGE_ICON)) {
            is Icon -> large
            is Bitmap -> Icon.createWithBitmap(shrinkForIcon(large))
            else -> null
        }

        val style = runCatching { NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n) }.getOrNull()
        val last = style?.messages?.lastOrNull()
        if (style != null && last != null) {
            val sender = last.person?.name?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                ?: style.user.name?.toString()?.trim()?.takeIf { last.person == null && it.isNotEmpty() }
                ?: title.ifBlank { appLabel }
            val group = style.conversationTitle?.toString()?.trim()
                ?.takeIf { it.isNotEmpty() && style.isGroupConversation && it != appLabel }
            val avatar = last.person?.icon?.let { runCatching { it.toIcon(context) }.getOrNull() } ?: largeIcon
            val text = last.text?.toString()?.trim().orEmpty().ifBlank { body }
            // A message count of 1 per notification is normal; apps that stack several unread
            // messages into one notification put them all in `messages`.
            return Message(sender, text.ifBlank { "New message" }, group, avatar, style.messages.size)
        }

        // Not MessagingStyle (X, Snapchat, Instagram activity, most non-chat apps): title is who /
        // what, text is the message.
        return Message(
            sender = title.ifBlank { appLabel },
            text = body.ifBlank { title }.ifBlank { "New notification" },
            group = null,
            avatar = largeIcon,
            count = 1,
        )
    }

    /**
     * First name only when the full name doesn't fit (Apple does the same), then ellipsized to the
     * measured width. Phone numbers ("+33 6 12…") aren't split into words.
     */
    internal fun shortName(context: Context, name: String): String {
        val density = context.resources.displayMetrics.density
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = NAME_TEXT_DP * density
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val room = NAME_WIDTH_DP * density
        val full = name.replace('\n', ' ').trim()
        val picked = pickCompactName(full, tooWide = paint.measureText(full) > room, preferLastWord = com.originisle.android.ui.Lang.isVi(context))
        return TextUtils.ellipsize(picked, paint, room, TextUtils.TruncateAt.END).toString()
    }

    /**
     * Picks the most recognizable part of a name when the full name doesn't fit on the pill:
     * - For Vietnamese/Asian multi-word names (e.g. "Nguyễn Văn Hùng"), pick the given name ("Hùng")
     *   rather than the family name ("Nguyễn").
     * - For Western names, keep the first word.
     * - Phone numbers ("+84 912…") are never split.
     */
    internal fun pickCompactName(full: String, tooWide: Boolean, preferLastWord: Boolean): String {
        if (!tooWide) return full
        val parts = full.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.size < 2) return full
        if (!parts.first().first().isLetter()) return full
        return if (preferLastWord && parts.last().length >= 2 && parts.last().first().isLetter()) {
            parts.last()
        } else if (parts.first().length >= 2) {
            parts.first()
        } else {
            full
        }
    }

    private fun downscaleThumbnail(src: Bitmap, maxDim: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= 0 || h <= 0) return src
        if (w <= maxDim && h <= maxDim) return src
        val scale = maxDim.toFloat() / maxOf(w, h).toFloat()
        val dstW = (w * scale).toInt().coerceAtLeast(1)
        val dstH = (h * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, dstW, dstH, true)
    }

    private fun String.clip(max: Int): String =
        replace('\n', ' ').let { if (it.length > max) it.take(max - 1) + "…" else it }
}
