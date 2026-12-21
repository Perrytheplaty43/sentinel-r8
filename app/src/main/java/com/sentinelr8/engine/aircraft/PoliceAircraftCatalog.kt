package com.sentinelr8.engine.aircraft

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Reader
import java.util.Locale

/** One known law-enforcement airframe from the bundled catalog. */
data class PoliceAirframe(
    /** Uppercase 6-character ICAO 24-bit address, e.g. "A3323A". */
    val hex: String,
    val registration: String,
    /** ICAO type designator when known (e.g. "C206"). */
    val type: String,
    val operator: String,
    /** Provenance: "plane-alert-db" or "FAA registry". */
    val tag: String
)

/**
 * Offline catalog of US law-enforcement aircraft (assets/police_aircraft.csv), keyed by ICAO hex
 * for O(1) lookups on every ADS-B poll.
 *
 * Data: sdr-enthusiasts/plane-alert-db (ODbL 1.0) plus FAA Releasable Aircraft Registry rows
 * (public domain); see the CSV header for attribution.
 */
class PoliceAircraftCatalog private constructor(private val byHex: HashMap<String, PoliceAirframe>) {

    val size: Int get() = byHex.size

    fun lookup(hex: String?): PoliceAirframe? {
        val key = normalizeHex(hex) ?: return null
        return byHex[key]
    }

    companion object {
        const val ASSET_NAME = "police_aircraft.csv"
        val EMPTY = PoliceAircraftCatalog(HashMap())

        /** "a3323a", "~A3323A" (non-ICAO / TIS-B addresses carry a '~') -> "A3323A"; null when malformed. */
        fun normalizeHex(hex: String?): String? {
            val h = hex?.trim()?.removePrefix("~")?.uppercase(Locale.US) ?: return null
            if (h.length != 6 || h.any { it !in '0'..'9' && it !in 'A'..'F' }) return null
            return h
        }

        /**
         * Parses `hex,registration,type,operator,tag` rows. '#' lines, the header row and malformed
         * rows are skipped. A UTF-8 byte-order mark is ignored, and RFC 4180 double-quoted fields
         * (which Python's csv writer emits for any value holding a comma or a quote) are unquoted,
         * so one such value cannot shift the operator into the type column.
         */
        fun parse(lines: Sequence<String>): PoliceAircraftCatalog {
            val map = HashMap<String, PoliceAirframe>(2048)
            for (raw in lines) {
                val line = raw.removePrefix("\uFEFF").trim()
                if (line.isEmpty() || line.startsWith("#")) continue
                val cols = splitCsvLine(line)
                if (cols.size < 4) continue
                val hex = normalizeHex(cols[0]) ?: continue
                map[hex] = PoliceAirframe(
                    hex = hex,
                    registration = cols[1].trim(),
                    type = cols[2].trim().uppercase(Locale.US),
                    operator = cols[3].trim(),
                    tag = cols.getOrNull(4)?.trim().orEmpty()
                )
            }
            return PoliceAircraftCatalog(map)
        }

        fun parse(reader: Reader): PoliceAircraftCatalog = reader.useLines { parse(it) }

        /** Splits one CSV line; `"a,b"` is one field and `""` inside quotes is a literal quote. */
        fun splitCsvLine(line: String): List<String> {
            if ('"' !in line) return line.split(',')
            val out = ArrayList<String>(6)
            val sb = StringBuilder()
            var inQuotes = false
            var i = 0
            while (i < line.length) {
                val c = line[i]
                when {
                    inQuotes && c == '"' && i + 1 < line.length && line[i + 1] == '"' -> { sb.append('"'); i++ }
                    c == '"' -> inQuotes = !inQuotes
                    c == ',' && !inQuotes -> { out += sb.toString(); sb.setLength(0) }
                    else -> sb.append(c)
                }
                i++
            }
            out += sb.toString()
            return out
        }
    }
}

/**
 * Loads the catalog once, lazily, on an IO thread. [open] supplies the CSV (Android: assets.open).
 * A load failure yields [PoliceAircraftCatalog.EMPTY] and is retried on the next call.
 */
class PoliceAircraftCatalogLoader(private val open: () -> Reader) {
    private val mutex = Mutex()
    @Volatile private var loaded: PoliceAircraftCatalog? = null

    val isLoaded: Boolean get() = loaded != null

    suspend fun get(): PoliceAircraftCatalog {
        loaded?.let { return it }
        return mutex.withLock {
            loaded ?: withContext(Dispatchers.IO) {
                runCatching { PoliceAircraftCatalog.parse(open()) }.getOrNull()
            }?.also { loaded = it } ?: PoliceAircraftCatalog.EMPTY
        }
    }
}

/** How an aircraft was identified as law enforcement. */
enum class AircraftMatchKind(val label: String) {
    /** ICAO hex is in the bundled catalog. */
    HEX_DB("ICAO"),
    /** ADS-B owner/operator or description field names a police agency. */
    OWNER_KEYWORD("OWNER"),
    /** Light aircraft or helicopter flying under a typical LE callsign. */
    CALLSIGN("CALLSIGN")
}

data class AircraftMatch(
    val kind: AircraftMatchKind,
    val operator: String?,
    val registration: String?,
    val type: String?,
    val evidence: String,
    val airframe: PoliceAirframe? = null
)

/** Pure matcher: catalog first, conservative heuristics only for airframes not in it. */
object PoliceAircraftMatcher {
    /** Faster than any police helicopter or patrol plane; slower than airliners on approach. */
    const val HEURISTIC_MAX_GROUND_SPEED_KT = 220.0

    val LE_KEYWORDS = listOf(
        "POLICE", "SHERIFF", "HIGHWAY PATROL", "STATE PATROL", "STATE TROOPER",
        "PUBLIC SAFETY", "LAW ENFORCEMENT", "AIR SUPPORT"
    )
    /**
     * Owners that contain an LE keyword but are not law enforcement, the same exclusions the
     * catalog builder applies: a Louisiana parish "Police Jury" is the parish government (its
     * aircraft are low, slow mosquito sprayers), and campus police do not fly.
     */
    val NOT_LE_KEYWORDS = listOf(
        "POLICE JURY", "MOSQUITO", "FIRE PREVENTION", "FIRE AND RESCUE", "POLICE SCIENCE",
        "PILOTS ASSOC", "AERO SQUADRON", "UNIVERSITY", "COLLEGE"
    )
    val LE_CALLSIGN_PREFIXES = listOf(
        "GUARDIAN", "TROOPER", "PATROL", "FIREBIRD", "CHPA", "WSP", "COPTER", "AIR1", "AIR2"
    )

    /** Light planes and helicopters LE agencies fly (ICAO designators, incl. common aliases). */
    val LIGHT_LE_TYPES = setOf(
        "C172", "C182", "C206", "C208", "C210", "PA32", "PA18", "GA8", "KODI", "PC12",
        "B407", "B206", "B06", "B429", "B505", "B412", "AS50", "AS55", "H125", "EC20", "EC30",
        "EC35", "EC45", "H135", "H145", "UH1", "MD50", "H500", "MD60", "EXPL", "R44", "R66", "S76",
        "A109", "A119", "A139"
    )

    /** Airliners, regional jets and heavies: never police, whatever the callsign. */
    private val AIRLINER_TYPES = setOf(
        "A318", "A319", "A320", "A321", "A19N", "A20N", "A21N", "A332", "A333", "A338", "A339",
        "A343", "A346", "A359", "A35K", "A388", "B712", "B717", "B732", "B733", "B734", "B735",
        "B736", "B737", "B738", "B739", "B37M", "B38M", "B39M", "B3XM", "B744", "B748", "B752",
        "B753", "B762", "B763", "B764", "B772", "B773", "B77L", "B77W", "B778", "B779", "B788",
        "B789", "B78X", "E170", "E175", "E75L", "E75S", "E190", "E195", "E290", "E295", "CRJ1",
        "CRJ2", "CRJ7", "CRJ9", "CRJX", "BCS1", "BCS3", "DH8A", "DH8B", "DH8C", "DH8D", "AT43",
        "AT45", "AT72", "AT75", "AT76", "MD11", "MD82", "MD83", "MD88", "MD90", "DC10", "C17",
        "A400", "A124", "A225", "B190"
    )

    fun isAirlinerType(type: String?): Boolean {
        val t = type?.trim()?.uppercase(Locale.US) ?: return false
        return t in AIRLINER_TYPES
    }

    fun isLightLeType(type: String?): Boolean {
        val t = type?.trim()?.uppercase(Locale.US) ?: return false
        return t in LIGHT_LE_TYPES
    }

    /**
     * Returns the match for [ac], or null. Callers apply the altitude ceiling and `seen` filters
     * first ([AdsbAircraftClient.filterUsable]); the heuristic path re-checks the ceiling itself.
     */
    fun match(ac: AdsbAircraft, catalog: PoliceAircraftCatalog, maxAltitudeFt: Int): AircraftMatch? {
        catalog.lookup(ac.hex)?.let { af ->
            return AircraftMatch(
                kind = AircraftMatchKind.HEX_DB,
                operator = af.operator,
                registration = ac.registration ?: af.registration.ifBlank { null },
                type = ac.type ?: af.type.ifBlank { null },
                evidence = "ICAO ${af.hex} (${af.tag.ifBlank { "catalog" }})",
                airframe = af
            )
        }
        return heuristicMatch(ac, maxAltitudeFt)
    }

    fun heuristicMatch(ac: AdsbAircraft, maxAltitudeFt: Int): AircraftMatch? {
        val alt = ac.altBaroFt
        if (ac.onGround) return null
        if (alt != null && alt > maxAltitudeFt) return null
        if ((ac.groundSpeedKt ?: 0.0) > HEURISTIC_MAX_GROUND_SPEED_KT) return null
        if (isAirlinerType(ac.type)) return null

        val owner = listOfNotNull(ac.ownOp, ac.desc).joinToString(" ").uppercase(Locale.US)
        val notLe = NOT_LE_KEYWORDS.any { owner.contains(it) }
        if (!notLe) LE_KEYWORDS.firstOrNull { owner.contains(it) }?.let { kw ->
            return AircraftMatch(
                kind = AircraftMatchKind.OWNER_KEYWORD,
                operator = ac.ownOp?.trim()?.ifBlank { null },
                registration = ac.registration,
                type = ac.type,
                evidence = "OWNER '$kw'"
            )
        }

        val callsign = ac.callsign?.uppercase(Locale.US) ?: return null
        if (!isLightLeType(ac.type)) return null
        val prefix = LE_CALLSIGN_PREFIXES.firstOrNull { callsign.startsWith(it) } ?: return null
        return AircraftMatch(
            kind = AircraftMatchKind.CALLSIGN,
            operator = null,
            registration = ac.registration,
            type = ac.type,
            evidence = "CALLSIGN $callsign ($prefix)"
        )
    }
}
