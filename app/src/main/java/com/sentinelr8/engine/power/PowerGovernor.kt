package com.sentinelr8.engine.power

import com.sentinelr8.engine.readiness.StatusSpeech

/** How hard Sentinel may work right now. Ordered: a later level always does less. */
enum class PowerLevel { NORMAL, WARM, HOT, CRITICAL }

/** Why the level is above [PowerLevel.NORMAL]: decides what the HUD and the voice say. */
enum class PowerReason { NONE, HEAT, BATTERY, POWER_SAVER }

/**
 * One reading of the phone's state. [thermalStatus] uses PowerManager.THERMAL_STATUS_* values
 * (0 none .. 6 shutdown); [headroom] is PowerManager.getThermalHeadroom (1.0 = severe throttling),
 * null or NaN when the phone does not report it.
 */
data class PowerInputs(
    val thermalStatus: Int,
    val headroom: Float? = null,
    val batteryPercent: Int? = null,
    val charging: Boolean = true,
    val powerSaveMode: Boolean = false
)

/** What each level turns down. Nothing here ever stops BLE or Wi-Fi patrol detection. */
data class PowerPlan(
    val level: PowerLevel,
    /** BLE scans in BALANCED mode instead of LOW_LATENCY (fewer, batched radio windows). */
    val bleBalanced: Boolean,
    /** Minimum gap between Wi-Fi scan requests (0 = the normal pacing). */
    val wifiMinIntervalMs: Long,
    /** Minimum gap between ADS-B polls (0 = normal); ignored while [adsbPaused]. */
    val adsbMinIntervalMs: Long,
    val adsbPaused: Boolean,
    /** Crowd polling interval multiplier. */
    val crowdIntervalFactor: Int,
    /** HUD drops its sweep and pulse animations (redrawing at 60/120 Hz heats the GPU). */
    val reducedMotion: Boolean
)

data class PowerState(val level: PowerLevel, val reason: PowerReason) {
    val plan: PowerPlan get() = PowerGovernor.plan(level)

    companion object {
        val NORMAL = PowerState(PowerLevel.NORMAL, PowerReason.NONE)
    }
}

/**
 * Thermal and power governor (optional, off by default). Steps up at once when the phone gets hot or
 * the battery runs low, and steps back down only after [cooldownMs] of calmer readings, so it does
 * not flap on a phone hovering at a threshold. Pure Kotlin, unit tested.
 */
class PowerGovernor(private val cooldownMs: Long = COOLDOWN_MS) {
    private var current = PowerState.NORMAL
    private var calmerSinceMs: Long? = null

    val state: PowerState get() = current

    fun update(inputs: PowerInputs, nowMs: Long): PowerState {
        val raw = evaluate(inputs)
        when {
            raw.level > current.level -> {
                current = raw
                calmerSinceMs = null
            }
            raw.level < current.level -> {
                val since = calmerSinceMs ?: nowMs.also { calmerSinceMs = it }
                if (nowMs - since >= cooldownMs) {
                    current = raw
                    calmerSinceMs = null
                }
            }
            else -> {
                calmerSinceMs = null
                if (raw.reason != current.reason) current = raw
            }
        }
        return current
    }

    fun reset() {
        current = PowerState.NORMAL
        calmerSinceMs = null
    }

    companion object {
        const val COOLDOWN_MS = 60_000L
        const val HEADROOM_WARM = 0.85f
        const val HEADROOM_HOT = 1.0f
        const val BATTERY_WARM_PERCENT = 20
        const val BATTERY_HOT_PERCENT = 10

        // PowerManager.THERMAL_STATUS_* (API 29).
        private const val THERMAL_MODERATE = 2
        private const val THERMAL_SEVERE = 3
        private const val THERMAL_CRITICAL = 4

        /** The level the readings call for right now, with no hysteresis. Heat wins ties. */
        fun evaluate(inputs: PowerInputs): PowerState {
            val heat = maxOf(
                when {
                    inputs.thermalStatus >= THERMAL_CRITICAL -> PowerLevel.CRITICAL
                    inputs.thermalStatus >= THERMAL_SEVERE -> PowerLevel.HOT
                    inputs.thermalStatus >= THERMAL_MODERATE -> PowerLevel.WARM
                    else -> PowerLevel.NORMAL
                },
                inputs.headroom?.takeIf { it.isFinite() }?.let {
                    when {
                        it >= HEADROOM_HOT -> PowerLevel.HOT
                        it >= HEADROOM_WARM -> PowerLevel.WARM
                        else -> PowerLevel.NORMAL
                    }
                } ?: PowerLevel.NORMAL
            )
            val battery = inputs.batteryPercent?.takeIf { !inputs.charging && it in 0..100 }?.let {
                when {
                    it <= BATTERY_HOT_PERCENT -> PowerLevel.HOT
                    it <= BATTERY_WARM_PERCENT -> PowerLevel.WARM
                    else -> PowerLevel.NORMAL
                }
            } ?: PowerLevel.NORMAL
            val saver = if (inputs.powerSaveMode) PowerLevel.WARM else PowerLevel.NORMAL
            return when {
                heat > PowerLevel.NORMAL && heat >= battery && heat >= saver -> PowerState(heat, PowerReason.HEAT)
                battery > PowerLevel.NORMAL && battery >= saver -> PowerState(battery, PowerReason.BATTERY)
                saver > PowerLevel.NORMAL -> PowerState(saver, PowerReason.POWER_SAVER)
                else -> PowerState.NORMAL
            }
        }

        fun plan(level: PowerLevel): PowerPlan = when (level) {
            PowerLevel.NORMAL -> PowerPlan(level, false, 0L, 0L, false, 1, false)
            PowerLevel.WARM -> PowerPlan(level, false, 0L, 60_000L, false, 2, true)
            PowerLevel.HOT -> PowerPlan(level, true, 10_000L, 120_000L, false, 4, true)
            PowerLevel.CRITICAL -> PowerPlan(level, true, 30_000L, 0L, true, 4, true)
        }

        /** Short HUD line, or null at NORMAL. */
        fun hudText(state: PowerState, batteryPercent: Int?): String? {
            if (state.level == PowerLevel.NORMAL) return null
            val cause = when (state.reason) {
                PowerReason.HEAT -> if (state.level == PowerLevel.CRITICAL) "PHONE VERY HOT" else "PHONE HOT"
                PowerReason.BATTERY -> batteryPercent?.let { "BATTERY $it%" } ?: "BATTERY LOW"
                PowerReason.POWER_SAVER -> "BATTERY SAVER"
                PowerReason.NONE -> "POWER"
            }
            val effect = when (state.level) {
                PowerLevel.WARM -> "LIGHTER SCANNING"
                PowerLevel.HOT -> "REDUCED SCANNING"
                PowerLevel.CRITICAL -> "PATROL SCANNING ONLY"
                PowerLevel.NORMAL -> ""
            }
            return "$cause • $effect"
        }
    }
}

/**
 * Says once when scanning is cut back for heat or battery (HOT and above), and once when it is back
 * to full. WARM is silent: it only trims what the driver would not notice.
 */
class PowerAnnouncer {
    private var announcedLevel = PowerLevel.NORMAL
    private var pending: String? = null

    fun onState(state: PowerState) {
        when {
            state.level >= PowerLevel.HOT && state.level > announcedLevel -> {
                announcedLevel = state.level
                pending = when {
                    state.level == PowerLevel.CRITICAL && state.reason == PowerReason.HEAT ->
                        "Phone is very hot. Scanning for patrols only."
                    state.reason == PowerReason.HEAT -> "Phone is hot. Reduced scanning."
                    else -> "Battery low. Reduced scanning."
                }
            }
            state.level == PowerLevel.NORMAL && announcedLevel != PowerLevel.NORMAL -> {
                announcedLevel = PowerLevel.NORMAL
                pending = "Full scanning resumed."
            }
            state.level < PowerLevel.HOT && announcedLevel >= PowerLevel.HOT -> {
                // Eased to WARM: lower the bar so a new climb to HOT is spoken again.
                announcedLevel = state.level
            }
        }
    }

    /** Tries the pending line; keeps it for the next tick while the voice is busy. */
    fun tick(speak: (String) -> StatusSpeech) {
        val phrase = pending ?: return
        if (speak(phrase) != StatusSpeech.BUSY) pending = null
    }

    fun reset() {
        announcedLevel = PowerLevel.NORMAL
        pending = null
    }
}
