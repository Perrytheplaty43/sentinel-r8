package com.sentinelr8.ui.hud

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.LocalPolice
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.engine.intelligence.ThreatFusionEngine
import com.sentinelr8.ui.theme.SentinelColors
import com.sentinelr8.ui.theme.SentinelTextStyles
import com.sentinelr8.ui.theme.accentColor
import com.sentinelr8.ui.theme.dimBackgroundColor
import com.sentinelr8.ui.theme.shortLabel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun HudScreen(
    hudState: SentinelHudState,
    onToggleScan: () -> Unit,
    onToggleMasterMute: () -> Unit,
    onToggleWaze: (Boolean) -> Unit,
    onMuteThreat: (String) -> Unit,
    onLockoutThreat: (DetectedThreat) -> Unit,
    onTriggerTestAlert: () -> Unit,
    modifier: Modifier = Modifier
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val context = LocalContext.current

    val combinedThreats = remember(hudState.activeThreats, hudState.wazeAlerts) {
        (hudState.activeThreats + hudState.wazeAlerts).sortedWith(ThreatFusionEngine.HUD_DISPLAY_COMPARATOR)
    }
    val reducedMotion = hudState.settings.reducedMotionHud
    var showThrottleGuide by remember { mutableStateOf(false) }
    val openThrottleGuide = { showThrottleGuide = true }
    if (showThrottleGuide) {
        WifiThrottleGuideDialog(
            onOpenDevOptions = {
                showThrottleGuide = false
                openDeveloperOptions(context)
            },
            onDismiss = { showThrottleGuide = false }
        )
    }

    if (isLandscape) {
        Row(
            modifier = modifier
                .fillMaxSize()
                .background(SentinelColors.PitchBlack)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(0.46f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TopThreatBanner(
                    topThreat = hudState.topThreat,
                    isScanning = hudState.isScanning,
                    masterMuted = hudState.settings.masterMuted,
                    compact = true,
                    reducedMotion = reducedMotion
                )
                HudNotices(hudState = hudState, context = context)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TacticalRadarCanvas(
                        isScanning = hudState.isScanning,
                        threats = combinedThreats,
                        topThreatId = hudState.topThreat?.id,
                        headingDegrees = hudState.headingDegrees,
                        reducedMotion = reducedMotion,
                        modifier = Modifier
                            .fillMaxHeight()
                            .aspectRatio(1f)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(0.54f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryAndControlsStrip(
                    hudState = hudState,
                    onToggleScan = onToggleScan,
                    onToggleMasterMute = onToggleMasterMute,
                    onToggleWaze = onToggleWaze,
                    onTriggerTestAlert = onTriggerTestAlert,
                    onOpenDevOptions = openThrottleGuide
                )
                ActiveThreatsFeed(
                    threats = combinedThreats,
                    isScanning = hudState.isScanning,
                    onMuteThreat = onMuteThreat,
                    onLockoutThreat = onLockoutThreat,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(SentinelColors.PitchBlack)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TopThreatBanner(
                topThreat = hudState.topThreat,
                isScanning = hudState.isScanning,
                masterMuted = hudState.settings.masterMuted,
                compact = false,
                reducedMotion = reducedMotion
            )
            HudNotices(hudState = hudState, context = context)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TacticalRadarCanvas(
                    isScanning = hudState.isScanning,
                    threats = combinedThreats,
                    topThreatId = hudState.topThreat?.id,
                    headingDegrees = hudState.headingDegrees,
                    reducedMotion = reducedMotion,
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(1f)
                )
                SpeedAndHeartbeatColumn(
                    hudState = hudState,
                    onOpenDevOptions = openThrottleGuide,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }

            QuickControlsRow(
                hudState = hudState,
                onToggleScan = onToggleScan,
                onToggleMasterMute = onToggleMasterMute,
                onToggleWaze = onToggleWaze,
                onTriggerTestAlert = onTriggerTestAlert
            )

            ActiveThreatsFeed(
                threats = combinedThreats,
                isScanning = hudState.isScanning,
                onMuteThreat = onMuteThreat,
                onLockoutThreat = onLockoutThreat,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TopThreatBanner(
    topThreat: DetectedThreat?,
    isScanning: Boolean,
    masterMuted: Boolean,
    compact: Boolean,
    reducedMotion: Boolean = false
) {
    // The pulse is a State read only inside draw lambdas, so it re-draws each frame without
    // recomposing the whole banner 60 times a second.
    val pulse: State<Float> = if (reducedMotion) {
        remember { mutableFloatStateOf(1f) }
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "bannerPulse")
        infiniteTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (topThreat?.confidence == ConfidenceLevel.HIGH) 480 else 900,
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulseAlpha"
        )
    }

    val accent by animateColorAsState(
        targetValue = when {
            topThreat != null -> topThreat.category.accentColor()
            isScanning -> SentinelColors.ArmedGreen
            else -> SentinelColors.TextDim
        },
        label = "bannerAccent"
    )

    val threatBg = topThreat?.category?.dimBackgroundColor()
    val borderWidth = if (topThreat != null) 2.dp else 1.dp

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val p = if (topThreat != null) pulse.value else 0f
                val bg = when {
                    threatBg != null -> threatBg.copy(alpha = 0.55f + 0.35f * p)
                    isScanning -> SentinelColors.ArmedGreenDim.copy(alpha = 0.45f)
                    else -> SentinelColors.SurfaceDark
                }
                val strokePx = borderWidth.toPx()
                val corner = CornerRadius(14.dp.toPx())
                drawRoundRect(color = bg, cornerRadius = corner)
                drawRoundRect(
                    color = accent.copy(alpha = if (topThreat != null) 0.45f + 0.55f * p else 0.45f),
                    topLeft = Offset(strokePx / 2f, strokePx / 2f),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    cornerRadius = corner,
                    style = Stroke(width = strokePx)
                )
            },
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent
    ) {
        if (topThreat == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = if (compact) 10.dp else 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Canvas(modifier = Modifier.size(12.dp)) {
                        drawCircle(
                            if (isScanning) SentinelColors.ArmedGreen.copy(alpha = 0.4f + 0.6f * pulse.value)
                            else SentinelColors.TextDim
                        )
                    }
                    Column {
                        Text(
                            text = if (isScanning) "ARMED — ALL CLEAR" else "STANDBY",
                            style = SentinelTextStyles.BannerTitle.copy(
                                fontSize = if (compact) 16.sp else 19.sp
                            ),
                            color = if (isScanning) SentinelColors.ArmedGreen else SentinelColors.TextMuted
                        )
                        Text(
                            text = if (isScanning) "BLE + Wi-Fi + Crowd Telemetry Active" else "Tap START to arm passive RF sweep",
                            style = SentinelTextStyles.TelemetryMonoSmall,
                            color = SentinelColors.TextMuted
                        )
                    }
                }
                if (masterMuted) {
                    StatusBadge(
                        text = "MUTED",
                        color = SentinelColors.RouterAmber,
                        bg = SentinelColors.RouterAmberDim
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = if (compact) 8.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusBadge(
                            text = topThreat.category.shortLabel(),
                            color = SentinelColors.PitchBlack,
                            bg = accent
                        )
                        StatusBadge(
                            text = topThreat.confidence.name,
                            color = topThreat.confidence.accentColor(),
                            bg = SentinelColors.PitchBlack.copy(alpha = 0.65f)
                        )
                    }
                    TrendBadge(trend = topThreat.trend)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = topThreat.displayName,
                            style = SentinelTextStyles.BannerTitle.copy(
                                fontSize = if (compact) 17.sp else 21.sp
                            ),
                            color = SentinelColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append(topThreat.vendor)
                                if (topThreat.source == SignalSource.WAZE && topThreat.distanceMeters != null) {
                                    val miles = topThreat.distanceMeters / 1609.34
                                    append("  •  ${"%.1f".format(miles)} mi")
                                } else {
                                    append("  •  ${topThreat.smoothedRssi.roundToInt()} dBm")
                                }
                            },
                            style = SentinelTextStyles.TelemetryMonoSmall,
                            color = SentinelColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "${topThreat.signalBars}/8",
                        style = SentinelTextStyles.TelemetryMono.copy(fontSize = 18.sp),
                        color = accent
                    )
                }

                SignalStrengthBar(
                    bars = topThreat.signalBars,
                    height = if (compact) 10.dp else 13.dp
                )
            }
        }
    }
}

@Composable
fun SignalStrengthBar(
    bars: Int,
    modifier: Modifier = Modifier,
    height: Dp = 10.dp
) {
    val clamped = bars.coerceIn(0, 8)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        for (i in 1..8) {
            val active = i <= clamped
            val segColor = when {
                i <= 3 -> SentinelColors.ArmedGreen
                i <= 5 -> SentinelColors.RouterAmber
                else -> SentinelColors.PatrolCrimson
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(height)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (active) segColor else SentinelColors.BorderSubtle.copy(alpha = 0.5f))
            )
        }
    }
}

@Composable
private fun TrendBadge(trend: ApproachTrend) {
    val (label, color) = when (trend) {
        ApproachTrend.APPROACHING -> "▲ APPROACHING" to SentinelColors.PatrolCrimson
        ApproachTrend.STEADY -> "● STEADY" to SentinelColors.RouterAmber
        ApproachTrend.RECEDING -> "▼ RECEDING" to SentinelColors.ArmedGreen
    }
    Text(
        text = label,
        style = SentinelTextStyles.PillLabel,
        color = color
    )
}

@Composable
private fun TacticalRadarCanvas(
    isScanning: Boolean,
    threats: List<DetectedThreat>,
    topThreatId: String?,
    headingDegrees: Float,
    reducedMotion: Boolean = false,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "radarSweep")
    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweepAngle"
    )
    val blipPulse by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "blipPulse"
    )

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(SentinelColors.SurfaceDark)
            .border(1.dp, SentinelColors.BorderSubtle, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            val radius = size.minDimension / 2f
            val center = Offset(size.width / 2f, size.height / 2f)

            // 4 concentric proximity rings: IMMEDIATE (25%), NEAR (50%), MID (75%), FAR (100%)
            val ringFractions = listOf(0.25f, 0.50f, 0.75f, 1.0f)
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            ringFractions.forEachIndexed { idx, frac ->
                drawCircle(
                    color = if (idx == 0) SentinelColors.PatrolCrimson.copy(alpha = 0.35f)
                    else SentinelColors.FixedAlprCyan.copy(alpha = 0.18f),
                    radius = radius * frac,
                    center = center,
                    style = Stroke(width = if (idx == 3) 2f else 1.5f, pathEffect = if (idx == 1 || idx == 2) dashEffect else null)
                )
            }

            // Crosshairs
            drawLine(
                color = SentinelColors.FixedAlprCyan.copy(alpha = 0.16f),
                start = Offset(center.x - radius, center.y),
                end = Offset(center.x + radius, center.y),
                strokeWidth = 1.2f
            )
            drawLine(
                color = SentinelColors.FixedAlprCyan.copy(alpha = 0.16f),
                start = Offset(center.x, center.y - radius),
                end = Offset(center.x, center.y + radius),
                strokeWidth = 1.2f
            )

            // Rotating radar sweep wedge when scanning
            if (isScanning && !reducedMotion) {
                rotate(degrees = sweepAngle, pivot = center) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            0.0f to Color.Transparent,
                            0.78f to Color.Transparent,
                            0.96f to SentinelColors.ArmedGreen.copy(alpha = 0.25f),
                            1.0f to SentinelColors.ArmedGreen.copy(alpha = 0.65f)
                        ),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = true,
                        topLeft = Offset(center.x - radius, center.y - radius),
                        size = Size(radius * 2f, radius * 2f)
                    )
                    drawLine(
                        color = SentinelColors.ArmedGreen.copy(alpha = 0.85f),
                        start = center,
                        end = Offset(center.x + radius, center.y),
                        strokeWidth = 2.5f
                    )
                }
            }

            // Center vehicle dot
            drawCircle(
                color = SentinelColors.TextPrimary,
                radius = 4.5f,
                center = center
            )

            // Threat blips
            val pulseNow = if (reducedMotion) 1f else blipPulse
            threats.filterNot { it.isLockedOut }.forEach { threat ->
                val ringNorm = (1f - ((threat.signalBars.coerceIn(1, 8) - 1) / 7f) * 0.78f).coerceIn(0.18f, 0.94f)
                val color = threat.category.accentColor()
                val isTop = threat.id == topThreatId
                if (threat.bearingDegrees == null) {
                    // BLE / Wi-Fi give range (signal strength) but no direction: draw a range ring
                    // rather than a dot at an invented bearing.
                    drawCircle(
                        color = color.copy(alpha = if (threat.isMuted) 0.3f else if (isTop) 0.5f + 0.5f * pulseNow else 0.55f),
                        radius = radius * ringNorm,
                        center = center,
                        style = Stroke(width = if (isTop) 4f else 2.5f)
                    )
                    return@forEach
                }
                val angleDeg = ((threat.bearingDegrees - headingDegrees - 90.0) % 360.0).toFloat()
                val rad = angleDeg * (PI / 180.0)
                val bx = center.x + (radius * ringNorm * cos(rad)).toFloat()
                val by = center.y + (radius * ringNorm * sin(rad)).toFloat()
                val blipPos = Offset(bx, by)

                // Outer glow halo
                drawCircle(
                    color = color.copy(alpha = if (isTop) 0.45f * pulseNow else 0.25f),
                    radius = if (isTop) 16f else 11f,
                    center = blipPos
                )
                // Core blip
                drawCircle(
                    color = if (threat.isMuted) color.copy(alpha = 0.45f) else color,
                    radius = if (isTop) 7f else 5f,
                    center = blipPos
                )
            }
        }

        // Subtle ring range markers
        Text(
            text = "FAR",
            style = SentinelTextStyles.PillLabel.copy(fontSize = 8.sp),
            color = SentinelColors.TextDim,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp)
        )
        Text(
            text = "NEAR",
            style = SentinelTextStyles.PillLabel.copy(fontSize = 8.sp),
            color = SentinelColors.TextDim,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 6.dp)
        )
    }
}

@Composable
private fun SpeedAndHeartbeatColumn(
    hudState: SentinelHudState,
    onOpenDevOptions: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Speed & Quiet Ride card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = SentinelColors.SurfaceDark,
            border = BorderStroke(1.dp, SentinelColors.BorderSubtle)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "GPS SPEED",
                        style = SentinelTextStyles.PillLabel,
                        color = SentinelColors.TextMuted
                    )
                    Text(
                        text = if (hudState.headingValid) headingToCardinal(hudState.headingDegrees) else "—",
                        style = SentinelTextStyles.TelemetryMonoSmall,
                        color = SentinelColors.FixedAlprCyan
                    )
                }
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = hudState.speedMph.roundToInt().toString(),
                        style = SentinelTextStyles.SpeedReadout,
                        color = SentinelColors.TextPrimary
                    )
                    Text(
                        text = "MPH",
                        style = SentinelTextStyles.SpeedUnit,
                        color = SentinelColors.TextMuted,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                if (hudState.quietRideActive) {
                    StatusBadge(
                        text = "QUIET RIDE <${hudState.settings.quietRideMph}",
                        color = SentinelColors.FixedAlprCyan,
                        bg = SentinelColors.FixedAlprCyanDim
                    )
                }
            }
        }

        // BLE & Wi-Fi Heartbeat Pills
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HeartbeatPill(
                    label = "BLE",
                    count = hudState.blePacketsCount,
                    active = hudState.bleActive,
                    modifier = Modifier.weight(1f)
                )
                HeartbeatPill(
                    label = "WIFI",
                    count = hudState.wifiScansCount,
                    active = hudState.wifiActive,
                    modifier = Modifier.weight(1f)
                )
            }
            if (hudState.wifiThrottledDetected) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenDevOptions),
                    shape = RoundedCornerShape(8.dp),
                    color = SentinelColors.RouterAmberDim,
                    border = BorderStroke(1.dp, SentinelColors.RouterAmber)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = "Wi-Fi Throttled",
                            tint = SentinelColors.RouterAmber,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "WI-FI THROTTLED • TAP FOR FIX",
                            style = SentinelTextStyles.PillLabel.copy(fontSize = 9.sp),
                            color = SentinelColors.RouterAmber,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryAndControlsStrip(
    hudState: SentinelHudState,
    onToggleScan: () -> Unit,
    onToggleMasterMute: () -> Unit,
    onToggleWaze: (Boolean) -> Unit,
    onTriggerTestAlert: () -> Unit,
    onOpenDevOptions: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SentinelColors.SurfaceDark,
                border = BorderStroke(1.dp, SentinelColors.BorderSubtle)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = hudState.speedMph.roundToInt().toString(),
                        style = SentinelTextStyles.SpeedReadout.copy(fontSize = 26.sp, lineHeight = 28.sp),
                        color = SentinelColors.TextPrimary,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "MPH ${if (hudState.headingValid) headingToCardinal(hudState.headingDegrees) else "—"}",
                        style = SentinelTextStyles.SpeedUnit,
                        color = SentinelColors.TextMuted,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
            }
            HeartbeatPill(
                label = "BLE",
                count = hudState.blePacketsCount,
                active = hudState.bleActive,
                modifier = Modifier.weight(1f)
            )
            HeartbeatPill(
                label = "WIFI",
                count = hudState.wifiScansCount,
                active = hudState.wifiActive,
                modifier = Modifier.weight(1f)
            )
        }
        if (hudState.quietRideActive || hudState.wifiThrottledDetected) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (hudState.quietRideActive) {
                    StatusBadge(
                        text = "QUIET RIDE",
                        color = SentinelColors.FixedAlprCyan,
                        bg = SentinelColors.FixedAlprCyanDim
                    )
                }
                if (hudState.wifiThrottledDetected) {
                    Surface(
                        modifier = Modifier.clickable(onClick = onOpenDevOptions),
                        shape = RoundedCornerShape(8.dp),
                        color = SentinelColors.RouterAmberDim,
                        border = BorderStroke(1.dp, SentinelColors.RouterAmber)
                    ) {
                        Text(
                            text = "WI-FI THROTTLED • TAP FOR FIX",
                            style = SentinelTextStyles.PillLabel,
                            color = SentinelColors.RouterAmber,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
        QuickControlsRow(
            hudState = hudState,
            onToggleScan = onToggleScan,
            onToggleMasterMute = onToggleMasterMute,
            onToggleWaze = onToggleWaze,
            onTriggerTestAlert = onTriggerTestAlert
        )
    }
}

@Composable
private fun QuickControlsRow(
    hudState: SentinelHudState,
    onToggleScan: () -> Unit,
    onToggleMasterMute: () -> Unit,
    onToggleWaze: (Boolean) -> Unit,
    onTriggerTestAlert: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Button(
            onClick = onToggleScan,
            modifier = Modifier.weight(1.35f).height(48.dp),
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (hudState.isScanning) SentinelColors.PatrolCrimson else SentinelColors.ArmedGreen,
                contentColor = if (hudState.isScanning) Color.White else SentinelColors.PitchBlack
            )
        ) {
            Icon(
                imageVector = if (hudState.isScanning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = if (hudState.isScanning) "STOP" else "START",
                style = SentinelTextStyles.TelemetryMono.copy(fontWeight = FontWeight.Black)
            )
        }

        // Master Mute Toggle
        val muted = hudState.settings.masterMuted
        Surface(
            modifier = Modifier
                .weight(0.85f)
                .height(48.dp)
                .clickable(onClick = onToggleMasterMute),
            shape = RoundedCornerShape(10.dp),
            color = if (muted) SentinelColors.RouterAmberDim else SentinelColors.ElevatedCard,
            border = BorderStroke(1.dp, if (muted) SentinelColors.RouterAmber else SentinelColors.BorderSubtle)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = "Master Mute",
                    tint = if (muted) SentinelColors.RouterAmber else SentinelColors.TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (muted) "MUTED" else "AUDIO",
                    style = SentinelTextStyles.PillLabel,
                    color = if (muted) SentinelColors.RouterAmber else SentinelColors.TextPrimary
                )
            }
        }

        // Waze Live Toggle
        val wazeOn = hudState.settings.wazeEnabled
        Surface(
            modifier = Modifier
                .weight(0.85f)
                .height(48.dp)
                .clickable { onToggleWaze(!wazeOn) },
            shape = RoundedCornerShape(10.dp),
            color = if (wazeOn) SentinelColors.WazeBlueDim else SentinelColors.ElevatedCard,
            border = BorderStroke(1.dp, if (wazeOn) SentinelColors.WazeBlue else SentinelColors.BorderSubtle)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocalPolice,
                    contentDescription = "Waze Live",
                    tint = if (wazeOn) SentinelColors.WazeBlue else SentinelColors.TextMuted,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "WAZE",
                    style = SentinelTextStyles.PillLabel,
                    color = if (wazeOn) SentinelColors.WazeBlue else SentinelColors.TextMuted
                )
            }
        }

        // Subtle Test Alert trigger
        Surface(
            modifier = Modifier
                .size(48.dp)
                .clickable(onClick = onTriggerTestAlert),
            shape = RoundedCornerShape(10.dp),
            color = SentinelColors.ElevatedCard,
            border = BorderStroke(1.dp, SentinelColors.BorderSubtle)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.BugReport,
                    contentDescription = "Test Alert",
                    tint = SentinelColors.TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun HeartbeatPill(
    label: String,
    count: Long,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = SentinelColors.SurfaceDark,
        border = BorderStroke(
            1.dp,
            if (active) SentinelColors.ArmedGreen.copy(alpha = 0.5f) else SentinelColors.BorderSubtle
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (active) SentinelColors.ArmedGreen else SentinelColors.TextDim)
                )
                Text(
                    text = label,
                    style = SentinelTextStyles.PillLabel,
                    color = if (active) SentinelColors.TextPrimary else SentinelColors.TextMuted,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = formatCompactCount(count),
                style = SentinelTextStyles.TelemetryMonoSmall,
                color = SentinelColors.TextMuted,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip
            )
        }
    }
}

@Composable
private fun ActiveThreatsFeed(
    threats: List<DetectedThreat>,
    isScanning: Boolean,
    onMuteThreat: (String) -> Unit,
    onLockoutThreat: (DetectedThreat) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ACTIVE SIGNALS (${threats.size})",
                style = SentinelTextStyles.PillLabel,
                color = SentinelColors.TextMuted
            )
            Text(
                text = "TAP AGAIN TO UNDO",
                style = SentinelTextStyles.PillLabel.copy(fontSize = 9.sp),
                color = SentinelColors.TextDim
            )
        }

        if (threats.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(12.dp),
                color = SentinelColors.SurfaceDark,
                border = BorderStroke(1.dp, SentinelColors.BorderSubtle)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = if (isScanning) SentinelColors.ArmedGreen.copy(alpha = 0.6f) else SentinelColors.TextDim,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (isScanning) "No matched RF or crowd threats in range" else "Scanner idle",
                        style = SentinelTextStyles.TelemetryMonoSmall,
                        color = SentinelColors.TextMuted
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 6.dp)
            ) {
                items(threats, key = { it.id }) { threat ->
                    ThreatFeedCard(
                        threat = threat,
                        onMute = { onMuteThreat(threat.macOrId) },
                        onLockout = { onLockoutThreat(threat) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ThreatFeedCard(
    threat: DetectedThreat,
    onMute: () -> Unit,
    onLockout: () -> Unit
) {
    val accent = threat.category.accentColor()
    val dimmed = threat.isLockedOut || threat.isMuted

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = if (dimmed) SentinelColors.SurfaceDark else SentinelColors.ElevatedCard,
        border = BorderStroke(
            1.dp,
            if (dimmed) SentinelColors.BorderSubtle else accent.copy(alpha = 0.5f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Left color indicator bar
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(48.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (dimmed) SentinelColors.TextDim else accent)
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = when (threat.source) {
                            SignalSource.BLE -> Icons.AutoMirrored.Rounded.BluetoothSearching
                            SignalSource.WIFI -> Icons.Rounded.Wifi
                            SignalSource.WAZE -> Icons.Rounded.LocalPolice
                        },
                        contentDescription = null,
                        tint = if (dimmed) SentinelColors.TextDim else accent,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = threat.displayName,
                        style = SentinelTextStyles.TelemetryMono.copy(fontSize = 14.sp),
                        color = if (dimmed) SentinelColors.TextMuted else SentinelColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (threat.isLockedOut) {
                        StatusBadge("LOCKED", SentinelColors.TextMuted, SentinelColors.BorderSubtle)
                    } else if (threat.isMuted) {
                        StatusBadge("MUTED", SentinelColors.RouterAmber, SentinelColors.RouterAmberDim)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${threat.vendor} • ${threat.macOrId.take(17)}",
                        style = SentinelTextStyles.TelemetryMonoSmall,
                        color = SentinelColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = if (threat.source == SignalSource.WAZE && threat.distanceMeters != null) {
                            "${"%.1f".format(threat.distanceMeters / 1609.34)} mi"
                        } else {
                            "${threat.smoothedRssi.roundToInt()} dBm"
                        },
                        style = SentinelTextStyles.TelemetryMonoSmall,
                        color = if (dimmed) SentinelColors.TextDim else accent
                    )
                }

                val evidence = buildString {
                    threat.observedName?.takeIf { it.isNotBlank() }?.let { append("\"").append(it.take(32)).append("\"") }
                    threat.matchEvidence?.let {
                        if (isNotEmpty()) append(" · ")
                        append("matched ").append(it)
                    }
                    if (threat.source != SignalSource.WAZE && threat.peakRssi > threat.rawRssi) {
                        if (isNotEmpty()) append(" · ")
                        append("peak ").append(threat.peakRssi).append(" dBm")
                    }
                }
                if (evidence.isNotEmpty()) {
                    Text(
                        text = evidence,
                        style = SentinelTextStyles.TelemetryMonoSmall.copy(fontSize = 10.sp),
                        color = SentinelColors.TextDim,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                SignalStrengthBar(bars = threat.signalBars, height = 5.dp)
            }

            // 1-tap Mute & Lockout buttons
            Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                IconButton(
                    onClick = onMute,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (threat.isMuted) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = if (threat.isMuted) "Unmute threat" else "Mute threat for 5 minutes",
                        tint = if (threat.isMuted) SentinelColors.RouterAmber else SentinelColors.TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (threat.source != SignalSource.WAZE) {
                    IconButton(
                        onClick = onLockout,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Block,
                            contentDescription = if (threat.isLockedOut) "Remove lockout" else "Lock out here",
                            tint = if (threat.isLockedOut) SentinelColors.FixedAlprCyan else SentinelColors.TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

/** Actionable problems that silently break detection: location off, battery restrictions, queued lockouts. */
@Composable
private fun HudNotices(hudState: SentinelHudState, context: Context) {
    val notices = buildList {
        if (hudState.isScanning && !hudState.locationServicesEnabled) {
            add(Triple("LOCATION IS OFF • NO WI-FI RESULTS, NO LOCKOUTS • TAP TO TURN ON", Icons.Rounded.LocationOff) {
                launchSettings(context, Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            })
        }
        if (hudState.isScanning && !hudState.batteryUnrestricted) {
            add(Triple("BATTERY OPTIMIZED • SCANS MAY STOP • TAP: SET SENTINEL TO \"UNRESTRICTED\"", Icons.Rounded.BatteryAlert) {
                launchSettings(context, Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            })
        }
        if (hudState.pendingLockoutCount > 0) {
            add(Triple("${hudState.pendingLockoutCount} LOCKOUT(S) WAITING FOR A GPS FIX", Icons.Rounded.Block) {})
        }
    }
    if (notices.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        notices.forEach { (text, icon, action) ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = action),
                shape = RoundedCornerShape(8.dp),
                color = SentinelColors.RouterAmberDim,
                border = BorderStroke(1.dp, SentinelColors.RouterAmber)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(icon, contentDescription = null, tint = SentinelColors.RouterAmber, modifier = Modifier.size(16.dp))
                    Text(
                        text = text,
                        style = SentinelTextStyles.PillLabel,
                        color = SentinelColors.RouterAmber,
                        maxLines = 2
                    )
                }
            }
        }
    }
}

@Composable
private fun WifiThrottleGuideDialog(onOpenDevOptions: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Wi-Fi scans are throttled") },
        text = {
            Text(
                "Android limits apps to 4 Wi-Fi scans every 2 minutes, so Wi-Fi detections arrive late. " +
                    "To remove the limit:\n\n" +
                    "1. Settings > About phone > tap Build number 7 times (enables Developer options).\n" +
                    "2. Settings > System > Developer options > Networking.\n" +
                    "3. Turn OFF \"Wi-Fi scan throttling\".\n\n" +
                    "Until then Sentinel slows to one Wi-Fi scan every 30 s. BLE is unaffected."
            )
        },
        confirmButton = { TextButton(onClick = onOpenDevOptions) { Text("DEVELOPER OPTIONS") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CLOSE") } }
    )
}

private fun launchSettings(context: Context, action: String) {
    val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }.onFailure {
        runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

@Composable
fun StatusBadge(text: String, color: Color, bg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            style = SentinelTextStyles.PillLabel,
            color = color
        )
    }
}

private fun headingToCardinal(degrees: Float): String {
    val dirs = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    val idx = (((degrees % 360f) + 360f) % 360f / 45f).roundToInt() % 8
    return dirs[idx]
}

private fun formatCompactCount(count: Long): String = when {
    count >= 10_000 -> "${count / 1000}k"
    count >= 1_000 -> "${"%.1f".format(count / 1000.0)}k"
    else -> count.toString()
}

fun openDeveloperOptions(context: Context) {
    val devIntent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(devIntent)
    } catch (_: Exception) {
        val fallback = Intent(Settings.ACTION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(fallback)
        } catch (_: Exception) {
            // No-op if settings unavailable
        }
    }
}
