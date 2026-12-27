package com.sentinelr8.ui.hud

import com.sentinelr8.domain.model.AudioMode
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.sentinelr8.ui.overlay.FloatingOverlayPolicy
import com.sentinelr8.Edition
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
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.LocalPolice
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import com.sentinelr8.service.SentinelServiceController
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.DirectionEstimate
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.RelativeDirection
import com.sentinelr8.domain.model.RouteRelevance
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.engine.intelligence.PatrolCarPrivacy
import com.sentinelr8.engine.intelligence.ThreatFusionEngine
import com.sentinelr8.engine.readiness.ReadinessCheck
import com.sentinelr8.engine.r8.R8MuteCodes
import com.sentinelr8.ui.logs.captureAndShareRawRf
import com.sentinelr8.ui.theme.SentinelColors
import com.sentinelr8.ui.theme.SentinelTextStyles
import com.sentinelr8.ui.theme.accentColor
import com.sentinelr8.ui.theme.dimBackgroundColor
import com.sentinelr8.ui.theme.shortLabel
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun HudScreen(
    hudState: SentinelHudState,
    onToggleScan: () -> Unit,
    onToggleMasterMute: () -> Unit,
    onToggleCrowd: (Boolean) -> Unit,
    onMuteThreat: (String) -> Unit,
    onLockoutThreat: (DetectedThreat) -> Unit,
    onTriggerTestAlert: () -> Unit,
    modifier: Modifier = Modifier,
    onMarkNotPolice: (DetectedThreat) -> Unit = {}
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val context = LocalContext.current

    val combinedThreats = remember(hudState.activeThreats, hudState.crowdAlerts, hudState.aircraftAlerts) {
        (hudState.activeThreats + hudState.crowdAlerts + hudState.aircraftAlerts)
            .sortedWith(ThreatFusionEngine.HUD_DISPLAY_COMPARATOR)
    }
    val reducedMotion = hudState.settings.reducedMotionHud || hudState.powerState.plan.reducedMotion
    // Off-route crowd reports stay in the list (dimmed) but never take over the banner.
    val bannerThreat = hudState.topThreat?.takeIf { it.routeRelevance != RouteRelevance.OFF_ROUTE_MUTED }
    val armedSources = HudStatusText.armedSourcesLabel(
        crowd = hudState.settings.crowdEnabled,
        r8 = hudState.settings.unidenR8Enabled,
        air = hudState.settings.adsbEnabled,
        ble = !hudState.bluetoothOff,
        wifi = !hudState.wifiScanningOff
    )
    var showThrottleGuide by remember { mutableStateOf(false) }
    // Alert detail sheet: the id of the card that was tapped, while that alert is still listed.
    var detailId by rememberSaveable { mutableStateOf<String?>(null) }
    val detailThreat = detailId?.let { id -> combinedThreats.firstOrNull { it.id == id } }
    LaunchedEffect(detailId, detailThreat == null) {
        if (detailId != null && detailThreat == null) detailId = null
    }
    detailThreat?.let { t ->
        ThreatDetailSheet(
            threat = t,
            hudState = hudState,
            onSayIt = { SentinelServiceController.speakWhatIsIt(t.id) },
            onDismiss = { detailId = null }
        )
    }
    val openDetails: (DetectedThreat) -> Unit = { detailId = it.id }
    val openThrottleGuide = { showThrottleGuide = true }
    if (showThrottleGuide) {
        WifiThrottleGuideDialog(
            onOpenDevOptions = {
                showThrottleGuide = false
                openDeveloperOptions(context)
            },
            onDismiss = { showThrottleGuide = false },
            onDontShowAgain = {
                showThrottleGuide = false
                NewUserHints.dismissWifiSpeed(context)
            }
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
                    topThreat = bannerThreat,
                    isScanning = hudState.isScanning,
                    masterMuted = hudState.settings.masterMuted,
                    compact = true,
                    reducedMotion = reducedMotion,
                    armedSources = armedSources,
                    areaActivity = hudState.areaActivity
                )
                HudNotices(hudState = hudState, context = context)
                ReadinessNotice(hudState = hudState, context = context)
                PowerNotice(hudState = hudState)
                AreaActivityNotice(hudState = hudState)
                SceneNotice(hudState = hudState)
                PatrolSpotNotice(hudState = hudState)
                R8HistoryNotices(hudState = hudState)
                WhatIsItButton(hudState = hudState)
                if (com.sentinelr8.engine.diagnostics.DevPins.enabled) {
                    // The experimental build: the developer's road map in place of the circle.
                    com.sentinelr8.ui.dev.SourcePinsMap(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        upright = false
                    )
                } else
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TacticalRadarCanvas(
                        isScanning = hudState.isScanning,
                        threats = combinedThreats,
                        topThreatId = bannerThreat?.id,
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
                    onToggleCrowd = onToggleCrowd,
                    onTriggerTestAlert = onTriggerTestAlert,
                    onOpenDevOptions = openThrottleGuide
                )
                com.sentinelr8.ui.dev.SourcePinsRows()
                ActiveThreatsFeed(
                    quietBelowMph = hudState.settings.quietRideMph.takeIf { hudState.settings.quietRideEnabled },
                    threats = combinedThreats,
                    isScanning = hudState.isScanning,
                    onMuteThreat = onMuteThreat,
                    onLockoutThreat = onLockoutThreat,
                    reducedMotion = reducedMotion,
                    modifier = Modifier.weight(1f),
                    onMarkNotPolice = onMarkNotPolice,
                    r8MuteStatus = hudState.r8MuteStatus,
                    onOpenDetails = openDetails,
                    seenBefore = if (hudState.settings.seenBeforeEnabled) hudState.seenBefore else emptyMap(),
                    onFootIds = hudState.onFootIds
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
                topThreat = bannerThreat,
                isScanning = hudState.isScanning,
                masterMuted = hudState.settings.masterMuted,
                compact = false,
                reducedMotion = reducedMotion,
                armedSources = armedSources,
                areaActivity = hudState.areaActivity
            )
            HudNotices(hudState = hudState, context = context)
            ReadinessNotice(hudState = hudState, context = context)
            PowerNotice(hudState = hudState)
            AreaActivityNotice(hudState = hudState)
            SceneNotice(hudState = hudState)
            PatrolSpotNotice(hudState = hudState)
            R8HistoryNotices(hudState = hudState)
            WhatIsItButton(hudState = hudState)

            if (com.sentinelr8.engine.diagnostics.DevPins.enabled) {
                // The experimental build (the one with the drive recorder): the developer's road map is the
                // screen. It has the full width and all the height that can be spared; the speed, what is
                // scanning and a plate for each alert float over its right, clear of the road. The app's own
                // banner, notices and controls are as they were; its list of alerts is one line while empty.
                com.sentinelr8.ui.dev.SourcePinsStage(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(2.4f),
                    corner = { DevCorner(hudState = hudState, onOpenDevOptions = openThrottleGuide) }
                )
            } else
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
                    topThreatId = bannerThreat?.id,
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
                onToggleCrowd = onToggleCrowd,
                onTriggerTestAlert = onTriggerTestAlert
            )

            // The alerts on the map have their plates on it; under it only the test transmitter and the last message.
            com.sentinelr8.ui.dev.SourcePinsRows(alerts = false)
            if (com.sentinelr8.engine.diagnostics.DevPins.enabled && combinedThreats.isEmpty()) {
                // Nothing to list: one line, so that the map above has the height.
                Text(
                    text = HudStatusText.feedHeader(combinedThreats) + (if (hudState.isScanning) "  ·  nothing matched in range" else "  ·  scanner idle"),
                    style = SentinelTextStyles.PillLabel,
                    color = SentinelColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else
            ActiveThreatsFeed(
                quietBelowMph = hudState.settings.quietRideMph.takeIf { hudState.settings.quietRideEnabled },
                threats = combinedThreats,
                isScanning = hudState.isScanning,
                onMuteThreat = onMuteThreat,
                onLockoutThreat = onLockoutThreat,
                reducedMotion = reducedMotion,
                modifier = Modifier.weight(1f),
                onMarkNotPolice = onMarkNotPolice,
                r8MuteStatus = hudState.r8MuteStatus,
                onOpenDetails = openDetails,
                seenBefore = if (hudState.settings.seenBeforeEnabled) hudState.seenBefore else emptyMap(),
                onFootIds = hudState.onFootIds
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
    reducedMotion: Boolean = false,
    /** Idle ARMED subtitle: the sources that are actually on ("BLE + Wi-Fi + Crowd + Air"). */
    armedSources: String = "BLE + Wi-Fi",
    /** The area notice is showing below: "all clear" would contradict it. */
    areaActivity: Boolean = false
) {
    // A silent RF track fades: it is still listed (it may come back) but is no longer live.
    val staleTop = topThreat?.isStale == true
    // The pulse is a State read only inside draw lambdas, so it re-draws each frame without
    // recomposing the whole banner 60 times a second. It only runs while something reads it (a
    // live threat, or the ARMED dot while scanning): an idle STANDBY banner or a stale track
    // must not keep requesting frames.
    val pulseNeeded = !reducedMotion && (if (topThreat != null) !staleTop else isScanning)
    val pulse: State<Float> = if (!pulseNeeded) {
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
            .alpha(if (staleTop) STALE_ALPHA else 1f)
            .drawBehind {
                val p = if (topThreat != null && !staleTop) pulse.value else 0f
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
                            text = if (!isScanning) "STANDBY" else if (areaActivity) "STAY ALERT" else FloatingOverlayPolicy.ALL_CLEAR_TITLE,
                            style = SentinelTextStyles.BannerTitle.copy(
                                fontSize = if (compact) 16.sp else 19.sp
                            ),
                            color = if (isScanning) SentinelColors.ArmedGreen else SentinelColors.TextMuted
                        )
                        Text(
                            text = if (isScanning) "$armedSources Active" else if (Edition.GUIDES_NEW_USERS) "Tap START before you drive" else "Tap START to arm passive RF sweep",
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
            val isCrowdTop = topThreat.source == SignalSource.CROWD
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = if (compact) 8.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    R8ArrowCluster(
                        direction = topThreat.direction,
                        accent = accent,
                        // A track silent for 8 s+ is not "fast closing" any more: no urgent pulse.
                        reducedMotion = reducedMotion || staleTop
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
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
                                // A crowd report's confidence is a guess from its type: only HIGH says anything.
                                if (!topThreat.isStale && (!isCrowdTop || topThreat.confidence == ConfidenceLevel.HIGH)) {
                                    StatusBadge(
                                        text = topThreat.confidence.name,
                                        color = topThreat.confidence.accentColor(),
                                        bg = SentinelColors.PitchBlack.copy(alpha = 0.65f)
                                    )
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (topThreat.isStale) {
                                    StatusBadge(
                                        text = HudStatusText.lastHeard(topThreat.silentForMs),
                                        color = SentinelColors.TextMuted,
                                        bg = SentinelColors.PitchBlack.copy(alpha = 0.65f)
                                    )
                                }
                                if (topThreat.isOrbiting) {
                                    OrbitingBadge(reducedMotion = reducedMotion)
                                }
                                if (topThreat.enforcementCorroborated) {
                                    StatusBadge(
                                        text = "CONFIRMED",
                                        color = SentinelColors.PitchBlack,
                                        bg = SentinelColors.PatrolCrimson
                                    )
                                }
                                topThreat.pacingForMs?.let {
                                    StatusBadge(
                                        text = HudStatusText.pacingLabel(it),
                                        color = SentinelColors.PitchBlack,
                                        bg = SentinelColors.PatrolCrimson
                                    )
                                }
                                if (topThreat.passed) {
                                    StatusBadge(
                                        text = "PASSED",
                                        color = SentinelColors.PitchBlack,
                                        bg = SentinelColors.TextSecondary
                                    )
                                } else if (!topThreat.isStale) {
                                    TrendBadge(trend = topThreat.trend)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    // A screen reader announces a new top alert by its name.
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                    text = topThreat.displayName,
                                    style = SentinelTextStyles.BannerTitle.copy(
                                        fontSize = if (compact) 16.sp else 20.sp
                                    ),
                                    color = SentinelColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(topThreat.vendor)
                                        if (topThreat.source == SignalSource.ADSB) {
                                            // Aircraft: altitude, never a made-up dBm figure.
                                            HudStatusText.altitudeLabel(topThreat.altitudeFeet)?.let { append("  •  ").append(it) }
                                        } else if (topThreat.source != SignalSource.CROWD &&
                                            topThreat.source != SignalSource.LOCAL_MAP &&
                                            topThreat.source != SignalSource.UNIDEN_R8
                                        ) {
                                            if (!topThreat.rangeHidden) append("  •  ${topThreat.smoothedRssi.roundToInt()} dBm")
                                        } else if (isCrowdTop) {
                                            append("  •  ${HudStatusText.crowdLabel(topThreat.subtype)}")
                                        } else if (!topThreat.subtype.isNullOrBlank()) {
                                            append("  •  ${topThreat.subtype}")
                                        }
                                    },
                                    style = SentinelTextStyles.TelemetryMonoSmall,
                                    color = SentinelColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (topThreat.source == SignalSource.ADSB) {
                                    HudStatusText.aircraftIdLabel(topThreat.registration, topThreat.aircraftType)?.let { id ->
                                        Text(
                                            text = id,
                                            style = SentinelTextStyles.TelemetryMonoSmall,
                                            color = accent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            val distanceLabel = topThreat.distanceEstimate?.formatDisplay()
                            // Crowd reports have no signal: the report's age replaces the n/8 bar count.
                            val barsOrAge = if (isCrowdTop) {
                                HudStatusText.reportAge(System.currentTimeMillis() - topThreat.firstSeenMs)
                            } else {
                                "${topThreat.signalBars}/8"
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                if (distanceLabel != null) {
                                    Text(
                                        text = distanceLabel,
                                        style = SentinelTextStyles.TelemetryMono.copy(
                                            fontSize = if (compact) 14.sp else 16.sp,
                                            fontWeight = FontWeight.Black
                                        ),
                                        color = SentinelColors.TextPrimary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = barsOrAge,
                                        style = SentinelTextStyles.TelemetryMonoSmall.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = accent,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                } else {
                                    Text(
                                        text = barsOrAge,
                                        style = SentinelTextStyles.TelemetryMono.copy(fontSize = if (isCrowdTop) 14.sp else 18.sp),
                                        color = accent,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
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
private fun R8ArrowCluster(
    direction: DirectionEstimate,
    accent: Color,
    reducedMotion: Boolean = false,
    modifier: Modifier = Modifier
) {
    val rel = direction.relative
    val needsPulse = !reducedMotion && (
        (direction.isFastClosing && (rel == RelativeDirection.AHEAD || rel == RelativeDirection.AHEAD_LEFT || rel == RelativeDirection.AHEAD_RIGHT)) ||
            rel == RelativeDirection.PACING
        )
    val pulseState: State<Float> = if (needsPulse) {
        val transition = rememberInfiniteTransition(label = "r8ArrowPulse")
        transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (rel == RelativeDirection.PACING) 550 else 260,
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Reverse
            ),
            label = "r8ArrowAlpha"
        )
    } else {
        remember { mutableFloatStateOf(1f) }
    }

    val sourceTag = when (direction.source) {
        DirectionSource.EXACT_GPS -> "GPS"
        DirectionSource.KINEMATIC_RF -> "RF"
        DirectionSource.UNIDEN_R8 -> "R8"
        DirectionSource.DUAL_NODE_ARRAY -> "2X"
        DirectionSource.NONE -> "—"
    }

    val litUp = rel == RelativeDirection.AHEAD || rel == RelativeDirection.AHEAD_LEFT || rel == RelativeDirection.AHEAD_RIGHT
    val litDown = rel == RelativeDirection.BEHIND
    val litLeft = rel == RelativeDirection.AHEAD_LEFT || rel == RelativeDirection.BESIDE
    val litRight = rel == RelativeDirection.AHEAD_RIGHT || rel == RelativeDirection.BESIDE
    val isPacing = rel == RelativeDirection.PACING
    val isUnknown = rel == RelativeDirection.UNKNOWN

    val borderColor = when {
        isPacing -> SentinelColors.RouterAmber.copy(alpha = 0.55f)
        !isUnknown -> accent.copy(alpha = 0.5f)
        else -> SentinelColors.BorderSubtle
    }

    Box(
        modifier = modifier
            .size(56.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(SentinelColors.PitchBlack)
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .padding(top = 4.dp, bottom = 3.dp, start = 4.dp, end = 4.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    // The arrow geometry depends only on the size: it is built once per size here,
                    // not re-allocated on every frame of the fast-closing / pacing pulse.
                    .drawWithCache {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val minDim = size.width.coerceAtMost(size.height)
                        val pad = 1.dp.toPx()
                        val dimOutline = SentinelColors.BorderActive.copy(alpha = 0.5f)
                        val litColor = accent

                        // Density-independent arrow dimensions scaled to fit the cluster cleanly at any DPI.
                        val arrowDepth = (minDim * 0.27f).coerceIn(6.dp.toPx(), 10.dp.toPx())
                        val arrowHalfBase = arrowDepth * 0.72f
                        val glowStroke = 3.dp.toPx()
                        val dimStroke = 1.dp.toPx()

                        // Up arrow (12 o'clock)
                        val upPath = Path().apply {
                            moveTo(cx, pad)
                            lineTo(cx + arrowHalfBase, pad + arrowDepth)
                            lineTo(cx - arrowHalfBase, pad + arrowDepth)
                            close()
                        }
                        // Down arrow (6 o'clock)
                        val downPath = Path().apply {
                            moveTo(cx, size.height - pad)
                            lineTo(cx + arrowHalfBase, size.height - pad - arrowDepth)
                            lineTo(cx - arrowHalfBase, size.height - pad - arrowDepth)
                            close()
                        }
                        // Left arrow (9 o'clock)
                        val leftPath = Path().apply {
                            moveTo(pad, cy)
                            lineTo(pad + arrowDepth, cy - arrowHalfBase)
                            lineTo(pad + arrowDepth, cy + arrowHalfBase)
                            close()
                        }
                        // Right arrow (3 o'clock)
                        val rightPath = Path().apply {
                            moveTo(size.width - pad, cy)
                            lineTo(size.width - pad - arrowDepth, cy - arrowHalfBase)
                            lineTo(size.width - pad - arrowDepth, cy + arrowHalfBase)
                            close()
                        }

                        // Center indicator geometry: amber ↕ for PACING
                        val tipDepth = (minDim * 0.12f).coerceIn(2.5.dp.toPx(), 4.5.dp.toPx())
                        val tipHalfW = tipDepth * 0.85f
                        val innerClearHalf = ((size.height / 2f) - (pad + arrowDepth) - 2.dp.toPx()).coerceAtLeast(tipDepth)
                        val topY = cy - innerClearHalf
                        val botY = cy + innerClearHalf
                        val paceLineWidth = 2.dp.toPx()
                        val upTip = Path().apply {
                            moveTo(cx, topY)
                            lineTo(cx + tipHalfW, topY + tipDepth)
                            lineTo(cx - tipHalfW, topY + tipDepth)
                            close()
                        }
                        val downTip = Path().apply {
                            moveTo(cx, botY)
                            lineTo(cx + tipHalfW, botY - tipDepth)
                            lineTo(cx - tipHalfW, botY - tipDepth)
                            close()
                        }
                        val unknownDotRadius = (minDim * 0.09f).coerceIn(2.dp.toPx(), 3.5.dp.toPx())

                        onDrawBehind {
                            // The only per-frame read: redraws without rebuilding the cache above.
                            val p = pulseState.value
                            drawR8Arrow(upPath, lit = litUp, color = litColor, alphaScale = p, dimColor = dimOutline, glowWidth = glowStroke, dimWidth = dimStroke)
                            // BEHIND is steady glow (alphaScale = 1f)
                            drawR8Arrow(downPath, lit = litDown, color = litColor, alphaScale = 1f, dimColor = dimOutline, glowWidth = glowStroke, dimWidth = dimStroke)
                            drawR8Arrow(leftPath, lit = litLeft, color = litColor, alphaScale = p, dimColor = dimOutline, glowWidth = glowStroke, dimWidth = dimStroke)
                            drawR8Arrow(rightPath, lit = litRight, color = litColor, alphaScale = p, dimColor = dimOutline, glowWidth = glowStroke, dimWidth = dimStroke)

                            // Center indicator: pulsing amber ↕ for PACING, or dim center dot for UNKNOWN
                            if (isPacing) {
                                val amber = SentinelColors.RouterAmber.copy(alpha = p)
                                drawLine(
                                    color = amber,
                                    start = Offset(cx, topY + tipDepth * 0.6f),
                                    end = Offset(cx, botY - tipDepth * 0.6f),
                                    strokeWidth = paceLineWidth,
                                    cap = StrokeCap.Round
                                )
                                drawPath(upTip, color = amber)
                                drawPath(downTip, color = amber)
                            } else if (isUnknown) {
                                drawCircle(
                                    color = SentinelColors.TextMuted.copy(alpha = 0.7f),
                                    radius = unknownDotRadius,
                                    center = Offset(cx, cy)
                                )
                            }
                        }
                    }
            )

            Text(
                text = sourceTag,
                style = SentinelTextStyles.PillLabel.copy(
                    fontSize = 8.sp,
                    lineHeight = 9.sp,
                    letterSpacing = 0.6.sp
                ),
                color = when (direction.source) {
                    DirectionSource.NONE -> SentinelColors.TextDim
                    DirectionSource.UNIDEN_R8 -> SentinelColors.RadarBandMagenta
                    else -> if (isPacing) SentinelColors.RouterAmber else accent.copy(alpha = 0.9f)
                },
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

private fun DrawScope.drawR8Arrow(
    path: Path,
    lit: Boolean,
    color: Color,
    alphaScale: Float,
    dimColor: Color,
    glowWidth: Float,
    dimWidth: Float
) {
    if (lit) {
        drawPath(
            path = path,
            color = color.copy(alpha = 0.35f * alphaScale),
            style = Stroke(width = glowWidth)
        )
        drawPath(
            path = path,
            color = color.copy(alpha = alphaScale)
        )
    } else {
        drawPath(
            path = path,
            color = dimColor,
            style = Stroke(width = dimWidth)
        )
    }
}

private fun RelativeDirection.compactGlyph(): String = when (this) {
    RelativeDirection.AHEAD -> "▲"
    RelativeDirection.AHEAD_LEFT -> "↖"
    RelativeDirection.AHEAD_RIGHT -> "↗"
    RelativeDirection.BESIDE -> "◀▶"
    RelativeDirection.BEHIND -> "▼"
    RelativeDirection.PACING -> "↕"
    RelativeDirection.UNKNOWN -> "•"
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
        color = color,
        maxLines = 1,
        softWrap = false
    )
}

/**
 * Packet / scan counters change every second; they live in their own flow so only these pills
 * recompose, not the whole HUD.
 */
@Composable
private fun LiveHeartbeatPill(label: String, ble: Boolean, active: Boolean, modifier: Modifier = Modifier) {
    // Lifecycle-aware: no collection (or recomposition) while the activity is in the background.
    val counters by SentinelServiceController.scanCounters.collectAsStateWithLifecycle()
    HeartbeatPill(
        label = label,
        count = if (ble) counters.blePackets else counters.wifiScans,
        active = active,
        modifier = modifier
    )
}

@Composable
private fun TacticalRadarCanvas(
    isScanning: Boolean,
    threats: List<DetectedThreat>,
    topThreatId: String?,
    headingDegrees: Float,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = false
) {
    // The sweep and blip pulse only run while scanning with motion allowed: an idle radar must
    // not request a frame 60 times a second.
    val animate = isScanning && !reducedMotion
    val staticSweep = remember { mutableFloatStateOf(0f) }
    val staticPulse = remember { mutableFloatStateOf(1f) }
    val sweepState: State<Float>
    val pulseState: State<Float>
    if (animate) {
        val infiniteTransition = rememberInfiniteTransition(label = "radarSweep")
        sweepState = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "sweepAngle"
        )
        pulseState = infiniteTransition.animateFloat(
            initialValue = 0.4f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 700, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "blipPulse"
        )
    } else {
        sweepState = staticSweep
        pulseState = staticPulse
    }
    val sweepAngle by sweepState
    val blipPulse by pulseState

    // The sweep redraws this canvas at the display's refresh rate. Everything that does not
    // change between frames is built once here instead of being allocated on every frame.
    val density = LocalDensity.current.density
    val ringDash = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f) }
    // Dashes for the dp-wide strokes (range ring, orbit ring, PACING arcs) are in dp too: 6-8 px
    // dashes under a 12-15 px round-capped stroke merge into a solid line, and PACING's dashed
    // arcs looked the same as a solid BESIDE arc.
    val rangeDash = remember(density) { PathEffect.dashPathEffect(floatArrayOf(6f * density, 4f * density), 0f) }
    val sectorDash = remember(density) { PathEffect.dashPathEffect(floatArrayOf(8f * density, 9f * density), 0f) }
    // One scratch path, re-filled for each marker, instead of new Path objects on every frame.
    val markerPath = remember { Path() }
    val sweepBrush = remember {
        Brush.sweepGradient(
            0.0f to Color.Transparent,
            0.78f to Color.Transparent,
            0.96f to SentinelColors.ArmedGreen.copy(alpha = 0.25f),
            1.0f to SentinelColors.ArmedGreen.copy(alpha = 0.65f)
        )
    }
    val visibleThreats = remember(threats) { threats.filterNot { it.isLockedOut } }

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
            val dashEffect = ringDash
            RADAR_RING_FRACTIONS.forEachIndexed { idx, frac ->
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
                        brush = sweepBrush,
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

            // Center vehicle dot (dp-sized like the markers around it, so it reads at a glance)
            drawCircle(
                color = SentinelColors.TextPrimary,
                radius = 3.5f * density,
                center = center
            )

            // 4-Mode Honest Threat Rendering
            val pulseNow = if (reducedMotion) 1f else blipPulse
            val unknownDash = rangeDash
            visibleThreats.forEach { threat ->
                val ringNorm = (1f - ((threat.signalBars.coerceIn(1, 8) - 1) / 7f) * 0.78f).coerceIn(0.18f, 0.94f)
                val ringRadius = radius * ringNorm
                val color = threat.category.accentColor()
                val isTop = threat.id == topThreatId
                val dir = threat.direction
                val muteScale = when {
                    threat.isMuted -> 0.35f
                    threat.isStale -> STALE_ALPHA
                    else -> 1f
                }
                val arcTopLeft = Offset(center.x - ringRadius, center.y - ringRadius)
                val arcSize = Size(ringRadius * 2f, ringRadius * 2f)

                val exactRelDeg = dir.relativeBearingDeg
                    ?: if (dir.hasExactBearing) threat.bearingDegrees?.let { it - headingDegrees } else null

                when {
                    // Aircraft: true relative bearing, violet plane glyph (ring when orbiting)
                    threat.category == ThreatCategory.POLICE_AIRCRAFT && dir.relativeBearingDeg != null -> {
                        val rad = (dir.relativeBearingDeg - 90.0) * (PI / 180.0)
                        val blipPos = Offset(
                            center.x + ringRadius * cos(rad).toFloat(),
                            center.y + ringRadius * sin(rad).toFloat()
                        )
                        val glyph = (if (isTop) 13f else 11f) * density
                        if (threat.isOrbiting) {
                            drawCircle(
                                color = color.copy(alpha = (0.55f + 0.45f * pulseNow) * muteScale),
                                radius = (if (isTop) 17f else 15f) * density,
                                center = blipPos,
                                style = Stroke(width = 2.2f * density, pathEffect = unknownDash)
                            )
                        }
                        drawCircle(
                            color = color.copy(alpha = (if (isTop) 0.40f * pulseNow + 0.1f else 0.22f) * muteScale),
                            radius = glyph + 5f * density,
                            center = blipPos
                        )
                        // Dark halo behind the glyph for contrast
                        drawCircle(
                            color = Color(0xFF05070A).copy(alpha = 0.85f * muteScale),
                            radius = glyph + 1.5f * density,
                            center = blipPos
                        )
                        // Nose points along the aircraft's track relative to the car's heading.
                        val noseDeg = threat.trackDegrees?.let { (it - headingDegrees).toFloat() } ?: 0f
                        rotate(degrees = noseDeg, pivot = blipPos) {
                            val plane = markerPath.setAircraftGlyph(blipPos, glyph)
                            drawPath(plane, color = Color(0xFF05070A).copy(alpha = muteScale), style = Stroke(width = 3.5f * density))
                            drawPath(plane, color = color.copy(alpha = muteScale))
                        }
                    }

                    // Mode 1: Exact GPS / Dual-Node bearing — pinpoint glowing blip + radial tick
                    dir.hasExactBearing && exactRelDeg != null -> {
                        val angleDeg = (exactRelDeg - 90.0).toFloat()
                        val rad = angleDeg * (PI / 180.0)
                        val cosA = cos(rad).toFloat()
                        val sinA = sin(rad).toFloat()
                        val blipPos = Offset(center.x + ringRadius * cosA, center.y + ringRadius * sinA)

                        // Subtle radial tick along bearing
                        val tickStart = Offset(
                            center.x + (ringRadius - 9f).coerceAtLeast(6f) * cosA,
                            center.y + (ringRadius - 9f).coerceAtLeast(6f) * sinA
                        )
                        val tickEnd = Offset(
                            center.x + (ringRadius + 7f).coerceAtMost(radius) * cosA,
                            center.y + (ringRadius + 7f).coerceAtMost(radius) * sinA
                        )
                        drawLine(
                            color = color.copy(alpha = 0.65f * muteScale),
                            start = tickStart,
                            end = tickEnd,
                            strokeWidth = if (isTop) 2.5f else 1.8f,
                            cap = StrokeCap.Round
                        )

                        val offRoute = threat.routeRelevance == RouteRelevance.OFF_ROUTE_MUTED
                        val dark = Color(0xFF05070A)
                        when {
                            offRoute -> {
                                // Clearly dimmed so it never clutters the radar
                                drawCircle(color = color.copy(alpha = 0.30f * muteScale), radius = 4.5f * density, center = blipPos)
                                drawCircle(color = color.copy(alpha = 0.25f), radius = 4.5f * density, center = blipPos, style = Stroke(width = 1f * density))
                            }
                            threat.category == ThreatCategory.FIXED_ALPR -> {
                                // Cyan diamond camera marker with white center
                                val h = (if (isTop) 8f else 7f) * density
                                fun diamond(r: Float) = markerPath.apply {
                                    reset()
                                    moveTo(blipPos.x, blipPos.y - r)
                                    lineTo(blipPos.x + r, blipPos.y)
                                    lineTo(blipPos.x, blipPos.y + r)
                                    lineTo(blipPos.x - r, blipPos.y)
                                    close()
                                }
                                drawCircle(
                                    color = color.copy(alpha = (if (isTop) 0.40f * pulseNow + 0.1f else 0.25f) * muteScale),
                                    radius = h + 5f * density,
                                    center = blipPos
                                )
                                drawPath(diamond(h + 1.8f * density), color = dark.copy(alpha = 0.9f * muteScale))
                                drawPath(diamond(h), color = color.copy(alpha = muteScale))
                                drawCircle(color = Color.White.copy(alpha = muteScale), radius = 2.4f * density, center = blipPos)
                            }
                            else -> {
                                // Bright blue blip: glow halo, dark outline, white core
                                val r = (if (isTop) 8f else 7f) * density
                                drawCircle(
                                    color = color.copy(alpha = (if (isTop) 0.45f * pulseNow + 0.1f else 0.28f) * muteScale),
                                    radius = r + 6f * density,
                                    center = blipPos
                                )
                                drawCircle(color = dark.copy(alpha = 0.9f * muteScale), radius = r + 1.8f * density, center = blipPos)
                                drawCircle(color = color.copy(alpha = if (threat.isMuted) 0.45f else 1f), radius = r, center = blipPos)
                                drawCircle(color = Color.White.copy(alpha = muteScale), radius = r * 0.4f, center = blipPos)
                            }
                        }
                    }

                    // Mode 2: Curve-resolved 2D RF — translucent glowing probability wedge + soft midpoint dot
                    dir.relativeBearingDeg != null && dir.angularUncertaintyDeg > 15.0 -> {
                        val halfSweep = dir.angularUncertaintyDeg.toFloat().coerceIn(15f, 90f)
                        val centerAngle = (dir.relativeBearingDeg - 90.0).toFloat()
                        val startAngle = centerAngle - halfSweep
                        val sweep = halfSweep * 2f

                        drawArc(
                            color = color.copy(alpha = (if (isTop) 0.22f * pulseNow else 0.13f) * muteScale),
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = true,
                            topLeft = arcTopLeft,
                            size = arcSize
                        )
                        drawArc(
                            color = color.copy(alpha = (if (isTop) 0.55f + 0.35f * pulseNow else 0.65f) * muteScale),
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = (if (isTop) 4.5f else 3.5f) * density, cap = StrokeCap.Round)
                        )
                        val rad = centerAngle * (PI / 180.0)
                        val midPos = Offset(
                            center.x + (ringRadius * cos(rad)).toFloat(),
                            center.y + (ringRadius * sin(rad)).toFloat()
                        )
                        drawCircle(
                            color = color.copy(alpha = 0.55f * muteScale),
                            radius = (if (isTop) 5.5f else 4.5f) * density,
                            center = midPos
                        )
                    }

                    // Mode 3: 1D Kinematic RF / Uniden R8 sector arcs (never a fake dot!)
                    dir.hasSectorArc && dir.relative != RelativeDirection.UNKNOWN -> {
                        val coreAlpha = (if (isTop) 0.6f + 0.4f * pulseNow else 0.75f) * muteScale
                        val glowAlpha = (if (isTop) 0.3f * pulseNow else 0.18f) * muteScale
                        val coreWidth = (if (isTop) 5f else 4f) * density
                        val glowWidth = (if (isTop) 12f else 10f) * density

                        fun drawSectorArc(
                            startAngle: Float,
                            sweepAngle: Float,
                            arcColor: Color = color,
                            dashed: Boolean = false
                        ) {
                            val strokeStyle = Stroke(
                                width = coreWidth,
                                cap = StrokeCap.Round,
                                pathEffect = if (dashed) sectorDash else null
                            )
                            drawArc(
                                color = arcColor.copy(alpha = glowAlpha),
                                startAngle = startAngle,
                                sweepAngle = sweepAngle,
                                useCenter = false,
                                topLeft = arcTopLeft,
                                size = arcSize,
                                style = Stroke(
                                    width = glowWidth,
                                    cap = StrokeCap.Round,
                                    pathEffect = if (dashed) sectorDash else null
                                )
                            )
                            drawArc(
                                color = arcColor.copy(alpha = coreAlpha),
                                startAngle = startAngle,
                                sweepAngle = sweepAngle,
                                useCenter = false,
                                topLeft = arcTopLeft,
                                size = arcSize,
                                style = strokeStyle
                            )
                        }

                        when (dir.relative) {
                            RelativeDirection.AHEAD -> {
                                // 110° forward arc centered at -90° (10 to 2 o'clock) + 12 o'clock chevron
                                drawSectorArc(startAngle = -145f, sweepAngle = 110f)
                                val tipY = (center.y - ringRadius - 8f * density).coerceAtLeast(2f * density)
                                val chevron = markerPath.apply {
                                    reset()
                                    moveTo(center.x, tipY)
                                    lineTo(center.x + 10f * density, tipY + 13f * density)
                                    lineTo(center.x, tipY + 9f * density)
                                    lineTo(center.x - 10f * density, tipY + 13f * density)
                                    close()
                                }
                                drawPath(chevron, color = Color(0xFF05070A).copy(alpha = 0.8f * muteScale), style = Stroke(width = 3f * density))
                                drawPath(chevron, color = color.copy(alpha = coreAlpha))
                            }
                            RelativeDirection.AHEAD_LEFT -> {
                                // 75° arc centered at -130°
                                drawSectorArc(startAngle = -167.5f, sweepAngle = 75f)
                            }
                            RelativeDirection.AHEAD_RIGHT -> {
                                // 75° arc centered at -50°
                                drawSectorArc(startAngle = -87.5f, sweepAngle = 75f)
                            }
                            RelativeDirection.BESIDE -> {
                                // Twin 60° side arcs at 0° (3 o'clock) and 180° (9 o'clock)
                                drawSectorArc(startAngle = -30f, sweepAngle = 60f)
                                drawSectorArc(startAngle = 150f, sweepAngle = 60f)
                            }
                            RelativeDirection.BEHIND -> {
                                // 110° rear arc centered at +90° (4 to 8 o'clock)
                                drawSectorArc(startAngle = 35f, sweepAngle = 110f)
                            }
                            RelativeDirection.PACING -> {
                                // Twin dashed 60° arcs at -90° and +90°
                                val paceColor = SentinelColors.RouterAmber
                                drawSectorArc(startAngle = -120f, sweepAngle = 60f, arcColor = paceColor, dashed = true)
                                drawSectorArc(startAngle = 60f, sweepAngle = 60f, arcColor = paceColor, dashed = true)
                            }
                            RelativeDirection.UNKNOWN -> Unit
                        }
                    }

                    // Mode 4: UNKNOWN — honest 360° range ring (range only, no fake direction)
                    else -> {
                        drawCircle(
                            color = color.copy(alpha = (if (isTop) 0.45f + 0.4f * pulseNow else 0.45f) * muteScale),
                            radius = ringRadius,
                            center = center,
                            style = Stroke(
                                width = (if (isTop) 3.5f else 2.5f) * density,
                                pathEffect = unknownDash
                            )
                        )
                    }
                }
            }
        }

        // Forward / Rear orientation markers
        Text(
            text = "▲ FWD",
            style = SentinelTextStyles.PillLabel.copy(fontSize = 8.sp),
            color = SentinelColors.FixedAlprCyan.copy(alpha = 0.85f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp)
        )
        Text(
            text = "REAR",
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
    modifier: Modifier = Modifier,
    /** Shown between the speed card and the pills; the experimental build puts the nearest alert's place there. */
    middle: (@Composable () -> Unit)? = null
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
                        text = if (hudState.headingValid) HudStatusText.cardinal(hudState.headingDegrees) else "—",
                        style = SentinelTextStyles.TelemetryMonoSmall,
                        color = SentinelColors.FixedAlprCyan
                    )
                }
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // One line each: at 100+ mph on a 360 dp phone "MPH" would otherwise wrap into a
                    // letter-per-line column and push the fixed-height card out of shape.
                    Text(
                        text = HudStatusText.speedLabel(hudState.speedMph),
                        style = SentinelTextStyles.SpeedReadout,
                        color = SentinelColors.TextPrimary,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "MPH",
                        style = SentinelTextStyles.SpeedUnit,
                        color = SentinelColors.TextMuted,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                HudStatusText.roadLabel(hudState.currentRoadName)?.let { road ->
                    Text(
                        text = road,
                        style = SentinelTextStyles.TelemetryMonoSmall.copy(fontSize = 10.sp),
                        color = SentinelColors.TextMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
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

        middle?.invoke()

        // BLE & Wi-Fi Heartbeat Pills
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LiveHeartbeatPill(
                    label = "BLE",
                    ble = true,
                    active = hudState.bleActive,
                    modifier = Modifier.weight(1f)
                )
                LiveHeartbeatPill(
                    label = "WIFI",
                    ble = false,
                    active = hudState.wifiActive,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (Edition.HAS_R8_BRIDGE) R8StatusPill(
                    state = HudStatusText.withVoltage(HudStatusText.r8Pill(hudState.settings.unidenR8Enabled, hudState.unidenR8Status), hudState.r8Voltage),
                    modifier = Modifier.weight(1.3f)
                )
                R8StatusPill(
                    state = HudStatusText.airPill(hudState.settings.adsbEnabled, hudState.adsbStatus),
                    modifier = Modifier.weight(1f),
                    okColor = SentinelColors.AviationViolet
                )
            }
            if (showsWifiSpeed(hudState)) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenDevOptions),
                    shape = RoundedCornerShape(8.dp),
                    color = if (Edition.GUIDES_NEW_USERS) SentinelColors.SurfaceDark else SentinelColors.RouterAmberDim,
                    border = BorderStroke(1.dp, wifiSpeedColor)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = wifiSpeedColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = wifiSpeedText,
                            style = SentinelTextStyles.PillLabel.copy(fontSize = 9.sp),
                            color = wifiSpeedColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * The experimental build's corner of the map: speed, course and what is scanning, as small as it stays readable,
 * so that the map has the screen. The same facts as [SpeedAndHeartbeatColumn], without the cards.
 */
@Composable
private fun DevCorner(hudState: SentinelHudState, onOpenDevOptions: () -> Unit) {
    val counters by SentinelServiceController.scanCounters.collectAsStateWithLifecycle()
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = HudStatusText.speedLabel(hudState.speedMph),
                style = SentinelTextStyles.SpeedReadout.copy(fontSize = 30.sp, lineHeight = 32.sp),
                color = SentinelColors.TextPrimary,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = "MPH",
                style = SentinelTextStyles.SpeedUnit.copy(fontSize = 10.sp),
                color = SentinelColors.TextMuted,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(bottom = 5.dp)
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = if (hudState.headingValid) HudStatusText.cardinal(hudState.headingDegrees) else "—",
                style = SentinelTextStyles.TelemetryMonoSmall,
                color = SentinelColors.FixedAlprCyan,
                maxLines = 1,
                modifier = Modifier.padding(bottom = 5.dp)
            )
        }
        HudStatusText.roadLabel(hudState.currentRoadName)?.let { road ->
            Text(text = road, style = SentinelTextStyles.TelemetryMonoSmall.copy(fontSize = 10.sp), color = SentinelColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (hudState.quietRideActive) {
            Text(text = "QUIET RIDE <${hudState.settings.quietRideMph}", style = SentinelTextStyles.PillLabel.copy(fontSize = 10.sp), color = SentinelColors.FixedAlprCyan, maxLines = 1)
        }
        // What is scanning, as words: green while it runs.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "BLE ${HudStatusText.compactCount(counters.blePackets)}",
                style = SentinelTextStyles.PillLabel.copy(fontSize = 10.sp),
                color = if (hudState.bleActive) SentinelColors.ArmedGreen else SentinelColors.TextMuted,
                maxLines = 1, softWrap = false
            )
            Text(
                text = "WIFI ${HudStatusText.compactCount(counters.wifiScans)}",
                style = SentinelTextStyles.PillLabel.copy(fontSize = 10.sp),
                color = if (hudState.wifiActive) SentinelColors.ArmedGreen else SentinelColors.TextMuted,
                maxLines = 1, softWrap = false
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (Edition.HAS_R8_BRIDGE) {
                val r8 = HudStatusText.withVoltage(HudStatusText.r8Pill(hudState.settings.unidenR8Enabled, hudState.unidenR8Status), hudState.r8Voltage)
                Text(
                    text = r8.label,
                    style = SentinelTextStyles.PillLabel.copy(fontSize = 10.sp),
                    color = if (r8.level == PillLevel.OFF) SentinelColors.TextMuted else pillColor(r8.level, okColor = SentinelColors.ArmedGreen),
                    maxLines = 1, softWrap = false
                )
            }
            val air = HudStatusText.airPill(hudState.settings.adsbEnabled, hudState.adsbStatus)
            Text(
                text = air.label,
                style = SentinelTextStyles.PillLabel.copy(fontSize = 10.sp),
                color = if (air.level == PillLevel.OFF) SentinelColors.TextMuted else pillColor(air.level, okColor = SentinelColors.AviationViolet),
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
            )
        }
        if (showsWifiSpeed(hudState)) {
            Text(
                text = wifiSpeedText,
                style = SentinelTextStyles.PillLabel.copy(fontSize = 9.sp),
                color = wifiSpeedColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(onClick = onOpenDevOptions)
            )
        }
    }
}

@Composable
private fun TelemetryAndControlsStrip(
    hudState: SentinelHudState,
    onToggleScan: () -> Unit,
    onToggleMasterMute: () -> Unit,
    onToggleCrowd: (Boolean) -> Unit,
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
                        text = HudStatusText.speedLabel(hudState.speedMph),
                        style = SentinelTextStyles.SpeedReadout.copy(fontSize = 26.sp, lineHeight = 28.sp),
                        color = SentinelColors.TextPrimary,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "MPH ${if (hudState.headingValid) HudStatusText.cardinal(hudState.headingDegrees) else "—"}",
                        style = SentinelTextStyles.SpeedUnit,
                        color = SentinelColors.TextMuted,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
            }
            LiveHeartbeatPill(
                label = "BLE",
                ble = true,
                active = hudState.bleActive,
                modifier = Modifier.weight(1f)
            )
            LiveHeartbeatPill(
                label = "WIFI",
                ble = false,
                active = hudState.wifiActive,
                modifier = Modifier.weight(1f)
            )
            if (Edition.HAS_R8_BRIDGE) R8StatusPill(
                state = HudStatusText.withVoltage(HudStatusText.r8Pill(hudState.settings.unidenR8Enabled, hudState.unidenR8Status), hudState.r8Voltage),
                modifier = Modifier.weight(1.3f)
            )
            R8StatusPill(
                state = HudStatusText.airPill(hudState.settings.adsbEnabled, hudState.adsbStatus),
                modifier = Modifier.weight(1.1f),
                okColor = SentinelColors.AviationViolet
            )
        }
        val roadLabel = HudStatusText.roadLabel(hudState.currentRoadName)
        if (hudState.quietRideActive || showsWifiSpeed(hudState) || roadLabel != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (roadLabel != null) {
                    Text(
                        text = roadLabel,
                        style = SentinelTextStyles.TelemetryMonoSmall.copy(fontSize = 10.sp),
                        color = SentinelColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                if (hudState.quietRideActive) {
                    StatusBadge(
                        text = "QUIET RIDE",
                        color = SentinelColors.FixedAlprCyan,
                        bg = SentinelColors.FixedAlprCyanDim
                    )
                }
                if (showsWifiSpeed(hudState)) {
                    Surface(
                        modifier = Modifier.clickable(onClick = onOpenDevOptions),
                        shape = RoundedCornerShape(8.dp),
                        color = if (Edition.GUIDES_NEW_USERS) SentinelColors.SurfaceDark else SentinelColors.RouterAmberDim,
                        border = BorderStroke(1.dp, wifiSpeedColor)
                    ) {
                        Text(
                            text = wifiSpeedText,
                            style = SentinelTextStyles.PillLabel,
                            color = wifiSpeedColor,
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
            onToggleCrowd = onToggleCrowd,
            onTriggerTestAlert = onTriggerTestAlert
        )
    }
}

@Composable
private fun QuickControlsRow(
    hudState: SentinelHudState,
    onToggleScan: () -> Unit,
    onToggleMasterMute: () -> Unit,
    onToggleCrowd: (Boolean) -> Unit,
    onTriggerTestAlert: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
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

        // Crowd / SABRE toggle: blue when the plugin answers, amber while waiting or failing, red with no plugin.
        val crowdOn = hudState.settings.crowdEnabled
        val crowdChip = HudStatusText.crowdChip(crowdOn, hudState.crowdState)
        val crowdColor = pillColor(crowdChip.level, okColor = SentinelColors.CrowdBlue)
        Surface(
            modifier = Modifier
                .weight(0.85f)
                .height(48.dp)
                .clickable { onToggleCrowd(!crowdOn) },
            shape = RoundedCornerShape(10.dp),
            color = if (crowdOn) pillDimColor(crowdChip.level, okDim = SentinelColors.CrowdBlueDim) else SentinelColors.ElevatedCard,
            border = BorderStroke(1.dp, if (crowdOn) crowdColor else SentinelColors.BorderSubtle)
        ) {
            // Stacked like RAW RF so the longest label ("SABRE OFF") fits on narrow phones.
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocalPolice,
                    contentDescription = (if (Edition.EXPECTS_CROWD_PLUGIN) "Crowd / SABRE: " else "Crowd reports: ") + hudState.crowdStatus,
                    tint = if (crowdOn) crowdColor else SentinelColors.TextMuted,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = crowdChip.label,
                    style = SentinelTextStyles.PillLabel.copy(fontSize = smallLabel, letterSpacing = 0.4.sp),
                    color = if (crowdOn) crowdColor else SentinelColors.TextMuted,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        if (Edition.HAS_RF_DIAGNOSTICS) {
            // 1-tap ground truth after passing a patrol car: last 45 s of raw RF, then the share sheet.
            Surface(
                modifier = Modifier
                    .size(width = 56.dp, height = 48.dp)
                    .clickable(onClickLabel = "Capture last 45 seconds of raw RF") {
                        captureAndShareRawRf(context, scope)
                    },
                shape = RoundedCornerShape(10.dp),
                color = SentinelColors.ElevatedCard,
                border = BorderStroke(1.dp, SentinelColors.RouterAmber.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sensors,
                        contentDescription = null,
                        tint = SentinelColors.RouterAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "RAW RF",
                        style = SentinelTextStyles.PillLabel.copy(fontSize = 8.sp, letterSpacing = 0.4.sp),
                        color = SentinelColors.RouterAmber,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // Subtle Test Alert trigger
        Surface(
            modifier = Modifier
                .size(width = if (Edition.GUIDES_NEW_USERS) 56.dp else 44.dp, height = 48.dp)
                .clickable(onClickLabel = "Play a test alert", onClick = onTriggerTestAlert),
            shape = RoundedCornerShape(10.dp),
            color = SentinelColors.ElevatedCard,
            border = BorderStroke(1.dp, SentinelColors.BorderSubtle)
        ) {
            if (Edition.GUIDES_NEW_USERS) Box(contentAlignment = Alignment.Center) {
                Text("TEST", style = SentinelTextStyles.PillLabel.copy(fontSize = smallLabel), color = SentinelColors.TextPrimary, maxLines = 1)
            } else Box(contentAlignment = Alignment.Center) {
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

/** Uniden R8 bridge state: dim "R8 OFF" (the default), amber while searching, green when linked. */
@Composable
private fun R8StatusPill(
    state: PillState,
    modifier: Modifier = Modifier,
    okColor: Color = SentinelColors.ArmedGreen
) {
    val color = pillColor(state.level, okColor = okColor)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = SentinelColors.SurfaceDark,
        border = BorderStroke(1.dp, if (state.level == PillLevel.OFF) SentinelColors.BorderSubtle else color.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = state.label,
                style = SentinelTextStyles.PillLabel.copy(fontSize = smallLabel, letterSpacing = 0.4.sp),
                color = if (state.level == PillLevel.OFF) SentinelColors.TextMuted else color,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun pillColor(level: PillLevel, okColor: Color): Color = when (level) {
    PillLevel.OFF -> SentinelColors.TextDim
    PillLevel.OK -> okColor
    PillLevel.PENDING -> SentinelColors.RouterAmber
    PillLevel.ERROR -> SentinelColors.PatrolCrimson
}

private fun pillDimColor(level: PillLevel, okDim: Color): Color = when (level) {
    PillLevel.OFF -> SentinelColors.ElevatedCard
    PillLevel.OK -> okDim
    PillLevel.PENDING -> SentinelColors.RouterAmberDim
    PillLevel.ERROR -> SentinelColors.PatrolCrimsonDim
}

private const val STALE_ALPHA = 0.55f
private const val OFF_ROUTE_ALPHA = 0.72f

/** Right half of a top-down plane silhouette (nose up), as x,y pairs in units of the glyph size. */
private val AIRCRAFT_GLYPH_RIGHT = floatArrayOf(
    0.00f, -1.00f, 0.14f, -0.55f, 0.16f, -0.15f, 1.00f, 0.35f,
    1.00f, 0.55f, 0.16f, 0.25f, 0.12f, 0.70f, 0.48f, 0.92f,
    0.48f, 1.00f, 0.00f, 0.88f
)

/**
 * Re-fills this path with the plane silhouette (nose up) centred on [c], [r] px from nose to
 * tail: the right half, then the left half mirrored. No allocation, so it can run every frame.
 */
private fun Path.setAircraftGlyph(c: Offset, r: Float): Path {
    reset()
    val pts = AIRCRAFT_GLYPH_RIGHT
    moveTo(c.x + pts[0] * r, c.y + pts[1] * r)
    var i = 2
    while (i < pts.size) {
        lineTo(c.x + pts[i] * r, c.y + pts[i + 1] * r)
        i += 2
    }
    // Mirror every point except the nose and the tail centre, from the tail back to the nose.
    i = pts.size - 4
    while (i >= 2) {
        lineTo(c.x - pts[i] * r, c.y + pts[i + 1] * r)
        i -= 2
    }
    close()
    return this
}

/** Pulsing "ORBITING" badge for circling aircraft. */
@Composable
private fun OrbitingBadge(reducedMotion: Boolean) {
    val alpha: State<Float> = if (reducedMotion) {
        remember { mutableFloatStateOf(1f) }
    } else {
        rememberInfiniteTransition(label = "orbitPulse").animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(650, easing = LinearEasing), RepeatMode.Reverse),
            label = "orbitAlpha"
        )
    }
    Box(modifier = Modifier.graphicsLayer { this.alpha = alpha.value }) {
        StatusBadge("ORBITING", SentinelColors.PitchBlack, SentinelColors.AviationViolet)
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
                text = HudStatusText.compactCount(count),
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
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = false,
    onMarkNotPolice: (DetectedThreat) -> Unit = {},
    /** Outcome of the last R8 hardware mute request, shown on R8 alert cards. */
    r8MuteStatus: String? = null,
    onOpenDetails: (DetectedThreat) -> Unit = {},
    seenBefore: Map<String, com.sentinelr8.engine.intelligence.SeenBefore> = emptyMap(),
    onFootIds: Set<String> = emptySet(),
    /** Quiet Ride's speed when it is on, for the empty list's explanation. */
    quietBelowMph: Int? = null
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
                text = HudStatusText.feedHeader(threats),
                style = SentinelTextStyles.PillLabel,
                color = SentinelColors.TextMuted
            )
            // Only while a driver mute is on: it says how to take it back.
            if (HudStatusText.hasUserMuted(threats)) {
                Text(
                    text = HudStatusText.muteHint(threats),
                    style = SentinelTextStyles.PillLabel.copy(fontSize = 11.sp),
                    color = SentinelColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    // Measured after the header, so on a narrow screen the hint is what gets cut.
                    modifier = Modifier.weight(1f, fill = false).padding(start = 8.dp)
                )
            }
        }

        if (threats.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(12.dp),
                color = SentinelColors.SurfaceDark,
                border = BorderStroke(1.dp, SentinelColors.BorderSubtle)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(if (Edition.GUIDES_NEW_USERS) 10.dp else 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    // The new-user text is longer, and a landscape phone has no room for both.
                    if (!Edition.GUIDES_NEW_USERS) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = if (isScanning) SentinelColors.ArmedGreen.copy(alpha = 0.6f) else SentinelColors.TextDim,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    Text(
                        text = when {
                            !isScanning -> "Scanner idle"
                            !Edition.GUIDES_NEW_USERS -> "No matched RF or crowd threats in range"
                            else -> "Listening for police equipment. Hearing nothing is normal, above all at home. " +
                                (if (quietBelowMph != null) "Below $quietBelowMph mph, minor alerts are shown but not spoken. " else "") +
                                "Tap TEST to see and hear an alert."
                        },
                        style = SentinelTextStyles.TelemetryMonoSmall,
                        color = SentinelColors.TextMuted,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        } else {
            // A repeated key crashes LazyColumn, so repeats are made unique instead of trusted.
            val keys = remember(threats) { HudStatusText.uniqueKeys(threats.map { it.id }) }
            val listState = rememberLazyListState()
            // LazyColumn keeps the first visible item's key in place across data changes. The feed
            // is re-sorted by priority every second, so a threat that sorts above the current first
            // card (new, or now stronger) would be inserted above the viewport, out of sight. While
            // the driver has not scrolled away from the top, keep the top of the list in view. This
            // runs during composition, before the list measures the new order; the scroll position
            // is read without subscribing, so scrolling does not recompose the feed.
            val firstKey = keys.firstOrNull()
            remember(firstKey) {
                Snapshot.withoutReadObservation {
                    if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) {
                        listState.requestScrollToItem(0)
                    }
                }
                firstKey
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 6.dp)
            ) {
                items(count = threats.size, key = { index -> keys[index] }) { index ->
                    val threat = threats[index]
                    ThreatFeedCard(
                        threat = threat,
                        // Sentinel's mute key: the radio id, or band plus frequency for an R8 alert.
                        onMute = { onMuteThreat(ThreatFusionEngine.muteKey(threat)) },
                        onLockout = { onLockoutThreat(threat) },
                        reducedMotion = reducedMotion,
                        onMarkNotPolice = { onMarkNotPolice(threat) },
                        r8MuteStatus = if (threat.source == SignalSource.UNIDEN_R8) r8MuteStatus else null,
                        onOpenDetails = { onOpenDetails(threat) },
                        seen = seenBefore[threat.id],
                        onFoot = threat.id in onFootIds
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
    onLockout: () -> Unit,
    reducedMotion: Boolean = false,
    onMarkNotPolice: () -> Unit = {},
    r8MuteStatus: String? = null,
    onOpenDetails: () -> Unit = {},
    seen: com.sentinelr8.engine.intelligence.SeenBefore? = null,
    onFoot: Boolean = false
) {
    val accent = threat.category.accentColor()
    // The R8's own mute state, as it reports it. Sentinel never changes it back.
    val r8MuteBadge = if (threat.source == SignalSource.UNIDEN_R8) R8MuteCodes.badge(threat.r8MuteCode) else null
    val dimmed = threat.isLockedOut || threat.isMuted || r8MuteBadge != null
    val quiet = dimmed || threat.isStale
    // Off-route crowd reports are muted by the Same-Road filter, not by the driver, so a mute
    // toggle here would be one that can never unmute them: it is hidden instead.
    val offRoute = threat.routeRelevance == RouteRelevance.OFF_ROUTE_MUTED
    val isAircraft = threat.source == SignalSource.ADSB
    val isCrowd = threat.source == SignalSource.CROWD

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Alert details", onClick = onOpenDetails)
            .alpha(
                when {
                    threat.isStale -> STALE_ALPHA
                    offRoute -> OFF_ROUTE_ALPHA
                    else -> 1f
                }
            ),
        shape = RoundedCornerShape(12.dp),
        color = if (quiet) SentinelColors.SurfaceDark else SentinelColors.ElevatedCard,
        border = BorderStroke(
            1.dp,
            if (quiet) SentinelColors.BorderSubtle else accent.copy(alpha = 0.5f)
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
                        imageVector = if (threat.emergencyServices) Icons.Rounded.LocalHospital else when (threat.source) {
                            SignalSource.BLE -> Icons.AutoMirrored.Rounded.BluetoothSearching
                            SignalSource.WIFI -> Icons.Rounded.Wifi
                            SignalSource.CROWD -> Icons.Rounded.LocalPolice
                            SignalSource.LOCAL_MAP -> Icons.Rounded.MyLocation
                            SignalSource.UNIDEN_R8 -> Icons.Rounded.Sensors
                            SignalSource.ADSB -> Icons.Rounded.Flight
                        },
                        contentDescription = null,
                        tint = if (dimmed) SentinelColors.TextDim else accent,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        // Crowd: the street first, so an ellipsis cuts the report type, not the place.
                        text = if (isCrowd) HudStatusText.crowdTitle(threat) else threat.displayName,
                        style = SentinelTextStyles.TelemetryMono.copy(fontSize = 14.sp),
                        color = if (dimmed) SentinelColors.TextMuted else SentinelColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (threat.isLockedOut) {
                        StatusBadge("LOCKED", SentinelColors.TextMuted, SentinelColors.BorderSubtle)
                    } else if (offRoute) {
                        StatusBadge("OFF-ROUTE (MUTED)", SentinelColors.TextMuted, SentinelColors.BorderSubtle)
                    } else if (threat.isMuted) {
                        StatusBadge("MUTED", SentinelColors.RouterAmber, SentinelColors.RouterAmberDim)
                    }
                    if (r8MuteBadge != null) {
                        StatusBadge(r8MuteBadge, SentinelColors.RouterAmber, SentinelColors.RouterAmberDim)
                    }
                    if (threat.isOrbiting) {
                        OrbitingBadge(reducedMotion = reducedMotion)
                    }
                }

                val fixedHint = threat.likelyFixed && !threat.isLockedOut
                if (threat.passed || threat.isStale || fixedHint || threat.emergencyServices) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (threat.emergencyServices) {
                            StatusBadge("FIRE / EMS", SentinelColors.PitchBlack, SentinelColors.TextSecondary)
                        }
                        if (fixedHint) {
                            // Seen at this spot on separate occasions: offer the lockout button.
                            StatusBadge("LIKELY FIXED • LOCK OUT?", SentinelColors.PitchBlack, SentinelColors.FixedAlprCyan)
                        }
                        if (threat.enforcementCorroborated) {
                            StatusBadge("CONFIRMED", SentinelColors.PitchBlack, SentinelColors.PatrolCrimson)
                        }
                        threat.pacingForMs?.let {
                            StatusBadge(HudStatusText.pacingLabel(it), SentinelColors.PitchBlack, SentinelColors.PatrolCrimson)
                        }
                        if (onFoot) {
                            StatusBadge("ON FOOT?", SentinelColors.PitchBlack, SentinelColors.RouterAmber)
                        }
                        seen?.let {
                            StatusBadge(com.sentinelr8.engine.intelligence.AlertInsights.seenBadge(it), SentinelColors.TextSecondary, SentinelColors.BorderSubtle)
                        }
                        if (threat.passed) {
                            StatusBadge("PASSED", SentinelColors.PitchBlack, SentinelColors.TextSecondary)
                        }
                        if (threat.isStale) {
                            StatusBadge(HudStatusText.lastHeard(threat.silentForMs), SentinelColors.TextSecondary, SentinelColors.BorderSubtle)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isAircraft) {
                            listOfNotNull(
                                threat.vendor,
                                HudStatusText.aircraftIdLabel(threat.registration, threat.aircraftType)
                            ).joinToString(" • ")
                        } else if (isCrowd) {
                            // Never the internal "CROWD:waze:..." id or the raw SABRE enum.
                            HudStatusText.crowdSubtitle(threat, System.currentTimeMillis())
                        } else {
                            "${threat.vendor} • ${PatrolCarPrivacy.screenId(threat.macOrId, threat.category).take(17)}"
                        },
                        style = SentinelTextStyles.TelemetryMonoSmall,
                        color = SentinelColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    val dirGlyph = threat.direction.relative.compactGlyph()
                    val distLabel = threat.distanceEstimate?.formatDisplay()
                        ?: if (threat.source == SignalSource.CROWD || threat.source == SignalSource.LOCAL_MAP) {
                            HudStatusText.exactDistanceLabel(threat.distanceMeters)
                        } else {
                            null
                        }
                    val telemetryRight = buildString {
                        append(dirGlyph)
                        if (distLabel != null) {
                            append(" ").append(distLabel)
                        }
                        if (isAircraft) {
                            HudStatusText.altitudeLabel(threat.altitudeFeet)?.let { append(" • ").append(it) }
                        }
                        if (threat.source != SignalSource.CROWD &&
                            threat.source != SignalSource.LOCAL_MAP &&
                            threat.source != SignalSource.ADSB &&
                            threat.source != SignalSource.UNIDEN_R8 &&
                            !threat.rangeHidden
                        ) {
                            append(" • ${threat.smoothedRssi.roundToInt()} dBm")
                        }
                    }
                    Text(
                        text = telemetryRight,
                        style = SentinelTextStyles.TelemetryMonoSmall,
                        color = if (dimmed) SentinelColors.TextDim else accent,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                val evidence = buildString {
                    threat.observedName?.takeIf { it.isNotBlank() }?.let { append("\"").append(it.take(32)).append("\"") }
                    threat.matchEvidence?.let {
                        if (isNotEmpty()) append(" · ")
                        append("matched ").append(it)
                    }
                    if ((threat.source == SignalSource.BLE || threat.source == SignalSource.WIFI) &&
                        threat.peakRssi > threat.rawRssi && !threat.rangeHidden
                    ) {
                        if (isNotEmpty()) append(" · ")
                        append("peak ").append(threat.peakRssi).append(" dBm")
                    }
                }
                if (evidence.isNotEmpty()) {
                    Text(
                        text = evidence,
                        style = SentinelTextStyles.TelemetryMonoSmall.copy(fontSize = 11.sp),
                        color = SentinelColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (r8MuteStatus != null) {
                    Text(
                        text = r8MuteStatus,
                        style = SentinelTextStyles.TelemetryMonoSmall.copy(fontSize = 11.sp),
                        color = SentinelColors.RouterAmber,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                SignalStrengthBar(bars = threat.signalBars, height = 5.dp)
            }

            // 1-tap Mute & Lockout buttons. An alert the R8 already muted itself gets no mute
            // button: there is nothing to add, and Sentinel never unmutes the R8.
            val showMute = !offRoute && (r8MuteBadge == null || threat.isMuted)
            Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                if (showMute) IconButton(
                    onClick = onMute,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (threat.isMuted) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = when {
                            threat.isMuted && threat.source == SignalSource.UNIDEN_R8 ->
                                "Unmute in ${Edition.SHORT_NAME} only. The R8 is not changed"
                            threat.isMuted -> "Unmute threat"
                            threat.category == ThreatCategory.POLICE_AIRCRAFT -> "Mute this aircraft until it leaves"
                            else -> "Mute threat for 5 minutes"
                        },
                        tint = if (threat.isMuted) SentinelColors.RouterAmber else SentinelColors.TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (threat.source == SignalSource.WIFI &&
                    threat.category == ThreatCategory.MOBILE_PATROL_ROUTER &&
                    !threat.observedName.isNullOrBlank()
                ) {
                    IconButton(
                        onClick = onMarkNotPolice,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DirectionsBus,
                            contentDescription = "Not police (bus or fleet): never alert on this network name",
                            tint = SentinelColors.TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (threat.source != SignalSource.CROWD && !isAircraft) {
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

/** Stock phones limit how often an app may scan for Wi-Fi: a fault to fix in lab, a dismissible note elsewhere. */
private fun showsWifiSpeed(hudState: SentinelHudState): Boolean =
    hudState.wifiThrottledDetected && !(Edition.GUIDES_NEW_USERS && NewUserHints.wifiSpeedDismissed)

private val wifiSpeedText = if (Edition.GUIDES_NEW_USERS) "WI-FI SPEED" else "WI-FI THROTTLED • TAP FOR FIX"
private val wifiSpeedColor = if (Edition.GUIDES_NEW_USERS) SentinelColors.TextMuted else SentinelColors.RouterAmber
/** The smallest labels: 9 sp is fine for one driver who knows them by heart, not for everyone. */
private val smallLabel = if (Edition.GUIDES_NEW_USERS) 11.sp else 9.sp

/** Actionable problems that silently break detection: location off, battery restrictions, queued lockouts. */
@Composable
private fun HudNotices(hudState: SentinelHudState, context: Context) {
    var showKeepRunning by rememberSaveable { mutableStateOf(false) }
    if (showKeepRunning) KeepRunningDialog(onDismiss = { showKeepRunning = false })
    val notices = buildList<Triple<String, androidx.compose.ui.graphics.vector.ImageVector, (() -> Unit)?>> {
        if (hudState.isScanning && hudState.wifiScanningOff) {
            add(Triple("WI-FI SCANNING IS OFF • ROUTERS AND SOME CAMERAS ARE NOT HEARD • TAP TO TURN ON", Icons.Rounded.WarningAmber) {
                launchSettings(context, Settings.Panel.ACTION_WIFI)
            })
        }
        if (Edition.GUIDES_NEW_USERS) {
            if (hudState.isScanning && hudState.bluetoothOff) {
                add(Triple("BLUETOOTH IS OFF • MOST SIGNALS ARE NOT HEARD • TAP TO TURN ON", Icons.Rounded.WarningAmber) {
                    launchSettings(context, Settings.ACTION_BLUETOOTH_SETTINGS)
                })
            }
            if (hudState.isScanning && hudState.voiceMissing && hudState.settings.audioMode == AudioMode.VOICE_AND_TONES) {
                add(Triple("NO ENGLISH VOICE ON THIS PHONE • ALERTS HAVE TONES ONLY • TAP TO INSTALL", Icons.Rounded.WarningAmber) {
                    launchSettings(context, android.speech.tts.TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)
                })
            }
            if (hudState.isScanning && hudState.notificationsBlocked) {
                add(Triple("NOTIFICATIONS ARE OFF • STOP ONLY WORKS IN THE APP • TAP TO ALLOW", Icons.Rounded.WarningAmber) {
                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(intent) }
                })
            }
            NewUserHints.keepRunningNotice(hudState.isScanning, hudState.batteryUnrestricted)?.let { text ->
                add(Triple(text, Icons.Rounded.BatteryAlert) {
                    NewUserHints.onKeepRunningOpened(context)
                    showKeepRunning = true
                })
            }
        }
        if (hudState.isScanning && !hudState.locationServicesEnabled) {
            add(Triple("LOCATION IS OFF • NO WI-FI RESULTS, NO LOCKOUTS • TAP TO TURN ON", Icons.Rounded.LocationOff) {
                launchSettings(context, Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            })
        }
        if (hudState.isScanning && hudState.locationServicesEnabled && hudState.gpsStale) {
            add(Triple("GPS SIGNAL LOST • SPEED, DIRECTION AND DISTANCES ARE FROM THE LAST FIX", Icons.Rounded.LocationOff, null))
        }
        if (!Edition.GUIDES_NEW_USERS && hudState.isScanning && !hudState.batteryUnrestricted) {
            add(Triple("BATTERY OPTIMIZED • SCANS MAY STOP • TAP: SET SENTINEL TO \"UNRESTRICTED\"", Icons.Rounded.BatteryAlert) {
                launchSettings(context, Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            })
        }
        if (hudState.lockoutSuggestionCount > 0) {
            add(Triple("${hudState.lockoutSuggestionCount} LOCKOUT SUGGESTION(S) • SEE LOGS TAB", Icons.Rounded.Block, null))
        }
        if (hudState.pendingLockoutCount > 0) {
            add(Triple("${hudState.pendingLockoutCount} LOCKOUT(S) WAITING FOR A GPS FIX", Icons.Rounded.Block, null))
        }
    }
    if (notices.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        notices.forEach { (text, icon, action) ->
            Surface(
                modifier = if (action != null) {
                    Modifier.fillMaxWidth().clickable(onClick = action)
                } else {
                    Modifier.fillMaxWidth()
                },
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

/**
 * Readiness card (optional, Settings > Audio): while scanning, what the driver turned on that is not
 * working yet, e.g. "NOT READY • GPS: NO FIX YET • R8: SEARCHING". Shown after a short grace
 * period (everything is still connecting right after START), and once as a green READY line the
 * first time everything is up. Location off and lost GPS already have their own notices above.
 */
@Composable
private fun ReadinessNotice(hudState: SentinelHudState, context: Context) {
    val enabled = hudState.settings.readinessCardEnabled && hudState.isScanning
    var graceOver by remember { mutableStateOf(false) }
    var readyShown by remember { mutableStateOf(false) }
    var showReady by remember { mutableStateOf(false) }
    LaunchedEffect(enabled) {
        graceOver = false
        readyShown = false
        showReady = false
        if (enabled) {
            delay(READINESS_GRACE_MS)
            graceOver = true
        }
    }
    if (!enabled) return
    val readiness = ReadinessCheck.evaluate(hudState, System.currentTimeMillis())
    val allReady = readiness.allReady
    LaunchedEffect(allReady, readyShown) {
        if (allReady && !readyShown) {
            readyShown = true
            showReady = true
            delay(READY_CARD_MS)
            showReady = false
        }
    }
    val shown = readiness.missing.filter { it.problem != "Location is off" && it.problem != "signal lost" }
    val (text, color, dim, action) = when {
        showReady && allReady -> Quad("READY • ALL SYSTEMS ONLINE", SentinelColors.ArmedGreen, SentinelColors.ArmedGreenDim, null)
        graceOver && shown.isNotEmpty() -> Quad(
            "NOT READY • " + shown.joinToString(" • ") { "${it.part.label}: ${it.problem.orEmpty()}" }.uppercase(java.util.Locale.US),
            SentinelColors.RouterAmber,
            SentinelColors.RouterAmberDim,
            if (shown.any { it.problem == "Bluetooth scan off" }) {
                { launchSettings(context, Settings.ACTION_BLUETOOTH_SETTINGS) }
            } else {
                null
            }
        )
        else -> return
    }
    Surface(
        modifier = if (action != null) Modifier.fillMaxWidth().clickable(onClick = action) else Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = dim,
        border = BorderStroke(1.dp, color)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                if (allReady) Icons.Rounded.Shield else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(16.dp)
            )
            Text(text = text, style = SentinelTextStyles.PillLabel, color = color, maxLines = 2)
        }
    }
}

/** The whole of what an edition that does not track carried devices says about one. */
@Composable
private fun AreaActivityNotice(hudState: SentinelHudState) {
    if (!hudState.isScanning || !hudState.areaActivity) return
    HistoryNotice(
        text = "POLICE ACTIVITY NEARBY • GENERAL AREA ONLY",
        color = SentinelColors.PatrolCrimson,
        dim = SentinelColors.PatrolCrimsonDim
    )
}

/** Red card while several police units are together ahead (scene alerts, opt-in). */
@Composable
private fun SceneNotice(hudState: SentinelHudState) {
    val scene = hudState.scene ?: return
    if (!hudState.isScanning || !hudState.settings.sceneAlertsEnabled) return
    val text = if (scene.units >= 2) "POLICE SCENE • ${scene.units} UNITS" else "POLICE SCENE • OFFICERS OUT"
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = SentinelColors.PatrolCrimsonDim,
        border = BorderStroke(1.dp, SentinelColors.PatrolCrimson)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = SentinelColors.PatrolCrimson, modifier = Modifier.size(16.dp))
            Text(text = text, style = SentinelTextStyles.PillLabel, color = SentinelColors.PatrolCrimson, maxLines = 1)
        }
    }
}

/** R8 history ahead, the last encounter's recap and the Android Auto state (each opt-in). */
@Composable
private fun R8HistoryNotices(hudState: SentinelHudState) {
    if (!hudState.isScanning) return
    val settings = hudState.settings
    hudState.r8HotspotAhead?.takeIf { settings.r8HotspotMemoryEnabled }?.let { ahead ->
        val h = ahead.hotspot
        val band = com.sentinelr8.engine.trip.TripSummaries.bandLabel(h.band).uppercase(java.util.Locale.US)
        val count = h.passes?.let { "${h.occasions} OF $it PASSES" } ?: "${h.occasions}×"
        HistoryNotice(
            text = "$band HISTORY AHEAD • " +
                com.sentinelr8.service.LiveUpdateChip.shortDistance(ahead.meters).uppercase(java.util.Locale.US) + " • " + count,
            color = SentinelColors.RadarBandMagenta,
            dim = SentinelColors.RadarBandMagentaDim
        )
    }
    hudState.lastRecap?.takeIf { settings.encounterRecapEnabled }?.let { recap ->
        HistoryNotice(text = recap.text(), color = SentinelColors.TextSecondary, dim = SentinelColors.SurfaceDark)
    }
    if (settings.androidAutoModeEnabled && hudState.androidAutoConnected) {
        HistoryNotice(text = "ANDROID AUTO • FULL CALLOUTS, NO OVERLAY", color = SentinelColors.CrowdBlue, dim = SentinelColors.CrowdBlueDim)
    }
}

@Composable
private fun HistoryNotice(text: String, color: androidx.compose.ui.graphics.Color, dim: androidx.compose.ui.graphics.Color) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = dim,
        border = BorderStroke(1.dp, color)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            style = SentinelTextStyles.PillLabel,
            color = color,
            maxLines = 2
        )
    }
}

/** Amber card while a recurring patrol spot is ahead (patrol spot memory, opt-in). */
@Composable
private fun PatrolSpotNotice(hudState: SentinelHudState) {
    val ahead = hudState.patrolSpotAhead ?: return
    if (!hudState.isScanning || !hudState.settings.patrolSpotMemoryEnabled) return
    val text = "PATROL SPOT AHEAD • " + com.sentinelr8.service.LiveUpdateChip.shortDistance(ahead.meters).uppercase(java.util.Locale.US) +
        " • SEEN ${ahead.spot.days} DAYS"
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = SentinelColors.RouterAmberDim,
        border = BorderStroke(1.dp, SentinelColors.RouterAmber)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = SentinelColors.RouterAmber, modifier = Modifier.size(16.dp))
            Text(text = text, style = SentinelTextStyles.PillLabel, color = SentinelColors.RouterAmber, maxLines = 1)
        }
    }
}

/** Reads out everything about the top alert (opt-in button). */
@Composable
private fun WhatIsItButton(hudState: SentinelHudState) {
    if (!hudState.isScanning || !hudState.settings.whatIsItButtonEnabled) return
    androidx.compose.material3.OutlinedButton(
        onClick = { SentinelServiceController.speakWhatIsIt(null) },
        modifier = Modifier.fillMaxWidth().height(40.dp),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, SentinelColors.BorderActive)
    ) {
        Text("WHAT IS IT?", style = SentinelTextStyles.PillLabel, color = SentinelColors.TextPrimary)
    }
}

/** Amber card while the power governor has scanning turned down. */
@Composable
private fun PowerNotice(hudState: SentinelHudState) {
    if (!hudState.isScanning) return
    val text = com.sentinelr8.engine.power.PowerGovernor.hudText(hudState.powerState, hudState.batteryPercent) ?: return
    val critical = hudState.powerState.level == com.sentinelr8.engine.power.PowerLevel.CRITICAL
    val color = if (critical) SentinelColors.PatrolCrimson else SentinelColors.RouterAmber
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = SentinelColors.RouterAmberDim,
        border = BorderStroke(1.dp, color)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            Text(text = text, style = SentinelTextStyles.PillLabel, color = color, maxLines = 1)
        }
    }
}

private data class Quad(val text: String, val color: Color, val dim: Color, val action: (() -> Unit)?)

private const val READINESS_GRACE_MS = 8_000L
private const val READY_CARD_MS = 5_000L

@Composable
private fun WifiThrottleGuideDialog(onOpenDevOptions: () -> Unit, onDismiss: () -> Unit, onDontShowAgain: () -> Unit) {
    if (Edition.GUIDES_NEW_USERS) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Wi-Fi scan speed") },
            text = {
                Text(
                    "Android lets an app scan for Wi-Fi once every 30 seconds on average, so patrol-car routers may be " +
                        "heard a little late. Bluetooth is not affected, and there is nothing for you to change."
                )
            },
            confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
            dismissButton = { TextButton(onClick = onDontShowAgain) { Text("DON'T SHOW AGAIN") } }
        )
        return
    }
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
                    "Until then ${Edition.SHORT_NAME} slows to one Wi-Fi scan every 30 s. BLE is unaffected."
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

/** Radar proximity rings: IMMEDIATE, NEAR, MID, FAR. */
private val RADAR_RING_FRACTIONS = floatArrayOf(0.25f, 0.50f, 0.75f, 1.0f)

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
            color = color,
            maxLines = 1,
            softWrap = false
        )
    }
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
