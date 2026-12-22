package com.sentinelr8.screenshots

import android.bluetooth.BluetoothManager
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.sentinelr8.Edition
import com.sentinelr8.FirstRun
import com.sentinelr8.SentinelTab
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.engine.intelligence.R8Hotspot
import com.sentinelr8.screenshots.DemoData.driving
import com.sentinelr8.screenshots.DemoData.with
import com.sentinelr8.service.SentinelServiceController
import com.sentinelr8.ui.logs.TripMapSelection
import com.sentinelr8.ui.onboarding.CrowdConsentDialog
import com.sentinelr8.ui.onboarding.FirstRunScreen
import com.sentinelr8.ui.onboarding.LocationDisclosureDialog
import com.sentinelr8.ui.settings.LicensesDialog
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowBluetoothDevice

/** The map: tiles, everything drawn on them, and what it shows before a fix or without a key. */
class MapRenders(render: Render) : RenderTest(render) {
    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun renders() = Renders.of(listOf(
            Shot("map", "busy", Configs.KEY) { RenderEnvironment.fillLogs(); map(DemoData.several()); drawMap(); snap() },
            Shot("map", "clear", Configs.DRIVE) { map(driving()); drawMap(); snap() },
            Shot("map", "history", Configs.DRIVE) {
                RenderEnvironment.fillLogs()
                map(driving())
                scrollChips()
                act { onNodeWithText(UiText.MAP_HISTORY).press() }
                scrollChips()
                drawMap(); snap()
            },
            Shot("map", "trip") {
                RenderEnvironment.fillLogs()
                TripMapSelection.tripId.value = 1
                map(driving()); drawMap(); snap()
            },
            Shot("map", "waiting-for-gps") { map(DemoData.idle()); drawMap(); snap() }
        ) + if (!Edition.USES_STADIA_TILES) emptyList() else listOf(
            Shot("map", "no-key") {
                ShadowMapTiles.configured = false
                RenderEnvironment.noTiles()
                app(DemoData.several(), SentinelTab.MAP)
                snap()
            }
        ))

        private fun Stage.map(hud: SentinelHudState) {
            DemoTiles.install()
            app(hud, SentinelTab.MAP)
        }
    }
}

/** Sightings, lockouts, trips and the review of one encounter. */
class LogRenders(render: Render) : RenderTest(render) {
    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun renders() = Renders.of(listOf(
            Shot("logs", "sightings", Configs.KEY) { logs(); snap() },
            Shot("logs", "sightings-empty", Configs.DRIVE) { logs(filled = false); snap() },
            Shot("logs", "export-menu") { logs(); open { onNodeWithText(UiText.EXPORT).press() }; snap() },
            Shot("logs", "clear-dialog") { logs(); open { onNodeWithContentDescription(UiText.CLEAR_HISTORY).press() }; snap() },
            Shot("logs", "lockouts", Configs.READ + Configs.PHONE_LAND) { logs(UiText.LOCKOUTS); snap() },
            Shot("logs", "lockout-suggestions") {
                RenderEnvironment.connectController()
                logs(UiText.LOCKOUTS)
                act { onNodeWithText(UiText.FIND_LOCKOUTS).press() }
                snap()
            },
            Shot("logs", "lockouts-empty") { logs(UiText.LOCKOUTS, filled = false); snap() },
            Shot("logs", "lockout-delete-dialog") {
                logs(UiText.LOCKOUTS)
                open { onAllNodes(hasContentDescription(UiText.DELETE_LOCKOUT)).onFirst().press() }
                snap()
            },
            Shot("logs", "trips", Configs.READ + Configs.PHONE_LAND) { logs(UiText.TRIPS); snap() },
            Shot("logs", "trips-empty") { logs(UiText.TRIPS, filled = false); snap() },
            Shot("logs", "trips-recorder-off") { logs(UiText.TRIPS, filled = false, recorder = false); snap() },
            Shot("logs", "encounter-review", Configs.READ + Configs.PHONE_LAND) {
                logs()
                open { onAllNodesWithText(DemoData.sightings().first().label, substring = true).onFirst().press() }
                snap()
            }
        ))

        private fun Stage.logs(tab: String? = null, filled: Boolean = true, recorder: Boolean = true) {
            if (filled) RenderEnvironment.fillLogs()
            if (filled && Edition.HAS_R8_BRIDGE) SentinelServiceController.latestR8Hotspots = listOf(
                R8Hotspot(DemoData.LAT + 0.005, DemoData.LON, 20.0, "KA", 5, false, DemoData.NOW - 86_400_000, passes = 8)
            )
            val h = DemoData.idle()
            app(h.copy(settings = h.settings.copy(tripRecorderEnabled = recorder, r8HotspotMemoryEnabled = Edition.HAS_R8_BRIDGE)), SentinelTab.LOGS)
            if (tab != null) act { onNodeWithText(tab, substring = true).press() }
        }
    }
}

/** Setup: all of it page by page, each section by name, and its dialogs. */
class SetupRenders(render: Render) : RenderTest(render) {
    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun renders() = Renders.of(listOf(
            // As a new user finds it, then with every switch on, which unfolds the hidden rows.
            Shot("setup", "all", listOf(Configs.PHONE, Configs.PHONE_F200)) { app(DemoData.idle(), SentinelTab.SETUP); snapPages() },
            Shot("setup", "all-switched-on") { RenderEnvironment.addCustomRule(); app(DemoData.everythingOn(), SentinelTab.SETUP); snapPages() },
            Shot("setup", "permissions-missing") { RenderEnvironment.denyPermissions(); app(DemoData.idle(), SentinelTab.SETUP); snap() },
            Shot("setup", "crowd-consent", Configs.READ + Configs.PHONE_LAND) {
                app(DemoData.idle(), SentinelTab.SETUP, over = { CrowdConsentDialog(onAgree = {}, onDismiss = {}) }); snap()
            },
            Shot("setup", "location-disclosure", Configs.READ + Configs.PHONE_LAND) {
                app(DemoData.idle(), SentinelTab.SETUP, over = { LocationDisclosureDialog(onContinue = {}, onDismiss = {}) }); snap()
            },
            Shot("setup", "licenses", Configs.READ + Configs.PHONE_LAND) {
                app(DemoData.idle(), SentinelTab.SETUP, over = { LicensesDialog(onDismiss = {}) }); snap()
            },
            Shot("setup", "car-picker") {
                pairedDevices()
                app(DemoData.idle(), SentinelTab.SETUP)
                scrollTo(UiText.CHOOSE_CAR)
                open { onNodeWithText(UiText.CHOOSE_CAR).press() }
                snap()
            }
        ) + sections() + (if (!Edition.HAS_CUSTOM_RULES) emptyList() else listOf(
            Shot("setup", "add-rule", Configs.READ) {
                app(DemoData.idle(), SentinelTab.SETUP)
                scrollTo(UiText.ADD_RULE)
                settles = false
                open { onNodeWithText(UiText.ADD_RULE).press() }
                snap()
            }
        )) + if (Edition.PRIVACY_POLICY_URL.isEmpty()) emptyList() else listOf(
            Shot("setup", "delete-location-data") {
                app(DemoData.idle(), SentinelTab.SETUP)
                scrollTo(UiText.DELETE_LOCATION_DATA)
                open { onNodeWithText(UiText.DELETE_LOCATION_DATA).press() }
                snap()
            }
        ))

        /** The top of each section on the layouts `setup__all` does not cover. */
        private fun sections() = UiText.SETUP_SECTIONS.map { (name, title) ->
            Shot("setup", name, listOf(Configs.PHONE, Configs.PHONE_LAND, Configs.SMALL)) {
                app(DemoData.idle(), SentinelTab.SETUP)
                scrollTo(title)
                snap()
            }
        }

        private fun Stage.pairedDevices() {
            val adapter = context.getSystemService(BluetoothManager::class.java).adapter
            shadowOf(adapter).setBondedDevices(setOf("Demo Car Audio" to "02:00:5E:00:00:77", "Demo Headphones" to "02:00:5E:00:00:78").map { (name, address) ->
                ShadowBluetoothDevice.newInstance(address).also { shadowOf(it).setName(name) }
            }.toSet())
        }
    }
}

/** What a new user sees first. The lab edition has none of it. */
class FirstRunRenders(render: Render) : RenderTest(render) {
    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun renders() = Renders.of(if (!Edition.HAS_FIRST_RUN) emptyList() else listOf(
            Shot("first-run", "1-welcome", Configs.KEY) { show { FirstRunScreen(emptyArray(), {}, {}) }; snapPages() },
            Shot("first-run", "2-data", Configs.KEY) { FirstRun.acceptSafety(context); show { FirstRunScreen(emptyArray(), {}, {}) }; snapPages() },
            Shot("first-run", "3-permissions", Configs.KEY) {
                FirstRun.acceptSafety(context)
                show { FirstRunScreen(emptyArray(), {}, {}) }
                act { onNodeWithText(UiText.AGREE).press() }
                snapPages()
            }
        ))
    }
}
