package com.sentinelr8.ui.logs

import com.sentinelr8.Edition
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.util.Log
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sentinelr8.SentinelApp
import com.sentinelr8.data.LockoutSuggestion
import com.sentinelr8.domain.model.LockoutEntry
import com.sentinelr8.domain.model.SightingRecord
import com.sentinelr8.engine.intelligence.PatrolCarPrivacy
import com.sentinelr8.service.SentinelServiceController
import com.sentinelr8.ui.hud.StatusBadge
import com.sentinelr8.ui.theme.SentinelColors
import com.sentinelr8.ui.theme.SentinelTextStyles
import com.sentinelr8.ui.theme.accentColor
import com.sentinelr8.ui.theme.shortLabel
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun SightingsLogScreen(modifier: Modifier = Modifier, onShowOnMap: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Lifecycle-aware: left on this tab while driving behind a navigation app, every logged
    // sighting re-queried 500 rows and the count with nobody looking.
    val sightings by remember { SentinelApp.repository.observeSightings() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val lockouts by remember { SentinelApp.repository.observeLockouts() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    // The list shows the latest 500; the count is the real table size.
    val sightingCount by remember { SentinelApp.repository.observeSightingCount() }
        .collectAsStateWithLifecycle(initialValue = 0)

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showExportMenu by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var lockoutPendingDelete by remember { mutableStateOf<LockoutEntry?>(null) }
    var reviewId by rememberSaveable { mutableStateOf<Long?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(SentinelColors.PitchBlack)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header + Export / Clear Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            ) {
                Text(
                    text = "TELEMETRY LOGS",
                    style = SentinelTextStyles.BannerTitle.copy(fontSize = 18.sp),
                    color = SentinelColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (sightingCount > sightings.size) {
                        "$sightingCount sightings (latest ${sightings.size} shown) • ${lockouts.size} GPS lockouts"
                    } else {
                        "$sightingCount sightings • ${lockouts.size} GPS lockouts"
                    },
                    style = SentinelTextStyles.TelemetryMonoSmall,
                    color = SentinelColors.TextMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (Edition.HAS_RF_DIAGNOSTICS) {
                    // 1-tap ground truth: dump the last 15 s of raw BLE + Wi-Fi after passing a patrol car.
                    Surface(
                        modifier = Modifier.clickable { captureAndShareRawRf(context, scope) },
                        shape = RoundedCornerShape(10.dp),
                        color = SentinelColors.ElevatedCard,
                        border = BorderStroke(1.dp, SentinelColors.RouterAmber.copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sensors,
                                contentDescription = "Capture nearby raw RF (last 45 seconds)",
                                tint = SentinelColors.RouterAmber,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "CAPTURE RF",
                                style = SentinelTextStyles.PillLabel,
                                color = SentinelColors.RouterAmber
                            )
                        }
                    }
                }

                Box {
                    Surface(
                        modifier = Modifier.clickable { showExportMenu = true },
                        shape = RoundedCornerShape(10.dp),
                        color = SentinelColors.ElevatedCard,
                        border = BorderStroke(1.dp, SentinelColors.FixedAlprCyan.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Export Sightings",
                                tint = SentinelColors.FixedAlprCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "EXPORT",
                                style = SentinelTextStyles.PillLabel,
                                color = SentinelColors.FixedAlprCyan
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showExportMenu,
                        onDismissRequest = { showExportMenu = false },
                        containerColor = SentinelColors.ElevatedCard
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "Export as CSV",
                                    style = SentinelTextStyles.TelemetryMono,
                                    color = SentinelColors.TextPrimary
                                )
                            },
                            onClick = {
                                showExportMenu = false
                                scope.launch {
                                    runCatching { SentinelApp.repository.writeExportFile(asJson = false) }
                                        .onSuccess { shareExportFileSafely(context, it, "text/csv", "${Edition.APP_NAME} Sightings (CSV)") }
                                        .onFailure { Toast.makeText(context, "Export failed: ${it.message}", Toast.LENGTH_LONG).show() }
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "Export as JSON",
                                    style = SentinelTextStyles.TelemetryMono,
                                    color = SentinelColors.TextPrimary
                                )
                            },
                            onClick = {
                                showExportMenu = false
                                scope.launch {
                                    runCatching { SentinelApp.repository.writeExportFile(asJson = true) }
                                        .onSuccess { shareExportFileSafely(context, it, "application/json", "${Edition.APP_NAME} Sightings (JSON)") }
                                        .onFailure { Toast.makeText(context, "Export failed: ${it.message}", Toast.LENGTH_LONG).show() }
                                }
                            }
                        )
                    }
                }

                if (selectedTab == 0 && sightings.isNotEmpty()) {
                    Surface(
                        modifier = Modifier.clickable { showClearDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        color = SentinelColors.ElevatedCard,
                        border = BorderStroke(1.dp, SentinelColors.PatrolCrimson.copy(alpha = 0.5f))
                    ) {
                        Box(modifier = Modifier.padding(8.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = "Clear history",
                                tint = SentinelColors.PatrolCrimson,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Segmented Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(SentinelColors.SurfaceDark)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SegmentedTabButton(
                title = "SIGHTINGS ($sightingCount)",
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                modifier = Modifier.weight(1f)
            )
            SegmentedTabButton(
                title = "LOCKOUTS (${lockouts.size})",
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                modifier = Modifier.weight(1f)
            )
            SegmentedTabButton(
                title = "TRIPS",
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                modifier = Modifier.weight(0.7f)
            )
        }

        if (selectedTab == 0) {
            SightingsList(sightings = sightings, onOpen = { reviewId = it.id }, modifier = Modifier.weight(1f))
        } else if (selectedTab == 2) {
            TripsPanel(onShowOnMap = onShowOnMap, modifier = Modifier.weight(1f))
        } else {
            LockoutSuggestionsPanel()
            LockoutsList(
                lockouts = lockouts,
                // One tap next to the list used to delete a saved lockout outright.
                onDelete = { entry -> lockoutPendingDelete = entry },
                modifier = Modifier.weight(1f)
            )
        }
    }

    reviewId?.let { id ->
        // Read from the live list, so a verdict shows as soon as it is saved.
        val record = sightings.firstOrNull { it.id == id }
        if (record == null) {
            reviewId = null
        } else {
            EncounterReviewSheet(record = record, onDismiss = { reviewId = null })
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = SentinelColors.ElevatedCard,
            title = {
                Text(
                    "Clear Sightings History?",
                    color = SentinelColors.TextPrimary
                )
            },
            text = {
                Text(
                    "This permanently deletes all $sightingCount logged RF sightings. GPS Lockouts will not be affected.",
                    color = SentinelColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        scope.launch { SentinelApp.repository.clearSightings() }
                    }
                ) {
                    Text("CLEAR ALL", color = SentinelColors.PatrolCrimson)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("CANCEL", color = SentinelColors.TextMuted)
                }
            }
        )
    }

    lockoutPendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { lockoutPendingDelete = null },
            containerColor = SentinelColors.ElevatedCard,
            title = { Text("Delete Lockout?", color = SentinelColors.TextPrimary) },
            text = {
                Text(
                    "\"${entry.label}\" will alert again at this spot.",
                    color = SentinelColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    lockoutPendingDelete = null
                    scope.launch { SentinelApp.repository.deleteLockout(entry.id) }
                }) {
                    Text("DELETE", color = SentinelColors.PatrolCrimson)
                }
            },
            dismissButton = {
                TextButton(onClick = { lockoutPendingDelete = null }) {
                    Text("CANCEL", color = SentinelColors.TextMuted)
                }
            }
        )
    }
}

@Composable
private fun SegmentedTabButton(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) SentinelColors.ElevatedCard else SentinelColors.SurfaceDark,
        border = if (selected) BorderStroke(1.dp, SentinelColors.FixedAlprCyan.copy(alpha = 0.6f)) else null
    ) {
        Box(
            modifier = Modifier.padding(vertical = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = title,
                style = SentinelTextStyles.PillLabel,
                color = if (selected) SentinelColors.FixedAlprCyan else SentinelColors.TextMuted
            )
        }
    }
}

@Composable
private fun SightingsList(
    sightings: List<SightingRecord>,
    onOpen: (SightingRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    if (sightings.isEmpty()) {
        EmptyStateCard(
            icon = Icons.Rounded.History,
            title = "No Sightings Logged Yet",
            subtitle = "Matched RF threats and crowd alerts will automatically record here with peak RSSI and GPS coordinates.",
            modifier = modifier
        )
    } else {
        LazyColumn(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 10.dp)
        ) {
            items(sightings, key = { it.id }) { item ->
                val accent = item.category.accentColor()
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable { onOpen(item) },
                    shape = RoundedCornerShape(12.dp),
                    color = SentinelColors.ElevatedCard,
                    border = BorderStroke(1.dp, SentinelColors.BorderSubtle)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(11.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(46.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(accent)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.label,
                                    style = SentinelTextStyles.TelemetryMono.copy(fontSize = 14.sp),
                                    color = SentinelColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                StatusBadge(
                                    text = item.category.shortLabel(),
                                    color = accent,
                                    bg = accent.copy(alpha = 0.16f)
                                )
                            }
                            Text(
                                text = "${item.vendor} • ${item.source.name} • ${PatrolCarPrivacy.screenId(item.macOrId, item.category)}",
                                style = SentinelTextStyles.TelemetryMonoSmall,
                                color = SentinelColors.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val evidence = listOfNotNull(
                                item.observedName?.takeIf { it.isNotBlank() }?.let { "\"$it\"" },
                                item.matchEvidence?.let { "matched $it" },
                                item.confidence.name,
                                // Logged before rule ids were recorded: its label may come from an
                                // older catalog, and it no longer feeds known sites.
                                if (item.ruleId == null) "legacy row (old rules)" else null
                            ).joinToString(" • ")
                            Text(
                                text = evidence,
                                style = SentinelTextStyles.TelemetryMonoSmall.copy(fontSize = 10.sp),
                                color = SentinelColors.TextDim,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = formatTimestamp(item.timestampMs),
                                    style = SentinelTextStyles.TelemetryMonoSmall,
                                    color = SentinelColors.TextDim
                                )
                                Text(
                                    text = "peak ${item.peakRssi} dBm • ${item.speedMph.roundToInt()} MPH",
                                    style = SentinelTextStyles.TelemetryMonoSmall,
                                    color = accent
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LockoutsList(
    lockouts: List<LockoutEntry>,
    onDelete: (LockoutEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    if (lockouts.isEmpty()) {
        EmptyStateCard(
            icon = Icons.Rounded.Block,
            title = "No GPS Lockouts Saved",
            subtitle = "Tap the Lockout icon on any active threat in the HUD to mute false positives at that GPS location.",
            modifier = modifier
        )
    } else {
        LazyColumn(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 10.dp)
        ) {
            items(lockouts, key = { it.id }) { entry ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = SentinelColors.ElevatedCard,
                    border = BorderStroke(1.dp, SentinelColors.RouterAmber.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = entry.label,
                                style = SentinelTextStyles.TelemetryMono.copy(fontSize = 14.sp),
                                color = SentinelColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${PatrolCarPrivacy.screenId(entry.macOrId)} • Radius ${entry.radiusMeters.roundToInt()}m",
                                style = SentinelTextStyles.TelemetryMonoSmall,
                                color = SentinelColors.RouterAmber
                            )
                            Text(
                                // Locale.US: a decimal comma made "47,12345, 8,12345" unreadable.
                                text = "${String.format(Locale.US, "%.5f, %.5f", entry.latitude, entry.longitude)} • ${formatTimestamp(entry.createdAtMs)}",
                                style = SentinelTextStyles.TelemetryMonoSmall,
                                color = SentinelColors.TextDim
                            )
                        }
                        IconButton(onClick = { onDelete(entry) }) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Delete Lockout",
                                tint = SentinelColors.PatrolCrimson
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyStateCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        shape = RoundedCornerShape(14.dp),
        color = SentinelColors.SurfaceDark,
        border = BorderStroke(1.dp, SentinelColors.BorderSubtle)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = SentinelColors.TextDim,
                modifier = Modifier.size(36.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = title,
                style = SentinelTextStyles.TelemetryMono.copy(fontSize = 15.sp),
                color = SentinelColors.TextPrimary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = SentinelTextStyles.TelemetryMonoSmall,
                color = SentinelColors.TextMuted
            )
        }
    }
}

private val TIME_THIS_YEAR: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, HH:mm:ss", Locale.US)
private val TIME_OTHER_YEAR: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d yyyy, HH:mm:ss", Locale.US)

/**
 * Local time of a log row: shared formatters (no allocation per row per recomposition), the zone
 * read on every call, and the year shown for rows from another year (history spans years).
 */
private fun formatTimestamp(ms: Long, zone: ZoneId = ZoneId.systemDefault(), nowMs: Long = System.currentTimeMillis()): String {
    val time = Instant.ofEpochMilli(ms).atZone(zone)
    val sameYear = time.year == Instant.ofEpochMilli(nowMs).atZone(zone).year
    return (if (sameYear) TIME_THIS_YEAR else TIME_OTHER_YEAR).format(time)
}

/** Auto-learned lockouts: devices seen while stopped at the same spot on 3+ different days. */
@Composable
private fun LockoutSuggestionsPanel() {
    val scope = rememberCoroutineScope()
    var suggestions by remember { mutableStateOf<List<LockoutSuggestion>?>(null) }
    var loading by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = SentinelColors.SurfaceDark,
        border = BorderStroke(1.dp, SentinelColors.BorderSubtle)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SUGGESTED LOCKOUTS",
                    style = SentinelTextStyles.PillLabel,
                    color = SentinelColors.TextMuted
                )
                TextButton(
                    enabled = !loading,
                    onClick = {
                        loading = true
                        scope.launch {
                            suggestions = runCatching { SentinelServiceController.lockoutSuggestions() }.getOrDefault(emptyList())
                            loading = false
                        }
                    }
                ) {
                    Text(if (loading) "SEARCHING…" else "FIND", color = SentinelColors.FixedAlprCyan)
                }
            }
            val list = suggestions
            when {
                list == null -> Text(
                    "Finds devices logged while you were stopped at the same place on 3+ days (home, work).",
                    style = SentinelTextStyles.TelemetryMonoSmall,
                    color = SentinelColors.TextDim
                )
                list.isEmpty() -> Text(
                    "No repeat stationary sightings in the last 30 days.",
                    style = SentinelTextStyles.TelemetryMonoSmall,
                    color = SentinelColors.TextDim
                )
                else -> list.take(5).forEach { s ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                s.label,
                                style = SentinelTextStyles.TelemetryMono.copy(fontSize = 13.sp),
                                color = SentinelColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${PatrolCarPrivacy.screenId(s.macOrId)} • ${s.distinctDays} days • ${s.sightingCount} sightings",
                                style = SentinelTextStyles.TelemetryMonoSmall,
                                color = SentinelColors.TextMuted
                            )
                        }
                        TextButton(onClick = {
                            SentinelServiceController.acceptLockoutSuggestion(s)
                            suggestions = list - s
                        }) {
                            Text("LOCK OUT", color = SentinelColors.RouterAmber)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Writes the last 45 s of raw BLE + Wi-Fi (see [SentinelServiceController.captureRawRf]) and opens
 * the share sheet. The capture is taken the moment this is called; sharing can happen later.
 */
internal fun captureAndShareRawRf(context: Context, scope: CoroutineScope) {
    val scanning = SentinelServiceController.hudState.value.isScanning
    if (!scanning) {
        Toast.makeText(context, "Start scanning first: the capture holds only the last 45 s of live RF.", Toast.LENGTH_LONG).show()
    }
    val nowMs = System.currentTimeMillis()
    scope.launch {
        runCatching { SentinelServiceController.captureRawRf(context, nowMs = nowMs) }
            .onSuccess { file ->
                Toast.makeText(context, "Captured ${file.length() / 1024} KB of raw RF", Toast.LENGTH_SHORT).show()
                shareExportFileSafely(context, file, "text/csv", "${Edition.APP_NAME} raw RF capture ${file.name}")
            }
            .onFailure { Toast.makeText(context, "Capture failed: ${it.message}", Toast.LENGTH_LONG).show() }
    }
}

/**
 * Shares an export via FileProvider. Large logs used to go in EXTRA_TEXT, which overflows the
 * ~1 MB Binder buffer and crashes with TransactionTooLargeException.
 */
internal fun shareExportFile(context: Context, file: File, mimeType: String, subject: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.exports", file)
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_STREAM, uri)
        // The grant travels with the ClipData; set it explicitly so the chooser (and its preview)
        // can read the file without relying on the platform's EXTRA_STREAM migration.
        clipData = ClipData.newUri(context.contentResolver, subject, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val chooser = Intent.createChooser(sendIntent, subject).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
}

/**
 * [shareExportFile] for coroutine callers: an exception thrown inside `onSuccess` escaped the
 * `runCatching` and crashed the app (taking the scanning service with it).
 */
private fun shareExportFileSafely(context: Context, file: File, mimeType: String, subject: String) {
    runCatching { shareExportFile(context, file, mimeType, subject) }.onFailure {
        Log.w("SightingsLog", "Share failed", it)
        Toast.makeText(context, "Share failed: ${it.message}", Toast.LENGTH_LONG).show()
    }
}
