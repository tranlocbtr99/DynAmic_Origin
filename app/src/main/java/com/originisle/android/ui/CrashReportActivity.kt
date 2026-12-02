package com.originisle.android.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Zero-dependency fallback crash viewer running in an isolated `:crash` process.
 * Displays the exact stack trace on-screen with a 1-tap Copy button so remote testers
 * can report startup crashes without needing ADB or Scoped Storage access.
 */
class CrashReportActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val report = intent?.getStringExtra(EXTRA_REPORT) ?: "Không có dữ liệu stack trace."

        val dp = resources.displayMetrics.density
        val pad = (16 * dp).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0E0E14"))
            setPadding(pad, (40 * dp).toInt(), pad, pad)
        }

        val title = TextView(this).apply {
            text = "LTMori gặp lỗi khi khởi chạy"
            setTextColor(Color.parseColor("#FF6B6B"))
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, (8 * dp).toInt())
        }

        val subtitle = TextView(this).apply {
            text = "Hãy bấm \"Sao chép lỗi\" hoặc chụp màn hình này gửi cho nhà phát triển:"
            setTextColor(Color.parseColor("#CCCCCC"))
            textSize = 13f
            setPadding(0, 0, 0, (12 * dp).toInt())
        }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, (12 * dp).toInt())
        }

        val copyBtn = Button(this).apply {
            text = "Sao chép lỗi"
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("LTMori Crash", report))
                Toast.makeText(this@CrashReportActivity, "Đã sao chép log lỗi!", Toast.LENGTH_SHORT).show()
            }
        }

        val closeBtn = Button(this).apply {
            text = "Đóng"
            setOnClickListener { finishAffinity() }
        }

        btnRow.addView(copyBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        btnRow.addView(closeBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val logView = TextView(this).apply {
            text = report
            setTextColor(Color.parseColor("#E8E8F0"))
            textSize = 11.5f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setBackgroundColor(Color.parseColor("#181824"))
            setPadding((12 * dp).toInt(), (12 * dp).toInt(), (12 * dp).toInt(), (12 * dp).toInt())
        }

        val scroll = ScrollView(this).apply {
            addView(logView)
        }

        root.addView(title)
        root.addView(subtitle)
        root.addView(btnRow)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        setContentView(root)
    }

    companion object {
        const val EXTRA_REPORT = "crash_report"
    }
}
