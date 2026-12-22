package com.sentinelr8.engine.intelligence

import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.RawSignalObservation
import com.sentinelr8.domain.model.SignatureRule
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.signatures.DefaultSignatureCatalog
import com.sentinelr8.engine.location.GeoMath
import java.util.Locale

/**
 * Which radios may be carried by a person (body camera, sidearm sensor, TASER, portable radio)
 * rather than fitted to a car. Used by editions that must not help anyone find an individual
 * officer: such a radio never becomes a track, it only feeds [AreaActivityMonitor].
 *
 * Makers use one address block for both kinds, so for those makers "not proven to be in-car
 * equipment" counts as carried.
 */
object CarriedDevices {

    /** Rules whose maker also makes carried devices -> the names that prove in-car equipment. */
    private val IN_CAR_NAMES: Map<String, Regex> = mapOf(
        "axon_signal_ble" to Regex("(?i)(vehicle|fleet|outpost)"),
        "watchguard_video" to Regex("(?i)(4re|m500)"),
        "utility_bodyworn_ble" to Regex("(?i)rocket[-_ ]?iot"),
        "digital_ally_video" to Regex("(?i)(vulink|evo[-_ ]?hd|dvm[-_ ]?(250|800))"),
        "safefleet_coban_video" to Regex("(?i)(edge|dvr|wmvars)"),
        "provision_video" to Regex("(?i)icv"),
        "ipro_arbitrator" to Regex("(?i)(icv|mk3|arbitrator)"),
        // Its address blocks and most of its names are shared with portable two-way radios.
        "motorola_solutions_wifi" to Regex("(?i)^moto[-_ ]?patrol")
    )

    /** Names of carried devices, whichever rule matched them (user rules included). */
    private val CARRIED_NAME = Regex(
        "(?i)(body[-_ ]?(worn|cam)|\\bbwc|[-_ ]bwc|taser|sidearm|holster|firstvu|^ab[234][-_]|axon[-_ ]?(body|flex)|" +
            "(moto|watchguard)[-_ ]?(v300|v700|vista|si500|svx)|^apx|^mototrbo|^astro[-_ ]?25|" +
            "getac[-_ ]?bc|^bc-0[34])"
    )

    private class Identifiers(val rule: SignatureRule) {
        val ouis = rule.ouiPrefixes.map(::hex)
        val uuids = rule.bleServiceUuids.map { it.uppercase(Locale.US) }
        val name = rule.ssidOrNameRegex?.let(::Regex)
    }

    private val carriedMakers: List<Identifiers> by lazy {
        DefaultSignatureCatalog.defaultRules.filter { it.id in IN_CAR_NAMES }.map(::Identifiers)
    }

    fun mayBeCarried(observation: RawSignalObservation, rule: SignatureRule): Boolean {
        val name = observation.nameOrSsid.orEmpty().trim()
        if (CARRIED_NAME.containsMatchIn(name)) return true
        // A user's own rule must not be a way around this: judge the radio by the built-in
        // identifiers, whether or not that built-in rule is switched on.
        val makerRule = if (rule.isCustom) carriedMakers.firstOrNull { it.matches(observation, name) }?.rule else rule
        val inCar = IN_CAR_NAMES[makerRule?.id] ?: return false
        return !inCar.containsMatchIn(name)
    }

    private fun Identifiers.matches(o: RawSignalObservation, name: String): Boolean {
        val mac = if (o.isRandomAddress) "" else hex(o.macOrId)
        if (mac.isNotEmpty() && ouis.any { mac.startsWith(it) }) return true
        if (o.source == SignalSource.BLE) {
            if (rule.bleManufacturerIds.any { it in o.manufacturerIds }) return true
            // Observed UUIDs may be in 16-bit form: "FE6B" inside "0000FE6B-0000-...".
            if (o.serviceUuids.any { seen ->
                    val u = seen.trim().uppercase(Locale.US)
                    uuids.any { it == u || (u.length == 4 && it.startsWith("0000$u-")) }
                }
            ) return true
        }
        return name.isNotEmpty() && this.name?.containsMatchIn(name) == true
    }

    private fun hex(raw: String): String = raw.filter { it.isLetterOrDigit() }.uppercase(Locale.US)

    /**
     * Labels for an edition where only in-car equipment can appear under these rules: a card must
     * not say "Body" when a body camera could never have produced it.
     */
    fun inCarLabels(rules: List<SignatureRule>): List<SignatureRule> = rules.map { r ->
        when (r.id) {
            "axon_signal_ble" -> r.copy(label = "Axon In-Car Equipment", spokenLabel = "Axon in-car unit")
            "utility_bodyworn_ble" -> r.copy(label = "Utility In-Car Router", spokenLabel = "Patrol router")
            "digital_ally_video" -> r.copy(label = "Digital Ally In-Car Video")
            else -> r
        }
    }
}

/**
 * Turns carried-device signals into one notice for the driver, "Police activity nearby", that says
 * nothing about who, what, where or how close.
 *
 * Built so it cannot be used to find a person:
 *  - driving speed only: nothing on foot, by bicycle or while parked;
 *  - the notice lasts a fixed time, whether the signal grows, fades or stops;
 *  - no repeat within [REPEAT_DISTANCE_M] of an earlier notice for [REPEAT_MEMORY_MS], so circling
 *    a block to see where it comes back gives nothing. The spots stay in memory and are never saved.
 */
class AreaActivityMonitor {
    private class Notice(val atMs: Long, val lat: Double, val lng: Double)

    private val notices = ArrayDeque<Notice>()
    private var lastSignalMs: Long? = null
    private var showUntilMs = 0L

    /** One carried-device packet. Returns true when a new notice starts now. */
    @Synchronized
    fun onSignal(
        signalMs: Long,
        confidence: ConfidenceLevel,
        speedMph: Float,
        gpsFresh: Boolean,
        lat: Double?,
        lng: Double?,
        nowMs: Long
    ): Boolean {
        if (confidence == ConfidenceLevel.LOW) return false
        if (!gpsFresh || lat == null || lng == null || speedMph < MIN_DRIVING_MPH) {
            lastSignalMs = null
            return false
        }
        // One stray packet is not enough; a repeat of the same cached result does not count twice.
        val previous = lastSignalMs
        if (previous == null || signalMs - previous > CONFIRM_WINDOW_MS) {
            lastSignalMs = signalMs
            return false
        }
        if (signalMs <= previous) return false
        lastSignalMs = signalMs
        if (nowMs < showUntilMs) return false

        while (notices.isNotEmpty() && nowMs - notices.first().atMs > REPEAT_MEMORY_MS) notices.removeFirst()
        if (notices.any { GeoMath.distanceMeters(it.lat, it.lng, lat, lng) < REPEAT_DISTANCE_M }) return false
        notices.addLast(Notice(nowMs, lat, lng))
        showUntilMs = nowMs + SHOW_MS
        return true
    }

    @Synchronized
    fun isShowing(nowMs: Long): Boolean = nowMs < showUntilMs

    /** The test alert: shows the notice without leaving a spot behind. */
    @Synchronized
    fun showTest(nowMs: Long, durationMs: Long) {
        showUntilMs = nowMs + durationMs
    }

    @Synchronized
    fun reset() {
        notices.clear()
        lastSignalMs = null
        showUntilMs = 0L
    }

    companion object {
        const val PHRASE = "Police activity nearby"
        /** Faster than anyone walks or runs. */
        const val MIN_DRIVING_MPH = 15f
        const val CONFIRM_WINDOW_MS = 10_000L
        const val SHOW_MS = 20_000L
        const val REPEAT_DISTANCE_M = 805.0
        const val REPEAT_MEMORY_MS = 30 * 60_000L
    }
}
