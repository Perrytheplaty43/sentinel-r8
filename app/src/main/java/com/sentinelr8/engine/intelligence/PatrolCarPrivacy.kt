package com.sentinelr8.engine.intelligence

import com.sentinelr8.Edition
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory

/**
 * What an edition without [Edition.SHOWS_PATROL_CAR_DETAILS] leaves out about a patrol car, so the
 * app warns a driver but does not help anyone recognize one car again or find it on foot.
 * Plate cameras, aircraft and crowd reports are not affected. Pure Kotlin, unit tested.
 */
object PatrolCarPrivacy {
    /** Slower than this the driver is parked, in a queue or not driving at all. */
    const val MIN_RANGE_MPH = 10f

    /** A patrol car heard over the air. The test alerts are samples, not cars. */
    fun isPatrolCar(t: DetectedThreat): Boolean =
        isPatrolCar(t.category) && (t.source == SignalSource.BLE || t.source == SignalSource.WIFI) &&
            !t.id.startsWith("TEST:")

    fun isPatrolCar(category: ThreatCategory): Boolean =
        category == ThreatCategory.MOBILE_PATROL_BLE || category == ThreatCategory.MOBILE_PATROL_ROUTER

    /**
     * [snapshot] without the distance to any patrol car while the driver is slow, or while the
     * speed is not known. Everything that shows, speaks or posts an alert reads the snapshot, so
     * nothing downstream can give the figure away.
     */
    fun withoutRangeWhenSlow(snapshot: FusionSnapshot, speedMph: Float, gpsFresh: Boolean): FusionSnapshot {
        if (gpsFresh && speedMph >= MIN_RANGE_MPH) return snapshot
        return snapshot.copy(
            activeThreats = snapshot.activeThreats.map(::withoutRange),
            topThreat = snapshot.topThreat?.let(::withoutRange),
            topAudibleThreat = snapshot.topAudibleThreat?.let(::withoutRange)
        )
    }

    private fun withoutRange(t: DetectedThreat): DetectedThreat =
        if (isPatrolCar(t)) t.copy(distanceMeters = null, distanceEstimate = null, rangeHidden = true) else t

    /** Radio address for the screen: a patrol car's keeps only the maker's half, "00:30:44:…". */
    fun screenId(id: String, category: ThreatCategory, full: Boolean = Edition.SHOWS_PATROL_CAR_DETAILS): String =
        if (full || !isPatrolCar(category)) id else shorten(id)

    /** For entries that do not record what kind of device they are for (muted places, suggestions). */
    fun screenId(id: String, full: Boolean = Edition.SHOWS_PATROL_CAR_DETAILS): String = if (full) id else shorten(id)

    private fun shorten(id: String): String = if (MAC.matches(id)) id.take(MAKER_PART) + "…" else id

    private val MAC = Regex("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}")
    private const val MAKER_PART = 9
}
