package com.shortshunter.app.effects

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.annotation.StringRes
import com.shortshunter.app.R
import com.shortshunter.app.alert.OverlayModel
import com.shortshunter.app.alert.OverlayPort
import com.shortshunter.app.ui.theme.BrandPalette

/**
 * [OverlayPort] adapter (D5, overlay v2 per 04 §6): one programmatic rounded card near the top of the screen in a
 * TYPE_ACCESSIBILITY_OVERLAY window.
 *
 * P4: the card view is the window's root and the window is exactly the card (explicit width, `WRAP_CONTENT`
 * height, not touch-modal), so touches anywhere outside the card — side margins and status bar included — reach the
 * app below. The 8 dp shadow is drawn in the window's surface insets, which never receive input.
 *
 * Main thread only. [show] updates in place (no remove/add); [hide] is idempotent; both clear every pending
 * callback and the emergency-tap handler — except that a Siren → Siren update (one per step) keeps the running
 * 500 ms flash, so the card keeps flashing while the user walks. While attached, a configuration or window-inset
 * change (rotation, navigation mode) re-places the card with `updateViewLayout`, also without remove/add.
 */
class OverlayPresenter(private val service: AccessibilityService) : OverlayPort {

    private val windowManager = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())

    private var card: LinearLayout? = null
    private lateinit var cardBackground: GradientDrawable
    private lateinit var title: TextView
    private lateinit var body: TextView
    private lateinit var progress: ProgressBar
    private lateinit var emergency: Button
    private var attached = false
    private var placement: CardPlacement? = null
    /** Model currently rendered on the attached card; null when hidden. */
    private var shown: OverlayModel? = null

    private var countdownLeft = 0
    private var flashOn = false
    private var onEmergency: () -> Unit = {}
    private val sirenProgress = SirenProgress()

    private val countdownTick = object : Runnable {
        override fun run() {
            if (countdownLeft <= 0) return
            countdownLeft--
            body.text = quantity(R.plurals.overlay_warning_body, countdownLeft)
            if (countdownLeft > 0) handler.postDelayed(this, TICK_MS)
        }
    }

    private val flashTick = object : Runnable {
        override fun run() {
            flashOn = !flashOn
            cardBackground.setColor(if (flashOn) BrandPalette.ALERT_SIREN else BrandPalette.ALERT_SIREN_FLASH)
            handler.postDelayed(this, FLASH_MS)
        }
    }

    /** Self-hide for the hint and free-time cards; cancelled by any later show()/hide(). */
    private val autoHide = Runnable { hide() }

    /** Re-places the attached card after a geometry change; cancelled by show() (which re-places itself) and hide(). */
    private val replacePlacement = Runnable {
        val view = card
        if (attached && view != null) place(view, currentPlacement())
    }

    /** Attaches the card if needed and renders [model] in place (no remove/add). */
    override fun show(model: OverlayModel, onEmergencyTap: () -> Unit) {
        val keepFlash = keepsSirenFlash(shown, model)
        if (keepFlash) {
            handler.removeCallbacks(countdownTick)
            handler.removeCallbacks(autoHide)
            handler.removeCallbacks(replacePlacement)
        } else {
            handler.removeCallbacksAndMessages(null)
        }
        onEmergency = {}
        val view = card ?: buildCard().also { card = it }
        val target = currentPlacement()
        if (!attached) {
            try {
                windowManager.addView(view, layoutParams(target))
                attached = true
                placement = target
            } catch (e: Exception) {
                Log.e(TAG, "overlay addView failed", e)
                return
            }
        } else {
            place(view, target)
        }
        shown = model
        if (model !is OverlayModel.Siren) sirenProgress.reset()
        when (model) {
            is OverlayModel.Warning -> {
                render(BrandPalette.ALERT_WARNING, R.string.overlay_warning_title)
                countdownLeft = model.seconds.coerceAtLeast(0)
                body.text = quantity(R.plurals.overlay_warning_body, countdownLeft)
                if (countdownLeft > 0) handler.postDelayed(countdownTick, TICK_MS)
            }
            is OverlayModel.Siren -> {
                if (!keepFlash) {
                    render(BrandPalette.ALERT_SIREN, R.string.overlay_siren_title)
                    flashOn = true
                    handler.postDelayed(flashTick, FLASH_MS)
                }
                val remaining = model.stepsRemaining.coerceAtLeast(0)
                body.text = quantity(R.plurals.overlay_siren_steps, remaining)
                val walked = sirenProgress.update(remaining)
                progress.max = sirenProgress.total.coerceAtLeast(1)
                progress.progress = walked
                progress.visibility = View.VISIBLE
                emergency.visibility = View.VISIBLE
                if (model.emergencyLeft > 0) {
                    onEmergency = onEmergencyTap
                    emergency.isEnabled = true
                    emergency.alpha = 1f
                    emergency.text = quantity(R.plurals.overlay_emergency, model.emergencyLeft)
                } else {
                    emergency.isEnabled = false
                    emergency.alpha = DISABLED_ALPHA
                    emergency.text = service.getString(R.string.overlay_emergency_none)
                }
            }
            OverlayModel.Sleep -> {
                render(BrandPalette.ALERT_SLEEP, R.string.overlay_sleep_title)
                body.text = service.getString(R.string.overlay_sleep_body)
            }
            OverlayModel.StepsUnavailableHint -> {
                render(BrandPalette.ALERT_HINT, R.string.overlay_steps_unavailable_title)
                body.text = service.getString(stepsHintBody(hasStepDetector()))
                handler.postDelayed(autoHide, AUTO_HIDE_MS)
            }
            is OverlayModel.AllowanceInfo -> {
                render(BrandPalette.ALERT_INFO, R.string.overlay_allowance_title)
                body.text = quantity(R.plurals.overlay_allowance_body, model.minutesLeft.coerceAtLeast(0))
                handler.postDelayed(autoHide, AUTO_HIDE_MS)
            }
        }
    }

    /** Stops countdown/flash/auto-hide callbacks and removes the card if attached. */
    override fun hide() {
        handler.removeCallbacksAndMessages(null)
        onEmergency = {}
        sirenProgress.reset()
        shown = null
        val view = card
        if (attached && view != null) {
            try {
                windowManager.removeViewImmediate(view)
            } catch (e: Exception) {
                Log.w(TAG, "overlay removeView failed", e)
            }
        }
        attached = false
        placement = null
    }

    /** Moves/resizes the attached card window in place (no remove/add) when [target] differs from the applied one. */
    private fun place(view: View, target: CardPlacement) {
        if (!needsReplacement(placement, target)) return
        try {
            windowManager.updateViewLayout(view, layoutParams(target))
            placement = target
        } catch (e: Exception) {
            Log.w(TAG, "overlay updateViewLayout failed", e)
        }
    }

    /** Rotation / inset change reported by the card view; re-placed after the current dispatch. */
    private fun onGeometryChanged() {
        handler.post(replacePlacement)
    }

    /** L-B1: whether this phone has a step detector at all (the hint body then names the missing permission). */
    private fun hasStepDetector(): Boolean =
        (service.getSystemService(Context.SENSOR_SERVICE) as? SensorManager)
            ?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR) != null

    /** Common part of every model: card color + title; siren-only views hidden (the Siren branch re-shows them). */
    private fun render(color: Int, titleRes: Int) {
        cardBackground.setColor(color)
        title.setText(titleRes)
        progress.visibility = View.GONE
        emergency.visibility = View.GONE
    }

    private fun quantity(pluralsRes: Int, count: Int): String =
        service.resources.getQuantityString(pluralsRes, count, count)

    private fun buildCard(): LinearLayout {
        cardBackground = GradientDrawable().apply {
            cornerRadius = dpF(CARD_RADIUS_DP)
            setColor(BrandPalette.ALERT_WARNING)
        }
        title = TextView(service).apply {
            setTextColor(BrandPalette.ON_ALERT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, TITLE_SP)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        body = TextView(service).apply {
            setTextColor(BrandPalette.ON_ALERT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, BODY_SP)
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
        }
        progress = ProgressBar(service, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = false
            progressTintList = ColorStateList.valueOf(BrandPalette.ON_ALERT)
            // The track layer keeps the theme's disabled alpha, so it renders as translucent white.
            progressBackgroundTintList = ColorStateList.valueOf(BrandPalette.ON_ALERT)
            visibility = View.GONE
        }
        emergency = Button(service).apply {
            background = emergencyBackground()
            stateListAnimator = null
            isAllCaps = false
            setTextColor(BrandPalette.ON_ALERT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, BUTTON_SP)
            minHeight = dp(MIN_TOUCH_DP)
            minimumHeight = dp(MIN_TOUCH_DP)
            setPadding(dp(20), 0, dp(20), 0)
            setOnClickListener { onEmergency() }
            visibility = View.GONE
        }
        return object : LinearLayout(service) {
            override fun onConfigurationChanged(newConfig: Configuration?) {
                super.onConfigurationChanged(newConfig)
                onGeometryChanged()
            }
        }.apply {
            setOnApplyWindowInsetsListener { _, insets ->
                onGeometryChanged()
                insets
            }
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val pad = dp(CARD_PADDING_DP)
            setPadding(pad, pad, pad, pad)
            background = cardBackground
            // Set before addView: the window derives its shadow surface insets from the root view's Z.
            elevation = dpF(CARD_ELEVATION_DP)
            addView(title, matchWidth())
            addView(body, matchWidth())
            addView(progress, matchWidth().apply { topMargin = dp(12) })
            addView(
                emergency,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = dp(12) },
            )
        }
    }

    /** Outlined white pill (2 dp stroke, 20 dp radius) with a white ripple clipped to the pill. */
    private fun emergencyBackground(): RippleDrawable {
        val outline = GradientDrawable().apply {
            cornerRadius = dpF(BUTTON_RADIUS_DP)
            setStroke(dp(BUTTON_STROKE_DP), BrandPalette.ON_ALERT)
        }
        val mask = GradientDrawable().apply {
            cornerRadius = dpF(BUTTON_RADIUS_DP)
            setColor(BrandPalette.ON_ALERT) // only the mask's alpha matters
        }
        val ripple = ColorStateList.valueOf(BrandPalette.ON_ALERT).withAlpha(RIPPLE_ALPHA)
        return RippleDrawable(ripple, outline, mask)
    }

    private fun matchWidth() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT,
    )

    private fun layoutParams(p: CardPlacement) = WindowManager.LayoutParams(
        p.width,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        x = p.x
        y = p.y
        // x/y already account for the system bars (currentPlacement), so the frame must not be inset again.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) fitInsetsTypes = 0
    }

    /** 12 dp side margins inside the usable width, top = status-bar inset + 8 dp (04 §6). */
    private fun currentPlacement(): CardPlacement {
        var screenWidth = service.resources.displayMetrics.widthPixels
        var left = 0
        var right = 0
        var top = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val metrics = windowManager.currentWindowMetrics
                if (metrics.bounds.width() > 0) {
                    val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                        WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
                    )
                    screenWidth = metrics.bounds.width()
                    left = insets.left
                    right = insets.right
                    top = insets.top
                }
            } catch (e: RuntimeException) {
                Log.w(TAG, "window metrics unavailable", e)
            }
        }
        if (top <= 0) top = statusBarHeightFallback()
        return cardPlacement(screenWidth, left, right, top, dp(SIDE_MARGIN_DP), dp(TOP_GAP_DP))
    }

    /** Pre-API-30 (or failed metrics) fallback: the framework `status_bar_height` dimen, else 24 dp. */
    @SuppressLint("DiscouragedApi", "InternalInsetResource")
    private fun statusBarHeightFallback(): Int {
        val id = service.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) service.resources.getDimensionPixelSize(id) else dp(24)
    }

    private fun dpF(v: Int): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), service.resources.displayMetrics)

    private fun dp(v: Int): Int = dpF(v).toInt()

    private companion object {
        const val TAG = "OverlayPresenter"
        const val TICK_MS = 1_000L
        const val FLASH_MS = 500L
        const val AUTO_HIDE_MS = 3_000L
        const val CARD_RADIUS_DP = 24
        const val CARD_PADDING_DP = 20
        const val CARD_ELEVATION_DP = 8
        const val SIDE_MARGIN_DP = 12
        const val TOP_GAP_DP = 8
        const val BUTTON_RADIUS_DP = 20
        const val BUTTON_STROKE_DP = 2
        const val MIN_TOUCH_DP = 48
        const val TITLE_SP = 20f
        const val BODY_SP = 16f
        const val BUTTON_SP = 15f
        const val DISABLED_ALPHA = 0.5f
        const val RIPPLE_ALPHA = 0x40
    }
}

/**
 * A5: true when [next] only updates a Siren already on the card ([previous]); the running flash is then kept (no
 * color reset, no re-post), otherwise every pending callback is cleared and the model is rendered from scratch.
 */
internal fun keepsSirenFlash(previous: OverlayModel?, next: OverlayModel): Boolean =
    previous is OverlayModel.Siren && next is OverlayModel.Siren

/**
 * B1 / L-B1: body of the StepsUnavailableHint card by cause — no step detector on this phone, else the missing
 * Physical activity permission (StepSensor.isAvailable() checks exactly these two).
 */
@StringRes
internal fun stepsHintBody(hasStepDetector: Boolean): Int =
    if (hasStepDetector) R.string.overlay_steps_unavailable_body else R.string.overlay_steps_no_sensor_body

/**
 * True when an attached card ([applied] non-null) must move to [target]; false when not attached (show() attaches
 * with [target] directly) or nothing changed (no needless window relayout).
 */
internal fun needsReplacement(applied: CardPlacement?, target: CardPlacement): Boolean =
    applied != null && applied != target

/** Overlay window geometry in px: [width] of the card window, [x] offset from horizontal center, [y] from the top. */
internal data class CardPlacement(val width: Int, val x: Int, val y: Int)

/**
 * Pure placement math: the card spans the usable width (screen minus left/right system insets) minus [sideMargin]
 * on each side, is centered within that usable width, and starts [topGap] below [insetTop].
 * A degenerate width falls back to the usable width (never < 1 px).
 */
internal fun cardPlacement(
    screenWidth: Int,
    insetLeft: Int,
    insetRight: Int,
    insetTop: Int,
    sideMargin: Int,
    topGap: Int,
): CardPlacement {
    val usable = (screenWidth - insetLeft - insetRight).coerceAtLeast(1)
    val width = (usable - 2 * sideMargin).takeIf { it > 0 } ?: usable
    return CardPlacement(width = width, x = (insetLeft - insetRight) / 2, y = insetTop.coerceAtLeast(0) + topGap)
}

/**
 * Siren progress bar state (04 §6): [total] is the first `stepsRemaining` seen after entering the siren and stays
 * fixed across Siren → Siren updates. A remaining count above the previous one can only come from a new siren, so it
 * starts a new total. [reset] when the overlay leaves the siren (other model or hide).
 */
internal class SirenProgress {
    /** Steps to walk for the current siren; 0 when no siren is shown. */
    var total: Int = 0
        private set
    private var last = -1

    /** Records [remaining] (clamped ≥ 0) and returns the steps walked so far (`total - remaining`). */
    fun update(remaining: Int): Int {
        val r = remaining.coerceAtLeast(0)
        if (last < 0 || r > last) total = r
        last = r
        return total - r
    }

    /** Forgets the current siren; the next [update] starts a new total. */
    fun reset() {
        total = 0
        last = -1
    }
}
