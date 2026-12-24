package com.sentinelr8.ui.settings

import com.sentinelr8.Edition
import android.Manifest
import androidx.compose.ui.draw.clip
import com.sentinelr8.engine.audio.OfflineVoice
import com.sentinelr8.engine.auto.ParkedTimer
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothClass
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.sentinelr8.openAppSettings
import com.sentinelr8.openWebPage
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.sentinelr8.domain.model.VoiceVerbosity
import java.util.Locale
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sentinelr8.SentinelApp
import com.sentinelr8.data.SentinelRepository
import com.sentinelr8.domain.model.AudioMode
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.OverlayMode
import com.sentinelr8.domain.model.NightMode
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.SignatureRule
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.domain.signatures.DefaultSignatureCatalog
import com.sentinelr8.domain.signatures.SignatureMatcher
import com.sentinelr8.service.SentinelServiceController
import com.sentinelr8.ui.hud.HudStatusText
import com.sentinelr8.ui.hud.PillLevel
import com.sentinelr8.ui.hud.StatusBadge
import com.sentinelr8.ui.hud.openDeveloperOptions
import com.sentinelr8.ui.logs.captureAndShareRawRf
import com.sentinelr8.ui.logs.shareExportFile
import com.sentinelr8.ui.theme.SentinelColors
import com.sentinelr8.ui.theme.SentinelTextStyles
import com.sentinelr8.ui.theme.accentColor
import com.sentinelr8.ui.theme.shortLabel
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsAndSignaturesScreen(
    hudState: SentinelHudState,
    onUpdateSettings: ((SentinelSettings) -> SentinelSettings) -> Unit,
    onToggleCrowd: (Boolean) -> Unit,
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = hudState.settings

    val customRules by remember { SentinelApp.repository.observeCustomSignatures() }
        .collectAsState(initial = emptyList())
    val overrides by remember { SentinelApp.repository.observeRuleOverrides() }
        .collectAsState(initial = emptyMap())
    val builtInRules = remember { Edition.builtInRules }

    // Built-in rules always come from the current catalog; only their on/off state is stored.
    val mergedBuiltIn = remember(builtInRules, overrides) {
        SentinelRepository.mergeRules(builtInRules, overrides, emptyList())
    }
    val userOnlyRules = customRules

    var showAddRuleDialog by remember { mutableStateOf(false) }
    var rulePendingDelete by remember { mutableStateOf<SignatureRule?>(null) }

    val btGranted = hasBluetoothPermissions(context)
    val locGranted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }

    // Re-checked on every resume so the badge flips right after returning from system settings.
    var resumeTick by remember { mutableStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val overlayGranted = remember(resumeTick) { Settings.canDrawOverlays(context) }
    val withRangingPermission = rememberPermissionGate(
        Manifest.permission.NEARBY_WIFI_DEVICES, sinceSdk = Build.VERSION_CODES.TIRAMISU,
        denied = "Wi-Fi ranging needs the Nearby devices permission."
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(SentinelColors.PitchBlack)
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 10.dp)
    ) {
        // 1. Pixel 10a Setup Card
        item {
            SectionCard(title = if (Edition.HAS_FIRST_RUN) "SETUP & PERMISSIONS" else "PIXEL 10a SETUP & PERMISSIONS") {
                PermissionStatusRow(if (Edition.ASKS_ALL_PERMISSIONS_AT_START) "Bluetooth Scan & Connect" else "Nearby Devices (Bluetooth)", btGranted)
                PermissionStatusRow("Precise GPS Location", locGranted)
                PermissionStatusRow("Foreground Notifications", notifGranted)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Wi-Fi Scan Throttling",
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        style = SentinelTextStyles.TelemetryMonoSmall,
                        color = SentinelColors.TextSecondary
                    )
                    StatusBadge(
                        text = when {
                            !Edition.GUIDES_NEW_USERS -> if (hudState.wifiThrottledDetected) "THROTTLED" else "UNTHROTTLED / OK"
                            !hudState.isScanning -> "NOT CHECKED YET"
                            hudState.wifiScanningOff -> "WI-FI SCANNING OFF"
                            hudState.wifiThrottledDetected -> "STANDARD SPEED"
                            else -> "FULL SPEED"
                        },
                        color = when {
                            Edition.GUIDES_NEW_USERS && !hudState.isScanning -> SentinelColors.TextMuted
                            hudState.wifiThrottledDetected || hudState.wifiScanningOff -> SentinelColors.RouterAmber
                            else -> SentinelColors.ArmedGreen
                        },
                        bg = when {
                            Edition.GUIDES_NEW_USERS && !hudState.isScanning -> SentinelColors.ElevatedCard
                            hudState.wifiThrottledDetected || hudState.wifiScanningOff -> SentinelColors.RouterAmberDim
                            else -> SentinelColors.ArmedGreenDim
                        }
                    )
                }

                Text(
                    text = if (Edition.GUIDES_NEW_USERS) {
                        "Android limits Wi-Fi scans to about one every 30 seconds. Bluetooth is not affected."
                    } else {
                        "For 3-second Wi-Fi sweeps on Pixel 10a, disable 'Wi-Fi scan throttling' in Developer Options > Networking."
                    },
                    style = SentinelTextStyles.TelemetryMonoSmall,
                    color = SentinelColors.TextMuted
                )

                val batteryOk = remember(resumeTick, hudState.batteryUnrestricted) { isIgnoringBatteryOptimizations(context) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Battery: Unrestricted",
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        style = SentinelTextStyles.TelemetryMonoSmall,
                        color = SentinelColors.TextSecondary
                    )
                    StatusBadge(
                        text = if (batteryOk) "OK" else "OPTIMIZED",
                        color = if (batteryOk) SentinelColors.ArmedGreen else SentinelColors.RouterAmber,
                        bg = if (batteryOk) SentinelColors.ArmedGreenDim else SentinelColors.RouterAmberDim
                    )
                }
                if (!batteryOk) {
                    Text(
                        text = "Battery optimization can stop scans during long drives. Open the list, pick ${Edition.APP_NAME} and choose \"Unrestricted\" / \"Don't optimize\".",
                        style = SentinelTextStyles.TelemetryMonoSmall,
                        color = SentinelColors.TextMuted
                    )
                    TextButton(onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }) { Text("BATTERY SETTINGS", color = SentinelColors.RouterAmber) }
                }
                if (Edition.GUIDES_NEW_USERS) {
                    var showGuide by remember { mutableStateOf(false) }
                    if (showGuide) com.sentinelr8.ui.hud.KeepRunningDialog(onDismiss = { showGuide = false })
                    TextButton(onClick = { showGuide = true }) {
                        Text("KEEP ${Edition.SHORT_NAME.uppercase(java.util.Locale.US)} RUNNING", color = SentinelColors.FixedAlprCyan)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!btGranted || !locGranted || !notifGranted) {
                        Button(
                            onClick = onRequestPermissions,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SentinelColors.FixedAlprCyan,
                                contentColor = SentinelColors.PitchBlack
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text("GRANT", style = SentinelTextStyles.PillLabel)
                        }
                    }
                    if (!Edition.GUIDES_NEW_USERS) Button(
                        onClick = { openDeveloperOptions(context) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SentinelColors.ElevatedCard,
                            contentColor = SentinelColors.RouterAmber
                        ),
                        border = BorderStroke(1.dp, SentinelColors.RouterAmber.copy(alpha = 0.6f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeveloperMode,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text("DEV OPTIONS", style = SentinelTextStyles.PillLabel)
                    }
                }
            }
        }

        // 1b. Floating mini-HUD overlay
        item {
            SectionCard(title = "FLOATING MINI-HUD OVERLAY") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Display over other apps",
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        style = SentinelTextStyles.TelemetryMonoSmall,
                        color = SentinelColors.TextSecondary
                    )
                    StatusBadge(
                        text = if (overlayGranted) "GRANTED" else "NEEDED",
                        color = if (overlayGranted) SentinelColors.ArmedGreen else SentinelColors.RouterAmber,
                        bg = if (overlayGranted) SentinelColors.ArmedGreenDim else SentinelColors.RouterAmberDim
                    )
                }
                Text(
                    text = "A compact pitch-black HUD floats over Maps and other apps while scanning in the background. " +
                        "Drag to move, tap to open ${Edition.APP_NAME}, MUTE silences the shown alert.",
                    style = SentinelTextStyles.TelemetryMonoSmall,
                    color = SentinelColors.TextMuted
                )
                if (!overlayGranted) {
                    Button(
                        onClick = { openOverlayPermissionSettings(context) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SentinelColors.FixedAlprCyan,
                            contentColor = SentinelColors.PitchBlack
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text("GRANT OVERLAY", style = SentinelTextStyles.PillLabel)
                    }
                }
                Text(
                    text = "Show Mini-HUD",
                    style = SentinelTextStyles.TelemetryMonoSmall,
                    color = SentinelColors.TextMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "OFF" to OverlayMode.OFF,
                        "ALERTS ONLY" to OverlayMode.ALERTS_ONLY,
                        "ALWAYS" to OverlayMode.ALWAYS_WHILE_SCANNING
                    ).forEach { (label, mode) ->
                        AudioModeChip(
                            label = label,
                            selected = settings.overlayMode == mode,
                            onClick = { onUpdateSettings { it.copy(overlayMode = mode) } },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 1c. Car automation (all off by default)
        item {
            CarAutomationSection(settings = settings, onUpdateSettings = onUpdateSettings)
        }

        // 1d. Status bar chip and watch (both off by default)
        item {
            StatusBarAndWatchSection(settings = settings, onUpdateSettings = onUpdateSettings, resumeTick = resumeTick)
        }

        // 1e. Dash display care (all off by default)
        item {
            DisplaySection(settings = settings, onUpdateSettings = onUpdateSettings)
        }

        // 1f. Drive history and R8 extras (all off by default)
        item {
            HistorySection(settings = settings, onUpdateSettings = onUpdateSettings)
        }

        // 1g. Voice (defaults are the original voice and wording)
        item {
            VoiceSection(settings = settings, onUpdateSettings = onUpdateSettings)
        }

        // 1h. Profile backup
        item {
            BackupSection()
        }

        // 2. Audio & Filtering Controls
        item {
            SectionCard(title = if (Edition.HAS_R8_BRIDGE) "AUDIO & R8 FILTERING" else "AUDIO & FILTERING") {
                Text(
                    text = "Alert Audio Mode",
                    style = SentinelTextStyles.TelemetryMonoSmall,
                    color = SentinelColors.TextMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AudioModeChip(
                        label = "VOICE+TONES",
                        selected = settings.audioMode == AudioMode.VOICE_AND_TONES,
                        onClick = { onUpdateSettings { it.copy(audioMode = AudioMode.VOICE_AND_TONES) } },
                        modifier = Modifier.weight(1f)
                    )
                    AudioModeChip(
                        label = "TONES ONLY",
                        selected = settings.audioMode == AudioMode.TONES_ONLY,
                        onClick = { onUpdateSettings { it.copy(audioMode = AudioMode.TONES_ONLY) } },
                        modifier = Modifier.weight(1f)
                    )
                    AudioModeChip(
                        label = "VISUAL ONLY",
                        selected = settings.audioMode == AudioMode.VISUAL_ONLY,
                        onClick = { onUpdateSettings { it.copy(audioMode = AudioMode.VISUAL_ONLY) } },
                        modifier = Modifier.weight(1f)
                    )
                }

                LabeledSlider(
                    label = "Alert Volume",
                    valueText = "${(settings.alertVolume * 100f).roundToInt()}%",
                    value = settings.alertVolume * 100f,
                    valueRange = 0f..100f,
                    enabled = settings.audioMode != AudioMode.VISUAL_ONLY,
                    format = { "${it.roundToInt()}%" },
                    onValueChange = { v ->
                        onUpdateSettings { it.copy(alertVolume = (v / 100f).coerceIn(0f, 1f)) }
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Quiet Ride Auto-Mute",
                            style = SentinelTextStyles.TelemetryMono,
                            color = SentinelColors.TextPrimary
                        )
                        Text(
                            text = "Suppress low/medium audio below ${settings.quietRideMph} MPH",
                            style = SentinelTextStyles.TelemetryMonoSmall,
                            color = SentinelColors.TextMuted
                        )
                    }
                    Switch(
                        checked = settings.quietRideEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(quietRideEnabled = enabled) }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = SentinelColors.PitchBlack,
                            checkedTrackColor = SentinelColors.FixedAlprCyan
                        )
                    )
                }

                SettingSwitchRow(
                    title = "Alerts Through Car Audio",
                    subtitle = if (settings.alertsViaCarAudio) {
                        "Navigation stream: plays over Bluetooth or Android Auto and ducks music"
                    } else {
                        "Alarm stream: phone speaker, independent of media volume"
                    },
                    checked = settings.alertsViaCarAudio,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(alertsViaCarAudio = v) } }
                )

                SettingSwitchRow(
                    title = "Pacing Alerts",
                    subtitle = "A patrol radio still heard after you've driven ¾ mile (and 90 s) is travelling with " +
                        "you, ahead or behind: its card shows PACING with a timer, and the voice says so once.",
                    checked = settings.pacingAlertsEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(pacingAlertsEnabled = v) } }
                )

                if (Edition.HAS_SEEN_BEFORE) SettingSwitchRow(
                    title = "Seen Before",
                    subtitle = "Alert cards show earlier encounters with the same radio from your sightings log " +
                        "(\"SEEN 3× • LAST DEC 16\"): a regular local unit, or a new one.",
                    checked = settings.seenBeforeEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(seenBeforeEnabled = v) } }
                )

                SettingSwitchRow(
                    title = "Scene Alerts",
                    subtitle = if (Edition.TRACKS_CARRIED_DEVICES) {
                        "Two or more patrol cars together (two patrol routers or light-bar controllers), or one " +
                            "car with two officers' devices around it: a red POLICE SCENE card, said once."
                    } else {
                        "Two or more patrol cars together (two patrol routers or light-bar controllers): a red " +
                            "POLICE SCENE card, said once."
                    },
                    checked = settings.sceneAlertsEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(sceneAlertsEnabled = v) } }
                )

                SettingSwitchRow(
                    title = "Patrol Spot Memory",
                    subtitle = "Places where police were seen by the road on 2+ different days: an amber PATROL SPOT " +
                        "AHEAD card within half a mile, said once. It only warns; it never silences anything.",
                    checked = settings.patrolSpotMemoryEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(patrolSpotMemoryEnabled = v) } }
                )

                if (Edition.TRACKS_CARRIED_DEVICES) {
                    SettingSwitchRow(
                        title = "On-Foot Hint",
                        subtitle = "An officer-worn device (body camera, sidearm sensor) heard for 20 s with no car " +
                            "equipment anywhere around gets an ON FOOT? badge.",
                        checked = settings.onFootHintEnabled,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(onFootHintEnabled = v) } }
                    )
                }

                SettingSwitchRow(
                    title = "\"What Is It?\" Button",
                    subtitle = "A HUD button that reads out everything about the top alert: what it is, how sure, " +
                        (if (Edition.HAS_SEEN_BEFORE) "where, how long, and when it was seen before." else "where and how long.") +
                        " Tap any alert card for the same details on screen.",
                    checked = settings.whatIsItButtonEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(whatIsItButtonEnabled = v) } }
                )

                SettingSwitchRow(
                    title = "Spoken Readiness Check",
                    subtitle = "A few seconds after START: \"${Edition.SHORT_NAME} ready\", or what is missing (no GPS yet, ${if (Edition.HAS_R8_BRIDGE) "R8" else "Wi-Fi"} not " +
                        "connected...). Then once when each missing part comes up. Never talks over an alert.",
                    checked = settings.readinessVoiceEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(readinessVoiceEnabled = v) } }
                )

                SettingSwitchRow(
                    title = "Readiness Card",
                    subtitle = "While scanning, an amber HUD card lists what is not working yet; a green READY card " +
                        "shows once when everything is up.",
                    checked = settings.readinessCardEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(readinessCardEnabled = v) } }
                )

                SettingSwitchRow(
                    title = "Reduced Motion HUD",
                    subtitle = "No radar sweep or pulsing (less distraction, less battery)",
                    checked = settings.reducedMotionHud,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(reducedMotionHud = v) } }
                )

                SettingSwitchRow(
                    title = "Heat & Battery Saver",
                    subtitle = "When the phone runs hot or the battery is low and not charging, scan lighter: calmer " +
                        "HUD, slower aircraft and crowd polling, then gentler Bluetooth and Wi-Fi scans. Patrol " +
                        "detection never stops. Full scanning returns a minute after it cools.",
                    checked = settings.powerGovernorEnabled,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(powerGovernorEnabled = v) } }
                )

                LabeledSlider(
                    label = "Quiet Ride Threshold",
                    valueText = "${settings.quietRideMph} MPH",
                    value = settings.quietRideMph.toFloat(),
                    valueRange = 5f..45f,
                    enabled = settings.quietRideEnabled,
                    format = { "${it.roundToInt()} MPH" },
                    onValueChange = { v ->
                        onUpdateSettings { it.copy(quietRideMph = v.roundToInt()) }
                    }
                )

                LabeledSlider(
                    label = "Min RSSI Sensitivity",
                    valueText = "${settings.minRssiThreshold} dBm",
                    value = settings.minRssiThreshold.toFloat(),
                    valueRange = -100f..-55f,
                    format = { "${it.roundToInt()} dBm" },
                    onValueChange = { v ->
                        onUpdateSettings { it.copy(minRssiThreshold = v.roundToInt()) }
                    }
                )

                LabeledSlider(
                    label = "GPS Lockout Radius",
                    valueText = "${settings.lockoutRadiusMeters.roundToInt()} m",
                    value = settings.lockoutRadiusMeters.toFloat(),
                    valueRange = 50f..500f,
                    format = { "${(it / 10f).roundToInt() * 10} m" },
                    onValueChange = { v ->
                        onUpdateSettings { it.copy(lockoutRadiusMeters = (v / 10f).roundToInt() * 10.0) }
                    }
                )
            }
        }

        // 2b. Router filters (fire / EMS, SSIDs marked "not police")
        item {
            SectionCard(title = "ROUTER FILTERS") {
                SettingSwitchRow(
                    title = "Voice Fire / EMS Routers",
                    subtitle = "Fire apparatus and ambulance routers (by their network name) are listed on the HUD. " +
                        "Turn on to also hear them.",
                    checked = settings.voiceEmergencyRouters,
                    onCheckedChange = { on -> onUpdateSettings { it.copy(voiceEmergencyRouters = on) } }
                )
                Text(
                    text = if (settings.civilianSsids.isEmpty()) {
                        "No networks marked \"not police\". Use the bus button on a router alert to add one."
                    } else {
                        "Marked \"not police\" (never alert):"
                    },
                    style = SentinelTextStyles.TelemetryMonoSmall,
                    color = SentinelColors.TextMuted
                )
                settings.civilianSsids.sorted().forEach { ssid ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = ssid, modifier = Modifier.weight(1f), style = SentinelTextStyles.TelemetryMono, color = SentinelColors.TextPrimary)
                        TextButton(onClick = { onUpdateSettings { it.copy(civilianSsids = it.civilianSsids - ssid) } }) {
                            Text("Remove", color = SentinelColors.RouterAmber)
                        }
                    }
                }
            }
        }

        // 3. Crowd / SABRE police reports
        item {
            SectionCard(title = if (Edition.EXPECTS_CROWD_PLUGIN) "CROWD / SABRE ALERTS" else "CROWD REPORTS") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Live Police Reports",
                            style = SentinelTextStyles.TelemetryMono,
                            color = SentinelColors.TextPrimary
                        )
                        Text(
                            text = "Status: ${hudState.crowdStatus}",
                            style = SentinelTextStyles.TelemetryMonoSmall,
                            color = SentinelColors.CrowdBlue
                        )
                        Text(
                            text = if (Edition.EXPECTS_CROWD_PLUGIN) {
                                "Uses your installed SABRE plugin (e.g. SABRE Plus). ${Edition.APP_NAME} only speaks the open SABRE protocol; the plugin chooses the crowd source."
                            } else {
                                "Optional. Works with a compatible SABRE crowd-report plug-in that you install separately. While " +
                                    "this is on, the plug-in gets your precise location every 30 seconds during a scan; its " +
                                    "own privacy terms apply. ${Edition.APP_NAME} has no crowd service of its own."
                            },
                            style = SentinelTextStyles.TelemetryMonoSmall,
                            color = SentinelColors.TextMuted
                        )
                    }
                    Switch(
                        checked = settings.crowdEnabled,
                        onCheckedChange = onToggleCrowd,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = SentinelColors.PitchBlack,
                            checkedTrackColor = SentinelColors.CrowdBlue
                        )
                    )
                }

                LabeledSlider(
                    label = "Lookahead Radius",
                    valueText = "${String.format(java.util.Locale.US, "%.1f", settings.crowdRadiusMiles)} mi",
                    value = settings.crowdRadiusMiles.toFloat(),
                    valueRange = 1f..5f,
                    enabled = settings.crowdEnabled,
                    format = { "${String.format(java.util.Locale.US, "%.1f", (it * 2f).roundToInt() / 2.0)} mi" },
                    onValueChange = { v ->
                        val stepped = (v * 2f).roundToInt() / 2.0
                        onUpdateSettings { it.copy(crowdRadiusMiles = stepped) }
                    }
                )

                SettingSwitchRow(
                    title = "Same-Road & Direction Filter",
                    subtitle = "Mutes side-street and opposite-direction reports (they stay on the HUD and map, dimmed) " +
                        "while nearby intersections stay active. Road lookup uses the Android Geocoder.",
                    checked = settings.crowdSameRoadOnly,
                    onCheckedChange = { on -> onUpdateSettings { it.copy(crowdSameRoadOnly = on) } }
                )

                SettingSwitchRow(
                    title = "Quiet While Parked",
                    subtitle = "After about a minute stopped, crowd reports more than a quarter mile away are shown " +
                        "but not voiced or beeped. Normal alerts resume as soon as you drive off.",
                    checked = settings.crowdParkedQuiet,
                    onCheckedChange = { on -> onUpdateSettings { it.copy(crowdParkedQuiet = on) } }
                )
            }
        }

        // 3a. Police aircraft (ADS-B)
        item {
            val air = HudStatusText.airPill(settings.adsbEnabled, hudState.adsbStatus)
            val airColor = when (air.level) {
                PillLevel.OK -> SentinelColors.ArmedGreen
                PillLevel.PENDING -> SentinelColors.RouterAmber
                PillLevel.ERROR -> SentinelColors.PatrolCrimson
                PillLevel.OFF -> SentinelColors.TextMuted
            }
            SectionCard(title = "POLICE AIRCRAFT (ADS-B)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "ADS-B Aircraft Alerts",
                                style = SentinelTextStyles.TelemetryMono,
                                color = SentinelColors.TextPrimary
                            )
                            StatusBadge(
                                text = if (settings.adsbEnabled) hudState.adsbStatus.uppercase() else "ADS-B OFF",
                                color = airColor,
                                bg = SentinelColors.ElevatedCard
                            )
                        }
                        Text(
                            text = "Warns of known and likely law-enforcement aircraft overhead, from public ADS-B data. " +
                                "Needs internet and a GPS fix. Shown without sound unless AIRCRAFT is switched on " +
                                "under Voice, Sound for.",
                            style = SentinelTextStyles.TelemetryMonoSmall,
                            color = SentinelColors.TextMuted
                        )
                    }
                    Switch(
                        checked = settings.adsbEnabled,
                        onCheckedChange = { on -> onUpdateSettings { it.copy(adsbEnabled = on) } },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = SentinelColors.PitchBlack,
                            checkedTrackColor = SentinelColors.AviationViolet
                        )
                    )
                }

                LabeledSlider(
                    label = "Search Radius",
                    valueText = "${settings.adsbRadiusMiles.roundToInt()} mi",
                    value = settings.adsbRadiusMiles.toFloat(),
                    valueRange = 5f..25f,
                    enabled = settings.adsbEnabled,
                    format = { "${it.roundToInt()} mi" },
                    onValueChange = { v ->
                        val miles = SentinelRepository.clampAdsbRadius(v.roundToInt().toDouble())
                        onUpdateSettings { it.copy(adsbRadiusMiles = miles) }
                    }
                )

                LabeledSlider(
                    label = "Max Altitude Ceiling",
                    valueText = "${String.format(java.util.Locale.US, "%,d", settings.adsbMaxAltitudeFt)} ft MSL",
                    value = settings.adsbMaxAltitudeFt.toFloat(),
                    valueRange = 2000f..15000f,
                    enabled = settings.adsbEnabled,
                    format = { "${String.format(java.util.Locale.US, "%,d", roundTo500(it))} ft MSL" },
                    onValueChange = { v ->
                        val ft = SentinelRepository.clampAdsbMaxAltitude(roundTo500(v))
                        onUpdateSettings { it.copy(adsbMaxAltitudeFt = ft) }
                    }
                )

                AdsbApiKeyField(
                    savedKey = settings.adsbApiKey,
                    enabled = settings.adsbEnabled,
                    onSave = { key -> onUpdateSettings { it.copy(adsbApiKey = key.trim()) } }
                )
            }
        }

        // 3a-2. Plate-reader cameras from the public map of their positions
        if (Edition.HAS_CAMERA_MAP) item {
            SectionCard(title = "PLATE CAMERAS (PUBLIC MAP)") {
                SettingSwitchRow(
                    title = "Show Mapped Plate Cameras",
                    subtitle = "Shows plate-reader cameras ahead, with direction and distance, from the public map of " +
                        "where they stand. Needs a GPS fix, and internet about once a week. Volunteers make the " +
                        "map: a camera it lacks is not shown, and one that was removed may still be listed.",
                    checked = settings.cameraMapEnabled,
                    onCheckedChange = { on -> onUpdateSettings { it.copy(cameraMapEnabled = on) } }
                )
                SettingSwitchRow(
                    title = "Sound For Mapped Cameras",
                    subtitle = "Off: shown only. On: announced like other plate cameras, which is a lot of " +
                        "announcements in a town that has many. Also needs ALPR switched on under Voice, Sound for.",
                    checked = settings.cameraMapSoundEnabled,
                    onCheckedChange = { on -> onUpdateSettings { it.copy(cameraMapSoundEnabled = on) } }
                )
                if (settings.cameraMapEnabled) {
                    Text(
                        text = hudState.cameraMapStatus,
                        style = SentinelTextStyles.TelemetryMonoSmall,
                        color = SentinelColors.TextSecondary
                    )
                }
                Text(
                    text = "Camera positions © OpenStreetMap contributors, available under the Open Database License.",
                    style = SentinelTextStyles.TelemetryMonoSmall,
                    color = SentinelColors.TextMuted
                )
            }
        }

        // 3b. Advanced Direction & Ranging
        if (Edition.HAS_WIFI_RANGING || Edition.HAS_R8_BRIDGE) item {
            SectionCard(title = "ADVANCED DIRECTION & RANGING") {
                // Wi-Fi One-Sided RTT (Active Ranging)
                if (Edition.HAS_WIFI_RANGING) Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Wi-Fi One-Sided RTT",
                                style = SentinelTextStyles.TelemetryMono,
                                color = SentinelColors.TextPrimary
                            )
                            StatusBadge(
                                text = if (hudState.wifiRttSupported) "SUPPORTED" else "UNAVAILABLE",
                                color = if (hudState.wifiRttSupported) SentinelColors.ArmedGreen else SentinelColors.TextMuted,
                                bg = if (hudState.wifiRttSupported) SentinelColors.ArmedGreenDim else SentinelColors.ElevatedCard
                            )
                        }
                        Text(
                            text = "Active Ranging: transmits 802.11 frames to compute ~2–4m closing velocity against patrol routers. Off by default for 100% passive scanning.",
                            style = SentinelTextStyles.TelemetryMonoSmall,
                            color = SentinelColors.TextMuted
                        )
                    }
                    Switch(
                        checked = settings.wifiRttEnabled,
                        enabled = hudState.wifiRttSupported || settings.wifiRttEnabled,
                        onCheckedChange = { enabled ->
                            val apply = { onUpdateSettings { it.copy(wifiRttEnabled = enabled) } }
                            if (enabled) withRangingPermission(apply) else apply()
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = SentinelColors.PitchBlack,
                            checkedTrackColor = SentinelColors.FixedAlprCyan
                        )
                    )
                }

                if (Edition.HAS_R8_BRIDGE) {
                    // Uniden R8 / R8w BLE Bridge
                    val r8Pill = HudStatusText.r8Pill(settings.unidenR8Enabled, hudState.unidenR8Status)
                    val r8Connected = r8Pill.level == PillLevel.OK
                    val r8Active = settings.unidenR8Enabled && r8Pill.level != PillLevel.OFF
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Uniden R8 / R8w BLE Bridge",
                                    style = SentinelTextStyles.TelemetryMono,
                                    color = SentinelColors.TextPrimary
                                )
                                StatusBadge(
                                    text = hudState.unidenR8Status.uppercase(),
                                    color = when {
                                        r8Connected -> SentinelColors.ArmedGreen
                                        r8Active -> SentinelColors.RadarBandMagenta
                                        else -> SentinelColors.TextMuted
                                    },
                                    bg = when {
                                        r8Connected -> SentinelColors.ArmedGreenDim
                                        r8Active -> SentinelColors.RadarBandMagentaDim
                                        else -> SentinelColors.ElevatedCard
                                    }
                                )
                            }
                            Text(
                                text = "Pair your R8@XX detector in Android Bluetooth settings to fuse live Ka/K/Laser arrows into ${Edition.APP_NAME}'s HUD. Radar audio stays on the R8 to prevent double-beeps.",
                                style = SentinelTextStyles.TelemetryMonoSmall,
                                color = SentinelColors.TextMuted
                            )
                        }
                        Switch(
                            checked = settings.unidenR8Enabled,
                            onCheckedChange = { enabled ->
                                onUpdateSettings { it.copy(unidenR8Enabled = enabled) }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = SentinelColors.PitchBlack,
                                checkedTrackColor = SentinelColors.RadarBandMagenta
                            )
                        )
                    }

                    if (settings.unidenR8Enabled) {
                        SettingSwitchRow(
                            title = "Send Mute to R8 (experimental)",
                            subtitle = "Tapping Mute on an R8 alert also mutes it on the R8. ${Edition.SHORT_NAME} only ever sends Mute: " +
                                "it never unmutes the R8 or overrides its own mute, auto-mute or Quiet Ride, and sends " +
                                "nothing when unsure. The command is untested on most firmware: turn on the Drive Log first.",
                            checked = settings.r8HardwareMuteEnabled,
                            onCheckedChange = { enabled -> onUpdateSettings { it.copy(r8HardwareMuteEnabled = enabled) } }
                        )
                        if (settings.r8HardwareMuteEnabled) {
                            SettingSwitchRow(
                                title = "Master Mute also mutes current R8 alert",
                                subtitle = "Switching Master Mute on mutes the alert the R8 is sounding, once. Switching it off sends nothing.",
                                checked = settings.r8MuteWithMasterMute,
                                onCheckedChange = { enabled -> onUpdateSettings { it.copy(r8MuteWithMasterMute = enabled) } }
                            )
                            SettingSwitchRow(
                                title = "Auto-mute locked-out R8 alerts",
                                subtitle = "R8 alerts inside a ${Edition.SHORT_NAME} lockout (same band and frequency) are muted on the R8. Never Laser.",
                                checked = settings.r8AutoMuteLockedOut,
                                onCheckedChange = { enabled -> onUpdateSettings { it.copy(r8AutoMuteLockedOut = enabled) } }
                            )
                        }
                        hudState.r8MuteStatus?.let { status ->
                            Text(
                                text = status,
                                style = SentinelTextStyles.TelemetryMonoSmall,
                                color = SentinelColors.RouterAmber
                            )
                        }
                    }
                }
            }
        }

        // 3c. Field diagnostics: ground truth for what patrol cars actually broadcast
        if (Edition.HAS_RF_DIAGNOSTICS) {
            item {
                SectionCard(title = "FIELD DIAGNOSTICS") {
                    SettingSwitchRow(
                        title = "Drive Log (CSV)",
                        subtitle = "Records every BLE / Wi-Fi observation with GPS, plus crowd/SABRE status, to a local file. Off by default; uses storage.",
                        checked = settings.driveLogEnabled,
                        onCheckedChange = { enabled -> onUpdateSettings { it.copy(driveLogEnabled = enabled) } }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            val file = SentinelServiceController.latestDriveLog(context)
                            if (file == null) {
                                Toast.makeText(context, "No drive log yet: enable it and drive.", Toast.LENGTH_LONG).show()
                            } else {
                                runCatching { shareExportFile(context, file, "text/csv", "${Edition.APP_NAME} drive log ${file.name}") }
                                    .onFailure { Toast.makeText(context, "Share failed: ${it.message}", Toast.LENGTH_LONG).show() }
                            }
                        }) {
                            Text("SHARE DRIVE LOG", style = SentinelTextStyles.PillLabel)
                        }
                        OutlinedButton(onClick = { captureAndShareRawRf(context, scope) }) {
                            Text("CAPTURE RAW RF", style = SentinelTextStyles.PillLabel)
                        }
                    }
                    var driveLogBytes by remember { mutableStateOf(0L) }
                    var confirmDeleteDriveLogs by remember { mutableStateOf(false) }
                    LaunchedEffect(resumeTick) {
                        driveLogBytes = withContext(Dispatchers.IO) { SentinelServiceController.driveLogBytes(context) }
                    }
                    if (confirmDeleteDriveLogs) {
                        // Drive logs are field evidence that cannot be recreated: one tap no longer deletes them.
                        ConfirmDeleteDialog(
                            title = "Delete Drive Logs?",
                            message = "This permanently deletes every drive log on this phone " +
                                "(${String.format(java.util.Locale.US, "%.1f", driveLogBytes / (1024.0 * 1024.0))} MB). Share any you need first.",
                            onConfirm = {
                                confirmDeleteDriveLogs = false
                                scope.launch {
                                    val removed = runCatching { SentinelServiceController.deleteDriveLogs(context) }.getOrDefault(0)
                                    driveLogBytes = withContext(Dispatchers.IO) { SentinelServiceController.driveLogBytes(context) }
                                    Toast.makeText(context, "Deleted $removed drive log file(s)", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onDismiss = { confirmDeleteDriveLogs = false }
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            enabled = driveLogBytes > 0L,
                            onClick = { confirmDeleteDriveLogs = true }
                        ) {
                            Text("DELETE DRIVE LOGS", style = SentinelTextStyles.PillLabel)
                        }
                        Text(
                            text = "${String.format(java.util.Locale.US, "%.1f", driveLogBytes / (1024.0 * 1024.0))} MB on this phone. Kept: newest 14 days, 200 MB at most.",
                            style = SentinelTextStyles.TelemetryMonoSmall,
                            color = SentinelColors.TextMuted
                        )
                    }
                    Text(
                        text = "CAPTURE RAW RF saves the last 45 s of every BLE packet (MAC, name, UUIDs, manufacturer bytes) and Wi-Fi result (BSSID, SSID, frequency, vendor IEs). Tap it within about 30 s of passing a patrol car.",
                        style = SentinelTextStyles.TelemetryMonoSmall,
                        color = SentinelColors.TextMuted
                    )
                }
            }
        }

        // 4. Custom Signature Manager Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (Edition.TRACKS_CARRIED_DEVICES) "RF SIGNATURE CATALOG" else "WHAT IT LISTENS FOR",
                        style = SentinelTextStyles.TelemetryMono.copy(fontSize = 14.sp),
                        color = SentinelColors.TextPrimary
                    )
                    Text(
                        text = (if (Edition.HAS_CUSTOM_RULES) "${userOnlyRules.size} custom • " else "") + "${mergedBuiltIn.size} built-in rules",
                        style = SentinelTextStyles.TelemetryMonoSmall,
                        color = SentinelColors.TextMuted
                    )
                }
                if (Edition.HAS_CUSTOM_RULES) Button(
                    onClick = { showAddRuleDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SentinelColors.FixedAlprCyan,
                        contentColor = SentinelColors.PitchBlack
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("ADD RULE", style = SentinelTextStyles.PillLabel)
                }
            }
        }

        if (!Edition.TRACKS_CARRIED_DEVICES) item {
            Text(
                text = "These are fitted to vehicles and roadside cameras. Equipment recognized as something an officer may be " +
                    "carrying is not listed, placed on the map or saved: it only gives a short \"Police activity nearby\" notice for the " +
                    "general area, and only while you are driving. Switching a rule off switches off its notice too.",
                style = SentinelTextStyles.TelemetryMonoSmall,
                color = SentinelColors.TextSecondary
            )
        }

        // Custom rules first
        items(userOnlyRules, key = { "custom_${it.id}" }) { rule ->
            SignatureRuleRow(
                rule = rule,
                canDelete = true,
                onToggleEnabled = { enabled ->
                    scope.launch {
                        SentinelApp.repository.saveCustomSignature(rule.copy(enabled = enabled))
                    }
                },
                onDelete = { rulePendingDelete = rule }
            )
        }

        // Built-in rules
        items(mergedBuiltIn, key = { "builtin_${it.id}" }) { rule ->
            SignatureRuleRow(
                rule = rule,
                canDelete = false,
                onToggleEnabled = { enabled ->
                    scope.launch {
                        SentinelApp.repository.setBuiltInRuleEnabled(rule.id, enabled)
                    }
                },
                onDelete = {}
            )
        }

        if (Edition.PRIVACY_POLICY_URL.isNotEmpty()) item { AboutAndPrivacySection() }
    }

    rulePendingDelete?.let { rule ->
        ConfirmDeleteDialog(
            title = "Delete Custom Rule?",
            message = "\"${rule.label}\" will stop matching. This cannot be undone; switch it off instead to keep it.",
            onConfirm = {
                rulePendingDelete = null
                scope.launch { SentinelApp.repository.deleteCustomSignature(rule.id) }
            },
            onDismiss = { rulePendingDelete = null }
        )
    }

    if (showAddRuleDialog) {
        AddCustomSignatureDialog(
            onDismiss = { showAddRuleDialog = false },
            onSave = { newRule ->
                showAddRuleDialog = false
                scope.launch {
                    SentinelApp.repository.saveCustomSignature(newRule)
                }
            }
        )
    }
}

@Composable
private fun ConfirmDeleteDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SentinelColors.ElevatedCard,
        title = { Text(title, color = SentinelColors.TextPrimary) },
        text = { Text(message, color = SentinelColors.TextSecondary) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("DELETE", color = SentinelColors.PatrolCrimson) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("CANCEL", color = SentinelColors.TextMuted) }
        }
    )
}

/**
 * Start scanning when the car's Bluetooth connects, stop after it disconnects, stop after parking.
 * Each part is off until turned on; the two Bluetooth ones need the car device picked first.
 */
@Composable
private fun CarAutomationSection(
    settings: SentinelSettings,
    onUpdateSettings: ((SentinelSettings) -> SentinelSettings) -> Unit
) {
    val context = LocalContext.current
    var showPicker by remember { mutableStateOf(false) }
    // Turning a Bluetooth automation on with no car picked opens the picker, then applies it.
    var afterPick by remember { mutableStateOf<((SentinelSettings) -> SentinelSettings)?>(null) }
    val hasCar = settings.carDeviceAddress.isNotBlank()
    val withPairedDevices = rememberPermissionGate(
        Manifest.permission.BLUETOOTH_CONNECT, sinceSdk = Build.VERSION_CODES.S,
        denied = "Choosing your car needs the Nearby devices permission."
    )
    val openPicker = { withPairedDevices { showPicker = true } }

    if (showPicker) {
        CarDevicePickerDialog(
            devices = remember { pairedBluetoothDevices(context) },
            selectedAddress = settings.carDeviceAddress,
            onPick = { device ->
                showPicker = false
                val then = afterPick
                afterPick = null
                onUpdateSettings { current ->
                    val picked = if (device == null) {
                        current.copy(carDeviceAddress = "", carDeviceName = "", autoStartOnCarConnect = false, autoStopOnCarDisconnect = false)
                    } else {
                        current.copy(carDeviceAddress = device.address, carDeviceName = device.name)
                    }
                    if (device != null && then != null) then(picked) else picked
                }
            },
            onDismiss = {
                showPicker = false
                afterPick = null
            }
        )
    }

    SectionCard(title = "CAR AUTOMATION") {
        Text(
            text = if (Edition.STARTS_IN_BACKGROUND) {
                "Optional. ${Edition.SHORT_NAME} can start itself when your phone connects to the car's Bluetooth and stop " +
                    "when you leave. Turn on the Spoken Readiness Check to hear that it started."
            } else {
                "Optional. ${Edition.SHORT_NAME} can remind you to start when your phone connects to the car's Bluetooth, and " +
                    "stop when you leave. A scan never starts by itself."
            },
            style = SentinelTextStyles.TelemetryMonoSmall,
            color = SentinelColors.TextMuted
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Car Bluetooth", style = SentinelTextStyles.TelemetryMono, color = SentinelColors.TextPrimary)
                Text(
                    text = if (hasCar) settings.carDeviceName.ifBlank { settings.carDeviceAddress } else "Not set",
                    style = SentinelTextStyles.TelemetryMonoSmall,
                    color = if (hasCar) SentinelColors.FixedAlprCyan else SentinelColors.TextMuted
                )
            }
            OutlinedButton(onClick = openPicker, shape = RoundedCornerShape(10.dp)) {
                Text(if (hasCar) "CHANGE" else "CHOOSE", style = SentinelTextStyles.PillLabel, color = SentinelColors.TextPrimary)
            }
        }
        SettingSwitchRow(
            title = if (Edition.STARTS_IN_BACKGROUND) "Start When Car Connects" else "Remind Me When Car Connects",
            subtitle = if (Edition.STARTS_IN_BACKGROUND) {
                "Starts scanning when the phone connects to the car's Bluetooth. If Android blocks a " +
                    "background start, a notification starts it with one tap."
            } else {
                "Shows a notification when the phone connects to the car's Bluetooth. Tap it to start scanning."
            },
            checked = hasCar && settings.autoStartOnCarConnect,
            onCheckedChange = { on ->
                val change: (SentinelSettings) -> SentinelSettings = { it.copy(autoStartOnCarConnect = on) }
                if (on && !hasCar) {
                    afterPick = change
                    openPicker()
                } else {
                    onUpdateSettings(change)
                }
            }
        )
        SettingSwitchRow(
            title = "Stop When Car Disconnects",
            subtitle = "Stops scanning 2 minutes after the car's Bluetooth disconnects, unless it reconnects first.",
            checked = hasCar && settings.autoStopOnCarDisconnect,
            onCheckedChange = { on ->
                val change: (SentinelSettings) -> SentinelSettings = { it.copy(autoStopOnCarDisconnect = on) }
                if (on && !hasCar) {
                    afterPick = change
                    openPicker()
                } else {
                    onUpdateSettings(change)
                }
            }
        )
        Text(
            text = "Stop When Parked",
            style = SentinelTextStyles.TelemetryMonoSmall,
            color = SentinelColors.TextMuted
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val limit = Edition.IDLE_STOP_MINUTES
            val choices = if (limit == 0) ParkedTimer.MINUTE_CHOICES else ParkedTimer.MINUTE_CHOICES.filter { it in 1..limit }
            // With a limit, "off" and anything longer mean the limit.
            val current = settings.autoStopParkedMinutes.let { if (limit > 0 && it !in 1..limit) limit else it }
            choices.forEach { minutes ->
                AudioModeChip(
                    label = if (minutes == 0) "OFF" else "$minutes MIN",
                    selected = current == minutes,
                    onClick = { onUpdateSettings { it.copy(autoStopParkedMinutes = minutes) } },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Text(
            text = "Parked means GPS below 3 mph for the whole time. It never stops while the car's Bluetooth is " +
                "connected (engine on, so that's traffic). Without a car picked, a long standstill in traffic " +
                "counts as parked." +
                if (Edition.IDLE_STOP_MINUTES > 0) " A scan always ends after ${Edition.IDLE_STOP_MINUTES} minutes without driving." else "",
            style = SentinelTextStyles.TelemetryMonoSmall,
            color = SentinelColors.TextMuted
        )
    }
}

@Composable
private fun DisplaySection(
    settings: SentinelSettings,
    onUpdateSettings: ((SentinelSettings) -> SentinelSettings) -> Unit
) {
    SectionCard(title = "DISPLAY") {
        Text(
            text = "Night Mode",
            style = SentinelTextStyles.TelemetryMonoSmall,
            color = SentinelColors.TextMuted
        )
        Text(
            text = "Dims the HUD and turns its whites amber, so it doesn't glare or light up the cabin. " +
                "AUTO: sunset to sunrise where the car is (7 PM to 7 AM before the first GPS fix).",
            style = SentinelTextStyles.TelemetryMonoSmall,
            color = SentinelColors.TextDim
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("OFF" to NightMode.OFF, "AUTO" to NightMode.AUTO, "ALWAYS" to NightMode.ALWAYS)
                .forEach { (label, mode) ->
                    AudioModeChip(
                        label = label,
                        selected = settings.nightMode == mode,
                        onClick = { onUpdateSettings { it.copy(nightMode = mode) } },
                        modifier = Modifier.weight(1f)
                    )
                }
        }
        SettingSwitchRow(
            title = "Burn-In Shift",
            subtitle = "While scanning, the HUD moves a few pixels each minute in a slow loop, so the OLED screen " +
                "doesn't keep a ghost of the pills and rings after long drives.",
            checked = settings.burnInShiftEnabled,
            onCheckedChange = { on -> onUpdateSettings { it.copy(burnInShiftEnabled = on) } }
        )
        SettingSwitchRow(
            title = "Alert Brightness Boost",
            subtitle = "A strong alert (high confidence${if (Edition.HAS_R8_BRIDGE) ", or any R8 alert" else ""}) turns the screen to full brightness until " +
                "10 s after it clears. At night it only lifts the night dimming.",
            checked = settings.alertBrightnessBoost,
            onCheckedChange = { on -> onUpdateSettings { it.copy(alertBrightnessBoost = on) } }
        )
    }
}

@Composable
private fun StatusBarAndWatchSection(
    settings: SentinelSettings,
    onUpdateSettings: ((SentinelSettings) -> SentinelSettings) -> Unit,
    resumeTick: Int
) {
    val context = LocalContext.current
    val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA
    // Re-read on resume: the driver may have just allowed Live Updates in system settings.
    val promotionAllowed = remember(resumeTick) {
        !supported || runCatching {
            context.getSystemService(android.app.NotificationManager::class.java)?.canPostPromotedNotifications() ?: true
        }.getOrDefault(true)
    }
    SectionCard(title = if (Edition.HAS_LIVE_UPDATE_CHIP) "STATUS BAR & WATCH" else "WATCH") {
        if (Edition.HAS_LIVE_UPDATE_CHIP) {
            SettingSwitchRow(
                title = "Live Update Chip",
                subtitle = if (supported) {
                    "While an alert is live, a chip next to the clock shows its distance or type (\"0.4 mi\", " +
                        "\"PATROL\"), even over other apps."
                } else {
                    "Needs Android 16 or newer."
                },
                checked = supported && settings.liveUpdateChipEnabled,
                onCheckedChange = { on -> if (supported) onUpdateSettings { it.copy(liveUpdateChipEnabled = on) } }
            )
            if (supported && settings.liveUpdateChipEnabled && !promotionAllowed) {
                OutlinedButton(
                    onClick = {
                        val intent = android.content.Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { context.startActivity(intent) }.onFailure { openAppSettings(context) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("LIVE UPDATES ARE OFF FOR ${Edition.SHORT_NAME.uppercase(java.util.Locale.US)} • ALLOW", style = SentinelTextStyles.PillLabel, color = SentinelColors.RouterAmber)
                }
            }
        }
        SettingSwitchRow(
            title = "Watch Buzz",
            subtitle = "Strong patrol alerts also post a short vibrating notification (no sound), which a paired " +
                "Wear OS watch mirrors. Once per encounter. The phone may vibrate too.",
            checked = settings.watchBuzzEnabled,
            onCheckedChange = { on -> onUpdateSettings { it.copy(watchBuzzEnabled = on) } }
        )
    }
}

/**
 * Runs an action that needs [permission], asking for it first when it is missing. The action runs
 * only if the permission is granted; otherwise [denied] says why nothing happened.
 */
@Composable
private fun rememberPermissionGate(permission: String, sinceSdk: Int, denied: String): (() -> Unit) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val action = pending
        pending = null
        if (granted) action?.invoke() else Toast.makeText(context, denied, Toast.LENGTH_LONG).show()
    }
    return { action ->
        if (Build.VERSION.SDK_INT < sinceSdk ||
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        ) {
            action()
        } else {
            pending = action
            launcher.launch(permission)
        }
    }
}

private data class PairedDevice(val address: String, val name: String, val isCarAudio: Boolean)

/** Paired Bluetooth devices, car audio first; null without the Nearby devices permission or Bluetooth. */
@SuppressLint("MissingPermission")
private fun pairedBluetoothDevices(context: Context): List<PairedDevice>? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
    ) return null
    val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return null
    return runCatching {
        adapter.bondedDevices.orEmpty().map { d ->
            val cls = runCatching { d.bluetoothClass?.deviceClass }.getOrNull()
            PairedDevice(
                address = d.address,
                name = runCatching { d.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: d.address,
                isCarAudio = cls == BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO || cls == BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE
            )
        }.sortedWith(compareByDescending<PairedDevice> { it.isCarAudio }.thenBy { it.name.lowercase(java.util.Locale.US) })
    }.getOrNull()
}

@Composable
private fun CarDevicePickerDialog(
    devices: List<PairedDevice>?,
    selectedAddress: String,
    onPick: (PairedDevice?) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose your car") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                when {
                    devices == null -> Text(
                        "${Edition.APP_NAME} needs the Nearby devices permission and Bluetooth on to list paired devices.",
                        style = SentinelTextStyles.TelemetryMonoSmall
                    )
                    devices.isEmpty() -> Text(
                        "No paired devices. Pair the phone with your car first (Settings > Connected devices).",
                        style = SentinelTextStyles.TelemetryMonoSmall
                    )
                    else -> devices.forEach { device ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onPick(device) }
                                .background(
                                    if (device.address.equals(selectedAddress, ignoreCase = true)) SentinelColors.FixedAlprCyanDim
                                    else SentinelColors.PitchBlack.copy(alpha = 0f)
                                )
                                .padding(horizontal = 10.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(device.name, style = SentinelTextStyles.TelemetryMono, modifier = Modifier.weight(1f))
                            if (device.isCarAudio) {
                                Text("CAR AUDIO", style = SentinelTextStyles.PillLabel, color = SentinelColors.FixedAlprCyan)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("CANCEL") } },
        dismissButton = if (selectedAddress.isNotBlank()) {
            { TextButton(onClick = { onPick(null) }) { Text("CLEAR") } }
        } else {
            null
        }
    )
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = SentinelColors.SurfaceDark,
        border = BorderStroke(1.dp, SentinelColors.BorderSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = SentinelTextStyles.PillLabel,
                color = SentinelColors.FixedAlprCyan
            )
            content()
        }
    }
}

@Composable
private fun PermissionStatusRow(label: String, granted: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            style = SentinelTextStyles.TelemetryMonoSmall,
            color = SentinelColors.TextSecondary
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = if (granted) SentinelColors.ArmedGreen else SentinelColors.PatrolCrimson,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (granted) "GRANTED" else "MISSING",
                style = SentinelTextStyles.PillLabel,
                color = if (granted) SentinelColors.ArmedGreen else SentinelColors.PatrolCrimson
            )
        }
    }
}

@Composable
private fun AudioModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) SentinelColors.FixedAlprCyanDim else SentinelColors.ElevatedCard,
        border = BorderStroke(
            1.dp,
            if (selected) SentinelColors.FixedAlprCyan else SentinelColors.BorderSubtle
        )
    ) {
        Box(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = SentinelTextStyles.PillLabel.copy(fontSize = 9.sp),
                color = if (selected) SentinelColors.FixedAlprCyan else SentinelColors.TextMuted,
                maxLines = 1
            )
        }
    }
}

private fun roundTo500(v: Float): Int = ((v / 500f).roundToInt() * 500)

/**
 * Optional adsb.lol API key. Masked while typing and never echoed back once saved; it is stored
 * in the repository's separate no-backup prefs (see SentinelRepository) and never exported.
 */
@Composable
private fun AdsbApiKeyField(savedKey: String, enabled: Boolean, onSave: (String) -> Unit) {
    var draft by remember { mutableStateOf("") }
    val hasSaved = savedKey.isNotBlank()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            label = { Text(if (hasSaved) "adsb.lol API Key (saved)" else "adsb.lol API Key (optional)") },
            placeholder = { Text(if (hasSaved) "••••••••••••" else "Paste key") },
            singleLine = true,
            enabled = enabled,
            visualTransformation = PasswordVisualTransformation(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = SentinelColors.AviationViolet,
                unfocusedBorderColor = SentinelColors.BorderActive,
                focusedTextColor = SentinelColors.TextPrimary,
                unfocusedTextColor = SentinelColors.TextPrimary,
                focusedLabelColor = SentinelColors.AviationViolet,
                unfocusedLabelColor = SentinelColors.TextMuted
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = { onSave(draft); draft = "" },
                enabled = enabled && draft.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SentinelColors.AviationViolet,
                    contentColor = SentinelColors.PitchBlack
                )
            ) { Text("SAVE KEY", style = SentinelTextStyles.PillLabel) }
            OutlinedButton(
                onClick = { onSave(""); draft = "" },
                // A saved key can be removed with ADS-B switched off too.
                enabled = hasSaved || (enabled && draft.isNotEmpty())
            ) { Text("CLEAR", style = SentinelTextStyles.PillLabel) }
        }
        Text(
            text = "Without a key, adsb.lol allows roughly 500 requests a day (about 4 hours of driving)" +
                (if (Edition.HAS_AIRCRAFT_FALLBACK) "; ${Edition.APP_NAME} then falls back to airplanes.live automatically. "
                else ". After that, aircraft alerts pause. ") +
                "The key stays on this phone, " +
                "outside backups and exports.",
            style = SentinelTextStyles.TelemetryMonoSmall,
            color = SentinelColors.TextMuted
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean = true,
    format: ((Float) -> String)? = null,
    onValueChange: (Float) -> Unit
) {
    // Dragging updates local state only; the setting is written once when the drag ends
    // (it used to write SharedPreferences on every drag frame).
    var dragValue by remember { mutableFloatStateOf(value) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(value, dragging) { if (!dragging) dragValue = value }
    val shownText = if (dragging && format != null) format(dragValue) else valueText
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                style = SentinelTextStyles.TelemetryMonoSmall,
                color = if (enabled) SentinelColors.TextSecondary else SentinelColors.TextDim
            )
            Text(
                text = shownText,
                style = SentinelTextStyles.TelemetryMonoSmall,
                color = if (enabled) SentinelColors.FixedAlprCyan else SentinelColors.TextDim
            )
        }
        Slider(
            value = dragValue.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = {
                dragging = true
                dragValue = it
            },
            onValueChangeFinished = {
                dragging = false
                onValueChange(dragValue)
            },
            valueRange = valueRange,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = SentinelColors.FixedAlprCyan,
                activeTrackColor = SentinelColors.FixedAlprCyan,
                inactiveTrackColor = SentinelColors.BorderSubtle
            )
        )
    }
}

@Composable
private fun SignatureRuleRow(
    rule: SignatureRule,
    canDelete: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val accent = rule.category.accentColor()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = SentinelColors.ElevatedCard,
        border = BorderStroke(1.dp, SentinelColors.BorderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = rule.label,
                        style = SentinelTextStyles.TelemetryMono,
                        color = if (rule.enabled) SentinelColors.TextPrimary else SentinelColors.TextDim,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    StatusBadge(
                        text = if (rule.isCustom) "CUSTOM" else rule.category.shortLabel(),
                        color = accent,
                        bg = accent.copy(alpha = 0.16f)
                    )
                }
                val summary = if (!Edition.HAS_RF_DIAGNOSTICS && !rule.isCustom) rule.vendor else buildList {
                    if (rule.ouiPrefixes.isNotEmpty()) add("OUI: ${rule.ouiPrefixes.take(2).joinToString(",")}")
                    if (!rule.ssidOrNameRegex.isNullOrBlank()) add("Regex: ${rule.ssidOrNameRegex}")
                    if (rule.bleServiceUuids.isNotEmpty()) add("UUID: ${rule.bleServiceUuids.first().take(8)}")
                    if (rule.bleManufacturerIds.isNotEmpty()) add("MFG: ${rule.bleManufacturerIds.joinToString(",") { "0x%04X".format(it) }}")
                    add(rule.baseConfidence.name)
                }.joinToString(" • ").ifBlank { rule.vendor }

                Text(
                    text = summary,
                    style = SentinelTextStyles.TelemetryMonoSmall,
                    color = SentinelColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                // A custom rule saved before the nested-repetition check existed is not run (its
                // name pattern is skipped); say so instead of letting it silently match nothing.
                val unsafeRegex = remember(rule.ssidOrNameRegex, rule.isCustom) {
                    rule.isCustom && rule.ssidOrNameRegex?.let { SignatureMatcher.hasNestedUnboundedRepetition(it) } == true
                }
                if (unsafeRegex) {
                    Text(
                        text = "Name pattern not used: nested repetition can freeze scanning. Delete and re-add it simplified.",
                        style = SentinelTextStyles.TelemetryMonoSmall,
                        color = SentinelColors.PatrolCrimson
                    )
                }
            }

            if (canDelete) {
                IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = "Delete custom rule",
                        tint = SentinelColors.PatrolCrimson,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Switch(
                checked = rule.enabled,
                onCheckedChange = onToggleEnabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = SentinelColors.PitchBlack,
                    checkedTrackColor = accent
                )
            )
        }
    }
}

@Composable
private fun AddCustomSignatureDialog(
    onDismiss: () -> Unit,
    onSave: (SignatureRule) -> Unit
) {
    var label by remember { mutableStateOf("") }
    var vendor by remember { mutableStateOf("Custom") }
    var ouiInput by remember { mutableStateOf("") }
    var regexInput by remember { mutableStateOf("") }
    var uuidInput by remember { mutableStateOf("") }
    var mfgInput by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(ThreatCategory.CUSTOM) }
    var confidence by remember { mutableStateOf(ConfidenceLevel.MEDIUM) }
    var sources by remember { mutableStateOf(setOf(SignalSource.BLE, SignalSource.WIFI)) }

    val ouiParsed = remember(ouiInput) { splitInput(ouiInput).map { it to SignatureMatcher.normalizeOuiPrefix(it) } }
    val ouiError = ouiParsed.firstOrNull { it.second == null }?.let { "\"${it.first}\" is not a 6, 7 or 9 hex-digit MAC prefix" }
    val regexError = remember(regexInput) { regexInput.trim().takeIf { it.isNotEmpty() }?.let { SignatureMatcher.validateRegex(it) } }
    val uuidParsed = remember(uuidInput) { splitInput(uuidInput) }
    val uuidError = uuidParsed.firstOrNull { !isValidUuid(it) }?.let { "\"$it\" is not a 16-bit, 32-bit or 128-bit UUID" }
    val mfgParsed = remember(mfgInput) { splitInput(mfgInput).map { it to SentinelRepository.parseIntFlexible(it) } }
    val mfgError = mfgParsed.firstOrNull { it.second == null || it.second!! !in 0..0xFFFF }
        ?.let { "\"${it.first}\" is not a company ID (e.g. 0x034D)" }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = SentinelColors.FixedAlprCyan,
        unfocusedBorderColor = SentinelColors.BorderActive,
        focusedTextColor = SentinelColors.TextPrimary,
        unfocusedTextColor = SentinelColors.TextPrimary,
        focusedLabelColor = SentinelColors.FixedAlprCyan,
        unfocusedLabelColor = SentinelColors.TextMuted
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SentinelColors.ElevatedCard,
        title = {
            Text(
                text = "Add Custom RF Signature",
                style = SentinelTextStyles.TelemetryMono.copy(fontSize = 16.sp),
                color = SentinelColors.TextPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Rule Name (e.g. Local Patrol Unit)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = vendor,
                    onValueChange = { vendor = it },
                    label = { Text("Vendor / Agency") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = ouiInput,
                    onValueChange = { ouiInput = it },
                    label = { Text("MAC OUIs (comma sep, e.g. 00:30:44)") },
                    singleLine = true,
                    isError = ouiError != null,
                    supportingText = ouiError?.let { { Text(it) } },
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = regexInput,
                    onValueChange = { regexInput = it },
                    label = { Text("SSID / BLE Name Regex") },
                    singleLine = true,
                    isError = regexError != null,
                    supportingText = regexError?.let { { Text(it, maxLines = 2) } },
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = uuidInput,
                    onValueChange = { uuidInput = it },
                    label = { Text("BLE Service UUIDs (optional)") },
                    singleLine = true,
                    isError = uuidError != null,
                    supportingText = uuidError?.let { { Text(it) } },
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = mfgInput,
                    onValueChange = { mfgInput = it },
                    label = { Text("BLE Manufacturer IDs (optional, e.g. 0x034D)") },
                    singleLine = true,
                    isError = mfgError != null,
                    supportingText = mfgError?.let { { Text(it) } },
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Confidence",
                    style = SentinelTextStyles.PillLabel,
                    color = SentinelColors.TextMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(ConfidenceLevel.LOW, ConfidenceLevel.MEDIUM, ConfidenceLevel.HIGH).forEach { level ->
                        ChoiceChip(
                            label = level.name,
                            selected = confidence == level,
                            color = level.accentColor(),
                            onClick = { confidence = level },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text(
                    text = "Radios",
                    style = SentinelTextStyles.PillLabel,
                    color = SentinelColors.TextMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        setOf(SignalSource.BLE) to "BLE",
                        setOf(SignalSource.WIFI) to "WI-FI",
                        setOf(SignalSource.BLE, SignalSource.WIFI) to "BOTH"
                    ).forEach { (set, name) ->
                        ChoiceChip(
                            label = name,
                            selected = sources == set,
                            color = SentinelColors.FixedAlprCyan,
                            onClick = { sources = set },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text(
                    text = "Category",
                    style = SentinelTextStyles.PillLabel,
                    color = SentinelColors.TextMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        ThreatCategory.MOBILE_PATROL_BLE to "BLE",
                        ThreatCategory.MOBILE_PATROL_ROUTER to "ROUTER",
                        ThreatCategory.FIXED_ALPR to "ALPR",
                        ThreatCategory.CUSTOM to "CUSTOM"
                    ).forEach { (cat, short) ->
                        val selected = selectedCategory == cat
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedCategory = cat },
                            shape = RoundedCornerShape(6.dp),
                            color = if (selected) cat.accentColor().copy(alpha = 0.25f) else SentinelColors.SurfaceDark,
                            border = BorderStroke(
                                1.dp,
                                if (selected) cat.accentColor() else SentinelColors.BorderSubtle
                            )
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = short,
                                    style = SentinelTextStyles.PillLabel.copy(fontSize = 9.sp),
                                    color = if (selected) cat.accentColor() else SentinelColors.TextMuted
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val noErrors = ouiError == null && regexError == null && uuidError == null && mfgError == null
            val canSave = label.isNotBlank() && noErrors &&
                (ouiParsed.isNotEmpty() || regexInput.isNotBlank() || uuidParsed.isNotEmpty() || mfgParsed.isNotEmpty())
            TextButton(
                enabled = canSave,
                onClick = {
                    val ouis = ouiParsed.mapNotNull { it.second }.map { hex -> hex.chunked(2).joinToString(":") }
                    val uuids = uuidParsed.map { it.removePrefix("0x").removePrefix("0X").uppercase() }
                    val mfgIds = mfgParsed.mapNotNull { it.second }
                    onSave(
                        SignatureRule(
                            id = "custom-${UUID.randomUUID().toString().take(8)}",
                            label = label.trim(),
                            vendor = vendor.trim().ifBlank { "Custom" },
                            category = selectedCategory,
                            baseConfidence = confidence,
                            ouiPrefixes = ouis,
                            ssidOrNameRegex = regexInput.trim().ifBlank { null },
                            bleServiceUuids = uuids,
                            bleManufacturerIds = mfgIds,
                            allowedSources = sources,
                            isCustom = true,
                            enabled = true
                        )
                    )
                }
            ) {
                Text(
                    "SAVE",
                    color = if (canSave) SentinelColors.FixedAlprCyan else SentinelColors.TextDim
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", color = SentinelColors.TextMuted)
            }
        }
    )
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = SentinelTextStyles.TelemetryMono, color = SentinelColors.TextPrimary)
            Text(text = subtitle, style = SentinelTextStyles.TelemetryMonoSmall, color = SentinelColors.TextMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = SentinelColors.PitchBlack,
                checkedTrackColor = SentinelColors.FixedAlprCyan
            )
        )
    }
}

@Composable
private fun ChoiceChip(
    label: String,
    selected: Boolean,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(6.dp),
        color = if (selected) color.copy(alpha = 0.25f) else SentinelColors.SurfaceDark,
        border = BorderStroke(1.dp, if (selected) color else SentinelColors.BorderSubtle)
    ) {
        Box(modifier = Modifier.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = SentinelTextStyles.PillLabel.copy(fontSize = 9.sp),
                color = if (selected) color else SentinelColors.TextMuted
            )
        }
    }
}

private fun splitInput(raw: String): List<String> =
    raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }

private val UUID_16_32 = Regex("^(0x)?[0-9A-Fa-f]{4}([0-9A-Fa-f]{4})?$")
private val UUID_128 = Regex("^[0-9A-Fa-f]{8}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{12}$")

private fun isValidUuid(raw: String): Boolean = UUID_16_32.matches(raw) || UUID_128.matches(raw)

private fun openOverlayPermissionSettings(context: Context) {
    val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }.onFailure {
        // Some OEM builds reject the package-scoped form: fall back to the full list.
        runCatching {
            context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

private fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}

private fun hasBluetoothPermissions(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
            (!Edition.ASKS_ALL_PERMISSIONS_AT_START ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED)
    } else {
        true
    }
}


@Composable
private fun HistorySection(
    settings: SentinelSettings,
    onUpdateSettings: ((SentinelSettings) -> SentinelSettings) -> Unit
) {
    SectionCard(title = if (Edition.HAS_R8_BRIDGE) "DRIVE HISTORY & R8 EXTRAS" else "DRIVE HISTORY") {
        SettingSwitchRow(
            title = "Trip Recorder",
            subtitle = "Each scanning session becomes a trip: a light GPS trail (about one point per 50 m) and a " +
                "summary in Logs > TRIPS (time, distance, patrol units, ALPR${if (Edition.HAS_R8_BRIDGE) ", R8 alerts" else ""}). Kept 90 days on this phone.",
            checked = settings.tripRecorderEnabled,
            onCheckedChange = { v -> onUpdateSettings { it.copy(tripRecorderEnabled = v) } }
        )
        SettingSwitchRow(
            title = "Encounter Recap",
            subtitle = "When a patrol unit is gone, a LAST card shows for 90 s: closest distance, how long, when.",
            checked = settings.encounterRecapEnabled,
            onCheckedChange = { v -> onUpdateSettings { it.copy(encounterRecapEnabled = v) } }
        )
        if (Edition.HAS_R8_BRIDGE) {
            SettingSwitchRow(
                title = "R8 Hotspot Memory",
                subtitle = "Remembers R8 alerts. Where Ka or laser went off on 3+ separate drives the same way, a " +
                    "\"Ka HISTORY AHEAD\" card shows within half a mile and it is said once. Needs the R8 link.",
                checked = settings.r8HotspotMemoryEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(r8HotspotMemoryEnabled = v) } }
            )
            SettingSwitchRow(
                title = "R8 + Patrol Confirmation",
                subtitle = "R8 Ka or laser while a patrol radio is live: both cards get CONFIRMED and \"Ka with patrol " +
                    "signal\" is said once. It waits for the phone to be quiet; it never repeats the R8's own callout.",
                checked = settings.r8CorroborationEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(r8CorroborationEnabled = v) } }
            )
            SettingSwitchRow(
                title = "R8 Car Voltage (Experimental)",
                subtitle = "Shows the car's voltage next to the R8 pill if the R8's telemetry spells one out. Its format " +
                    "is unverified: nothing shows unless a plain voltage reading arrives.",
                checked = settings.r8VoltageEnabled,
                onCheckedChange = { v -> onUpdateSettings { it.copy(r8VoltageEnabled = v) } }
            )
        }
        SettingSwitchRow(
            title = "Android Auto Mode",
            subtitle = "While Android Auto is connected: no floating overlay on the phone, and callouts always use " +
                "full wording (distance included), since the HUD is out of sight.",
            checked = settings.androidAutoModeEnabled,
            onCheckedChange = { v -> onUpdateSettings { it.copy(androidAutoModeEnabled = v) } }
        )
        SettingSwitchRow(
            title = "Remember Police Reports",
            subtitle = "Keeps the police reports your crowd plug-in delivered (place, time, type) on this phone for 90 days, " +
                "for the history map and trip summaries. Check that this fits your plugin's terms.",
            checked = settings.crowdReportMemoryEnabled,
            onCheckedChange = { v -> onUpdateSettings { it.copy(crowdReportMemoryEnabled = v) } }
        )
    }
}

@Composable
private fun VoiceSection(
    settings: SentinelSettings,
    onUpdateSettings: ((SentinelSettings) -> SentinelSettings) -> Unit
) {
    val context = LocalContext.current
    // A local speech engine lists the voices and plays the preview, scanning or not.
    var voices by remember { mutableStateOf<List<android.speech.tts.Voice>>(emptyList()) }
    val ttsHolder = remember { arrayOfNulls<android.speech.tts.TextToSpeech>(1) }
    DisposableEffect(Unit) {
        var engine: android.speech.tts.TextToSpeech? = null
        engine = android.speech.tts.TextToSpeech(context.applicationContext) { status ->
            if (status == android.speech.tts.TextToSpeech.SUCCESS) {
                voices = runCatching {
                    engine?.voices.orEmpty()
                        .filter { it.locale.language == "en" && !it.isNetworkConnectionRequired }
                        .filter { !Edition.SPEAKS_OFFLINE_ONLY || OfflineVoice.speaksOffline(it.name, needsNetwork = false) }
                        .sortedWith(compareBy({ it.locale.country != "US" }, { it.name }))
                }.getOrDefault(emptyList())
            }
        }
        ttsHolder[0] = engine
        onDispose {
            runCatching { engine.stop() }
            runCatching { engine.shutdown() }
            ttsHolder[0] = null
        }
    }
    var voiceMenu by remember { mutableStateOf(false) }
    SectionCard(title = "VOICE") {
        Text("Voice", style = SentinelTextStyles.TelemetryMonoSmall, color = SentinelColors.TextMuted)
        Box {
            OutlinedButton(onClick = { voiceMenu = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) {
                Text(
                    settings.ttsVoiceName.ifEmpty { "System default (US English)" },
                    style = SentinelTextStyles.TelemetryMonoSmall,
                    color = SentinelColors.TextPrimary,
                    maxLines = 1
                )
            }
            DropdownMenu(expanded = voiceMenu, onDismissRequest = { voiceMenu = false }) {
                DropdownMenuItem(
                    text = { Text("System default (US English)") },
                    onClick = {
                        voiceMenu = false
                        onUpdateSettings { it.copy(ttsVoiceName = "") }
                    }
                )
                voices.forEach { v ->
                    DropdownMenuItem(
                        text = { Text(v.name + " (" + v.locale.displayCountry + ")") },
                        onClick = {
                            voiceMenu = false
                            onUpdateSettings { it.copy(ttsVoiceName = v.name) }
                        }
                    )
                }
            }
        }
        LabeledSlider(
            label = "Speech Rate",
            valueText = String.format(Locale.US, "%.2fx", settings.speechRate),
            value = settings.speechRate,
            valueRange = 0.7f..1.8f,
            format = { String.format(Locale.US, "%.2fx", it) },
            onValueChange = { v -> onUpdateSettings { it.copy(speechRate = (v * 20).roundToInt() / 20f) } }
        )
        Text("Wording", style = SentinelTextStyles.TelemetryMonoSmall, color = SentinelColors.TextMuted)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("FULL" to VoiceVerbosity.FULL, "BRIEF" to VoiceVerbosity.BRIEF, "NAME ONLY" to VoiceVerbosity.NAME_ONLY)
                .forEach { (label, v) ->
                    AudioModeChip(
                        label = label,
                        selected = settings.voiceVerbosity == v,
                        onClick = { onUpdateSettings { it.copy(voiceVerbosity = v) } },
                        modifier = Modifier.weight(1f)
                    )
                }
        }
        SettingSwitchRow(
            title = "Metric Distances",
            subtitle = "Spoken distances in meters and kilometers (aircraft altitude stays in feet).",
            checked = settings.spokenMetric,
            onCheckedChange = { v -> onUpdateSettings { it.copy(spokenMetric = v) } }
        )
        Text(
            "Sound for (off = HUD only, never sounded)",
            style = SentinelTextStyles.TelemetryMonoSmall,
            color = SentinelColors.TextMuted
        )
        listOf(
            listOf("PATROL BLE" to ThreatCategory.MOBILE_PATROL_BLE, "ROUTERS" to ThreatCategory.MOBILE_PATROL_ROUTER, "ALPR" to ThreatCategory.FIXED_ALPR),
            listOf("REPORTS" to ThreatCategory.CROWD_POLICE, "AIRCRAFT" to ThreatCategory.POLICE_AIRCRAFT) +
                (if (Edition.HAS_CUSTOM_RULES) listOf("CUSTOM" to ThreatCategory.CUSTOM) else emptyList())
        ).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { (label, cat) ->
                    val on = !settings.isSoundOff(cat)
                    AudioModeChip(
                        label = label,
                        selected = on,
                        onClick = {
                            onUpdateSettings {
                                when {
                                    // Aircraft sound has its own switch, off until the driver turns it on.
                                    cat != ThreatCategory.POLICE_AIRCRAFT ->
                                        it.copy(silencedCategories = if (on) it.silencedCategories + cat else it.silencedCategories - cat)
                                    on -> it.copy(aircraftSoundEnabled = false)
                                    else -> it.copy(aircraftSoundEnabled = true, silencedCategories = it.silencedCategories - cat)
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        OutlinedButton(
            onClick = {
                val engine = ttsHolder[0] ?: return@OutlinedButton
                if (Edition.SPEAKS_OFFLINE_ONLY && !OfflineVoice.select(engine, settings.ttsVoiceName)) {
                    Toast.makeText(context, "No English voice is installed on this phone", Toast.LENGTH_LONG).show()
                    return@OutlinedButton
                }
                runCatching {
                    if (!Edition.SPEAKS_OFFLINE_ONLY) {
                        val voice = voices.firstOrNull { it.name == settings.ttsVoiceName }
                        if (voice != null) engine.voice = voice else engine.setLanguage(Locale.US)
                    }
                    engine.setSpeechRate(settings.speechRate)
                    val phrase = com.sentinelr8.engine.audio.VoicePreview.phrase(
                        com.sentinelr8.engine.audio.VoiceStyle(settings.voiceVerbosity, settings.spokenMetric)
                    )
                    engine.speak(phrase, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "voice-preview")
                }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text("PREVIEW", style = SentinelTextStyles.PillLabel, color = SentinelColors.TextPrimary)
        }
    }
}

/** App version, the privacy policy, and one button that removes every stored place and time. */
@Composable
private fun AboutAndPrivacySection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hud by com.sentinelr8.service.SentinelServiceController.hudState.collectAsState()
    val scanning = hud.isScanning
    var confirmDelete by remember { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }
    if (showLicenses) LicensesDialog(onDismiss = { showLicenses = false })
    if (confirmDelete) {
        ConfirmDeleteDialog(
            title = "Delete All Location Data?",
            message = "This permanently deletes your alert history, trips, saved reports, muted places and stored map images from this phone. " +
                "Your settings stay. It cannot be undone.",
            onConfirm = {
                confirmDelete = false
                scope.launch {
                    val ok = runCatching {
                        SentinelApp.repository.deleteAllLocationData()
                        withContext(Dispatchers.IO) { com.sentinelr8.ui.map.MapTiles.deleteAll() }
                    }.isSuccess
                    Toast.makeText(context, if (ok) "Location data deleted" else "Could not delete everything. Try again.", Toast.LENGTH_LONG).show()
                }
            },
            onDismiss = { confirmDelete = false }
        )
    }
    SectionCard(title = "ABOUT & PRIVACY") {
        Text(
            text = "${Edition.APP_NAME} ${com.sentinelr8.BuildConfig.VERSION_NAME}. Your alert history stays on this phone.",
            style = SentinelTextStyles.TelemetryMonoSmall,
            color = SentinelColors.TextSecondary
        )
        OutlinedButton(
            onClick = { openWebPage(context, Edition.PRIVACY_POLICY_URL) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp)
        ) { Text("PRIVACY POLICY", style = SentinelTextStyles.PillLabel, color = SentinelColors.TextPrimary) }
        OutlinedButton(
            onClick = { showLicenses = true },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp)
        ) { Text("DATA SOURCES & LICENSES", style = SentinelTextStyles.PillLabel, color = SentinelColors.TextPrimary) }
        OutlinedButton(
            onClick = { confirmDelete = true },
            // A running scan would keep writing: to the trip just deleted, and new sightings.
            enabled = !scanning,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text(
                if (scanning) "STOP THE SCAN TO DELETE LOCATION DATA" else "DELETE ALL LOCATION DATA",
                style = SentinelTextStyles.PillLabel,
                color = if (scanning) SentinelColors.TextMuted else SentinelColors.PatrolCrimson
            )
        }
    }
}

@Composable
private fun BackupSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingImport by remember { mutableStateOf<String?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val text = SentinelApp.repository.exportProfile()
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
            }.onSuccess { Toast.makeText(context, "Profile saved", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(context, "Export failed: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)!!.use { input ->
                        val bytes = input.readBytes()
                        require(bytes.size <= 4 * 1024 * 1024) { "File too large" }
                        String(bytes, Charsets.UTF_8)
                    }
                }.also { com.sentinelr8.data.ProfileBackups.decode(it) }
            }.onSuccess { pendingImport = it }
                .onFailure { Toast.makeText(context, "Import failed: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }
    SectionCard(title = "BACKUP") {
        Text(
            "One file with your settings, GPS lockouts, ${if (Edition.HAS_CUSTOM_RULES) "custom rules, " else ""}turned-off built-in rules and civilian Wi-Fi list, " +
                "for a new phone or a reinstall. It stays wherever you save it. The ADS-B key and car Bluetooth pairing are " +
                "not included. Importing adds to what is here.",
            style = SentinelTextStyles.TelemetryMonoSmall,
            color = SentinelColors.TextDim
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = { exportLauncher.launch("${Edition.FILE_PREFIX}-profile.json") },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) { Text("EXPORT", style = SentinelTextStyles.PillLabel, color = SentinelColors.TextPrimary) }
            OutlinedButton(
                onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) { Text("IMPORT", style = SentinelTextStyles.PillLabel, color = SentinelColors.TextPrimary) }
        }
    }
    pendingImport?.let { text ->
        var replaceSettings by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            containerColor = SentinelColors.ElevatedCard,
            title = { Text("Import profile?", color = SentinelColors.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Lockouts, ${if (Edition.HAS_CUSTOM_RULES) "custom rules, " else ""}turned-off rules and civilian Wi-Fi names from the file are added to yours.",
                        color = SentinelColors.TextSecondary
                    )
                    SettingSwitchRow(
                        title = "Also replace my settings",
                        subtitle = "Off: your current settings stay exactly as they are." +
                            if (Edition.ASKS_BEFORE_SHARING) " Aircraft alerts and crowd reports stay as they are on this phone either way." else "",
                        checked = replaceSettings,
                        onCheckedChange = { replaceSettings = it }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingImport = null
                    scope.launch {
                        runCatching { SentinelApp.repository.importProfile(text, replaceSettings) }
                            .onSuccess { (lockouts, rules) ->
                                // The running scanner reads settings from its own state: bring it in line.
                                SentinelServiceController.updateSettings { SentinelApp.repository.currentSettings() }
                                val rulesText = if (Edition.HAS_CUSTOM_RULES) ", $rules custom rules" else ""
                                Toast.makeText(context, "Imported: $lockouts lockouts$rulesText", Toast.LENGTH_LONG).show()
                            }
                            .onFailure { Toast.makeText(context, "Import failed: ${it.message}", Toast.LENGTH_LONG).show() }
                    }
                }) { Text("IMPORT", color = SentinelColors.FixedAlprCyan) }
            },
            dismissButton = {
                TextButton(onClick = { pendingImport = null }) { Text("CANCEL", color = SentinelColors.TextMuted) }
            }
        )
    }
}
