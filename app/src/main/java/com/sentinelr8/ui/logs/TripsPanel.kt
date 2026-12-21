package com.sentinelr8.ui.logs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sentinelr8.SentinelApp
import com.sentinelr8.data.db.TripEntity
import com.sentinelr8.engine.intelligence.R8Hotspot
import com.sentinelr8.engine.trip.TripSummaries
import com.sentinelr8.service.SentinelServiceController
import com.sentinelr8.ui.theme.SentinelColors
import com.sentinelr8.ui.theme.SentinelTextStyles
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The trip the Map draws (null: the newest). Set from the Trips list. */
object TripMapSelection {
    val tripId = MutableStateFlow<Long?>(null)
}

/** Pure text for the Trips list (unit tested). */
object TripListText {
    fun hotspotLine(h: R8Hotspot, zone: ZoneId = ZoneId.systemDefault()): String {
        val band = TripSummaries.bandLabel(h.band)
        val count = h.passes?.let { "${h.occasions} of $it passes" } ?: "${h.occasions} times"
        val last = DateTimeFormatter.ofPattern("MMM d", Locale.US).format(Instant.ofEpochMilli(h.lastMs).atZone(zone))
        val base = "$band • $count • last $last"
        return if (h.sameFrequency) "$base • same frequency every time: likely a door opener (add it to the R8's own lockouts)" else base
    }
}

@Composable
fun TripsPanel(onShowOnMap: () -> Unit, modifier: Modifier = Modifier) {
    val settings by SentinelApp.repository.observeSettings().collectAsStateWithLifecycle()
    val trips by remember { SentinelApp.repository.observeTrips() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val hotspots = SentinelServiceController.latestR8Hotspots
    if (trips.isEmpty() && hotspots.isEmpty()) {
        Text(
            if (settings.tripRecorderEnabled) "No trips yet. A trip is recorded each time scanning runs with GPS."
            else "Trips are off. Turn on Trip Recorder in Setup > Audio & R8 Filtering to keep a summary of each drive.",
            style = SentinelTextStyles.TelemetryMonoSmall,
            color = SentinelColors.TextMuted,
            modifier = modifier.padding(8.dp)
        )
        return
    }
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 10.dp)
    ) {
        if (hotspots.isNotEmpty()) {
            item(key = "hotspots") {
                Card {
                    Text("R8 SPOTS", style = SentinelTextStyles.PillLabel, color = SentinelColors.RadarBandMagenta)
                    hotspots.sortedByDescending { it.occasions }.forEach {
                        Text(TripListText.hotspotLine(it), style = SentinelTextStyles.TelemetryMonoSmall, color = SentinelColors.TextSecondary)
                    }
                }
            }
        }
        items(trips, key = { it.id }) { trip -> TripCard(trip, onShowOnMap) }
    }
}

@Composable
private fun TripCard(trip: TripEntity, onShowOnMap: () -> Unit) {
    val summary by produceState<String?>(null, trip.id, trip.endMs, trip.distanceMeters) {
        value = runCatching { SentinelApp.repository.tripSummary(trip).text() }.getOrNull()
    }
    val start = DateTimeFormatter.ofPattern("EEE MMM d, h:mm a", Locale.US)
        .format(Instant.ofEpochMilli(trip.startMs).atZone(ZoneId.systemDefault()))
    Card(
        modifier = Modifier.clickable {
            TripMapSelection.tripId.value = trip.id
            onShowOnMap()
        }
    ) {
        Text(
            start.uppercase(Locale.US) + if (trip.endMs == null) " • NOW" else "",
            style = SentinelTextStyles.PillLabel,
            color = SentinelColors.TextPrimary
        )
        Text(summary ?: "…", style = SentinelTextStyles.TelemetryMonoSmall, color = SentinelColors.TextSecondary)
        Text("Tap to show on the map", style = SentinelTextStyles.TelemetryMonoSmall, color = SentinelColors.TextDim)
    }
}

@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = SentinelColors.ElevatedCard,
        border = BorderStroke(1.dp, SentinelColors.BorderSubtle)
    ) {
        Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) { content() }
    }
}
