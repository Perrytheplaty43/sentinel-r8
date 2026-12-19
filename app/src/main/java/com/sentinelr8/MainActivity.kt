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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sentinelr8.service.SentinelServiceController
import com.sentinelr8.ui.hud.HudScreen
import com.sentinelr8.ui.logs.SightingsLogScreen
import com.sentinelr8.ui.map.RadarMapScreen
import com.sentinelr8.ui.settings.SettingsAndSignaturesScreen
import com.sentinelr8.ui.theme.SentinelColors
import com.sentinelr8.ui.theme.SentinelTextStyles
import com.sentinelr8.ui.theme.SentinelTheme

private enum class SentinelTab(val label: String, val icon: ImageVector) {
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
                SentinelRootApp(
                    onKeepScreenOnChanged = { keepOn ->
                        if (keepOn) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                    }
                )
            }
        }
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

@Composable
private fun SentinelRootApp(
    onKeepScreenOnChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val hudState by SentinelServiceController.hudState.collectAsStateWithLifecycle()
    // Saveable: rotating a dash-mounted phone must not throw the driver back to the HUD tab.
    var selectedTab by rememberSaveable { mutableStateOf(SentinelTab.HUD) }
    var pendingStartAfterPermission by remember { mutableStateOf(false) }
    var permissionProblem by remember { mutableStateOf<String?>(null) }

    val requiredPermissions = remember { buildRequiredPermissions() }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        val wantedStart = pendingStartAfterPermission
        pendingStartAfterPermission = false
        // Scanning needs precise location: without it Wi-Fi results are empty, BLE results are
        // withheld and the location-type foreground service cannot start.
        if (hasFineLocation(context)) {
            if (wantedStart) SentinelServiceController.startScanning(context)
        } else if (wantedStart) {
            val activity = context as? Activity
            val permanentlyDenied = activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACCESS_FINE_LOCATION)
            permissionProblem = if (permanentlyDenied) {
                "Precise location was denied. Sentinel R8 needs it to receive BLE and Wi-Fi scan results. " +
                    "Open App settings > Permissions > Location and choose \"Allow only while using the app\" with Precise on."
            } else {
                "Precise location is required to scan. Tap START again and allow precise location."
            }
        }
    }

    permissionProblem?.let { message ->
        AlertDialog(
            onDismissRequest = { permissionProblem = null },
            title = { Text("Location permission needed") },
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

    // Request missing permissions once on initial launch for smooth Pixel 10a onboarding
    LaunchedEffect(Unit) {
        val missing = requiredPermissions.filter { perm ->
            ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    // Keep the screen awake while scanning on the two driving screens. With the screen off, BLE
    // drops to its reduced filtered scan, so the Map tab timing out cost detection too.
    val shouldKeepScreenOn = hudState.isScanning &&
        (selectedTab == SentinelTab.HUD || selectedTab == SentinelTab.MAP)
    LaunchedEffect(shouldKeepScreenOn) {
        onKeepScreenOnChanged(shouldKeepScreenOn)
    }
    DisposableEffect(Unit) {
        onDispose { onKeepScreenOnChanged(false) }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(SentinelColors.PitchBlack),
        containerColor = SentinelColors.PitchBlack,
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
                                    contentDescription = tab.label,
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
                .background(SentinelColors.PitchBlack)
        ) {
            when (selectedTab) {
                SentinelTab.HUD -> HudScreen(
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
                                permissionLauncher.launch(missing.toTypedArray())
                            } else if (hasFineLocation(context)) {
                                SentinelServiceController.startScanning(context)
                            }
                        }
                    },
                    onToggleMasterMute = { SentinelServiceController.toggleMasterMute() },
                    onToggleCrowd = { enabled -> SentinelServiceController.toggleCrowd(enabled) },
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
                    }
                )

                SentinelTab.MAP -> RadarMapScreen(hudState = hudState)

                SentinelTab.LOGS -> SightingsLogScreen()

                SentinelTab.SETUP -> SettingsAndSignaturesScreen(
                    hudState = hudState,
                    onUpdateSettings = { transform -> SentinelServiceController.updateSettings(transform) },
                    onToggleCrowd = { enabled -> SentinelServiceController.toggleCrowd(enabled) },
                    onRequestPermissions = {
                        permissionLauncher.launch(requiredPermissions)
                    }
                )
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

private fun buildRequiredPermissions(): Array<String> {
    val perms = mutableListOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        perms += Manifest.permission.BLUETOOTH_SCAN
        perms += Manifest.permission.BLUETOOTH_CONNECT
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        perms += Manifest.permission.POST_NOTIFICATIONS
        // Same "Nearby devices" group as BLUETOOTH_SCAN, so normally no extra dialog. Only the opt-in
        // Wi-Fi RTT engine needs it; scanning itself is gated on fine location alone.
        perms += Manifest.permission.NEARBY_WIFI_DEVICES
    }
    return perms.toTypedArray()
}
