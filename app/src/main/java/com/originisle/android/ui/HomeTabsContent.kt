package com.originisle.android.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.originisle.android.cards.ChargingCard
import com.originisle.android.cards.EarbudsCard
import com.originisle.android.cards.FlashlightCard
import com.originisle.android.cards.PrivacyCard
import com.originisle.android.island.PlaygroundService
import com.originisle.android.service.NotificationCastListener
import com.originisle.android.service.QuietHours
import com.originisle.android.ui.liquid.DockTabItem
import com.originisle.android.ui.liquid.LiquidActionPill
import com.originisle.android.ui.liquid.LiquidBentoTile
import com.originisle.android.ui.liquid.LiquidBottomSheet
import com.originisle.android.ui.liquid.LiquidColors
import com.originisle.android.ui.liquid.LiquidGlassDock
import com.originisle.android.ui.liquid.LiquidSectionLabel
import com.originisle.android.ui.liquid.LiquidSprings
import com.originisle.android.ui.liquid.LiquidSurface
import com.originisle.android.ui.liquid.liquidPress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class IdlePresetItem(val key: String, val labelVi: String, val labelEn: String)

private val IDLE_PRESETS = listOf(
    IdlePresetItem("clock_battery", "Đồng hồ+Pin", "Clock+Bat"),
    IdlePresetItem("dot", "Chấm tròn", "Dot"),
    IdlePresetItem("ram", "RAM", "RAM"),
    IdlePresetItem("network", "Mạng", "Network"),
    IdlePresetItem("weather", "Thời tiết", "Weather"),
    IdlePresetItem("date_earth", "Ngày tháng", "Date"),
    IdlePresetItem("custom", "Tùy chỉnh", "Custom"),
    IdlePresetItem("off", "Tắt chờ", "Hide Idle"),
)

/**
 * Rebuilt streamlined 3-Tab Liquid Glass 2.0 Dashboard shell:
 * - Tab 0: Trang chủ (Hero Stage + 1 Master Switch + Idle Presets Grid + Quick Tester + Quick Utility Pills)
 * - Tab 1: Đảo & Kính Lỏng (2x2 Bento Grid + Liquid Glass Studio 3.0 + System Cards/AI/BankGuard + Collapsible Advanced)
 * - Tab 2: Ứng dụng (Embedded AppsScreen with live search & Chat filter)
 */
@Composable
internal fun LtmoriDashboardShell(
    context: Context,
    prefs: SharedPreferences,
    bridgePrefs: SharedPreferences,
    appVersion: String,
    connected: Boolean,
    listenerOk: Boolean,
    batteryOk: Boolean,
    castOn: Boolean,
    onCastOnChange: (Boolean) -> Unit,
    mediaOn: Boolean,
    onMediaOnChange: (Boolean) -> Unit,
    includeMessages: Boolean,
    onIncludeMessagesChange: (Boolean) -> Unit,
    otpOn: Boolean,
    onOtpOnChange: (Boolean) -> Unit,
    callIslandOnly: Boolean,
    onOpenCallBlockDialog: () -> Unit,
    notifBannerStyle: String,
    onNotifBannerStyleChange: (String) -> Unit,
    liquidGlassTransparency: Int,
    onTransparencyChange: (Int) -> Unit,
    edgeGlowOn: Boolean,
    onEdgeGlowChange: (Boolean) -> Unit,
    privacyLockscreenOn: Boolean,
    onPrivacyLockscreenChange: (Boolean) -> Unit,
    expandOnNotification: Boolean,
    onExpandOnNotificationChange: (Boolean) -> Unit,
    hideFromShade: Boolean,
    onHideFromShadeChange: (Boolean) -> Unit,
    dedupSameApp: Boolean,
    onDedupSameAppChange: (Boolean) -> Unit,
    dedupCooldown: Int,
    onDedupCooldownChange: (Int) -> Unit,
    ignoreSilent: Boolean,
    onIgnoreSilentChange: (Boolean) -> Unit,
    lockscreenLiveCard: Boolean,
    onLockscreenLiveCardChange: (Boolean) -> Unit,
    autoDismissSec: Int,
    onAutoDismissSecChange: (Int) -> Unit,
    actionsOn: Boolean,
    onActionsOnChange: (Boolean) -> Unit,
    liveLyricsOn: Boolean,
    onLiveLyricsOnChange: (Boolean) -> Unit,
    idleIslandOn: Boolean,
    onIdleIslandOnChange: (Boolean) -> Unit,
    idleTitle: String,
    idleText: String,
    geminiTap: Boolean,
    onGeminiTapChange: (Boolean) -> Unit,
    voiceAction: String,
    onVoiceActionChange: (String) -> Unit,
    chargingOn: Boolean,
    onChargingOnChange: (Boolean) -> Unit,
    chargingLiveUpdates: Boolean,
    onChargingLiveUpdatesChange: (Boolean) -> Unit,
    chargingKeep: Boolean,
    onChargingKeepChange: (Boolean) -> Unit,
    privacyDotOn: Boolean,
    onPrivacyDotOnChange: (Boolean) -> Unit,
    earbudsOn: Boolean,
    onEarbudsToggle: (Boolean) -> Unit,
    bankGuardOn: Boolean,
    onBankGuardChange: (Boolean) -> Unit,
    quietDnd: Boolean,
    onQuietDndChange: (Boolean) -> Unit,
    quietSchedule: Boolean,
    onQuietScheduleChange: (Boolean) -> Unit,
    quietStart: Int,
    onQuietStartChange: (Int) -> Unit,
    quietEnd: Int,
    onQuietEndChange: (Int) -> Unit,
    appLang: String,
    onAppLangChange: (String) -> Unit,
    coroutineScope: CoroutineScope,
    onOpenPermissions: () -> Unit,
    onOpenOptimizer: () -> Unit,
    onOpenActivity: () -> Unit,
    onOpenIdleEdit: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onRedoSetup: () -> Unit,
    onCheckUpdate: () -> Unit,
    onRecastAll: () -> Unit,
    onStopAll: () -> Unit,
) {
    val isVi = Lang.isVi(context)
    var selectedTab by remember { mutableIntStateOf(0) }
    var moreSheetOpen by remember { mutableStateOf(false) }
    var advancedExpanded by remember { mutableStateOf(false) }
    var idlePreset by remember { mutableStateOf(prefs.getString("ltm_idle_preset", "clock_battery") ?: "clock_battery") }
    var flashlightOn by remember { mutableStateOf(prefs.getBoolean("cast_flashlight", true)) }
    val overlayOk = remember(selectedTab, notifBannerStyle) { Settings.canDrawOverlays(context) }

    val dockTabs = remember(isVi) {
        listOf(
            DockTabItem(if (isVi) "Trang chủ" else "Home", IsleIcons.Bolt),
            DockTabItem(if (isVi) "Đảo & Kính" else "Islands", IsleIcons.Sparkles),
            DockTabItem(if (isVi) "Ứng dụng" else "Apps", IsleIcons.Grid),
        )
    }

    fun toggleMasterCast(enabled: Boolean) {
        onCastOnChange(enabled)
        prefs.edit()
            .putBoolean("cast_notifications", enabled)
            .putBoolean(LtmIslandHelper.MASTER_SWITCH, enabled)
            .apply()
        if (enabled) {
            PlaygroundService.keepAlive(context)
            NotificationCastListener.forceRebind(context)
            NotificationCastListener.instance?.recastAll()
            LtmIslandHelper.syncIdleTicker(context)
            LtmIslandHelper.updateIdlePreset(context)
        } else {
            LtmIslandHelper.dismissIdleCard(context)
            if (!mediaOn) {
                PlaygroundService.safeStart(
                    context,
                    Intent(context, PlaygroundService::class.java).setAction(PlaygroundService.ACTION_STOP),
                )
            }
        }
        PrivacyCard.refresh()
        FlashlightCard.refresh()
        EarbudsCard.onSettingsChanged(context, NotificationCastListener.instance != null)
    }

    if (moreSheetOpen) {
        LiquidBottomSheet(
            onDismissRequest = { moreSheetOpen = false },
            title = "LTMori v$appVersion",
            subtitle = if (isVi) "Tiện ích nhanh, hỗ trợ & thông tin ứng dụng" else "Quick tools, support & app info",
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    LiquidActionPill(
                        text = if (isVi) "Quyền hệ thống" else "Permissions",
                        icon = IsleIcons.Shield,
                        active = listenerOk && batteryOk,
                        onClick = { moreSheetOpen = false; onOpenPermissions() },
                        modifier = Modifier.weight(1f),
                    )
                    LiquidActionPill(
                        text = if (isVi) "Tối ưu Vivo" else "Vivo Optimizer",
                        icon = IsleIcons.Bolt,
                        onClick = { moreSheetOpen = false; onOpenOptimizer() },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    LiquidActionPill(
                        text = if (isVi) "Nhật ký Đảo" else "Activity Log",
                        icon = IsleIcons.Pulse,
                        onClick = { moreSheetOpen = false; onOpenActivity() },
                        modifier = Modifier.weight(1f),
                    )
                    LiquidActionPill(
                        text = if (isVi) "Cập nhật OTA" else "Check Update",
                        icon = IsleIcons.Download,
                        onClick = { moreSheetOpen = false; onCheckUpdate() },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    LiquidActionPill(
                        text = if (isVi) "Giới thiệu" else "About",
                        icon = IsleIcons.Heart,
                        onClick = { moreSheetOpen = false; onOpenAbout() },
                        modifier = Modifier.weight(1f),
                    )
                    LiquidActionPill(
                        text = if (isVi) "Quyền riêng tư" else "Privacy",
                        icon = IsleIcons.Lock,
                        onClick = { moreSheetOpen = false; onOpenPrivacyPolicy() },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = { LiquidSprings.tabTransition() },
            label = "ltmoriTabTransition",
            modifier = Modifier.fillMaxSize(),
        ) { tab ->
            when (tab) {
                // =============================================================
                // TAB 0: TRANG CHỦ (TINH GỌN, 1 CÔNG TẮC TỔNG, CHỌN ĐẢO CHỜ)
                // =============================================================
                0 -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Clean Top Header
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text(
                                    "LTMori",
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.6).sp,
                                    color = LiquidColors.TextPrimary,
                                )
                                Text(
                                    "v$appVersion · OriginOS Liquid Glass",
                                    fontSize = 12.sp,
                                    color = LiquidColors.OceanGlowCyan.copy(alpha = 0.85f),
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            CircleIconButton(
                                icon = IsleIcons.More,
                                contentDescription = "More",
                                onClick = { moreSheetOpen = true },
                                background = LiquidColors.GlassSurfaceDark,
                                tint = LiquidColors.TextPrimary,
                            )
                        }
                    }

                    // Hero Island Live Stage + Live Idle Preview + 1 Master Switch + 3 Quick Status Chips
                    item {
                        HeroIslandDashboardCard(
                            context = context,
                            castOn = castOn,
                            connected = connected,
                            permissionsOk = listenerOk && batteryOk,
                            liquidGlassOn = notifBannerStyle == "liquid_glass" && overlayOk,
                            bankGuardOn = bankGuardOn,
                            idleIslandOn = idleIslandOn,
                            idlePreset = idlePreset,
                            idleTitle = idleTitle,
                            idleText = idleText,
                            onToggleCast = ::toggleMasterCast,
                            onOpenActivity = onOpenActivity,
                            onOpenPermissions = onOpenPermissions,
                            onJumpToIslands = { selectedTab = 1 },
                        )
                    }

                    // Quick Idle Island Style Picker (2x4 Grid)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LiquidSectionLabel(
                                title = if (isVi) "Kiểu Đảo Chờ (Idle Island)" else "Idle Island Style",
                                subtitle = if (isVi) "Chạm để đổi ngay thanh đảo khi rảnh (tự ẩn khi xoay ngang)" else "Tap to switch idle pill instantly (auto-hides in landscape)",
                            )
                            LiquidSurface(
                                cornerRadius = 22.dp,
                                contentPadding = PaddingValues(12.dp),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    IDLE_PRESETS.chunked(4).forEach { row ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            row.forEach { preset ->
                                                val isSelected = if (preset.key == "off") !idleIslandOn else (idleIslandOn && idlePreset == preset.key)
                                                ChoiceChip(
                                                    label = if (isVi) preset.labelVi else preset.labelEn,
                                                    selected = isSelected,
                                                    onClick = {
                                                        if (preset.key == "off") {
                                                            onIdleIslandOnChange(false)
                                                            LtmIslandHelper.setIdleCardEnabled(context, false)
                                                        } else {
                                                            if (!idleIslandOn) {
                                                                onIdleIslandOnChange(true)
                                                                LtmIslandHelper.setIdleCardEnabled(context, true)
                                                            }
                                                            idlePreset = preset.key
                                                            prefs.edit().putString("ltm_idle_preset", preset.key).apply()
                                                            if (preset.key == "custom") {
                                                                onOpenIdleEdit()
                                                            } else {
                                                                LtmIslandHelper.syncIdleTicker(context)
                                                                LtmIslandHelper.updateIdlePreset(context)
                                                            }
                                                        }
                                                    },
                                                    modifier = Modifier.weight(1f),
                                                    height = 38.dp,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Compact Island Control Row
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            LiquidActionPill(
                                text = if (isVi) "Phát lại Đảo" else "Recast All",
                                icon = IsleIcons.Refresh,
                                active = castOn,
                                onClick = onRecastAll,
                                modifier = Modifier.weight(1f),
                            )
                            LiquidActionPill(
                                text = if (isVi) "Xóa Đảo" else "Clear Island",
                                icon = IsleIcons.Stop,
                                accentColor = LiquidColors.CoralRed,
                                onClick = onStopAll,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    // Support Author & Bug Feedback Card directly on Home
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LiquidSectionLabel(
                                title = if (isVi) "Ủng hộ tác giả & Góp ý sửa lỗi" else "Support Author & Bug Feedback",
                            )
                            LiquidSurface(
                                cornerRadius = 22.dp,
                                contentPadding = PaddingValues(15.dp),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        IconTile(IsleIcons.Heart, IsleColors.TileAmber, size = 34.dp)
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                if (isVi) "LocTM · Nhà phát triển LTMori" else "LocTM · LTMori Developer",
                                                color = LiquidColors.TextPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Text(
                                                "Techcombank · 4444444790 · TRAN MINH LOC",
                                                color = LiquidColors.TextSecondary,
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        LiquidActionPill(
                                            text = if (isVi) "Ủng hộ (Chép STK)" else "Donate (Copy Bank)",
                                            icon = IsleIcons.Heart,
                                            accentColor = LiquidColors.AppleGreen,
                                            active = true,
                                            onClick = {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                cm.setPrimaryClip(ClipData.newPlainText("STK", "4444444790"))
                                                Toast.makeText(
                                                    context,
                                                    if (isVi) "Đã sao chép STK Techcombank: 4444444790" else "Copied Techcombank: 4444444790",
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            },
                                            modifier = Modifier.weight(1f),
                                        )
                                        LiquidActionPill(
                                            text = if (isVi) "Góp ý / Báo lỗi" else "Report Bug",
                                            icon = IsleIcons.Send,
                                            accentColor = LiquidColors.OceanGlowCyan,
                                            onClick = {
                                                runCatching {
                                                    context.startActivity(
                                                        Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:tranlocbtr99@gmail.com"))
                                                            .putExtra(Intent.EXTRA_SUBJECT, "Góp ý / Báo lỗi LTMori v$appVersion")
                                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                                    )
                                                }.onFailure {
                                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                    cm.setPrimaryClip(ClipData.newPlainText("Email", "tranlocbtr99@gmail.com"))
                                                    Toast.makeText(
                                                        context,
                                                        if (isVi) "Đã sao chép Gmail: tranlocbtr99@gmail.com" else "Copied email: tranlocbtr99@gmail.com",
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // =============================================================
                // TAB 1: ĐẢO & KÍNH LỎNG (BENTO 2x2 + STUDIO 3.0 + HỆ THỐNG)
                // =============================================================
                1 -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    item {
                        Column(Modifier.padding(horizontal = 4.dp)) {
                            Text(
                                if (isVi) "Đảo & Kính Lỏng" else "Islands & Liquid Glass",
                                fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.5).sp,
                                color = LiquidColors.TextPrimary,
                            )
                            Text(
                                if (isVi) "Chạm ô kính để bật/tắt nhanh từng tính năng chủ lực"
                                else "Tap any glass tile to toggle core island features",
                                fontSize = 12.sp,
                                color = LiquidColors.TextSecondary,
                            )
                        }
                    }

                    // 2x2 Bento Glass Grid for 4 Core Features
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                LiquidBentoTile(
                                    title = if (isVi) "Tin nhắn" else "Messages",
                                    subtitle = if (includeMessages) (if (isVi) "Đang bật · Trả lời nhanh" else "On · Quick Reply") else (if (isVi) "Đã tắt" else "Off"),
                                    icon = IsleIcons.Send,
                                    active = includeMessages,
                                    accentColor = LiquidColors.OceanGlowPrimary,
                                    onClick = {
                                        val next = !includeMessages
                                        onIncludeMessagesChange(next)
                                        prefs.edit().putBoolean("cast_include_messages", next).apply()
                                        NotificationCastListener.instance?.recastAll()
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                LiquidBentoTile(
                                    title = if (isVi) "Cuộc gọi" else "Calls",
                                    subtitle = if (callIslandOnly) (if (isVi) "Đảo + Ẩn toàn màn" else "Island + Suppress") else (if (isVi) "Nút Xanh/Đỏ" else "Answer/Decline"),
                                    icon = IsleIcons.Phone,
                                    active = true,
                                    accentColor = LiquidColors.AppleGreen,
                                    onClick = onOpenCallBlockDialog,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                LiquidBentoTile(
                                    title = if (isVi) "OTP & Ngân hàng" else "OTP & Bank",
                                    subtitle = if (otpOn) (if (isVi) "1 chạm chép mã" else "1-tap copy") else (if (isVi) "Đã tắt" else "Off"),
                                    icon = IsleIcons.Key,
                                    active = otpOn,
                                    accentColor = LiquidColors.AppleOrange,
                                    onClick = {
                                        val next = !otpOn
                                        onOtpOnChange(next)
                                        prefs.edit().putBoolean("cast_otp", next).apply()
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                LiquidBentoTile(
                                    title = if (isVi) "Nhạc & Media" else "Media Player",
                                    subtitle = if (mediaOn) (if (isVi) "Đang bật" else "Active") else (if (isVi) "Đã tắt" else "Off"),
                                    icon = IsleIcons.Music,
                                    active = mediaOn,
                                    accentColor = LiquidColors.ApplePurple,
                                    onClick = {
                                        val next = !mediaOn
                                        onMediaOnChange(next)
                                        prefs.edit().putBoolean("cast_media_sessions", next).apply()
                                        NotificationCastListener.instance?.recastAll()
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    // Liquid Glass Banner Studio 3.0
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LiquidSectionLabel(
                                title = if (isVi) "Kính Lỏng iOS 3.0 (Heads-up Banner)" else "Liquid Glass Studio 3.0",
                            )
                            GroupCard {
                                ToggleRow(
                                    IsleIcons.Sparkles, IsleColors.TilePurple,
                                    if (isVi) "Thông báo Kính Lỏng" else "Liquid Glass Banner",
                                    notifBannerStyle == "liquid_glass",
                                    subtitle = if (isVi) "Bung thẻ kính mờ iOS có ánh sáng lướt & nút trả lời nhanh" else "Floating iOS glass banner with specular sweep & quick actions",
                                ) { enabled ->
                                    val next = if (enabled) "liquid_glass" else "superx"
                                    onNotifBannerStyleChange(next)
                                    prefs.edit().putString("notif_banner_style", next).apply()
                                }
                                if (notifBannerStyle == "liquid_glass") {
                                    GroupDivider(inset = 16.dp)
                                    LiquidGlassStudioSection(
                                        context = context,
                                        prefs = prefs,
                                        transparency = liquidGlassTransparency,
                                        onTransparencyChange = { v ->
                                            onTransparencyChange(v)
                                            prefs.edit().putInt("liquid_glass_transparency", v).apply()
                                        },
                                    )
                                }
                            }
                        }
                    }

                    // System Cards + AI Assistant + BankGuard
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LiquidSectionLabel(if (isVi) "Tiện ích hệ thống & Trợ lý AI" else "System Cards & AI")
                            GroupCard {
                                ToggleRow(
                                    IsleIcons.Battery, IsleColors.TileGreen,
                                    if (isVi) "Thẻ Sạc pin" else "Charging Card",
                                    chargingOn,
                                    subtitle = if (isVi) "Hiện % pin & tốc độ sạc khi cắm dây" else "Show battery % and wattage on plug-in",
                                ) {
                                    onChargingOnChange(it)
                                    prefs.edit().putBoolean("cast_charging", it).apply()
                                    ChargingCard.onSettingsChanged(context)
                                }
                                GroupDivider()
                                ToggleRow(
                                    IsleIcons.Headphones, IsleColors.TilePurple,
                                    if (isVi) "Tai nghe không dây" else "Wireless Earbuds",
                                    earbudsOn,
                                    subtitle = if (isVi) "Hiện tên & % pin tai nghe khi kết nối Bluetooth" else "Show name & battery on Bluetooth connect",
                                    onChange = onEarbudsToggle,
                                )
                                GroupDivider()
                                ToggleRow(
                                    IsleIcons.Bolt, IsleColors.TileAmber,
                                    if (isVi) "Đèn pin trên Đảo" else "Flashlight Card",
                                    flashlightOn,
                                    subtitle = if (isVi) "Hiện nút tắt nhanh đèn pin trên Đảo" else "Quick-off flashlight pill on the island",
                                ) {
                                    flashlightOn = it
                                    prefs.edit().putBoolean("cast_flashlight", it).apply()
                                    FlashlightCard.refresh()
                                }
                                GroupDivider()
                                ToggleRow(
                                    IsleIcons.Camera, IsleColors.TileTeal,
                                    if (isVi) "Chấm riêng tư Mic / Camera" else "Privacy Dot (Mic/Cam)",
                                    privacyDotOn,
                                    subtitle = if (isVi) "Chấm xanh/cam kiểu iPhone khi app dùng cam/mic" else "iPhone-style indicator for camera & mic",
                                ) {
                                    onPrivacyDotOnChange(it)
                                    prefs.edit().putBoolean("cast_privacy_dot", it).apply()
                                    PrivacyCard.refresh()
                                }
                                GroupDivider()
                                ToggleRow(
                                    IsleIcons.Check, IsleColors.TileBlue,
                                    if (isVi) "Chạm Đảo gọi Gemini / CTS" else "Tap Island for Gemini / CTS",
                                    geminiTap,
                                    subtitle = if (isVi) "Chạm thanh đảo chờ để kích hoạt Gemini hoặc Khoanh tròn tìm kiếm" else "Tap idle island to launch Gemini or Circle to Search",
                                ) {
                                    onGeminiTapChange(it)
                                    prefs.edit().putBoolean("ltm_idle_gemini_tap", it).apply()
                                    LtmIslandHelper.postIdleCard(context)
                                }
                                if (geminiTap) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        ChoiceChip(
                                            label = "Gemini Voice",
                                            selected = voiceAction != "GOOGLE_CTS",
                                            onClick = {
                                                onVoiceActionChange("GEMINI_VOICE")
                                                bridgePrefs.edit().putString("voice_action", "GEMINI_VOICE").apply()
                                                LtmIslandHelper.postIdleCard(context)
                                            },
                                            modifier = Modifier.weight(1f),
                                            height = 36.dp,
                                        )
                                        ChoiceChip(
                                            label = "Circle to Search",
                                            selected = voiceAction == "GOOGLE_CTS",
                                            onClick = {
                                                onVoiceActionChange("GOOGLE_CTS")
                                                bridgePrefs.edit().putString("voice_action", "GOOGLE_CTS").apply()
                                                LtmIslandHelper.postIdleCard(context)
                                            },
                                            modifier = Modifier.weight(1f),
                                            height = 36.dp,
                                        )
                                    }
                                }
                                GroupDivider()
                                ToggleRow(
                                    IsleIcons.Shield, IsleColors.TileOrange,
                                    if (isVi) "Bảo vệ Ngân hàng & VNeID" else "BankGuard (Banks & VNeID)",
                                    bankGuardOn,
                                    subtitle = if (isVi) "Tự tắt Trợ năng 0ms khi mở app Ngân hàng, VNeID, Xanh SM" else "Auto-pause Accessibility when opening banking apps & VNeID",
                                ) {
                                    onBankGuardChange(it)
                                    com.aikeybridge.guard.BankGuard.setEnabled(context, it)
                                    com.aikeybridge.guard.BankGuard.sync(context)
                                }
                            }
                        }
                    }

                    // Collapsible Advanced Settings (Keeps 100% of power-user toggles uncluttered)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LiquidSurface(
                                cornerRadius = 20.dp,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 13.dp),
                                modifier = Modifier.liquidPress(rippleColor = LiquidColors.OceanGlowCyan) {
                                    advancedExpanded = !advancedExpanded
                                },
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            if (isVi) "Cài đặt nâng cao" else "Advanced Settings",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = LiquidColors.TextPrimary,
                                        )
                                        Text(
                                            if (isVi) "Ẩn trùng Shade · Chống lặp · Riêng tư khóa · Giờ yên lặng · Ngôn ngữ"
                                            else "Shade dedup · Cooldown · Lockscreen privacy · Quiet hours · Language",
                                            fontSize = 11.5.sp,
                                            color = LiquidColors.TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Text(
                                        if (advancedExpanded) (if (isVi) "Thu gọn" else "Hide") else (if (isVi) "Mở rộng" else "Expand"),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = LiquidColors.OceanGlowCyan,
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = advancedExpanded,
                                enter = LiquidSprings.expandEnter,
                                exit = LiquidSprings.expandExit,
                            ) {
                                GroupCard {
                                    ToggleRow(
                                        IsleIcons.Bell, IsleColors.TileBlue,
                                        if (isVi) "Ẩn thông báo phụ trên Shade" else "Hide duplicate shade notif",
                                        hideFromShade,
                                        subtitle = if (isVi) "Giữ thanh thông báo sạch gọn không bị lặp đôi" else "Keep notification shade free of LTMori duplicates",
                                    ) {
                                        onHideFromShadeChange(it)
                                        prefs.edit().putBoolean("cast_hide_from_shade", it).apply()
                                    }
                                    GroupDivider()
                                    ToggleRow(
                                        IsleIcons.Sparkles, IsleColors.TilePurple,
                                        if (isVi) "Viền sáng Đảo theo màu app" else "App-tinted Island rim glow",
                                        edgeGlowOn,
                                    ) {
                                        onEdgeGlowChange(it)
                                        prefs.edit().putBoolean("cast_edge_glow_enabled", it).apply()
                                    }
                                    GroupDivider()
                                    ToggleRow(
                                        IsleIcons.Lock, IsleColors.TileTeal,
                                        if (isVi) "Riêng tư màn hình khóa" else "Lockscreen privacy mode",
                                        privacyLockscreenOn,
                                        subtitle = if (isVi) "Ẩn nội dung tin nhắn trên đảo khi khóa máy" else "Mask message content while locked",
                                    ) {
                                        onPrivacyLockscreenChange(it)
                                        prefs.edit().putBoolean("cast_privacy_lockscreen", it).apply()
                                    }
                                    GroupDivider()
                                    ToggleRow(
                                        IsleIcons.Lock, IsleColors.TileBlue,
                                        if (isVi) "Hiện Đảo trên màn hình khóa" else "Show Island on lockscreen",
                                        lockscreenLiveCard,
                                    ) {
                                        onLockscreenLiveCardChange(it)
                                        prefs.edit().putBoolean("cast_lockscreen_live_card", it).apply()
                                        LtmIslandHelper.postIdleCard(context)
                                    }
                                    GroupDivider()
                                    ToggleRow(
                                        IsleIcons.Bolt, IsleColors.TileAmber,
                                        if (isVi) "Tự bung khi có thông báo" else "Auto-expand on notification",
                                        expandOnNotification,
                                    ) {
                                        onExpandOnNotificationChange(it)
                                        prefs.edit().putBoolean("cast_expand_on_notification", it).apply()
                                    }
                                    GroupDivider()
                                    ToggleRow(
                                        IsleIcons.Buttons, IsleColors.TileGreen,
                                        if (isVi) "Hiện nút thao tác trên Đảo" else "Show action buttons",
                                        actionsOn,
                                    ) {
                                        onActionsOnChange(it)
                                        prefs.edit().putBoolean("cast_show_actions", it).apply()
                                    }
                                    GroupDivider()
                                    ToggleRow(
                                        IsleIcons.Refresh, IsleColors.TileGray,
                                        if (isVi) "Chống lặp thông báo cùng app" else "Deduplicate same-app bursts",
                                        dedupSameApp,
                                    ) {
                                        onDedupSameAppChange(it)
                                        prefs.edit().putBoolean("cast_dedup_same_app", it).apply()
                                    }
                                    GroupDivider()
                                    ToggleRow(
                                        IsleIcons.Moon, IsleColors.TileGray,
                                        if (isVi) "Bỏ qua thông báo im lặng" else "Ignore silent notifications",
                                        ignoreSilent,
                                    ) {
                                        onIgnoreSilentChange(it)
                                        prefs.edit().putBoolean("cast_ignore_silent", it).apply()
                                    }
                                    GroupDivider()
                                    ToggleRow(
                                        IsleIcons.Music, IsleColors.TilePurple,
                                        if (isVi) "Lời bài hát trực tiếp (Live Lyrics)" else "Live Lyrics (Opt-in)",
                                        liveLyricsOn,
                                    ) {
                                        onLiveLyricsOnChange(it)
                                        prefs.edit().putBoolean("cast_live_lyrics_opt_in", it).apply()
                                    }
                                    GroupDivider()
                                    ToggleRow(
                                        IsleIcons.Moon, IsleColors.TileOrange,
                                        if (isVi) "Giờ yên lặng theo DND" else "Quiet hours (follow DND)",
                                        quietDnd,
                                    ) {
                                        onQuietDndChange(it)
                                        prefs.edit().putBoolean("cast_quiet_dnd", it).apply()
                                    }
                                    GroupDivider()
                                    ToggleRow(
                                        IsleIcons.Clock, IsleColors.TileOrange,
                                        if (isVi) "Lịch giờ yên lặng" else "Quiet hours schedule",
                                        quietSchedule,
                                        subtitle = "${QuietHours.format(quietStart)} – ${QuietHours.format(quietEnd)}",
                                    ) {
                                        onQuietScheduleChange(it)
                                        prefs.edit().putBoolean("cast_quiet_schedule", it).apply()
                                    }
                                    GroupDivider()
                                    ToggleRow(
                                        IsleIcons.Battery, IsleColors.TileGreen,
                                        if (isVi) "Giữ thẻ sạc đến khi rút dây" else "Keep charging card plugged in",
                                        chargingKeep,
                                    ) {
                                        onChargingKeepChange(it)
                                        prefs.edit().putBoolean("cast_charging_keep", it).apply()
                                    }
                                    GroupDivider()
                                    // Language toggle
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            if (isVi) "Ngôn ngữ" else "Language",
                                            color = LiquidColors.TextPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f),
                                        )
                                        ChoiceChip(
                                            label = "Tiếng Việt",
                                            selected = appLang == "vi",
                                            onClick = {
                                                onAppLangChange("vi")
                                                Lang.setLang(context, "vi")
                                            },
                                            height = 34.dp,
                                            horizontalPadding = 10.dp,
                                        )
                                        ChoiceChip(
                                            label = "English",
                                            selected = appLang != "vi",
                                            onClick = {
                                                onAppLangChange("en")
                                                Lang.setLang(context, "en")
                                            },
                                            height = 34.dp,
                                            horizontalPadding = 10.dp,
                                        )
                                    }
                                    GroupDivider()
                                    NavRow(
                                        IsleIcons.Refresh, IsleColors.TileBlue,
                                        if (isVi) "Chạy lại hướng dẫn cấp quyền" else "Run setup guide again",
                                        onClick = onRedoSetup,
                                    )
                                }
                            }
                        }
                    }
                }

                // =============================================================
                // TAB 2: ỨNG DỤNG (EMBEDDED DIRECTLY ON THE FLOATING DOCK)
                // =============================================================
                else -> AppsScreen(
                    context = context,
                    prefs = prefs,
                    onBack = { selectedTab = 0 },
                    embedded = true,
                )
            }
        }

        // Floating Translucent Liquid Glass 3-Tab Bottom Dock
        LiquidGlassDock(
            tabs = dockTabs,
            selectedIndex = selectedTab,
            onTabSelected = { selectedTab = it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding(),
        )
    }
}
