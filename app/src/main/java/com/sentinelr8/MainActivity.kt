package com.sentinelr8

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.service.SentinelServiceController
import com.sentinelr8.ui.hud.GlanceableFontScale
import com.sentinelr8.ui.hud.HudScreen
import com.sentinelr8.ui.logs.SightingsLogScreen
import com.sentinelr8.ui.map.RadarMapScreen
import com.sentinelr8.ui.onboarding.CrowdConsentDialog
import com.sentinelr8.ui.onboarding.FirstRunScreen
import com.sentinelr8.ui.onboarding.LocationDisclosureDialog
import com.sentinelr8.ui.settings.SettingsAndSignaturesScreen
import com.sentinelr8.ui.theme.SentinelColors
import com.sentinelr8.ui.theme.SentinelTextStyles
import com.sentinelr8.ui.theme.SentinelTheme
import com.sentinelr8.ui.display.displayCare
import com.sentinelr8.ui.display.rememberDisplayCare

internal enum class SentinelTab(val label: String, val icon: ImageVector) {
    HUD("HUD", Icons.Rounded.Radar),
    MAP("Map", Icons.Rounded.Map),
    LOGS("Logs", Icons.Rounded.History),
    SETUP("Setup", Icons.Rounded.Tune)
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            SentinelTheme {
                var ready by remember { mutableStateOf(FirstRun.isComplete(this)) }
                if (!ready) {
                    FirstRunScreen(permissions = buildStartPermissions(), onDecline = { finish() }, onDone = { ready = true })
                    return@SentinelTheme
                }
                SentinelRootApp(
                    onKeepScreenOnChanged = { keepOn ->
                        if (keepOn) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                    },
                    onWindowBrightness = { level ->
                        // Only this window: Android restores the user's brightness when Sentinel leaves the screen.
                        if (window.attributes.screenBrightness != level) {
                            window.attributes = window.attributes.apply { screenBrightness = level }
                        }
                    }
                )
            }
        }
        if (savedInstanceState == null) handleStartRequest(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleStartRequest(intent)
    }

    /**
     * Control actions from the launcher shortcuts, the tile, the widget and notifications, e.g. a
     * car-automation notification that asks to start scanning ("Car connected" when Android refused a
     * background start, or "stopped" to undo an auto stop). Opening the app is always allowed to
     * start the location service, so the tap that opened it starts the scan.
     */
    private fun handleStartRequest(intent: Intent?) {
        intent ?: return
        val action = intent.action
        if (action?.startsWith(SHORTCUT_ACTION_PREFIX) != true) return
        // Consumed: a recreated activity must not repeat it.
        intent.action = Intent.ACTION_MAIN
        // The exported launcher entry accepts no control actions (see ControlEntry).
        if (!ControlEntry.isTrusted(intent)) return
        when (action) {
            // Opening the app is what makes a location service start allowed.
            ACTION_SHORTCUT_START -> if (hasFineLocation(this) && !SentinelServiceController.hudState.value.isScanning) {
                SentinelServiceController.startScanning(this)
            }
            ACTION_SHORTCUT_STOP -> SentinelServiceController.stopScanning(this)
            ACTION_SHORTCUT_MUTE -> {
                SentinelServiceController.toggleMasterMute()
                val muted = SentinelServiceController.hudState.value.settings.masterMuted
                android.widget.Toast.makeText(this, if (muted) "Master Mute on" else "Master Mute off", android.widget.Toast.LENGTH_SHORT).show()
            }
            ACTION_SHORTCUT_TEST -> if (SentinelServiceController.hudState.value.isScanning) {
                SentinelServiceController.triggerTestAlert()
            } else {
                android.widget.Toast.makeText(this, "Start scanning first, then run the test alert", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    companion object {
        private const val SHORTCUT_ACTION_PREFIX = "com.sentinelr8.action.SHORTCUT_"
        const val ACTION_SHORTCUT_START = SHORTCUT_ACTION_PREFIX + "START"
        const val ACTION_SHORTCUT_STOP = SHORTCUT_ACTION_PREFIX + "STOP"
        const val ACTION_SHORTCUT_MUTE = SHORTCUT_ACTION_PREFIX + "MUTE"
        const val ACTION_SHORTCUT_TEST = SHORTCUT_ACTION_PREFIX + "TEST"
    }

    // The floating mini-HUD hides while the full Sentinel UI is visible.
    override fun onStart() {
        super.onStart()
        SentinelServiceController.setAppInForeground(true)
    }

    override fun onStop() {
        // A rotation recreates the activity: skip the brief "background" so the overlay doesn't flash.
        if (!isChangingConfigurations) SentinelServiceController.setAppInForeground(false)
        super.onStop()
    }
}

/** [hudStates] and [initialTab] are given only by the screen renders in the test sources. */
@Composable
internal fun SentinelRootApp(
    onKeepScreenOnChanged: (Boolean) -> Unit,
    onWindowBrightness: (Float) -> Unit = {},
    hudStates: State<SentinelHudState> = SentinelServiceController.hudState.collectAsStateWithLifecycle(),
    initialTab: SentinelTab = SentinelTab.HUD
) {
    val context = LocalContext.current
    val hudState by hudStates
    // Saveable: rotating a dash-mounted phone must not throw the driver back to the HUD tab.
    var selectedTab by rememberSaveable { mutableStateOf(initialTab) }
    // Saveable: a rotation while the system permission dialog is up recreates this composition,
    // and the result is then delivered to the new launcher. Losing these flags meant START silently
    // did nothing after the driver granted the permission.
    var pendingStartAfterPermission by rememberSaveable { mutableStateOf(false) }
    var pendingSetupRequest by rememberSaveable { mutableStateOf(false) }
    var initialPermissionRequestDone by rememberSaveable { mutableStateOf(false) }
    var permissionProblem by rememberSaveable { mutableStateOf<String?>(null) }
    var askingLocation by rememberSaveable { mutableStateOf(false) }
    var askingCrowd by rememberSaveable { mutableStateOf(false) }

    val requiredPermissions = remember { buildStartPermissions() }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        val wantedStart = pendingStartAfterPermission
        val fromSetup = pendingSetupRequest
        pendingStartAfterPermission = false
        pendingSetupRequest = false
        val activity = context as? Activity
        // Scanning needs precise location: without it Wi-Fi results are empty, BLE results are
        // withheld and the location-type foreground service cannot start.
        if (hasFineLocation(context)) {
            if (wantedStart) SentinelServiceController.startScanning(context)
        } else if (wantedStart) {
            // No rationale means either "denied for good" or "dialog dismissed without answering"
            // (Android 11+ reports both the same way), so the wording covers both.
            val maybeBlocked = activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACCESS_FINE_LOCATION)
            permissionProblem = if (maybeBlocked) {
                "${Edition.APP_NAME} needs precise location to receive BLE and Wi-Fi scan results. If Android didn't " +
                    "show a permission dialog, open App settings > Permissions > Location and choose " +
                    "\"Allow only while using the app\" with Precise on."
            } else {
                "Precise location is required to scan. Tap START again and allow precise location."
            }
        }
        if (fromSetup && permissionProblem == null && activity != null) {
            // Android stops showing the dialog after two denials, so GRANT in Setup silently did
            // nothing. Point the driver at App settings for whatever can no longer be asked for.
            val blocked = requiredPermissions.filter { perm ->
                ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED &&
                    !ActivityCompat.shouldShowRequestPermissionRationale(activity, perm)
            }
            if (blocked.isNotEmpty()) {
                // Same ambiguity as above: a dismissed dialog looks like a permanent denial.
                permissionProblem = "Still not allowed: " +
                    blocked.map(::permissionLabel).distinct().joinToString(", ") +
                    ". If Android didn't show a dialog for them, it will no longer ask: allow them in App settings > Permissions."
            }
        }
    }

    // Where a disclosure must come first, Android's location prompt waits for [askingLocation].
    fun requestPermissions(permissions: Array<String>) {
        if (Edition.ASKS_BEFORE_SHARING && !hasFineLocation(context)) askingLocation = true
        else permissionLauncher.launch(permissions)
    }

    fun toggleCrowd(enabled: Boolean) {
        if (enabled && Edition.ASKS_BEFORE_SHARING) askingCrowd = true
        else SentinelServiceController.toggleCrowd(enabled)
    }

    if (askingLocation) LocationDisclosureDialog(
        onContinue = {
            askingLocation = false
            permissionLauncher.launch(requiredPermissions)
        },
        onDismiss = {
            askingLocation = false
            pendingStartAfterPermission = false
            pendingSetupRequest = false
        }
    )

    if (askingCrowd) CrowdConsentDialog(
        onAgree = {
            askingCrowd = false
            SentinelServiceController.toggleCrowd(true)
        },
        onDismiss = { askingCrowd = false }
    )

    permissionProblem?.let { message ->
        AlertDialog(
            onDismissRequest = { permissionProblem = null },
            title = { Text("Permission needed") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = {
                    permissionProblem = null
                    openAppSettings(context)
                }) { Text("APP SETTINGS") }
            },
            dismissButton = {
                TextButton(onClick = { permissionProblem = null }) { Text("CLOSE") }
            }
        )
    }

    // Request missing permissions once on initial launch for smooth Pixel 10a onboarding. The flag
    // is saveable: a plain LaunchedEffect(Unit) re-ran on every rotation, so a dash-mounted phone
    // re-opened the permission dialog each time it turned while anything was still denied.
    LaunchedEffect(Unit) {
        // With first-run screens the permissions were just explained and asked for there.
        if (initialPermissionRequestDone || Edition.HAS_FIRST_RUN) return@LaunchedEffect
        initialPermissionRequestDone = true
        val missing = requiredPermissions.filter { perm ->
            ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    // Keeps each tab's saveable state (Setup / Logs scroll position, map camera) across tab switches.
    val tabStateHolder = rememberSaveableStateHolder()

    // Keep the screen awake while scanning on the two driving screens. With the screen off, BLE
    // drops to its reduced filtered scan, so the Map tab timing out cost detection too.
    val shouldKeepScreenOn = hudState.isScanning &&
        (selectedTab == SentinelTab.HUD || selectedTab == SentinelTab.MAP)
    LaunchedEffect(shouldKeepScreenOn) {
        onKeepScreenOnChanged(shouldKeepScreenOn)
    }
    DisposableEffect(Unit) {
        onDispose {
            onKeepScreenOnChanged(false)
            onWindowBrightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
        }
    }

    // Dash display care (each part optional). The alert boost goes to full brightness by day only:
    // at night it lifts the HUD's own dimming instead of blinding the driver.
    val displayCare = rememberDisplayCare(hudState)
    val fullBrightness = displayCare.boost && !displayCare.night && shouldKeepScreenOn
    LaunchedEffect(fullBrightness) {
        onWindowBrightness(
            if (fullBrightness) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
            else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        )
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(SentinelColors.PitchBlack),
        containerColor = SentinelColors.PitchBlack,
        // Edge-to-edge (always on since targetSdk 35): keep content clear of a landscape camera cutout as well as
        // the system bars.
        contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout),
        bottomBar = {
            Box {
                HorizontalDivider(color = SentinelColors.BorderSubtle, thickness = 1.dp)
                NavigationBar(
                    containerColor = SentinelColors.PitchBlack,
                    contentColor = SentinelColors.TextPrimary,
                    tonalElevation = 0.dp
                ) {
                    SentinelTab.entries.forEach { tab ->
                        val selected = selectedTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { selectedTab = tab },
                            icon = {
                                Icon(
                                    imageVector = tab.icon,
                                    // The label below already names the tab; TalkBack read it twice.
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = tab.label.uppercase(),
                                    style = SentinelTextStyles.PillLabel
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = SentinelColors.FixedAlprCyan,
                                selectedTextColor = SentinelColors.FixedAlprCyan,
                                unselectedIconColor = SentinelColors.TextMuted,
                                unselectedTextColor = SentinelColors.TextMuted,
                                indicatorColor = SentinelColors.FixedAlprCyanDim
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                // The window is not resized for the keyboard edge-to-edge: lift the content above
                // it (beyond the bottom bar already padded) so the Setup text field stays visible.
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .background(SentinelColors.PitchBlack)
        ) {
            tabStateHolder.SaveableStateProvider(selectedTab.name) {
                when (selectedTab) {
                    SentinelTab.HUD -> GlanceableFontScale {
                        HudScreen(
                            hudState = hudState,
                            onToggleScan = {
                                if (hudState.isScanning) {
                                    SentinelServiceController.stopScanning(context)
                                } else {
                                    val missing = requiredPermissions.filter { perm ->
                                        ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
                                    }
                                    if (missing.isNotEmpty()) {
                                        pendingStartAfterPermission = true
                                        requestPermissions(missing.toTypedArray())
                                    } else if (hasFineLocation(context)) {
                                        SentinelServiceController.startScanning(context)
                                    }
                                }
                            },
                            onToggleMasterMute = { SentinelServiceController.toggleMasterMute() },
                            onToggleCrowd = { enabled -> toggleCrowd(enabled) },
                            onMuteThreat = { mac -> SentinelServiceController.toggleThreatMute(mac) },
                            onLockoutThreat = { threat ->
                                when (SentinelServiceController.lockoutThreat(threat)) {
                                    com.sentinelr8.service.LockoutResult.PENDING_GPS -> android.widget.Toast.makeText(
                                        context, "No GPS fix yet: lockout will be saved at the next fix", android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                    com.sentinelr8.service.LockoutResult.REMOVED -> android.widget.Toast.makeText(
                                        context, "Lockout removed", android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                    else -> Unit
                                }
                            },
                            onTriggerTestAlert = { SentinelServiceController.triggerTestAlert() },
                            onMarkNotPolice = { threat ->
                                if (SentinelServiceController.markSsidNotPolice(threat)) {
                                    android.widget.Toast.makeText(
                                        context, "\"${threat.observedName}\" won't alert again (undo in Settings)", android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            modifier = Modifier.displayCare(displayCare)
                        )
                    }

                    SentinelTab.MAP -> RadarMapScreen(hudState = hudState)

                    SentinelTab.LOGS -> SightingsLogScreen(onShowOnMap = { selectedTab = SentinelTab.MAP })

                    SentinelTab.SETUP -> SettingsAndSignaturesScreen(
                        hudState = hudState,
                        onUpdateSettings = { transform -> SentinelServiceController.updateSettings(transform) },
                        onToggleCrowd = { enabled -> toggleCrowd(enabled) },
                        onRequestPermissions = {
                            pendingSetupRequest = true
                            requestPermissions(requiredPermissions)
                        }
                    )
                }
            }
        }
    }
}

private fun hasFineLocation(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

fun openWebPage(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }.onFailure {
        android.widget.Toast.makeText(context, "No web browser found: $url", android.widget.Toast.LENGTH_LONG).show()
    }
}

private fun permissionLabel(permission: String): String = when (permission) {
    Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION -> "Location"
    Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT,
    Manifest.permission.NEARBY_WIFI_DEVICES -> "Nearby devices"
    Manifest.permission.POST_NOTIFICATIONS -> "Notifications"
    else -> permission.substringAfterLast('.')
}

/**
 * Asked for before scanning. The two that only optional features need (paired-device names, Wi-Fi
 * ranging) are included only where the edition asks for everything up front; otherwise the switch
 * that needs one asks for it.
 */
private fun buildStartPermissions(): Array<String> {
    val perms = mutableListOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        perms += Manifest.permission.BLUETOOTH_SCAN
        if (Edition.ASKS_ALL_PERMISSIONS_AT_START) perms += Manifest.permission.BLUETOOTH_CONNECT
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        perms += Manifest.permission.POST_NOTIFICATIONS
        // Same "Nearby devices" group as BLUETOOTH_SCAN, so normally no extra dialog. Only the opt-in
        // Wi-Fi RTT engine needs it; scanning itself is gated on fine location alone.
        if (Edition.ASKS_ALL_PERMISSIONS_AT_START) perms += Manifest.permission.NEARBY_WIFI_DEVICES
    }
    return perms.toTypedArray()
}
