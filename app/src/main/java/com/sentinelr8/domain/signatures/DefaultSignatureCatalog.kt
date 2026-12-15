package com.sentinelr8.domain.signatures

import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.RawSignalObservation
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.SignatureRule
import com.sentinelr8.domain.model.ThreatCategory
import java.util.concurrent.ConcurrentHashMap

object DefaultSignatureCatalog {

    val defaultRules: List<SignatureRule> = listOf(
        // ==================== MOBILE PATROL BLE ====================
        SignatureRule(
            id = "axon_signal_ble",
            label = "Axon Signal / Body / Fleet",
            vendor = "Axon Enterprise",
            category = ThreatCategory.MOBILE_PATROL_BLE,
            baseConfidence = ConfidenceLevel.HIGH,
            ouiPrefixes = listOf("00:25:DF"),
            ssidOrNameRegex = "(?i)(^(axon|ab[234][-_ ]?[0-9a-z]*|fleet[-_ ]?[0-9a-z]*|signal[-_ ]?(sidearm|vehicle|perf|unit)|taser[-_ ]?(7|10|x2|x26))|bwcdevice)",
            bleServiceUuids = listOf(
                "0000FE6B-0000-1000-8000-00805F9B34FB",
                "FE6B",
                "0000FE61-0000-1000-8000-00805F9B34FB",
                "FE61",
                "A49EAA15-CB06-495C-9F4F-BB80A90CDF00"
            ),
            bleManufacturerIds = listOf(0x034D)
        ),
        SignatureRule(
            id = "motorola_apx_watchguard_ble",
            label = "Motorola APX / WatchGuard BLE",
            vendor = "Motorola Solutions",
            category = ThreatCategory.MOBILE_PATROL_BLE,
            baseConfidence = ConfidenceLevel.HIGH,
            ouiPrefixes = listOf("00:04:56", "00:24:97"),
            ssidOrNameRegex = "^(?i)(apx[-_ ]?[0-9]{3,4}|watchguard[-_ ]?(4re|v300|vista)|moto[-_ ]?(v300|v700|svx)).*",
            bleManufacturerIds = listOf(0x04EC)
        ),
        SignatureRule(
            id = "whelen_fedsig_ble",
            label = "Whelen / Federal Signal BLE",
            vendor = "Whelen / Federal Signal",
            category = ThreatCategory.MOBILE_PATROL_BLE,
            baseConfidence = ConfidenceLevel.HIGH,
            ssidOrNameRegex = "^(?i)(whelen|cencom|core[-_ ]?wc|fedsig|pathfinder[-_ ]?fs).*"
        ),
        SignatureRule(
            id = "utility_bodyworn_ble",
            label = "Utility BodyWorn / RocketIoT",
            vendor = "Utility Associates",
            category = ThreatCategory.MOBILE_PATROL_BLE,
            baseConfidence = ConfidenceLevel.HIGH,
            ssidOrNameRegex = "^(?i)(bodyworn|rocket[-_ ]?iot|utility[-_ ]?bw).*"
        ),

        // ==================== MOBILE PATROL ROUTERS (WI-FI) ====================
        SignatureRule(
            id = "patrol_fleet_wifi_ssid",
            label = "Patrol / Fleet In-Car Wi-Fi",
            vendor = "Fleet Patrol",
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            baseConfidence = ConfidenceLevel.HIGH,
            ssidOrNameRegex = "(?i)(axon[-_ ]?fleet|bodyworn|watchguard|patrol[-_ ]?wifi|mdt[-_ ]?|cruiser[-_ ]?wifi|squad[-_ ]?wifi)"
        ),
        SignatureRule(
            id = "cradlepoint_router",
            label = "Cradlepoint Mobile Router",
            vendor = "Ericsson / Cradlepoint",
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            baseConfidence = ConfidenceLevel.MEDIUM,
            ouiPrefixes = listOf("00:30:44", "00:E0:1C"),
            ssidOrNameRegex = "(?i)^(cradlepoint|ibr900|ibr1700|r1900|cp-)[-_ ]?.*"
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
            ssidOrNameRegex = "(?i)^(airlink|sierra[-_ ]?(gx|mp|rv|xr)|mp70|xr80|xr90|rv5[05])[-_ ]?.*"
        ),
        SignatureRule(
            id = "peplink_router",
            label = "Peplink Mobile Router",
            vendor = "Peplink",
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            baseConfidence = ConfidenceLevel.MEDIUM,
            ouiPrefixes = listOf("00:1A:DD"),
            ssidOrNameRegex = "(?i)^(peplink|pepwave)[-_ ]?.*"
        ),
        SignatureRule(
            id = "motorola_solutions_wifi",
            label = "Motorola Solutions Patrol Wi-Fi",
            vendor = "Motorola Solutions",
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            baseConfidence = ConfidenceLevel.MEDIUM,
            ouiPrefixes = listOf("00:04:56", "00:24:97"),
            ssidOrNameRegex = "(?i)^(moto[-_ ]?patrol|apx[-_ ]?wifi|watchguard[-_ ]?ap).*"
        ),
        SignatureRule(
            id = "watchguard_router",
            label = "WatchGuard Mobile AP",
            vendor = "WatchGuard",
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            baseConfidence = ConfidenceLevel.MEDIUM,
            ouiPrefixes = listOf("00:90:7F"),
            ssidOrNameRegex = "(?i)^watchguard[-_ ]?.*"
        ),
        SignatureRule(
            id = "panasonic_toughbook_mdt",
            label = "Panasonic Toughbook MDT",
            vendor = "Panasonic",
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            baseConfidence = ConfidenceLevel.LOW,
            ouiPrefixes = listOf("00:80:45", "08:00:23"),
            ssidOrNameRegex = "(?i)^toughbook[-_ ]?.*"
        ),
        SignatureRule(
            id = "getac_mdt",
            label = "Getac Patrol MDT / Video",
            vendor = "Getac",
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            baseConfidence = ConfidenceLevel.LOW,
            ssidOrNameRegex = "(?i)^(getac[-_ ]?(mdt|patrol|veretos|bc)|veretos[-_ ]?).*"
        ),

        // ==================== FIXED ALPR / SURVEILLANCE ====================
        SignatureRule(
            id = "flock_safety_alpr",
            label = "Flock Safety ALPR",
            vendor = "Flock Safety",
            category = ThreatCategory.FIXED_ALPR,
            baseConfidence = ConfidenceLevel.HIGH,
            ouiPrefixes = listOf("B4:1E:52", "58:8E:81", "CC:CC:CC", "EC:1B:BD"),
            ssidOrNameRegex = "(?i)(flock[-_ ]?|fs[-_ ]?ext[-_ ]?battery|fs-[0-9a-f]{4,}|penguin[-_ ]?[0-9a-f]{2,}|flock[-_ ]?safety)"
        ),
        SignatureRule(
            id = "vigilant_motorola_alpr",
            label = "Vigilant / Motorola ALPR",
            vendor = "Vigilant Solutions",
            category = ThreatCategory.FIXED_ALPR,
            baseConfidence = ConfidenceLevel.HIGH,
            ssidOrNameRegex = "(?i)(vigilant[-_ ]?|alpr[-_ ]?|lpr[-_ ]?[0-9a-z]*|reaper[-_ ]?alpr)"
        ),
        SignatureRule(
            id = "leonardo_elsag_alpr",
            label = "Leonardo ELSAG ALPR",
            vendor = "Leonardo ELSAG",
            category = ThreatCategory.FIXED_ALPR,
            baseConfidence = ConfidenceLevel.HIGH,
            ssidOrNameRegex = "(?i)(elsag|mph[-_ ]?900|leonardo[-_ ]?lpr)"
        ),
        SignatureRule(
            id = "verkada_surveillance",
            label = "Verkada Surveillance Node",
            vendor = "Verkada",
            category = ThreatCategory.FIXED_ALPR,
            baseConfidence = ConfidenceLevel.MEDIUM,
            ssidOrNameRegex = "(?i)^verkada[-_ ]?.*"
        )
    )
}

object SignatureMatcher {

    private val regexCache = ConcurrentHashMap<String, Regex?>()

    fun match(observation: RawSignalObservation, rules: List<SignatureRule>): SignatureRule? {
        if (rules.isEmpty() || observation.source == SignalSource.WAZE) return null

        val normalizedMac = normalizeHex(observation.macOrId)
        val trimmedName = observation.nameOrSsid?.trim().orEmpty()
        val normalizedUuids = observation.serviceUuids.map { it.trim().uppercase() }

        var bestMatch: SignatureRule? = null

        for (rule in rules) {
            if (!rule.enabled) continue
            if (!isSourceCompatible(rule, observation.source)) continue

            if (matchesRule(rule, observation, normalizedMac, trimmedName, normalizedUuids)) {
                if (bestMatch == null || isHigherPriority(rule, bestMatch)) {
                    bestMatch = rule
                }
            }
        }

        return bestMatch
    }

    private fun isSourceCompatible(rule: SignatureRule, source: SignalSource): Boolean {
        return when (rule.category) {
            ThreatCategory.MOBILE_PATROL_BLE -> source == SignalSource.BLE
            ThreatCategory.MOBILE_PATROL_ROUTER -> source == SignalSource.WIFI
            ThreatCategory.FIXED_ALPR, ThreatCategory.CUSTOM -> {
                source == SignalSource.BLE || source == SignalSource.WIFI
            }
            ThreatCategory.CROWD_POLICE -> false
        }
    }

    private fun matchesRule(
        rule: SignatureRule,
        observation: RawSignalObservation,
        normalizedMac: String,
        trimmedName: String,
        normalizedUuids: List<String>
    ): Boolean {
        // 1. OUI / MAC prefix match
        if (normalizedMac.isNotEmpty() && rule.ouiPrefixes.isNotEmpty()) {
            for (oui in rule.ouiPrefixes) {
                val normalizedOui = normalizeHex(oui)
                if (normalizedOui.length >= 6 && normalizedMac.startsWith(normalizedOui)) {
                    return true
                }
            }
        }

        // 2. BLE Service UUID match
        if (observation.source == SignalSource.BLE &&
            normalizedUuids.isNotEmpty() &&
            rule.bleServiceUuids.isNotEmpty()
        ) {
            for (ruleUuid in rule.bleServiceUuids) {
                val target = ruleUuid.trim().uppercase()
                if (target.isEmpty()) continue
                for (obsUuid in normalizedUuids) {
                    if (obsUuid == target ||
                        (target.length == 4 && obsUuid.startsWith("0000$target-"))
                    ) {
                        return true
                    }
                }
            }
        }

        // 3. BLE Manufacturer ID match
        if (observation.source == SignalSource.BLE &&
            observation.manufacturerIds.isNotEmpty() &&
            rule.bleManufacturerIds.isNotEmpty()
        ) {
            for (mfgId in rule.bleManufacturerIds) {
                if (mfgId in observation.manufacturerIds) {
                    return true
                }
            }
        }

        // 4. SSID / BLE Name Regex match
        val pattern = rule.ssidOrNameRegex?.takeIf { it.isNotBlank() }
        if (pattern != null && trimmedName.isNotEmpty()) {
            val regex = compileCached(pattern)
            if (regex != null && regex.containsMatchIn(trimmedName)) {
                return true
            }
        }

        return false
    }

    private fun compileCached(pattern: String): Regex? {
        return regexCache.computeIfAbsent(pattern) { key ->
            runCatching { Regex(key) }.getOrNull()
        }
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

    private fun isHigherPriority(candidate: SignatureRule, current: SignatureRule): Boolean {
        val candidateRank = confidenceRank(candidate.baseConfidence)
        val currentRank = confidenceRank(current.baseConfidence)
        if (candidateRank != currentRank) {
            return candidateRank > currentRank
        }
        // Prefer custom rules over built-in rules on tie
        return candidate.isCustom && !current.isCustom
    }

    private fun confidenceRank(level: ConfidenceLevel): Int = when (level) {
        ConfidenceLevel.HIGH -> 3
        ConfidenceLevel.MEDIUM -> 2
        ConfidenceLevel.LOW -> 1
    }
}
