package com.originisle.android.service

import android.app.Notification
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.NotificationListenerService.Ranking
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.originisle.android.cards.ChargingCard
import com.originisle.android.cards.EarbudsCard
import com.originisle.android.cards.FlashlightCard
import com.originisle.android.cards.GenericCard
import com.originisle.android.cards.MediaCard
import com.originisle.android.cards.MessageCard
import com.originisle.android.cards.NavigationCard
import com.originisle.android.cards.OtpCard
import com.originisle.android.cards.PaymentCard
import com.originisle.android.cards.PrivacyCard
import com.originisle.android.cards.SportsCard
import com.originisle.android.cards.fallbackClickIntent
import com.originisle.android.island.PlaygroundService
import com.originisle.android.log.CastLog
import com.originisle.android.otp.OtpDetector
import com.originisle.android.sports.SportsFeed
import com.originisle.android.sports.SportsParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Listens to every notification on the device and re-casts eligible ones into the OriginIsland.
 *
 * This class owns only the CAST/SKIP DECISION for each notification — which kind of card (if any)
 * it becomes, and why one wasn't posted. The actual card is built and posted by the type-specific
 * object in `cards/` ([GenericCard], [MediaCard], [PaymentCard], [SportsCard]); [IconCache] is the
 * state they + [MediaControlReceiver] share.
 */
class NotificationCastListener : NotificationListenerService() {

    /** Outcome of [forceRebind], so callers can tell the user something truthful. */
    enum class RebindResult { REBINDING, ALREADY_CONNECTED, NO_ACCESS, FAILED }

    companion object {
        /** The bound listener instance, or null if the service isn't connected. */
        @Volatile
        var instance: NotificationCastListener? = null

        /** Health signals for the in-app status line. 0 = never. */
        @Volatile
        var connectedAt: Long = 0L
        @Volatile
        var lastEventAt: Long = 0L

        /**
         * Force the system to re-bind this listener after the process was killed (OriginOS kills it
         * on swipe-away), and report whether a rebind could even be attempted.
         *
         * [NotificationListenerService.requestRebind] alone is NOT enough — the whole reason the
         * Reconnect button did nothing. It early-returns unless the component was explicitly
         * snoozed by [requestUnbind], and a process kill never snoozes it, so the system still
         * believes we're bound. Toggling the component's enabled state instead fires
         * ACTION_PACKAGE_CHANGED, which makes NotificationManagerService rebind every
         * approved-but-unbound listener. The grant lives in Settings.Secure keyed by component and
         * survives the toggle; DONT_KILL_APP keeps our own process up across it.
         */
        fun forceRebind(context: Context): RebindResult {
            val component = ComponentName(context.applicationContext, NotificationCastListener::class.java)
            if (!NotificationManagerCompat.getEnabledListenerPackages(context)
                    .contains(context.packageName)
            ) {
                return RebindResult.NO_ACCESS
            }
            if (instance != null) return RebindResult.ALREADY_CONNECTED
            // The rebind is asynchronous (it waits on a package broadcast), so a burst of callers —
            // onResume firing repeatedly while the listener is still down — must not keep tearing
            // down a binding that is already on its way up.
            val now = System.currentTimeMillis()
            if (now - lastRebindAt < REBIND_THROTTLE_MS) return RebindResult.REBINDING

            // Separate runCatching per step: the re-enable must be attempted even if the disable
            // threw. See [ensureEnabled] for why being left disabled is unrecoverable.
            val pm = context.applicationContext.packageManager
            val disabled = runCatching {
                pm.setComponentEnabledSetting(
                    component,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }.isSuccess
            val enabled = runCatching {
                pm.setComponentEnabledSetting(
                    component,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }.isSuccess
            // Only arm the throttle once the toggle actually landed, so a failure doesn't leave the
            // next 10s of taps reporting "rebinding" when nothing is.
            if (!disabled || !enabled) return RebindResult.FAILED
            lastRebindAt = now
            // After the toggle the component IS considered unbound, so this call is no longer a
            // no-op and can shortcut the wait for the package broadcast to land.
            runCatching { requestRebind(component) }
            return RebindResult.REBINDING
        }

        /**
         * Undo a [forceRebind] that only got halfway — the process can die between its two calls,
         * and DONT_KILL_APP only stops PackageManager from killing us, not OriginOS. A component
         * left DISABLED persists across reboots and never binds again, while the grant it's checked
         * against lives in Settings.Secure and still reads as granted, so the UI would show a
         * healthy listener forever. Called on every process start.
         */
        fun ensureEnabled(context: Context) {
            val pm = context.applicationContext.packageManager
            val component = ComponentName(context.applicationContext, NotificationCastListener::class.java)
            runCatching {
                if (pm.getComponentEnabledSetting(component) ==
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                ) {
                    Log.w(TAG, "listener component was left disabled by a partial rebind — re-enabling")
                    pm.setComponentEnabledSetting(
                        component,
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                        PackageManager.DONT_KILL_APP,
                    )
                }
            }
        }

        private const val PREFS = "experimental_prefs"
        private const val TAG = "NotificationCast"

        /** Minimum gap between component toggles in [forceRebind]. */
        private const val REBIND_THROTTLE_MS = 3_000L

        @Volatile
        private var lastRebindAt = 0L

        /** Framework/system packages whose notifications are background noise on Vivo OriginOS. */
        private val SYSTEM_PKGS = setOf(
            "android",
            "com.android.systemui",
            "com.android.shell",
            "com.vivo.upslide",
            "com.vivo.smartmultiwindow",
            "com.vivo.abe",
            "com.vivo.pem",
            "com.iqoo.powersaving",
            "com.vivo.daemonService",
            "com.vivo.pushservice",
            "com.bbk.updater",
            "com.vivo.appstore",
            "com.vivo.weather.provider",
        )

        /** Keywords identifying useful system notifications (Screen Recording, Hotspot, Low Battery). */
        private val USEFUL_SYSTEM_KEYWORDS = listOf(
            "screen record", "recording screen", "ghi màn hình", "đang ghi màn hình",
            "hotspot", "điểm phát sóng", "chia sẻ mạng",
            "low battery", "pin yếu", "battery is low",
        )

        /** Promotional/ad keywords from bank & wallet apps that must NOT be parsed as real transactions. */
        private val PAYMENT_PROMO_WORDS = listOf(
            "vay tiêu dùng", "vay nhanh", "lãi suất", "ưu đãi", "hoàn tiền lên đến",
            "mở thẻ", "trúng thưởng", "voucher", "giảm giá", "khuyến mãi", "tặng ngay",
            "cashback up to", "loan", "promo", "discount",
        )

        /** Signed transaction amount ("+500.000 VND", "-150,000đ") prioritized over balance figures. */
        private val SIGNED_AMOUNT = Regex(
            """[+-]\s?(?:[€$£¥₫]|\b(?:EUR|USD|GBP|CHF|VND|VNĐ)\b)?\s?\d[\d.,]*\s?(?:[€$£¥₫đ]|\b(?:EUR|USD|GBP|CHF|VND|VNĐ)\b)""",
            RegexOption.IGNORE_CASE,
        )

        private val INCOMING_WORDS = listOf(
            "nhận được", "cộng tiền", "đã nhận", "you received", "credited", "reçu", "tiền vào",
        )

        internal data class PaymentInfo(val amount: String, val merchant: String, val isIncoming: Boolean)

        internal fun parsePaymentText(pkg: String, title: String, text: String, big: String): PaymentInfo? {
            val hay = "$title $text $big"
            val lower = hay.lowercase()
            // Ignore promotional / loan / voucher ads from banks & wallets
            if (PAYMENT_PROMO_WORDS.any { lower.contains(it) }) return null

            // Prioritize signed transaction amount ("+500.000 VND", "-150,000đ") over balance numbers
            val signedMatch = SIGNED_AMOUNT.find(hay)?.value?.trim()
            val amount = signedMatch ?: AMOUNT.find(hay)?.value?.trim()
            val known = pkg in PAYMENT_APPS
            val hasVerb = PAYMENT_WORDS.any { lower.contains(it) }
            val isPayment = (known && (amount != null || hasVerb)) || (hasVerb && amount != null)
            if (!isPayment) return null

            val isIncoming = when {
                amount?.startsWith("+") == true -> true
                amount?.startsWith("-") == true -> false
                INCOMING_WORDS.any { lower.contains(it) } -> true
                else -> false
            }

            val titleIsAmount = amount != null && title.contains(amount)
            val merchant = (if (titleIsAmount || title.isBlank()) text else title)
                .trim().ifBlank { if (isIncoming) "Nhận tiền" else "Thanh toán" }.take(44)
            return PaymentInfo(amount.orEmpty(), merchant, isIncoming)
        }

        /** Score apps whose live-match notifications get parsed into a football card with crests. */
        private val SCORE_APPS = setOf(
            "com.google.android.googlequicksearchbox", // Google (favourite-team live scores)
            "com.sofascore.results",       // SofaScore
            "com.mobilefootie.fotmobpro",  // FotMob
            "com.mobilefootie.wc2010",     // FotMob (free)
            "de.motain.iliga",             // OneFootball
            "com.scores365",               // 365Scores
            "com.livescore",               // LiveScore
        )

        /**
         * Turn-by-turn navigation apps. Most set [Notification.CATEGORY_NAVIGATION] and are matched
         * on that alone; Maps is listed by package because it's worth casting even on a build that
         * doesn't set the category.
         *
         * Waze is deliberately NOT here. Its only notification is a `CLOSE_WAZE_CHANNEL`
         * foreground-service notice — title "Waze", text "Running. Tap to open.", one "Switch off"
         * action — with no subText, no large icon, no `shortCriticalText` and all three RemoteViews
         * slots null (verified against `dumpsys notification --noredact`). It carries no turn data
         * to build a card from, and it is byte-identical whether Waze is navigating or merely open,
         * so there's nothing to key a "navigating" card off either. Waze renders its turn banner
         * inside its own app and publishes none of it to the notification system.
         *
         * This only steers Waze away from [NavigationCard] — it still falls through to the generic
         * ongoing card below, same as any other app's plain foreground-service notice. No special
         * filtering for that pattern: a user who doesn't want it can turn Waze off in the Apps tab,
         * the same way they'd opt out of any other app's notifications.
         */
        private val NAV_APPS = setOf(
            "com.google.android.apps.maps", // Google Maps
        )

        /** Wallet / bank / money apps whose notifications are treated as payments (Apple-Pay card). */
        private val PAYMENT_APPS = setOf(
            "com.google.android.apps.walletnfcrel",     // Google Wallet
            "com.google.android.apps.nbu.paisa.user",   // Google Pay
            "com.revolut.revolut",                      // Revolut
            "com.paypal.android.p2pmobile",             // PayPal
            "com.wise.android", "com.transferwise.android", // Wise
            "de.number26.android", "com.n26.n26",       // N26
            "com.monzo.emma",                           // Monzo
            "com.starlingbank.android",                 // Starling
            "fr.lydia.android",                         // Lydia
            "com.getcurve.mobile",                      // Curve
            "com.klarna.mobile",                        // Klarna
            "co.mona.android",                          // Crypto.com
            // Vietnam E-Wallets & Banking apps
            "com.mservice.momotransfer",                // MoMo
            "vn.com.vng.zalopay", "com.vng.zalopay",    // ZaloPay
            "com.viettel.viettelpay", "vn.viettel.viettelpay", // Viettel Money
            "com.VCB", "com.vcb", "com.vietcombank.mobile", // Vietcombank
            "vn.com.techcombank.mb.online", "vn.com.techcombank.bb.app", // Techcombank
            "com.mbmobile", "com.mb.mbbank",            // MB Bank
            "com.vnpay.bidv", "vn.com.bidv.smartbanking", // BIDV
            "com.tpb.mb.gprsandroid", "vn.com.tpb.ebank.app", // TPBank
            "mobile.acb.com.vn",                        // ACB ONE
            "com.vnpay.vpbankonline", "com.vpbank.neo", // VPBank NEO
            "com.vnpay.vietinbank", "com.vietinbank.ipay", // VietinBank
            "com.cake.android",                         // CAKE
            "vn.timo.app",                              // Timo
        )

        /** Payment verbs — any app whose notification pairs one of these with an amount is a payment. */
        private val PAYMENT_WORDS = listOf(
            "paid", "payment", "you sent", "you received", "charged", "purchase",
            "transaction", "debited", "credited", "receipt", "spent", "approved",
            "bezahlt", "payé", "reçu", "pago", "pagamento", "betaling",
            // Vietnamese payment / balance change keywords
            "thanh toán", "chuyển khoản", "nhận được", "biến động số dư",
            "giao dịch", "trừ tiền", "cộng tiền", "số dư", "chuyển tiền", "đã nhận",
        )

        /** "€12.90", "12,90 €", "$5", "150.000đ", "500,000 VND" … first match is used as the amount. */
        private val AMOUNT = Regex(
            """(?:[€$£¥₫]|\b(?:EUR|USD|GBP|CHF|VND|VNĐ)\b)\s?\d[\d.,]*|[+-]?\d[\d.,]*\s?(?:[€$£¥₫đ]|\b(?:EUR|USD|GBP|CHF|VND|VNĐ)\b)""",
            RegexOption.IGNORE_CASE,
        )
    }

    private val pollHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Last-logged outcome per notification key, so repeated updates don't flood the log. */
    private val lastOutcome = ConcurrentHashMap<String, String>()

    /**
     * Last successfully-resolved crest icons per match id. A goal update's notification text can
     * name a team slightly differently than the kickoff notification did (or a lookup can just fail
     * transiently) — refetching fresh every time then means a badge that WAS showing can vanish the
     * moment its team scores. Keep the last good icon per side and only replace it when a fresh fetch
     * actually finds one, instead of overwriting a known-good badge with a failed lookup's null.
     */
    private val lastMatchIcons = ConcurrentHashMap<Int, SportsFeed.MatchIcons>()

    /**
     * Last-seen [StatusBarNotification.getPostTime] per score-app notification key. onNotificationPosted
     * is meant to fire on every update, but OriginOS can visibly delay/batch that delivery for a
     * specific app — the score card was observed sitting stale until some UNRELATED notification came
     * in and (presumably) flushed the batch. Polled the same way media/chronometer already are, but
     * gated on postTime actually changing so this doesn't reprocess (and repost) unchanged content
     * every second — a live score's own post frequency is way under 1/sec anyway.
     */
    private val lastScorePostTime = ConcurrentHashMap<String, Long>()

    /**
     * Last [StatusBarNotification.getPostTime] actually cast, per notification key — for one-shot
     * "message"/payment casts only (see the two call sites). OriginOS (verified on vivo) redelivers
     * onNotificationPosted for an app's OTHER already-cast notifications whenever any one of that
     * app's notifications changes — WhatsApp and Instagram threads, and wallet payment apps, all
     * exhibit this: a brand new message elsewhere recasts every older, untouched thread's card back
     * onto the island. A genuine update always carries a fresh postTime from the source app's own
     * notify() call, so gating on postTime being unchanged catches only the redelivery, never real
     * content. Ongoing/call/progress cards don't use this — their own ticking/polling paths
     * deliberately re-cast with an unchanged postTime (see [pollRunnable]).
     */
    private val lastCastPostTime = ConcurrentHashMap<String, Long>()
    private val lastCastContentHash = ConcurrentHashMap<String, String>()
    private val lastCastContentTime = ConcurrentHashMap<String, Long>()
    private val lastMediaStateKey = ConcurrentHashMap<Int, String>()
    private val lastMediaPostTime = ConcurrentHashMap<Int, Long>()

    /**
     * Safely extract a framework [MediaSession.Token] from notification extras,
     * seamlessly handling both direct framework tokens and support/AndroidX [MediaSessionCompat.Token]
     * wrapped tokens (e.g. Spotify, Zing MP3, Apple Music, SoundCloud, Chrome).
     */
    private fun extractMediaToken(extras: Bundle): MediaSession.Token? {
        // 1. Direct framework token
        val direct = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                extras.getParcelable(NotificationCompat.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
            } else {
                @Suppress("DEPRECATION")
                extras.getParcelable(NotificationCompat.EXTRA_MEDIA_SESSION) as? MediaSession.Token
            }
        }.getOrNull()
        if (direct != null) return direct

        // 2. Untyped extraction -> check if it's MediaSessionCompat.Token and unwrap via reflection
        val raw = runCatching {
            @Suppress("DEPRECATION")
            extras.get(NotificationCompat.EXTRA_MEDIA_SESSION)
        }.getOrNull() ?: return null

        if (raw is MediaSession.Token) return raw

        val tokenMethod = runCatching { raw.javaClass.getMethod("getToken") }.getOrNull()
        if (tokenMethod != null) {
            val unwrapped = runCatching { tokenMethod.invoke(raw) }.getOrNull()
            if (unwrapped is MediaSession.Token) return unwrapped
        }

        return null
    }

    private val pollRunnable = object : Runnable {
        override fun run() {
            var hasFastLive = false
            try {
                val prefs = getSharedPreferences(PREFS, 0)
                val castNotifs = prefs.getBoolean("cast_notifications", false)
                val castMedia = prefs.getBoolean("cast_media_sessions", true)
                val isTransientCardActive = (System.currentTimeMillis() - PlaygroundService.lastTransientCardPostTime) < 6000L
                val currentSbns = activeNotifications
                currentSbns?.forEach { sbn ->
                    val extras = sbn.notification.extras
                    val token = extractMediaToken(extras)
                    val isMediaCategory = sbn.notification.category == NotificationCompat.CATEGORY_TRANSPORT ||
                        extras.getString(NotificationCompat.EXTRA_TEMPLATE)?.contains("MediaStyle") == true
                    val controller = token?.let { MediaController(this@NotificationCastListener, it) }
                        ?: if (castMedia && isAppEnabled(prefs, sbn.packageName) && (sbn.isOngoing || isMediaCategory)) {
                            findMediaControllerFallback(sbn.packageName)
                        } else null
                    if (controller != null) {
                        if (castMedia && isAppEnabled(prefs, sbn.packageName)) {
                            hasFastLive = true
                            if (!isTransientCardActive) {
                                val castId = IconCache.castIdFor(sbn)
                                val title = controller.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
                                val artist = controller.metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
                                val playbackState = controller.playbackState?.state ?: -1
                                val stateKey = "$title|$artist|$playbackState"
                                val now = System.currentTimeMillis()
                                val lastKey = lastMediaStateKey[castId]
                                val lastTime = lastMediaPostTime[castId] ?: 0L

                                // Only push IPC update when track/state actually changed or after 30s heartbeat
                                if (stateKey != lastKey || (now - lastTime) > 30000L) {
                                    lastMediaStateKey[castId] = stateKey
                                    lastMediaPostTime[castId] = now
                                    MediaCard.post(
                                        applicationContext, sbn,
                                        controller,
                                    )
                                }
                            }
                        }
                    } else if (castNotifs && sbn.isOngoing &&
                        extras.getBoolean(NotificationCompat.EXTRA_SHOW_CHRONOMETER, false)
                    ) {
                        hasFastLive = true
                        onNotificationPosted(sbn) // refresh ticking chronometer
                    } else if (castNotifs && sbn.packageName in SCORE_APPS &&
                        isAppEnabled(prefs, sbn.packageName)
                    ) {
                        hasFastLive = true
                        if (lastScorePostTime.put(sbn.key, sbn.postTime) != sbn.postTime) {
                            onNotificationPosted(sbn) // catch a score update onNotificationPosted was slow to deliver
                        }
                    }
                }
                SportsCard.refresh(applicationContext)

                // Anti-stuck watchdog: Reconcile active island cards against current activeNotifications.
                val validCastIds = HashSet<Int>()
                currentSbns?.forEach { sbn ->
                    if (sbn.packageName != packageName && (sbn.packageName !in SYSTEM_PKGS || isUsefulSystemNotif(sbn))) {
                        validCastIds.add(IconCache.castIdFor(sbn))
                    }
                }
                val currentIslandCards = PlaygroundService.activeCardIds
                for (cardId in currentIslandCards) {
                    if (cardId in 20000..29999 && cardId !in validCastIds) {
                        Log.i(TAG, "Watchdog: clearing ghost card id=$cardId from island (notification dismissed)")
                        IconCache.clear(cardId)
                        lastMediaStateKey.remove(cardId)
                        lastMediaPostTime.remove(cardId)
                        PlaygroundService.safeStart(
                            this@NotificationCastListener,
                            Intent(this@NotificationCastListener, PlaygroundService::class.java)
                                .setAction(PlaygroundService.ACTION_CANCEL)
                                .putExtra("id", cardId)
                                .putExtra("oi_scene", "NAVIGATION"),
                        )
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "poll error", e)
            }
            val pm = getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
            val isScreenOn = pm?.isInteractive ?: true
            val nextDelay = when {
                hasFastLive -> 1000L
                isScreenOn -> 3000L
                else -> 10_000L
            }
            pollHandler.postDelayed(this, nextDelay)
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        connectedAt = System.currentTimeMillis()
        val prefs = getSharedPreferences(PREFS, 0)
        if (prefs.getBoolean("cast_notifications", false) || prefs.getBoolean("cast_media_sessions", true)) {
            runCatching { PlaygroundService.keepAlive(this) }
        }
        runCatching {
            // Reconcile and purge any ghost cards left over from before reconnect
            val currentSbns = activeNotifications
            val validCastIds = HashSet<Int>()
            currentSbns?.forEach { sbn ->
                if (sbn.packageName != packageName && (sbn.packageName !in SYSTEM_PKGS || isUsefulSystemNotif(sbn))) {
                    validCastIds.add(IconCache.castIdFor(sbn))
                }
            }
            val currentIslandCards = PlaygroundService.activeCardIds
            for (cardId in currentIslandCards) {
                if (cardId in 20000..29999 && cardId !in validCastIds) {
                    IconCache.clear(cardId)
                    PlaygroundService.safeStart(
                        this,
                        Intent(this, PlaygroundService::class.java)
                            .setAction(PlaygroundService.ACTION_CANCEL)
                            .putExtra("id", cardId)
                            .putExtra("oi_scene", "NAVIGATION"),
                    )
                }
            }
        }
        runCatching {
            com.originisle.android.ui.LtmIslandHelper.updateIdlePreset(this)
            com.originisle.android.ui.LtmIslandHelper.syncIdleTicker(this)
        }
        reload()
        pollHandler.post(pollRunnable)
        registerBatteryReceiver()
        startSystemCards()
    }

    /** Cards fed by the system rather than by notifications: camera/mic, flashlight, earbuds. */
    private fun startSystemCards() {
        runCatching { FlashlightCard.start(this) }.onFailure { Log.e(TAG, "flashlight card failed", it) }
        runCatching { PrivacyCard.start(this) }.onFailure { Log.e(TAG, "privacy card failed", it) }
        runCatching { EarbudsCard.start(this) }.onFailure { Log.e(TAG, "earbuds card failed", it) }
    }

    private fun stopSystemCards() {
        runCatching { PrivacyCard.stop() }
        runCatching { FlashlightCard.stop() }
        runCatching { EarbudsCard.stop() }
    }

    /** Feeds [ChargingCard]. Registered while bound — the bound listener is what keeps us alive anyway. */
    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            runCatching { ChargingCard.onBatteryChanged(context, intent) }
                .onFailure { Log.e(TAG, "charging card failed", it) }
        }
    }
    private var batteryReceiverRegistered = false

    private fun registerBatteryReceiver() {
        if (batteryReceiverRegistered) return
        runCatching {
            registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), RECEIVER_NOT_EXPORTED)
            batteryReceiverRegistered = true
        }
    }

    private fun unregisterBatteryReceiver() {
        if (!batteryReceiverRegistered) return
        runCatching { unregisterReceiver(batteryReceiver) }
        batteryReceiverRegistered = false
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        unregisterBatteryReceiver()
        stopSystemCards()
        if (instance === this) instance = null
        connectedAt = 0L
        pollHandler.removeCallbacks(pollRunnable)
        // A system-initiated unbind DOES snooze the component, so unlike the process-kill case a
        // plain requestRebind works here (see [forceRebind]). Self-heals transient disconnects.
        runCatching { requestRebind(ComponentName(this, NotificationCastListener::class.java)) }
    }

    /**
     * The Apps tab's per-app switch is a single master kill switch — it must gate every card type
     * (media sessions included), not just plain notifications. Checked once, up front, in
     * [onNotificationPosted] and [pollRunnable] so a disabled app never casts anything.
     */
    private fun isAppEnabled(prefs: SharedPreferences, pkg: String): Boolean {
        val ignored = prefs.getStringSet("cast_ignored_apps", emptySet()).orEmpty()
        if (pkg in ignored) return false
        val enabledApps = prefs.getStringSet("cast_enabled_apps", null)
        return enabledApps == null || pkg in enabledApps
    }

    /** Record a decision for the in-app Log screen (deduped: only when the outcome changes). */
    private fun log(sbn: StatusBarNotification, outcome: String, cast: Boolean) {
        lastEventAt = System.currentTimeMillis()
        if (lastOutcome.put(sbn.key, outcome) == outcome) return
        val app = appLabel(sbn.packageName)
        val title = sbn.notification.extras.getCharSequence(NotificationCompat.EXTRA_TITLE)?.toString().orEmpty()
        CastLog.add(app, title, outcome, cast)
    }

    /**
     * Replay every notification currently on the device through the normal cast path, so anything
     * eligible (downloads, navigation, calls, media, live scores) is (re)cast to the island at once.
     * Backs the "Recast all" button. Returns the number of notifications examined.
     */
    fun recastAll(): Int {
        val notifs = activeNotifications ?: return 0
        notifs.forEach { sbn ->
            // Force it past the [lastCastPostTime] redelivery guard: this is a deliberate replay, not
            // a redelivery, and it's the one way to bring back a message/payment card the user
            // dismissed from the island while its source notification is still on the device.
            lastCastPostTime.remove(sbn.key)
            if (sbn.packageName != packageName) runCatching { onNotificationPosted(sbn) }
        }
        return notifs.size
    }

    private fun reload() {
        val prefs = getSharedPreferences(PREFS, 0)
        val enabled = prefs.getBoolean("cast_notifications", false) || prefs.getBoolean("cast_media_sessions", true)
        val apps = prefs.getStringSet("cast_enabled_apps", null)
        activeNotifications?.forEach { sbn ->
            val eligible = apps == null || sbn.packageName in apps
            if (enabled && sbn.packageName != packageName && eligible) onNotificationPosted(sbn)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        try {
            handleNotificationPosted(sbn)
        } catch (t: Throwable) {
            Log.e(TAG, "onNotificationPosted failed for ${sbn.packageName}", t)
        }
    }

    private fun handleNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) {
            cleanUpRejectedSuperX(sbn)
            return
        }
        // Skip framework/system noise, EXCEPT genuinely useful system alerts (Screen Recording, Hotspot, Low Battery).
        if (sbn.packageName in SYSTEM_PKGS && !isUsefulSystemNotif(sbn)) return
        // A group summary ("3 new messages") stays active alongside the individual notifications it
        // summarizes — casting both means the same event shows up on the island twice (Gmail is the
        // common case). The individual notifications carry the actual content, so skip the summary.
        if ((sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) {
            log(sbn, "skipped — group summary", false); return
        }
        val prefs = getSharedPreferences(PREFS, 0)

        // Per-app exclusion: never cast apps the user explicitly turned off in the Apps tab, for
        // ANY card type — this must run before the media-session branch below, not just the plain
        // one, or a disabled app's media sessions (e.g. YouTube video playback) still slip through.
        if (!isAppEnabled(prefs, sbn.packageName)) {
            log(sbn, "skipped — app turned off in Apps tab", false); return
        }

        val castNotifs = prefs.getBoolean("cast_notifications", false)
        val castMedia = prefs.getBoolean("cast_media_sessions", true)
        if (!castNotifs && !castMedia) { log(sbn, "skipped — casting is off", false); return }

        val n = sbn.notification
        val extras = n.extras
        val token = extractMediaToken(extras)
        val template = extras.getString(NotificationCompat.EXTRA_TEMPLATE)

        // Phân định chính xác: Tin nhắn (MessagingStyle, CATEGORY_MESSAGE, có ô nhập RemoteInput)
        // Tuyệt đối không bao giờ nhận nhầm tin nhắn thành cuộc gọi!
        val isMessage = n.category == NotificationCompat.CATEGORY_MESSAGE ||
            template?.contains("MessagingStyle") == true ||
            (n.actions?.any { it.remoteInputs?.isNotEmpty() == true } == true)

        val isAssistantPkg = sbn.packageName == "com.google.android.googlequicksearchbox" ||
            sbn.packageName == "com.google.android.apps.bard"

        val isCall = !isMessage && !isAssistantPkg && (
            n.category == NotificationCompat.CATEGORY_CALL ||
            template == "android.app.Notification\$CallStyle" ||
            sbn.packageName in setOf(
                "com.android.incallui",
                "com.android.phone",
                "com.google.android.dialer",
                "com.vivo.incallui",
                "com.bbk.incallui",
                "com.vivo.telecom"
            ) ||
            (n.fullScreenIntent != null && (sbn.isOngoing || !n.actions.isNullOrEmpty())) ||
            (LtmVivoOptimizer.getConfiguredCallPackages(this).contains(sbn.packageName) &&
                sbn.isOngoing && (n.fullScreenIntent != null ||
                    (extras.getCharSequence(NotificationCompat.EXTRA_TITLE)?.toString()?.lowercase().orEmpty().contains("cuộc gọi") ||
                     extras.getCharSequence(NotificationCompat.EXTRA_TEXT)?.toString()?.lowercase().orEmpty().contains("cuộc gọi"))))
        )

        // Media sessions get the dedicated media path. If the notification has no session token
        // (some players, e.g. Firefox playing a video, omit it), fall back to matching an active
        // MediaSessionManager session by package name — ongoing or media style.
        // Resolved even with media casting off: otherwise the player notification falls through
        // below and gets cast as a generic "ongoing" card anyway.
        if (!isCall) {
            val isOngoingNotif = (n.flags and Notification.FLAG_ONGOING_EVENT) != 0
            val isMediaCategory = n.category == NotificationCompat.CATEGORY_TRANSPORT ||
                template?.contains("MediaStyle") == true
            val controller = token?.let { MediaController(this, it) }
                ?: if (isOngoingNotif || isMediaCategory) findMediaControllerFallback(sbn.packageName) else null
            if (controller != null) {
                if (!castMedia) { log(sbn, "skipped — media, media casting off", false); return }
                log(sbn, "cast — media player", true)
                MediaCard.post(applicationContext, sbn, controller)
                return
            }
        }
        if (!castNotifs) { log(sbn, "skipped — media only, notifications off", false); return }

        // Login / verification codes: ahead of payments (a bank's "code to confirm your €12 payment"
        // is a code, not a receipt) and of the plain-message filter, which would otherwise drop it.
        if (!isCall && prefs.getBoolean("cast_otp", true)) {
            OtpDetector.find(notificationText(sbn))?.let { code ->
                if (lastCastPostTime.put(sbn.key, sbn.postTime) == sbn.postTime) {
                    log(sbn, "skipped — duplicate delivery, unchanged", false); return
                }
                OtpCard.post(applicationContext, sbn, code, appLabel(sbn.packageName))
                log(sbn, "cast — login code", true)
                return
            }
        }

        // Quiet hours / Do Not Disturb: only what someone is actively waiting on gets through —
        // calls, navigation and timers/alarms here; media and login codes were handled above.
        val isOngoingNow = (n.flags and Notification.FLAG_ONGOING_EVENT) != 0
        if (QuietHours.isActive(prefs, currentInterruptionFilter) &&
            !isCall && !isNavigation(sbn, isOngoingNow) && !isTimer(sbn)
        ) {
            log(sbn, "skipped — quiet hours", false); return
        }

        // Score apps: if the notification parses as a match, post a football card with crests.
        // If it doesn't (Google also posts news/weather/etc.), fall through to the normal path.
        if (sbn.packageName in SCORE_APPS) {
            // A post-match "recap"/"highlights" notification isn't a live update - it's often sent
            // well after full time, sometimes repeatedly, and re-parsing its "<team> <score> -
            // <score> <team>" line as a match just pops the card back up for a game that's already
            // over. Drop it before handleScore ever sees it, unconditionally (not just when the
            // generic message-cast setting is off), so it displays nothing rather than falling
            // through to a plain-message card.
            if (isRecapOrHighlights(sbn)) { log(sbn, "skipped — recap/highlights, not live", false); return }
            if (handleScore(sbn)) { log(sbn, "cast — live score", true); return }
        }

        // Payments (Wallet, Revolut, PayPal, banks, …) -> Apple-Pay-style success card. This runs
        // BEFORE the "plain message" filter below, because a payment receipt isn't ongoing and has
        // no progress bar, so it would otherwise be dropped.
        detectPayment(sbn)?.let {
            if (lastCastPostTime.put(sbn.key, sbn.postTime) == sbn.postTime) {
                log(sbn, "skipped — duplicate delivery, unchanged", false); return
            }
            castPayment(sbn, it); log(sbn, "cast — payment", true); return
        }

        val isOngoing = (n.flags and Notification.FLAG_ONGOING_EVENT) != 0
        val hasProgress = extras.getInt(NotificationCompat.EXTRA_PROGRESS_MAX, 0) > 0
        val isLive = isOngoing || isCall || hasProgress

        // Turn-by-turn navigation -> vivo's own driving card (template 9) instead of the generic one.
        if (isNavigation(sbn, isOngoing)) {
            log(sbn, "cast — navigation", true)
            NavigationCard.post(applicationContext, sbn)
            return
        }

        // Filter out background tracking/service notifications (RAM monitor, weather sync, foreground tracking services)
        val isService = n.category == NotificationCompat.CATEGORY_SERVICE ||
            (n.flags and Notification.FLAG_FOREGROUND_SERVICE) != 0
        if (isOngoing && !isCall && !hasProgress && !isTimer(sbn) && (isService || isSilent(sbn))) {
            log(sbn, "skipped — background ongoing service", false)
            return
        }

        // A download finishing is usually an UPDATE to the same notification (progress/ongoing flags
        // just get cleared), not a cancel+repost — browsers do this. If we already have a live card up
        // for this id, this update must still go through even though it now looks like "just a plain
        // message", or the card is stuck showing its last progress forever with nothing to ever tell
        // it otherwise. Only apply the message/silent filters to notifications we haven't already cast.
        val wasLive = IconCache.castIdFor(sbn) in PlaygroundService.activeCardIds
        if (!isLive && !wasLive) {
            val includeMessages = prefs.getBoolean("cast_include_messages", true)
            if (!includeMessages) { log(sbn, "skipped — plain message (not a live card)", false); return }

            val ignoreSilent = prefs.getBoolean("cast_ignore_silent", true)
            if (ignoreSilent && isSilent(sbn)) { log(sbn, "skipped — silent notification", false); return }
        }

        val kind = when {
            isCall -> "call"
            hasProgress -> "progress"
            isOngoing -> "ongoing"
            else -> "message"
        }

        // Dedup content check to prevent flickering/expanding loops on repeated notification events
        val contentHash = "${sbn.packageName}|${sbn.id}|${extras.getCharSequence(NotificationCompat.EXTRA_TITLE)}|${extras.getCharSequence(NotificationCompat.EXTRA_TEXT)}|${extras.getCharSequence(NotificationCompat.EXTRA_BIG_TEXT)}"
        val lastHash = lastCastContentHash[sbn.key]
        val lastTime = lastCastContentTime[sbn.key] ?: 0L
        val now = System.currentTimeMillis()
        if (!isCall && !hasProgress && lastHash == contentHash && (now - lastTime) < 8000L) {
            log(sbn, "skipped — duplicate content within cooldown", false)
            return
        }
        lastCastContentHash[sbn.key] = contentHash
        lastCastContentTime[sbn.key] = now

        if (kind == "message" && lastCastPostTime.put(sbn.key, sbn.postTime) == sbn.postTime) {
            log(sbn, "skipped — duplicate delivery, unchanged", false); return
        }
        log(sbn, "cast — $kind", true)
        if (isCall) {
            LtmCallManager.onNotificationPosted(applicationContext, sbn, true)
        }
        if (kind == "message") {
            // A message card that can't be built must never take the listener down with it (a
            // crash here repeats on every reconnect): fall back to the plain generic card.
            runCatching { MessageCard.post(applicationContext, sbn, appLabel(sbn.packageName)) }
                .onFailure {
                    Log.e(TAG, "message card failed, falling back", it)
                    GenericCard.post(applicationContext, sbn, isLive)
                }
        } else {
            GenericCard.post(applicationContext, sbn, isLive)
        }
    }

    /** The user-visible name of [pkg], or the package name if it can't be resolved. */
    private fun appLabel(pkg: String): String = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    /**
     * Whether [sbn] is an active turn-by-turn navigation notification, i.e. one [NavigationCard]
     * can build a driving card out of.
     *
     * The category is the reliable signal and picks up Organic Maps, Sygic and the rest for free.
     * The package check is the fallback for builds that don't set it — but it additionally demands
     * real text, because Maps also keeps a bare ongoing "Maps is running" notification alive with
     * nothing in it, and a driving card built from that is an empty card.
     */
    private fun isNavigation(sbn: StatusBarNotification, isOngoing: Boolean): Boolean {
        if (!isOngoing) return false
        val extras = sbn.notification.extras
        if (sbn.notification.category == Notification.CATEGORY_NAVIGATION) return true
        if (sbn.packageName !in NAV_APPS) return false
        val text = extras.getCharSequence(NotificationCompat.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val subText = extras.getCharSequence(NotificationCompat.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        return text.isNotBlank() || subText.isNotBlank()
    }

    /** A timer, stopwatch or alarm — by category, or an ongoing countdown chronometer. */
    private fun isTimer(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification
        if (n.category == Notification.CATEGORY_ALARM || n.category == Notification.CATEGORY_STOPWATCH) return true
        val extras = n.extras
        return sbn.isOngoing &&
            extras.getBoolean(NotificationCompat.EXTRA_SHOW_CHRONOMETER, false) &&
            extras.getBoolean(NotificationCompat.EXTRA_CHRONOMETER_COUNT_DOWN, false)
    }

    /** Title + text + big text, as one string to search. */
    private fun notificationText(sbn: StatusBarNotification): String {
        val extras = sbn.notification.extras
        return listOf(
            NotificationCompat.EXTRA_TITLE, NotificationCompat.EXTRA_TEXT, NotificationCompat.EXTRA_BIG_TEXT,
        ).joinToString(" \n ") { extras.getCharSequence(it)?.toString().orEmpty() }
    }

    /**
     * Whether [sbn]'s notification channel is currently below default importance — muted, or set to
     * "silent"/"minimal" by the user. Used to keep muted chat threads off the island.
     */
    private fun isSilent(sbn: StatusBarNotification): Boolean {
        val ranking = Ranking()
        if (currentRanking?.getRanking(sbn.key, ranking) != true) return false
        return ranking.importance < NotificationManager.IMPORTANCE_DEFAULT
    }

    /**
     * Recover a [MediaController] for a media notification that has no session token attached
     * (some browsers, e.g. Firefox playing a video, omit it) by matching the package name against
     * the system's active media sessions. Requires notification-listener access, which this class
     * has by construction.
     */
    private fun findMediaControllerFallback(pkg: String): MediaController? = try {
        val msm = getSystemService(MediaSessionManager::class.java)
        val listenerComponent = ComponentName(this, NotificationCastListener::class.java)
        msm?.getActiveSessions(listenerComponent)?.firstOrNull { it.packageName == pkg }
    } catch (e: SecurityException) {
        null
    } catch (e: Exception) {
        null
    }

    override fun onDestroy() {
        super.onDestroy()
        pollHandler.removeCallbacks(pollRunnable)
        unregisterBatteryReceiver()
        stopSystemCards()
        if (instance === this) instance = null
        scope.cancel()
    }

    /** Whether [sbn] (from a [SCORE_APPS] package) is a post-match recap/highlights notification. */
    /**
     * vivo's OriginOS validates every SuperX card we post (e.g. it can only stack so many live
     * cards on the island at once — confirmed live via `dumpsys notification` while several Play
     * Store downloads were casting concurrently). When it rejects one, it doesn't drop it — it
     * rewrites our own notification in place: the [OriginIslandConstants.SUPERX_TAG] tag is
     * stripped to null, every `notification.superx.*` bundle we built is gone, and the OS stamps
     * its own "SUPERX_VALUE"="false" marker on what's left, then shows THAT as a plain, visible
     * shade notification. Left alone, a card the island couldn't take shows up as a stray
     * notification instead of nothing. Since this is our own repost of our own failed card, cancel
     * it outright the moment it appears — a rejected island should show nothing, not a plain copy.
     */
    private fun cleanUpRejectedSuperX(sbn: StatusBarNotification) {
        if (sbn.tag != null) return // still tagged VIVO_SUPERX_TAG -> a real island, leave it alone
        if (sbn.notification.channelId != PlaygroundService.ORIGIN_CHANNEL_ID) return
        if (sbn.notification.extras.get("SUPERX_VALUE")?.toString() != "false") return
        Log.w(TAG, "vivo rejected a SuperX card (id=${sbn.id}) — cancelling its shade fallback")
        getSystemService(NotificationManager::class.java)?.cancel(sbn.id)
        // Some builds refuse buttons or the driving card: let the service retry it plainer.
        PlaygroundService.safeStart(
            this,
            Intent(this, PlaygroundService::class.java)
                .setAction(PlaygroundService.ACTION_REJECTED)
                .putExtra("id", sbn.id),
        )
    }

    private fun isRecapOrHighlights(sbn: StatusBarNotification): Boolean {
        val extras = sbn.notification.extras
        val hay = listOf(
            NotificationCompat.EXTRA_TITLE, NotificationCompat.EXTRA_TEXT,
            NotificationCompat.EXTRA_BIG_TEXT, NotificationCompat.EXTRA_SUB_TEXT,
        ).joinToString(" ") { extras.getCharSequence(it)?.toString().orEmpty() }.lowercase()
        return hay.contains("recap") || hay.contains("highlight") || hay.contains("position")
    }

    /**
     * A score app's live-match notification -> parse it, fetch both club crests, and post/refresh
     * the football card. The same cast id is reused so score updates refresh one card, and the card
     * is cancelled when the notification is dismissed. Falls back to a generic cast if unparseable.
     */
    private fun handleScore(sbn: StatusBarNotification): Boolean {
        val extras = sbn.notification.extras
        val title = extras.getCharSequence(NotificationCompat.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(NotificationCompat.EXTRA_TEXT)?.toString().orEmpty()
        val big = extras.getCharSequence(NotificationCompat.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val sub = extras.getCharSequence(NotificationCompat.EXTRA_SUB_TEXT)?.toString().orEmpty()

        val match = SportsParser.parse(title, text, big, sub) ?: return false
        // Identity-based on the teams, NOT IconCache.castIdFor(sbn) — a post-match "recap" notification
        // (sent after the user dismisses the live one, or just later) is a genuinely different
        // notification object with a different key, so a notification-identity id would treat it as a
        // brand new match and pop the pill back up. Keying off the teams instead means it always lands
        // on the same card, so an already-cleared match's recap just re-triggers that card's own
        // (short) auto-clear instead of resurrecting it as new.
        val id = matchCastId(match.home, match.away)
        val competition = sub.ifBlank { "Live" }
        val clickResp = sbn.notification.contentIntent ?: fallbackClickIntent(applicationContext, sbn.packageName)
        scope.launch {
            val fresh = SportsFeed.iconsFor(match.home, match.away, competition)
            val prev = lastMatchIcons[id]
            val icons = SportsFeed.MatchIcons(
                home = fresh.home ?: prev?.home,
                away = fresh.away ?: prev?.away,
                center = fresh.center ?: prev?.center,
            )
            lastMatchIcons[id] = icons
            SportsCard.post(
                context = applicationContext,
                home = match.home, homeScore = match.homeScore,
                away = match.away, awayScore = match.awayScore,
                clock = match.minute,
                competition = competition,
                id = id,
                homeLogo = icons.home, awayLogo = icons.away, centerLogo = icons.center,
                clickResp = clickResp,
            )
        }
        return true
    }

    /** Stable per-match cast id (band 30000-34999), independent of which notification reported it. */
    private fun matchCastId(home: String, away: String): Int =
        ("$home|$away".lowercase().hashCode() and Int.MAX_VALUE) % 5000 + 30000

    private fun isUsefulSystemNotif(sbn: StatusBarNotification): Boolean {
        if (sbn.packageName != "android" && sbn.packageName != "com.android.systemui") return false
        val hay = notificationText(sbn).lowercase()
        return USEFUL_SYSTEM_KEYWORDS.any { hay.contains(it) }
    }

    // --- payments -----------------------------------------------------------------

    private fun detectPayment(sbn: StatusBarNotification): PaymentInfo? {
        val extras = sbn.notification.extras
        val title = extras.getCharSequence(NotificationCompat.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(NotificationCompat.EXTRA_TEXT)?.toString().orEmpty()
        val big = extras.getCharSequence(NotificationCompat.EXTRA_BIG_TEXT)?.toString().orEmpty()
        return parsePaymentText(sbn.packageName, title, text, big)
    }

    private fun castPayment(sbn: StatusBarNotification, info: PaymentInfo) {
        val id = IconCache.castIdFor(sbn)
        val appIcon = runCatching {
            val ai = packageManager.getApplicationInfo(sbn.packageName, 0)
            Icon.createWithResource(sbn.packageName, ai.icon)
        }.getOrNull()
        val click = sbn.notification.contentIntent ?: fallbackClickIntent(applicationContext, sbn.packageName)
        PaymentCard.post(
            context = applicationContext,
            id = id,
            appIcon = appIcon,
            amount = info.amount,
            merchant = info.merchant,
            appLabel = appLabel(sbn.packageName),
            clickResp = click,
            isIncoming = info.isIncoming,
            packageName = sbn.packageName,
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        lastEventAt = System.currentTimeMillis()
        lastOutcome.remove(sbn.key)
        lastScorePostTime.remove(sbn.key)
        lastCastPostTime.remove(sbn.key)
        lastCastContentHash.remove(sbn.key)
        lastCastContentTime.remove(sbn.key)
        LtmCallManager.onNotificationRemoved(applicationContext, sbn)

        // Score cards are keyed by team names (matchCastId), not by this notification's own identity
        // (see handleScore) — cancelling by IconCache.castIdFor(sbn) here would target the wrong id and
        // leave the actual card stuck up. Route through SportsCard.clear() too, so its own auto-clear
        // timer/state gets torn down, not just the island post.
        if (sbn.packageName in SCORE_APPS) {
            val extras = sbn.notification.extras
            val title = extras.getCharSequence(NotificationCompat.EXTRA_TITLE)?.toString().orEmpty()
            val text = extras.getCharSequence(NotificationCompat.EXTRA_TEXT)?.toString().orEmpty()
            val big = extras.getCharSequence(NotificationCompat.EXTRA_BIG_TEXT)?.toString().orEmpty()
            val sub = extras.getCharSequence(NotificationCompat.EXTRA_SUB_TEXT)?.toString().orEmpty()
            val match = SportsParser.parse(title, text, big, sub)
            if (match != null) {
                val id = matchCastId(match.home, match.away)
                lastMatchIcons.remove(id)
                SportsCard.clear(applicationContext, id)
                return
            }
        }

        val id = IconCache.castIdFor(sbn)
        IconCache.clear(id)
        lastMatchIcons.remove(id)
        lastMediaStateKey.remove(id)
        lastMediaPostTime.remove(id)
        if (id in PlaygroundService.activeCardIds) {
            PlaygroundService.safeStart(
                this,
                Intent(this, PlaygroundService::class.java)
                    .setAction(PlaygroundService.ACTION_CANCEL)
                    .putExtra("id", id)
                    .putExtra("oi_scene", "NAVIGATION"),
            )
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification, rankingMap: RankingMap?, reason: Int) {
        onNotificationRemoved(sbn)
    }
}
