package com.originisle.android.ui

import android.app.Notification
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.drawable.Icon
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.originisle.android.R
import com.originisle.android.banner.LiquidGlassBannerManager
import com.originisle.android.island.PlaygroundService
import com.originisle.android.service.NotificationCastListener

/**
 * Hero Island Live Card displayed at the top of Tab 0 (Home).
 * Gives instant visual feedback of the island state and a 1-tap master switch.
 */
@Composable
fun HeroIslandDashboardCard(
    context: Context,
    castOn: Boolean,
    connected: Boolean,
    onToggleCast: (Boolean) -> Unit,
    onOpenActivity: () -> Unit,
) {
    val isVi = Lang.isVi(context)
    val rimColor by animateColorAsState(
        targetValue = when {
            castOn && connected -> IsleColors.Good.copy(alpha = 0.65f)
            castOn -> IsleColors.Warn.copy(alpha = 0.65f)
            else -> Color.White.copy(alpha = 0.14f)
        },
        animationSpec = tween(300),
        label = "hero_rim",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(0xFF1A1F38),
                        Color(0xFF141522),
                        Color(0xFF0E0E14),
                    ),
                ),
            )
            .border(1.dp, rimColor, RoundedCornerShape(24.dp))
            .padding(18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // Live simulated Dynamic Island pill centered at top
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(CircleShape)
                        .background(Color.Black)
                        .border(
                            1.dp,
                            if (castOn && connected) Color(0xFF3A63F0).copy(alpha = 0.7f) else Color(0xFF2E2E35),
                            CircleShape,
                        )
                        .clickable { onOpenActivity() }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    castOn && connected -> IsleColors.Good
                                    castOn -> IsleColors.Warn
                                    else -> IsleColors.TextSecondary
                                },
                            ),
                    )
                    Text(
                        text = if (castOn && connected) "LTMori Live" else if (castOn) (if (isVi) "Đang kết nối..." else "Connecting...") else (if (isVi) "Đảo đang tắt" else "Island Off"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                    // Camera punch-hole visual anchor
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF16161C))
                            .border(1.dp, Color(0xFF2B2B36), CircleShape),
                    )
                    Text(
                        text = if (castOn) "ON" else "OFF",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (castOn) IsleColors.GoodText else IsleColors.TextSecondary,
                    )
                }
            }

            // Master Switch Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isVi) "Đảo Động LTMori" else "LTMori Dynamic Island",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = IsleColors.Text,
                    )
                    Text(
                        text = when {
                            castOn && connected -> if (isVi) "Đang hoạt động · Chạm thanh đảo để xem nhật ký" else "Active · Tap pill to view activity"
                            castOn -> if (isVi) "Đang chờ dịch vụ thông báo kết nối lại" else "Waiting for listener reconnect"
                            else -> if (isVi) "Bật để chuyển tiếp thông báo, nhạc, OTP lên đảo" else "Turn on to cast notifications, media & OTP"
                        },
                        fontSize = 12.sp,
                        color = IsleColors.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = castOn,
                    onCheckedChange = onToggleCast,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = IsleColors.Accent,
                        uncheckedThumbColor = IsleColors.TextSecondary,
                        uncheckedTrackColor = IsleColors.SwitchOff,
                    ),
                )
            }
        }
    }
}

/**
 * Compact collapsible Developer Notice card so the top of HomeScreen stays clean and uncluttered.
 */
@Composable
fun CompactDevNoticeCard(context: Context) {
    var expanded by remember { mutableStateOf(false) }
    val isVi = Lang.isVi(context)
    GroupCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(IsleColors.TileAmber.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        IsleIcons.Heart,
                        contentDescription = null,
                        tint = IsleColors.TileAmber,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        if (isVi) "Thông báo từ Nhà Phát Triển" else "Developer Notice",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = IsleColors.Text,
                    )
                    if (!expanded) {
                        Text(
                            "LocTM · tranlocbtr99@gmail.com (chạm để xem)",
                            fontSize = 11.5.sp,
                            color = IsleColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Icon(
                    IsleIcons.ChevronRight,
                    contentDescription = null,
                    tint = IsleColors.Chevron,
                    modifier = Modifier.size(18.dp),
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Cảm ơn các bạn đã đồng hành, do kinh phí hạn chế nên NPT sẽ cập nhật chậm hơn ở các phiên bản sau, mọi ý kiến đóng góp xin gửi về gmail: tranlocbtr99@gmail.com",
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = IsleColors.Text,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(IsleColors.Accent.copy(alpha = 0.15f))
                                .clickable {
                                    runCatching {
                                        val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                                            data = Uri.parse("mailto:tranlocbtr99@gmail.com")
                                            putExtra(Intent.EXTRA_SUBJECT, "Góp ý LTMori")
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(emailIntent)
                                    }.onFailure {
                                        Toast.makeText(context, "Không mở được ứng dụng Email", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("Gửi phản hồi Email", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = IsleColors.Accent)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(IsleColors.SurfaceHigh)
                                .clickable {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Email NPT", "tranlocbtr99@gmail.com"))
                                    Toast.makeText(context, "Đã sao chép: tranlocbtr99@gmail.com", Toast.LENGTH_SHORT).show()
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("Sao chép Gmail", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = IsleColors.TextSecondary)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Interactive Liquid Glass Studio:
 * - Real-time preview of the selected Liquid Glass theme & transparency
 * - 3 Theme Presets: Crystal / Obsidian / Dynamic Tint
 * - Transparency Slider + Duration Selector (3s / 4.5s / 6s / 8s)
 * - 1-tap "Bắn thử thông báo thật" button to preview the live system overlay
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
                Color(0xFF141418).copy(alpha = 0.88f - t * 0.55f),
            ),
        )
    }
    val previewBorder = when (theme) {
        "obsidian" -> Color.White.copy(alpha = 0.28f)
        "dynamic_tint" -> Color(0xFF2B8AFF).copy(alpha = 0.85f)
        else -> Color.White.copy(alpha = 0.65f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Real-time Interactive Preview Box
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF1B2444), Color(0xFF2E1A47), Color(0xFF152A3B)),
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
                            if (isVi) "Kính lỏng iOS hiển thị cực mượt trên OriginOS!" else "Liquid Glass looks super crisp on OriginOS!",
                            color = Color(0xFFF5F5F7),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                // Simulated Quick Action Glass Pill
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.22f))
                            .border(0.7.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    ) {
                        Text(
                            if (isVi) "Đánh dấu đã đọc" else "Mark read",
                            color = Color.White,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        // 2. Theme Preset Selector
        Text(
            if (isVi) "Phong cách Kính Lỏng" else "Liquid Glass Theme",
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = IsleColors.TextSecondary,
        )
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
                )
            }
        }

        // 3. Transparency Slider
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (isVi) "Độ trong suốt: $transparency%" else "Transparency: $transparency%",
                fontSize = 12.5.sp,
                color = IsleColors.TextSecondary,
                modifier = Modifier.weight(1f),
            )
            Text(
                if (isVi) "${durationMs / 1000.0}s" else "${durationMs / 1000.0}s",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = IsleColors.AccentText,
            )
        }
        Slider(
            value = transparency.toFloat(),
            onValueChange = { newVal ->
                val v = kotlin.math.round(newVal).toInt()
                onTransparencyChange(v)
            },
            valueRange = 10f..100f,
            colors = SliderDefaults.colors(
                thumbColor = IsleColors.TilePurple,
                activeTrackColor = IsleColors.TilePurple,
                inactiveTrackColor = IsleColors.SurfaceHigher,
            ),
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
                )
            }
        }

        // 5. One-Tap Live Test Button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(IsleColors.Accent.copy(alpha = 0.2f))
                .border(1.dp, IsleColors.Accent.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                .clickable {
                    if (!Settings.canDrawOverlays(context)) {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}"),
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                        return@clickable
                    }
                    val demoIcon = Icon.createWithResource(context, R.mipmap.ic_launcher_round)
                    val dummyPi = PendingIntent.getBroadcast(
                        context,
                        9091,
                        Intent("com.originisle.android.DEMO_ACTION").setPackage(context.packageName),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                    val demoAction = Notification.Action.Builder(
                        Icon.createWithResource(context, R.drawable.ic_chat),
                        if (isVi) "Đánh dấu đã đọc" else "Mark read",
                        dummyPi,
                    ).build()
                    LiquidGlassBannerManager.show(
                        context = context,
                        title = if (isVi) "Nguyễn Minh Hùng" else "Alex Nguyen",
                        text = if (isVi) "Thử nghiệm Kính Lỏng iOS ($theme · $transparency%)" else "Testing Liquid Glass ($theme · $transparency%)",
                        appLabel = "Zalo",
                        avatarIcon = demoIcon,
                        appIcon = demoIcon,
                        packageName = "com.zing.zalo",
                        actions = listOf(demoAction),
                        forceShowForPreview = true,
                    )
                }
                .padding(vertical = 11.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (isVi) "✨ Bắn thử Kính Lỏng thật ngay" else "✨ Test Live Liquid Glass Now",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = IsleColors.AccentText,
            )
        }
    }
}
