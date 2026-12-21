package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.DirectionEstimate
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.DistanceEstimate
import com.sentinelr8.domain.model.RelativeDirection
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class RfSample(
    val tsMs: Long,
    val rssi: Int,
    val lat: Double?,
    val lng: Double?,
    val speedMps: Float,
    val headingDeg: Float,
    val headingValid: Boolean,
    val frequencyMhz: Int? = null,
    val txPowerDbm: Int? = null
)

data class RttVelocitySample(
    val closingVelocityMps: Double,
    val rawDistanceMeters: Double,
    val isTrue80211mc: Boolean,
    val timestampMs: Long
)

/**
 * Result of [RfDirectionEstimator.fitWeightedQuadratic]. All terms are evaluated at the END of the
 * window (the newest sample), which is the instant the HUD and TTS describe:
 *  - [c0]: fitted RSSI now (dBm)
 *  - [c1]: fitted RSSI slope now (dB/s); [seC1] its standard error, [t1] = c1 / seC1
 *  - [c2]: quadratic coefficient (RSSI'' = 2 * c2, dB/s^2); [seC2] its standard error
 */
data class QuadraticFit(
    val c0: Double,
    val c1: Double,
    val c2: Double,
    val seC1: Double,
    val t1: Double,
    val residualStd: Double,
    val sampleCount: Int,
    val spanSec: Double,
    val seC2: Double = Double.POSITIVE_INFINITY,
    /**
     * Distinct receive bursts in the window (samples >= 1 s apart). For Wi-Fi this is the number
     * of scans: sibling radios of one AP report within a scan, so 4 samples can be only 2 scans.
     */
    val scanCount: Int = sampleCount
)

/**
 * Pure Kotlin kinematic RF direction & distance estimator.
 *
 * Combines:
 *  1. Speed-adaptive weighted quadratic RSSI regression (slope c1, curvature c2, t-statistic t1)
 *     to classify ONCOMING_FAST, BESIDE, AHEAD, BEHIND, PACING, or UNKNOWN.
 *  2. Optional Wi-Fi RTT closing-velocity fusion (within 4 s).
 *  3. 2D curve-resolved Left/Right profile-likelihood grid search for stationary emitters when
 *     the vehicle turns >= 15 deg with >= 4 m lateral trajectory spread.
 *  4. Class-calibrated (or advertised TX-power) path-loss distance with optional stationary
 *     kinematic range scaling.
 */
object RfDirectionEstimator {

    private const val MIN_SPEED_MPH = 8f
    private const val HIGHWAY_SPEED_MPH = 40f
    private const val MPH_TO_MPS = 0.44704f
    private const val RTT_FRESH_MS = 4_000L
    private const val LN_10 = 2.302585092994046
    private const val METERS_PER_DEG_LAT = 111_320.0

    // Kinematic classifier significance thresholds (t-statistics). Evaluated ~1-5x per second per
    // track, so per-call false-positive rates must be small; the fusion-layer DirectionStabilizer
    // adds persistence on top.
    private const val SLOPE_T = 2.5
    private const val ONCOMING_T = 3.0
    private const val LINEAR_SLOPE_T = 3.0
    /** 5 s at 8 Hz and 5 dB fading gives ~0.55 dB/s slope SE: approach slopes of ~2 dB/s become visible. */
    private const val LINEAR_WINDOW_SEC = 5.0
    private const val MIN_BLE_WINDOW_SAMPLES = 6
    private const val MIN_QUADRATIC_SAMPLES = 4
    private const val CURVATURE_T = 2.0
    private const val PACING_WINDOW_SEC = 12.0
    private const val PACING_MIN_SPAN_SEC = 8.0
    private const val PACING_MAX_ABS_SLOPE = 0.4
    private const val PACING_MAX_SE_SLOPE = 0.25
    /** Below SpokenCallout's 0.65 directional threshold: HUD sector only, no "ahead"/"behind" TTS. */
    const val MOBILE_SLOPE_ONLY_MAX_CONFIDENCE = 0.60f

    // 2D curve solver.
    /** Wi-Fi direction window: ~5 scans at the measured 3.5 s median cadence. */
    const val WIFI_WINDOW_SEC = 18.0
    private const val WIFI_FALLBACK_WINDOW_SEC = 30.0
    private const val WIFI_MIN_LINEAR_SAMPLES = 3
    private const val WIFI_MIN_LINEAR_SPAN_SEC = 4.0
    private const val WIFI_MIN_CHANGE_DB = 6.0
    private const val WIFI_LINEAR_T = 2.5
    private const val WIFI_MIN_MEAN_RSSI_DBM = -90.0
    /**
     * Wi-Fi results closer together than this belong to one scan: the 2.4 / 5 / 6 GHz radios of a
     * multi-band router all report from the same scan, while scans themselves are >= ~2 s apart.
     */
    private const val WIFI_SCAN_GAP_MS = 1_000L
    /** "3+ scans" (README): a slope through two scans' worth of sibling-radio samples is a 2-point line. */
    private const val WIFI_MIN_SCANS = 3
    const val WIFI_SPARSE_CONFIDENCE = 0.55f
    private const val CURVE_WINDOW_MS = 25_000L
    private const val CURVE_BIN_MS = 500L
    private const val CURVE_MIN_RAW_SAMPLES = 8
    private const val CURVE_MIN_BINS = 6
    private const val CURVE_MIN_HEADING_CHANGE_DEG = 15.0
    private const val CURVE_MIN_LATERAL_SPREAD_M = 4.0
    /** Per-bin RSSI noise floor (dB). Multipath fading is correlated over ~0.5 s, so binning does not average it away. */
    private const val CURVE_SIGMA_FLOOR_DB = 2.5
    /** Prior std-dev of P_1m around the class default (device/antenna/body-loss spread). */
    private const val CURVE_P0_TAU_DEFAULT_DB = 8.0
    /** Prior std-dev of P_1m when the emitter advertises its TX power. */
    private const val CURVE_P0_TAU_TX_DB = 4.0
    private const val CURVE_SIDE_POSTERIOR_MIN = 0.90
    private const val CURVE_MAX_AHEAD_BEARING_DEG = 100.0
    private const val CURVE_SIDE_DEADBAND_DEG = 10.0
    /** Never claim better than this from single-antenna RSSI (HUD treats <= 15 deg as an exact bearing). */
    private const val CURVE_MIN_UNCERTAINTY_DEG = 20.0
    private const val CURVE_BEARING_STEP_DEG = 5
    private const val CURVE_RANGE_MIN_M = 5.0
    private const val CURVE_RANGE_RATIO = 1.18
    private const val CURVE_RANGE_STEPS = 26
    /** Path-loss exponents marginalised over: a fixed n biases the solver toward the inside of the turn. */
    private val CURVE_PATH_LOSS_EXPONENTS = doubleArrayOf(2.0, 2.4, 2.8, 3.2)

    /**
     * Speed-adaptive regression window in seconds: clamp(80 / v_mps, 2.0..6.0).
     */
    fun adaptiveWindowSec(speedMps: Float): Double {
        val v = speedMps.toDouble().coerceAtLeast(1.0)
        return (80.0 / v).coerceIn(2.0, 6.0)
    }

    /**
     * Direction-fit window per source. BLE uses [adaptiveWindowSec]. Wi-Fi scans land every ~3.5 s
     * (p90 6.5 s measured on a Pixel 10a with throttling off), so a 2-6 s window held 1-2 samples
     * and every Wi-Fi track abstained (zero direction indicators on a whole drive): Wi-Fi uses
     * [WIFI_WINDOW_SEC] instead.
     */
    fun directionWindowSec(source: SignalSource, speedMps: Float): Double =
        if (source == SignalSource.WIFI) WIFI_WINDOW_SEC else adaptiveWindowSec(speedMps)

    /**
     * Weighted 3x3 quadratic regression of RSSI vs centered time `u = (t - tMean) / 1000.0`:
     *   rssi(u) = c0 + c1 * u + c2 * u^2
     * where `c1` is the slope (dB/s) and `c2` is the quadratic curvature term (dB/s^2).
     * Falls back to weighted linear regression if N < 4 or the 3x3 normal matrix is ill-conditioned.
     */
    fun fitWeightedQuadratic(samples: List<RfSample>, windowSec: Double): QuadraticFit? {
        if (samples.size < 2) return null
        val tEnd = samples.last().tsMs
        val cutoff = tEnd - (windowSec * 1000.0).toLong()
        val window = samples.filter { it.tsMs >= cutoff }
        if (window.size < 2) return null

        val spanSec = (window.last().tsMs - window.first().tsMs) / 1000.0
        if (spanSec < 0.25) return null

        val tauMs = (windowSec * 1000.0 * 0.75).coerceAtLeast(500.0)
        val n = window.size
        val weights = DoubleArray(n)
        var wSum = 0.0
        var tWeighted = 0.0
        for (i in 0 until n) {
            val ageMs = (tEnd - window[i].tsMs).coerceAtLeast(0L).toDouble()
            val w = exp(-ageMs / tauMs)
            weights[i] = w
            wSum += w
            tWeighted += w * (window[i].tsMs - tEnd).toDouble()
        }
        if (wSum <= 0.0) return null
        val tMeanOffsetMs = tWeighted / wSum

        val u = DoubleArray(n)
        val y = DoubleArray(n)
        for (i in 0 until n) {
            u[i] = ((window[i].tsMs - tEnd).toDouble() - tMeanOffsetMs) / 1000.0
            y[i] = window[i].rssi.toDouble()
        }

        // Accumulate normal equations for [1, u, u^2]
        var s0 = 0.0
        var s1 = 0.0
        var s2 = 0.0
        var s3 = 0.0
        var s4 = 0.0
        var b0 = 0.0
        var b1 = 0.0
        var b2 = 0.0
        for (i in 0 until n) {
            val w = weights[i]
            val ui = u[i]
            val ui2 = ui * ui
            val yi = y[i]
            s0 += w
            s1 += w * ui
            s2 += w * ui2
            s3 += w * ui2 * ui
            s4 += w * ui2 * ui2
            b0 += w * yi
            b1 += w * ui * yi
            b2 += w * ui2 * yi
        }

        val c0: Double
        val c1: Double
        val c2: Double
        // Elements of (X^T W X)^-1 needed for Var(c1 + 2 c2 u_end) and Var(c2).
        val inv11: Double
        val inv12: Double
        val inv22: Double
        val paramCount: Int

        // Three samples fit a parabola exactly: zero residual degrees of freedom, so the residual std
        // (and every SE / t-statistic) would collapse to the 0.35 dB floor and claim significance
        // from nothing. The quadratic needs at least one spare sample; otherwise fit a line.
        val det3 = if (n >= MIN_QUADRATIC_SAMPLES) {
            s0 * (s2 * s4 - s3 * s3) - s1 * (s1 * s4 - s3 * s2) + s2 * (s1 * s3 - s2 * s2)
        } else {
            0.0
        }

        // Relative conditioning test: a tiny absolute det is fine when the time spread is tiny too.
        val det3Scale = s0 * s2 * s4
        if (n >= MIN_QUADRATIC_SAMPLES && det3Scale > 0.0 && det3 > 1e-7 * det3Scale) {
            // Symmetric 3x3 cofactor inverse
            val m00 = s2 * s4 - s3 * s3
            val m01 = -(s1 * s4 - s2 * s3)
            val m02 = s1 * s3 - s2 * s2
            val m11 = s0 * s4 - s2 * s2
            val m12 = -(s0 * s3 - s1 * s2)
            val m22 = s0 * s2 - s1 * s1

            c0 = (m00 * b0 + m01 * b1 + m02 * b2) / det3
            c1 = (m01 * b0 + m11 * b1 + m12 * b2) / det3
            c2 = (m02 * b0 + m12 * b1 + m22 * b2) / det3
            inv11 = (m11 / det3).coerceAtLeast(1e-12)
            inv12 = m12 / det3
            inv22 = (m22 / det3).coerceAtLeast(1e-12)
            paramCount = 3
        } else {
            // Fallback to weighted linear regression
            val det2 = s0 * s2 - s1 * s1
            if (det2 <= 1e-9 * (s0 * s2).coerceAtLeast(1e-12)) return null
            c0 = (s2 * b0 - s1 * b1) / det2
            c1 = (-s1 * b0 + s0 * b1) / det2
            c2 = 0.0
            inv11 = (s0 / det2).coerceAtLeast(1e-12)
            inv12 = 0.0
            inv22 = Double.POSITIVE_INFINITY
            paramCount = 2
        }

        var rssWeighted = 0.0
        for (i in 0 until n) {
            val pred = c0 + c1 * u[i] + c2 * u[i] * u[i]
            val err = y[i] - pred
            rssWeighted += weights[i] * err * err
        }
        val dof = (n - paramCount).coerceAtLeast(1)
        val rawStd = sqrt((rssWeighted / dof).coerceAtLeast(0.0))
        val effectiveStd = rawStd.coerceAtLeast(0.35)
        val uEnd = -tMeanOffsetMs / 1000.0
        val slopeAtEnd = c1 + 2.0 * c2 * uEnd
        // Var(c1 + 2 c2 u) = s^2 * (inv11 + 4 u inv12 + 4 u^2 inv22). The slope is reported at the
        // window END, which is extrapolated away from the weighted centre, so its error is larger
        // than Var(c1) alone (the previous code under-stated it and over-stated t1).
        val slopeVarFactor = if (paramCount == 3) {
            (inv11 + 4.0 * uEnd * inv12 + 4.0 * uEnd * uEnd * inv22).coerceAtLeast(1e-12)
        } else {
            inv11
        }
        val seC1 = effectiveStd * sqrt(slopeVarFactor)
        val t1 = if (seC1 > 1e-9) slopeAtEnd / seC1 else 0.0
        val seC2 = if (paramCount == 3) effectiveStd * sqrt(inv22) else Double.POSITIVE_INFINITY

        return QuadraticFit(
            c0 = c0 + c1 * uEnd + c2 * uEnd * uEnd,
            c1 = slopeAtEnd,
            c2 = c2,
            seC1 = seC1,
            t1 = t1,
            residualStd = rawStd,
            sampleCount = n,
            spanSec = spanSec,
            seC2 = seC2,
            scanCount = burstCount(window, Long.MIN_VALUE, WIFI_SCAN_GAP_MS)
        )
    }

    /**
     * Number of receive bursts among [samples] (time-ordered) at or after [fromMs]: a sample less
     * than [gapMs] after the previous one belongs to the same burst. With [gapMs] = 0 every sample
     * is its own burst.
     */
    private fun burstCount(samples: List<RfSample>, fromMs: Long, gapMs: Long): Int {
        var count = 0
        var prev = 0L
        for (s in samples) {
            if (s.tsMs < fromMs) continue
            if (count == 0 || s.tsMs - prev >= gapMs) count++
            prev = s.tsMs
        }
        return count
    }

    /** Distinct Wi-Fi scans in the newest [windowSec] (sibling-radio results of one scan count once). */
    fun wifiScanCount(samples: List<RfSample>, windowSec: Double): Int {
        if (samples.isEmpty()) return 0
        return burstCount(samples, samples.last().tsMs - (windowSec * 1000.0).toLong(), WIFI_SCAN_GAP_MS)
    }

    /**
     * True when the newest [windowSec] holds at least half the samples this track's own median
     * inter-sample interval predicts (i.e. the signal is not fading in and out of the floor).
     *
     * With [mergeGapMs] > 0, samples closer than that are counted as one burst first. Wi-Fi needs
     * this: a dual-band router reports both radios from one scan (~0.1-1 s apart, then ~3.5 s to
     * the next scan), so the raw median interval flips between the two and the check fails at random.
     */
    fun windowDensityOk(samples: List<RfSample>, windowSec: Double, mergeGapMs: Long = 0L): Boolean {
        if (samples.size < 3) return false
        val times = if (mergeGapMs > 0L) {
            val out = ArrayList<Long>(samples.size)
            var prev = 0L
            for (s in samples) {
                if (out.isEmpty() || s.tsMs - prev >= mergeGapMs) out += s.tsMs
                prev = s.tsMs
            }
            out
        } else {
            samples.map { it.tsMs }
        }
        if (times.size < 3) return false
        val intervals = LongArray(times.size - 1) { i -> times[i + 1] - times[i] }
        intervals.sort()
        val medianDt = intervals[intervals.size / 2].coerceAtLeast(1L).toDouble()
        val tEnd = samples.last().tsMs
        val windowMs = windowSec * 1000.0
        val effectiveMs = min(windowMs, (tEnd - samples.first().tsMs).toDouble())
        val inWindow = times.count { it >= tEnd - windowMs.toLong() }
        val expected = effectiveMs / medianDt + 1.0
        return inWindow >= 0.5 * expected
    }

    /** Mean RSSI of the samples in the last [windowSec] (or of all samples if the window is empty). */
    fun windowMeanRssi(samples: List<RfSample>, windowSec: Double): Double {
        if (samples.isEmpty()) return Double.NEGATIVE_INFINITY
        val from = samples.last().tsMs - (windowSec * 1000.0).toLong()
        val inWindow = samples.filter { it.tsMs >= from }
        return (inWindow.ifEmpty { samples }).map { it.rssi }.average()
    }

    data class LinearSlope(val slope: Double, val seSlope: Double, val sampleCount: Int, val spanSec: Double)

    /** Unweighted OLS slope (dB/s) of RSSI vs time over the last [windowSec], with its standard error. */
    fun fitLinearSlope(samples: List<RfSample>, windowSec: Double): LinearSlope? {
        if (samples.size < 3) return null
        val tEnd = samples.last().tsMs
        val window = samples.filter { it.tsMs >= tEnd - (windowSec * 1000.0).toLong() }
        val n = window.size
        if (n < 3) return null
        val spanSec = (window.last().tsMs - window.first().tsMs) / 1000.0
        if (spanSec <= 0.0) return null
        var st = 0.0
        var sy = 0.0
        for (s in window) {
            st += (s.tsMs - tEnd) / 1000.0
            sy += s.rssi
        }
        val tMean = st / n
        val yMean = sy / n
        var stt = 0.0
        var sty = 0.0
        for (s in window) {
            val dt = (s.tsMs - tEnd) / 1000.0 - tMean
            stt += dt * dt
            sty += dt * (s.rssi - yMean)
        }
        if (stt <= 1e-9) return null
        val slope = sty / stt
        var rss = 0.0
        for (s in window) {
            val err = s.rssi - (yMean + slope * ((s.tsMs - tEnd) / 1000.0 - tMean))
            rss += err * err
        }
        val sigma = sqrt(rss / (n - 2)).coerceAtLeast(0.35)
        return LinearSlope(slope, sigma / sqrt(stt), n, spanSec)
    }

    /**
     * Estimates relative direction for a live RF track.
     */
    fun estimateDirection(
        samples: List<RfSample>,
        category: ThreatCategory,
        source: SignalSource,
        speedMph: Float,
        gpsFresh: Boolean,
        nowMs: Long,
        rttSample: RttVelocitySample? = null
    ): DirectionEstimate {
        if (!gpsFresh || speedMph < MIN_SPEED_MPH) {
            return DirectionEstimate.NONE
        }

        val speedMps = speedMph * MPH_TO_MPS
        val windowSec = directionWindowSec(source, speedMps)
        val isStationary = category == ThreatCategory.FIXED_ALPR || category == ThreatCategory.CUSTOM

        // 1. Try 2D curve-resolved Left/Right for stationary emitters first.
        if (isStationary) {
            val curveEst = estimateCurveLeftRight(samples, category, source)
            if (curveEst != null) return curveEst
        }

        // 2. Fit weighted quadratic over the speed-adaptive window (with wider fallback for slow Wi-Fi).
        var fit = fitWeightedQuadratic(samples, windowSec)
        var fitWindowSec = windowSec
        // Fall back to a wider window when the first one is too thin, not only when it is empty:
        // a 2-sample fit is non-null and used to hit the NONE gate below. Thin = under 3 scans: two
        // scans of a dual-band router are 4 samples but still only a 2-point line.
        if ((fit == null || fit.sampleCount < 3 || fit.scanCount < WIFI_MIN_SCANS) && source == SignalSource.WIFI) {
            val fallbackFit = fitWeightedQuadratic(samples, WIFI_FALLBACK_WINDOW_SEC)
            if (fallbackFit != null) {
                fit = fallbackFit
                fitWindowSec = WIFI_FALLBACK_WINDOW_SEC
            }
        }

        val freshRtt = rttSample?.takeIf { nowMs - it.timestampMs in 0..RTT_FRESH_MS }

        // If we have neither enough RF samples nor fresh RTT, direction is unknown.
        if ((fit == null || fit.sampleCount < 3 || fit.spanSec < 0.8) && freshRtt == null) {
            return DirectionEstimate.NONE
        }

        // Base 5-class kinematic classification from RF regression.
        var relative = RelativeDirection.UNKNOWN
        var isFastClosing = false
        var confidence = 0f
        var uncertainty = 180.0

        // Near the receiver's sensitivity floor only upward fades get reported, so a sparse window
        // carries a strong truncation bias (we saw "AHEAD" 200 m after passing a camera in
        // simulation). Abstain unless the window is about as dense as this track normally is.
        val isWifi = source == SignalSource.WIFI
        val minFitSamples = if (isWifi) 4 else MIN_BLE_WINDOW_SAMPLES
        val densityMergeGapMs = if (isWifi) WIFI_SCAN_GAP_MS else 0L
        val densityOk = windowDensityOk(samples, fitWindowSec, densityMergeGapMs)
        // Wi-Fi slope classes need 3+ distinct scans in their window (README), not just 3+ samples.
        fun enoughScans(windowSecs: Double) = !isWifi || wifiScanCount(samples, windowSecs) >= WIFI_MIN_SCANS
        // Wi-Fi near the sensitivity floor: only upward fades get reported (truncation bias), so
        // no slope class is trustworthy there. RTT below may still classify.
        val wifiNearFloor = isWifi &&
            windowMeanRssi(samples, max(fitWindowSec, fit?.spanSec ?: 0.0)) < WIFI_MIN_MEAN_RSSI_DBM

        if (!wifiNearFloor && densityOk && fit != null && fit.sampleCount >= minFitSamples && fit.spanSec >= 1.0 &&
            (!isWifi || fit.scanCount >= WIFI_MIN_SCANS)
        ) {
            val c1 = fit.c1
            val c2 = fit.c2
            val t1 = fit.t1
            val t2 = if (fit.seC2.isFinite() && fit.seC2 > 1e-9) c2 / fit.seC2 else 0.0
            // Seconds from "now" to the vertex of the fitted parabola (negative = in the past).
            val vertexSec = if (c2 < 0.0) -c1 / (2.0 * c2) else Double.POSITIVE_INFINITY
            val recentCutoff = samples.last().tsMs - (windowSec * 2_000.0).toLong()
            val recentPeak = samples.asSequence().filter { it.tsMs >= recentCutoff }.maxOf { it.rssi }
            when {
                // ONCOMING_FAST: steep, highly significant rise (optionally accelerating)
                (c1 >= 5.0 && t1 >= ONCOMING_T) ||
                    (c1 >= 3.5 && c2 >= 0.3 && t2 >= CURVATURE_T && t1 >= ONCOMING_T) -> {
                    relative = RelativeDirection.AHEAD
                    // "Oncoming" is a statement about a MOVING emitter. A steep rise from a fixed
                    // camera just means it is close, so never flag fixed sites as fast-closing.
                    isFastClosing = !isStationary
                    uncertainty = 35.0
                    confidence = (0.65 + (abs(t1) - ONCOMING_T) * 0.05).coerceIn(0.65, 0.92).toFloat()
                }
                // BESIDE: significant downward curvature (a CPA dome) whose vertex is ~now
                c2 <= -0.45 && t2 <= -CURVATURE_T && abs(vertexSec) <= 1.0 &&
                    fit.sampleCount >= 5 && (recentPeak - fit.c0) <= 5.0 -> {
                    relative = RelativeDirection.BESIDE
                    uncertainty = 45.0
                    confidence = (0.55 + (abs(c2) - 0.45) * 0.15).coerceIn(0.55, 0.85).toFloat()
                }
                // AHEAD: statistically significant positive slope
                c1 >= 1.2 && t1 >= SLOPE_T -> {
                    relative = RelativeDirection.AHEAD
                    uncertainty = 45.0
                    confidence = (0.50 + (abs(t1) - SLOPE_T) * 0.06).coerceIn(0.50, 0.85).toFloat()
                }
                // BEHIND: statistically significant negative slope
                c1 <= -1.2 && t1 <= -SLOPE_T -> {
                    relative = RelativeDirection.BEHIND
                    uncertainty = 45.0
                    confidence = (0.50 + (abs(t1) - SLOPE_T) * 0.06).coerceIn(0.50, 0.85).toFloat()
                }
            }
        }

        // Wi-Fi sparse-sample detector: 3+ scans over 4+ s with a clear, significant change give a
        // LOW-confidence AHEAD/BEHIND sector arc for the HUD. Confidence stays under the TTS
        // directional threshold (0.65), so it is never spoken as a direction.
        if (relative == RelativeDirection.UNKNOWN && isWifi && !wifiNearFloor) {
            // Widen to the fallback window when the main one is too thin in samples, span or scans
            // (not only when it is under 3 samples: 3 results within 3 s used to block the fallback).
            fun usable(l: LinearSlope?, windowSecs: Double) = l != null &&
                l.sampleCount >= WIFI_MIN_LINEAR_SAMPLES && l.spanSec >= WIFI_MIN_LINEAR_SPAN_SEC &&
                enoughScans(windowSecs)
            val lin = fitLinearSlope(samples, windowSec).takeIf { usable(it, windowSec) }
                ?: fitLinearSlope(samples, WIFI_FALLBACK_WINDOW_SEC).takeIf { usable(it, WIFI_FALLBACK_WINDOW_SEC) }
            if (lin != null) {
                val changeDb = lin.slope * lin.spanSec
                val tLin = lin.slope / lin.seSlope
                if (changeDb >= WIFI_MIN_CHANGE_DB && tLin >= WIFI_LINEAR_T) {
                    relative = RelativeDirection.AHEAD
                    uncertainty = 60.0
                    confidence = WIFI_SPARSE_CONFIDENCE
                } else if (changeDb <= -WIFI_MIN_CHANGE_DB && tLin <= -WIFI_LINEAR_T) {
                    relative = RelativeDirection.BEHIND
                    uncertainty = 60.0
                    confidence = WIFI_SPARSE_CONFIDENCE
                }
            }
        }

        // Secondary AHEAD/BEHIND detector: the SIGN of the trend is all these classes need, and an
        // unweighted linear fit over the same window estimates it with far lower variance than the
        // quadratic's extrapolated end-slope (which under 5 dB fading is often +/-4 dB/s of noise).
        // A stricter t threshold compensates for the linear fit ignoring curvature.
        if (relative == RelativeDirection.UNKNOWN && !wifiNearFloor &&
            windowDensityOk(samples, LINEAR_WINDOW_SEC, densityMergeGapMs)
        ) {
            val linWindowSec = max(windowSec, LINEAR_WINDOW_SEC)
            val lin = fitLinearSlope(samples, linWindowSec)
            if (lin != null && lin.sampleCount >= max(6, minFitSamples) && lin.spanSec >= 1.5 && enoughScans(linWindowSec)) {
                val tLin = lin.slope / lin.seSlope
                if (lin.slope >= 1.2 && tLin >= LINEAR_SLOPE_T) {
                    relative = RelativeDirection.AHEAD
                    uncertainty = 45.0
                    confidence = (0.50 + (tLin - LINEAR_SLOPE_T) * 0.06).coerceIn(0.50, 0.80).toFloat()
                } else if (lin.slope <= -1.2 && tLin <= -LINEAR_SLOPE_T) {
                    relative = RelativeDirection.BEHIND
                    uncertainty = 45.0
                    confidence = (0.50 + (-tLin - LINEAR_SLOPE_T) * 0.06).coerceIn(0.50, 0.80).toFloat()
                }
            }
        }

        // PACING: the RSSI trend is demonstrably flat over a SUSTAINED window. A 2-6 s quadratic
        // window cannot show that under 4-6 dB fading (its end-slope SE is several dB/s, so "flat"
        // would just mean "too noisy to tell"), so pacing uses its own long linear fit.
        // A fixed site can never pace us: a small slope from one only means it is far away (and
        // floor truncation flattens far-field RSSI further).
        if (relative == RelativeDirection.UNKNOWN && !isStationary && !wifiNearFloor &&
            windowDensityOk(samples, PACING_WINDOW_SEC, densityMergeGapMs) && enoughScans(PACING_WINDOW_SEC)
        ) {
            val lin = fitLinearSlope(samples, PACING_WINDOW_SEC)
            if (lin != null && lin.spanSec >= PACING_MIN_SPAN_SEC &&
                abs(lin.slope) < PACING_MAX_ABS_SLOPE && lin.seSlope <= PACING_MAX_SE_SLOPE
            ) {
                relative = RelativeDirection.PACING
                uncertainty = 90.0
                confidence = (0.55 + lin.spanSec / 40.0).coerceIn(0.55, 0.80).toFloat()
            }
        }

        // 3. Fuse optional fresh Wi-Fi RTT closing velocity.
        if (freshRtt != null) {
            val vClose = freshRtt.closingVelocityMps
            when {
                vClose > 2.5 -> {
                    val fast = vClose >= 25.0 && !isStationary
                    if (relative == RelativeDirection.AHEAD) {
                        confidence = (confidence + 0.15f).coerceAtMost(0.95f)
                        isFastClosing = isFastClosing || fast
                        uncertainty = min(uncertainty, 30.0)
                    } else if (relative == RelativeDirection.UNKNOWN || relative == RelativeDirection.PACING) {
                        relative = RelativeDirection.AHEAD
                        isFastClosing = fast
                        uncertainty = 35.0
                        confidence = if (freshRtt.isTrue80211mc) 0.80f else 0.65f
                    }
                }
                vClose < -2.5 -> {
                    if (relative == RelativeDirection.BEHIND) {
                        confidence = (confidence + 0.15f).coerceAtMost(0.95f)
                        uncertainty = min(uncertainty, 30.0)
                    } else if (relative == RelativeDirection.UNKNOWN || relative == RelativeDirection.PACING) {
                        relative = RelativeDirection.BEHIND
                        uncertainty = 35.0
                        confidence = if (freshRtt.isTrue80211mc) 0.80f else 0.65f
                    }
                }
                abs(vClose) < 1.5 && speedMph >= HIGHWAY_SPEED_MPH -> {
                    // Only a true 802.11mc range is an absolute distance: a one-sided (non-mc) range
                    // carries the AP's unknown turnaround offset, which d/dt cancels but a "< 20 m"
                    // test does not. And a fixed site can never pace us (see PACING above).
                    val target = when {
                        freshRtt.isTrue80211mc && freshRtt.rawDistanceMeters in 0.1..20.0 -> RelativeDirection.BESIDE
                        isStationary -> null
                        else -> RelativeDirection.PACING
                    }
                    if (relative == RelativeDirection.PACING || relative == RelativeDirection.BESIDE) {
                        confidence = (confidence + 0.15f).coerceAtMost(0.92f)
                    } else if (relative == RelativeDirection.UNKNOWN && target != null) {
                        relative = target
                        uncertainty = if (target == RelativeDirection.BESIDE) 45.0 else 75.0
                        confidence = if (freshRtt.isTrue80211mc) 0.78f else 0.65f
                    }
                }
            }
        }

        if (relative == RelativeDirection.UNKNOWN) {
            return DirectionEstimate.NONE
        }

        // For a MOVING emitter a rising RSSI (or positive RTT closing speed) only proves the gap is
        // closing: a patrol car gaining on us from behind looks exactly like one we are catching
        // ahead. Keep the most-probable sector for the HUD, but cap the confidence below the TTS
        // directional threshold so we never *announce* "ahead"/"behind" on slope evidence alone.
        if (!isStationary && !isFastClosing &&
            (relative == RelativeDirection.AHEAD || relative == RelativeDirection.BEHIND)
        ) {
            confidence = min(confidence, MOBILE_SLOPE_ONLY_MAX_CONFIDENCE)
        }

        return DirectionEstimate(
            relative = relative,
            source = DirectionSource.KINEMATIC_RF,
            relativeBearingDeg = null,
            compassBearingDeg = null,
            angularUncertaintyDeg = uncertainty,
            confidence = confidence,
            isFastClosing = isFastClosing
        )
    }

    /**
     * 2D curve-resolved Left/Right solver for STATIONARY emitters (Bayesian grid posterior).
     *
     * Physics / honesty notes (validated by Monte Carlo, see RfDirectionEstimatorTest):
     *  - On a straight road RSSI(t) is mirror-symmetric about the travel line: L/R is unobservable,
     *    so a net heading change and lateral trajectory spread are hard gates.
     *  - On a constant-radius arc there is an EXACT circle-inversion ambiguity: for an emitter P and
     *    its inverse P* about the turn circle, d(X,P*)/d(X,P) is constant for every X on the arc, so
     *    both fit RSSI(t) perfectly with different P_1m. Only the P_1m prior (or a change in
     *    curvature, e.g. straight -> turn) separates them.
     *  - P_1m and the path-loss exponent n are nuisances. P_1m is profiled with a Gaussian prior
     *    (analytically exact); n is MARGINALISED over [CURVE_PATH_LOSS_EXPONENTS]. Fixing n made the
     *    old solver systematically call "inside of the turn" whenever the true exponent differed.
     *  - Raw samples are binned to 0.5 s (fading is time-correlated, GPS is 1 Hz) and the noise
     *    sigma is estimated from the best-fitting cell's residuals with a [CURVE_SIGMA_FLOOR_DB] floor.
     *
     * Consequently this solver rarely fires under real 4-6 dB highway noise; when it does, the side
     * posterior is >= 0.90 and the MAP cell agrees. Returns `AHEAD_LEFT` / `AHEAD_RIGHT` (bearing in
     * [0, 360) relative to the current heading) or null.
     */
    fun estimateCurveLeftRight(
        samples: List<RfSample>,
        category: ThreatCategory = ThreatCategory.FIXED_ALPR,
        source: SignalSource = SignalSource.BLE
    ): DirectionEstimate? {
        if (samples.isEmpty()) return null
        val tEnd = samples.last().tsMs
        val geo = samples.filter {
            it.lat != null && it.lng != null && it.headingValid && it.tsMs >= tEnd - CURVE_WINDOW_MS
        }
        if (geo.size < CURVE_MIN_RAW_SAMPLES) return null

        // Net heading change (unwrapped) across the window.
        var netHeadingChange = 0.0
        for (i in 1 until geo.size) {
            netHeadingChange += wrap180(geo[i].headingDeg.toDouble() - geo[i - 1].headingDeg.toDouble())
        }
        if (abs(netHeadingChange) < CURVE_MIN_HEADING_CHANGE_DEG) return null

        // Local frame anchored at the newest pose: +fwd along current heading, +right to its right.
        val last = geo.last()
        val lat0 = last.lat!!
        val lng0 = last.lng!!
        val cosLat = cos(Math.toRadians(lat0)).coerceAtLeast(0.01)
        val headingEndRad = Math.toRadians(last.headingDeg.toDouble())
        val sinH = sin(headingEndRad)
        val cosH = cos(headingEndRad)

        // Bin into CURVE_BIN_MS buckets counted back from the newest sample: mean position & RSSI.
        val binRight = ArrayList<Double>()
        val binFwd = ArrayList<Double>()
        val binRssi = ArrayList<Double>()
        var curBin = Long.MIN_VALUE
        var accR = 0.0
        var accF = 0.0
        var accY = 0.0
        var accN = 0
        fun flush() {
            if (accN > 0) {
                binRight += accR / accN
                binFwd += accF / accN
                binRssi += accY / accN
            }
            accR = 0.0; accF = 0.0; accY = 0.0; accN = 0
        }
        for (s in geo) {
            val bin = (tEnd - s.tsMs) / CURVE_BIN_MS
            if (bin != curBin) {
                flush()
                curBin = bin
            }
            val east = (s.lng!! - lng0) * cosLat * METERS_PER_DEG_LAT
            val north = (s.lat!! - lat0) * METERS_PER_DEG_LAT
            accF += east * sinH + north * cosH
            accR += east * cosH - north * sinH
            accY += s.rssi.toDouble()
            accN++
        }
        flush()
        val m = binRssi.size
        if (m < CURVE_MIN_BINS) return null
        val rightM = binRight.toDoubleArray()
        val fwdM = binFwd.toDoubleArray()
        val rssi = binRssi.toDoubleArray()

        // Lateral trajectory spread: peak-to-peak perpendicular distance from the chord first -> last.
        val dxChord = rightM[m - 1] - rightM[0]
        val dyChord = fwdM[m - 1] - fwdM[0]
        val chordLen = sqrt(dxChord * dxChord + dyChord * dyChord)
        if (chordLen < 1.0) return null
        var minPerp = 0.0
        var maxPerp = 0.0
        for (i in 0 until m) {
            val perp = ((rightM[i] - rightM[0]) * dyChord - (fwdM[i] - fwdM[0]) * dxChord) / chordLen
            if (perp < minPerp) minPerp = perp
            if (perp > maxPerp) maxPerp = perp
        }
        if (maxPerp - minPerp < CURVE_MIN_LATERAL_SPREAD_M) return null

        // P_1m prior: advertised TX power (median) if present, else the class default.
        val txValues = geo.mapNotNull { it.txPowerDbm }.sorted()
        val freqMhz = geo.lastOrNull { it.frequencyMhz != null }?.frequencyMhz
        val (classP1m, _) = calibratedDefaults(category, source, freqMhz)
        val p0Mean: Double
        val p0Tau: Double
        if (txValues.isNotEmpty()) {
            val fspl1m = if (freqMhz != null && freqMhz >= 4900) 47.0 else 40.0
            p0Mean = txValues[txValues.size / 2] - fspl1m
            p0Tau = CURVE_P0_TAU_TX_DB
        } else {
            p0Mean = classP1m
            p0Tau = CURVE_P0_TAU_DEFAULT_DB
        }

        // Grid: full 360 deg bearing x log-spaced range x path-loss exponent.
        val bearingCount = 360 / CURVE_BEARING_STEP_DEG
        val exps = CURVE_PATH_LOSS_EXPONENTS
        val cellCount = bearingCount * CURVE_RANGE_STEPS * exps.size
        // Sufficient statistics per cell: z_i = rssi_i + 10 n log10(d_i); RSS(p) = Szz - 2 p Sz + m p^2.
        val cellSz = DoubleArray(cellCount)
        val cellSzz = DoubleArray(cellCount)
        val cellPhi = IntArray(cellCount)
        val log10d = DoubleArray(m)
        var minRss = Double.POSITIVE_INFINITY
        var idx = 0
        for (b in 0 until bearingCount) {
            val phiDeg = -180 + b * CURVE_BEARING_STEP_DEG
            val phiRad = Math.toRadians(phiDeg.toDouble())
            val sinP = sin(phiRad)
            val cosP = cos(phiRad)
            var r = CURVE_RANGE_MIN_M
            for (k in 0 until CURVE_RANGE_STEPS) {
                val ex = r * sinP
                val ey = r * cosP
                for (i in 0 until m) {
                    val rx = ex - rightM[i]
                    val ry = ey - fwdM[i]
                    log10d[i] = log10(sqrt(rx * rx + ry * ry).coerceAtLeast(1.0))
                }
                for (pe in exps) {
                    val tenN = 10.0 * pe
                    var sz = 0.0
                    var szz = 0.0
                    for (i in 0 until m) {
                        val z = rssi[i] + tenN * log10d[i]
                        sz += z
                        szz += z * z
                    }
                    cellSz[idx] = sz
                    cellSzz[idx] = szz
                    cellPhi[idx] = phiDeg
                    val rssFree = (szz - sz * sz / m).coerceAtLeast(0.0)
                    if (rssFree < minRss) minRss = rssFree
                    idx++
                }
                r *= CURVE_RANGE_RATIO
            }
        }

        // Noise: best-cell residual std (3 fitted dof: bearing, range, P_1m), floored.
        val sigma = max(CURVE_SIGMA_FLOOR_DB, sqrt(minRss / max(1, m - 3)))
        val a = 1.0 / (sigma * sigma)
        val bPrior = 1.0 / (p0Tau * p0Tau)

        // Log-posterior per cell with P_1m at its exact Gaussian MAP (the Laplace term is constant).
        val logPost = DoubleArray(cellCount)
        var maxLog = Double.NEGATIVE_INFINITY
        var mapIdx = 0
        for (c in 0 until cellCount) {
            val sz = cellSz[c]
            val p0 = (a * sz + bPrior * p0Mean) / (a * m + bPrior)
            val rss = (cellSzz[c] - 2.0 * p0 * sz + m * p0 * p0).coerceAtLeast(0.0)
            val lp = -0.5 * a * rss - 0.5 * bPrior * (p0 - p0Mean) * (p0 - p0Mean)
            logPost[c] = lp
            if (lp > maxLog) {
                maxLog = lp
                mapIdx = c
            }
        }

        var total = 0.0
        var massLeft = 0.0
        var massRight = 0.0
        for (c in 0 until cellCount) {
            val w = exp((logPost[c] - maxLog).coerceAtLeast(-700.0))
            total += w
            val phi = cellPhi[c]
            if (phi < -CURVE_SIDE_DEADBAND_DEG && phi > -(180.0 - CURVE_SIDE_DEADBAND_DEG)) massLeft += w
            else if (phi > CURVE_SIDE_DEADBAND_DEG && phi < 180.0 - CURVE_SIDE_DEADBAND_DEG) massRight += w
        }
        if (total <= 0.0) return null
        val pLeft = massLeft / total
        val pRight = massRight / total
        val mapPhi = cellPhi[mapIdx].toDouble()

        val isLeft = when {
            pLeft >= CURVE_SIDE_POSTERIOR_MIN && mapPhi < 0.0 -> true
            pRight >= CURVE_SIDE_POSTERIOR_MIN && mapPhi > 0.0 -> false
            else -> return null
        }
        // Behind-left/right is left to the kinematic classifier (no BEHIND_LEFT/RIGHT classes).
        if (abs(mapPhi) > CURVE_MAX_AHEAD_BEARING_DEG) return null

        // Posterior circular spread of bearing on the chosen side -> honest wedge half-width.
        var sumSin = 0.0
        var sumCos = 0.0
        var sideMass = 0.0
        for (c in 0 until cellCount) {
            val phi = cellPhi[c]
            if ((isLeft && phi < 0) || (!isLeft && phi > 0)) {
                val w = exp((logPost[c] - maxLog).coerceAtLeast(-700.0))
                val rad = Math.toRadians(phi.toDouble())
                sumSin += w * sin(rad)
                sumCos += w * cos(rad)
                sideMass += w
            }
        }
        val resultant = if (sideMass > 0.0) sqrt(sumSin * sumSin + sumCos * sumCos) / sideMass else 0.0
        val circStdDeg = if (resultant > 1e-9) Math.toDegrees(sqrt(-2.0 * ln(resultant.coerceAtMost(1.0)))) else 90.0
        val uncertainty = circStdDeg.coerceIn(CURVE_MIN_UNCERTAINTY_DEG, 60.0)

        val sidePosterior = if (isLeft) pLeft else pRight
        val relBearing360 = ((mapPhi % 360.0) + 360.0) % 360.0
        val compassBearing = ((last.headingDeg.toDouble() + mapPhi) % 360.0 + 360.0) % 360.0

        return DirectionEstimate(
            relative = if (isLeft) RelativeDirection.AHEAD_LEFT else RelativeDirection.AHEAD_RIGHT,
            source = DirectionSource.KINEMATIC_RF,
            relativeBearingDeg = relBearing360,
            compassBearingDeg = compassBearing,
            angularUncertaintyDeg = uncertainty,
            confidence = sidePosterior.toFloat().coerceIn(0.70f, 0.95f),
            isFastClosing = false
        )
    }

    private fun wrap180(deg: Double): Double = ((deg + 540.0) % 360.0) - 180.0

    /**
     * Calibrated RF path-loss distance estimate, optionally fused with stationary kinematic
     * scaling `d_kin = 10 * n * v / (ln(10) * |c1|)` or fresh Wi-Fi RTT range.
     */
    fun estimateDistance(
        smoothedRssi: Double,
        category: ThreatCategory,
        source: SignalSource,
        txPowerDbm: Int? = null,
        frequencyMhz: Int? = null,
        speedMph: Float = 0f,
        gpsFresh: Boolean = false,
        fit: QuadraticFit? = null,
        rttSample: RttVelocitySample? = null,
        nowMs: Long = 0L
    ): DistanceEstimate {
        // Fresh true 802.11mc RTT range overrides path-loss estimate.
        val freshRtt = rttSample?.takeIf {
            nowMs > 0L && (nowMs - it.timestampMs) in 0..RTT_FRESH_MS && it.rawDistanceMeters > 0.5
        }
        if (freshRtt != null && freshRtt.isTrue80211mc) {
            val d = freshRtt.rawDistanceMeters.coerceIn(1.0, 500.0)
            return DistanceEstimate(
                meters = d,
                minMeters = (d - 2.0).coerceAtLeast(1.0),
                maxMeters = d + 2.0,
                isExact = true,
                source = DirectionSource.KINEMATIC_RF
            )
        }

        val (defaultP1m, n) = calibratedDefaults(category, source, frequencyMhz)
        val p1m = if (txPowerDbm != null) {
            val fspl1m = if (frequencyMhz != null && frequencyMhz >= 4900) 47.0 else 40.0
            txPowerDbm.toDouble() - fspl1m
        } else {
            defaultP1m
        }

        val dRssi = 10.0.pow((p1m - smoothedRssi) / (10.0 * n)).coerceIn(2.0, 800.0)

        val isStationary = category == ThreatCategory.FIXED_ALPR || category == ThreatCategory.CUSTOM
        val speedMps = speedMph * MPH_TO_MPS
        var fusedMeters = dRssi
        var hasKinematicScale = false

        // Same evidence bar as the direction classifier: a thin window (e.g. three Wi-Fi scans, or two
        // scans of a dual-band router) gives a meaningless t1, and a kinematic scale also lifts an
        // uncalibrated Wi-Fi estimate from a band to a "~N ft" figure.
        val fitUsable = fit != null && fit.spanSec >= 1.0 && if (source == SignalSource.WIFI) {
            fit.sampleCount >= 4 && fit.scanCount >= WIFI_MIN_SCANS
        } else {
            fit.sampleCount >= MIN_BLE_WINDOW_SAMPLES
        }
        if (isStationary && gpsFresh && speedMph >= MIN_SPEED_MPH &&
            fitUsable && fit != null && fit.c1.isFinite() && abs(fit.c1) >= 1.0 && abs(fit.t1) >= 2.0
        ) {
            val dKin = ((10.0 * n * speedMps) / (LN_10 * abs(fit.c1))).coerceIn(5.0, 600.0)
            // Geometric mean in log-space reduces sensitivity to single-frame RSSI fading.
            fusedMeters = exp(0.5 * ln(dRssi) + 0.5 * ln(dKin)).coerceIn(2.0, 800.0)
            hasKinematicScale = true
        }

        val tighter = txPowerDbm != null || hasKinematicScale
        val minM = (fusedMeters * if (tighter) 0.65 else 0.50).coerceAtLeast(1.0)
        val maxM = (fusedMeters * if (tighter) 1.55 else 2.00).coerceAtLeast(minM + 2.0)

        return DistanceEstimate(
            meters = fusedMeters,
            minMeters = minM,
            maxMeters = maxM,
            isExact = false,
            source = DirectionSource.KINEMATIC_RF,
            // Uncalibrated Wi-Fi RSSI (no TX power, no kinematic scale) is only good for a band.
            coarse = source == SignalSource.WIFI && txPowerDbm == null && !hasKinematicScale
        )
    }

    /** Returns calibrated (P_1m in dBm, path-loss exponent n). */
    fun calibratedDefaults(
        category: ThreatCategory,
        source: SignalSource,
        frequencyMhz: Int?
    ): Pair<Double, Double> {
        val is5Ghz = frequencyMhz != null && frequencyMhz >= 4900
        return when (category) {
            ThreatCategory.MOBILE_PATROL_BLE -> -59.0 to 2.4
            ThreatCategory.MOBILE_PATROL_ROUTER -> (if (is5Ghz) -42.0 else -35.0) to 2.7
            ThreatCategory.FIXED_ALPR -> (if (source == SignalSource.WIFI) -38.0 else -56.0) to 2.6
            else -> (if (source == SignalSource.WIFI) -38.0 else -58.0) to 2.6
        }
    }
}
