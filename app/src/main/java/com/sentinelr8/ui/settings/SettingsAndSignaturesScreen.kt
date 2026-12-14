package com.sentinelr8.ui.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.sentinelr8.SentinelApp
import com.sentinelr8.domain.model.AudioMode
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SignatureRule
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.domain.signatures.DefaultSignatureCatalog
import com.sentinelr8.ui.hud.StatusBadge
import com.sentinelr8.ui.hud.openDeveloperOptions
import com.sentinelr8.ui.theme.SentinelColors
import com.sentinelr8.ui.theme.SentinelTextStyles
import com.sentinelr8.ui.theme.accentColor
import com.sentinelr8.ui.theme.shortLabel
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun SettingsAndSignaturesScreen(
    hudState: SentinelHudState,
    onUpdateSettings: ((SentinelSettings) -> SentinelSettings) -> Unit,
    onToggleWaze: (Boolean) -> Unit,
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = hudState.settings

    val customRules by remember { SentinelApp.repository.observeCustomSignatures() }
        .collectAsState(initial = emptyList())
    val builtInRules = remember { DefaultSignatureCatalog.defaultRules }

    // Merge built-in rules with any custom overrides sharing the same ID
    val customById = remember(customRules) { customRules.associateBy { it.id } }
    val mergedBuiltIn = remember(builtInRules, customById) {
        builtInRules.map { base -> customById[base.id] ?: base }
    }
    val userOnlyRules = remember(customRules, builtInRules) {
        val builtInIds = builtInRules.map { it.id }.toSet()
        customRules.filter { it.id !in builtInIds }
    }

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
                    text = "For 3-second Wi-Fi sweeps on Pixel 10a, disable 'Wi-Fi scan throttling' in Developer Options.",
                    style = SentinelTextStyles.TelemetryMonoSmall,
                    color = SentinelColors.TextMuted
                )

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

                LabeledSlider(
                    label = "Quiet Ride Threshold",
                    valueText = "${settings.quietRideMph} MPH",
                    value = settings.quietRideMph.toFloat(),
                    valueRange = 5f..45f,
                    enabled = settings.quietRideEnabled,
                    onValueChange = { v ->
                        onUpdateSettings { it.copy(quietRideMph = v.roundToInt()) }
                    }
                )

                LabeledSlider(
                    label = "Min RSSI Sensitivity",
                    valueText = "${settings.minRssiThreshold} dBm",
                    value = settings.minRssiThreshold.toFloat(),
                    valueRange = -100f..-55f,
                    onValueChange = { v ->
                        onUpdateSettings { it.copy(minRssiThreshold = v.roundToInt()) }
                    }
                )

                LabeledSlider(
                    label = "GPS Lockout Radius",
                    valueText = "${settings.lockoutRadiusMeters.roundToInt()} m",
                    value = settings.lockoutRadiusMeters.toFloat(),
                    valueRange = 50f..500f,
                    onValueChange = { v ->
                        onUpdateSettings { it.copy(lockoutRadiusMeters = (v / 10f).roundToInt() * 10.0) }
                    }
                )
            }
        }

        // 3. Waze Live Crowd Alerts
        item {
            SectionCard(title = "WAZE LIVE CROWD ALERTS") {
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
                            text = "Status: ${hudState.wazeStatus}",
                            style = SentinelTextStyles.TelemetryMonoSmall,
                            color = SentinelColors.WazeBlue
                        )
                    }
                    Switch(
                        checked = settings.wazeEnabled,
                        onCheckedChange = onToggleWaze,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = SentinelColors.PitchBlack,
                            checkedTrackColor = SentinelColors.WazeBlue
                        )
                    )
                }

                LabeledSlider(
                    label = "Lookahead Radius",
                    valueText = "${"%.1f".format(settings.wazeRadiusMiles)} mi",
                    value = settings.wazeRadiusMiles.toFloat(),
                    valueRange = 1f..5f,
                    enabled = settings.wazeEnabled,
                    onValueChange = { v ->
                        val stepped = (v * 2f).roundToInt() / 2.0
                        onUpdateSettings { it.copy(wazeRadiusMiles = stepped) }
                    }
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
                        SentinelApp.repository.saveCustomSignature(rule.copy(enabled = enabled))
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

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean = true,
    onValueChange: (Float) -> Unit
) {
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
                text = valueText,
                style = SentinelTextStyles.TelemetryMonoSmall,
                color = if (enabled) SentinelColors.FixedAlprCyan else SentinelColors.TextDim
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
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
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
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
    var selectedCategory by remember { mutableStateOf(ThreatCategory.CUSTOM) }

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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = regexInput,
                    onValueChange = { regexInput = it },
                    label = { Text("SSID / BLE Name Regex") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = uuidInput,
                    onValueChange = { uuidInput = it },
                    label = { Text("BLE Service UUID (optional)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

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
            val canSave = label.isNotBlank() &&
                (ouiInput.isNotBlank() || regexInput.isNotBlank() || uuidInput.isNotBlank())
            TextButton(
                enabled = canSave,
                onClick = {
                    val ouis = ouiInput.split(",")
                        .map { it.trim().uppercase() }
                        .filter { it.isNotEmpty() }
                    val uuids = uuidInput.split(",")
                        .map { it.trim().uppercase() }
                        .filter { it.isNotEmpty() }
                    onSave(
                        SignatureRule(
                            id = "custom-${UUID.randomUUID().toString().take(8)}",
                            label = label.trim(),
                            vendor = vendor.trim().ifBlank { "Custom" },
                            category = selectedCategory,
                            baseConfidence = ConfidenceLevel.HIGH,
                            ouiPrefixes = ouis,
                            ssidOrNameRegex = regexInput.trim().ifBlank { null },
                            bleServiceUuids = uuids,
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

private fun hasBluetoothPermissions(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}
