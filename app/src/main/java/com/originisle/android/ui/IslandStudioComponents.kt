package com.originisle.android.ui

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.drawable.Icon
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.originisle.android.R
import com.originisle.android.banner.LiquidGlassBannerManager
import com.originisle.android.ui.liquid.LiquidColors
import com.originisle.android.ui.liquid.LiquidDropSwitch
import com.originisle.android.ui.liquid.LiquidSurface
import com.originisle.android.ui.liquid.LiquidWaveSlider
import com.originisle.android.ui.liquid.liquidPress

/**
 * Hero Island Stage 2.0 (Deep Ocean Liquid Glass):
 * Live simulated Dynamic Island pill with pulsing status dot, 1 unified mercury master switch,
 * and 3 quick 1-tap status chips (Permissions / Liquid Glass / BankGuard).
 */
@Composable
fun HeroIslandDashboardCard(
    context: Context,
    castOn: Boolean,
    connected: Boolean,
    permissionsOk: Boolean,
    liquidGlassOn: Boolean,
    bankGuardOn: Boolean,
    onToggleCast: (Boolean) -> Unit,
    onOpenActivity: () -> Unit,
    onOpenPermissions: () -> Unit,
    onJumpToIslands: () -> Unit,
) {
    val isVi = Lang.isVi(context)
    val rimColor by animateColorAsState(
        targetValue = when {
            castOn && connected -> LiquidColors.OceanGlowCyan
            castOn -> LiquidColors.AppleOrange
            else -> LiquidColors.GlassHairlineTop
        },
        animationSpec = tween(300),
        label = "hero_rim",
    )

    val pulseTransition = rememberInfiniteTransition(label = "heroDotPulse")
    val dotAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "heroDotAlpha",
    )

    LiquidSurface(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 26.dp,
        contentPadding = PaddingValues(18.dp),
        accentBorder = rimColor,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // Live simulated Dynamic Island pill centered at top
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(CircleShape)
                        .background(Color.Black)
                        .border(
                            1.dp,
                            if (castOn && connected) LiquidColors.OceanGlowCyan.copy(alpha = 0.7f) else Color(0xFF263547),
                            CircleShape,
                        )
                        .liquidPress(rippleColor = LiquidColors.OceanGlowCyan, onClick = onOpenActivity)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .alpha(if (castOn && connected) dotAlpha else 1f)
                            .clip(CircleShape)
                            .background(
                                when {
                                    castOn && connected -> LiquidColors.AppleGreen
                                    castOn -> LiquidColors.AppleOrange
                                    else -> LiquidColors.TextTertiary
                                },
                            ),
                    )
                    Text(
                        text = if (castOn && connected) "LTMori Live"
                        else if (castOn) (if (isVi) "Đang kết nối..." else "Connecting...")
                        else (if (isVi) "Đảo đang tắt" else "Island Off"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                    // Camera punch-hole anchor
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF101520))
                            .border(1.dp, Color(0xFF243448), CircleShape),
                    )
                    Text(
                        text = if (castOn) "ON" else "OFF",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (castOn) LiquidColors.OceanGlowCyan else LiquidColors.TextSecondary,
                    )
                }
            }

            // Unified Master Switch Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isVi) "Đảo Động LTMori" else "LTMori Dynamic Island",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = LiquidColors.TextPrimary,
                    )
                    Text(
                        text = when {
                            castOn && connected -> if (isVi) "Đang hoạt động · Chạm thanh đảo xem nhật ký" else "Active · Tap pill to view activity"
                            castOn -> if (isVi) "Đang chờ dịch vụ thông báo kết nối lại" else "Waiting for listener reconnect"
                            else -> if (isVi) "Bật để chuyển tiếp thông báo, nhạc, OTP lên đảo" else "Turn on to cast notifications, media & OTP"
                        },
                        fontSize = 12.sp,
                        color = LiquidColors.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(12.dp))
                LiquidDropSwitch(
                    checked = castOn,
                    onCheckedChange = onToggleCast,
                )
            }

            // 3 Quick Interactive Status Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HeroStatusChip(
                    label = if (permissionsOk) (if (isVi) "Quyền: Đủ" else "Perms: OK") else (if (isVi) "Thiếu quyền" else "Fix perms"),
                    active = permissionsOk,
                    accent = if (permissionsOk) LiquidColors.AppleGreen else LiquidColors.AppleOrange,
                    onClick = onOpenPermissions,
                    modifier = Modifier.weight(1f),
                )
                HeroStatusChip(
                    label = if (isVi) (if (liquidGlassOn) "Kính Lỏng" else "Kính: Tắt") else (if (liquidGlassOn) "Glass: ON" else "Glass: OFF"),
                    active = liquidGlassOn,
                    accent = LiquidColors.OceanGlowCyan,
                    onClick = onJumpToIslands,
                    modifier = Modifier.weight(1f),
                )
                HeroStatusChip(
                    label = if (isVi) (if (bankGuardOn) "Né Bank" else "Bank: Tắt") else (if (bankGuardOn) "BankGuard" else "Guard: OFF"),
                    active = bankGuardOn,
                    accent = LiquidColors.AppleBlue,
                    onClick = onJumpToIslands,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun HeroStatusChip(
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(if (active) accent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f))
            .border(
                0.75.dp,
                if (active) accent.copy(alpha = 0.45f) else LiquidColors.GlassBorderSubtle,
                shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (active) accent else LiquidColors.TextTertiary),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (active) Color.White else LiquidColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Interactive Liquid Glass Studio 3.0:
 * - Real-time preview of selected theme & transparency
 * - 3 Theme Presets: Crystal / Obsidian / Dynamic Tint
 * - LiquidWaveSlider (iOS Control Center liquid-pouring wave slider)
 * - Display Duration Selector (3s / 4.5s / 6s / 8s)
 * - Toggle for 120Hz Motion & Specular Shimmer (`liquid_glass_motion`)
 * - 1-tap Live Preview firing real Liquid Glass Motion 3.0 banner with Reply & Mark Read pills
 */
@Composable
fun LiquidGlassStudioSection(
    context: Context,
    prefs: SharedPreferences,
    transparency: Int,
    onTransparencyChange: (Int) -> Unit,
) {
    val isVi = Lang.isVi(context)
    var theme by remember { mutableStateOf(prefs.getString("liquid_glass_theme", "crystal") ?: "crystal") }
    var durationMs by remember { mutableLongStateOf(prefs.getLong("liquid_glass_duration_ms", LiquidGlassBannerManager.DEFAULT_DURATION_MS)) }
    var motionOn by remember { mutableStateOf(prefs.getBoolean("liquid_glass_motion", true)) }

    val t = transparency.coerceIn(10, 100) / 100f
    val previewBg = when (theme) {
        "obsidian" -> Brush.verticalGradient(
            listOf(
                Color(0xFF101014).copy(alpha = (1f - t * 0.4f).coerceIn(0.6f, 0.96f)),
                Color(0xFF040406).copy(alpha = (1f - t * 0.35f).coerceIn(0.65f, 0.98f)),
            ),
        )
        "dynamic_tint" -> Brush.verticalGradient(
            listOf(
                Color(0xFF0068FF).copy(alpha = 0.28f + (1f - t) * 0.25f),
                Color(0xFF0B1324).copy(alpha = 0.85f - t * 0.35f),
            ),
        )
        else -> Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.14f + t * 0.22f),
                Color(0xFF0D1E34).copy(alpha = 0.88f - t * 0.55f),
            ),
        )
    }
    val previewBorder = when (theme) {
        "obsidian" -> Color.White.copy(alpha = 0.28f)
        "dynamic_tint" -> LiquidColors.OceanGlowCyan.copy(alpha = 0.85f)
        else -> Color.White.copy(alpha = 0.65f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Live Preview Box
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF0A1F3C), Color(0xFF0F2E52), Color(0xFF081A2E)),
                    ),
                )
                .padding(14.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(previewBg)
                    .border(1.dp, previewBorder, RoundedCornerShape(22.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0068FF)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Z", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (isVi) "Nguyễn Minh Hùng" else "Alex Nguyen",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                if (isVi) "bây giờ" else "now",
                                color = Color(0xFFC7C7CC),
                                fontSize = 10.5.sp,
                            )
                        }
                        Text(
                            if (isVi) "Kính lỏng iOS 3.0 ánh sáng lướt cực mượt!" else "Liquid Glass 3.0 specular motion!",
                            color = Color(0xFFF5F5F7),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(LiquidColors.OceanGlowPrimary.copy(alpha = 0.55f))
                            .border(0.7.dp, LiquidColors.OceanGlowCyan.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    ) {
                        Text(
                            if (isVi) "Trả lời" else "Reply",
                            color = Color.White,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.2f))
                            .border(0.7.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    ) {
                        Text(
                            if (isVi) "Đã đọc" else "Mark read",
                            color = Color.White,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        // 2. Theme Preset Selector
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(
                "crystal" to (if (isVi) "Kính Sáng" else "Crystal"),
                "obsidian" to (if (isVi) "Đen OLED" else "Obsidian"),
                "dynamic_tint" to (if (isVi) "Ánh Màu App" else "Dynamic Tint"),
            ).forEach { (key, label) ->
                ChoiceChip(
                    label = label,
                    selected = theme == key,
                    onClick = {
                        theme = key
                        prefs.edit().putString("liquid_glass_theme", key).apply()
                    },
                    modifier = Modifier.weight(1f),
                    height = 38.dp,
                )
            }
        }

        // 3. Liquid Wave Slider for Transparency
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (isVi) "Độ trong suốt: $transparency%" else "Transparency: $transparency%",
                fontSize = 12.5.sp,
                color = LiquidColors.TextSecondary,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${durationMs / 1000.0}s",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = LiquidColors.OceanGlowCyan,
            )
        }
        LiquidWaveSlider(
            value = transparency,
            range = 10..100,
            onValueChange = { onTransparencyChange(it) },
            onValueChangeFinished = { onTransparencyChange(it) },
        )

        // 4. Display Duration Chips
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(3000L to "3s", 4500L to "4.5s", 6000L to "6s", 8000L to "8s").forEach { (ms, label) ->
                ChoiceChip(
                    label = label,
                    selected = durationMs == ms,
                    onClick = {
                        durationMs = ms
                        prefs.edit().putLong("liquid_glass_duration_ms", ms).apply()
                    },
                    modifier = Modifier.weight(1f),
                    height = 36.dp,
                )
            }
        }

        // 5. 120Hz Motion & Specular Light Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                Text(
                    if (isVi) "Ánh sáng lướt & chuyển động 120Hz" else "Specular shimmer & 120Hz motion",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = LiquidColors.TextPrimary,
                )
                Text(
                    if (isVi) "Vệt sáng lướt mặt kính + thanh đếm ngược cạnh dưới" else "Glass light sweep + countdown hairline bar",
                    fontSize = 11.5.sp,
                    color = LiquidColors.TextSecondary,
                )
            }
            LiquidDropSwitch(
                checked = motionOn,
                onCheckedChange = {
                    motionOn = it
                    prefs.edit().putBoolean("liquid_glass_motion", it).apply()
                },
            )
        }

        // 6. One-Tap Live Test Button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            LiquidColors.OceanGlowPrimary.copy(alpha = 0.35f),
                            LiquidColors.OceanGlowCyan.copy(alpha = 0.25f),
                        ),
                    ),
                )
                .border(1.dp, LiquidColors.OceanGlowCyan.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                .liquidPress(rippleColor = LiquidColors.OceanGlowCyan) {
                    if (!Settings.canDrawOverlays(context)) {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}"),
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                        return@liquidPress
                    }
                    val demoIcon = Icon.createWithResource(context, R.mipmap.ic_launcher_round)
                    val dummyPi = PendingIntent.getBroadcast(
                        context,
                        9091,
                        Intent("com.originisle.android.DEMO_ACTION").setPackage(context.packageName),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                    val replyAction = Notification.Action.Builder(
                        Icon.createWithResource(context, R.drawable.ic_chat),
                        if (isVi) "Trả lời" else "Reply",
                        dummyPi,
                    ).build()
                    val readAction = Notification.Action.Builder(
                        Icon.createWithResource(context, R.drawable.ic_chat),
                        if (isVi) "Đã đọc" else "Mark read",
                        dummyPi,
                    ).build()
                    LiquidGlassBannerManager.show(
                        context = context,
                        title = if (isVi) "Nguyễn Minh Hùng" else "Alex Nguyen",
                        text = if (isVi) "Thử nghiệm Kính Lỏng 3.0 ($theme · $transparency%)" else "Testing Liquid Glass 3.0 ($theme · $transparency%)",
                        appLabel = "Zalo",
                        avatarIcon = demoIcon,
                        appIcon = demoIcon,
                        packageName = "com.zing.zalo",
                        actions = listOf(replyAction, readAction),
                        forceShowForPreview = true,
                    )
                }
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (isVi) "✨ Bắn thử Kính Lỏng 3.0 ngay" else "✨ Test Liquid Glass 3.0 Now",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
        }
    }
}
