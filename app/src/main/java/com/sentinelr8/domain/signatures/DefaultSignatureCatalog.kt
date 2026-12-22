package com.sentinelr8.domain.signatures

import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.MatchEvidence
import com.sentinelr8.domain.model.RawSignalObservation
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.SignatureRule
import com.sentinelr8.domain.model.ThreatCategory
import java.util.Locale

/**
 * Built-in signature catalog.
 *
 * Identifier provenance (checked against the IEEE MA-L / MA-M / MA-S registry via the Wireshark
 * `manuf` mirror and the Bluetooth SIG assigned-numbers YAML, Dec 2026):
 *  - 00:25:DF Axon Enterprise; BT company 0x034D TASER International; UUIDs FE6B/FE6C TASER, FC81 Axon.
 *  - 00:1D:96 WatchGuard Video (NOT WatchGuard Technologies 00:01:21 / 00:90:7F).
 *  - 1C:82:59:D Applied Concepts (Stalker), 58:E8:76:C Kustom Signals, 08:3C:03:0 Federal Signal SSG.
 *  - 00:22:AF + E4:1E:0A:B Safety Vision (Safe Fleet). 00:1B:C5:0B:4 is "Coban Srl", not Coban
 *    Technologies, so it was removed.
 *  - BT company 0x09C8 is "XUNTONG", a generic module vendor: kept only as a LOW "possible Flock
 *    battery" hint because consumer gadgets with the same module will match it.
 *  - All Motorola Solutions, Cradlepoint, Sierra/AirLink, Peplink, Digi, Genetec (0C:BF:15, 00:BF:15,
 *    00:50:C2:BE:7), Elsag, Flock, Verkada, Utility, Digital Ally, Pro-Vision, i-PRO prefixes verified.
 *
 * Name/SSID regexes are anchored or delimiter-bounded on purpose; name-only matches are also
 * downgraded one confidence level by [SignatureMatcher] for built-in rules.
 */
object DefaultSignatureCatalog {

    val defaultRules: List<SignatureRule> = listOf(
        // ==================== MOBILE PATROL BLE & DUAL-RADIO VIDEO / RADAR ====================
        SignatureRule(
            id = "axon_signal_ble",
            label = "Axon Signal / Body / Fleet",
            vendor = "Axon Enterprise",
            category = ThreatCategory.MOBILE_PATROL_BLE,
            baseConfidence = ConfidenceLevel.HIGH,
            ouiPrefixes = listOf("00:25:DF"),
            // Axon's own office / lab APs ("Axon_Guest", "Axon_Corp", "Axon_Open", "Axon_Dev",
            // "Axon_VR_Test1") were matched by name on a non-Axon OUI (48:00:20, also car-wash
            // APs) on the Dec 21 2026 drive; real Axon units were 00:25:DF with hidden SSIDs. The
            // OUI / UUID / company-ID evidence is unaffected. Short words must end there, so e.g.
            // "Axon-Device" or "Axon_Openview" are not excluded.
            ssidOrNameRegex = "(?i)(^axon(?![-_ ]?(guest|corp|office|wi-?fi|test|(open|dev|vr|iot|lab)(?![a-z])))([-_ ]|$|[0-9]|body|signal|fleet|flex)|^ab[234][-_](?=[0-9a-z]*[0-9])[0-9a-z]{6,}|^signal[-_ ]?(sidearm|vehicle|perf|unit)\\b|^taser[-_ ]?(7|10|x2|x26)\\b|axon[-_ ]?outpost|bwcdevice)",
            bleServiceUuids = listOf(
                "0000FE6B-0000-1000-8000-00805F9B34FB",
                "0000FE6C-0000-1000-8000-00805F9B34FB",
                "0000FC81-0000-1000-8000-00805F9B34FB"
            ),
            bleManufacturerIds = listOf(0x034D),
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI),
            spokenLabel = "Axon signal"
        ),
        SignatureRule(
            id = "watchguard_video",
            label = "WatchGuard / Motorola Video",
            vendor = "Motorola Solutions / WatchGuard",
            category = ThreatCategory.MOBILE_PATROL_BLE,
            baseConfidence = ConfidenceLevel.HIGH,
            ouiPrefixes = listOf("00:1D:96"),
            ssidOrNameRegex = "(?i)(watchguard[-_ ]?(4re|v300|v700|vista)\\b|^moto[-_ ]?(v300|v700|m500|si500|svx)\\b|^apx[-_ ]?[0-9]{3,4}\\b)",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI),
            spokenLabel = "Patrol video"
        ),
        SignatureRule(
            id = "radar_lightbar_ble",
            label = "Radar / Lightbar Controller",
            vendor = "Stalker / Kustom / Whelen / FedSig",
            category = ThreatCategory.MOBILE_PATROL_BLE,
            baseConfidence = ConfidenceLevel.HIGH,
            ouiPrefixes = listOf("1C:82:59:D", "58:E8:76:C", "08:3C:03:0"),
            ssidOrNameRegex = "(?i)(whelen|cencom|^core[-_ ]?wc|fedsig|pathfinder[-_ ]?fs|soundoff[-_ ]?(signal|bluprint|mpower)|blueprint[-_ ]?so|mpower[-_ ]?so|stalker[-_ ]?(dsr|2x|patrol)|kustom[-_ ]?signals)",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI),
            spokenLabel = "Radar controller"
        ),
        SignatureRule(
            id = "utility_bodyworn_ble",
            label = "Utility BodyWorn / RocketIoT",
            vendor = "Utility Associates",
            category = ThreatCategory.MOBILE_PATROL_BLE,
            baseConfidence = ConfidenceLevel.HIGH,
            ouiPrefixes = listOf("00:16:ED"),
            ssidOrNameRegex = "(?i)(bodyworn|rocket[-_ ]?iot|utility[-_ ]?bw)",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI),
            spokenLabel = "Body camera"
        ),
        SignatureRule(
            id = "digital_ally_video",
            label = "Digital Ally In-Car / Body Video",
            vendor = "Digital Ally",
            category = ThreatCategory.MOBILE_PATROL_BLE,
            baseConfidence = ConfidenceLevel.HIGH,
            ouiPrefixes = listOf("00:23:BD"),
            ssidOrNameRegex = "(?i)(digital[-_ ]?ally|firstvu|vulink|^evo[-_ ]?hd[-_ ]?[0-9]{3,}|dvm[-_ ]?(250|800)\\b)",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI),
            spokenLabel = "Patrol video"
        ),
        SignatureRule(
            id = "safefleet_coban_video",
            label = "Safe Fleet / Safety Vision / Coban Video",
            vendor = "Safe Fleet",
            category = ThreatCategory.MOBILE_PATROL_BLE,
            baseConfidence = ConfidenceLevel.MEDIUM,
            ouiPrefixes = listOf("00:22:AF", "E4:1E:0A:B"),
            ssidOrNameRegex = "(?i)(coban[-_ ]?(edge|focus|dvr|bwc|[0-9]{2,})|safe[-_ ]?fleet|wmvars|^focus[-_ ]?h[0-9][-_ ]?(dvr|cam|[0-9a-f]{4,})|smart[-_ ]?reach[-_ ]?(bwc|cam))",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI),
            spokenLabel = "Patrol video"
        ),
        SignatureRule(
            id = "provision_video",
            label = "Pro-Vision Patrol Video",
            vendor = "Pro-Vision",
            category = ThreatCategory.MOBILE_PATROL_BLE,
            baseConfidence = ConfidenceLevel.MEDIUM,
            ouiPrefixes = listOf("9C:83:BF"),
            ssidOrNameRegex = "(?i)\\bpro[-_ ]?vision[-_ ]?(bw|icv)([-_ ]?[0-9a-z]*)?$",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI),
            spokenLabel = "Patrol video"
        ),
        SignatureRule(
            id = "ipro_arbitrator",
            label = "i-PRO / Panasonic Arbitrator",
            vendor = "i-PRO",
            category = ThreatCategory.MOBILE_PATROL_BLE,
            baseConfidence = ConfidenceLevel.MEDIUM,
            ouiPrefixes = listOf("D4:2D:C5"),
            ssidOrNameRegex = "(?i)(arbitrator|\\bi-?pro[-_ ]?(bwc|icv|mk3))",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI),
            spokenLabel = "Patrol video"
        ),

        // ==================== MOBILE PATROL ROUTERS & MDTs ====================
        SignatureRule(
            id = "patrol_fleet_wifi_ssid",
            label = "Patrol / Fleet In-Car Wi-Fi",
            vendor = "Fleet Patrol",
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            baseConfidence = ConfidenceLevel.HIGH,
            ssidOrNameRegex = "(?i)((^|[-_ ])(axon[-_ ]?fleet|bodyworn|patrol[-_ ]?wifi|cruiser[-_ ]?wifi|squad[-_ ]?wifi)|(^|[-_ ])mdt[-_ ]?[0-9]{2,}|watchguard[-_ ]?(4re|vista))",
            allowedSources = setOf(SignalSource.WIFI),
            spokenLabel = "Patrol Wi-Fi"
        ),
        SignatureRule(
            id = "motorola_solutions_wifi",
            label = "Motorola Solutions Patrol Wi-Fi",
            vendor = "Motorola Solutions",
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            baseConfidence = ConfidenceLevel.MEDIUM,
            ouiPrefixes = listOf(
                "00:04:7D",
                "00:18:85",
                "00:1F:92",
                "4C:CC:34",
                "10:74:6F",
                "B8:E2:8C",
                "9C:86:2B"
            ),
            ssidOrNameRegex = "(?i)^(moto[-_ ]?patrol|apx[-_ ]?wifi|mototrbo|astro[-_ ]?25)",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI),
            spokenLabel = "Motorola radio"
        ),
        SignatureRule(
            id = "cradlepoint_router",
            label = "Cradlepoint Mobile Router",
            vendor = "Ericsson / Cradlepoint",
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            baseConfidence = ConfidenceLevel.MEDIUM,
            ouiPrefixes = listOf("00:30:44", "00:E0:1C"),
            // Cradlepoint default SSIDs are "<model>-<last 3 MAC hex>", e.g. IBR900-a1b, R1900-5G-c3d,
            // and the 5 GHz radio appends "-5g" (e.g. "R920-a1b-5g"). IBR1100 / IBR1150 are the
            // older COR in-vehicle routers still fitted to many patrol cars.
            ssidOrNameRegex = "(?i)^(cradlepoint.*|cp[-_][0-9a-f]{4,}|(ibr[69][0-9]{2}[a-z]?|ibr11[05]0[a-z]?|ibr1700[a-z]?|r[0-9]{3,4}|s700|aer[0-9]{4}|cba[0-9]{3,4})(-[0-9a-z]+)*-[0-9a-f]{3}(-5g)?)$",
            allowedSources = setOf(SignalSource.WIFI),
            spokenLabel = "Patrol router"
        ),
        SignatureRule(
            id = "sierra_airlink_router",
            label = "Sierra Wireless AirLink Router",
            vendor = "Sierra Wireless / Semtech",
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            baseConfidence = ConfidenceLevel.MEDIUM,
            ouiPrefixes = listOf(
                "00:14:3E",
                "00:A0:D5",
                "28:A3:31",
                "50:13:9D",
                "64:CE:6E",
                "84:DB:2F",
                "CC:93:4A"
            ),
            ssidOrNameRegex = "(?i)^(airlink[-_ ]?(gx|mp|rv|es|ls|raven)[0-9]*|sierra[-_ ]?(gx|mp|rv|xr|mg|lx)[0-9]*|mp70|mg90|xr80|xr90|rv5[05]|lx[46]0)([-_ ].*)?$",
            allowedSources = setOf(SignalSource.WIFI),
            spokenLabel = "Patrol router"
        ),
        SignatureRule(
            id = "peplink_router",
            label = "Peplink Mobile Router",
            vendor = "Peplink",
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            baseConfidence = ConfidenceLevel.MEDIUM,
            ouiPrefixes = listOf("00:11:6E", "10:56:CA", "D4:13:F8", "6C:A3:D3"),
            ssidOrNameRegex = "(?i)^(peplink|pepwave)([-_ ].*)?$",
            allowedSources = setOf(SignalSource.WIFI),
            spokenLabel = "Patrol router"
        ),
        SignatureRule(
            id = "digi_router",
            label = "Digi International Mobile Router",
            vendor = "Digi International",
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            baseConfidence = ConfidenceLevel.LOW,
            ouiPrefixes = listOf("00:40:9D"),
            ssidOrNameRegex = "(?i)^digi[-_ ]?(tx54|tx64|wr44|ix[1234]0)",
            allowedSources = setOf(SignalSource.WIFI),
            spokenLabel = "Mobile router"
        ),
        SignatureRule(
            id = "panasonic_toughbook_mdt",
            label = "Panasonic Toughbook MDT",
            vendor = "Panasonic",
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            baseConfidence = ConfidenceLevel.LOW,
            ssidOrNameRegex = "(?i)^toughbook([-_ ].*)?$",
            allowedSources = setOf(SignalSource.WIFI),
            spokenLabel = "Patrol laptop"
        ),
        SignatureRule(
            id = "getac_mdt",
            label = "Getac Patrol MDT / Video",
            vendor = "Getac",
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            baseConfidence = ConfidenceLevel.LOW,
            ssidOrNameRegex = "(?i)^(getac[-_ ]?(mdt|patrol|veretos|bc|vr)|veretos[-_ ]|vr-x20|bc-0[34][-_][0-9a-z]{4,})",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI),
            spokenLabel = "Patrol laptop"
        ),

        // ==================== FIXED ALPR / SURVEILLANCE ====================
        SignatureRule(
            id = "flock_safety_alpr",
            label = "Flock Safety ALPR",
            vendor = "Flock Safety",
            category = ThreatCategory.FIXED_ALPR,
            baseConfidence = ConfidenceLevel.HIGH,
            ouiPrefixes = listOf("B4:1E:52"),
            ssidOrNameRegex = "(?i)(^flock[-_ ][0-9a-z]{4,}|flock[-_ ]?safety|^fs[-_ ]?ext[-_ ]?battery|^fs-[0-9a-f]{6,}$|^penguin[-_ ]?[0-9a-f]{6,}$)",
            bleServiceUuids = listOf("E8CCBB38-9532-46A8-9FE5-1814DF172E6F"),
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI),
            spokenLabel = "Flock camera"
        ),
        SignatureRule(
            id = "flock_battery_ble",
            label = "Possible Flock Ext Battery (XUNTONG module)",
            vendor = "Flock Safety?",
            category = ThreatCategory.FIXED_ALPR,
            baseConfidence = ConfidenceLevel.LOW,
            bleManufacturerIds = listOf(0x09C8),
            allowedSources = setOf(SignalSource.BLE),
            spokenLabel = "Possible Flock battery"
        ),
        SignatureRule(
            id = "genetec_autovu_alpr",
            label = "Genetec AutoVu / SharpV ALPR",
            vendor = "Genetec",
            category = ThreatCategory.FIXED_ALPR,
            baseConfidence = ConfidenceLevel.MEDIUM,
            ouiPrefixes = listOf("0C:BF:15", "00:BF:15", "00:50:C2:BE:7"),
            ssidOrNameRegex = "(?i)(autovu|genetec[-_ ]?(lpr|sharp)|^sharpv)",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI),
            spokenLabel = "ALPR camera"
        ),
        SignatureRule(
            id = "vigilant_motorola_alpr",
            label = "Vigilant / Motorola ALPR",
            vendor = "Vigilant Solutions",
            category = ThreatCategory.FIXED_ALPR,
            baseConfidence = ConfidenceLevel.HIGH,
            ssidOrNameRegex = "(?i)(^vigilant[-_ ]?(lpr|alpr|ls|cam|solutions)|(^|[-_ ])alpr([-_ 0-9]|$)|(^|[-_ ])lpr[-_ ]?[0-9]{2,}|reaper[-_ ]?alpr|car[-_ ]?detector|\\bl[56][mq][-_ ]?alpr)",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI),
            spokenLabel = "ALPR camera"
        ),
        SignatureRule(
            id = "leonardo_elsag_alpr",
            label = "Leonardo ELSAG ALPR",
            vendor = "Leonardo ELSAG",
            category = ThreatCategory.FIXED_ALPR,
            baseConfidence = ConfidenceLevel.HIGH,
            ouiPrefixes = listOf("00:40:DE"),
            ssidOrNameRegex = "(?i)(elsag|mph[-_ ]?900|leonardo[-_ ]?lpr)",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI),
            spokenLabel = "ALPR camera"
        ),
        SignatureRule(
            id = "verkada_surveillance",
            label = "Verkada Surveillance Node",
            vendor = "Verkada",
            category = ThreatCategory.FIXED_ALPR,
            // Common in retail/office buildings: LOW so it never voices under Quiet Ride or self-boosts.
            baseConfidence = ConfidenceLevel.LOW,
            ouiPrefixes = listOf("E0:A7:00"),
            ssidOrNameRegex = "(?i)^verkada([-_ ].*)?$",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI),
            spokenLabel = "Surveillance camera"
        )
    )

    val defaultRuleIds: Set<String> = defaultRules.map { it.id }.toSet()
}

/** Result of matching one observation: the winning rule plus what evidence matched. */
data class MatchResult(
    val rule: SignatureRule,
    val evidence: MatchEvidence,
    val evidenceLabel: String,
    /** Rule confidence after the name-only downgrade (built-in rules only). */
    val effectiveConfidence: ConfidenceLevel,
    /**
     * Shown on the HUD but never voiced or made the top alert: a generic fleet / fire / EMS router
     * identified by its SSID (see [CivilianSsidFilter.classify]). [rule] then carries a fleet label.
     */
    val hudOnly: Boolean = false
)

object SignatureMatcher {

    private class CompiledRule(
        val rule: SignatureRule,
        /** Normalized hex prefix -> original display form. */
        val ouis: List<Pair<String, String>>,
        val uuids: List<String>,
        val regex: Regex?
    )

    private const val CACHE_SIZE = 4096
    private val lock = Any()
    private var compiledFor: List<SignatureRule>? = null
    private var compiled: List<CompiledRule> = emptyList()

    private class ResultCache : LinkedHashMap<String, Any>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Any>?): Boolean =
            size > CACHE_SIZE
    }

    /**
     * Match results, one cache per "not police" SSID set. The set is part of the key: callers
     * with different sets (the fusion engine with the driver's list, a diagnostic caller with none)
     * used to share one cache that was cleared whenever the set changed, so on every packet.
     */
    private val resultCaches = object : LinkedHashMap<Set<String>, ResultCache>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Set<String>, ResultCache>?): Boolean =
            size > MAX_CIVILIAN_SETS
    }
    private const val MAX_CIVILIAN_SETS = 2
    private val NO_MATCH = Any()

    /** Test hook: how many times a result had to be computed instead of read from the cache. */
    @Volatile
    internal var cacheMisses: Long = 0L
        private set

    fun isSourceCompatible(source: SignalSource, category: ThreatCategory): Boolean {
        if (source == SignalSource.CROWD || source == SignalSource.LOCAL_MAP || source == SignalSource.UNIDEN_R8 ||
            source == SignalSource.ADSB
        ) {
            return false
        }
        if (category == ThreatCategory.CROWD_POLICE || category == ThreatCategory.RADAR_BAND ||
            category == ThreatCategory.POLICE_AIRCRAFT
        ) {
            return false
        }
        return true
    }

    /** Drops cached match results (memory pressure); they are rebuilt on demand. */
    fun trimCache() {
        synchronized(lock) { resultCaches.clear() }
    }

    /** Back-compatible convenience: returns only the winning rule. */
    fun match(observation: RawSignalObservation, rules: List<SignatureRule>): SignatureRule? =
        matchDetailed(observation, rules)?.rule

    /**
     * @param userCivilianSsids SSIDs the user marked "not police" (bus / fleet): a generic-router
     * hit with one of these names is dropped, like a built-in civilian name.
     */
    fun matchDetailed(
        observation: RawSignalObservation,
        rules: List<SignatureRule>,
        userCivilianSsids: Set<String> = emptySet()
    ): MatchResult? {
        if (rules.isEmpty() ||
            observation.source == SignalSource.CROWD ||
            observation.source == SignalSource.LOCAL_MAP ||
            observation.source == SignalSource.UNIDEN_R8 ||
            observation.source == SignalSource.ADSB
        ) return null

        val key = cacheKey(observation)
        synchronized(lock) {
            if (compiledFor !== rules) {
                compiled = rules.map { compile(it) }
                compiledFor = rules
                resultCaches.clear()
            }
            val resultCache = resultCaches.getOrPut(userCivilianSsids) { ResultCache() }
            val cached = resultCache[key]
            if (cached != null) {
                return if (cached === NO_MATCH) null else cached as MatchResult
            }
            cacheMisses++
            val result = computeMatch(observation, compiled, userCivilianSsids)
            resultCache[key] = result ?: NO_MATCH
            return result
        }
    }

    /**
     * For user-entered rules: null when [pattern] compiles and is safe to run per packet, otherwise
     * a readable error. Deliberately conservative (it also rejects some linear patterns such as
     * "(-[0-9]+)*"); a user can always rewrite those without nesting.
     */
    fun validateRegex(pattern: String): String? {
        try {
            Regex(pattern)
        } catch (t: Throwable) {
            return t.message ?: "Invalid regular expression"
        }
        if (hasNestedUnboundedRepetition(pattern)) {
            return "Nested repetition such as (a+)+ can freeze scanning; simplify the pattern"
        }
        return null
    }

    /**
     * True when a group that itself repeats without bound ((...)+, (...)*, (...){n,}) contains an
     * unbounded quantifier. Such patterns backtrack exponentially on a near-miss, and the matcher
     * runs on every packet with no timeout (Android's regex engine has none), so one custom rule
     * like `(a+)+$` could stall the scan pipeline. Escapes and character classes are skipped.
     */
    internal fun hasNestedUnboundedRepetition(pattern: String): Boolean {
        val groupHasUnbounded = ArrayDeque<Boolean>()
        var i = 0
        fun unboundedQuantifierAt(j: Int): Boolean {
            if (j >= pattern.length) return false
            return when (pattern[j]) {
                '+', '*' -> true
                '{' -> {
                    val close = pattern.indexOf('}', j)
                    close > j && pattern.substring(j + 1, close).let { it.endsWith(",") && it.dropLast(1).all(Char::isDigit) }
                }
                else -> false
            }
        }
        while (i < pattern.length) {
            when (pattern[i]) {
                '\\' -> {
                    // An escaped atom (\w, \d, \.) can carry a quantifier too: \w+ inside a group counts.
                    if (unboundedQuantifierAt(i + 2) && groupHasUnbounded.isNotEmpty()) {
                        groupHasUnbounded.removeLast(); groupHasUnbounded.addLast(true)
                    }
                    i += 2
                    continue
                }
                '[' -> {
                    // Skip the character class: a ']' right after '[' or '[^' is literal.
                    var j = i + 1
                    if (j < pattern.length && pattern[j] == '^') j++
                    if (j < pattern.length && pattern[j] == ']') j++
                    while (j < pattern.length && pattern[j] != ']') { if (pattern[j] == '\\') j++; j++ }
                    i = j + 1
                    if (unboundedQuantifierAt(i) && groupHasUnbounded.isNotEmpty()) {
                        groupHasUnbounded.removeLast(); groupHasUnbounded.addLast(true)
                    }
                    continue
                }
                '(' -> groupHasUnbounded.addLast(false)
                ')' -> {
                    val inner = groupHasUnbounded.removeLastOrNull() ?: false
                    val repeats = unboundedQuantifierAt(i + 1)
                    if (inner && repeats) return true
                    if ((inner || repeats) && groupHasUnbounded.isNotEmpty()) {
                        groupHasUnbounded.removeLast(); groupHasUnbounded.addLast(true)
                    }
                }
                else -> if (unboundedQuantifierAt(i + 1) && groupHasUnbounded.isNotEmpty()) {
                    groupHasUnbounded.removeLast(); groupHasUnbounded.addLast(true)
                }
            }
            i++
        }
        return false
    }

    /** Normalizes a user-entered MAC prefix; returns null unless it is 6, 7 or 9 hex digits. */
    fun normalizeOuiPrefix(raw: String): String? {
        val hex = normalizeHex(raw)
        return if (hex.length == 6 || hex.length == 7 || hex.length == 9) hex else null
    }

    private fun cacheKey(obs: RawSignalObservation): String = buildString {
        append(obs.source.ordinal).append('|')
        append(obs.macOrId).append('|')
        append(obs.isRandomAddress).append('|')
        append(obs.nameOrSsid.orEmpty()).append('|')
        obs.serviceUuids.joinTo(this, ",")
        append('|')
        obs.manufacturerIds.joinTo(this, ",")
    }

    private fun compile(rule: SignatureRule): CompiledRule = CompiledRule(
        rule = rule,
        ouis = rule.ouiPrefixes.mapNotNull { raw ->
            val hex = normalizeHex(raw)
            if (hex.length >= 6) hex to raw.trim().uppercase(Locale.US) else null
        },
        uuids = rule.bleServiceUuids.mapNotNull { raw ->
            raw.trim().uppercase(Locale.US).takeIf { it.isNotEmpty() }?.let { expandBleUuid(it) }
        },
        // A custom rule saved before the nested-repetition check existed is not run against
        // packets. Built-in patterns are reviewed by hand (and unit tested), so the conservative
        // check does not apply to them: e.g. the Cradlepoint "(-[0-9a-z]+)*" is linear because
        // every repeat must start with '-', which the inner class cannot match.
        regex = rule.ssidOrNameRegex
            ?.takeIf { it.isNotBlank() && !(rule.isCustom && hasNestedUnboundedRepetition(it)) }
            ?.let { runCatching { Regex(it) }.getOrNull() }
    )

    private fun computeMatch(
        observation: RawSignalObservation,
        rules: List<CompiledRule>,
        userCivilianSsids: Set<String> = emptySet()
    ): MatchResult? {
        val normalizedMac = if (observation.isRandomAddress) "" else normalizeHex(observation.macOrId)
        // Control characters too: an all-NUL SSID is a hidden network, not a name.
        val trimmedName = observation.nameOrSsid?.trim { it.isWhitespace() || it.isISOControl() }.orEmpty()
        val expandedObsUuids = observation.serviceUuids.map { expandBleUuid(it.trim().uppercase(Locale.US)) }

        var best: MatchResult? = null
        for (compiledRule in rules) {
            val rule = compiledRule.rule
            if (!rule.enabled) continue
            if (!isSourceCompatible(observation.source, rule.category)) continue
            if (observation.source !in rule.allowedSources) continue

            val candidate = bestEvidence(compiledRule, observation, normalizedMac, trimmedName, expandedObsUuids, userCivilianSsids)
                ?: continue
            if (best == null || isHigherPriority(candidate, best)) {
                best = candidate
            }
        }
        return best
    }

    private fun bestEvidence(
        compiledRule: CompiledRule,
        observation: RawSignalObservation,
        normalizedMac: String,
        trimmedName: String,
        expandedObsUuids: List<String>,
        userCivilianSsids: Set<String> = emptySet()
    ): MatchResult? {
        val rule = compiledRule.rule
        var evidence: MatchEvidence? = null
        var label = ""

        fun offer(e: MatchEvidence, l: String) {
            if (evidence == null || e.strength > evidence!!.strength) {
                evidence = e
                label = l
            }
        }

        if (observation.source == SignalSource.BLE) {
            for (mfgId in rule.bleManufacturerIds) {
                if (mfgId in observation.manufacturerIds) {
                    offer(MatchEvidence.MANUFACTURER_ID, String.format(Locale.US, "MFG 0x%04X", mfgId))
                    break
                }
            }
            if (evidence == null && expandedObsUuids.isNotEmpty()) {
                for (ruleUuid in compiledRule.uuids) {
                    if (ruleUuid in expandedObsUuids) {
                        offer(MatchEvidence.SERVICE_UUID, "UUID ${shortUuid(ruleUuid)}")
                        break
                    }
                }
            }
        }

        if (normalizedMac.isNotEmpty()) {
            for ((hex, display) in compiledRule.ouis) {
                if (normalizedMac.startsWith(hex)) {
                    val e = when {
                        hex.length >= 9 -> MatchEvidence.OUI_36
                        hex.length >= 7 -> MatchEvidence.OUI_28
                        else -> MatchEvidence.OUI_24
                    }
                    offer(e, "${e.shortLabel} $display")
                }
            }
        }

        if (evidence == null && trimmedName.isNotEmpty()) {
            val regex = compiledRule.regex
            if (regex != null && regex.containsMatchIn(trimmedName)) {
                offer(MatchEvidence.NAME, "NAME '${trimmedName.take(40)}'")
            }
        }

        val found = evidence ?: return null
        // User "not police" SSIDs suppress all non-custom patrol-router Wi-Fi rules (OUI or NAME-only).
        if (!rule.isCustom &&
            observation.source == SignalSource.WIFI &&
            rule.category == ThreatCategory.MOBILE_PATROL_ROUTER &&
            trimmedName.isNotEmpty() &&
            userCivilianSsids.isNotEmpty() &&
            CivilianSsidFilter.normalizeUserSsid(trimmedName) in userCivilianSsids
        ) {
            return null
        }
        // A generic router OUI is classified by its SSID: civilian names are dropped, other configured
        // names (fleet, fire, EMS) are kept HUD-only, hidden / police / factory names alert as usual.
        if (!rule.isCustom &&
            CivilianSsidFilter.isGenericRouterRule(rule.id) &&
            found != MatchEvidence.NAME
        ) {
            val isDefaultModel = trimmedName.isNotEmpty() && compiledRule.regex?.containsMatchIn(trimmedName) == true
            when (CivilianSsidFilter.classify(trimmedName, isDefaultModel, userCivilianSsids)) {
                RouterSsidClass.CIVILIAN -> return null
                RouterSsidClass.EMERGENCY_SERVICES -> return MatchResult(
                    rule = rule.copy(label = EMERGENCY_ROUTER_LABEL, spokenLabel = "Fire or EMS router"),
                    evidence = found,
                    evidenceLabel = label,
                    effectiveConfidence = ConfidenceLevel.LOW,
                    hudOnly = true
                )
                RouterSsidClass.OTHER_NAMED -> return MatchResult(
                    rule = rule.copy(label = fleetLabel(rule.label), spokenLabel = "Fleet router"),
                    evidence = found,
                    evidenceLabel = label,
                    effectiveConfidence = ConfidenceLevel.LOW,
                    hudOnly = true
                )
                RouterSsidClass.HIDDEN, RouterSsidClass.POLICE, RouterSsidClass.DEFAULT_MODEL -> Unit
            }
        }
        val effective = if (found == MatchEvidence.NAME && !rule.isCustom) {
            downgrade(rule.baseConfidence)
        } else {
            rule.baseConfidence
        }
        return MatchResult(rule, found, label, effective)
    }

    const val EMERGENCY_ROUTER_LABEL = "Fire / EMS Vehicle Router"

    /** "Peplink Mobile Router" -> "Peplink Fleet Router"; other labels get a "(fleet)" suffix. */
    fun fleetLabel(label: String): String =
        if (label.contains("Mobile Router")) label.replace("Mobile Router", "Fleet Router") else "$label (fleet)"

    private fun downgrade(level: ConfidenceLevel): ConfidenceLevel = when (level) {
        ConfidenceLevel.HIGH -> ConfidenceLevel.MEDIUM
        ConfidenceLevel.MEDIUM -> ConfidenceLevel.LOW
        ConfidenceLevel.LOW -> ConfidenceLevel.LOW
    }

    private fun shortUuid(expanded: String): String =
        if (expanded.endsWith(BASE_UUID_SUFFIX) && expanded.startsWith("0000")) expanded.substring(4, 8) else expanded

    private const val BASE_UUID_SUFFIX = "-0000-1000-8000-00805F9B34FB"

    private fun expandBleUuid(uuid: String): String = when (uuid.length) {
        4 -> "0000$uuid$BASE_UUID_SUFFIX"
        8 -> "$uuid$BASE_UUID_SUFFIX"
        else -> uuid
    }

    private fun normalizeHex(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            if (ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F') {
                sb.append(ch.uppercaseChar())
            }
        }
        return sb.toString()
    }

    /**
     * A match that may alert beats a HUD-only fleet / fire / EMS router classification, then
     * evidence strength, then effective confidence, then custom-over-built-in.
     *
     * Without the first rule a generic router OUI hit (OUI-24, HUD-only) outranked another rule's
     * name match on the same SSID, so e.g. a Cradlepoint broadcasting "Axon-Fleet-12" was silenced
     * as a fleet router although its name is patrol evidence (name matches are never filtered).
     */
    private fun isHigherPriority(candidate: MatchResult, current: MatchResult): Boolean {
        if (candidate.hudOnly != current.hudOnly) return !candidate.hudOnly
        if (candidate.evidence.strength != current.evidence.strength) {
            return candidate.evidence.strength > current.evidence.strength
        }
        val candidateRank = confidenceRank(candidate.effectiveConfidence)
        val currentRank = confidenceRank(current.effectiveConfidence)
        if (candidateRank != currentRank) return candidateRank > currentRank
        return candidate.rule.isCustom && !current.rule.isCustom
    }

    fun confidenceRank(level: ConfidenceLevel): Int = when (level) {
        ConfidenceLevel.HIGH -> 3
        ConfidenceLevel.MEDIUM -> 2
        ConfidenceLevel.LOW -> 1
    }
}
