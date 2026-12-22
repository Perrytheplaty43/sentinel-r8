package com.sentinelr8.ui.map

import androidx.compose.ui.unit.sp
import com.sentinelr8.openWebPage
import com.sentinelr8.Edition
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sentinelr8.SentinelApp
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.LockoutEntry
import com.sentinelr8.domain.model.RouteRelevance
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.domain.model.SightingRecord
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.ui.hud.HudStatusText
import com.sentinelr8.ui.theme.SentinelColors
import com.sentinelr8.ui.theme.SentinelTextStyles
import com.sentinelr8.ui.theme.accentColor
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.FolderOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import com.sentinelr8.engine.intelligence.HeatCell
import com.sentinelr8.engine.intelligence.HeatKind
import com.sentinelr8.engine.intelligence.HeatTime
import com.sentinelr8.engine.intelligence.HistoryHeatmap
import com.sentinelr8.engine.intelligence.PatrolCarPrivacy
import com.sentinelr8.ui.logs.TripMapSelection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import java.util.Locale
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
@SuppressLint("ClickableViewAccessibility")
fun RadarMapScreen(
    hudState: SentinelHudState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Lifecycle-aware: each logged sighting otherwise rebuilt 150 markers in the background.
    val sightings by remember { SentinelApp.repository.observeSightings() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val lockouts by remember { SentinelApp.repository.observeLockouts() }
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var showRf by rememberSaveable { mutableStateOf(true) }
    var showSightings by rememberSaveable { mutableStateOf(true) }
    var showLockouts by rememberSaveable { mutableStateOf(true) }
    var showCrowd by rememberSaveable { mutableStateOf(true) }
    var showAir by rememberSaveable { mutableStateOf(true) }
    // History heatmap and trip track: off until asked for (they read months of logs).
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var historyKind by rememberSaveable { mutableStateOf<HeatKind?>(null) }
    var historyTime by rememberSaveable { mutableStateOf(HeatTime.ANY) }
    var showTrip by rememberSaveable { mutableStateOf(false) }
    val selectedTrip by TripMapSelection.tripId.collectAsStateWithLifecycle()
    LaunchedEffect(selectedTrip) { if (selectedTrip != null) showTrip = true }
    val heatPoints by produceState<List<com.sentinelr8.engine.intelligence.HeatPoint>?>(null, showHistory) {
        if (showHistory && value == null) value = runCatching { SentinelApp.repository.heatPoints() }.getOrDefault(emptyList())
    }
    val heatCells by produceState(emptyList<HeatCell>(), showHistory, heatPoints, historyKind, historyTime) {
        val pts = heatPoints
        value = if (!showHistory || pts == null) emptyList() else withContext(Dispatchers.Default) {
            HistoryHeatmap.bin(pts, historyKind?.let { setOf(it) } ?: HeatKind.entries.toSet(), historyTime, System.currentTimeMillis())
        }
    }
    val tripTrack by produceState(emptyList<GeoPoint>(), showTrip, selectedTrip) {
        value = if (!showTrip) emptyList() else runCatching {
            val repo = SentinelApp.repository
            val id = selectedTrip ?: repo.observeTrips(1).first().firstOrNull()?.id
            id?.let { repo.trackOf(it).map { p -> GeoPoint(p.latitude, p.longitude) } }.orEmpty()
        }.getOrDefault(emptyList())
    }
    var hasAutoCentered by remember { mutableStateOf(false) }
    // Follow mode: the map keeps the car centred until the driver drags it; the recenter button
    // turns it back on. Without it the car drove off the edge of the map within a minute.
    var followCar by rememberSaveable { mutableStateOf(true) }
    val lastFollowed = remember { arrayOfNulls<GeoPoint>(1) }
    // Zoom and centre survive a rotation and a trip to another tab (they reset to z15 before).
    val camera = rememberSaveable(saver = MapCamera.StateSaver) { MapCamera() }
    var fallbackLocation by remember { mutableStateOf(resolveBestLastKnownLocation(context)) }

    val effectiveLat = hudState.currentLatitude ?: fallbackLocation?.latitude
    val effectiveLon = hudState.currentLongitude ?: fallbackLocation?.longitude

    val mapView = remember {
        MapView(context).apply {
            setTileSource(MapTiles.source())
            if (MapTiles.needsDarkFilter) {
                overlayManager.tilesOverlay.setColorFilter(createDarkOledTileFilter())
            } else {
                // The recolouring also darkened the grid shown while a tile loads.
                overlayManager.tilesOverlay.loadingBackgroundColor = AndroidColor.BLACK
                overlayManager.tilesOverlay.loadingLineColor = AndroidColor.rgb(24, 26, 32)
            }
            setMultiTouchControls(true)
            setUseDataConnection(MapTiles.isConfigured)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            val initLoc = fallbackLocation
            if (camera.isSet) {
                controller.setZoom(camera.zoom)
                controller.setCenter(GeoPoint(camera.lat, camera.lon))
                hasAutoCentered = true
            } else if (initLoc != null) {
                controller.setZoom(15.0)
                controller.setCenter(GeoPoint(initLoc.latitude, initLoc.longitude))
                hasAutoCentered = true
            } else {
                // Show broad US view instead of zooming into an empty rural field before GPS fix
                controller.setZoom(4.5)
                controller.setCenter(GeoPoint(39.8283, -98.5795))
            }
            setBackgroundColor(AndroidColor.BLACK)
        }.also {
            camera.view = it
            // The wide no-fix view must not be saved, or the map would never zoom to the car.
            camera.canCapture = { hasAutoCentered }
        }
    }
    val layers = remember(mapView) { MapLayers(context, mapView) }

    // The listener only watches for a pan and returns false, so MapView still handles every touch
    // itself (performClick and accessibility included): lint's ClickableViewAccessibility does
    // not apply.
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

    // Cancelled when the tab closes, so a late fix can't animate a detached map.
    DisposableEffect(Unit) {
        val request = if (hudState.currentLatitude == null) {
            requestFreshLocation(context) { loc ->
                fallbackLocation = loc
                if (!hasAutoCentered) {
                    mapView.controller.animateTo(GeoPoint(loc.latitude, loc.longitude), 15.0, 450L)
                    hasAutoCentered = true
                }
            }
        } else {
            null
        }
        onDispose { runCatching { request?.cancel() } }
    }

    // Adding the observer replays ON_RESUME when the screen is already resumed, so no explicit
    // onResume() here (it resumed the map twice, or while the activity was only started).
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
            camera.capture()
            camera.view = null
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
                    showAir = showAir,
                    heatCells = heatCells,
                    tripTrack = tripTrack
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
                label = "HISTORY",
                selected = showHistory,
                color = SentinelColors.PatrolCrimson,
                onClick = { showHistory = !showHistory }
            )
            if (showHistory) {
                MapFilterChip(
                    label = historyKind?.label?.uppercase(Locale.US) ?: "ALL KINDS",
                    selected = true,
                    color = SentinelColors.PatrolCrimson,
                    onClick = {
                        val kinds = listOf<HeatKind?>(null) + HeatKind.entries.filter { it != HeatKind.R8 || Edition.HAS_R8_BRIDGE }
                        historyKind = kinds[(kinds.indexOf(historyKind) + 1) % kinds.size]
                    }
                )
                MapFilterChip(
                    label = when (historyTime) {
                        HeatTime.ANY -> "ANY TIME"
                        HeatTime.THIS_HOUR -> "NOW ±2 H"
                        HeatTime.WEEKDAYS -> "WEEKDAYS"
                        HeatTime.WEEKENDS -> "WEEKENDS"
                    },
                    selected = true,
                    color = SentinelColors.PatrolCrimson,
                    onClick = { historyTime = HeatTime.entries[(historyTime.ordinal + 1) % HeatTime.entries.size] }
                )
            }
            MapFilterChip(
                label = if (selectedTrip != null) "TRIP" else "LAST TRIP",
                selected = showTrip,
                color = SentinelColors.FixedAlprCyan,
                onClick = {
                    showTrip = !showTrip
                    if (!showTrip) TripMapSelection.tripId.value = null
                }
            )
            // No "save area offline": osmdroid marks the OSM tile server no-bulk (its CacheManager
            // threw on a background thread and killed the app, scanner included), and OSM's tile
            // policy forbids prefetching.
        }

        // Bottom-left GPS / crowd telemetry badge
        Surface(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 14.dp, end = 14.dp, bottom = if (Edition.USES_STADIA_TILES) 40.dp else 30.dp),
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
                        String.format(Locale.US, "%.4f, %.4f", effectiveLat, effectiveLon)
                    } else {
                        "WAITING FOR GPS FIX"
                    },
                    style = SentinelTextStyles.TelemetryMonoSmall,
                    color = SentinelColors.TextPrimary
                )
                Text(
                    text = "${hudState.speedMph.roundToInt()} MPH • ${Edition.CROWD_LABEL}: ${hudState.crowdStatus}",
                    style = SentinelTextStyles.PillLabel,
                    color = SentinelColors.TextMuted
                )
            }
        }

        if (!MapTiles.isConfigured) {
            Text(
                "This build has no map key: alerts are drawn without a map.",
                style = SentinelTextStyles.TelemetryMonoSmall,
                color = SentinelColors.TextMuted,
                modifier = Modifier.align(Alignment.Center).padding(24.dp)
            )
        }
        if (Edition.USES_STADIA_TILES) {
            // Nothing may cover this line: the badge above it and the button beside it leave it room, and
            // its size ignores the system font size so that all three credits always fit.
            val creditSize = with(androidx.compose.ui.platform.LocalDensity.current) { 9.dp.toSp() }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 8.dp, end = 70.dp)
                    .horizontalScroll(rememberScrollState())
            ) {
                MapAttribution.PARTS.forEach { (label, url) ->
                    Text(
                        text = label,
                        style = SentinelTextStyles.TelemetryMonoSmall.copy(fontSize = creditSize, letterSpacing = 0.sp),
                        color = SentinelColors.TextSecondary,
                        maxLines = 1,
                        modifier = Modifier
                            .clickable(onClickLabel = "Open website") { openWebPage(context, url) }
                            .padding(horizontal = 4.dp, vertical = 8.dp)
                    )
                }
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
    private val historyLayer = FolderOverlay()
    private val tripLine = Polyline().apply {
        outlinePaint.color = AndroidColor.argb(200, 0, 229, 255)
        outlinePaint.strokeWidth = 6f
        setInfoWindow(null)
    }
    private var lastHeat: List<HeatCell>? = null
    private var lastTrack: List<GeoPoint>? = null
    private val lockoutLayer = FolderOverlay()
    private val sightingLayer = FolderOverlay()
    private val liveLayer = FolderOverlay()
    private val carMarker = Marker(mapView).apply {
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        setInfoWindow(null)
    }
    private val iconCache = HashMap<Triple<Int, Int, Float>, Drawable>()
    /** Live markers by threat, reused across updates (they were re-created every HUD tick). */
    private val liveMarkers = HashMap<String, Marker>()
    private val liveKeysThisFrame = HashSet<String>()

    private var lastLockouts: List<LockoutEntry>? = null
    private var lastShowLockouts: Boolean? = null
    private var lastSightings: List<SightingRecord>? = null
    private var lastShowSightings: Boolean? = null
    private var carAdded = false

    init {
        mapView.overlays.add(historyLayer)
        mapView.overlays.add(tripLine)
        mapView.overlays.add(lockoutLayer)
        mapView.overlays.add(sightingLayer)
        mapView.overlays.add(liveLayer)
        // Attribution required by the tile terms; Stadia's is the tappable line of its own below the badge.
        if (!Edition.USES_STADIA_TILES) mapView.overlays.add(CopyrightOverlay(context).apply {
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
        showAir: Boolean,
        heatCells: List<HeatCell>,
        tripTrack: List<GeoPoint>
    ) {
        if (heatCells !== lastHeat) {
            lastHeat = heatCells
            historyLayer.items.clear()
            val max = heatCells.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
            heatCells.forEach { cell ->
                val strength = cell.count.toFloat() / max
                historyLayer.add(Polygon(mapView).apply {
                    points = listOf(
                        GeoPoint(cell.minLat, cell.minLng), GeoPoint(cell.minLat, cell.maxLng),
                        GeoPoint(cell.maxLat, cell.maxLng), GeoPoint(cell.maxLat, cell.minLng)
                    )
                    fillPaint.color = AndroidColor.argb((50 + 150 * strength).toInt(), 255, 59, 48)
                    outlinePaint.color = AndroidColor.argb(90, 255, 59, 48)
                    outlinePaint.strokeWidth = 1f
                    title = "${cell.count} " + if (cell.count == 1) "occasion" else "occasions"
                    snippet = cell.summary
                })
            }
        }
        if (tripTrack !== lastTrack) {
            lastTrack = tripTrack
            tripLine.setPoints(tripTrack)
        }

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
                            append(record.vendor).append(" • ").append(PatrolCarPrivacy.screenId(record.macOrId, record.category))
                            record.observedName?.let { append(" • \"").append(it).append('"') }
                        }
                    })
                }
            }
        }

        // Live layer: one reused marker per threat, re-ordered and updated each tick. A threat that
        // left also closes its info window (a stale bubble used to stay on the map).
        liveLayer.items.clear()
        liveKeysThisFrame.clear()
        if (showCrowd) {
            hudState.crowdAlerts.forEach { addThreatMarker("crowd", it, null, null, 9f) }
        }
        if (showAir) {
            hudState.aircraftAlerts.forEach { addAircraftMarker(it) }
        }
        if (showRf) {
            hudState.activeThreats.forEach {
                addThreatMarker("rf", it, effectiveLat, effectiveLon, 8f)
            }
        }
        val iterator = liveMarkers.entries.iterator()
        while (iterator.hasNext()) {
            val (key, marker) = iterator.next()
            if (key !in liveKeysThisFrame) {
                if (marker.isInfoWindowShown) marker.closeInfoWindow()
                iterator.remove()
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

    /** The reused marker for [key], added to the live layer; a repeated key in one frame gets its own. */
    private fun liveMarker(key: String): Marker {
        var unique = key
        var n = 1
        while (!liveKeysThisFrame.add(unique)) unique = "$key#${n++}"
        val marker = liveMarkers.getOrPut(unique) {
            Marker(mapView).apply { setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER) }
        }
        liveLayer.add(marker)
        return marker
    }

    private fun addThreatMarker(kind: String, threat: DetectedThreat, fallbackLat: Double?, fallbackLon: Double?, radiusDp: Float) {
        val lat = threat.peakLatitude ?: threat.latitude ?: fallbackLat ?: return
        val lon = threat.peakLongitude ?: threat.longitude ?: fallbackLon ?: return
        liveMarker("$kind:${threat.id}").apply {
            position = GeoPoint(lat, lon)
            icon = dot(threat.category.accentColor().toArgb(), AndroidColor.WHITE, radiusDp)
            // Reports off the car's road/direction stay visible but recede behind on-route ones.
            alpha = if (threat.routeRelevance == RouteRelevance.OFF_ROUTE_MUTED) OFF_ROUTE_MARKER_ALPHA else 1f
            title = threat.displayName
            snippet = buildString {
                append(threat.vendor)
                if (threat.distanceMeters != null) {
                    append(" • ${String.format(java.util.Locale.US, "%.1f", threat.distanceMeters / 1609.34)} mi")
                } else if (!threat.rangeHidden) {
                    append(" • ${threat.smoothedRssi.roundToInt()} dBm (strongest here)")
                }
                if (threat.source == SignalSource.CROWD) {
                    // The readable report type, never the raw SABRE enum (POLICE_HIDING).
                    append(" (${HudStatusText.crowdLabel(threat.subtype)})")
                } else if (!threat.subtype.isNullOrBlank()) {
                    append(" (${threat.subtype})")
                }
            }
        }
    }

    private fun addAircraftMarker(threat: DetectedThreat) {
        val lat = threat.latitude ?: return
        val lon = threat.longitude ?: return
        liveMarker("air:${threat.id}").apply {
            position = GeoPoint(lat, lon)
            icon = aircraftIcon(threat.trackDegrees)
            alpha = if (threat.isMuted) OFF_ROUTE_MARKER_ALPHA else 1f
            title = threat.displayName
            snippet = buildString {
                append(threat.vendor)
                HudStatusText.aircraftIdLabel(threat.registration, threat.aircraftType)?.let { append(" • ").append(it) }
                HudStatusText.altitudeLabel(threat.altitudeFeet)?.let { append(" • ").append(it) }
                threat.groundSpeedKnots?.let { append(" • ").append(it).append(" kt") }
                threat.distanceMeters?.let { append(" • ${String.format(java.util.Locale.US, "%.1f", it / 1609.34)} mi") }
                if (threat.isOrbiting) append(" • ORBITING")
            }
        }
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

/**
 * Map zoom and centre, saved with the screen's state. [view] is read when the state is saved
 * (rotation, or leaving the tab), so panning and zooming cost nothing until then.
 */
private class MapCamera(var lat: Double = Double.NaN, var lon: Double = Double.NaN, var zoom: Double = Double.NaN) {
    var view: MapView? = null
    var canCapture: () -> Boolean = { true }

    val isSet: Boolean get() = !zoom.isNaN() && !lat.isNaN() && !lon.isNaN()

    fun capture() {
        val v = view ?: return
        // Before the first layout osmdroid only queues setCenter(), so mapCenter is not yet real.
        if (!canCapture() || !v.isLayoutOccurred) return
        runCatching {
            val c = v.mapCenter
            lat = c.latitude
            lon = c.longitude
            zoom = v.zoomLevelDouble
        }
    }

    companion object {
        val StateSaver: Saver<MapCamera, DoubleArray> = Saver(
            save = { it.capture(); doubleArrayOf(it.lat, it.lon, it.zoom) },
            restore = { MapCamera(it[0], it[1], it[2]) }
        )
    }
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

/** One fresh fix (Android 11+); returns the request's [CancellationSignal], or null if none was made. */
@SuppressLint("MissingPermission")
private fun requestFreshLocation(context: Context, onLocation: (Location) -> Unit): CancellationSignal? {
    if (!hasLocationPermission(context)) return null
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
    val provider = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            runCatching { lm.isProviderEnabled(LocationManager.FUSED_PROVIDER) }.getOrDefault(false) ->
            LocationManager.FUSED_PROVIDER
        runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false) ->
            LocationManager.NETWORK_PROVIDER
        else -> LocationManager.GPS_PROVIDER
    }
    val signal = CancellationSignal()
    return runCatching {
        lm.getCurrentLocation(provider, signal, context.mainExecutor) { loc ->
            if (loc != null) onLocation(loc)
        }
        signal
    }.getOrNull()
}
