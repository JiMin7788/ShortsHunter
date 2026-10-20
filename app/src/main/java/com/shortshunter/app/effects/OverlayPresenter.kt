package com.shortshunter.app.effects

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.shortshunter.app.R
import com.shortshunter.app.alert.OverlayModel
import com.shortshunter.app.alert.OverlayPort

/**
 * [OverlayPort] adapter (D5): one programmatic card at the top of the screen in a
 * TYPE_ACCESSIBILITY_OVERLAY window. The window is wrap-content high and not touch-modal,
 * so only the card itself consumes touches (P4). Main thread only; [hide] is idempotent.
 */
class OverlayPresenter(private val service: AccessibilityService) : OverlayPort {

    private val windowManager = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())

    private var root: LinearLayout? = null
    private lateinit var title: TextView
    private lateinit var body: TextView
    private lateinit var emergency: Button
    private var attached = false

    private var countdownLeft = 0
    private var flashOn = false
    private var onEmergency: () -> Unit = {}

    private val countdownTick = object : Runnable {
        override fun run() {
            if (countdownLeft <= 0) return
            countdownLeft--
            body.text = service.getString(R.string.overlay_warning_body, countdownLeft)
            if (countdownLeft > 0) handler.postDelayed(this, TICK_MS)
        }
    }

    private val flashTick = object : Runnable {
        override fun run() {
            flashOn = !flashOn
            root?.setBackgroundColor(if (flashOn) COLOR_RED else COLOR_DARK_RED)
            handler.postDelayed(this, FLASH_MS)
        }
    }

    /** Self-hide for [OverlayModel.StepsUnavailableHint]; cancelled by any later show()/hide(). */
    private val autoHide = Runnable { hide() }

    /** Attaches the card if needed and renders [model] in place (no remove/add). */
    override fun show(model: OverlayModel, onEmergencyTap: () -> Unit) {
        val card = root ?: buildCard().also { root = it }
        if (!attached) {
            try {
                windowManager.addView(card, layoutParams())
                attached = true
            } catch (e: Exception) {
                Log.e(TAG, "overlay addView failed", e)
                return
            }
        }
        handler.removeCallbacksAndMessages(null)
        onEmergency = {}
        when (model) {
            is OverlayModel.Warning -> {
                card.setBackgroundColor(COLOR_AMBER)
                title.text = service.getString(R.string.overlay_warning_title)
                countdownLeft = model.seconds.coerceAtLeast(0)
                body.text = service.getString(R.string.overlay_warning_body, countdownLeft)
                emergency.visibility = View.GONE
                if (countdownLeft > 0) handler.postDelayed(countdownTick, TICK_MS)
            }
            is OverlayModel.Siren -> {
                title.text = service.getString(R.string.overlay_siren_title)
                body.text = service.getString(R.string.overlay_siren_steps, model.stepsRemaining)
                emergency.visibility = View.VISIBLE
                if (model.emergencyLeft > 0) {
                    onEmergency = onEmergencyTap
                    emergency.isEnabled = true
                    emergency.text = service.getString(R.string.overlay_emergency, model.emergencyLeft)
                } else {
                    emergency.isEnabled = false
                    emergency.text = service.getString(R.string.overlay_emergency_none)
                }
                flashOn = true
                card.setBackgroundColor(COLOR_RED)
                handler.postDelayed(flashTick, FLASH_MS)
            }
            OverlayModel.StepsUnavailableHint -> {
                card.setBackgroundColor(COLOR_GRAY)
                title.text = service.getString(R.string.overlay_steps_unavailable_title)
                body.text = service.getString(R.string.overlay_steps_unavailable_body)
                emergency.visibility = View.GONE
                handler.postDelayed(autoHide, HINT_MS)
            }
            is OverlayModel.AllowanceInfo -> { // Lead seam (wave 4): M12 restyles.
                card.setBackgroundColor(COLOR_GRAY)
                title.text = service.getString(R.string.overlay_allowance_title)
                body.text = service.getString(R.string.overlay_allowance_body, model.minutesLeft)
                emergency.visibility = View.GONE
                handler.postDelayed(autoHide, HINT_MS)
            }
            OverlayModel.Sleep -> {
                card.setBackgroundColor(COLOR_DARK_BLUE)
                title.text = service.getString(R.string.overlay_sleep_title)
                body.text = service.getString(R.string.overlay_sleep_body)
                emergency.visibility = View.GONE
            }
        }
    }

    /** Stops countdown/flash callbacks and removes the card if attached. */
    override fun hide() {
        handler.removeCallbacksAndMessages(null)
        onEmergency = {}
        val card = root
        if (attached && card != null) {
            try {
                windowManager.removeViewImmediate(card)
            } catch (e: Exception) {
                Log.w(TAG, "overlay removeView failed", e)
            }
        }
        attached = false
    }

    private fun buildCard(): LinearLayout {
        val pad = dp(20)
        title = TextView(service).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            gravity = Gravity.CENTER
        }
        body = TextView(service).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
        }
        emergency = Button(service).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setOnClickListener { onEmergency() }
        }
        return LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(pad, pad + dp(16), pad, pad)
            addView(title)
            addView(body)
            addView(
                emergency,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = dp(12) },
            )
        }
    }

    private fun layoutParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), service.resources.displayMetrics).toInt()

    private companion object {
        const val TAG = "OverlayPresenter"
        const val TICK_MS = 1_000L
        const val FLASH_MS = 500L
        const val HINT_MS = 3_000L
        val COLOR_GRAY = Color.rgb(0x42, 0x42, 0x42)
        val COLOR_AMBER = Color.rgb(0xE6, 0x8A, 0x00)
        val COLOR_RED = Color.rgb(0xD3, 0x2F, 0x2F)
        val COLOR_DARK_RED = Color.rgb(0x6A, 0x0F, 0x0F)
        val COLOR_DARK_BLUE = Color.rgb(0x1A, 0x23, 0x7E)
    }
}
