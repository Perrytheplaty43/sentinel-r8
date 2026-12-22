package com.sentinelr8.screenshots

import com.sentinelr8.Edition
import com.sentinelr8.data.db.CrowdReportEntity
import com.sentinelr8.data.db.R8AlertEntity
import com.sentinelr8.data.db.TrackPointEntity
import com.sentinelr8.data.db.TripEntity
import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.CrowdLinkState
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.DirectionEstimate
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.DistanceEstimate
import com.sentinelr8.domain.model.LockoutEntry
import com.sentinelr8.domain.model.OverlayMode
import com.sentinelr8.domain.model.RelativeDirection
import com.sentinelr8.domain.model.RouteRelevance
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SightingRecord
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.SignatureRule
import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.domain.model.UserLabel
import com.sentinelr8.engine.aircraft.AircraftProjector
import com.sentinelr8.engine.intelligence.RssiTrace
import com.sentinelr8.engine.r8.R8MuteCodes

/**
 * Invented data for the renders. Cedar Hollow does not exist: its centre is the round coordinate
 * 40, -100, and every street, radio address, tail number and time below is made up.
 */
object DemoData {
    const val ZONE = "America/Chicago"
    /** Tuesday, June 16 2026, 5:42 PM in [ZONE]. */
    const val NOW = 1_781_649_720_000L
    const val CLOCK = "5:42"
    const val LAT = 40.0
    const val LON = -100.0
    const val ROAD = "Highway 9 N"
    private const val HEADING = 20f
    private const val MINUTE = 60_000L
    private const val DAY = 86_400_000L

    /** The edition's own choices, with crowd reports on so that every source has something to show. */
    val settings: SentinelSettings = Edition.sanitize(SentinelSettings(crowdEnabled = true))

    // ---------------------------------------------------------------- alerts

    private fun rule(id: String): SignatureRule = Edition.builtInRules.first { it.id == id }

    fun exact(meters: Double) = DistanceEstimate(meters, meters, meters, isExact = true, source = DirectionSource.EXACT_GPS)
    fun about(meters: Double) =
        DistanceEstimate(meters, meters * 0.8, meters * 1.25, isExact = false, source = DirectionSource.KINEMATIC_RF)
    /** Only "near", "100-300 ft" or "far" is honest. */
    fun band(meters: Double) =
        DistanceEstimate(meters, meters * 0.4, meters * 2.2, isExact = false, source = DirectionSource.KINEMATIC_RF, coarse = true)

    fun heardFrom(relative: RelativeDirection) =
        if (relative == RelativeDirection.UNKNOWN) DirectionEstimate.NONE
        else DirectionEstimate(relative, DirectionSource.KINEMATIC_RF, angularUncertaintyDeg = 40.0, confidence = 0.8f)

    fun bearing(relativeDeg: Double) = DirectionEstimate(
        relative = when {
            relativeDeg in -20.0..20.0 -> RelativeDirection.AHEAD
            relativeDeg in 20.0..75.0 -> RelativeDirection.AHEAD_RIGHT
            relativeDeg in -75.0..-20.0 -> RelativeDirection.AHEAD_LEFT
            relativeDeg in -120.0..120.0 -> RelativeDirection.BESIDE
            else -> RelativeDirection.BEHIND
        },
        source = DirectionSource.EXACT_GPS,
        relativeBearingDeg = relativeDeg,
        compassBearingDeg = (HEADING + relativeDeg + 360) % 360,
        angularUncertaintyDeg = 8.0,
        confidence = 0.95f
    )

    private fun place(relativeDeg: Double, meters: Double) = AircraftProjector.destination(LAT, LON, HEADING + relativeDeg, meters)

    /** A radio heard over the air, matched by the built-in rule [ruleId]. */
    fun radio(
        ruleId: String,
        confidence: ConfidenceLevel = ConfidenceLevel.HIGH,
        relative: RelativeDirection = RelativeDirection.AHEAD,
        trend: ApproachTrend = ApproachTrend.APPROACHING,
        bars: Int = 6,
        distance: DistanceEstimate? = about(140.0),
        mac: String = "02:00:5E:00:00:01",
        name: String? = null
    ): DetectedThreat {
        val r = rule(ruleId)
        val source = if (r.category == ThreatCategory.MOBILE_PATROL_BLE) SignalSource.BLE else SignalSource.WIFI
        val rssi = -96 + bars * 6
        return DetectedThreat(
            id = "demo:$ruleId:$mac", macOrId = mac, displayName = r.label, vendor = r.vendor,
            category = r.category, confidence = confidence, source = source,
            rawRssi = rssi, smoothedRssi = rssi.toDouble(), signalBars = bars, trend = trend,
            firstSeenMs = NOW - 48_000, lastSeenMs = NOW - 400,
            peakRssi = rssi + 3, observedName = name, ruleId = ruleId,
            matchEvidence = name?.let { "NAME '$it'" } ?: "OUI ${mac.take(8)}",
            direction = heardFrom(relative), distanceEstimate = distance, distanceMeters = distance?.meters,
            signalHistory = climb(rssi)
        )
    }

    /** Two minutes of a signal rising to [rssi], with the wobble a real one has. */
    fun climb(rssi: Int): List<Pair<Long, Int>> = List(60) { i ->
        val wobble = intArrayOf(0, 2, -1, 3, -2, 1, -3)[i % 7]
        NOW - (59 - i) * 2_000L to (-97 + (rssi + 97) * i / 59 + wobble)
    }

    fun patrol(
        confidence: ConfidenceLevel = ConfidenceLevel.HIGH,
        relative: RelativeDirection = RelativeDirection.AHEAD,
        trend: ApproachTrend = ApproachTrend.APPROACHING,
        bars: Int = 7,
        distance: DistanceEstimate? = about(140.0)
    ) = radio("radar_lightbar_ble", confidence, relative, trend, bars, distance)

    fun router(
        confidence: ConfidenceLevel = ConfidenceLevel.MEDIUM,
        relative: RelativeDirection = RelativeDirection.BESIDE,
        trend: ApproachTrend = ApproachTrend.STEADY,
        bars: Int = 5,
        distance: DistanceEstimate? = band(60.0)
    ) = radio("cradlepoint_router", confidence, relative, trend, bars, distance, mac = "00:30:44:00:00:03", name = "CH-UNIT-DEMO")

    fun camera(
        confidence: ConfidenceLevel = ConfidenceLevel.HIGH,
        relativeDeg: Double = 35.0,
        trend: ApproachTrend = ApproachTrend.APPROACHING,
        bars: Int = 6,
        meters: Double = 128.0
    ) = radio("flock_safety_alpr", confidence, trend = trend, bars = bars, mac = "02:00:5E:00:00:05").let {
        val (lat, lon) = place(relativeDeg, meters)
        it.copy(direction = bearing(relativeDeg), distanceEstimate = exact(meters), distanceMeters = meters, latitude = lat, longitude = lon)
    }

    fun crowd(
        subtype: String = "POLICE_HIDING",
        street: String? = ROAD,
        confidence: ConfidenceLevel = ConfidenceLevel.HIGH,
        relativeDeg: Double = 6.0,
        meters: Double = 1_930.0,
        ageMin: Int = 4,
        trend: ApproachTrend = ApproachTrend.APPROACHING,
        onRoute: Boolean = true
    ): DetectedThreat {
        val (lat, lon) = place(relativeDeg, meters)
        val label = when (subtype) {
            "POLICE_VISIBLE" -> "Police Visible"
            "POLICE_WITH_MOBILE_CAMERA" -> "Mobile Speed Camera"
            else -> "Police Hiding"
        }
        val bars = (8 - meters / 700).toInt().coerceIn(1, 8)
        return DetectedThreat(
            id = "CROWD:demo:$subtype:$street", macOrId = "CROWD:demo:$subtype:$street",
            displayName = if (street == null) label else "$label · $street", vendor = street ?: "Crowd report",
            category = ThreatCategory.CROWD_POLICE, confidence = confidence, source = SignalSource.CROWD,
            rawRssi = -60, smoothedRssi = -60.0, signalBars = bars, trend = trend,
            firstSeenMs = NOW - ageMin * MINUTE, lastSeenMs = NOW, latitude = lat, longitude = lon,
            distanceMeters = meters, subtype = subtype, direction = bearing(relativeDeg), distanceEstimate = exact(meters),
            isMuted = !onRoute, routeRelevance = if (onRoute) RouteRelevance.ON_ROUTE else RouteRelevance.OFF_ROUTE_MUTED
        )
    }

    fun aircraft(
        confidence: ConfidenceLevel = ConfidenceLevel.HIGH,
        relativeDeg: Double = -38.0,
        meters: Double = 5_150.0,
        trend: ApproachTrend = ApproachTrend.APPROACHING,
        orbiting: Boolean = false,
        name: String = "State Patrol · Cessna 206",
        operator: String = "Cedar State Patrol"
    ): DetectedThreat {
        val (lat, lon) = place(relativeDeg, meters)
        val bars = (8 - meters / 2_500).toInt().coerceIn(1, 8)
        return DetectedThreat(
            id = "ADSB:demo:$name", macOrId = "ADSB:demo:$name", displayName = name, vendor = operator,
            category = ThreatCategory.POLICE_AIRCRAFT, confidence = confidence, source = SignalSource.ADSB,
            rawRssi = -66, smoothedRssi = -66.0, signalBars = bars, trend = trend,
            firstSeenMs = NOW - 6 * MINUTE, lastSeenMs = NOW - 2_000, latitude = lat, longitude = lon,
            distanceMeters = meters, observedName = "DEMO206", ruleId = "adsb-registry", matchEvidence = "registry",
            direction = bearing(relativeDeg), distanceEstimate = exact(meters), altitudeFeet = 2_400, groundSpeedKnots = 95,
            registration = "N00DM", aircraftType = "C206", isOrbiting = orbiting, trackDegrees = 70.0
        )
    }

    /** What the detector reports: a band, an arrow and bars, never a distance. */
    fun r8(
        name: String = "R8 Ka 34.700 GHz",
        ghz: Double? = 34.700,
        relative: RelativeDirection = RelativeDirection.AHEAD,
        bars: Int = 5,
        muteCode: Int? = R8MuteCodes.NOT_MUTED,
        confidence: ConfidenceLevel = ConfidenceLevel.HIGH
    ) = DetectedThreat(
        id = "r8_demo_$name", macOrId = "R8:KA", displayName = name, vendor = "Uniden R8",
        category = ThreatCategory.RADAR_BAND, confidence = confidence, source = SignalSource.UNIDEN_R8,
        rawRssi = -95 + bars * 7, smoothedRssi = -95.0 + bars * 7, signalBars = bars,
        trend = when (relative) {
            RelativeDirection.AHEAD -> ApproachTrend.APPROACHING
            RelativeDirection.BEHIND -> ApproachTrend.RECEDING
            else -> ApproachTrend.STEADY
        },
        firstSeenMs = NOW - 3_000, lastSeenMs = NOW, matchEvidence = "R8 BLE",
        direction = DirectionEstimate(relative, DirectionSource.UNIDEN_R8, angularUncertaintyDeg = 35.0, confidence = 0.95f),
        r8MuteCode = muteCode, r8FrequencyGhz = ghz
    )

    val customRule = SignatureRule(
        id = "custom_demo", label = "Campus Security Router", vendor = "Demo rule", category = ThreatCategory.CUSTOM,
        baseConfidence = ConfidenceLevel.MEDIUM, ssidOrNameRegex = "(?i)^demo-campus-", isCustom = true
    )

    fun custom(
        confidence: ConfidenceLevel = ConfidenceLevel.MEDIUM,
        relative: RelativeDirection = RelativeDirection.UNKNOWN,
        trend: ApproachTrend = ApproachTrend.STEADY
    ) = router(confidence, relative, trend, bars = 4).copy(
        id = "demo:custom", macOrId = "02:00:5E:00:00:09", displayName = customRule.label, vendor = customRule.vendor,
        category = ThreatCategory.CUSTOM, observedName = "demo-campus-04", ruleId = customRule.id, matchEvidence = "NAME 'demo-campus-04'"
    )

    /** One alert of [category] at [confidence], each level from a different side and moving differently. */
    fun alert(category: ThreatCategory, confidence: ConfidenceLevel): DetectedThreat {
        val high = confidence == ConfidenceLevel.HIGH
        val medium = confidence == ConfidenceLevel.MEDIUM
        val trend = if (high) ApproachTrend.APPROACHING else if (medium) ApproachTrend.STEADY else ApproachTrend.RECEDING
        val relative = if (high) RelativeDirection.AHEAD else if (medium) RelativeDirection.AHEAD_LEFT else RelativeDirection.BEHIND
        val angle = if (high) 8.0 else if (medium) 48.0 else 165.0
        val bars = if (high) 7 else if (medium) 5 else 2
        return when (category) {
            ThreatCategory.MOBILE_PATROL_BLE -> patrol(confidence, relative, trend, bars, about(if (high) 90.0 else if (medium) 240.0 else 420.0))
            ThreatCategory.MOBILE_PATROL_ROUTER ->
                router(confidence, if (medium) RelativeDirection.BESIDE else relative, trend, bars, band(if (high) 22.0 else if (medium) 60.0 else 160.0))
            ThreatCategory.FIXED_ALPR -> camera(confidence, angle, trend, bars, if (high) 128.0 else if (medium) 310.0 else 640.0)
            ThreatCategory.CROWD_POLICE -> crowd(
                subtype = if (high) "POLICE_WITH_MOBILE_CAMERA" else if (medium) "POLICE_HIDING" else "POLICE_VISIBLE",
                street = if (medium) "Juniper Rd" else if (high) ROAD else null,
                confidence = confidence, relativeDeg = angle, trend = trend,
                meters = if (high) 640.0 else if (medium) 1_930.0 else 3_860.0, ageMin = if (high) 1 else if (medium) 12 else 75
            )
            ThreatCategory.POLICE_AIRCRAFT -> aircraft(
                confidence, -angle, if (high) 2_100.0 else if (medium) 5_150.0 else 12_800.0, trend, orbiting = high,
                name = if (high) "State Patrol · Cessna 206" else if (medium) "County Sheriff · Bell 407" else "Police aircraft · DEMO31"
            )
            ThreatCategory.RADAR_BAND -> r8(
                name = if (high) "R8 Ka 34.700 GHz" else if (medium) "R8 K 24.150 GHz" else "R8 Laser",
                ghz = if (high) 34.700 else if (medium) 24.150 else null,
                relative = if (medium) RelativeDirection.BESIDE else relative, bars = bars, confidence = confidence
            )
            ThreatCategory.CUSTOM -> custom(confidence, if (medium) RelativeDirection.UNKNOWN else relative, trend)
        }
    }

    // ------------------------------------------------------------- HUD states

    /** Before START, just opened. */
    fun idle() = SentinelHudState(settings = settings)

    /** Driving at 63 with every source working and nothing around. */
    fun driving(settings: SentinelSettings = this.settings) = SentinelHudState(
        isScanning = true, bleActive = true, wifiActive = true, speedMph = 63f,
        headingDegrees = HEADING, headingValid = true, currentLatitude = LAT, currentLongitude = LON,
        locationTimestampMs = NOW - 500, settings = settings, batteryPercent = 82,
        crowdStatus = "Demo Reports · Live · 0 Police", crowdState = CrowdLinkState.OK, adsbStatus = "ADS-B OK", currentRoadName = ROAD
    )

    /** [threats] sorted into the feeds they come from; the first is the top alert unless it is quiet. */
    fun SentinelHudState.with(vararg threats: DetectedThreat, top: DetectedThreat? = threats.firstOrNull()) = copy(
        activeThreats = threats.filter { it.source != SignalSource.CROWD && it.source != SignalSource.ADSB },
        crowdAlerts = threats.filter { it.source == SignalSource.CROWD },
        aircraftAlerts = threats.filter { it.source == SignalSource.ADSB },
        topThreat = top,
        crowdStatus = threats.filter { it.source == SignalSource.CROWD }.let { reports ->
            if (reports.isEmpty()) crowdStatus else "Demo Reports · Live · ${reports.count { !it.isMuted }}/${reports.size} On-Route"
        }
    )

    fun SentinelHudState.set(change: SentinelSettings.() -> SentinelSettings) = copy(settings = Edition.sanitize(settings.change()))

    /** A busy minute: something from each direction, one report on another road. */
    fun several() = driving().with(
        patrol(), camera(), router(), crowd(),
        crowd("POLICE_VISIBLE", "Main St", ConfidenceLevel.MEDIUM, relativeDeg = 70.0, meters = 3_860.0, ageMin = 22, trend = ApproachTrend.STEADY, onRoute = false),
        aircraft(orbiting = true)
    )

    /** The lab build with a detector linked. */
    fun r8Linked(status: String = "Connected (R8 DEMO)") = driving(
        settings.copy(unidenR8Enabled = true)
    ).copy(unidenR8Status = status)

    /** Every optional switch on, for the long version of Setup. */
    fun everythingOn() = driving().set {
        copy(
            wifiRttEnabled = true, unidenR8Enabled = true, r8HardwareMuteEnabled = true, driveLogEnabled = true,
            overlayMode = OverlayMode.ALWAYS_WHILE_SCANNING, voiceEmergencyRouters = true, civilianSsids = setOf("demo transit 12", "demo shuttle"),
            readinessVoiceEnabled = true, readinessCardEnabled = true, carDeviceAddress = "02:00:5E:00:00:77", carDeviceName = "Demo Car Audio",
            autoStartOnCarConnect = true, autoStopOnCarDisconnect = true, autoStopParkedMinutes = 15, watchBuzzEnabled = true,
            powerGovernorEnabled = true, burnInShiftEnabled = true, alertBrightnessBoost = true, pacingAlertsEnabled = true,
            seenBeforeEnabled = true, sceneAlertsEnabled = true, whatIsItButtonEnabled = true, patrolSpotMemoryEnabled = true,
            tripRecorderEnabled = true, r8HotspotMemoryEnabled = true, r8CorroborationEnabled = true, encounterRecapEnabled = true,
            androidAutoModeEnabled = true, crowdReportMemoryEnabled = true
        )
    }

    // ------------------------------------------------------------- saved data

    fun sightings(): List<SightingRecord> {
        val kinds = listOf(patrol(), router(), camera(), radio("axon_signal_ble", mac = "02:00:5E:00:00:06"), radio("sierra_airlink_router", mac = "02:00:5E:00:00:07"), camera(meters = 310.0))
        return List(24) { i ->
            val t = kinds[i % kinds.size]
            val (lat, lon) = AircraftProjector.destination(LAT, LON, i * 47.0 % 360, 250.0 + i * 95)
            SightingRecord(
                macOrId = t.macOrId, label = t.displayName, vendor = t.vendor, category = t.category,
                confidence = ConfidenceLevel.entries[i % 3], source = t.source, peakRssi = -52 - (i * 7) % 40,
                latitude = lat, longitude = lon, speedMph = 24f + (i * 11) % 48,
                // Three drives: today, yesterday, last week.
                timestampMs = NOW - (if (i < 8) 0 else if (i < 16) DAY else 7 * DAY) - (i % 8) * 7 * MINUTE - 5 * MINUTE,
                observedName = t.observedName, ruleId = t.ruleId, matchEvidence = t.matchEvidence,
                directionClass = t.direction.relative.name, passed = i % 2 == 0,
                userLabel = when (i) { 1 -> UserLabel.POLICE.name; 4 -> UserLabel.NOT_POLICE.name; else -> null },
                rssiTrace = RssiTrace.encode(climb(-52 - (i * 7) % 40))
            )
        }
    }

    /** One router beside a stop on three days: what the lockout suggestions look for. */
    fun parkedSightings(): List<SightingRecord> = List(4) { i ->
        val r = router()
        SightingRecord(
            macOrId = "02:00:5E:00:00:08", label = r.displayName, vendor = r.vendor, category = r.category, confidence = ConfidenceLevel.MEDIUM,
            source = SignalSource.WIFI, peakRssi = -58, latitude = LAT + 0.01, longitude = LON - 0.01, speedMph = 0f,
            timestampMs = NOW - (i + 1) * DAY, observedName = "DEMO-DEPOT", ruleId = r.ruleId, matchEvidence = r.matchEvidence
        )
    }

    fun lockouts(): List<LockoutEntry> = listOf(
        LockoutEntry(macOrId = "00:30:44:00:00:0A", label = rule("cradlepoint_router").label, latitude = LAT + 0.004, longitude = LON + 0.006, createdAtMs = NOW - 3 * DAY),
        LockoutEntry(macOrId = "02:00:5E:00:00:0B", label = "Demo Transit Garage", latitude = LAT - 0.006, longitude = LON - 0.004, radiusMeters = 300.0, createdAtMs = NOW - 20 * DAY)
    )

    fun trips(): List<TripEntity> = listOf(
        TripEntity(startMs = NOW - 62 * MINUTE, endMs = NOW - 3 * MINUTE, distanceMeters = 61_200.0, maxSpeedMph = 71f, pointCount = 40),
        TripEntity(startMs = NOW - DAY - 62 * MINUTE, endMs = NOW - DAY - 4 * MINUTE, distanceMeters = 28_400.0, maxSpeedMph = 66f, pointCount = 0),
        TripEntity(startMs = NOW - 5 * DAY, endMs = NOW - 5 * DAY + 14 * MINUTE, distanceMeters = 9_100.0, maxSpeedMph = 45f, pointCount = 0)
    )

    /** The newest trip's trail: in from the south-west, along the highway. */
    fun track(tripId: Long): List<TrackPointEntity> = List(40) { i ->
        val f = i / 39.0
        TrackPointEntity(
            tripId = tripId, timestampMs = NOW - 62 * MINUTE + (59 * MINUTE * f).toLong(),
            latitude = LAT - 0.016 + 0.024 * f, longitude = LON - 0.012 + 0.012 * f + 0.003 * kotlin.math.sin(f * 6),
            speedMph = 40f, headingDeg = HEADING
        )
    }

    fun r8Alerts(): List<R8AlertEntity> = List(3) { i ->
        R8AlertEntity(
            startMs = NOW - (20 + i * 9) * MINUTE, endMs = NOW - (19 + i * 9) * MINUTE, band = if (i == 1) "K" else "KA",
            frequencyGhz = if (i == 1) 24.150 else 34.700, peakBars = 6 - i, latitude = LAT + 0.003 * i, longitude = LON - 0.002 * i,
            headingDeg = HEADING, speedMph = 61f, corroborated = i == 0
        )
    }

    fun reports(): List<CrowdReportEntity> = List(4) { i ->
        CrowdReportEntity(
            id = "demo-report-$i", subtype = "POLICE_HIDING", latitude = LAT + 0.005 * i, longitude = LON + 0.003,
            firstSeenMs = NOW - (30 + i) * MINUTE, lastSeenMs = NOW - (20 + i) * MINUTE, closestMeters = 40.0
        )
    }
}
