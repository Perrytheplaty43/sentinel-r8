package com.sentinelr8.engine.auto

import com.sentinelr8.domain.model.SentinelSettings

/** Which Bluetooth events concern the car the driver picked in Setup. */
object CarBluetoothRules {

    /** True when [address] is the chosen car device and some car automation is turned on. */
    fun isCarEvent(settings: SentinelSettings, address: String?): Boolean =
        !address.isNullOrBlank() &&
            settings.carDeviceAddress.isNotBlank() &&
            address.equals(settings.carDeviceAddress, ignoreCase = true) &&
            (settings.autoStartOnCarConnect || settings.autoStopOnCarDisconnect)

    /** Delay before a car disconnect stops scanning: a Bluetooth hiccup or a quick engine restart at a pump reconnects. */
    const val DISCONNECT_GRACE_MS = 2 * 60_000L
}

/**
 * "Parked for N minutes": GPS-confirmed below [PARKED_MPH] for the whole time. Starts counting only
 * on a fresh fix (a tunnel never starts it), but keeps counting when the fix is lost after parking
 * (a garage). Never runs while the car's Bluetooth is connected: the engine is on, so this is
 * traffic, not parking.
 */
class ParkedTimer {
    private var parkedSinceMs: Long? = null

    /** Returns true when scanning should stop now. */
    @Synchronized
    fun onTick(speedMph: Float, gpsFresh: Boolean, carConnected: Boolean, minutes: Int, nowMs: Long): Boolean {
        if (minutes <= 0 || carConnected) {
            parkedSinceMs = null
            return false
        }
        if (gpsFresh) {
            when {
                speedMph < PARKED_MPH -> if (parkedSinceMs == null) parkedSinceMs = nowMs
                speedMph >= MOVING_MPH -> parkedSinceMs = null
            }
        }
        val since = parkedSinceMs ?: return false
        return nowMs - since >= minutes * 60_000L
    }

    @Synchronized
    fun reset() {
        parkedSinceMs = null
    }

    companion object {
        const val PARKED_MPH = 3f
        /** Between the two the state holds, so GPS speed jitter around 3 mph doesn't restart the clock. */
        const val MOVING_MPH = 5f
        val MINUTE_CHOICES = listOf(0, 10, 20, 30, 60)
    }
}

/**
 * "Nobody has been driving for N minutes": ends a forgotten session. Unlike [ParkedTimer] it needs
 * no GPS fix to start counting and ignores the car's Bluetooth: 30 minutes without ever reaching
 * [ParkedTimer.MOVING_MPH] is not traffic.
 */
class IdleTimer {
    private var lastMovingMs: Long? = null

    /** Returns true when scanning should stop now. [minutes] 0 = never. */
    @Synchronized
    fun onTick(speedMph: Float, gpsFresh: Boolean, minutes: Int, nowMs: Long): Boolean {
        val since = lastMovingMs
        if (since == null || nowMs < since || (gpsFresh && speedMph >= ParkedTimer.MOVING_MPH)) {
            lastMovingMs = nowMs
            return false
        }
        return minutes > 0 && nowMs - since >= minutes * 60_000L
    }

    /** True after [minutes] without driving (0 = never true). Read after [onTick]. */
    @Synchronized
    fun idleFor(minutes: Int, nowMs: Long): Boolean =
        minutes > 0 && lastMovingMs?.let { nowMs - it >= minutes * 60_000L } == true

    @Synchronized
    fun reset() {
        lastMovingMs = null
    }
}

/**
 * "Is the car parked right now?" for alert decisions (independent of the auto-stop [ParkedTimer],
 * which is inert unless the user picked a parked-minutes value).
 *
 * Enters parked after [ENTER_MS] of fresh fixes below [ParkedTimer.PARKED_MPH] and remembers that
 * spot as the anchor. Leaves on [EXIT_MOVING_FIXES] consecutive fresh fixes at or above
 * [ParkedTimer.MOVING_MPH] with a valid heading, or as soon as a fix is more than [EXIT_DISTANCE_M]
 * from the anchor. One jittery 5 mph fix in a parking lot therefore never ends it, while pulling out
 * ends it within a few seconds. Stale fixes hold the current state.
 */
class StationaryTracker {
    private var slowSinceMs: Long? = null
    private var movingFixes = 0
    private var anchorLat = 0.0
    private var anchorLng = 0.0

    @Volatile var isParked: Boolean = false
        private set

    @Synchronized
    fun onFix(
        speedMph: Float,
        headingValid: Boolean,
        latitude: Double,
        longitude: Double,
        gpsFresh: Boolean,
        nowMs: Long
    ): Boolean {
        if (!gpsFresh || !speedMph.isFinite() || !latitude.isFinite() || !longitude.isFinite()) return isParked
        if (isParked) {
            val moved = com.sentinelr8.engine.location.GeoMath.distanceMeters(anchorLat, anchorLng, latitude, longitude)
            movingFixes = if (speedMph >= ParkedTimer.MOVING_MPH && headingValid) movingFixes + 1 else 0
            if (moved > EXIT_DISTANCE_M || movingFixes >= EXIT_MOVING_FIXES) {
                isParked = false
                slowSinceMs = null
                movingFixes = 0
            }
            return isParked
        }
        if (speedMph < ParkedTimer.PARKED_MPH) {
            val since = slowSinceMs ?: nowMs.also { slowSinceMs = it }
            if (nowMs - since >= ENTER_MS) {
                isParked = true
                anchorLat = latitude
                anchorLng = longitude
                movingFixes = 0
            }
        } else if (speedMph >= ParkedTimer.MOVING_MPH) {
            slowSinceMs = null
        }
        return isParked
    }

    @Synchronized
    fun reset() {
        isParked = false
        slowSinceMs = null
        movingFixes = 0
    }

    companion object {
        /** Long enough that an ordinary red light (often 30-60 s) is not "parked". */
        const val ENTER_MS = 60_000L
        const val EXIT_MOVING_FIXES = 3
        const val EXIT_DISTANCE_M = 75.0
    }
}
