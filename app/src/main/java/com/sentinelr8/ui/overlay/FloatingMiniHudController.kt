package com.sentinelr8.ui.overlay

import com.sentinelr8.Edition
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.sentinelr8.MainActivity
import com.sentinelr8.domain.model.OverlayMode
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.service.SentinelServiceController
import kotlin.math.abs

/**
 * Floating OLED mini-HUD drawn over other apps (navigation etc.) while Sentinel R8 scans in the
 * background. Plain Views, not Compose: a Service has no ViewTree lifecycle owners, and plain Views
 * keep RAM and battery cost minimal. All calls must come from the main thread; every WindowManager
 * call is guarded so a revoked permission or service teardown can never crash the process.
 */
class FloatingMiniHudController(context: Context) {

    private val ctx = context.applicationContext
    private val windowManager = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = ctx.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(ctx).scaledTouchSlop

    private var root: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var lastModel: OverlayDisplayModel? = null

    private lateinit var arrowView: TextView
    private lateinit var sourceView: TextView
    private lateinit var badgeView: TextView
    private lateinit var titleView: TextView
    private lateinit var secondaryView: TextView
    private lateinit var muteView: TextView
    private val barViews = ArrayList<View>(8)

    val isAttached: Boolean get() = root != null

    private var permissionCheckedAtMs = 0L
    private var permissionGranted = false
    /** After a failed addView, attach is not retried before this time (HUD updates arrive several a second). */
    private var attachRetryAtMs = 0L

    /**
     * Whether the overlay permission is granted. The check is a binder call and [update] runs on
     * every HUD change (several a second during an alert), so the answer is reused for a few
     * seconds; [fresh] asks again, as does a failed attach.
     */
    fun hasPermission(fresh: Boolean = false): Boolean {
        val now = android.os.SystemClock.elapsedRealtime()
        if (fresh || permissionCheckedAtMs == 0L || now - permissionCheckedAtMs >= PERMISSION_RECHECK_MS) {
            permissionGranted = runCatching { Settings.canDrawOverlays(ctx) }.getOrDefault(false)
            permissionCheckedAtMs = now
        }
        return permissionGranted
    }

    /** Shows, refreshes or hides the overlay for the current state. Main thread only. */
    fun update(hud: SentinelHudState, appInForeground: Boolean) {
        if (Looper.myLooper() != Looper.getMainLooper()) return
        val mode = hud.settings.overlayMode
        // The permission check is a binder call: skip it whenever the overlay is off anyway.
        // Android Auto mode: the phone is out of sight while projecting, so no overlay on it.
        val projectingHidden = hud.settings.androidAutoModeEnabled && hud.androidAutoConnected
        val wanted = mode != OverlayMode.OFF && hud.isScanning && !appInForeground && !projectingHidden
        val visible = wanted && FloatingOverlayPolicy.shouldShowOverlay(
            mode = mode,
            hasPermission = hasPermission(),
            isScanning = hud.isScanning,
            appInForeground = appInForeground,
            topThreat = hud.topThreat,
            areaActivity = hud.areaActivity
        )
        if (!visible) {
            detach()
            return
        }
        if (root == null && !attach(hud.settings.overlayX, hud.settings.overlayY)) return
        render(FloatingOverlayPolicy.formatOverlayContent(hud))
    }

    /** Removes the overlay window; safe to call at any time, any number of times. */
    fun detach() {
        val view = root ?: return
        root = null
        params = null
        lastModel = null
        barViews.clear()
        try {
            windowManager.removeViewImmediate(view)
        } catch (t: Throwable) {
            Log.w(TAG, "Overlay remove failed", t)
        }
    }

    private fun attach(x: Int, y: Int): Boolean {
        if (android.os.SystemClock.elapsedRealtime() < attachRetryAtMs) return false
        if (!hasPermission(fresh = true)) return false
        val view = buildView()
        val (w, h) = dp(VIEW_W_DP) to dp(VIEW_H_DP)
        val (screenW, screenH) = screenSize()
        val (cx, cy) = FloatingOverlayPolicy.clampOverlayPosition(x, y, w, h, screenW, screenH)
        val lp = WindowManager.LayoutParams(
            w,
            h,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = cx
            this.y = cy
        }
        return try {
            windowManager.addView(view, lp)
            root = view
            params = lp
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Overlay attach failed", t)
            permissionCheckedAtMs = 0L
            // Without a pause every HUD tick rebuilt the view and retried (and logged) the failure.
            attachRetryAtMs = android.os.SystemClock.elapsedRealtime() + ATTACH_RETRY_MS
            barViews.clear()
            false
        }
    }

    private fun render(model: OverlayDisplayModel) {
        if (model == lastModel) return
        lastModel = model
        val accent = model.accentArgb
        (root?.background as? GradientDrawable)?.setStroke(dp(2), accent)
        arrowView.text = model.arrowGlyph
        arrowView.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (model.arrowGlyph.length > 1) 15f else 22f)
        arrowView.setTextColor(accent)
        arrowView.setShadowLayer(dp(10).toFloat(), 0f, 0f, accent)
        sourceView.text = model.sourceTag
        badgeView.text = model.badge
        badgeView.setTextColor(accent)
        (badgeView.background as? GradientDrawable)?.apply {
            setColor(withAlpha(accent, 0x33))
            setStroke(dp(1), withAlpha(accent, 0x99))
        }
        titleView.text = model.title
        secondaryView.text = model.secondary
        barViews.forEachIndexed { i, bar ->
            (bar.background as? GradientDrawable)?.setColor(if (i < model.signalBars) accent else BAR_OFF)
        }
        muteView.text = if (model.isMuted) "MUTED" else "MUTE"
        muteView.setTextColor(if (model.isMuted) Color.BLACK else TEXT_SECONDARY)
        (muteView.background as? GradientDrawable)?.apply {
            setColor(if (model.isMuted) TEXT_SECONDARY else SURFACE)
            setStroke(dp(1), BORDER)
        }
    }

    @SuppressLint("ClickableViewAccessibility", "SetTextI18n")
    private fun buildView(): LinearLayout {
        barViews.clear()
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(6), dp(6), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.BLACK)
                cornerRadius = dp(14).toFloat()
                setStroke(dp(2), FloatingOverlayPolicy.ARGB_ARMED_GREEN)
            }
        }

        // Left: glowing direction arrow + source tag.
        val left = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        arrowView = text(22f, Typeface.DEFAULT_BOLD).apply {
            gravity = Gravity.CENTER
            ellipsize = null
        }
        sourceView = text(8f, Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)).apply {
            setTextColor(TEXT_MUTED)
            gravity = Gravity.CENTER
            letterSpacing = 0.1f
        }
        left.addView(arrowView)
        left.addView(sourceView)
        container.addView(left, LinearLayout.LayoutParams(dp(38), LinearLayout.LayoutParams.MATCH_PARENT))

        // Center: badge, title, readout, 8-segment bar.
        val center = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), 0, dp(6), 0)
        }
        badgeView = text(7f, Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)).apply {
            setPadding(dp(4), 0, dp(4), 0)
            background = GradientDrawable().apply { cornerRadius = dp(4).toFloat() }
        }
        titleView = text(12f, Typeface.DEFAULT_BOLD).apply { setTextColor(TEXT_PRIMARY) }
        secondaryView = text(9.5f, Typeface.MONOSPACE).apply { setTextColor(TEXT_SECONDARY) }
        val bars = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        repeat(8) { i ->
            val seg = View(ctx).apply {
                background = GradientDrawable().apply {
                    cornerRadius = dp(1).toFloat()
                    setColor(BAR_OFF)
                }
            }
            bars.addView(seg, LinearLayout.LayoutParams(0, dp(4), 1f).apply {
                if (i > 0) marginStart = dp(2)
            })
            barViews += seg
        }
        center.addView(badgeView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        center.addView(titleView)
        center.addView(secondaryView)
        center.addView(bars, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(4)).apply {
            topMargin = dp(3)
        })
        container.addView(center, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))

        // Right: 1-tap mute.
        muteView = text(9f, Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)).apply {
            gravity = Gravity.CENTER
            text = "MUTE"
            setTextColor(TEXT_SECONDARY)
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(SURFACE)
                setStroke(dp(1), BORDER)
            }
            contentDescription = "Mute alert. Long press on a router alert: not police, never alert on this network name"
            isClickable = true
            setOnClickListener { onMuteTapped() }
            setOnLongClickListener { onMuteLongPressed() }
        }
        container.addView(muteView, LinearLayout.LayoutParams(dp(48), LinearLayout.LayoutParams.MATCH_PARENT))

        // The drag listener consumes touches and calls performClick() for a tap, so this listener
        // runs for taps and for accessibility clicks (TalkBack could not open the app before).
        container.contentDescription = "${Edition.APP_NAME} mini HUD. Opens ${Edition.APP_NAME}"
        container.setOnClickListener { openApp() }
        container.setOnTouchListener(DragTouchListener())
        return container
    }

    private fun onMuteTapped() {
        val model = lastModel
        val id = model?.threatId
        if (model != null && model.isAlert && id != null) {
            if (SentinelServiceController.hudState.value.topThreat
                    ?.takeIf { com.sentinelr8.engine.intelligence.ThreatFusionEngine.muteKey(it) == id }?.isMuted == true) {
                SentinelServiceController.toggleThreatMute(id)
            } else {
                SentinelServiceController.muteThreatTemporarily(id)
            }
        } else {
            SentinelServiceController.toggleMasterMute()
        }
    }

    /** Long press on MUTE for a router alert: "not police (bus / fleet)", same as the HUD bus button. */
    private fun onMuteLongPressed(): Boolean {
        val top = SentinelServiceController.hudState.value.topThreat ?: return false
        if (com.sentinelr8.engine.intelligence.ThreatFusionEngine.muteKey(top) != lastModel?.threatId) return false
        if (!SentinelServiceController.markSsidNotPolice(top)) return false
        android.widget.Toast.makeText(ctx, "\"${top.observedName}\" won't alert again", android.widget.Toast.LENGTH_SHORT).show()
        return true
    }

    private fun openApp() {
        val intent = Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        try {
            ctx.startActivity(intent)
        } catch (t: Throwable) {
            Log.w(TAG, "Could not open app from overlay", t)
        }
    }

    /** Drag anywhere to move; a touch that never leaves the slop is a tap that opens the app. */
    private inner class DragTouchListener : View.OnTouchListener {
        private var downRawX = 0f
        private var downRawY = 0f
        private var startX = 0
        private var startY = 0
        private var dragging = false

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouch(v: View, event: MotionEvent): Boolean {
            val lp = params ?: return false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    // After a rotation the stored position can lie off the new screen (the window
                    // manager only draws it clamped), which made the first drag look stuck.
                    val (sw, sh) = screenSize()
                    val (cx, cy) = FloatingOverlayPolicy.clampOverlayPosition(lp.x, lp.y, v.width, v.height, sw, sh)
                    startX = cx
                    startY = cy
                    dragging = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!dragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) dragging = true
                    if (dragging) {
                        lp.x = startX + dx.toInt()
                        lp.y = startY + dy.toInt()
                        safeUpdateLayout(v, lp)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (dragging) settle(v, lp) else v.performClick()
                    dragging = false
                }
                // A cancelled drag has still moved the window: keep it on screen and remember it.
                MotionEvent.ACTION_CANCEL -> {
                    if (dragging) settle(v, lp)
                    dragging = false
                }
            }
            return true
        }

        private fun settle(v: View, lp: WindowManager.LayoutParams) {
            val (sw, sh) = screenSize()
            val (cx, cy) = FloatingOverlayPolicy.clampOverlayPosition(lp.x, lp.y, v.width, v.height, sw, sh)
            lp.x = cx
            lp.y = cy
            safeUpdateLayout(v, lp)
            SentinelServiceController.updateSettings { it.copy(overlayX = cx, overlayY = cy) }
        }
    }

    private fun safeUpdateLayout(v: View, lp: WindowManager.LayoutParams) {
        if (root !== v) return
        try {
            windowManager.updateViewLayout(v, lp)
        } catch (t: Throwable) {
            Log.w(TAG, "Overlay move failed", t)
        }
    }

    private fun screenSize(): Pair<Int, Int> =
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val b = windowManager.currentWindowMetrics.bounds
                b.width() to b.height()
            } else {
                val dm = ctx.resources.displayMetrics
                dm.widthPixels to dm.heightPixels
            }
        }.getOrElse {
            val dm = ctx.resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }

    private fun text(sp: Float, face: Typeface): TextView = TextView(ctx).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        typeface = face
        maxLines = 1
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false
    }

    private fun dp(v: Int): Int = (v * density + 0.5f).toInt()

    private fun withAlpha(argb: Int, alpha: Int): Int = (argb and 0x00FFFFFF) or (alpha shl 24)

    companion object {
        private const val TAG = "FloatingMiniHud"
        private const val PERMISSION_RECHECK_MS = 5_000L
        private const val ATTACH_RETRY_MS = 5_000L
        const val VIEW_W_DP = 240
        const val VIEW_H_DP = 70
        private const val TEXT_PRIMARY = 0xFFF3F4F6.toInt()
        private const val TEXT_SECONDARY = 0xFFD1D5DB.toInt()
        private const val TEXT_MUTED = 0xFF9CA3AF.toInt()
        private const val SURFACE = 0xFF0D1117.toInt()
        private const val BORDER = 0xFF3B4452.toInt()
        private const val BAR_OFF = 0xFF262D36.toInt()
    }
}
