package com.sentinelr8.ui.hud

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.ui.theme.SentinelColors
import com.sentinelr8.ui.theme.SentinelTextStyles
import com.sentinelr8.ui.theme.accentColor

/** Everything Sentinel knows about one alert (tap a card in the feed). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreatDetailSheet(
    threat: DetectedThreat,
    hudState: SentinelHudState,
    onSayIt: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = threat.confidence.accentColor()
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SentinelColors.SurfaceDark) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(threat.displayName, style = SentinelTextStyles.PillLabel, color = accent)
            Text(threat.vendor, style = SentinelTextStyles.TelemetryMonoSmall, color = SentinelColors.TextMuted)
            if (threat.signalHistory.size >= 2 && !threat.rangeHidden) {
                Text("Signal, last ${ThreatDetailText.ago(threat.signalHistory.last().first - threat.signalHistory.first().first).removeSuffix(" ago")}",
                    style = SentinelTextStyles.TelemetryMonoSmall, color = SentinelColors.TextDim)
                SignalGraph(threat.signalHistory, accent)
            }
            ThreatDetailText.rows(threat, hudState, System.currentTimeMillis()).forEach { (label, value) ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(label, style = SentinelTextStyles.TelemetryMonoSmall, color = SentinelColors.TextMuted, modifier = Modifier.width(104.dp))
                    Text(value, style = SentinelTextStyles.TelemetryMonoSmall, color = SentinelColors.TextPrimary)
                }
            }
            if (hudState.isScanning) {
                OutlinedButton(
                    onClick = onSayIt,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 18.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("SAY IT", style = SentinelTextStyles.PillLabel, color = SentinelColors.TextPrimary)
                }
            }
        }
    }
}

/** RSSI over time, -100 dBm at the bottom to -30 dBm at the top. */
@Composable
internal fun SignalGraph(points: List<Pair<Long, Int>>, color: androidx.compose.ui.graphics.Color) {
    Canvas(modifier = Modifier.fillMaxWidth().height(64.dp)) {
        val t0 = points.first().first
        val span = (points.last().first - t0).coerceAtLeast(1L).toFloat()
        fun y(rssi: Int) = size.height * (1f - ((rssi.coerceIn(-100, -30) + 100) / 70f))
        drawLine(SentinelColors.BorderSubtle, Offset(0f, size.height), Offset(size.width, size.height), 1f)
        val path = Path()
        points.forEachIndexed { i, (t, rssi) ->
            val x = size.width * ((t - t0) / span)
            if (i == 0) path.moveTo(x, y(rssi)) else path.lineTo(x, y(rssi))
        }
        drawPath(path, color, style = Stroke(width = 2.dp.toPx()))
    }
}
