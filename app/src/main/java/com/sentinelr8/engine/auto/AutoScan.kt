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
