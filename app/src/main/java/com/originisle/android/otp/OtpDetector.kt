package com.originisle.android.otp

import java.util.regex.Pattern

/**
 * Pulls a one-time login / verification code out of a notification's text ("Your code is 482913",
 * "G-123456 is your Google verification code", "Mã xác thực OTP của bạn là 482913").
 *
 * A code only counts when a code-ish keyword sits near it — a bare number in a chat message, an
 * order number or a price must never turn into a login-code card.
 */
object OtpDetector {

    /** How far (in chars) a candidate may sit from the nearest keyword and still count. */
    private const val MAX_DISTANCE = 60

    /**
     * Compiled without [Pattern.UNICODE_CHARACTER_CLASS] (unsupported on Android ART/ICU — throws
     * IllegalArgumentException at <clinit>). Uses explicit Unicode letter/digit lookarounds
     * (`\p{L}`, `\p{N}`) with [Pattern.UNICODE_CASE] so both Vietnamese accented ("Mã xác thực",
     * "ĐĂNG NHẬP", "mã bảo mật") and accentless bank SMS ("ma xac thuc", "smart otp", "ma bao mat")
     * match identically on Android 14–17 and desktop JVM.
     */
    private val KEYWORD = Pattern.compile(
        """(?<![\p{L}\p{N}_])(?:code|codes|otp|smart\s*otp|passcode|pin|verif[\p{L}\p{N}_]*|one[- ]time|2fa|mfa|login|log[- ]in|sign[- ]in|""" +
            """authenticat[\p{L}\p{N}_]*|confirm[\p{L}\p{N}_]*|c[oó]digo|codice|kod|bestätigung[\p{L}\p{N}_]*|v[ée]rification|""" +
            """verificaci[oó]n|verifica|password|""" +
            """mã|ma\s+(?:otp|xac\s*(?:thuc|nhan|minh)|bao\s*mat|dang\s*nhap|gd)|""" +
            """xác\s*(?:thực|nhận|minh)|xac\s*(?:thuc|nhan|minh)|bảo\s*mật|bao\s*mat|đăng\s*nhập|dang\s*nhap)(?![\p{L}\p{N}_])|验证码|認証|인증""",
        Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE,
    ).toRegex()

    /**
     * 4–8 digits, or two groups of 3–4 split by a space/dash ("123 456", "123-456"), optionally
     * with Google's "G-" prefix. Excludes account numbers ("TK 10293847"), decimals, times,
     * prices, percentages, durations ("60s", "5 phut"), and phone numbers.
     */
    private val CANDIDATE = Regex(
        """(?<![\d.,:/#+€$£¥-])(?<!\d[ -])(?<!\b(?:TK|STK|SD|GD)\s)(?:G-)?(\d{3,4}[ -]\d{3,4}|\d{4,8})""" +
            """(?!\d|[.,:]\d|[ -]\d|\s?[%€$£¥đ₫]|\s?(?:EUR|USD|GBP|CHF|VND|VNĐ|s|sec|min|phut|phút)(?![\p{L}\p{N}_]))""",
        RegexOption.IGNORE_CASE,
    )

    /** The code (digits only) in [text], or null if it doesn't read like a login code. */
    fun find(text: String): String? {
        val keywords = KEYWORD.findAll(text).map { it.range }.toList()
        if (keywords.isEmpty()) return null
        return CANDIDATE.findAll(text)
            .map { m -> m to keywords.minOf { k -> distance(m.range, k) } }
            .filter { (m, d) -> d <= MAX_DISTANCE && !looksLikeYear(m.groupValues[1]) }
            .minByOrNull { (_, d) -> d }
            ?.first?.groupValues?.get(1)
            ?.filter(Char::isDigit)
    }

    /** Gap between two ranges, 0 if they touch or overlap. */
    private fun distance(a: IntRange, b: IntRange): Int = when {
        a.last < b.first -> b.first - a.last
        b.last < a.first -> a.first - b.last
        else -> 0
    }

    /** "2026" next to "code" is far more often a date ("code valid until 2026") than a code. */
    private fun looksLikeYear(s: String): Boolean =
        s.length == 4 && s.toIntOrNull()?.let { it in 1990..2099 } == true
}
