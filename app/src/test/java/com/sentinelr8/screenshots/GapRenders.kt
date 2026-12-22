package com.sentinelr8.screenshots

import android.app.Activity
import android.app.Notification
import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.runtime.MutableState
import com.sentinelr8.Edition
import com.sentinelr8.R
import com.sentinelr8.SentinelTab
import com.sentinelr8.domain.model.OverlayMode
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.engine.power.PowerLevel
import com.sentinelr8.engine.power.PowerReason
import com.sentinelr8.engine.power.PowerState
import com.sentinelr8.screenshots.DemoData.driving
import com.sentinelr8.screenshots.DemoData.set
import com.sentinelr8.screenshots.DemoData.with
import com.sentinelr8.service.SentinelScanService
import com.sentinelr8.service.SentinelWidgetProvider
import com.sentinelr8.ui.hud.NewUserHints
import com.sentinelr8.ui.overlay.FloatingMiniHudController
import java.io.ByteArrayInputStream
import kotlinx.coroutines.runBlocking
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.FolderOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Overlay
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSettings

/** States the first set of renders left out: less common HUD states, dialogs behind a tap, system surfaces. */
class GapRenders(render: Render) : RenderTest(render) {
    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun renders() = Renders.of(hudStates() + permissionDialogs() + setupDialogs() + logStates() + mapStates() + system())

        private fun hud(state: String, configs: List<RenderConfig> = Configs.ONE, before: Stage.() -> Unit = {}, hud: () -> SentinelHudState) =
            Shot("hud", state, configs) { before(); app(hud()); snap() }

        private fun hudStates() = listOf(
            hud("alert-locked-out") { driving().with(DemoData.patrol().copy(isLockedOut = true), top = null) },
            hud("crowd-parked-silent") { driving().copy(speedMph = 0f, headingValid = false).with(DemoData.crowd().copy(hudOnly = true), top = null) },
            hud("sources-off") { driving().set { copy(crowdEnabled = false, adsbEnabled = false) }.copy(crowdState = com.sentinelr8.domain.model.CrowdLinkState.OFF, adsbStatus = "ADS-B Off") },
            hud("air-rate-limited") { driving().copy(adsbStatus = "ADS-B 429") },
            hud("air-no-gps") { driving().copy(adsbStatus = "ADS-B No GPS") },
            hud("battery-low", Configs.DRIVE) { driving().copy(batteryPercent = 14, powerState = PowerState(PowerLevel.HOT, PowerReason.BATTERY)) },
            hud("quiet-ride-empty") { driving().set { copy(quietRideEnabled = true) }.copy(speedMph = 12f, quietRideActive = true) }
        ) + (if (!Edition.GUIDES_NEW_USERS) emptyList() else listOf(
            hud("scan-was-killed", before = { killedAt(DemoData.NOW - 3_600_000) }) { driving() }
        )) + (if (!Edition.HAS_R8_BRIDGE) emptyList() else listOf(
            "r8-not-paired" to "Pair your R8@XX detector in Bluetooth settings",
            "r8-no-permission" to "Bluetooth permission needed",
            "r8-bluetooth-off" to "Bluetooth off",
            "r8-error" to "R8 service not found - retrying"
        ).map { (name, status) -> hud(name) { DemoData.r8Linked(status) } })

        /** "Your phone stopped the last scan": set the way [NewUserHints.load] would have. */
        @Suppress("UNCHECKED_CAST")
        private fun killedAt(ms: Long) {
            val field = NewUserHints::class.java.getDeclaredField("killedAtMs\$delegate").apply { isAccessible = true }
            (field.get(NewUserHints) as MutableState<Long?>).value = ms
        }

        /** Android's prompt answered "no" for everything that was asked. */
        private fun Stage.refuse() {
            val request = checkNotNull(shadowOf(activity).lastRequestedPermission) { "Nothing was asked for" }
            val answers = IntArray(request.requestedPermissions.size) { PackageManager.PERMISSION_DENIED }
            act { activity.onRequestPermissionsResult(request.requestCode, request.requestedPermissions, answers) }
        }

        private fun permission(state: String, rationale: Boolean, fromSetup: Boolean) =
            Shot("dialog", state, if (fromSetup) Configs.ONE else Configs.READ) {
                RenderEnvironment.denyPermissions()
                if (rationale) shadowOf(context.packageManager).setShouldShowRequestPermissionRationale(android.Manifest.permission.ACCESS_FINE_LOCATION, true)
                app(DemoData.idle(), if (fromSetup) SentinelTab.SETUP else SentinelTab.HUD)
                // The edition without first-run screens asks once as soon as it opens.
                if (!Edition.HAS_FIRST_RUN) refuse()
                act { onNodeWithText(if (fromSetup) UiText.GRANT else UiText.START).press() }
                if (Edition.ASKS_BEFORE_SHARING) act { onNodeWithText(UiText.CONTINUE).press() }
                refuse()
                snap()
            }

        private fun permissionDialogs() = listOf(
            permission("permission-blocked", rationale = false, fromSetup = false),
            permission("permission-needed", rationale = true, fromSetup = false),
            permission("permission-still-denied", rationale = false, fromSetup = true)
        )

        private fun setup(state: String, configs: List<RenderConfig> = Configs.ONE, draw: Stage.() -> Unit) = Shot("setup", state, configs, draw)

        private fun setupDialogs() = listOf(
            setup("car-picker-empty") {
                app(DemoData.idle(), SentinelTab.SETUP)
                scrollTo(UiText.CHOOSE_CAR)
                open { onNodeWithText(UiText.CHOOSE_CAR).press() }
                snap()
            },
            setup("voice-menu") {
                app(DemoData.idle(), SentinelTab.SETUP)
                scrollTo(UiText.DEFAULT_VOICE)
                open { onNodeWithText(UiText.DEFAULT_VOICE).press() }
                snap()
            },
            setup("import-profile", Configs.READ) {
                RenderEnvironment.fillLogs()
                val profile = runBlocking { RenderEnvironment.repository.exportProfile() }.toByteArray()
                val uri = Uri.parse("content://demo/profile.json")
                shadowOf(context.contentResolver).registerInputStreamSupplier(uri) { ByteArrayInputStream(profile) }
                app(DemoData.idle(), SentinelTab.SETUP)
                scrollTo("BACKUP")
                act { onNodeWithText(UiText.IMPORT).press() }
                val request = checkNotNull(shadowOf(activity).nextStartedActivityForResult) { "No file picker was opened" }
                open { shadowOf(activity).receiveResult(request.intent, Activity.RESULT_OK, Intent().setData(uri)) }
                snap()
            }
        ) + (if (!Edition.HAS_CUSTOM_RULES) emptyList() else listOf(
            setup("custom-rule-row") {
                RenderEnvironment.addCustomRule()
                app(DemoData.idle(), SentinelTab.SETUP)
                scrollTo(DemoData.customRule.label)
                snap()
            },
            setup("delete-rule-dialog") {
                RenderEnvironment.addCustomRule()
                app(DemoData.idle(), SentinelTab.SETUP)
                scrollTo(DemoData.customRule.label)
                open { onAllNodes(hasContentDescription(UiText.DELETE_RULE)).onFirst().press() }
                snap()
            }
        )) + (if (!Edition.HAS_RF_DIAGNOSTICS) emptyList() else listOf(
            setup("delete-drive-logs-dialog") {
                java.io.File(context.filesDir, "drive_logs").apply { mkdirs() }.resolve("drive-demo.csv").writeBytes(ByteArray(3 * 1024 * 1024))
                app(DemoData.idle(), SentinelTab.SETUP)
                scrollTo(UiText.DELETE_DRIVE_LOGS)
                open { onNodeWithText(UiText.DELETE_DRIVE_LOGS).press() }
                snap()
            }
        ))

        private fun review(state: String, sighting: Int, driving: Boolean) = Shot("logs", state) {
            RenderEnvironment.fillLogs()
            app(if (driving) driving() else DemoData.idle(), SentinelTab.LOGS)
            open { onAllNodesWithText(DemoData.sightings()[sighting].label, substring = true).onFirst().press() }
            snap()
        }

        private fun logStates() = listOf(
            review("review-marked-police", sighting = 1, driving = false),
            review("review-marked-not-police", sighting = 4, driving = false),
            review("review-while-driving", sighting = 0, driving = true)
        )

        private fun markers(overlays: List<Overlay>): List<Marker> =
            overlays.flatMap { if (it is FolderOverlay) markers(it.items) else listOfNotNull(it as? Marker) }

        private fun mapView(view: View): MapView? =
            view as? MapView ?: (view as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { mapView(g.getChildAt(it)) } }

        private fun mapStates() = listOf(
            // The bubble a tapped dot opens (osmdroid's own).
            Shot("map", "marker-bubble", Configs.ONE) {
                DemoTiles.install()
                app(DemoData.several(), SentinelTab.MAP)
                drawMap()
                val map = checkNotNull(mapView(activity.window.decorView))
                checkNotNull(markers(map.overlays).firstOrNull { !it.title.isNullOrBlank() }) { "No marker with a title" }.showInfoWindow()
                pass(500)
                drawMap()
                snap()
            }
        )

        private fun system() = listOf(
            Shot("mini-hud", "muted-all", Configs.ONE) {
                val h = driving().set { copy(masterMuted = true, overlayMode = OverlayMode.ALWAYS_WHILE_SCANNING) }
                RenderEnvironment.use(h)
                ShadowSettings.setCanDrawOverlays(true)
                showView { View(it).apply { setBackgroundColor(Color.rgb(200, 205, 200)) } }
                val overlay = FloatingMiniHudController(context)
                overlay.update(h, appInForeground = false)
                snap(barColor = Color.BLACK)
                overlay.detach()
            },
            widget("muted") { driving().set { copy(masterMuted = true) } },
            notification("scan-muted") { service(driving().with(DemoData.patrol()).set { copy(masterMuted = true) }) { built(it) } },
            notification("scan-aircraft") { service(driving().with(DemoData.aircraft(orbiting = true))) { built(it) } },
            notification("no-gps-warning") {
                service(driving()) {
                    field(it, "scanningStarted", true)
                    field(it, "foregroundHasLocation", false)
                    SentinelScanService::class.java.getDeclaredMethod("updateLocationRestartWarning").apply { isAccessible = true }.invoke(it)
                    posted()
                }
            },
            notification("watch-buzz") {
                service(driving().with(DemoData.patrol())) {
                    val method = SentinelScanService::class.java.declaredMethods.single { m -> m.name == "postWatchBuzz" }.apply { isAccessible = true }
                    method.invoke(it, DemoData.patrol())
                    posted()
                }
            },
            Shot("icon", "shortcuts", Configs.ONE) {
                showView { activity ->
                    LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        setBackgroundColor(Color.rgb(52, 60, 74))
                        setPadding(px(24), px(90), px(24), 0)
                        for ((label, icon) in listOf(
                            "Start scan" to R.drawable.ic_shortcut_start, "Stop scan" to R.drawable.ic_shortcut_stop,
                            "Mute / Unmute" to R.drawable.ic_shortcut_mute, "Test alert" to R.drawable.ic_shortcut_test
                        )) {
                            addView(TextView(activity).apply { text = label; setTextColor(Color.WHITE); setPadding(0, px(20), 0, px(6)) })
                            addView(ImageView(activity).apply { setImageResource(icon) }, LinearLayout.LayoutParams(px(48), px(48)))
                        }
                    }
                }
                snap()
            }
        )

        private fun widget(state: String, hud: () -> SentinelHudState) = Shot("widget", state, Configs.ONE) {
            RenderEnvironment.use(hud())
            val manager = AppWidgetManager.getInstance(context)
            showView { activity ->
                LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundColor(Color.rgb(40, 54, 74))
                    setPadding(px(24), px(90), px(24), 0)
                    val id = shadowOf(manager).createWidget(SentinelWidgetProvider::class.java, R.layout.widget_quick)
                    addView(shadowOf(manager).getViewFor(id), LinearLayout.LayoutParams(px(340), px(76)))
                }
            }
            snap()
        }

        private fun <T> Stage.service(hud: SentinelHudState, use: (SentinelScanService) -> T): T {
            RenderEnvironment.use(hud)
            return use(Robolectric.buildService(SentinelScanService::class.java).create().get())
        }

        private fun built(service: SentinelScanService): Notification {
            val type = SentinelScanService::class.java
            val content = type.getDeclaredMethod("notificationContent").apply { isAccessible = true }.invoke(service)
            return type.getDeclaredMethod("buildNotification", content.javaClass).apply { isAccessible = true }.invoke(service, content) as Notification
        }

        private fun field(target: Any, name: String, value: Any) =
            SentinelScanService::class.java.getDeclaredField(name).apply { isAccessible = true }.set(target, value)

        private fun Stage.posted(): Notification =
            shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.last()

        private fun notification(state: String, build: Stage.() -> Notification) = Shot("notification", state, Configs.ONE) {
            val notification = build()
            showView { activity ->
                LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundColor(Color.rgb(18, 19, 24))
                    setPadding(px(12), px(90), px(12), 0)
                    val themed = android.view.ContextThemeWrapper(activity, android.R.style.Theme_DeviceDefault_DayNight)
                    val builder = Notification.Builder.recoverBuilder(themed, notification).setWhen(DemoData.NOW - 120_000)
                    val card = android.widget.FrameLayout(themed).apply {
                        background = GradientDrawable().apply { setColor(Color.rgb(40, 42, 48)); cornerRadius = px(24).toFloat() }
                        clipToOutline = true
                    }
                    card.addView((builder.createBigContentView() ?: builder.createContentView()).apply(themed, card))
                    addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                }
            }
            snap()
        }
    }
}
