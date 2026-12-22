package com.sentinelr8.ui.logs

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sentinelr8.SentinelApp
import com.sentinelr8.domain.model.LockoutEntry
import com.sentinelr8.domain.model.SightingRecord
import com.sentinelr8.domain.model.UserLabel
import com.sentinelr8.engine.intelligence.PatrolCarPrivacy
import com.sentinelr8.engine.intelligence.RssiTrace
import com.sentinelr8.service.SentinelServiceController
import com.sentinelr8.ui.hud.SignalGraph
import com.sentinelr8.ui.theme.SentinelColors
import com.sentinelr8.ui.theme.SentinelTextStyles
import com.sentinelr8.ui.theme.accentColor
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Pure text for encounter review (unit tested). */
object EncounterReviewText {
    /** Labels are given parked: never a reason to look at the phone while driving. */
    const val MAX_LABEL_SPEED_MPH = 3f

    fun canLabel(isScanning: Boolean, speedMph: Float): Boolean = !isScanning || speedMph < MAX_LABEL_SPEED_MPH

    fun rows(r: SightingRecord, zone: ZoneId = ZoneId.systemDefault()): List<Pair<String, String>> = buildList {
        add("When" to DateTimeFormatter.ofPattern("EEE MMM d, h:mm:ss a", Locale.US).format(Instant.ofEpochMilli(r.timestampMs).atZone(zone)))
        add("Device" to PatrolCarPrivacy.screenId(r.macOrId, r.category))
        r.observedName?.let { add("Name" to "\"$it\"") }
        add("Confidence" to r.confidence.name.lowercase(Locale.US))
        r.ruleId?.let { add("Rule" to it) }
        r.matchEvidence?.let { add("Matched" to it) }
        add("Peak" to "${r.peakRssi} dBm")
        r.directionClass?.let { add("Called" to it.replace('_', ' ').lowercase(Locale.US) + if (r.passed == true) ", then passed" else "") }
        add("Speed" to String.format(Locale.US, "%.0f mph", r.speedMph))
        if (r.latitude != null && r.longitude != null) add("Where" to String.format(Locale.US, "%.5f, %.5f", r.latitude, r.longitude))
    }

    fun labelStats(counts: Map<String, Int>): String? {
        if (counts.isEmpty()) return null
        val police = counts[UserLabel.POLICE.name] ?: 0
        val not = counts[UserLabel.NOT_POLICE.name] ?: 0
        val wrongDir = counts[UserLabel.WRONG_DIRECTION.name] ?: 0
        return buildList {
            add("$police police")
            add("$not not police")
            if (wrongDir > 0) add("$wrongDir wrong direction")
        }.joinToString(", ")
    }
}

/** One logged encounter: its signal, what Sentinel called, and the driver's verdict (parked only). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EncounterReviewSheet(record: SightingRecord, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hud by SentinelServiceController.hudState.collectAsStateWithLifecycle()
    val canLabel = EncounterReviewText.canLabel(hud.isScanning, hud.speedMph)
    var stats by remember(record.ruleId, record.userLabel) { mutableStateOf<String?>(null) }
    LaunchedEffect(record.ruleId, record.userLabel) {
        stats = record.ruleId?.let { id -> runCatching { EncounterReviewText.labelStats(SentinelApp.repository.labelCounts(id)) }.getOrNull() }
    }
    val accent = record.category.accentColor()
    val trace = remember(record.rssiTrace) { RssiTrace.decode(record.rssiTrace) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SentinelColors.SurfaceDark) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(record.label, style = SentinelTextStyles.PillLabel, color = accent)
            Text(record.vendor, style = SentinelTextStyles.TelemetryMonoSmall, color = SentinelColors.TextMuted)
            if (trace.size >= 2) {
                Text("Signal during the encounter", style = SentinelTextStyles.TelemetryMonoSmall, color = SentinelColors.TextDim)
                SignalGraph(trace, accent)
            }
            EncounterReviewText.rows(record).forEach { (label, value) ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(label, style = SentinelTextStyles.TelemetryMonoSmall, color = SentinelColors.TextMuted, modifier = Modifier.width(96.dp))
                    Text(value, style = SentinelTextStyles.TelemetryMonoSmall, color = SentinelColors.TextPrimary)
                }
            }

            Text(
                if (canLabel) "YOUR VERDICT" else "YOUR VERDICT • AVAILABLE WHEN PARKED",
                style = SentinelTextStyles.PillLabel,
                color = SentinelColors.TextSecondary,
                modifier = Modifier.padding(top = 8.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(UserLabel.POLICE to "POLICE ✓", UserLabel.NOT_POLICE to "NOT POLICE", UserLabel.WRONG_DIRECTION to "WRONG DIR").forEach { (label, text) ->
                    val chosen = record.userLabel == label.name
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                runCatching { SentinelApp.repository.setUserLabel(record.id, if (chosen) null else label) }
                                    .onFailure { Toast.makeText(context, "Couldn't save: ${it.message}", Toast.LENGTH_SHORT).show() }
                            }
                        },
                        enabled = canLabel,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text,
                            style = SentinelTextStyles.TelemetryMonoSmall,
                            color = if (chosen) accent else SentinelColors.TextPrimary,
                            maxLines = 1
                        )
                    }
                }
            }
            if (record.userLabel == UserLabel.POLICE.name) {
                Text(
                    "Marked police: this device will never be learned as a fixed router.",
                    style = SentinelTextStyles.TelemetryMonoSmall, color = SentinelColors.TextDim
                )
            }
            if (record.userLabel == UserLabel.NOT_POLICE.name && record.latitude != null && record.longitude != null && canLabel) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            runCatching {
                                SentinelApp.repository.addLockout(
                                    LockoutEntry(
                                        macOrId = record.macOrId,
                                        label = record.label,
                                        latitude = record.latitude,
                                        longitude = record.longitude,
                                        radiusMeters = SentinelApp.repository.currentSettings().lockoutRadiusMeters
                                    )
                                )
                            }.onSuccess { Toast.makeText(context, "Locked out here", Toast.LENGTH_SHORT).show() }
                                .onFailure { Toast.makeText(context, "Couldn't add lockout: ${it.message}", Toast.LENGTH_SHORT).show() }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("ADD GPS LOCKOUT HERE", style = SentinelTextStyles.PillLabel, color = SentinelColors.TextPrimary)
                }
            }
            stats?.let {
                Text("Your verdicts for this rule: $it", style = SentinelTextStyles.TelemetryMonoSmall, color = SentinelColors.TextDim)
            }
            Text("", modifier = Modifier.padding(bottom = 12.dp))
        }
    }
}
