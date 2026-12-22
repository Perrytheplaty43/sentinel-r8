package com.sentinelr8.screenshots

import android.app.Notification
import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.sentinelr8.R
import com.sentinelr8.domain.model.OverlayMode
import com.sentinelr8.domain.model.RelativeDirection
import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.screenshots.DemoData.driving
import com.sentinelr8.screenshots.DemoData.set
import com.sentinelr8.screenshots.DemoData.with
import com.sentinelr8.service.AutoScanNotifier
import com.sentinelr8.service.SentinelScanService
import com.sentinelr8.service.SentinelWidgetProvider
import com.sentinelr8.ui.overlay.FloatingMiniHudController
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSettings

/** What the app draws outside its own screen: the mini HUD, the widget, its notifications and its icon. */
class SystemRenders(render: Render) : RenderTest(render) {
    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun renders() = Renders.of(overlays() + widgets() + notifications() + icon())

        private fun overlay(state: String, configs: List<RenderConfig> = Configs.ONE, hud: () -> SentinelHudState) = Shot("mini-hud", state, configs) {
            val h = hud().set { copy(overlayMode = OverlayMode.ALWAYS_WHILE_SCANNING) }
            RenderEnvironment.use(h)
            ShadowSettings.setCanDrawOverlays(true)
            showView { DemoNavigation(it) }
            val overlay = FloatingMiniHudController(context)
            overlay.update(h, appInForeground = false)
            check(overlay.isAttached) { "The mini HUD did not open" }
            snap(barColor = Color.BLACK)
            overlay.detach()
        }

        private fun overlays() = listOf(
            overlay("clear", Configs.DRIVE) { driving() },
            overlay("patrol", Configs.KEY) { driving().with(DemoData.patrol()) },
            overlay("beside") { driving().with(DemoData.router(relative = RelativeDirection.BESIDE)) },
            overlay("behind") { driving().with(DemoData.patrol(relative = RelativeDirection.BEHIND, trend = ApproachTrend.RECEDING)) },
            overlay("camera") { driving().with(DemoData.camera()) },
            overlay("crowd") { driving().with(DemoData.crowd()) },
            overlay("aircraft") { driving().with(DemoData.aircraft(orbiting = true)) },
            overlay("area-activity") { driving().copy(areaActivity = true) },
            overlay("muted") { driving().with(DemoData.patrol().copy(isMuted = true)) }
        ) + if (!com.sentinelr8.Edition.HAS_R8_BRIDGE) emptyList() else listOf(overlay("r8") { DemoData.r8Linked().with(DemoData.r8()) })

        private fun widget(state: String, hud: () -> SentinelHudState) = Shot("widget", state, listOf(Configs.PHONE, Configs.PHONE_F200)) {
            RenderEnvironment.use(hud())
            val manager = AppWidgetManager.getInstance(context)
            showView { activity ->
                LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.rgb(52, 74, 96), Color.rgb(28, 34, 52)))
                    setPadding(px(24), px(90), px(24), 0)
                    // Its smallest size, and stretched across the home screen.
                    for ((label, width, height) in listOf(Triple("180 x 50 dp (smallest)", 180, 50), Triple("180 x 76 dp", 180, 76), Triple("340 x 76 dp", 340, 76))) {
                        addView(caption(activity, label))
                        val id = shadowOf(manager).createWidget(SentinelWidgetProvider::class.java, R.layout.widget_quick)
                        addView(shadowOf(manager).getViewFor(id), LinearLayout.LayoutParams(px(width), px(height)))
                    }
                }
            }
            snap()
        }

        private fun widgets() = listOf(
            widget("off") { DemoData.idle() },
            widget("armed") { driving() },
            widget("alert") { driving().with(DemoData.patrol()) }
        )

        /** Folded and unfolded, in Android's own templates. The colours of the shade around them are ours. */
        private fun notification(state: String, build: Stage.() -> Notification) = Shot("notification", state, listOf(Configs.PHONE, Configs.PHONE_F200)) {
            val notification = build()
            showView { activity ->
                LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundColor(Color.rgb(18, 19, 24))
                    setPadding(px(12), px(90), px(12), 0)
                    val themed = ContextThemeWrapper(activity, android.R.style.Theme_DeviceDefault_DayNight)
                    val builder = Notification.Builder.recoverBuilder(themed, notification)
                        // Its own time is this PC's clock.
                        .setWhen(DemoData.NOW - 120_000)
                    val views = listOf("Folded" to builder.createContentView(), "Unfolded" to (builder.createBigContentView() ?: builder.createContentView()))
                    for ((label, remote) in views) {
                        addView(caption(activity, label))
                        val card = FrameLayout(themed).apply {
                            background = GradientDrawable().apply { setColor(Color.rgb(40, 42, 48)); cornerRadius = px(24).toFloat() }
                            clipToOutline = true
                        }
                        card.addView(remote.apply(themed, card))
                        addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                    }
                }
            }
            snap()
        }

        private fun notifications() = listOf(
            notification("scan-armed") { scanNotification(driving()) },
            notification("scan-alert") { scanNotification(driving().with(DemoData.patrol())) },
            notification("scan-area-activity") { scanNotification(driving().copy(areaActivity = true)) },
            notification("car-connected") { AutoScanNotifier.postTapToStart(context, "Ready when you are."); posted() },
            notification("auto-stopped") { AutoScanNotifier.postStopped(context, "Parked for 15 minutes"); posted() }
        )

        /** Built by the service itself, which is created but never started. */
        private fun Stage.scanNotification(hud: SentinelHudState): Notification {
            RenderEnvironment.use(hud)
            val service = Robolectric.buildService(SentinelScanService::class.java).get()
            val type = SentinelScanService::class.java
            val content = type.getDeclaredMethod("notificationContent").apply { isAccessible = true }.invoke(service)
            return type.getDeclaredMethod("buildNotification", content.javaClass).apply { isAccessible = true }.invoke(service, content) as Notification
        }

        private fun Stage.posted(): Notification = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.single()

        private fun icon() = listOf(Shot("icon", "launcher") {
            showView { activity ->
                LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundColor(Color.rgb(52, 60, 74))
                    setPadding(px(24), px(90), px(24), 0)
                    for (size in listOf(48, 72, 160)) {
                        addView(caption(activity, "$size dp"))
                        addView(View(activity).apply { background = checkNotNull(activity.getDrawable(activity.applicationInfo.icon)) }, LinearLayout.LayoutParams(px(size), px(size)))
                    }
                }
            }
            snap()
        })

        private fun Stage.caption(context: Context, text: String) = TextView(context).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f)
            setTextColor(Color.argb(170, 255, 255, 255))
            setPadding(0, px(20), 0, px(6))
        }
    }
}

/** A stand-in for the navigation app the mini HUD floats over: bright, busy, nobody's real product. */
private class DemoNavigation(context: Context) : View(context) {
    private val d = resources.displayMetrics.density
    override fun onDraw(canvas: Canvas) {
        canvas.save()
        canvas.translate(width / 2f, height * 0.6f)
        DemoTiles.draw(canvas, 420 * d, dark = false)
        canvas.restore()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(24, 90, 60) }
        val w = minOf(width - 24 * d, 400 * d)
        val left = if (width > height) 60 * d else 12 * d
        canvas.drawRoundRect(left, 52 * d, left + w, 140 * d, 14 * d, 14 * d, paint)
        paint.color = Color.WHITE
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = 24 * d
        canvas.drawText("Highway 9 N", left + 20 * d, 104 * d, paint)
        paint.color = Color.rgb(40, 110, 240)
        canvas.drawCircle(width / 2f, height * 0.6f, 12 * d, paint)
    }
}
