package com.originisle.android.ui.liquid

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** Shared HazeState provided by MainActivity so every LiquidSurface refracts the AGSL ocean. */
val LocalHazeState = compositionLocalOf<HazeState?> { null }

/** Explicit Haze 1.2.x styles with non-unspecified backgroundColor so drawEffectWithGraphicsLayer never throws. */
val OceanHazeStyle = HazeStyle(
    backgroundColor = LiquidColors.DarkBackground,
    tint = HazeTint(LiquidColors.GlassSurfaceDark),
    blurRadius = 20.dp,
)

val DockHazeStyle = HazeStyle(
    backgroundColor = LiquidColors.DarkBackground,
    tint = HazeTint(Color(0x8009182E)),
    blurRadius = 24.dp,
)

/**
 * True Liquid Glass card: live backdrop blur via `hazeEffect` + Fresnel hairline border + ambient shadow.
 */
@Composable
fun LiquidSurface(
    modifier: Modifier = Modifier,
    hazeState: HazeState? = LocalHazeState.current,
    cornerRadius: Dp = 24.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    accentBorder: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val glassModifier = if (hazeState != null) {
        modifier.clip(shape).hazeEffect(state = hazeState, style = OceanHazeStyle)
    } else {
        modifier.clip(shape)
    }

    val topBorder = accentBorder?.copy(alpha = 0.55f) ?: LiquidColors.GlassHairlineTop
    val bottomBorder = accentBorder?.copy(alpha = 0.14f) ?: LiquidColors.GlassHairlineBottom

    Box(
        modifier = glassModifier
            .shadow(
                elevation = 12.dp,
                shape = shape,
                ambientColor = LiquidColors.OceanGlowDeep.copy(alpha = 0.28f),
                spotColor = Color.Black.copy(alpha = 0.5f),
            )
            .background(
                Brush.verticalGradient(
                    listOf(LiquidColors.GlassFillTop, LiquidColors.GlassFillBottom),
                ),
            )
            .border(
                width = 0.85.dp,
                brush = Brush.verticalGradient(listOf(topBorder, bottomBorder)),
                shape = shape,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content,
        )
    }
}

/** 2x2 Bento Glass Tile for 1-tap toggling core Island features. */
@Composable
fun LiquidBentoTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    active: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = LocalHazeState.current,
) {
    val shape = RoundedCornerShape(22.dp)
    val bgTop by animateColorAsState(
        targetValue = if (active) accentColor.copy(alpha = 0.24f) else LiquidColors.GlassFillTop,
        animationSpec = LiquidSprings.mercury(),
        label = "bentoBgTop",
    )
    val bgBot by animateColorAsState(
        targetValue = if (active) accentColor.copy(alpha = 0.08f) else LiquidColors.GlassFillBottom,
        animationSpec = LiquidSprings.mercury(),
        label = "bentoBgBot",
    )
    val borderTop by animateColorAsState(
        targetValue = if (active) accentColor.copy(alpha = 0.68f) else LiquidColors.GlassHairlineTop,
        animationSpec = LiquidSprings.mercury(),
        label = "bentoBorder",
    )

    val baseMod = if (hazeState != null) {
        modifier.clip(shape).hazeEffect(state = hazeState, style = OceanHazeStyle)
    } else {
        modifier.clip(shape)
    }

    Box(
        modifier = baseMod
            .background(Brush.verticalGradient(listOf(bgTop, bgBot)))
            .border(
                0.85.dp,
                Brush.verticalGradient(listOf(borderTop, LiquidColors.GlassHairlineBottom)),
                shape,
            )
            .liquidPress(rippleColor = accentColor, onClick = onClick)
            .padding(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (active) accentColor else Color.White.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (active) Color.White else LiquidColors.TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (active) accentColor else Color.White.copy(alpha = 0.2f)),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    color = LiquidColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    color = if (active) LiquidColors.OceanGlowCyan else LiquidColors.TextSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Minimal Fluid OS uppercase cyan section label. */
@Composable
fun LiquidSectionLabel(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = title.uppercase(),
            color = LiquidColors.OceanGlowCyan.copy(alpha = 0.9f),
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            letterSpacing = 0.9.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = LiquidColors.TextSecondary,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Mercury-drop stretching switch (LiquidDropSwitch):
 * Stretches horizontally at mid-travel like a liquid droplet, then snaps round.
 */
@Composable
fun LiquidDropSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    accentColor: Color = LiquidColors.OceanGlowPrimary,
) {
    val haptic = LocalHapticFeedback.current
    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = LiquidSprings.mercury(),
        label = "dropSwitchProgress",
    )
    val trackStart by animateColorAsState(
        targetValue = if (checked) accentColor else Color(0xFF233245),
        animationSpec = LiquidSprings.viscous(),
        label = "dropTrackStart",
    )
    val trackEnd by animateColorAsState(
        targetValue = if (checked) LiquidColors.OceanGlowCyan else Color(0xFF172231),
        animationSpec = LiquidSprings.viscous(),
        label = "dropTrackEnd",
    )

    val midStretch = (1f - abs(progress * 2f - 1f)).coerceIn(0f, 1f)
    val thumbWidth = 26.dp + (7.dp * midStretch)
    val maxOffset = 22.dp - (3.5.dp * midStretch)
    val thumbOffset = maxOffset * progress

    val clickMod = if (onCheckedChange != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
        ) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onCheckedChange(!checked)
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .width(52.dp)
            .height(30.dp)
            .clip(CircleShape)
            .background(Brush.horizontalGradient(listOf(trackStart, trackEnd)))
            .border(
                width = 0.75.dp,
                color = if (checked) LiquidColors.OceanGlowCyan.copy(alpha = 0.65f) else LiquidColors.GlassBorderSubtle,
                shape = CircleShape,
            )
            .then(clickMod)
            .padding(horizontal = 2.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(thumbWidth)
                .height(26.dp)
                .shadow(5.dp, CircleShape, spotColor = Color.Black.copy(alpha = 0.45f))
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFDCEEFF)))),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .offset(x = 5.dp, y = 4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.95f)),
            )
        }
    }
}

/** Liquid Action Pill with droplet bounce + water ripple. */
@Composable
fun LiquidActionPill(
    text: String,
    icon: ImageVector? = null,
    active: Boolean = false,
    accentColor: Color = LiquidColors.OceanGlowPrimary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgColor by animateColorAsState(
        targetValue = if (active) accentColor.copy(alpha = 0.26f) else Color.White.copy(alpha = 0.06f),
        animationSpec = LiquidSprings.mercury(),
        label = "liquidPillBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (active) accentColor.copy(alpha = 0.62f) else LiquidColors.GlassBorderSubtle,
        animationSpec = LiquidSprings.mercury(),
        label = "liquidPillBorder",
    )

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor)
            .border(0.75.dp, borderColor, RoundedCornerShape(16.dp))
            .liquidPress(rippleColor = accentColor, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) Color.White else accentColor,
                modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            color = if (active) Color.White else LiquidColors.TextPrimary.copy(alpha = 0.88f),
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Elastic sliding liquid capsule segmented control. */
@Composable
fun LiquidSegmentedBar(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
) {
    val haptic = LocalHapticFeedback.current
    val safeIndex = selectedIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0))
    val shape = RoundedCornerShape(16.dp)
    val innerHeight = (height - 6.dp).coerceAtLeast(30.dp)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.05f))
            .border(0.7.dp, LiquidColors.GlassBorderSubtle, shape)
            .padding(3.dp),
    ) {
        val segWidth = maxWidth / options.size.coerceAtLeast(1)
        val indicatorX by animateDpAsState(
            targetValue = segWidth * safeIndex,
            animationSpec = LiquidSprings.mercury(),
            label = "segIndicatorX",
        )

        Box(
            modifier = Modifier
                .offset(x = indicatorX)
                .width(segWidth)
                .height(innerHeight)
                .clip(RoundedCornerShape(13.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            LiquidColors.OceanGlowPrimary.copy(alpha = 0.55f),
                            LiquidColors.OceanGlowCyan.copy(alpha = 0.35f),
                        ),
                    ),
                )
                .border(0.75.dp, LiquidColors.OceanGlowCyan.copy(alpha = 0.6f), RoundedCornerShape(13.dp)),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEachIndexed { idx, label ->
                val isSelected = idx == safeIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(innerHeight)
                        .clip(RoundedCornerShape(13.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSelect(idx)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = if (isSelected) Color.White else LiquidColors.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * iOS Control Center-style liquid-pouring wave slider with live animated ocean crest.
 */
@Composable
fun LiquidWaveSlider(
    value: Int,
    range: IntRange,
    onValueChange: (Int) -> Unit,
    onValueChangeFinished: (Int) -> Unit = onValueChange,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    var dragFraction by remember(value) {
        mutableFloatStateOf(((value - range.first).toFloat() / (range.last - range.first).coerceAtLeast(1)).coerceIn(0f, 1f))
    }
    val animatedFraction by animateFloatAsState(
        targetValue = dragFraction,
        animationSpec = LiquidSprings.mercury(),
        label = "liquidSliderFill",
    )
    val waveTransition = rememberInfiniteTransition(label = "sliderWave")
    val wavePhase by waveTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "sliderWavePhase",
    )

    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.8.dp, LiquidColors.GlassBorderSubtle, shape)
            .pointerInput(range) {
                detectTapGestures { offset ->
                    val f = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    dragFraction = f
                    val newVal = (range.first + f * (range.last - range.first)).roundToInt().coerceIn(range.first, range.last)
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onValueChange(newVal)
                    onValueChangeFinished(newVal)
                }
            }
            .pointerInput(range) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val f = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        dragFraction = f
                        val newVal = (range.first + f * (range.last - range.first)).roundToInt().coerceIn(range.first, range.last)
                        onValueChange(newVal)
                    },
                    onDragEnd = {
                        val newVal = (range.first + dragFraction * (range.last - range.first)).roundToInt().coerceIn(range.first, range.last)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onValueChangeFinished(newVal)
                    },
                )
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val fillW = (size.width * animatedFraction).coerceAtLeast(18f)
            val h = size.height
            val path = Path().apply {
                moveTo(0f, 0f)
                lineTo(fillW, 0f)
                val steps = 12
                for (i in 0..steps) {
                    val y = h * (i.toFloat() / steps)
                    val waveX = fillW + sin(wavePhase + i * 0.65f) * 4.5f
                    lineTo(waveX.coerceIn(0f, size.width), y)
                }
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = path,
                brush = Brush.horizontalGradient(
                    listOf(
                        LiquidColors.OceanGlowDeep.copy(alpha = 0.85f),
                        LiquidColors.OceanGlowPrimary,
                        LiquidColors.OceanGlowCyan,
                    ),
                ),
            )
            drawLine(
                color = Color.White.copy(alpha = 0.35f),
                start = Offset(10f, 4f),
                end = Offset((fillW - 10f).coerceAtLeast(10f), 4f),
                strokeWidth = 2f,
            )
        }
    }
}

data class DockTabItem(
    val title: String,
    val icon: ImageVector,
)

/**
 * Floating translucent bottom dock with live `hazeEffect` blur + sliding mercury capsule.
 */
@Composable
fun LiquidGlassDock(
    tabs: List<DockTabItem>,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = LocalHazeState.current,
) {
    val haptic = LocalHapticFeedback.current
    val pillShape = RoundedCornerShape(32.dp)
    val safeIndex = selectedIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        val dockMod = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 20.dp,
                shape = pillShape,
                ambientColor = LiquidColors.OceanGlowPrimary.copy(alpha = 0.3f),
                spotColor = Color.Black.copy(alpha = 0.8f),
            )
            .clip(pillShape)
            .let { if (hazeState != null) it.hazeEffect(state = hazeState, style = DockHazeStyle) else it }
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF132844).copy(alpha = 0.66f),
                        Color(0xFF071324).copy(alpha = 0.84f),
                    ),
                ),
            )
            .border(
                width = 0.9.dp,
                brush = Brush.verticalGradient(listOf(LiquidColors.GlassHairlineTop, LiquidColors.GlassHairlineBottom)),
                shape = pillShape,
            )
            .padding(horizontal = 6.dp, vertical = 6.dp)

        BoxWithConstraints(modifier = dockMod) {
            val tabWidth = maxWidth / tabs.size.coerceAtLeast(1)
            val indicatorOffset by animateDpAsState(
                targetValue = tabWidth * safeIndex,
                animationSpec = LiquidSprings.mercury(),
                label = "dockCapsuleOffset",
            )

            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(tabWidth)
                    .height(44.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                LiquidColors.OceanGlowPrimary.copy(alpha = 0.44f),
                                LiquidColors.OceanGlowCyan.copy(alpha = 0.28f),
                            ),
                        ),
                    )
                    .border(0.8.dp, LiquidColors.OceanGlowCyan.copy(alpha = 0.55f), RoundedCornerShape(24.dp)),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { idx, tab ->
                    val isSelected = idx == safeIndex
                    val tabScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.03f else 0.94f,
                        animationSpec = LiquidSprings.droplet(),
                        label = "dockTabScale",
                    )
                    val iconColor by animateColorAsState(
                        targetValue = if (isSelected) Color.White else LiquidColors.TextSecondary,
                        animationSpec = LiquidSprings.viscous(),
                        label = "dockIconColor",
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .graphicsLayer {
                                scaleX = tabScale
                                scaleY = tabScale
                            }
                            .clip(RoundedCornerShape(24.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onTabSelected(idx)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.title,
                                tint = iconColor,
                                modifier = Modifier.size(19.dp),
                            )
                            if (isSelected) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = tab.title,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Ocean Liquid Glass Bottom Sheet for Permissions, Optimizer, OTA, and About/Donate. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiquidBottomSheet(
    onDismissRequest: () -> Unit,
    title: String,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = Color(0xFF0A1628).copy(alpha = 0.96f),
        contentColor = LiquidColors.TextPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .width(42.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(LiquidColors.OceanGlowCyan.copy(alpha = 0.45f)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                color = LiquidColors.TextPrimary,
                fontSize = 19.sp,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    color = LiquidColors.TextSecondary,
                    fontSize = 12.sp,
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            content()
        }
    }
}
