package com.sentinelr8.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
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
    val builtInRules = remember { DefaultSignatureCatalog.defaultRules }

    // Built-in rules always come from the current catalog; only their on/off state is stored.
    val mergedBuiltIn = remember(builtInRules, overrides) {
        SentinelRepository.mergeRules(builtInRules, overrides, emptyList())
    }
    val userOnlyRules = customRules

    var showAddRuleDialog by remember { mutableStateOf(false) }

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
            SectionCard(title = "PIXEL 10a SETUP & PERMISSIONS") {
                PermissionStatusRow("Bluetooth Scan & Connect", btGranted)
                PermissionStatusRow("Precise GPS Location", locGranted)
                PermissionStatusRow("Foreground Notifications", notifGranted)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Wi-Fi Scan Throttling",
                        style = SentinelTextStyles.TelemetryMonoSmall,
                        color = SentinelColors.TextSecondary
                    )
                    StatusBadge(
                        text = if (hudState.wifiThrottledDetected) "THROTTLED" else "UNTHROTTLED / OK",
                        color = if (hudState.wifiThrottledDetected) SentinelColors.RouterAmber else SentinelColors.ArmedGreen,
                        bg = if (hudState.wifiThrottledDetected) SentinelColors.RouterAmberDim else SentinelColors.ArmedGreenDim
                    )
                }

                Text(
                    text = "For 3-second Wi-Fi sweeps on Pixel 10a, disable 'Wi-Fi scan throttling' in Developer Options > Networking.",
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
                        text = "Battery optimization can stop scans during long drives. Open the list, pick Sentinel R8 and choose \"Unrestricted\" / \"Don't optimize\".",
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
                    Button(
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
                        "Drag to move, tap to open Sentinel R8, MUTE silences the shown alert.",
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

        // 2. Audio & Filtering Controls
        item {
            SectionCard(title = "AUDIO & R8 FILTERING") {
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
                        "Navigation stream: plays over Bluetooth/CarPlay and ducks music"
                    } else {
                        "Alarm stream: phone speaker, independent of media volume"
                    },
                    checked = settings.alertsViaCarAudio,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(alertsViaCarAudio = v) } }
                )

                SettingSwitchRow(
                    title = "Reduced Motion HUD",
                    subtitle = "No radar sweep or pulsing (less distraction, less battery)",
                    checked = settings.reducedMotionHud,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(reducedMotionHud = v) } }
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
                        Text(text = ssid, style = SentinelTextStyles.TelemetryMono, color = SentinelColors.TextPrimary)
                        TextButton(onClick = { onUpdateSettings { it.copy(civilianSsids = it.civilianSsids - ssid) } }) {
                            Text("Remove", color = SentinelColors.RouterAmber)
                        }
                    }
                }
            }
        }

        // 3. Crowd / SABRE police reports
        item {
            SectionCard(title = "CROWD / SABRE ALERTS") {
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
                            text = "Uses your installed SABRE plugin (e.g. SABRE Plus). Sentinel R8 only speaks the open SABRE protocol; the plugin chooses the crowd source.",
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
                    valueText = "${"%.1f".format(settings.crowdRadiusMiles)} mi",
                    value = settings.crowdRadiusMiles.toFloat(),
                    valueRange = 1f..5f,
                    enabled = settings.crowdEnabled,
                    format = { "${"%.1f".format((it * 2f).roundToInt() / 2.0)} mi" },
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
                                "Needs internet and a GPS fix.",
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
                    valueText = "${"%,d".format(settings.adsbMaxAltitudeFt)} ft",
                    value = settings.adsbMaxAltitudeFt.toFloat(),
                    valueRange = 2000f..15000f,
                    enabled = settings.adsbEnabled,
                    format = { "${"%,d".format(roundTo500(it))} ft" },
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

        // 3b. Advanced Direction & Ranging
        item {
            SectionCard(title = "ADVANCED DIRECTION & RANGING") {
                // Wi-Fi One-Sided RTT (Active Ranging)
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
                            onUpdateSettings { it.copy(wifiRttEnabled = enabled) }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = SentinelColors.PitchBlack,
                            checkedTrackColor = SentinelColors.FixedAlprCyan
                        )
                    )
                }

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
                            text = "Pair your R8@XX detector in Android Bluetooth settings to fuse live Ka/K/Laser arrows into Sentinel R8's HUD. Radar audio stays on the R8 to prevent double-beeps.",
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
                        subtitle = "Tapping Mute on an R8 alert also mutes it on the R8. Sentinel only ever sends Mute: " +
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
                            subtitle = "R8 alerts inside a Sentinel lockout (same band and frequency) are muted on the R8. Never Laser.",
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

        // 3c. Field diagnostics: ground truth for what patrol cars actually broadcast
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
                            runCatching { shareExportFile(context, file, "text/csv", "Sentinel R8 drive log ${file.name}") }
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
                LaunchedEffect(resumeTick) {
                    driveLogBytes = withContext(Dispatchers.IO) { SentinelServiceController.driveLogBytes(context) }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        enabled = driveLogBytes > 0L,
                        onClick = {
                            scope.launch {
                                val removed = runCatching { SentinelServiceController.deleteDriveLogs(context) }.getOrDefault(0)
                                driveLogBytes = withContext(Dispatchers.IO) { SentinelServiceController.driveLogBytes(context) }
                                Toast.makeText(context, "Deleted $removed drive log file(s)", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Text("DELETE DRIVE LOGS", style = SentinelTextStyles.PillLabel)
                    }
                    Text(
                        text = "${"%.1f".format(driveLogBytes / (1024.0 * 1024.0))} MB on this phone. Kept: newest 14 days, 200 MB at most.",
                        style = SentinelTextStyles.TelemetryMonoSmall,
                        color = SentinelColors.TextMuted
                    )
                }
                Text(
                    text = "CAPTURE RAW RF saves the last 15 s of every BLE packet (MAC, name, UUIDs, manufacturer bytes) and Wi-Fi result (BSSID, SSID, frequency, vendor IEs). Tap it right after passing a patrol car.",
                    style = SentinelTextStyles.TelemetryMonoSmall,
                    color = SentinelColors.TextMuted
                )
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
                        text = "RF SIGNATURE CATALOG",
                        style = SentinelTextStyles.TelemetryMono.copy(fontSize = 14.sp),
                        color = SentinelColors.TextPrimary
                    )
                    Text(
                        text = "${userOnlyRules.size} custom • ${mergedBuiltIn.size} built-in rules",
                        style = SentinelTextStyles.TelemetryMonoSmall,
                        color = SentinelColors.TextMuted
                    )
                }
                Button(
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
                onDelete = {
                    scope.launch {
                        SentinelApp.repository.deleteCustomSignature(rule.id)
                    }
                }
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
                enabled = enabled && (hasSaved || draft.isNotEmpty())
            ) { Text("CLEAR", style = SentinelTextStyles.PillLabel) }
        }
        Text(
            text = "Without a key, adsb.lol allows roughly 500 requests a day (about 4 hours of driving); " +
                "Sentinel R8 then falls back to airplanes.live automatically. The key stays on this phone, " +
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
                val summary = buildList {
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
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}
