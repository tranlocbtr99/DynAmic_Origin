package com.originisle.android.banner

import android.animation.ValueAnimator
import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
import android.util.AttributeSet
import android.util.Log
import android.view.*
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.originisle.android.R

/**
 * Upgraded Apple iOS-style Dynamic Island Liquid Glass Heads-up Notification Banner.
 * Supports 3 visual presets:
 * - "crystal": Translucent frosted crystal glass (default)
 * - "obsidian": Deep OLED black glass blending with punch-hole camera
 * - "dynamic_tint": Specular glass rim & subtle ambient tint matching the source app's brand color
 *
 * Also supports Quick Action Pills (up to 2 notification actions) and "+N" coalesce badge.
 */
class LiquidGlassBannerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : FrameLayout(context, attrs, defStyleAttr) {

    private val density = context.resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density
    private fun dpI(v: Float): Int = Math.round(v * density)

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val glassSheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.1f)
    }
    private val shimmerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val countdownPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val clipPath = Path()

    private var shimmerProgress = -1f
    private var countdownFraction = 1f
    private var motionEnabled = true
    private var shimmerAnimator: ValueAnimator? = null
    private var countdownAnimator: ValueAnimator? = null

    private val boundsRect = RectF()
    private val cornerRadius = dp(26f)

    private var avatarView: ImageView
    private var badgeView: ImageView
    private var titleView: TextView
    private var countBadgeView: TextView
    private var timeView: TextView
    private var messageView: TextView
    private var thumbnailView: ImageView
    private var actionsRow: LinearLayout

    private var contentIntent: PendingIntent? = null
    private var targetPackage: String? = null
    var onDismissRequested: (() -> Unit)? = null
    var onSwipeDismissRequested: ((Float) -> Unit)? = null
    var onTouchHoldChanged: ((Boolean) -> Unit)? = null

    private var touchDownTime = 0L
    private var touchStartX = 0f
    private var touchStartY = 0f
    private var isDragging = false

    init {
        setWillNotDraw(false)
        isClickable = true
        isFocusable = false

        clipToOutline = false
        elevation = dp(14f)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            outlineAmbientShadowColor = Color.BLACK
            outlineSpotShadowColor = Color.BLACK
        }

        val outerCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpI(13f), dpI(10f), dpI(14f), dpI(10f))
        }

        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        // 1. Avatar container with app badge
        val avatarContainer = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(dpI(40f), dpI(40f)).apply {
                marginEnd = dpI(11f)
            }
        }

        avatarView = ImageView(context).apply {
            layoutParams = LayoutParams(dpI(40f), dpI(40f))
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setOval(0, 0, view.width, view.height)
                }
            }
        }
        avatarContainer.addView(avatarView)

        badgeView = ImageView(context).apply {
            layoutParams = LayoutParams(dpI(17f), dpI(17f), Gravity.BOTTOM or Gravity.END)
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = createBadgeBackground()
            setPadding(dpI(1.5f), dpI(1.5f), dpI(1.5f), dpI(1.5f))
        }
        avatarContainer.addView(badgeView)
        topRow.addView(avatarContainer)

        // 2. Middle Text Column
        val textContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f)
        }

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        titleView = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f)
            setTextColor(Color.WHITE)
            textSize = 14.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setShadowLayer(dp(3f), 0f, dp(1f), Color.parseColor("#B3000000"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        headerRow.addView(titleView)

        countBadgeView = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginStart = dpI(6f)
            }
            setTextColor(Color.WHITE)
            textSize = 10.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(dpI(6f), dpI(1.5f), dpI(6f), dpI(1.5f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10f)
                setColor(Color.parseColor("#4DFFFFFF"))
            }
            visibility = View.GONE
        }
        headerRow.addView(countBadgeView)

        val isVi = com.originisle.android.ui.Lang.isVi(context)
        timeView = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginStart = dpI(6f)
            }
            setTextColor(Color.parseColor("#C7C7CC"))
            textSize = 11.5f
            typeface = Typeface.SANS_SERIF
            setShadowLayer(dp(2f), 0f, dp(1f), Color.parseColor("#99000000"))
            text = if (isVi) "bây giờ" else "now"
        }
        headerRow.addView(timeView)
        textContainer.addView(headerRow)

        messageView = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = dpI(2f)
            }
            setTextColor(Color.parseColor("#F5F5F7"))
            textSize = 13.5f
            typeface = Typeface.SANS_SERIF
            setShadowLayer(dp(2.5f), 0f, dp(1f), Color.parseColor("#99000000"))
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        textContainer.addView(messageView)
        topRow.addView(textContainer)

        // 2b. Optional Image Thumbnail Preview (e.g. Zalo/Messenger photo message)
        thumbnailView = ImageView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dpI(42f), dpI(42f)).apply {
                marginStart = dpI(10f)
            }
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dp(10f))
                }
            }
            visibility = View.GONE
        }
        topRow.addView(thumbnailView)
        outerCol.addView(topRow)

        // 3. Optional Quick Action Pills Row
        actionsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = dpI(8f)
            }
            visibility = View.GONE
        }
        outerCol.addView(actionsRow)

        addView(outerCol, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    private fun createBadgeBackground(): Drawable {
        val shape = GradientDrawable()
        shape.shape = GradientDrawable.OVAL
        shape.setColor(Color.parseColor("#4DFFFFFF"))
        shape.setStroke(dpI(1f), Color.parseColor("#B3FFFFFF"))
        return shape
    }

    fun bind(
        title: String,
        message: String,
        appLabel: String,
        avatarIcon: Icon?,
        appIcon: Icon?,
        pi: PendingIntent?,
        packageName: String? = null,
        actions: List<Notification.Action> = emptyList(),
        coalesceCount: Int = 1,
        thumbnailBitmap: Bitmap? = null,
    ) {
        this.contentIntent = pi
        this.targetPackage = packageName
        titleView.text = title.ifBlank { appLabel }
        messageView.text = message
        val isVi = com.originisle.android.ui.Lang.isVi(context)
        timeView.text = if (isVi) "bây giờ" else "now"

        if (thumbnailBitmap != null && !thumbnailBitmap.isRecycled) {
            thumbnailView.setImageBitmap(thumbnailBitmap)
            thumbnailView.visibility = View.VISIBLE
        } else {
            thumbnailView.visibility = View.GONE
        }

        if (coalesceCount > 1) {
            countBadgeView.text = "+${coalesceCount - 1}"
            countBadgeView.visibility = View.VISIBLE
        } else {
            countBadgeView.visibility = View.GONE
        }

        // Load Avatar
        val avatarDrawable = runCatching { avatarIcon?.loadDrawable(context) }.getOrNull()
        val appDrawable = runCatching { appIcon?.loadDrawable(context) }.getOrNull()

        if (avatarDrawable != null) {
            avatarView.setImageDrawable(avatarDrawable)
            if (appDrawable != null) {
                badgeView.visibility = View.VISIBLE
                badgeView.setImageDrawable(appDrawable)
            } else {
                badgeView.visibility = View.GONE
            }
        } else if (appDrawable != null) {
            avatarView.setImageDrawable(appDrawable)
            badgeView.visibility = View.GONE
        } else {
            avatarView.setImageResource(R.mipmap.ic_launcher_round)
            badgeView.visibility = View.GONE
        }

        // Render up to 2 clickable Quick Action Glass Pills (excluding RemoteInput-only actions that require keyboard)
        actionsRow.removeAllViews()
        val usableActions = actions.filter { a ->
            a.actionIntent != null && !a.title.isNullOrBlank() && a.remoteInputs.isNullOrEmpty()
        }.take(2)
        if (usableActions.isNotEmpty()) {
            actionsRow.visibility = View.VISIBLE
            usableActions.forEachIndexed { idx, action ->
                val labelText = action.title.toString().trim().take(18)
                val lower = labelText.lowercase()
                val isPrimary = lower.contains("trả lời") || lower.contains("reply") ||
                    lower.contains("sao chép") || lower.contains("copy")
                val pill = TextView(context).apply {
                    text = labelText
                    setTextColor(Color.WHITE)
                    textSize = 12f
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    setPadding(dpI(12f), dpI(5f), dpI(12f), dpI(5f))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(14f)
                        setColor(Color.parseColor(if (isPrimary) "#660A84FF" else "#38FFFFFF"))
                        setStroke(dpI(0.85f), Color.parseColor(if (isPrimary) "#AA00D2FF" else "#66FFFFFF"))
                    }
                    isClickable = true
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ).apply {
                        if (idx > 0) marginStart = dpI(8f)
                    }
                    setOnClickListener {
                        performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                        sendPendingIntent(action.actionIntent)
                        onDismissRequested?.invoke()
                    }
                }
                actionsRow.addView(pill)
            }
        } else {
            actionsRow.visibility = View.GONE
        }

        if (width > 0 && height > 0) {
            updateShaders(width, height)
            invalidate()
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        // Let taps directly on Quick Action Pills pass through to their click listeners
        if (actionsRow.visibility == View.VISIBLE) {
            val loc = IntArray(2)
            actionsRow.getLocationOnScreen(loc)
            val rx = ev.rawX.toInt()
            val ry = ev.rawY.toInt()
            if (rx >= loc[0] && rx <= loc[0] + actionsRow.width && ry >= loc[1] && ry <= loc[1] + actionsRow.height) {
                return false
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        executeTapAction()
        onDismissRequested?.invoke()
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchDownTime = System.currentTimeMillis()
                touchStartX = event.rawX
                touchStartY = event.rawY
                isDragging = false
                onTouchHoldChanged?.invoke(true)
                animate().scaleX(0.97f).scaleY(0.97f).setDuration(80).start()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val deltaX = event.rawX - touchStartX
                val deltaY = event.rawY - touchStartY
                if (Math.abs(deltaX) > dp(10f) && Math.abs(deltaX) > Math.abs(deltaY)) {
                    isDragging = true
                    translationX = deltaX
                    alpha = (1f - (Math.abs(deltaX) / dp(180f))).coerceIn(0.25f, 1f)
                } else if (deltaY < -dp(6f)) {
                    isDragging = true
                    translationY = deltaY
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                onTouchHoldChanged?.invoke(false)
                animate().scaleX(1.0f).scaleY(1.0f).setDuration(120).start()
                val deltaX = event.rawX - touchStartX
                val deltaY = event.rawY - touchStartY
                val totalDist = Math.hypot(deltaX.toDouble(), deltaY.toDouble()).toFloat()
                val elapsed = System.currentTimeMillis() - touchDownTime

                if (isDragging && (deltaY < -dp(20f) || Math.abs(deltaX) > dp(64f))) {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    val swipeDir = if (Math.abs(deltaX) > dp(64f)) deltaX else 0f
                    onSwipeDismissRequested?.invoke(swipeDir) ?: onDismissRequested?.invoke()
                } else if (elapsed < 800 && totalDist < (touchSlop * 2.5f).coerceAtLeast(dp(28f))) {
                    performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    executeTapAction()
                    onDismissRequested?.invoke()
                } else {
                    animate().translationX(0f).translationY(0f).alpha(1f).setDuration(180).start()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                onTouchHoldChanged?.invoke(false)
                animate().scaleX(1.0f).scaleY(1.0f).translationX(0f).translationY(0f).alpha(1f).setDuration(120).start()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun buildBalOptions(): Bundle? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ActivityOptions.makeBasic().apply {
                setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            }.toBundle()
        } else {
            ActivityOptions.makeBasic().toBundle()
        }
    } catch (t: Throwable) {
        null
    }

    private fun sendPendingIntent(pi: PendingIntent?): Boolean {
        if (pi == null) return false
        val optionsBundle = buildBalOptions()
        return try {
            val fillInIntent = Intent().apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            pi.send(context, 0, fillInIntent, null, null, null, optionsBundle)
            true
        } catch (t: Throwable) {
            try {
                val fillInIntent = Intent().apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                pi.send(context, 0, fillInIntent)
                true
            } catch (t2: Throwable) {
                Log.w("LiquidGlassBanner", "PendingIntent failed: ${t2.message}")
                false
            }
        }
    }

    private fun executeTapAction() {
        val launched = sendPendingIntent(contentIntent)
        val pkg = targetPackage
        if (!launched && !pkg.isNullOrBlank()) {
            try {
                val pm = context.packageManager
                val launchIntent = pm.getLaunchIntentForPackage(pkg)?.apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP,
                    )
                }
                if (launchIntent != null) {
                    val optionsBundle = buildBalOptions()
                    if (optionsBundle != null) {
                        context.startActivity(launchIntent, optionsBundle)
                    } else {
                        context.startActivity(launchIntent)
                    }
                }
            } catch (t: Throwable) {
                Log.e("LiquidGlassBanner", "Failed to launch package $pkg fallback", t)
            }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateShaders(w, h)
    }

    private fun updateShaders(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val inset = strokePaint.strokeWidth / 2f
        boundsRect.set(inset, inset, w.toFloat() - inset, h.toFloat() - inset)

        val prefs = context.getSharedPreferences(com.originisle.android.ui.PREFS_NAME, Context.MODE_PRIVATE)
        val transparency = prefs.getInt("liquid_glass_transparency", 65).coerceIn(10, 100) / 100f
        val theme = prefs.getString("liquid_glass_theme", "crystal") ?: "crystal"

        fun blend(cOpaque: Int, cGlass: Int, t: Float): Int {
            val a = (Color.alpha(cOpaque) * (1f - t) + Color.alpha(cGlass) * t).toInt().coerceIn(0, 255)
            val r = (Color.red(cOpaque) * (1f - t) + Color.red(cGlass) * t).toInt().coerceIn(0, 255)
            val g = (Color.green(cOpaque) * (1f - t) + Color.green(cGlass) * t).toInt().coerceIn(0, 255)
            val b = (Color.blue(cOpaque) * (1f - t) + Color.blue(cGlass) * t).toInt().coerceIn(0, 255)
            return Color.argb(a, r, g, b)
        }

        fun withAlpha(color: Int, alpha: Int): Int =
            Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

        when (theme) {
            "obsidian" -> {
                val alphaScale = (1f - transparency * 0.45f).coerceIn(0.55f, 0.98f)
                val aTop = (242 * alphaScale).toInt()
                val aMid = (248 * alphaScale).toInt()
                val aBot = (252 * alphaScale).toInt()
                bgPaint.shader = LinearGradient(
                    0f, 0f, 0f, h.toFloat(),
                    intArrayOf(
                        Color.argb(aTop, 16, 16, 20),
                        Color.argb(aMid, 8, 8, 11),
                        Color.argb(aBot, 2, 2, 4),
                    ),
                    floatArrayOf(0.0f, 0.5f, 1.0f),
                    Shader.TileMode.CLAMP,
                )
                glassSheenPaint.shader = LinearGradient(
                    0f, 0f, 0f, h.toFloat() * 0.5f,
                    intArrayOf(Color.parseColor("#24FFFFFF"), Color.parseColor("#00FFFFFF")),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
                strokePaint.shader = LinearGradient(
                    0f, 0f, 0f, h.toFloat(),
                    intArrayOf(Color.parseColor("#66FFFFFF"), Color.parseColor("#22FFFFFF"), Color.parseColor("#12FFFFFF")),
                    floatArrayOf(0.0f, 0.4f, 1.0f),
                    Shader.TileMode.CLAMP,
                )
            }
            "dynamic_tint" -> {
                val brand = AppBrandColors.colorIntFor(targetPackage)
                val darkTop = blend(Color.parseColor("#EB161820"), withAlpha(brand, 145), 0.32f)
                val darkMid = blend(Color.parseColor("#F0101218"), withAlpha(brand, 95), 0.22f)
                val darkBot = Color.parseColor("#F50A0B10")
                bgPaint.shader = LinearGradient(
                    0f, 0f, 0f, h.toFloat(),
                    intArrayOf(
                        blend(darkTop, withAlpha(brand, 90), transparency * 0.65f),
                        blend(darkMid, withAlpha(brand, 55), transparency * 0.65f),
                        blend(darkBot, Color.parseColor("#260A0B10"), transparency * 0.55f),
                    ),
                    floatArrayOf(0.0f, 0.5f, 1.0f),
                    Shader.TileMode.CLAMP,
                )
                glassSheenPaint.shader = LinearGradient(
                    0f, 0f, 0f, h.toFloat() * 0.55f,
                    intArrayOf(withAlpha(brand, 85), Color.parseColor("#18FFFFFF"), Color.parseColor("#00FFFFFF")),
                    floatArrayOf(0.0f, 0.45f, 1.0f),
                    Shader.TileMode.CLAMP,
                )
                strokePaint.shader = LinearGradient(
                    0f, 0f, 0f, h.toFloat(),
                    intArrayOf(withAlpha(brand, 235), Color.parseColor("#88FFFFFF"), withAlpha(brand, 95)),
                    floatArrayOf(0.0f, 0.45f, 1.0f),
                    Shader.TileMode.CLAMP,
                )
            }
            else -> { // "crystal"
                val topColor = blend(Color.parseColor("#EE1A1A1E"), Color.parseColor("#50FFFFFF"), transparency)
                val midColor = blend(Color.parseColor("#F4121215"), Color.parseColor("#28FFFFFF"), transparency)
                val botColor = blend(Color.parseColor("#FA08080A"), Color.parseColor("#15FFFFFF"), transparency)
                bgPaint.shader = LinearGradient(
                    0f, 0f, 0f, h.toFloat(),
                    intArrayOf(topColor, midColor, botColor),
                    floatArrayOf(0.0f, 0.5f, 1.0f),
                    Shader.TileMode.CLAMP,
                )
                val sheenTop = blend(Color.parseColor("#30FFFFFF"), Color.parseColor("#50FFFFFF"), transparency)
                val sheenMid = blend(Color.parseColor("#0EFFFFFF"), Color.parseColor("#18FFFFFF"), transparency)
                glassSheenPaint.shader = LinearGradient(
                    0f, 0f, 0f, h.toFloat() * 0.55f,
                    intArrayOf(sheenTop, sheenMid, Color.parseColor("#00FFFFFF")),
                    floatArrayOf(0.0f, 0.45f, 1.0f),
                    Shader.TileMode.CLAMP,
                )
                strokePaint.shader = LinearGradient(
                    0f, 0f, 0f, h.toFloat(),
                    intArrayOf(
                        Color.parseColor("#E6FFFFFF"),
                        Color.parseColor("#59FFFFFF"),
                        Color.parseColor("#26FFFFFF"),
                    ),
                    floatArrayOf(0.0f, 0.35f, 1.0f),
                    Shader.TileMode.CLAMP,
                )
            }
        }
    }

    /** Starts Liquid Glass Motion 3.0 specular sweep, avatar pop, and bottom countdown hairline. */
    fun playEntranceMotion(durationMs: Long) {
        val prefs = context.getSharedPreferences(com.originisle.android.ui.PREFS_NAME, Context.MODE_PRIVATE)
        motionEnabled = prefs.getBoolean("liquid_glass_motion", true)
        shimmerAnimator?.cancel()
        countdownAnimator?.cancel()
        if (!motionEnabled) {
            shimmerProgress = -1f
            countdownFraction = 0f
            invalidate()
            return
        }

        avatarView.scaleX = 0.72f
        avatarView.scaleY = 0.72f
        avatarView.animate()
            .scaleX(1f).scaleY(1f)
            .setInterpolator(OvershootInterpolator(1.3f))
            .setDuration(340)
            .start()

        shimmerAnimator = ValueAnimator.ofFloat(-0.35f, 1.35f).apply {
            duration = 920L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                shimmerProgress = it.animatedValue as Float
                invalidate()
            }
            start()
        }

        countdownFraction = 1f
        countdownAnimator = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = durationMs.coerceAtLeast(1500L)
            interpolator = LinearInterpolator()
            addUpdateListener {
                countdownFraction = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    fun pauseCountdown() {
        countdownAnimator?.pause()
    }

    fun resumeCountdown(remainingMs: Long) {
        if (!motionEnabled) return
        val anim = countdownAnimator
        if (anim != null && anim.isPaused) {
            anim.resume()
        } else {
            countdownAnimator?.cancel()
            countdownAnimator = ValueAnimator.ofFloat(countdownFraction.coerceIn(0.05f, 1f), 0f).apply {
                duration = remainingMs.coerceAtLeast(1000L)
                interpolator = LinearInterpolator()
                addUpdateListener {
                    countdownFraction = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }
    }

    override fun onDetachedFromWindow() {
        shimmerAnimator?.cancel()
        shimmerAnimator = null
        countdownAnimator?.cancel()
        countdownAnimator = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRoundRect(boundsRect, cornerRadius, cornerRadius, bgPaint)
        canvas.drawRoundRect(boundsRect, cornerRadius, cornerRadius, glassSheenPaint)

        if (motionEnabled && width > 0 && height > 0) {
            clipPath.reset()
            clipPath.addRoundRect(boundsRect, cornerRadius, cornerRadius, Path.Direction.CW)
            val save = canvas.save()
            canvas.clipPath(clipPath)

            // 1. Specular light sweep across the glass surface
            if (shimmerProgress in -0.34f..1.34f) {
                val cx = width * shimmerProgress
                val band = width * 0.28f
                shimmerPaint.shader = LinearGradient(
                    cx - band, 0f, cx + band, height.toFloat(),
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.parseColor("#3800D2FF"),
                        Color.parseColor("#55FFFFFF"),
                        Color.TRANSPARENT,
                    ),
                    floatArrayOf(0f, 0.42f, 0.54f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(boundsRect, shimmerPaint)
            }

            // 2. Bottom 2dp countdown hairline bar
            if (countdownFraction > 0.01f) {
                val barH = dp(2.2f)
                val padX = dp(22f)
                val fullW = (width - padX * 2f).coerceAtLeast(0f)
                val curW = fullW * countdownFraction.coerceIn(0f, 1f)
                val brand = AppBrandColors.colorIntFor(targetPackage)
                countdownPaint.color = Color.argb(190, Color.red(brand), Color.green(brand), Color.blue(brand))
                canvas.drawRoundRect(
                    padX,
                    height - barH - dp(2.5f),
                    padX + curW,
                    height - dp(2.5f),
                    barH,
                    barH,
                    countdownPaint,
                )
            }
            canvas.restoreToCount(save)
        }

        canvas.drawRoundRect(boundsRect, cornerRadius, cornerRadius, strokePaint)
        super.onDraw(canvas)
    }
}
