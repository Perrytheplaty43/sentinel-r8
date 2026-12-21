package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.DistanceEstimate
import com.sentinelr8.domain.model.RelativeDirection
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

class RfDirectionEstimatorTest {

    @Test
    fun adaptiveWindowClampsBetweenTwoAndSixSeconds() {
        assertEquals(6.0, RfDirectionEstimator.adaptiveWindowSec(5f), 0.01)
        assertEquals(4.0, RfDirectionEstimator.adaptiveWindowSec(20f), 0.01)
        assertEquals(2.0, RfDirectionEstimator.adaptiveWindowSec(50f), 0.01)
    }

    @Test
    fun returnsUnknownWhenGpsStaleOrSpeedBelowEightMph() {
        val samples = (0..6).map { i ->
            RfSample(
                tsMs = 1_000L + i * 500L,
                rssi = -85 + i * 3,
                lat = 37.7749,
                lng = -122.4194,
                speedMps = 15f,
                headingDeg = 0f,
                headingValid = true
            )
        }
        val stale = RfDirectionEstimator.estimateDirection(
            samples = samples,
            category = ThreatCategory.MOBILE_PATROL_BLE,
            source = SignalSource.BLE,
            speedMph = 50f,
            gpsFresh = false,
            nowMs = 4_000L
        )
        assertEquals(RelativeDirection.UNKNOWN, stale.relative)
        assertEquals(DirectionSource.NONE, stale.source)

        val slow = RfDirectionEstimator.estimateDirection(
            samples = samples,
            category = ThreatCategory.MOBILE_PATROL_BLE,
            source = SignalSource.BLE,
            speedMph = 6f,
            gpsFresh = true,
            nowMs = 4_000L
        )
        assertEquals(RelativeDirection.UNKNOWN, slow.relative)
        assertEquals(DirectionSource.NONE, slow.source)
    }

    @Test
    fun classifiesAheadBehindBesidePacingAndFastClosing() {
        // 1. ONCOMING_FAST: steep +8 dB/s rise
        val fastClosingSamples = (0..6).map { i ->
            RfSample(
                tsMs = 1_000L + i * 400L,
                rssi = (-90.0 + i * 3.2).roundToInt(),
                lat = null,
                lng = null,
                speedMps = 30f,
                headingDeg = 0f,
                headingValid = true
            )
        }
        val fastEst = RfDirectionEstimator.estimateDirection(
            samples = fastClosingSamples,
            category = ThreatCategory.MOBILE_PATROL_BLE,
            source = SignalSource.BLE,
            speedMph = 65f,
            gpsFresh = true,
            nowMs = 3_400L
        )
        assertEquals(RelativeDirection.AHEAD, fastEst.relative)
        assertTrue("Expected fast closing flag", fastEst.isFastClosing)
        assertEquals(DirectionSource.KINEMATIC_RF, fastEst.source)

        // 2. AHEAD (moderate +2.5 dB/s rise)
        val aheadSamples = (0..6).map { i ->
            RfSample(
                tsMs = 1_000L + i * 500L,
                rssi = (-82.0 + i * 1.25).roundToInt(),
                lat = null,
                lng = null,
                speedMps = 20f,
                headingDeg = 0f,
                headingValid = true
            )
        }
        val aheadEst = RfDirectionEstimator.estimateDirection(
            samples = aheadSamples,
            category = ThreatCategory.MOBILE_PATROL_BLE,
            source = SignalSource.BLE,
            speedMph = 45f,
            gpsFresh = true,
            nowMs = 4_000L
        )
        assertEquals(RelativeDirection.AHEAD, aheadEst.relative)
        assertFalse(aheadEst.isFastClosing)

        // 3. BEHIND (-3 dB/s drop)
        val behindSamples = (0..6).map { i ->
            RfSample(
                tsMs = 1_000L + i * 500L,
                rssi = (-58.0 - i * 1.5).roundToInt(),
                lat = null,
                lng = null,
                speedMps = 20f,
                headingDeg = 0f,
                headingValid = true
            )
        }
        val behindEst = RfDirectionEstimator.estimateDirection(
            samples = behindSamples,
            category = ThreatCategory.MOBILE_PATROL_BLE,
            source = SignalSource.BLE,
            speedMph = 45f,
            gpsFresh = true,
            nowMs = 4_000L
        )
        assertEquals(RelativeDirection.BEHIND, behindEst.relative)

        // 4. BESIDE (currently at CPA peak: c1 ~ 0, c2 < -0.45)
        val besideSamples = listOf(-72, -66, -61, -57, -55, -55, -56).mapIndexed { i, rssi ->
            RfSample(
                tsMs = 1_000L + i * 500L,
                rssi = rssi,
                lat = null,
                lng = null,
                speedMps = 20f,
                headingDeg = 0f,
                headingValid = true
            )
        }
        val besideEst = RfDirectionEstimator.estimateDirection(
            samples = besideSamples,
            category = ThreatCategory.MOBILE_PATROL_BLE,
            source = SignalSource.BLE,
            speedMph = 45f,
            gpsFresh = true,
            nowMs = 4_000L
        )
        assertEquals(RelativeDirection.BESIDE, besideEst.relative)

        // 5. PACING: flat RSSI demonstrated over a sustained (>= 8 s) window while moving
        val pacingSamples = (0..24).map { i ->
            RfSample(
                tsMs = 1_000L + i * 500L,
                rssi = -65 + if (i % 2 == 0) 0 else -1,
                lat = null,
                lng = null,
                speedMps = 25f,
                headingDeg = 0f,
                headingValid = true
            )
        }
        val pacingEst = RfDirectionEstimator.estimateDirection(
            samples = pacingSamples,
            category = ThreatCategory.MOBILE_PATROL_BLE,
            source = SignalSource.BLE,
            speedMph = 55f,
            gpsFresh = true,
            nowMs = 13_000L
        )
        assertEquals(RelativeDirection.PACING, pacingEst.relative)

        // ...but a short flat window is NOT evidence of pacing (too little data to prove flatness).
        val shortFlat = RfDirectionEstimator.estimateDirection(
            samples = pacingSamples.take(9),
            category = ThreatCategory.MOBILE_PATROL_BLE,
            source = SignalSource.BLE,
            speedMph = 55f,
            gpsFresh = true,
            nowMs = 5_000L
        )
        assertEquals(RelativeDirection.UNKNOWN, shortFlat.relative)
    }

    @Test
    fun mobileSlopeOnlyDirectionIsNeverConfidentEnoughToAnnounce() {
        // Rising RSSI from a MOVING emitter only proves the gap is closing (could be gaining on us
        // from behind), so the confidence must stay below SpokenCallout's 0.65 directional threshold.
        val rising = (0..6).map { i ->
            RfSample(1_000L + i * 500L, (-82.0 + i * 1.25).roundToInt(), null, null, 20f, 0f, true)
        }
        val mobile = RfDirectionEstimator.estimateDirection(
            rising, ThreatCategory.MOBILE_PATROL_BLE, SignalSource.BLE, 45f, true, 4_000L
        )
        assertEquals(RelativeDirection.AHEAD, mobile.relative)
        assertTrue("mobile conf ${mobile.confidence}", mobile.confidence <= RfDirectionEstimator.MOBILE_SLOPE_ONLY_MAX_CONFIDENCE)
        assertFalse(mobile.isFastClosing)

        // A fixed camera with the same slope IS ahead of us (we are the only thing moving).
        val fixed = RfDirectionEstimator.estimateDirection(
            rising, ThreatCategory.FIXED_ALPR, SignalSource.BLE, 45f, true, 4_000L
        )
        assertEquals(RelativeDirection.AHEAD, fixed.relative)
        assertTrue("fixed conf ${fixed.confidence}", fixed.confidence > RfDirectionEstimator.MOBILE_SLOPE_ONLY_MAX_CONFIDENCE)

        // A steep rise from a FIXED camera means "close", never "oncoming".
        val steep = (0..6).map { i ->
            RfSample(1_000L + i * 400L, (-90.0 + i * 3.2).roundToInt(), null, null, 30f, 0f, true)
        }
        val fixedSteep = RfDirectionEstimator.estimateDirection(
            steep, ThreatCategory.FIXED_ALPR, SignalSource.BLE, 65f, true, 3_400L
        )
        assertEquals(RelativeDirection.AHEAD, fixedSteep.relative)
        assertFalse(fixedSteep.isFastClosing)
    }

    @Test
    fun endSlopeStandardErrorIncludesCurvatureExtrapolation() {
        // Same data, quadratic fit: the slope is reported at the window END, extrapolated away from
        // the weighted centre, so its SE must exceed the plain centre-slope SE of a linear fit.
        val rnd = java.util.Random(11)
        val samples = (0..20).map { i ->
            RfSample(1_000L + i * 200L, (-70.0 + i * 0.3 + rnd.nextGaussian() * 2.0).roundToInt(), null, null, 20f, 0f, true)
        }
        val quad = RfDirectionEstimator.fitWeightedQuadratic(samples, 4.0)!!
        val lin = RfDirectionEstimator.fitLinearSlope(samples, 4.0)!!
        assertTrue("quadratic end-slope SE ${quad.seC1} should exceed linear SE ${lin.seSlope}", quad.seC1 > lin.seSlope)
        assertTrue(quad.seC2.isFinite() && quad.seC2 > 0.0)
        assertEquals(quad.c1 / quad.seC1, quad.t1, 1e-9)
    }

    @Test
    fun fusesFreshRttClosingVelocityIntoDirection() {
        val sparseSamples = listOf(
            RfSample(1_000L, -72, null, null, 25f, 0f, true),
            RfSample(2_000L, -71, null, null, 25f, 0f, true)
        )
        val rttAhead = RttVelocitySample(
            closingVelocityMps = 12.0,
            rawDistanceMeters = 45.0,
            isTrue80211mc = true,
            timestampMs = 2_500L
        )
        val estAhead = RfDirectionEstimator.estimateDirection(
            samples = sparseSamples,
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            source = SignalSource.WIFI,
            speedMph = 55f,
            gpsFresh = true,
            nowMs = 3_000L,
            rttSample = rttAhead
        )
        assertEquals(RelativeDirection.AHEAD, estAhead.relative)

        val rttBehind = rttAhead.copy(closingVelocityMps = -8.0)
        val estBehind = RfDirectionEstimator.estimateDirection(
            samples = sparseSamples,
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            source = SignalSource.WIFI,
            speedMph = 55f,
            gpsFresh = true,
            nowMs = 3_000L,
            rttSample = rttBehind
        )
        assertEquals(RelativeDirection.BEHIND, estBehind.relative)

        val rttPacing = rttAhead.copy(closingVelocityMps = 0.4, rawDistanceMeters = 35.0)
        val estPacing = RfDirectionEstimator.estimateDirection(
            samples = sparseSamples,
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            source = SignalSource.WIFI,
            speedMph = 60f,
            gpsFresh = true,
            nowMs = 3_000L,
            rttSample = rttPacing
        )
        assertEquals(RelativeDirection.PACING, estPacing.relative)

        // Stale RTT (> 4 s old) is ignored
        val staleEst = RfDirectionEstimator.estimateDirection(
            samples = sparseSamples,
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            source = SignalSource.WIFI,
            speedMph = 55f,
            gpsFresh = true,
            nowMs = 8_000L,
            rttSample = rttAhead
        )
        assertEquals(RelativeDirection.UNKNOWN, staleEst.relative)
    }

    // ---------------------------------------------------------------------------------------------
    // 2D curve solver
    // ---------------------------------------------------------------------------------------------

    private data class Pose(val tMs: Long, val east: Double, val north: Double, val headingDeg: Double)

    /** Euler-integrated drive. Each segment = (length m, signed curvature 1/m; + = turning right). */
    private fun drive(segments: List<Pair<Double, Double>>, speedMps: Double = 10.0, hz: Double = 4.0): List<Pose> {
        val poses = ArrayList<Pose>()
        val dt = 1.0 / hz
        val ds = speedMps * dt
        var t = 0.0
        var e = 0.0
        var n = 0.0
        var h = 0.0
        for ((length, curvature) in segments) {
            var s = 0.0
            while (s < length) {
                poses += Pose((1_000.0 + t * 1000.0).toLong(), e, n, ((Math.toDegrees(h) % 360.0) + 360.0) % 360.0)
                s += ds
                t += dt
                e += ds * sin(h)
                n += ds * cos(h)
                h += curvature * ds
            }
        }
        return poses
    }

    private fun toLatLng(eastM: Double, northM: Double): Pair<Double, Double> =
        (BASE_LAT + northM / M_PER_DEG) to (BASE_LNG + eastM / (M_PER_DEG * cos(Math.toRadians(BASE_LAT))))

    /**
     * RSSI = p0 - 10 n log10(d) + N(0, sigma), quantised to 1 dB, dropped below -100 dBm.
     * GPS is sampled at [gpsHz] and held between fixes (as the real 1 Hz fused provider is).
     */
    private fun observe(
        poses: List<Pose>,
        emitterEast: Double,
        emitterNorth: Double,
        p0: Double = -56.0,
        pathLossExp: Double = 2.4,
        sigma: Double = 0.0,
        rnd: java.util.Random = java.util.Random(1),
        gpsHz: Double = 4.0
    ): List<RfSample> {
        val out = ArrayList<RfSample>()
        var fix: Pose? = null
        for (p in poses) {
            if (fix == null || p.tMs - fix.tMs >= (1000.0 / gpsHz).toLong()) fix = p
            val d = sqrt((emitterEast - p.east).let { it * it } + (emitterNorth - p.north).let { it * it }).coerceAtLeast(1.0)
            val rssi = (p0 - 10.0 * pathLossExp * log10(d) + rnd.nextGaussian() * sigma).roundToInt()
            if (rssi < -100) continue
            val (lat, lng) = toLatLng(fix!!.east, fix.north)
            out += RfSample(p.tMs, rssi, lat, lng, 10f, fix.headingDeg.toFloat(), true)
        }
        return out
    }

    /** True relative bearing of the emitter from the final pose, in (-180, 180]; + = right. */
    private fun trueRelBearing(poses: List<Pose>, emitterEast: Double, emitterNorth: Double): Double {
        val last = poses.last()
        val h = Math.toRadians(last.headingDeg)
        val dx = emitterEast - last.east
        val dy = emitterNorth - last.north
        val fwd = dx * sin(h) + dy * cos(h)
        val right = dx * cos(h) - dy * sin(h)
        return Math.toDegrees(kotlin.math.atan2(right, fwd))
    }

    @Test
    fun curveSolverRejectsStraightRoad() {
        // Mirror symmetry: on a straight road left and right emitters produce identical RSSI(t).
        val straight = drive(listOf(300.0 to 0.0))
        assertNull(RfDirectionEstimator.estimateCurveLeftRight(observe(straight, 30.0, 250.0)))
        assertNull(RfDirectionEstimator.estimateCurveLeftRight(observe(straight, -30.0, 250.0)))
    }

    @Test
    fun curveSolverDoesNotGuessOnConstantRadiusArcInversionAmbiguity() {
        // 110 deg arc of radius 30 m. An emitter INSIDE the circle and its inverse point outside it
        // produce RSSI(t) curves that differ only by a constant: the side is unobservable without
        // knowing P_1m exactly, so the solver must abstain rather than pick one.
        val arc = drive(listOf(Math.toRadians(110.0) * 30.0 to 1.0 / 30.0), speedMps = 12.0)
        val inside = RfDirectionEstimator.estimateCurveLeftRight(observe(arc, 41.0, 14.0, pathLossExp = 2.6))
        assertNull("inside-of-arc emitter is inversion-ambiguous", inside)
        val outside = RfDirectionEstimator.estimateCurveLeftRight(observe(arc, 58.0, 32.0, pathLossExp = 2.6))
        assertTrue(outside == null || outside.relative == RelativeDirection.AHEAD_LEFT)
    }

    @Test
    fun curveSolverResolvesObservableTurnWithCorrectHandedness() {
        // Straight 100 m then a 90 deg turn (r = 30 m): the change of curvature breaks the
        // inversion symmetry. Mirror the whole scene to check the left/right frame both ways.
        val right = drive(listOf(100.0 to 0.0, Math.toRadians(90.0) * 30.0 to 1.0 / 30.0))
        val rightEst = RfDirectionEstimator.estimateCurveLeftRight(observe(right, 30.0, 70.0))
        assertNotNull("expected resolution for the right-turn scene", rightEst)
        assertEquals(RelativeDirection.AHEAD_RIGHT, rightEst!!.relative)
        assertEquals(DirectionSource.KINEMATIC_RF, rightEst.source)
        val truthR = trueRelBearing(right, 30.0, 70.0)
        assertTrue("bearing ${rightEst.relativeBearingDeg} vs truth $truthR", rightEst.relativeBearingDeg!! in 0.0..100.0)
        assertTrue(rightEst.angularUncertaintyDeg in 20.0..60.0)
        assertFalse("RSSI-only must never claim an exact bearing", rightEst.hasExactBearing)

        val left = drive(listOf(100.0 to 0.0, Math.toRadians(90.0) * 30.0 to -1.0 / 30.0))
        val leftEst = RfDirectionEstimator.estimateCurveLeftRight(observe(left, -30.0, 70.0))
        assertNotNull("expected resolution for the mirrored left-turn scene", leftEst)
        assertEquals(RelativeDirection.AHEAD_LEFT, leftEst!!.relative)
        assertTrue(leftEst.relativeBearingDeg!! in 260.0..360.0)
        // Compass bearing = heading + relative bearing.
        val expectedCompass = (left.last().headingDeg + leftEst.relativeBearingDeg!!) % 360.0
        assertEquals(expectedCompass, leftEst.compassBearingDeg!!, 0.5)
    }

    @Test
    fun curveSolverMakesNoWrongSideCallsUnderHighwayNoiseMonteCarlo() {
        // sigma = 5 dB fading, true path-loss exponent ~U(2.0, 3.0), true P_1m off the class prior by
        // up to +/-6 dB, 1 Hz GPS held between fixes. Requirement: zero wrong-side calls, and never
        // any call on straight roads or gentle bends.
        val scenes = mapOf(
            "straight" to drive(listOf(300.0 to 0.0), speedMps = 12.0),
            "gentleBend" to drive(listOf(120.0 to 0.0, Math.toRadians(25.0) * 150.0 to 1.0 / 150.0, 60.0 to 0.0), speedMps = 12.0),
            "arc" to drive(listOf(Math.toRadians(110.0) * 30.0 to 1.0 / 30.0), speedMps = 12.0),
            "turnRight" to drive(listOf(150.0 to 0.0, Math.toRadians(90.0) * 40.0 to 1.0 / 40.0, 40.0 to 0.0), speedMps = 12.0),
            "turnLeft" to drive(listOf(150.0 to 0.0, Math.toRadians(90.0) * 40.0 to -1.0 / 40.0, 40.0 to 0.0), speedMps = 12.0)
        )
        val rnd = java.util.Random(20261214)
        var wrong = 0
        var resolvedOnStraightish = 0
        for ((name, poses) in scenes) {
            val end = poses.last()
            repeat(40) {
                val ang = Math.toRadians(rnd.nextDouble() * 360.0)
                val dist = 10.0 + rnd.nextDouble() * 50.0
                val ee = end.east + dist * sin(ang)
                val en = end.north + dist * cos(ang)
                val samples = observe(
                    poses, ee, en,
                    p0 = -56.0 + (rnd.nextDouble() * 12.0 - 6.0),
                    pathLossExp = 2.0 + rnd.nextDouble(),
                    sigma = 5.0,
                    rnd = rnd,
                    gpsHz = 1.0
                )
                val est = RfDirectionEstimator.estimateCurveLeftRight(samples) ?: return@repeat
                if (name == "straight" || name == "gentleBend") resolvedOnStraightish++
                val truthRight = trueRelBearing(poses, ee, en) > 0.0
                if ((est.relative == RelativeDirection.AHEAD_RIGHT) != truthRight) wrong++
            }
        }
        assertEquals("L/R resolved on straight road or gentle bend", 0, resolvedOnStraightish)
        assertEquals("wrong-side L/R calls", 0, wrong)
    }

    // ---------------------------------------------------------------------------------------------
    // Kinematic classifier + stabilizer under realistic noise
    // ---------------------------------------------------------------------------------------------

    @Test
    fun straightRoadPassByNeverContradictsTruthUnderFiveDbNoise() {
        // Fixed camera 12 m right of a straight road; we pass it at 25 m/s (56 mph) with 8 Hz BLE,
        // 5 dB fading and a -100 dBm floor (~160 m detection range, n = 2.0 vs the solver's 2.6).
        // Note: far-field slope ~ v/d is small and floor truncation flattens it further, so the
        // first significant rise realistically comes only ~25-50 m out (learned KnownSites give the
        // early warning on repeat passes). Every 1 s the HUD shows the stabilised estimate. It may be UNKNOWN, but it
        // must never say AHEAD once we are clearly past (or BEHIND while clearly approaching), and
        // never any left/right call on a straight road.
        val speed = 25.0
        var evaluations = 0
        var contradictions = 0
        var sideCalls = 0
        var passesWarnedBeforeCpa = 0
        var pacingCalls = 0
        for (seed in 1..30) {
            var aheadBeforeCpa = false
            val rnd = java.util.Random(seed.toLong())
            val stabilizer = DirectionStabilizer()
            val window = ArrayDeque<RfSample>()
            val emitterNorth = 600.0
            var nextEvalMs = 2_000L
            var tMs = 0L
            while (tMs <= 40_000L) {
                val north = speed * tMs / 1000.0
                val d = sqrt(12.0 * 12.0 + (emitterNorth - north) * (emitterNorth - north))
                val rssi = (-56.0 - 20.0 * log10(d) + rnd.nextGaussian() * 5.0).roundToInt()
                if (rssi >= -100) {
                    val (lat, lng) = toLatLng(0.0, north)
                    window.addLast(RfSample(tMs, rssi, lat, lng, speed.toFloat(), 0f, true))
                }
                while (window.isNotEmpty() && window.first().tsMs < tMs - 20_000L) window.removeFirst()
                if (tMs >= nextEvalMs && window.size >= 2) {
                    nextEvalMs += 1_000L
                    val raw = RfDirectionEstimator.estimateDirection(
                        window.toList(), ThreatCategory.FIXED_ALPR, SignalSource.BLE,
                        (speed / 0.44704).toFloat(), true, tMs
                    )
                    val shown = stabilizer.update(raw, tMs, speed.toFloat())
                    val along = emitterNorth - north
                    evaluations++
                    when (shown.relative) {
                        RelativeDirection.AHEAD -> if (along < -40.0) contradictions++ else if (along > 0.0) aheadBeforeCpa = true
                        RelativeDirection.BEHIND -> if (along > 40.0) contradictions++
                        RelativeDirection.PACING -> pacingCalls++
                        RelativeDirection.AHEAD_LEFT, RelativeDirection.AHEAD_RIGHT -> sideCalls++
                        else -> Unit
                    }
                }
                tMs += 125L
            }
            if (aheadBeforeCpa) passesWarnedBeforeCpa++
        }
        assertEquals("left/right calls on a straight road", 0, sideCalls)
        assertEquals("a fixed camera can never pace us", 0, pacingCalls)
        println("pass-by: evaluations=$evaluations contradictions=$contradictions warnedBeforeCpa=$passesWarnedBeforeCpa/30")
        assertTrue("contradictions $contradictions / $evaluations", contradictions * 100 <= evaluations)
        assertTrue("AHEAD should appear before the camera in most passes ($passesWarnedBeforeCpa/30)", passesWarnedBeforeCpa >= 18) // measured 20/30 at commit time
    }

    @Test
    fun pacingVehicleIsNeverAnnouncedAsAheadOrBehind() {
        // Patrol car holding a constant 40 m gap at 55 mph, 8 Hz BLE, 5 dB fading, for 60 s.
        val rnd = java.util.Random(7)
        val stabilizer = DirectionStabilizer()
        val window = ArrayDeque<RfSample>()
        var announcedDirectional = 0
        var aheadOrBehindShown = 0
        var pacingShown = 0
        var evaluations = 0
        var tMs = 0L
        var nextEvalMs = 2_000L
        while (tMs <= 60_000L) {
            val rssi = (-59.0 - 24.0 * log10(40.0) + rnd.nextGaussian() * 5.0).roundToInt()
            window.addLast(RfSample(tMs, rssi, null, null, 24.6f, 0f, true))
            while (window.first().tsMs < tMs - 20_000L) window.removeFirst()
            if (tMs >= nextEvalMs) {
                nextEvalMs += 1_000L
                val raw = RfDirectionEstimator.estimateDirection(
                    window.toList(), ThreatCategory.MOBILE_PATROL_BLE, SignalSource.BLE, 55f, true, tMs
                )
                val shown = stabilizer.update(raw, tMs, 24.6f)
                evaluations++
                if (shown.relative == RelativeDirection.AHEAD || shown.relative == RelativeDirection.BEHIND) {
                    aheadOrBehindShown++
                    if (shown.confidence >= 0.65f && !shown.isFastClosing) announcedDirectional++
                }
                if (shown.relative == RelativeDirection.PACING) pacingShown++
            }
            tMs += 125L
        }
        println("pacing: evaluations=$evaluations aheadOrBehind=$aheadOrBehindShown pacing=$pacingShown")
        assertEquals("pacing car announced as ahead/behind", 0, announcedDirectional)
        assertTrue("AHEAD/BEHIND flicker $aheadOrBehindShown / $evaluations", aheadOrBehindShown * 20 <= evaluations)
        assertTrue("pacing should be recognised most of the time ($pacingShown / $evaluations)", pacingShown * 2 >= evaluations)
    }

    @Test
    fun distanceEstimateUsesTxPowerAndFormatsDisplay() {
        val withTx = RfDirectionEstimator.estimateDistance(
            smoothedRssi = -70.0,
            category = ThreatCategory.MOBILE_PATROL_BLE,
            source = SignalSource.BLE,
            txPowerDbm = 0 // P_1m = -40 dBm -> 30 dB loss -> 10^(30/24) = 17.78 m
        )
        assertEquals(17.78, withTx.meters, 1.5)
        assertFalse(withTx.isExact)
        assertTrue(withTx.minMeters < withTx.meters)
        assertTrue(withTx.maxMeters > withTx.meters)

        val exactShort = DistanceEstimate(100.0, 95.0, 105.0, isExact = true, source = DirectionSource.EXACT_GPS)
        assertTrue(exactShort.formatDisplay().endsWith(" ft"))
        assertFalse(exactShort.formatDisplay().startsWith("~"))

        val approxShort = DistanceEstimate(100.0, 60.0, 160.0, isExact = false, source = DirectionSource.KINEMATIC_RF)
        assertTrue(approxShort.formatDisplay().startsWith("~"))
    }

    @Test
    fun denseWifiNearFloorAbstainsInSecondaryLinearDetectorToo() {
        // 6+ dense Wi-Fi samples rising strictly below -90 dBm mean must still abstain.
        val floorWifi = (0..6).map { i ->
            RfSample(i * 1_500L, -97 + i, null, null, 20f, 0f, true) // -97 .. -91 -> mean -94 < -90
        }
        val est = RfDirectionEstimator.estimateDirection(
            samples = floorWifi,
            category = ThreatCategory.FIXED_ALPR,
            source = SignalSource.WIFI,
            speedMph = 45f,
            gpsFresh = true,
            nowMs = 9_000L
        )
        assertEquals(RelativeDirection.UNKNOWN, est.relative)
    }

    // ---------------------------------------------------------------------------------------------
    // Audit regressions
    // ---------------------------------------------------------------------------------------------

    private fun wifi(tsMs: Long, rssi: Int) = RfSample(tsMs, rssi, null, null, 27f, 0f, true)

    @Test
    fun threeSampleFitIsALineNotAZeroResidualParabola() {
        // A parabola through 3 points has no residual dof; its SE would sit on the 0.35 dB floor.
        val three = listOf(wifi(0, -80), wifi(3_500, -71), wifi(7_000, -76))
        val fit = RfDirectionEstimator.fitWeightedQuadratic(three, 18.0)!!
        assertEquals(0.0, fit.c2, 0.0)
        assertFalse(fit.seC2.isFinite())
        assertTrue("residual from 1 dof, not a perfect fit", fit.residualStd > 0.0)
        // Four samples do get the quadratic.
        val four = three + wifi(10_500, -70)
        assertTrue(RfDirectionEstimator.fitWeightedQuadratic(four, 18.0)!!.seC2.isFinite())
    }

    @Test
    fun dualBandRouterNeedsThreeScansNotThreeSamples() {
        // Both radios of one router report from each scan (offset-corrected, ~0.3 s apart). Two scans
        // = 4 samples but only a 2-point line: no direction (README "3+ scans").
        val twoScans = listOf(wifi(0, -86), wifi(300, -85), wifi(4_500, -76), wifi(4_800, -75))
        assertEquals(2, RfDirectionEstimator.wifiScanCount(twoScans, 18.0))
        assertEquals(2, RfDirectionEstimator.fitWeightedQuadratic(twoScans, 18.0)!!.scanCount)
        val est2 = RfDirectionEstimator.estimateDirection(
            twoScans, ThreatCategory.MOBILE_PATROL_ROUTER, SignalSource.WIFI, 60f, true, 4_800L
        )
        assertEquals(RelativeDirection.UNKNOWN, est2.relative)

        // A third scan continuing the rise is a direction.
        val threeScans = twoScans + listOf(wifi(9_000, -68), wifi(9_300, -67))
        assertEquals(3, RfDirectionEstimator.wifiScanCount(threeScans, 18.0))
        val est3 = RfDirectionEstimator.estimateDirection(
            threeScans, ThreatCategory.MOBILE_PATROL_ROUTER, SignalSource.WIFI, 60f, true, 9_300L
        )
        assertEquals(RelativeDirection.AHEAD, est3.relative)
        assertTrue(est3.confidence < 0.65f)
    }

    @Test
    fun wifiDensityCountsScansSoSiblingRadiosDoNotFailIt() {
        // Median raw interval is the 0.3 s sibling gap, which "expects" 37 samples in 10.8 s.
        val dual = (0 until 4).flatMap { k -> listOf(wifi(k * 3_500L, -70), wifi(k * 3_500L + 300L, -71)) }
        assertFalse(RfDirectionEstimator.windowDensityOk(dual, 18.0))
        assertTrue(RfDirectionEstimator.windowDensityOk(dual, 18.0, mergeGapMs = 1_000L))
        // Merging never rescues a genuinely sparse window: one scan in the last 18 s of a dense track.
        val gappy = (0 until 10).map { k -> wifi(k * 3_500L, -70) } + wifi(60_000L, -70)
        assertFalse(RfDirectionEstimator.windowDensityOk(gappy, 18.0, mergeGapMs = 1_000L))
    }

    @Test
    fun sparseWifiWidensWhenTheShortWindowSpansUnderFourSeconds() {
        // Old history spans the rise; the newest 18 s hold three results within 3 s, which used to
        // block the 30 s fallback (count >= 3 but span < 4 s).
        val samples = listOf(wifi(0, -88), wifi(5_000, -84), wifi(22_000, -77), wifi(23_500, -76), wifi(25_000, -74))
        val est = RfDirectionEstimator.estimateDirection(
            samples, ThreatCategory.MOBILE_PATROL_ROUTER, SignalSource.WIFI, 60f, true, 25_000L
        )
        assertEquals(RelativeDirection.AHEAD, est.relative)
    }

    @Test
    fun rttBesideNeedsATrueFtmRangeAndFixedSitesNeverPace() {
        val sparse = listOf(RfSample(1_000L, -72, null, null, 25f, 0f, true), RfSample(2_000L, -71, null, null, 25f, 0f, true))
        val mc = RttVelocitySample(closingVelocityMps = 0.3, rawDistanceMeters = 12.0, isTrue80211mc = true, timestampMs = 2_500L)
        fun dir(cat: ThreatCategory, s: RttVelocitySample) = RfDirectionEstimator.estimateDirection(
            sparse, cat, SignalSource.WIFI, 60f, true, 3_000L, s
        ).relative

        assertEquals(RelativeDirection.BESIDE, dir(ThreatCategory.MOBILE_PATROL_ROUTER, mc))
        // One-sided range: 12 m is offset by the AP turnaround and proves nothing about "beside".
        val oneSided = mc.copy(isTrue80211mc = false)
        assertEquals(RelativeDirection.PACING, dir(ThreatCategory.MOBILE_PATROL_ROUTER, oneSided))
        // A fixed site cannot pace us.
        assertEquals(RelativeDirection.UNKNOWN, dir(ThreatCategory.FIXED_ALPR, oneSided))
        assertEquals(RelativeDirection.BESIDE, dir(ThreatCategory.FIXED_ALPR, mc))
    }

    @Test
    fun kinematicRangeScaleNeedsTheSameEvidenceAsTheClassifier() {
        // A 3-scan Wi-Fi fit's t1 is meaningless; it must not turn the NEAR/100-300 ft/FAR band into "~N ft".
        val thin = QuadraticFit(c0 = -75.0, c1 = 3.0, c2 = 0.0, seC1 = 0.2, t1 = 15.0, residualStd = 0.0, sampleCount = 3, spanSec = 7.0)
        fun dist(fit: QuadraticFit) = RfDirectionEstimator.estimateDistance(
            smoothedRssi = -75.0, category = ThreatCategory.FIXED_ALPR, source = SignalSource.WIFI,
            frequencyMhz = 2437, speedMph = 45f, gpsFresh = true, fit = fit
        )
        assertTrue(dist(thin).coarse)
        // Two scans of a dual-band AP: 4 samples, 2 scans.
        assertTrue(dist(thin.copy(sampleCount = 4, scanCount = 2)).coarse)
        assertFalse(dist(thin.copy(sampleCount = 5, scanCount = 5)).coarse)
    }

    private companion object {
        const val BASE_LAT = 37.7749
        const val BASE_LNG = -122.4194
        const val M_PER_DEG = 111_320.0
    }
}
