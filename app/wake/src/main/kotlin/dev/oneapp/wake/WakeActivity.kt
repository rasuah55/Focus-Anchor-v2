package dev.oneapp.wake

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.time.LocalDateTime

/** The one screen: plain views built in code, in the colours of the app's Look. */
class WakeActivity : Activity() {
    private val dark by lazy {
        resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    }
    private val paper get() = color(if (dark) "#141311" else "#FAF8F4")
    private val ink get() = color(if (dark) "#E6E2DA" else "#1F1D1A")
    private val accent get() = color(if (dark) "#8AB8F0" else "#1F5FAD")
    private val onAccent get() = color(if (dark) "#141311" else "#FFFFFF")

    private lateinit var content: LinearLayout
    private lateinit var batteryButton: Button
    private lateinit var summaryView: TextView
    private lateinit var linesView: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
        }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(paper)
            addView(content)
            setOnApplyWindowInsetsListener { _, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                content.setPadding(dp(20) + bars.left, dp(20) + bars.top, dp(20) + bars.right, dp(20) + bars.bottom)
                insets
            }
        }
        setContentView(scroll)
        if (!dark) {
            val darkIcons = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(darkIcons, darkIcons)
        }

        content.addView(text("Wake test", 24, bold = true), spaced(12))
        content.addView(
            text(
                "Does your phone wake on time at night? Leave this installed for two weeks. " +
                    "It wakes at 04:50, stays up for three minutes and writes down what happened. It sends nothing anywhere.",
                16,
            ),
            spaced(20),
        )
        batteryButton = button("Let it work in the background") {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")),
            )
        }
        content.addView(batteryButton, spaced(12))
        val trialView = text("", 16).apply { visibility = View.GONE }
        content.addView(button("Try it in 2 minutes") {
            trialView.text = WakeRules.trialText(WakeAlarms.trial(this))
            trialView.visibility = View.VISIBLE
        }, spaced(12))
        content.addView(trialView, spaced(12))
        content.addView(button("Copy the results") { copyResults() }, spaced(20))
        summaryView = text("", 16, bold = true)
        content.addView(summaryView, spaced(12))
        linesView = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(linesView)

        askForNotificationsOnce()
        WakeAlarms.scheduleNext(this)
    }

    override fun onResume() {
        super.onResume()
        val ignoring = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        batteryButton.visibility = if (ignoring) View.GONE else View.VISIBLE
        render()
    }

    private fun render() {
        val now = LocalDateTime.now()
        val log = WakeStore(this).read()
        summaryView.text = WakeRules.summaryText(WakeRules.summary(log, now))
        linesView.removeAllViews()
        WakeRules.rows(log, now).forEach { linesView.addView(text(it, 16), spaced(8)) }
    }

    private fun copyResults() {
        val report = WakeRules.report(WakeStore(this).read(), LocalDateTime.now())
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Wake test", report))
    }

    /** Asked once at the first start; the app works without it. */
    private fun askForNotificationsOnce() {
        val prefs = getSharedPreferences("wake", MODE_PRIVATE)
        if (prefs.getBoolean("asked", false)) return
        prefs.edit().putBoolean("asked", true).apply()
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
    }

    private fun text(value: String, sp: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp.toFloat())
        setTextColor(ink)
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        setTextColor(onAccent)
        minimumHeight = dp(48)
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            setColor(accent)
            cornerRadius = dp(8).toFloat()
        }
        setOnClickListener { onClick() }
    }

    private fun spaced(bottom: Int) = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
    ).apply { bottomMargin = dp(bottom) }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics,
    ).toInt()

    private fun color(hex: String): Int = Color.parseColor(hex)
}
