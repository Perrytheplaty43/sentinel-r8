package com.sentinelr8.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sentinelr8.SentinelApp
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.LockoutEntry
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.domain.model.SightingRecord
import com.sentinelr8.ui.theme.SentinelColors
import com.sentinelr8.ui.theme.SentinelTextStyles
import com.sentinelr8.ui.theme.accentColor
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import kotlin.math.roundToInt

private val CartoDarkMatterTileSource = XYTileSource(
    "CartoDarkMatter",
    0,
    19,
    256,
    ".png",
    arrayOf(
        "https://a.basemaps.cartocdn.com/dark_all/",
        "https://b.basemaps.cartocdn.com/dark_all/",
        "https://c.basemaps.cartocdn.com/dark_all/",
        "https://d.basemaps.cartocdn.com/dark_all/"
    ),
    "© OpenStreetMap contributors, © CARTO"
)

@Composable
fun RadarMapScreen(
    hudState: SentinelHudState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val sightings by remember { SentinelApp.repository.observeSightings() }
        .collectAsState(initial = emptyList())
    val lockouts by remember { SentinelApp.repository.observeLockouts() }
        .collectAsState(initial = emptyList())

    var showRf by remember { mutableStateOf(true) }
    var showSightings by remember { mutableStateOf(true) }
    var showLockouts by remember { mutableStateOf(true) }
    var showWaze by remember { mutableStateOf(true) }
    var hasAutoCentered by remember { mutableStateOf(false) }

    val mapView = remember {
        MapView(context).apply {
            setTileSource(CartoDarkMatterTileSource)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(14.5)
            // Default US center until GPS fix arrives
            controller.setCenter(GeoPoint(39.8283, -98.5795))
            setBackgroundColor(AndroidColor.BLACK)
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SentinelColors.PitchBlack)
    ) {
        AndroidView(
            factory = { mapView },
            update = { view ->
                val curLat = hudState.currentLatitude
                val curLon = hudState.currentLongitude
                if (!hasAutoCentered && curLat != null && curLon != null) {
                    view.controller.setCenter(GeoPoint(curLat, curLon))
                    view.controller.setZoom(15.0)
                    hasAutoCentered = true
                }

                renderMapOverlays(
                    context = context,
                    mapView = view,
                    hudState = hudState,
                    sightings = sightings,
                    lockouts = lockouts,
                    showRf = showRf,
                    showSightings = showSightings,
                    showLockouts = showLockouts,
                    showWaze = showWaze
                )
            },
            modifier = Modifier.fillMaxSize()
        )

        // Top filter chips bar
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MapFilterChip(
                label = "RF (${hudState.activeThreats.size})",
                selected = showRf,
                color = SentinelColors.PatrolCrimson,
                onClick = { showRf = !showRf }
            )
            MapFilterChip(
                label = "WAZE (${hudState.wazeAlerts.size})",
                selected = showWaze,
                color = SentinelColors.WazeBlue,
                onClick = { showWaze = !showWaze }
            )
            MapFilterChip(
                label = "SIGHTINGS (${sightings.size})",
                selected = showSightings,
                color = SentinelColors.FixedAlprCyan,
                onClick = { showSightings = !showSightings }
            )
            MapFilterChip(
                label = "LOCKOUTS (${lockouts.size})",
                selected = showLockouts,
                color = SentinelColors.RouterAmber,
                onClick = { showLockouts = !showLockouts }
            )
        }

        // Bottom-left GPS/Waze telemetry badge
        Surface(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp),
            shape = RoundedCornerShape(10.dp),
            color = SentinelColors.SurfaceDark.copy(alpha = 0.9f),
            border = BorderStroke(1.dp, SentinelColors.BorderSubtle)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = if (hudState.currentLatitude != null && hudState.currentLongitude != null) {
                        "${"%.4f".format(hudState.currentLatitude)}, ${"%.4f".format(hudState.currentLongitude)}"
                    } else {
                        "WAITING FOR GPS FIX"
                    },
                    style = SentinelTextStyles.TelemetryMonoSmall,
                    color = SentinelColors.TextPrimary
                )
                Text(
                    text = "${hudState.speedMph.roundToInt()} MPH • WAZE: ${hudState.wazeStatus}",
                    style = SentinelTextStyles.PillLabel,
                    color = SentinelColors.TextMuted
                )
            }
        }

        // Recenter on car FAB
        FloatingActionButton(
            onClick = {
                val lat = hudState.currentLatitude
                val lon = hudState.currentLongitude
                if (lat != null && lon != null) {
                    mapView.controller.animateTo(GeoPoint(lat, lon), 15.5, 450L)
                }
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(14.dp)
                .size(48.dp),
            shape = CircleShape,
            containerColor = SentinelColors.ElevatedCard,
            contentColor = SentinelColors.FixedAlprCyan
        ) {
            Icon(
                imageVector = Icons.Rounded.MyLocation,
                contentDescription = "Recenter on vehicle"
            )
        }
    }
}

@Composable
private fun MapFilterChip(
    label: String,
    selected: Boolean,
    color: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = if (selected) color.copy(alpha = 0.22f) else SentinelColors.SurfaceDark.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, if (selected) color else SentinelColors.BorderSubtle)
    ) {
        Text(
            text = label,
            style = SentinelTextStyles.PillLabel,
            color = if (selected) color else SentinelColors.TextMuted,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

private fun renderMapOverlays(
    context: Context,
    mapView: MapView,
    hudState: SentinelHudState,
    sightings: List<SightingRecord>,
    lockouts: List<LockoutEntry>,
    showRf: Boolean,
    showSightings: Boolean,
    showLockouts: Boolean,
    showWaze: Boolean
) {
    mapView.overlays.clear()

    // 1. Shaded GPS Lockout circles
    if (showLockouts) {
        lockouts.forEach { entry ->
            val circle = Polygon(mapView).apply {
                points = Polygon.pointsAsCircle(
                    GeoPoint(entry.latitude, entry.longitude),
                    entry.radiusMeters.coerceAtLeast(25.0)
                )
                fillPaint.color = AndroidColor.argb(55, 255, 176, 32)
                outlinePaint.color = AndroidColor.argb(180, 255, 176, 32)
                outlinePaint.strokeWidth = 2.5f
                title = "Lockout: ${entry.label} (${entry.radiusMeters.roundToInt()}m)"
            }
            mapView.overlays.add(circle)
        }
    }

    // 2. Historical Sightings (limit to latest 150 for smooth map rendering)
    if (showSightings) {
        sightings.take(150).forEach { record ->
            val lat = record.latitude ?: return@forEach
            val lon = record.longitude ?: return@forEach
            val marker = Marker(mapView).apply {
                position = GeoPoint(lat, lon)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                icon = createDotDrawable(
                    context = context,
                    fillColor = record.category.accentColor().copy(alpha = 0.7f).toArgb(),
                    strokeColor = AndroidColor.BLACK,
                    radiusDp = 5f
                )
                title = "${record.label} (${record.peakRssi} dBm)"
                snippet = "${record.vendor} • ${record.macOrId}"
            }
            mapView.overlays.add(marker)
        }
    }

    // 3. Waze Live Police Pins
    if (showWaze) {
        hudState.wazeAlerts.forEach { alert ->
            addThreatMarker(
                context = context,
                mapView = mapView,
                threat = alert,
                fallbackLat = null,
                fallbackLon = null,
                radiusDp = 9f
            )
        }
    }

    // 4. Active RF Threats
    if (showRf) {
        hudState.activeThreats.forEach { threat ->
            addThreatMarker(
                context = context,
                mapView = mapView,
                threat = threat,
                fallbackLat = hudState.currentLatitude,
                fallbackLon = hudState.currentLongitude,
                radiusDp = 8f
            )
        }
    }

    // 5. Current Vehicle Marker
    val carLat = hudState.currentLatitude
    val carLon = hudState.currentLongitude
    if (carLat != null && carLon != null) {
        val carMarker = Marker(mapView).apply {
            position = GeoPoint(carLat, carLon)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            icon = createDotDrawable(
                context = context,
                fillColor = SentinelColors.FixedAlprCyan.toArgb(),
                strokeColor = AndroidColor.WHITE,
                radiusDp = 8.5f
            )
            title = "Vehicle (${hudState.speedMph.roundToInt()} MPH)"
        }
        mapView.overlays.add(carMarker)
    }

    mapView.invalidate()
}

private fun addThreatMarker(
    context: Context,
    mapView: MapView,
    threat: DetectedThreat,
    fallbackLat: Double?,
    fallbackLon: Double?,
    radiusDp: Float
) {
    val lat = threat.latitude ?: fallbackLat ?: return
    val lon = threat.longitude ?: fallbackLon ?: return
    val marker = Marker(mapView).apply {
        position = GeoPoint(lat, lon)
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        icon = createDotDrawable(
            context = context,
            fillColor = threat.category.accentColor().toArgb(),
            strokeColor = AndroidColor.WHITE,
            radiusDp = radiusDp
        )
        title = threat.displayName
        snippet = buildString {
            append(threat.vendor)
            if (threat.distanceMeters != null) {
                append(" • ${"%.1f".format(threat.distanceMeters / 1609.34)} mi")
            } else {
                append(" • ${threat.smoothedRssi.roundToInt()} dBm")
            }
            if (!threat.subtype.isNullOrBlank()) {
                append(" (${threat.subtype})")
            }
        }
    }
    mapView.overlays.add(marker)
}

private fun createDotDrawable(
    context: Context,
    fillColor: Int,
    strokeColor: Int,
    radiusDp: Float
): Drawable {
    val density = context.resources.displayMetrics.density
    val radiusPx = (radiusDp * density).roundToInt().coerceAtLeast(6)
    val strokePx = (2f * density).coerceAtLeast(2f)
    val size = ((radiusPx + strokePx) * 2).roundToInt()
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = size / 2f
    val cy = size / 2f

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = fillColor
    }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokePx
        color = strokeColor
    }
    canvas.drawCircle(cx, cy, radiusPx.toFloat(), fillPaint)
    canvas.drawCircle(cx, cy, radiusPx.toFloat(), strokePaint)
    return BitmapDrawable(context.resources, bitmap)
}
