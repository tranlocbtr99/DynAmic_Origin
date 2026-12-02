package com.originisle.android.ui.liquid

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.launch

/**
 * Unified liquid physics motion system (Droplet / Mercury / Viscous springs + touch water ripple).
 */
object LiquidSprings {
    fun <T> droplet(): SpringSpec<T> = spring(
        dampingRatio = 0.46f,
        stiffness = 360f,
    )

    fun <T> mercury(): SpringSpec<T> = spring(
        dampingRatio = 0.56f,
        stiffness = 310f,
    )

    fun <T> viscous(): SpringSpec<T> = spring(
        dampingRatio = 0.70f,
        stiffness = 240f,
    )

    val expandEnter: EnterTransition = fadeIn(animationSpec = tween(220)) +
        expandVertically(
            animationSpec = spring(
                dampingRatio = 0.68f,
                stiffness = 260f,
                visibilityThreshold = IntSize.VisibilityThreshold,
            ),
        )

    val expandExit: ExitTransition = fadeOut(animationSpec = tween(160)) +
        shrinkVertically(
            animationSpec = spring(
                dampingRatio = 0.78f,
                stiffness = 320f,
                visibilityThreshold = IntSize.VisibilityThreshold,
            ),
        )

    fun tabTransition(): ContentTransform {
        return (fadeIn(animationSpec = spring(dampingRatio = 0.72f, stiffness = 320f)) +
            scaleIn(initialScale = 0.96f, animationSpec = spring(dampingRatio = 0.54f, stiffness = 300f)))
            .togetherWith(
                fadeOut(animationSpec = tween(130)) +
                    scaleOut(targetScale = 1.025f, animationSpec = tween(130)),
            )
    }
}

/**
 * 2-layer liquid touch effect:
 * 1. Elastic droplet squash & stretch on press.
 * 2. Luminous water-ripple ring expanding from exact touch coordinates.
 */
fun Modifier.liquidPress(
    enabled: Boolean = true,
    rippleColor: Color = LiquidColors.OceanGlowCyan,
    scaleDown: Float = 0.94f,
    onClick: () -> Unit,
): Modifier = composed {
    if (!enabled) return@composed this

    var isPressed by remember { mutableStateOf(false) }
    var rippleCenter by remember { mutableStateOf(Offset.Zero) }
    val rippleProgress = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val scaleX by animateFloatAsState(
        targetValue = if (isPressed) (scaleDown + 0.08f).coerceAtMost(1.03f) else 1f,
        animationSpec = spring(dampingRatio = 0.44f, stiffness = 390f),
        label = "liquidPressX",
    )
    val scaleY by animateFloatAsState(
        targetValue = if (isPressed) scaleDown else 1f,
        animationSpec = spring(dampingRatio = 0.44f, stiffness = 340f),
        label = "liquidPressY",
    )

    this
        .graphicsLayer {
            this.scaleX = scaleX
            this.scaleY = scaleY
        }
        .drawWithContent {
            drawContent()
            val p = rippleProgress.value
            if (p < 0.99f) {
                val maxR = size.maxDimension * 0.9f
                val alpha = (1f - p) * (1f - p) * 0.42f
                drawCircle(
                    color = rippleColor.copy(alpha = alpha),
                    radius = maxR * p,
                    center = rippleCenter,
                    style = Stroke(width = (3.5f * (1f - p) + 1f)),
                )
            }
        }
        .pointerInput(onClick) {
            detectTapGestures(
                onPress = { offset ->
                    rippleCenter = offset
                    isPressed = true
                    scope.launch {
                        rippleProgress.snapTo(0f)
                        rippleProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 460, easing = FastOutSlowInEasing),
                        )
                    }
                    tryAwaitRelease()
                    isPressed = false
                },
                onTap = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                },
            )
        }
}
