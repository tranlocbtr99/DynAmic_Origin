package com.originisle.android.banner

import android.graphics.Color

/**
 * Resolves brand accent colors for popular apps used on Vivo OriginOS (Vietnam + Global).
 * Used for both SuperX Island Edge Glow (`oi_light_color`) and Liquid Glass "Dynamic Tint" theme.
 */
object AppBrandColors {
    private val PACKAGE_COLORS = mapOf(
        "com.zing.zalo" to "#FF0068FF",
        "com.facebook.orca" to "#FF0084FF",
        "com.facebook.katana" to "#FF1877F2",
        "org.telegram.messenger" to "#FF26A5E4",
        "org.telegram.messenger.web" to "#FF26A5E4",
        "com.whatsapp" to "#FF25D366",
        "com.instagram.android" to "#FFE1306C",
        "com.zhiliaoapp.musically" to "#FFFF0050",
        "com.ss.android.ugc.trill" to "#FFFF0050",
        "com.google.android.youtube" to "#FFFF0000",
        "com.google.android.gm" to "#FFEA4335",
        "com.google.android.apps.messaging" to "#FF1A73E8",
        "com.shopee.vn" to "#FFEE4D2D",
        "com.lazada.android" to "#FF0F146D",
        "com.grabtaxi.passenger" to "#FF00B14F",
        "com.be.user" to "#FFFFC400",
        "com.mservice.momotransfer" to "#FFD82D8B",
        "vn.com.vng.zalopay" to "#FF008FE5",
        "com.vng.zalopay" to "#FF008FE5",
        "com.VCB" to "#FF007A33",
        "vn.com.techcombank.bb.app" to "#FFE60012",
        "vn.com.techcombank.mb.online" to "#FFE60012",
        "com.mbmobile" to "#FF141ED2",
        "com.vnpay.bidv" to "#FF005BAA",
        "com.spotify.music" to "#FF1DB954",
        "com.zing.mp3" to "#FF7200A1",
        "com.discord" to "#FF5865F2",
        "com.twitter.android" to "#FF1DA1F2",
        "com.viber.voip" to "#FF7360F2",
    )

    fun hexFor(packageName: String?): String? {
        if (packageName.isNullOrBlank()) return null
        PACKAGE_COLORS[packageName]?.let { return it }
        val lower = packageName.lowercase()
        return when {
            lower.contains("zalo") -> "#FF0068FF"
            lower.contains("shopee") -> "#FFEE4D2D"
            lower.contains("momo") -> "#FFD82D8B"
            lower.contains("bank") || lower.contains("vcb") || lower.contains("bidv") -> "#FF34C759"
            lower.contains("mail") || lower.contains("gmail") -> "#FFEA4335"
            lower.contains("music") || lower.contains("spotify") -> "#FF1DB954"
            else -> null
        }
    }

    fun colorIntFor(packageName: String?): Int {
        val hex = hexFor(packageName) ?: return Color.parseColor("#FF5E9EFF")
        return runCatching { Color.parseColor(hex) }.getOrDefault(Color.parseColor("#FF5E9EFF"))
    }
}
