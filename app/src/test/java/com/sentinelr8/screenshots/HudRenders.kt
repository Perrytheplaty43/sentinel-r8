package com.sentinelr8.screenshots

import androidx.compose.ui.test.onNodeWithText
import com.sentinelr8.Edition
import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.CrowdLinkState
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.NightMode
import com.sentinelr8.domain.model.RelativeDirection
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.engine.intelligence.EncounterRecap
import com.sentinelr8.engine.intelligence.PatrolSpot
import com.sentinelr8.engine.intelligence.PatrolSpotAhead
import com.sentinelr8.engine.intelligence.R8Hotspot
import com.sentinelr8.engine.intelligence.R8HotspotAhead
import com.sentinelr8.engine.intelligence.SceneInfo
import com.sentinelr8.engine.intelligence.SeenBefore
import com.sentinelr8.engine.power.PowerLevel
import com.sentinelr8.engine.power.PowerReason
import com.sentinelr8.engine.power.PowerState
import com.sentinelr8.engine.r8.R8MuteCodes
import com.sentinelr8.screenshots.DemoData.driving
import com.sentinelr8.screenshots.DemoData.set
import com.sentinelr8.screenshots.DemoData.with
import com.sentinelr8.ui.hud.KeepRunningDialog
import com.sentinelr8.ui.hud.ThreatDetailSheet
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.shadows.ShadowBuild

/** The driving screen: calm, every kind of alert, everything that can be wrong, and its dialogs. */
class HudRenders(render: Render) : RenderTest(render) {
    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun renders() = Renders.of(calm() + alerts() + busy() + problems() + notices() + detector() + dialogs() + motion())

        private fun hud(state: String, configs: List<RenderConfig> = Configs.ONE, atMs: Long = Stage.SETTLE_MS, before: () -> Unit = {}, hud: () -> SentinelHudState) =
            Shot("hud", state, configs) { before(); app(hud(), atMs = atMs); snap() }

        private fun calm() = listOf(
            hud("idle", Configs.KEY) { DemoData.idle() },
            hud("scanning-clear", Configs.KEY) { driving() },
            hud("just-started", Configs.DRIVE) {
                driving().copy(
                    speedMph = 0f, headingValid = false, currentLatitude = null, currentLongitude = null, locationTimestampMs = null,
                    currentRoadName = null, crowdStatus = "Connecting", crowdState = CrowdLinkState.CONNECTING, adsbStatus = "Waiting for GPS"
                )
            },
            hud("parked-quiet") { driving().copy(speedMph = 0f, headingValid = false, quietRideActive = true) },
            hud("muted-clear", Configs.DRIVE) { driving().set { copy(masterMuted = true) } },
            hud("night", Configs.DRIVE) { driving().with(DemoData.patrol()).set { copy(nightMode = NightMode.ALWAYS) } },
            hud("reduced-motion") { driving().with(DemoData.patrol()).set { copy(reducedMotionHud = true) } }
        )

        /** Every category at every confidence, each level from another side and moving another way. */
        private fun alerts() = ThreatCategory.entries
            // An edition renders only what it can detect.
            .filter { Edition.HAS_R8_BRIDGE || it != ThreatCategory.RADAR_BAND }
            .filter { Edition.HAS_CUSTOM_RULES || it != ThreatCategory.CUSTOM }
            .flatMap { category ->
                ConfidenceLevel.entries.map { confidence ->
                    val configs = when {
                        category == ThreatCategory.MOBILE_PATROL_BLE && confidence == ConfidenceLevel.HIGH -> Configs.KEY
                        confidence == ConfidenceLevel.HIGH -> Configs.DRIVE
                        else -> Configs.ONE
                    }
                    hud("alert-${slug(category)}-${confidence.name.lowercase()}", configs) {
                        val alert = DemoData.alert(category, confidence)
                        (if (category == ThreatCategory.RADAR_BAND) DemoData.r8Linked() else driving()).with(alert)
                    }
                }
            }

        private fun slug(category: ThreatCategory) = when (category) {
            ThreatCategory.MOBILE_PATROL_BLE -> "patrol-ble"
            ThreatCategory.MOBILE_PATROL_ROUTER -> "patrol-router"
            ThreatCategory.FIXED_ALPR -> "camera"
            ThreatCategory.CROWD_POLICE -> "crowd"
            ThreatCategory.POLICE_AIRCRAFT -> "aircraft"
            ThreatCategory.RADAR_BAND -> "radar-band"
            ThreatCategory.CUSTOM -> "custom"
        }

        private fun one(state: String, threat: DetectedThreat) = hud("alert-$state") { driving().with(threat) }

        private fun busy() = listOf(
            hud("several", Configs.KEY) { DemoData.several() },
            hud("crowd-and-aircraft", Configs.DRIVE) { driving().with(DemoData.crowd(), DemoData.aircraft(orbiting = true)) },
            hud("off-route-report") {
                driving().with(DemoData.crowd("POLICE_VISIBLE", "Main St", relativeDeg = 70.0, meters = 3_860.0, onRoute = false), top = null)
            },
            hud("alert-muted-master", Configs.DRIVE) { driving().with(DemoData.patrol()).set { copy(masterMuted = true) } },
            hud("alert-muted-one") { driving().with(DemoData.camera(), DemoData.patrol().copy(isMuted = true)) },
            one("behind", DemoData.patrol(relative = RelativeDirection.BEHIND, trend = ApproachTrend.STEADY)),
            one("beside", DemoData.patrol(relative = RelativeDirection.BESIDE, trend = ApproachTrend.STEADY)),
            one("direction-unknown", DemoData.patrol(relative = RelativeDirection.UNKNOWN, trend = ApproachTrend.STEADY)),
            one("passed", DemoData.patrol(relative = RelativeDirection.BEHIND, trend = ApproachTrend.RECEDING).copy(passed = true)),
            one("pacing", DemoData.patrol(relative = RelativeDirection.PACING, trend = ApproachTrend.STEADY).copy(pacingForMs = 190_000)),
            one("no-distance", DemoData.patrol(distance = null)),
            one("signal-lost", DemoData.patrol(bars = 2).copy(silentForMs = 14_000, lastSeenMs = DemoData.NOW - 14_000)),
            one("range-hidden", DemoData.patrol(distance = null).copy(rangeHidden = true)),
            one("likely-fixed-router", DemoData.router().copy(likelyFixed = true)),
            one("fire-or-ambulance", DemoData.router().copy(emergencyServices = true, observedName = "CH-MEDIC-DEMO")),
            hud("longest-text", Configs.READ + Configs.PHONE_LAND) {
                driving().copy(speedMph = 112f, currentRoadName = "Old Juniper Creek Canyon Road Southwest")
                    .with(DemoData.crowd("POLICE_WITH_MOBILE_CAMERA", "Old Juniper Creek Canyon Road Southwest", meters = 4_600.0), DemoData.radio("cradlepoint_router"))
            }
        )

        private fun problems() = listOf(
            hud("gps-lost", Configs.DRIVE) { driving().with(DemoData.patrol()).copy(gpsStale = true, locationTimestampMs = DemoData.NOW - 25_000) },
            hud("bluetooth-off", Configs.DRIVE) { driving().copy(bluetoothOff = true, bleActive = false) },
            hud("wifi-off", Configs.DRIVE) { driving().copy(wifiScanningOff = true, wifiActive = false) },
            hud("wifi-slow", Configs.DRIVE) { driving().copy(wifiThrottledDetected = true) },
            hud("location-off") { driving().copy(locationServicesEnabled = false, currentRoadName = null) },
            hud("crowd-no-plugin") { driving().copy(crowdStatus = "No plugin", crowdState = CrowdLinkState.NO_PLUGIN) },
            hud("crowd-awaiting-approval") { driving().copy(crowdStatus = "Awaiting approval", crowdState = CrowdLinkState.AWAITING_APPROVAL) },
            hud("feeds-offline") { driving().copy(crowdStatus = "Error", crowdState = CrowdLinkState.ERROR, adsbStatus = "ADS-B Offline") },
            hud("battery-optimized", before = { samsung() }) { driving().copy(batteryUnrestricted = false) },
            hud("power-saver") { driving().copy(powerState = PowerState(PowerLevel.WARM, PowerReason.POWER_SAVER)) },
            hud("phone-overheating") { driving().copy(powerState = PowerState(PowerLevel.CRITICAL, PowerReason.HEAT)) },
            hud("worst-case", Configs.KEY, before = { samsung() }) {
                driving().with(DemoData.patrol()).copy(
                    bluetoothOff = true, bleActive = false, wifiScanningOff = true, wifiActive = false, voiceMissing = true, notificationsBlocked = true,
                    batteryUnrestricted = false, gpsStale = true, locationTimestampMs = DemoData.NOW - 25_000, lockoutSuggestionCount = 2, areaActivity = true
                )
            }
        ) + if (!Edition.GUIDES_NEW_USERS) emptyList() else listOf(
            hud("voice-missing") { driving().copy(voiceMissing = true) },
            hud("notifications-off") { driving().copy(notificationsBlocked = true) }
        )

        /** Samsung is one of the makers whose phones end long scans, so the hint about that shows. */
        private fun samsung() = ShadowBuild.setManufacturer("samsung")

        private fun notices() = listOf(
            hud("area-activity", Configs.DRIVE) { driving().copy(areaActivity = true) },
            hud("area-activity-with-alert", Configs.DRIVE) { driving().with(DemoData.camera()).copy(areaActivity = true) },
            hud("scene", Configs.DRIVE) {
                driving().with(DemoData.patrol(), DemoData.router()).set { copy(sceneAlertsEnabled = true) }.copy(scene = SceneInfo(units = 3, officers = 0))
            },
            hud("ready") { driving().set { copy(readinessCardEnabled = true) } },
            hud("not-ready", Configs.DRIVE, atMs = 8_500) {
                driving().set { copy(readinessCardEnabled = true) }
                    .copy(locationTimestampMs = null, currentLatitude = null, currentLongitude = null, headingValid = false, speedMph = 0f, currentRoadName = null, adsbStatus = "ADS-B Offline")
            },
            hud("patrol-spot-ahead", Configs.DRIVE) {
                driving().set { copy(patrolSpotMemoryEnabled = true) }
                    .copy(patrolSpotAhead = PatrolSpotAhead(PatrolSpot(DemoData.LAT + 0.006, DemoData.LON + 0.002, days = 3, lastMs = DemoData.NOW - 86_400_000), meters = 640.0))
            },
            hud("encounter-recap") {
                driving().set { copy(encounterRecapEnabled = true) }
                    .copy(lastRecap = EncounterRecap(DemoData.patrol().displayName, 45.0, 95_000, DemoData.NOW - 30_000, passed = true))
            },
            hud("lockouts-waiting") { driving().copy(pendingLockoutCount = 1, lockoutSuggestionCount = 2) },
            hud("what-is-it-button") { driving().with(DemoData.patrol()).set { copy(whatIsItButtonEnabled = true) } },
            hud("android-auto") { driving().set { copy(androidAutoModeEnabled = true) }.copy(androidAutoConnected = true) }
        ) + if (!Edition.HAS_SEEN_BEFORE) emptyList() else listOf(
            hud("seen-before", Configs.DRIVE) {
                val t = DemoData.patrol()
                driving().with(t).set { copy(seenBeforeEnabled = true) }.copy(seenBefore = mapOf(t.id to SeenBefore(3, DemoData.NOW - 6 * 86_400_000L, DemoData.LAT, DemoData.LON)))
            },
            hud("on-foot") { val t = DemoData.radio("axon_signal_ble"); driving().with(t).set { copy(onFootHintEnabled = true) }.copy(onFootIds = setOf(t.id)) }
        )

        /** The Uniden R8 bridge: lab edition only. */
        private fun detector() = if (!Edition.HAS_R8_BRIDGE) emptyList() else listOf(
            hud("r8-connected", Configs.DRIVE) { DemoData.r8Linked() },
            hud("r8-searching") { DemoData.r8Linked("Connecting…") },
            hud("r8-and-radio", Configs.KEY) { DemoData.r8Linked().with(DemoData.r8(bars = 7), DemoData.patrol(), DemoData.crowd()) },
            hud("r8-muted-on-detector") { DemoData.r8Linked().with(DemoData.r8("R8 K 24.150 GHz", 24.150, muteCode = R8MuteCodes.MUTE_MEMORY)) },
            hud("r8-confirmed") { DemoData.r8Linked().with(DemoData.patrol().copy(enforcementCorroborated = true), DemoData.r8().copy(enforcementCorroborated = true)) },
            hud("r8-history-ahead", Configs.DRIVE) {
                DemoData.r8Linked().set { copy(r8HotspotMemoryEnabled = true) }.copy(
                    r8HotspotAhead = R8HotspotAhead(R8Hotspot(DemoData.LAT + 0.005, DemoData.LON, 20.0, "KA", 5, false, DemoData.NOW - 86_400_000, passes = 8), 480.0)
                )
            }
        )

        private fun detail(state: String, configs: List<RenderConfig> = Configs.ONE, hud: () -> SentinelHudState) =
            Shot("detail", state, configs) {
                val h = hud()
                app(h, over = { ThreatDetailSheet(checkNotNull(h.topThreat), h, onSayIt = {}, onDismiss = {}) })
                snap()
            }

        private fun dialogs() = listOf(
            detail("patrol", Configs.KEY) { driving().with(DemoData.patrol(), DemoData.camera()) },
            detail("router") { driving().with(DemoData.router()) },
            detail("camera", Configs.DRIVE) { driving().with(DemoData.camera()) },
            detail("crowd") { driving().with(DemoData.crowd()) },
            detail("aircraft") { driving().with(DemoData.aircraft(orbiting = true)) },
            Shot("dialog", "wifi-speed", Configs.DRIVE + Configs.PHONE_F200) {
                app(driving().copy(wifiThrottledDetected = true))
                open { onNodeWithText(UiText.WIFI_SPEED).press() }
                snap()
            },
            Shot("dialog", "keep-running", Configs.READ + Configs.PHONE_LAND) {
                samsung()
                app(driving(), over = { KeepRunningDialog(onDismiss = {}) })
                snap()
            }
        ) + if (!Edition.HAS_R8_BRIDGE) emptyList() else listOf(detail("r8") { DemoData.r8Linked().with(DemoData.r8()) })

        /** One turn of the radar and two beats of the alert, as separate pictures `-f00`, `-f01`, ... */
        private fun motion() = listOf(
            frames("scanning", stepMs = 400) { driving() },
            frames("alert", stepMs = 160) { driving().with(DemoData.patrol(), DemoData.camera(), DemoData.crowd()) }
        )

        private fun frames(state: String, stepMs: Long, hud: () -> SentinelHudState) = Shot("motion", state) {
            app(hud())
            repeat(System.getProperty("render.frames")?.toInt() ?: 8) { i ->
                if (i > 0) pass(stepMs)
                snap("f%02d".format(i))
            }
        }
    }
}
