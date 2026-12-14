package com.sentinelr8

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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
}

@Composable
private fun SentinelRootApp(
    onKeepScreenOnChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val hudState by SentinelServiceController.hudState.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableStateOf(SentinelTab.HUD) }
    var pendingStartAfterPermission by remember { mutableStateOf(false) }

    val requiredPermissions = remember { buildRequiredPermissions() }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val anyGranted = results.values.any { it }
        if (pendingStartAfterPermission && anyGranted) {
            pendingStartAfterPermission = false
            SentinelServiceController.startScanning(context)
        } else {
            pendingStartAfterPermission = false
        }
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

    // Keep OLED screen awake while actively scanning on the HUD tab
    val shouldKeepScreenOn = hudState.isScanning && selectedTab == SentinelTab.HUD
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
                            } else {
                                SentinelServiceController.startScanning(context)
                            }
                        }
                    },
                    onToggleMasterMute = { SentinelServiceController.toggleMasterMute() },
                    onToggleWaze = { enabled -> SentinelServiceController.toggleWaze(enabled) },
                    onMuteThreat = { mac -> SentinelServiceController.muteThreatTemporarily(mac) },
                    onLockoutThreat = { threat -> SentinelServiceController.lockoutThreat(threat) },
                    onTriggerTestAlert = { SentinelServiceController.triggerTestAlert() }
                )

                SentinelTab.MAP -> RadarMapScreen(hudState = hudState)

                SentinelTab.LOGS -> SightingsLogScreen()

                SentinelTab.SETUP -> SettingsAndSignaturesScreen(
                    hudState = hudState,
                    onUpdateSettings = { transform -> SentinelServiceController.updateSettings(transform) },
                    onToggleWaze = { enabled -> SentinelServiceController.toggleWaze(enabled) },
                    onRequestPermissions = {
                        permissionLauncher.launch(requiredPermissions)
                    }
                )
            }
        }
    }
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
    }
    return perms.toTypedArray()
}
