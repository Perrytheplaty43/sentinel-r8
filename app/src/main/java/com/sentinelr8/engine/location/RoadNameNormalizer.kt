package com.sentinelr8.engine.location

import java.util.Locale
import kotlin.math.abs

enum class RoadClass { INTERSTATE, US_HIGHWAY, STATE_ROUTE, LOCAL }

/** Result of comparing the car's road with a crowd report's street. */
enum class RoadMatchResult { SAME_ROAD_SAME_DIR, SAME_ROAD_OPPOSITE_DIR, DIFFERENT_ROAD, UNKNOWN }

/**
 * A canonical road name.
 *
 * @property key canonical id, e.g. `I-405`, `US-2`, `SR-520` or `NE 116TH ST`.
 * @property aliases other keys this name may refer to: a bare "Hwy 2" could be US-2 or SR-2.
 * @property direction signed travel direction of a numbered highway (`N`, `S`, `E`, `W`), or null.
 *   Never set for local streets, where a trailing N/NE is a quadrant, not a direction of travel.
 */
data class NormalizedRoad(
    val key: String,
    val roadClass: RoadClass,
    val direction: Char? = null,
    val aliases: Set<String> = emptySet()
) {
    val isHighway: Boolean get() = roadClass != RoadClass.LOCAL
    val allKeys: Set<String> get() = aliases + key
}

/**
 * Canonicalizes US road names so Android Geocoder strings ("Interstate 405", "Northeast 116th
 * Street") match SABRE/Waze street strings ("I-405 N", "NE 116th St"). Pure Kotlin.
 */
object RoadNameNormalizer {

    /** Car heading within this many degrees of a highway's signed direction: same direction. */
    const val SAME_DIR_TOLERANCE_DEG = 65.0
    /** At or above this speed the car is assumed to be able to be on a freeway (see [compareRoads]). */
    const val FREEWAY_SPEED_MPH = 45f

    private val DIRECTION_TOKENS: Map<String, Char> = mapOf(
        "N" to 'N', "NB" to 'N', "NORTH" to 'N', "NORTHBOUND" to 'N',
        "S" to 'S', "SB" to 'S', "SOUTH" to 'S', "SOUTHBOUND" to 'S',
        "E" to 'E', "EB" to 'E', "EAST" to 'E', "EASTBOUND" to 'E',
        "W" to 'W', "WB" to 'W', "WEST" to 'W', "WESTBOUND" to 'W'
    )

    /** Leading words that only say which carriageway ("Northbound I-405"). */
    private val BOUND_PREFIXES: Map<String, Char> = mapOf(
        "NB" to 'N', "NORTHBOUND" to 'N', "SB" to 'S', "SOUTHBOUND" to 'S',
        "EB" to 'E', "EASTBOUND" to 'E', "WB" to 'W', "WESTBOUND" to 'W'
    )

    private val STREET_SUFFIXES: Map<String, String> = mapOf(
        "STREET" to "ST", "STR" to "ST",
        "AVENUE" to "AVE", "AV" to "AVE", "AVEN" to "AVE",
        "ROAD" to "RD",
        "BOULEVARD" to "BLVD", "BLVRD" to "BLVD",
        "DRIVE" to "DR", "DRV" to "DR",
        "PARKWAY" to "PKWY", "PKY" to "PKWY", "PARKWY" to "PKWY",
        "LANE" to "LN",
        "WAY" to "WAY",
        "PLACE" to "PL",
        "COURT" to "CT",
        "CIRCLE" to "CIR",
        "TERRACE" to "TER",
        "HIGHWAY" to "HWY",
        "FREEWAY" to "FWY",
        "EXPRESSWAY" to "EXPY", "EXPWY" to "EXPY", "EXPRESSWY" to "EXPY",
        "FRWY" to "FWY",
        "ROUTE" to "RTE",
        "TRAIL" to "TRL",
        "TURNPIKE" to "TPKE", "TPK" to "TPKE",
        "SQUARE" to "SQ",
        "PLAZA" to "PLZ",
        "CROSSING" to "XING",
        "CAUSEWAY" to "CSWY",
        "ALLEY" to "ALY",
        "CRESCENT" to "CRES",
        "BYPASS" to "BYP",
        "EXTENSION" to "EXT",
        "CENTER" to "CTR",
        "HEIGHTS" to "HTS"
    )

    /** Name words that are abbreviated inconsistently ("Saint Johns Rd" = "St Johns Rd"); never the last word. */
    private val NAME_WORDS: Map<String, String> = mapOf("SAINT" to "ST", "MOUNT" to "MT", "FORT" to "FT")

    /** Spelled-out ordinals ("First Ave" = "1st Ave"). */
    private val ORDINAL_WORDS: Map<String, String> = mapOf(
        "FIRST" to "1ST", "SECOND" to "2ND", "THIRD" to "3RD", "FOURTH" to "4TH", "FIFTH" to "5TH",
        "SIXTH" to "6TH", "SEVENTH" to "7TH", "EIGHTH" to "8TH", "NINTH" to "9TH", "TENTH" to "10TH",
        "ELEVENTH" to "11TH", "TWELFTH" to "12TH"
    )

    private val QUADRANT_ABBREVS: Set<String> = setOf("N", "S", "E", "W", "NE", "NW", "SE", "SW")

    /** Canonical street types, for telling "Main" (type missing) from "Main Ave" (another road). */
    private val STREET_TYPES: Set<String> = STREET_SUFFIXES.values.toSet() - "RTE"

    private val QUADRANTS: Map<String, String> = mapOf(
        "NORTHEAST" to "NE", "NORTHWEST" to "NW", "SOUTHEAST" to "SE", "SOUTHWEST" to "SW",
        "NORTH" to "N", "SOUTH" to "S", "EAST" to "E", "WEST" to "W"
    )

    /**
     * State route prefixes (postal code or name): all canonicalize to SR-n. Nebraska's postal code
     * is left out on purpose: "NE 8 St" is a Seattle-style quadrant street, not Nebraska 8.
     */
    private const val WESTERN_STATES =
        "WA|WASHINGTON|OR|OREGON|CA|CALIF|CALIFORNIA|ID|IDAHO|NV|NEVADA|AZ|ARIZONA|UT|UTAH|MT|MONTANA|WY|WYOMING|" +
            "AK|ALASKA|AL|ALABAMA|AR|ARKANSAS|CO|COLORADO|CT|CONNECTICUT|DE|DELAWARE|DC|FL|FLORIDA|GA|GEORGIA|" +
            "HI|HAWAII|IA|IOWA|IL|ILLINOIS|IN|INDIANA|KS|KANSAS|KY|KENTUCKY|LA|LOUISIANA|MA|MASSACHUSETTS|" +
            "MD|MARYLAND|ME|MAINE|MI|MICHIGAN|MN|MINNESOTA|MO|MISSOURI|MS|MISSISSIPPI|NC|NORTH\\s+CAROLINA|" +
            "ND|NORTH\\s+DAKOTA|NEBRASKA|NH|NEW\\s+HAMPSHIRE|NJ|NEW\\s+JERSEY|NM|NEW\\s+MEXICO|NY|NEW\\s+YORK|" +
            "OH|OHIO|OK|OKLAHOMA|PA|PENNSYLVANIA|RI|RHODE\\s+ISLAND|SC|SOUTH\\s+CAROLINA|SD|SOUTH\\s+DAKOTA|" +
            "TN|TENNESSEE|TX|TEXAS|VA|VIRGINIA|VT|VERMONT|WI|WISCONSIN|WV|WEST\\s+VIRGINIA"

    // Number with an optional attached letter ("I-405N", "SR-14B") and the rest of the name.
    private const val NUM = """0*(\d{1,4})([A-Z])?(?:\s+(.*))?"""

    private val INTERSTATE = Regex("""^(?:INTERSTATE(?:\s+(?:HIGHWAY|HWY|ROUTE|RTE))?|I)\s*-?\s*$NUM$""")
    private val US_HIGHWAY = Regex("""^(?:US|U\s+S|UNITED\s+STATES)\s*(?:HIGHWAY|HWY|ROUTE|RTE|RT)?\s*-?\s*$NUM$""")
    private val STATE_ROUTE = Regex(
        """^(?:(?:$WESTERN_STATES)\s+)?(?:STATE\s+(?:ROUTE|HIGHWAY|HWY|RTE|RT|ROAD|RD)|SR|SH)\s*-?\s*$NUM$"""
    )
    private val STATE_PREFIX_ROUTE = Regex("""^(?:$WESTERN_STATES)\s*-?\s*(?:HIGHWAY|HWY|ROUTE|RTE)?\s*-?\s*$NUM$""")
    private val GENERIC_HIGHWAY = Regex("""^(?:HIGHWAY|HWY|ROUTE|RTE|RT)\s*-?\s*$NUM$""")
    private val EXIT_PREFIX = Regex("""^EXIT\s+\w+\s*:\s*""")
    private val APOSTROPHES = Regex("""['\u2019`]""")
    private val NON_NAME_CHARS = Regex("""[^A-Z0-9\s:-]""")
    private val WHITESPACE = Regex("""\s+""")
    private val NUMBER_ORDINAL = Regex("""^(\d+)(?:ST|ND|RD|TH)$""")

    /** Null for blank input. A string can hold several names ("I-5 N / US-101 N"): see [normalizeAll]. */
    fun normalize(raw: String?): NormalizedRoad? = normalizeAll(raw).firstOrNull()

    /** Every road named in [raw], split on `/` and `;` (concurrent routes). */
    fun normalizeAll(raw: String?): List<NormalizedRoad> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split('/', ';').mapNotNull { normalizeSingle(it) }
    }

    private fun normalizeSingle(part: String): NormalizedRoad? {
        var s = part.uppercase(Locale.US)
            .replace(".", "")
            // "O'Brien Dr" = "OBrien Dr", not "O Brien Dr".
            .replace(APOSTROPHES, "")
            .replace(NON_NAME_CHARS, " ")
            .replace(WHITESPACE, " ")
            .trim()
        s = s.replace(EXIT_PREFIX, "").removePrefix("TO ").trim()
        if (s.isEmpty() || s == "-") return null

        parseHighway(s)?.let { return it }
        // "Northbound I-405", "SB SR 167".
        val first = s.substringBefore(' ')
        val bound = BOUND_PREFIXES[first]
        if (bound != null && s.length > first.length) {
            parseHighway(s.substring(first.length + 1))?.let { hw ->
                return hw.copy(direction = hw.direction ?: bound)
            }
        }
        return normalizeLocal(s)
    }

    private fun parseHighway(s: String): NormalizedRoad? {
        INTERSTATE.matchEntire(s)?.let { return highway(RoadClass.INTERSTATE, "I", it) }
        US_HIGHWAY.matchEntire(s)?.let { return highway(RoadClass.US_HIGHWAY, "US", it) }
        STATE_ROUTE.matchEntire(s)?.let { return highway(RoadClass.STATE_ROUTE, "SR", it) }
        STATE_PREFIX_ROUTE.matchEntire(s)?.let { return highway(RoadClass.STATE_ROUTE, "SR", it) }
        GENERIC_HIGHWAY.matchEntire(s)?.let { m ->
            // A bare "Hwy 2" may be US-2 or SR-2: keep both so either spelling matches.
            val road = highway(RoadClass.STATE_ROUTE, "SR", m) ?: return null
            return road.copy(aliases = setOf("US-${m.groupValues[1].toInt()}"))
        }
        return null
    }

    private fun highway(roadClass: RoadClass, prefix: String, m: MatchResult): NormalizedRoad? {
        val number = m.groupValues[1].toIntOrNull() ?: return null
        val attached = m.groupValues[2].firstOrNull()
        val rest = m.groupValues[3].trim()
        val trailing = rest.substringBefore(' ').takeIf { it.isNotEmpty() }?.let { DIRECTION_TOKENS[it] }
        val attachedDir = attached?.takeIf { it in "NSEW" }
        // An attached non-direction letter is part of the route ("SR-14B"); a direction letter is not.
        val suffix = if (attached != null && attachedDir == null) attached.toString() else ""
        return NormalizedRoad(
            key = "$prefix-$number$suffix",
            roadClass = roadClass,
            direction = trailing ?: attachedDir
        )
    }

    private fun normalizeLocal(s: String): NormalizedRoad? {
        val tokens = s.replace("-", " ").replace(":", " ").split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null
        val mapped = tokens.mapIndexed { i, t ->
            QUADRANTS[t]
                ?: ORDINAL_WORDS[t]
                ?: (if (i < tokens.size - 1) NAME_WORDS[t] else null)
                // A lone word ("Way", "Drive") is a name, not a suffix.
                ?: if (tokens.size > 1 && i > 0) STREET_SUFFIXES[t] ?: t else t
        }
        return NormalizedRoad(key = mapped.joinToString(" "), roadClass = RoadClass.LOCAL)
    }

    /**
     * Two local names that differ only in a quadrant ("N Main St" / "Main St", "N 45th St" /
     * "NE 45th St", "Aurora Ave N" / "N Aurora Ave"), an ordinal ending ("116 St" / "116th St") or a
     * missing street type ("Main" / "Main St") may well be the same street, but are not known to
     * be: [compareRoads] calls them UNKNOWN rather than DIFFERENT_ROAD, so they are never muted on
     * the name alone. Different types ("Main St" / "Main Ave") or numbers ("1st" / "11th") still
     * differ.
     */
    private fun looselySameLocal(a: NormalizedRoad, b: NormalizedRoad): Boolean {
        if (a.roadClass != RoadClass.LOCAL || b.roadClass != RoadClass.LOCAL) return false
        val ta = looseTokens(a.key)
        val tb = looseTokens(b.key)
        if (ta.isEmpty() || tb.isEmpty()) return false
        if (ta == tb) return true
        val aTyped = ta.size > 1 && ta.last() in STREET_TYPES
        val bTyped = tb.size > 1 && tb.last() in STREET_TYPES
        if (aTyped == bTyped) return false
        return (if (aTyped) ta.dropLast(1) else ta) == (if (bTyped) tb.dropLast(1) else tb)
    }

    private fun looseTokens(key: String): List<String> {
        val all = key.split(' ').filter { it.isNotEmpty() }
        val t = all.toMutableList()
        while (t.size > 1 && t.first() in QUADRANT_ABBREVS) t.removeAt(0)
        while (t.size > 1 && t.last() in QUADRANT_ABBREVS) t.removeAt(t.lastIndex)
        // A letter that is the street's name ("N St", "E St" in lettered grids) is kept.
        val core = if (t.all { it in STREET_TYPES }) all else t
        return core.map { NUMBER_ORDINAL.matchEntire(it)?.groupValues?.get(1) ?: it }
    }

    /**
     * Compares the car's road with a report's street.
     *
     * - Either name missing or unreadable: [RoadMatchResult.UNKNOWN].
     * - A numbered US/state route against a local name: UNKNOWN, since many state routes carry a
     *   local name too (SR-99 is "Aurora Ave N", SR-522 is "Lake City Way"). Interstates are
     *   limited-access, so an interstate against a local street is [RoadMatchResult.DIFFERENT_ROAD].
     * - Same road: if the report carries a signed direction ("I-405 S") and the heading is valid,
     *   a car heading within [SAME_DIR_TOLERANCE_DEG] of the opposite direction (north, for "S")
     *   is [RoadMatchResult.SAME_ROAD_OPPOSITE_DIR]. Between the two tolerances (a "north" freeway
     *   running east around a curve) it stays SAME_ROAD_SAME_DIR so nothing is muted on a guess.
     */
    fun compareRoads(
        currentRoad: String?,
        alertStreet: String?,
        vehicleHeadingDeg: Float,
        headingValid: Boolean,
        /**
         * Our speed. At freeway speed a local street name for the car's road is more likely the
         * geocoder picking an overpass than the truth, so a local road vs an interstate report is
         * UNKNOWN (geometry decides) instead of DIFFERENT_ROAD (muted).
         */
        speedMph: Float = 0f
    ): RoadMatchResult {
        val current = normalizeAll(currentRoad)
        val alert = normalizeAll(alertStreet)
        if (current.isEmpty() || alert.isEmpty()) return RoadMatchResult.UNKNOWN

        var match: Pair<NormalizedRoad, NormalizedRoad>? = null
        loop@ for (c in current) for (a in alert) {
            if (c.allKeys.any { it in a.allKeys }) {
                match = c to a
                break@loop
            }
        }
        if (match == null) {
            val ambiguous = current.any { it.roadClass == RoadClass.US_HIGHWAY || it.roadClass == RoadClass.STATE_ROUTE } &&
                alert.all { it.roadClass == RoadClass.LOCAL } ||
                alert.any { it.roadClass == RoadClass.US_HIGHWAY || it.roadClass == RoadClass.STATE_ROUTE } &&
                current.all { it.roadClass == RoadClass.LOCAL }
            val freewayGuess = speedMph >= FREEWAY_SPEED_MPH &&
                current.all { it.roadClass == RoadClass.LOCAL } &&
                alert.any { it.roadClass == RoadClass.INTERSTATE }
            val looselySame = current.any { c -> alert.any { a -> looselySameLocal(c, a) } }
            return if (ambiguous || freewayGuess || looselySame) RoadMatchResult.UNKNOWN else RoadMatchResult.DIFFERENT_ROAD
        }

        val (c, a) = match
        val alertDir = a.direction ?: return RoadMatchResult.SAME_ROAD_SAME_DIR
        val currentDir = c.direction
        if (currentDir != null) {
            if (currentDir == alertDir) return RoadMatchResult.SAME_ROAD_SAME_DIR
            if (currentDir == opposite(alertDir)) return RoadMatchResult.SAME_ROAD_OPPOSITE_DIR
        }
        if (!headingValid) return RoadMatchResult.SAME_ROAD_SAME_DIR
        val diff = angularDifference(vehicleHeadingDeg.toDouble(), compassOf(alertDir))
        return if (diff >= 180.0 - SAME_DIR_TOLERANCE_DEG) {
            RoadMatchResult.SAME_ROAD_OPPOSITE_DIR
        } else {
            RoadMatchResult.SAME_ROAD_SAME_DIR
        }
    }

    /** Smallest angle between two compass headings, in [0, 180]. */
    fun angularDifference(a: Double, b: Double): Double {
        val d = abs(((a - b) % 360.0 + 360.0) % 360.0)
        return if (d > 180.0) 360.0 - d else d
    }

    private fun compassOf(dir: Char): Double = when (dir) {
        'N' -> 0.0
        'E' -> 90.0
        'S' -> 180.0
        else -> 270.0
    }

    private fun opposite(dir: Char): Char = when (dir) {
        'N' -> 'S'
        'S' -> 'N'
        'E' -> 'W'
        else -> 'E'
    }
}
