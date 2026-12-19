package com.sentinelr8.ui.map

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.widget.Toast
import androidx.core.content.ContextCompat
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.sentinelr8.domain.model.RouteRelevance
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.domain.model.SightingRecord
import com.sentinelr8.ui.hud.HudStatusText
import com.sentinelr8.ui.theme.SentinelColors
import com.sentinelr8.ui.theme.SentinelTextStyles
import com.sentinelr8.ui.theme.accentColor
import org.osmdroid.tileprovider.cachemanager.CacheManager
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.FolderOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import kotlin.math.roundToInt

/**
 * Dark-OLED color filter for standard OpenStreetMap (MAPNIK) tiles:
 * inverts luminance while preserving cool slate/navy tones for glare-free night driving
 * with zero API key requirements.
 */
private fun createDarkOledTileFilter(): ColorMatrixColorFilter {
    val invert = ColorMatrix(
        floatArrayOf(
            -1f, 0f, 0f, 0f, 235f,
            0f, -1f, 0f, 0f, 238f,
            0f, 0f, -1f, 0f, 245f,
            0f, 0f, 0f, 1f, 0f
        )
    )
    // Slight desaturation so inverted map features stay clean against crimson/amber/cyan markers
    val desaturate = ColorMatrix().apply { setSaturation(0.35f) }
    invert.postConcat(desaturate)
    return ColorMatrixColorFilter(invert)
}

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
    var showCrowd by remember { mutableStateOf(true) }
    var showAir by remember { mutableStateOf(true) }
    var hasAutoCentered by remember { mutableStateOf(false) }
    // Follow mode: the map keeps the car centred until the driver drags it; the recenter button
    // turns it back on. Without it the car drove off the edge of the map within a minute.
    var followCar by rememberSaveable { mutableStateOf(true) }
    val lastFollowed = remember { arrayOfNulls<GeoPoint>(1) }
    var offlineStatus by remember { mutableStateOf<String?>(null) }
    var fallbackLocation by remember { mutableStateOf(resolveBestLastKnownLocation(context)) }

    val effectiveLat = hudState.currentLatitude ?: fallbackLocation?.latitude
    val effectiveLon = hudState.currentLongitude ?: fallbackLocation?.longitude

    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            overlayManager.tilesOverlay.setColorFilter(createDarkOledTileFilter())
            setMultiTouchControls(true)
            setUseDataConnection(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            val initLoc = fallbackLocation
            if (initLoc != null) {
                controller.setZoom(15.0)
                controller.setCenter(GeoPoint(initLoc.latitude, initLoc.longitude))
                hasAutoCentered = true
            } else {
                // Show broad US view instead of zooming into an empty rural field before GPS fix
                controller.setZoom(4.5)
                controller.setCenter(GeoPoint(39.8283, -98.5795))
            }
            setBackgroundColor(AndroidColor.BLACK)
        }
    }
    val layers = remember(mapView) { MapLayers(context, mapView) }

    DisposableEffect(mapView) {
        val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        mapView.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    downX = ev.x
                    downY = ev.y
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    // A one-finger drag past the touch slop is a pan; taps and pinch-zoom keep following.
                    if (ev.pointerCount == 1 &&
                        (kotlin.math.abs(ev.x - downX) > slop || kotlin.math.abs(ev.y - downY) > slop)
                    ) {
                        followCar = false
                    }
                }
            }
            false
        }
        onDispose { mapView.setOnTouchListener(null) }
    }

    LaunchedEffect(Unit) {
        if (hudState.currentLatitude == null) {
            requestFreshLocation(context) { loc ->
                fallbackLocation = loc
                if (!hasAutoCentered) {
                    mapView.controller.animateTo(GeoPoint(loc.latitude, loc.longitude), 15.0, 450L)
                    hasAutoCentered = true
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        mapView.onResume()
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
            mapView.onPause()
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
                if (!hasAutoCentered && effectiveLat != null && effectiveLon != null) {
                    view.controller.setCenter(GeoPoint(effectiveLat, effectiveLon))
                    view.controller.setZoom(15.0)
                    hasAutoCentered = true
                }
                if (followCar && hasAutoCentered && effectiveLat != null && effectiveLon != null) {
                    val prev = lastFollowed[0]
                    if (prev == null || prev.latitude != effectiveLat || prev.longitude != effectiveLon) {
                        val point = GeoPoint(effectiveLat, effectiveLon)
                        lastFollowed[0] = point
                        view.controller.setCenter(point)
                    }
                }

                layers.render(
                    hudState = hudState,
                    effectiveLat = effectiveLat,
                    effectiveLon = effectiveLon,
                    sightings = sightings,
                    lockouts = lockouts,
                    showRf = showRf,
                    showSightings = showSightings,
                    showLockouts = showLockouts,
                    showCrowd = showCrowd,
                    showAir = showAir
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
                label = "CROWD (${hudState.crowdAlerts.size})",
                selected = showCrowd,
                color = SentinelColors.CrowdBlue,
                onClick = { showCrowd = !showCrowd }
            )
            MapFilterChip(
                label = "AIR (${hudState.aircraftAlerts.size})",
                selected = showAir,
                color = SentinelColors.AviationViolet,
                onClick = { showAir = !showAir }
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
            MapFilterChip(
                label = offlineStatus ?: "SAVE AREA OFFLINE",
                selected = offlineStatus != null,
                color = SentinelColors.ArmedGreen,
                onClick = {
                    if (offlineStatus == null) {
                        offlineStatus = "PREPARING…"
                        saveVisibleAreaOffline(context, mapView) { status -> offlineStatus = status }
                    }
                }
            )
        }

        // Bottom-left GPS / crowd telemetry badge
        Surface(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 14.dp, end = 14.dp, bottom = 30.dp),
            shape = RoundedCornerShape(10.dp),
            color = SentinelColors.SurfaceDark.copy(alpha = 0.9f),
            border = BorderStroke(1.dp, SentinelColors.BorderSubtle)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = if (effectiveLat != null && effectiveLon != null) {
                        "${"%.4f".format(effectiveLat)}, ${"%.4f".format(effectiveLon)}"
                    } else {
                        "WAITING FOR GPS FIX"
                    },
                    style = SentinelTextStyles.TelemetryMonoSmall,
                    color = SentinelColors.TextPrimary
                )
                Text(
                    text = "${hudState.speedMph.roundToInt()} MPH • SABRE: ${hudState.crowdStatus}",
                    style = SentinelTextStyles.PillLabel,
                    color = SentinelColors.TextMuted
                )
            }
        }

        // Recenter on car FAB
        FloatingActionButton(
            onClick = {
                followCar = true
                lastFollowed[0] = null
                val lat = effectiveLat
                val lon = effectiveLon
                if (lat != null && lon != null) {
                    mapView.controller.animateTo(GeoPoint(lat, lon), 15.5, 450L)
                } else if (!hasLocationPermission(context)) {
                    Toast.makeText(context, "Grant Location permission in Setup first", Toast.LENGTH_SHORT).show()
                } else {
                    val last = resolveBestLastKnownLocation(context)
                    if (last != null) {
                        fallbackLocation = last
                        mapView.controller.animateTo(GeoPoint(last.latitude, last.longitude), 15.5, 450L)
                    } else {
                        Toast.makeText(context, "Acquiring GPS fix…", Toast.LENGTH_SHORT).show()
                        requestFreshLocation(context) { loc ->
                            fallbackLocation = loc
                            mapView.controller.animateTo(GeoPoint(loc.latitude, loc.longitude), 15.5, 450L)
                        }
                    }
                }
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(14.dp)
                .size(48.dp),
            shape = CircleShape,
            containerColor = SentinelColors.ElevatedCard,
            contentColor = if (followCar) SentinelColors.FixedAlprCyan else SentinelColors.TextMuted
        ) {
            Icon(
                imageVector = Icons.Rounded.MyLocation,
                contentDescription = if (followCar) "Following vehicle" else "Recenter and follow vehicle"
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

/**
 * Persistent overlay layers. Static layers (lockouts, sightings) are rebuilt only when their data
 * or visibility changes, and icons are cached, so a 1 Hz HUD update no longer re-creates every
 * marker and bitmap on the main thread.
 */
private class MapLayers(private val context: Context, private val mapView: MapView) {
    private val lockoutLayer = FolderOverlay()
    private val sightingLayer = FolderOverlay()
    private val liveLayer = FolderOverlay()
    private val carMarker = Marker(mapView).apply {
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        setInfoWindow(null)
    }
    private val iconCache = HashMap<Triple<Int, Int, Float>, Drawable>()

    private var lastLockouts: List<LockoutEntry>? = null
    private var lastShowLockouts: Boolean? = null
    private var lastSightings: List<SightingRecord>? = null
    private var lastShowSightings: Boolean? = null
    private var carAdded = false

    init {
        mapView.overlays.add(lockoutLayer)
        mapView.overlays.add(sightingLayer)
        mapView.overlays.add(liveLayer)
        // Attribution required by OpenStreetMap / CARTO tile terms.
        mapView.overlays.add(CopyrightOverlay(context).apply {
            setTextColor(AndroidColor.argb(170, 200, 200, 200))
        })
    }

    fun render(
        hudState: SentinelHudState,
        effectiveLat: Double?,
        effectiveLon: Double?,
        sightings: List<SightingRecord>,
        lockouts: List<LockoutEntry>,
        showRf: Boolean,
        showSightings: Boolean,
        showLockouts: Boolean,
        showCrowd: Boolean,
        showAir: Boolean
    ) {
        if (lockouts !== lastLockouts || showLockouts != lastShowLockouts) {
            lastLockouts = lockouts
            lastShowLockouts = showLockouts
            lockoutLayer.items.clear()
            if (showLockouts) lockouts.forEach { lockoutLayer.add(lockoutCircle(it)) }
        }

        if (sightings !== lastSightings || showSightings != lastShowSightings) {
            lastSightings = sightings
            lastShowSightings = showSightings
            sightingLayer.items.clear()
            if (showSightings) {
                // Latest 150 keeps panning smooth.
                sightings.take(150).forEach { record ->
                    val lat = record.latitude ?: return@forEach
                    val lon = record.longitude ?: return@forEach
                    sightingLayer.add(Marker(mapView).apply {
                        position = GeoPoint(lat, lon)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        icon = dot(record.category.accentColor().copy(alpha = 0.7f).toArgb(), AndroidColor.BLACK, 5f)
                        title = "${record.label} (peak ${record.peakRssi} dBm)"
                        snippet = buildString {
                            append(record.vendor).append(" • ").append(record.macOrId)
                            record.observedName?.let { append(" • \"").append(it).append('"') }
                        }
                    })
                }
            }
        }

        // Live layer: a handful of markers, rebuilt each update with cached icons.
        liveLayer.items.clear()
        if (showCrowd) {
            hudState.crowdAlerts.forEach { addThreatMarker(it, null, null, 9f) }
        }
        if (showAir) {
            hudState.aircraftAlerts.forEach { addAircraftMarker(it) }
        }
        if (showRf) {
            hudState.activeThreats.forEach {
                addThreatMarker(it, effectiveLat, effectiveLon, 8f)
            }
        }

        if (effectiveLat != null && effectiveLon != null) {
            carMarker.position = GeoPoint(effectiveLat, effectiveLon)
            carMarker.icon = dot(SentinelColors.FixedAlprCyan.toArgb(), AndroidColor.WHITE, 8.5f)
            if (!carAdded) {
                // Keep the car above the data layers but below the attribution.
                mapView.overlays.add(mapView.overlays.size - 1, carMarker)
                carAdded = true
            }
        }
        mapView.invalidate()
    }

    private fun lockoutCircle(entry: LockoutEntry) = Polygon(mapView).apply {
        points = Polygon.pointsAsCircle(
            GeoPoint(entry.latitude, entry.longitude),
            entry.radiusMeters.coerceAtLeast(25.0)
        )
        fillPaint.color = AndroidColor.argb(55, 255, 176, 32)
        outlinePaint.color = AndroidColor.argb(180, 255, 176, 32)
        outlinePaint.strokeWidth = 2.5f
        title = "Lockout: ${entry.label} (${entry.radiusMeters.roundToInt()}m)"
    }

    private fun addThreatMarker(threat: DetectedThreat, fallbackLat: Double?, fallbackLon: Double?, radiusDp: Float) {
        val lat = threat.peakLatitude ?: threat.latitude ?: fallbackLat ?: return
        val lon = threat.peakLongitude ?: threat.longitude ?: fallbackLon ?: return
        liveLayer.add(Marker(mapView).apply {
            position = GeoPoint(lat, lon)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            icon = dot(threat.category.accentColor().toArgb(), AndroidColor.WHITE, radiusDp)
            // Reports off the car's road/direction stay visible but recede behind on-route ones.
            if (threat.routeRelevance == RouteRelevance.OFF_ROUTE_MUTED) alpha = OFF_ROUTE_MARKER_ALPHA
            title = threat.displayName
            snippet = buildString {
                append(threat.vendor)
                if (threat.distanceMeters != null) {
                    append(" • ${"%.1f".format(threat.distanceMeters / 1609.34)} mi")
                } else {
                    append(" • ${threat.smoothedRssi.roundToInt()} dBm (strongest here)")
                }
                if (!threat.subtype.isNullOrBlank()) {
                    append(" (${threat.subtype})")
                }
            }
        })
    }

    private fun addAircraftMarker(threat: DetectedThreat) {
        val lat = threat.latitude ?: return
        val lon = threat.longitude ?: return
        liveLayer.add(Marker(mapView).apply {
            position = GeoPoint(lat, lon)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            icon = aircraftIcon(threat.trackDegrees)
            if (threat.isMuted) alpha = OFF_ROUTE_MARKER_ALPHA
            title = threat.displayName
            snippet = buildString {
                append(threat.vendor)
                HudStatusText.aircraftIdLabel(threat.registration, threat.aircraftType)?.let { append(" • ").append(it) }
                HudStatusText.altitudeLabel(threat.altitudeFeet)?.let { append(" • ").append(it) }
                threat.groundSpeedKnots?.let { append(" • ").append(it).append(" kt") }
                threat.distanceMeters?.let { append(" • ${"%.1f".format(it / 1609.34)} mi") }
                if (threat.isOrbiting) append(" • ORBITING")
            }
        })
    }

    /** Plane glyph pointing along [trackDeg] (north-up map); 10-degree steps keep the cache small. */
    private fun aircraftIcon(trackDeg: Double?): Drawable {
        val step = trackDeg?.let { (((it % 360.0) + 360.0) % 360.0 / 10.0).roundToInt() % 36 * 10 } ?: -1
        return aircraftIconCache.getOrPut(step) { createAircraftDrawable(context, step) }
    }

    private val aircraftIconCache = HashMap<Int, Drawable>()

    private fun dot(fill: Int, stroke: Int, radiusDp: Float): Drawable =
        iconCache.getOrPut(Triple(fill, stroke, radiusDp)) { createDotDrawable(context, fill, stroke, radiusDp) }
}

private const val OFF_ROUTE_MARKER_ALPHA = 0.38f
private const val OFFLINE_MAX_TILES = 2_500
private const val OFFLINE_MAX_ZOOM = 16

/**
 * Downloads the visible area for offline use, from the current zoom up to two levels deeper
 * (capped at z16 and 2,500 tiles so the request stays a modest personal prefetch, not bulk
 * scraping of the tile server).
 */
private fun saveVisibleAreaOffline(context: Context, mapView: MapView, onStatus: (String?) -> Unit) {
    val box = mapView.boundingBox
    val zMin = mapView.zoomLevelDouble.toInt().coerceIn(3, OFFLINE_MAX_ZOOM)
    val manager = CacheManager(mapView)
    var zMax = (zMin + 2).coerceAtMost(OFFLINE_MAX_ZOOM)
    while (zMax > zMin && manager.possibleTilesInArea(box, zMin, zMax) > OFFLINE_MAX_TILES) zMax--
    val total = manager.possibleTilesInArea(box, zMin, zMax)
    if (total > OFFLINE_MAX_TILES) {
        onStatus("ZOOM IN TO SAVE")
        mapView.postDelayed({ onStatus(null) }, 3_000L)
        return
    }
    manager.downloadAreaAsyncNoUI(context, box, zMin, zMax, object : CacheManager.CacheManagerCallback {
        override fun onTaskComplete() {
            mapView.post { onStatus("SAVED z$zMin–$zMax") }
            mapView.postDelayed({ onStatus(null) }, 4_000L)
        }

        override fun onTaskFailed(errors: Int) {
            mapView.post { onStatus("SAVED ($errors FAILED)") }
            mapView.postDelayed({ onStatus(null) }, 4_000L)
        }

        override fun updateProgress(progress: Int, currentZoomLevel: Int, zoomMin: Int, zoomMax: Int) {
            mapView.post { onStatus("SAVING ${(100 * progress / total.coerceAtLeast(1)).coerceAtMost(100)}%") }
        }

        override fun downloadStarted() {
            mapView.post { onStatus("SAVING 0%") }
        }

        override fun setPossibleTilesInArea(total: Int) = Unit
    })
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

/** Violet plane silhouette rotated [headingDeg] (or an unrotated diamond-plane when -1 = unknown). */
private fun createAircraftDrawable(context: Context, headingDeg: Int): Drawable {
    val density = context.resources.displayMetrics.density
    val size = (30f * density).roundToInt()
    val r = size * 0.40f
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val c = size / 2f
    val half = listOf(
        0.00f to -1.00f, 0.14f to -0.55f, 0.16f to -0.15f, 1.00f to 0.35f,
        1.00f to 0.55f, 0.16f to 0.25f, 0.12f to 0.70f, 0.48f to 0.92f,
        0.48f to 1.00f, 0.00f to 0.88f
    )
    val path = Path().apply {
        moveTo(c + half[0].first * r, c + half[0].second * r)
        half.drop(1).forEach { (x, y) -> lineTo(c + x * r, c + y * r) }
        half.drop(1).dropLast(1).asReversed().forEach { (x, y) -> lineTo(c - x * r, c + y * r) }
        close()
    }
    canvas.save()
    if (headingDeg >= 0) canvas.rotate(headingDeg.toFloat(), c, c)
    canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = SentinelColors.AviationViolet.toArgb()
    })
    canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        strokeJoin = Paint.Join.ROUND
        color = AndroidColor.WHITE
    })
    canvas.restore()
    return BitmapDrawable(context.resources, bitmap)
}

private fun hasLocationPermission(context: Context): Boolean {
    val fine = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    return fine || coarse
}

@SuppressLint("MissingPermission")
private fun resolveBestLastKnownLocation(context: Context): Location? {
    if (!hasLocationPermission(context)) return null
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val providers = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(LocationManager.FUSED_PROVIDER)
        }
        add(LocationManager.GPS_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
        add(LocationManager.PASSIVE_PROVIDER)
    }
    return providers
        .mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }
        .maxByOrNull { it.time }
}

@SuppressLint("MissingPermission")
private fun requestFreshLocation(context: Context, onLocation: (Location) -> Unit) {
    if (!hasLocationPermission(context)) return
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val provider = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                runCatching { lm.isProviderEnabled(LocationManager.FUSED_PROVIDER) }.getOrDefault(false) ->
                LocationManager.FUSED_PROVIDER
            runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false) ->
                LocationManager.NETWORK_PROVIDER
            else -> LocationManager.GPS_PROVIDER
        }
        runCatching {
            lm.getCurrentLocation(
                provider,
                CancellationSignal(),
                context.mainExecutor
            ) { loc ->
                if (loc != null) onLocation(loc)
            }
        }
    }
}
