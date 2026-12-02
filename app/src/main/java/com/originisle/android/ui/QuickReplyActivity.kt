package com.originisle.android.ui

import android.app.Activity
import android.app.RemoteInput
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.originisle.android.banner.LiquidGlassBannerManager
import com.originisle.android.island.PlaygroundService
import com.originisle.android.service.IconCache

/**
 * Translucent Liquid Glass Direct-Reply overlay activity anchored near the Dynamic Island.
 * Lets users reply directly to Zalo, Messenger, Telegram, WhatsApp, SMS notifications via
 * Android's [RemoteInput] without leaving their active app or game — supporting both
 * free-form typing and 1-tap quick reply chips.
 */
class QuickReplyActivity : Activity() {

    companion object {
        const val EXTRA_CAST_ID = "qr_cast_id"
        const val EXTRA_SENDER = "qr_sender"
        const val EXTRA_PREVIEW = "qr_preview"
        const val EXTRA_APP_LABEL = "qr_app_label"
    }

    private fun dp(v: Float): Int = Math.round(v * resources.displayMetrics.density)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.32f)
            setGravity(Gravity.TOP or Gravity.CENTER_HORIZONTAL)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
        }

        bindAndRender(intent)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent != null) {
            setIntent(intent)
            bindAndRender(intent)
        }
    }

    private fun bindAndRender(targetIntent: Intent) {
        val castId = targetIntent.getIntExtra(EXTRA_CAST_ID, -1)
        val sender = targetIntent.getStringExtra(EXTRA_SENDER).orEmpty()
        val preview = targetIntent.getStringExtra(EXTRA_PREVIEW).orEmpty()
        val appLabel = targetIntent.getStringExtra(EXTRA_APP_LABEL).orEmpty()
        val replyAction = IconCache.activeReplyActions[castId]
        val remoteInputs = replyAction?.remoteInputs
        val replyPi = replyAction?.actionIntent

        val isVi = Lang.isVi(this)
        if (replyAction == null || replyPi == null || remoteInputs.isNullOrEmpty()) {
            Toast.makeText(
                this,
                if (isVi) "Thông báo này không còn hỗ trợ trả lời nhanh" else "Quick reply is no longer available",
                Toast.LENGTH_SHORT,
            ).show()
            finish()
            return
        }

        LiquidGlassBannerManager.dismiss()

        val root = FrameLayout(this).apply {
            setPadding(dp(16f), dp(46f), dp(16f), dp(16f))
            setOnClickListener { finish() }
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(14f), dp(16f), dp(14f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24f).toFloat()
                setColor(Color.parseColor("#F2091628"))
                setStroke(dp(1f), Color.parseColor("#6600D2FF"))
            }
            isClickable = true
        }

        val header = TextView(this).apply {
            text = if (appLabel.isNotBlank()) "$sender · $appLabel" else sender
            setTextColor(Color.WHITE)
            textSize = 14.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            maxLines = 1
        }
        card.addView(header)

        if (preview.isNotBlank()) {
            val sub = TextView(this).apply {
                text = preview
                setTextColor(Color.parseColor("#C7C7CC"))
                textSize = 12.5f
                maxLines = 2
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = dp(3f) }
            }
            card.addView(sub)
        }

        fun sendReplyText(rawText: String) {
            val text = rawText.trim()
            if (text.isEmpty()) return
            val fillIn = Intent()
            val results = Bundle()
            remoteInputs.forEach { ri ->
                results.putCharSequence(ri.resultKey, text)
            }
            RemoteInput.addResultsToIntent(remoteInputs, fillIn, results)
            RemoteInput.setResultsSource(fillIn, RemoteInput.SOURCE_FREE_FORM_INPUT)
            runCatching {
                replyPi.send(this, 0, fillIn)
                Toast.makeText(
                    this,
                    if (isVi) "Đã gửi trả lời tới $sender" else "Reply sent to $sender",
                    Toast.LENGTH_SHORT,
                ).show()
                IconCache.activeReplyActions.remove(castId)
                PlaygroundService.safeStart(
                    this,
                    Intent(this, PlaygroundService::class.java)
                        .setAction(PlaygroundService.ACTION_CANCEL)
                        .putExtra("id", castId)
                        .putExtra("oi_scene", "NAVIGATION"),
                )
            }.onFailure {
                Toast.makeText(
                    this,
                    if (isVi) "Không gửi được: ${it.message}" else "Failed to send: ${it.message}",
                    Toast.LENGTH_SHORT,
                ).show()
            }
            finish()
        }

        // 1-tap quick reply chips for gaming / hands-busy situations
        val quickChips = if (isVi) {
            listOf("Ok bạn", "Đợi chút nhé", "Đang bận", "👍")
        } else {
            listOf("OK", "One sec", "Busy now", "👍")
        }
        val chipsScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(10f) }
        }
        val chipsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        quickChips.forEachIndexed { idx, chipText ->
            val chip = TextView(this).apply {
                text = chipText
                setTextColor(Color.WHITE)
                textSize = 12f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setPadding(dp(12f), dp(6f), dp(12f), dp(6f))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(14f).toFloat()
                    setColor(Color.parseColor("#26FFFFFF"))
                    setStroke(dp(0.75f), Color.parseColor("#44FFFFFF"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply {
                    if (idx > 0) marginStart = dp(8f)
                }
                setOnClickListener { sendReplyText(chipText) }
            }
            chipsRow.addView(chip)
        }
        chipsScroll.addView(chipsRow)
        card.addView(chipsScroll)

        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(10f) }
        }

        val input = EditText(this).apply {
            hint = if (isVi) "Nhập câu trả lời..." else "Type a reply..."
            setHintTextColor(Color.parseColor("#8E8E96"))
            setTextColor(Color.WHITE)
            textSize = 14f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
            imeOptions = EditorInfo.IME_ACTION_SEND
            setPadding(dp(14f), dp(10f), dp(14f), dp(10f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18f).toFloat()
                setColor(Color.parseColor("#28FFFFFF"))
            }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendReplyText(input.text?.toString().orEmpty())
                true
            } else false
        }

        val sendBtn = TextView(this).apply {
            text = if (isVi) "Gửi" else "Send"
            setTextColor(Color.WHITE)
            textSize = 13.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(dp(16f), dp(10f), dp(16f), dp(10f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18f).toFloat()
                setColor(Color.parseColor("#FF3A63F0"))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { marginStart = dp(8f) }
            setOnClickListener { sendReplyText(input.text?.toString().orEmpty()) }
        }

        inputRow.addView(input)
        inputRow.addView(sendBtn)
        card.addView(inputRow)
        root.addView(card)
        setContentView(root)

        card.translationY = -dp(20f).toFloat()
        card.scaleX = 0.94f
        card.scaleY = 0.94f
        card.alpha = 0f
        card.animate()
            .translationY(0f).scaleX(1f).scaleY(1f).alpha(1f)
            .setDuration(240)
            .start()

        input.requestFocus()
        input.post {
            runCatching {
                val imm = getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                imm?.showSoftInput(input, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
            }
        }
    }
}
