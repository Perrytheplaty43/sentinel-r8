package com.sentinelr8.domain.signatures

import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.RawSignalObservation
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.SignatureRule
import com.sentinelr8.domain.model.ThreatCategory
import java.util.concurrent.ConcurrentHashMap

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
            ssidOrNameRegex = "(?i)(^(axon|ab[234][-_ ]?[0-9a-z]*|fleet[-_ ]?[0-9a-z]*|signal[-_ ]?(sidearm|vehicle|perf|unit)|taser[-_ ]?(7|10|x2|x26))|axon[-_ ]?outpost|bwcdevice)",
            bleServiceUuids = listOf(
                "0000FE6B-0000-1000-8000-00805F9B34FB",
                "FE6B",
                "0000FE6C-0000-1000-8000-00805F9B34FB",
                "FE6C",
                "0000FC81-0000-1000-8000-00805F9B34FB",
                "FC81"
            ),
            bleManufacturerIds = listOf(0x034D),
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI)
        ),
        SignatureRule(
            id = "watchguard_video",
            label = "WatchGuard / Motorola Video",
            vendor = "Motorola Solutions / WatchGuard",
            category = ThreatCategory.MOBILE_PATROL_BLE,
            baseConfidence = ConfidenceLevel.HIGH,
            ouiPrefixes = listOf("00:1D:96"),
            ssidOrNameRegex = "(?i)(watchguard[-_ ]?(4re|v300|v700|vista|ap)|moto[-_ ]?(v300|v700|m500|si500|svx)|^apx[-_ ]?[0-9]{3,4})",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI)
        ),
        SignatureRule(
            id = "radar_lightbar_ble",
            label = "Radar / Lightbar Controller",
            vendor = "Stalker / Kustom / Whelen / FedSig",
            category = ThreatCategory.MOBILE_PATROL_BLE,
            baseConfidence = ConfidenceLevel.HIGH,
            ouiPrefixes = listOf("1C:82:59:D", "58:E8:76:C", "08:3C:03:0"),
            ssidOrNameRegex = "(?i)(whelen|cencom|core[-_ ]?wc|fedsig|pathfinder[-_ ]?fs|soundoff|blueprint[-_ ]?so|mpower[-_ ]?so|stalker[-_ ]?(dsr|2x|patrol)|kustom[-_ ]?signals)",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI)
        ),
        SignatureRule(
            id = "utility_bodyworn_ble",
            label = "Utility BodyWorn / RocketIoT",
            vendor = "Utility Associates",
            category = ThreatCategory.MOBILE_PATROL_BLE,
            baseConfidence = ConfidenceLevel.HIGH,
            ouiPrefixes = listOf("00:16:ED"),
            ssidOrNameRegex = "(?i)(bodyworn|rocket[-_ ]?iot|utility[-_ ]?bw)",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI)
        ),
        SignatureRule(
            id = "digital_ally_video",
            label = "Digital Ally In-Car / Body Video",
            vendor = "Digital Ally",
            category = ThreatCategory.MOBILE_PATROL_BLE,
            baseConfidence = ConfidenceLevel.HIGH,
            ouiPrefixes = listOf("00:23:BD"),
            ssidOrNameRegex = "(?i)(digital[-_ ]?ally|firstvu|vulink|evo[-_ ]?hd|dvm[-_ ]?(250|800))",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI)
        ),
        SignatureRule(
            id = "safefleet_coban_video",
            label = "SafeFleet / Coban Patrol Video",
            vendor = "SafeFleet / Coban",
            category = ThreatCategory.MOBILE_PATROL_BLE,
            baseConfidence = ConfidenceLevel.MEDIUM,
            ouiPrefixes = listOf("00:22:AF", "E4:1E:0A:B", "00:1B:C5:0B:4"),
            ssidOrNameRegex = "(?i)(coban|safefleet|wmvars|focus[-_ ]?h[0-9]|edge[-_ ]?hd|smart[-_ ]?reach)",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI)
        ),
        SignatureRule(
            id = "provision_video",
            label = "Pro-Vision Patrol Video",
            vendor = "Pro-Vision",
            category = ThreatCategory.MOBILE_PATROL_BLE,
            baseConfidence = ConfidenceLevel.MEDIUM,
            ouiPrefixes = listOf("9C:83:BF"),
            ssidOrNameRegex = "(?i)(pro[-_ ]?vision[-_ ]?(bw|icv|sec))",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI)
        ),
        SignatureRule(
            id = "ipro_arbitrator",
            label = "i-PRO / Panasonic Arbitrator",
            vendor = "i-PRO",
            category = ThreatCategory.MOBILE_PATROL_BLE,
            baseConfidence = ConfidenceLevel.MEDIUM,
            ouiPrefixes = listOf("D4:2D:C5"),
            ssidOrNameRegex = "(?i)(arbitrator|i-?pro[-_ ]?(bwc|icv|cam|mk3))",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI)
        ),

        // ==================== MOBILE PATROL ROUTERS & MDTs ====================
        SignatureRule(
            id = "patrol_fleet_wifi_ssid",
            label = "Patrol / Fleet In-Car Wi-Fi",
            vendor = "Fleet Patrol",
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            baseConfidence = ConfidenceLevel.HIGH,
            ssidOrNameRegex = "(?i)(axon[-_ ]?fleet|bodyworn|watchguard|patrol[-_ ]?wifi|mdt[-_ ]?|cruiser[-_ ]?wifi|squad[-_ ]?wifi)",
            allowedSources = setOf(SignalSource.WIFI)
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
            ssidOrNameRegex = "(?i)^(moto[-_ ]?patrol|apx[-_ ]?wifi|mototrbo|astro[-_ ]?25).*",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI)
        ),
        SignatureRule(
            id = "cradlepoint_router",
            label = "Cradlepoint Mobile Router",
            vendor = "Ericsson / Cradlepoint",
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            baseConfidence = ConfidenceLevel.MEDIUM,
            ouiPrefixes = listOf("00:30:44", "00:E0:1C"),
            ssidOrNameRegex = "(?i)^(cradlepoint|ibr[0-9]{3,4}|r[0-9]{3,4}|s700|e[0-9]{3,4}|cp-)[-_ ]?.*",
            allowedSources = setOf(SignalSource.WIFI)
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
            ssidOrNameRegex = "(?i)^(airlink|sierra[-_ ]?(gx|mp|rv|xr|mg|lx)|mp70|mg90|xr80|xr90|rv5[05]|lx[46]0)[-_ ]?.*",
            allowedSources = setOf(SignalSource.WIFI)
        ),
        SignatureRule(
            id = "peplink_router",
            label = "Peplink Mobile Router",
            vendor = "Peplink",
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            baseConfidence = ConfidenceLevel.MEDIUM,
            ouiPrefixes = listOf("00:11:6E", "10:56:CA", "D4:13:F8", "6C:A3:D3"),
            ssidOrNameRegex = "(?i)^(peplink|pepwave)[-_ ]?.*",
            allowedSources = setOf(SignalSource.WIFI)
        ),
        SignatureRule(
            id = "digi_router",
            label = "Digi International Mobile Router",
            vendor = "Digi International",
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            baseConfidence = ConfidenceLevel.LOW,
            ouiPrefixes = listOf("00:40:9D"),
            ssidOrNameRegex = "(?i)^digi[-_ ]?(tx54|tx64|wr44|ix[1234]0).*",
            allowedSources = setOf(SignalSource.WIFI)
        ),
        SignatureRule(
            id = "panasonic_toughbook_mdt",
            label = "Panasonic Toughbook MDT",
            vendor = "Panasonic",
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            baseConfidence = ConfidenceLevel.LOW,
            ssidOrNameRegex = "(?i)^toughbook[-_ ]?.*",
            allowedSources = setOf(SignalSource.WIFI)
        ),
        SignatureRule(
            id = "getac_mdt",
            label = "Getac Patrol MDT / Video",
            vendor = "Getac",
            category = ThreatCategory.MOBILE_PATROL_ROUTER,
            baseConfidence = ConfidenceLevel.LOW,
            ssidOrNameRegex = "(?i)^(getac[-_ ]?(mdt|patrol|veretos|bc|vr)|veretos[-_ ]?|vr-x20|bc-0[34]).*",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI)
        ),

        // ==================== FIXED ALPR / SURVEILLANCE ====================
        SignatureRule(
            id = "flock_safety_alpr",
            label = "Flock Safety ALPR",
            vendor = "Flock Safety",
            category = ThreatCategory.FIXED_ALPR,
            baseConfidence = ConfidenceLevel.HIGH,
            ouiPrefixes = listOf("B4:1E:52"),
            ssidOrNameRegex = "(?i)(flock[-_ ]?|fs[-_ ]?ext[-_ ]?battery|fs-[0-9a-f]{4,}|penguin[-_ ]?[0-9a-f]{2,}|flock[-_ ]?safety)",
            bleServiceUuids = listOf("E8CCBB38-9532-46A8-9FE5-1814DF172E6F"),
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI)
        ),
        SignatureRule(
            id = "flock_battery_ble",
            label = "Flock Safety Ext Battery (BLE)",
            vendor = "Flock Safety",
            category = ThreatCategory.FIXED_ALPR,
            baseConfidence = ConfidenceLevel.MEDIUM,
            bleManufacturerIds = listOf(0x09C8),
            allowedSources = setOf(SignalSource.BLE)
        ),
        SignatureRule(
            id = "genetec_autovu_alpr",
            label = "Genetec AutoVu / SharpV ALPR",
            vendor = "Genetec",
            category = ThreatCategory.FIXED_ALPR,
            baseConfidence = ConfidenceLevel.MEDIUM,
            ouiPrefixes = listOf("0C:BF:15", "00:BF:15", "00:50:C2:BE:7"),
            ssidOrNameRegex = "(?i)(autovu|genetec[-_ ]?(lpr|sharp)|sharpv[-_ ]?)",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI)
        ),
        SignatureRule(
            id = "vigilant_motorola_alpr",
            label = "Vigilant / Motorola ALPR",
            vendor = "Vigilant Solutions",
            category = ThreatCategory.FIXED_ALPR,
            baseConfidence = ConfidenceLevel.HIGH,
            ssidOrNameRegex = "(?i)(vigilant[-_ ]?|alpr[-_ ]?|lpr[-_ ]?[0-9a-z]*|reaper[-_ ]?alpr|car[-_ ]?detector|l[56][mq][-_ ]?alpr)",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI)
        ),
        SignatureRule(
            id = "leonardo_elsag_alpr",
            label = "Leonardo ELSAG ALPR",
            vendor = "Leonardo ELSAG",
            category = ThreatCategory.FIXED_ALPR,
            baseConfidence = ConfidenceLevel.HIGH,
            ouiPrefixes = listOf("00:40:DE"),
            ssidOrNameRegex = "(?i)(elsag|mph[-_ ]?900|leonardo[-_ ]?lpr)",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI)
        ),
        SignatureRule(
            id = "verkada_surveillance",
            label = "Verkada Surveillance Node",
            vendor = "Verkada",
            category = ThreatCategory.FIXED_ALPR,
            baseConfidence = ConfidenceLevel.MEDIUM,
            ouiPrefixes = listOf("E0:A7:00"),
            ssidOrNameRegex = "(?i)^verkada[-_ ]?.*",
            allowedSources = setOf(SignalSource.BLE, SignalSource.WIFI)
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
        if (rule.category == ThreatCategory.CROWD_POLICE) return false
        return source in rule.allowedSources
    }

    private fun matchesRule(
        rule: SignatureRule,
        observation: RawSignalObservation,
        normalizedMac: String,
        trimmedName: String,
        normalizedUuids: List<String>
    ): Boolean {
        // 1. OUI / MA-M / MA-S MAC prefix match
        if (normalizedMac.isNotEmpty() && rule.ouiPrefixes.isNotEmpty()) {
            for (oui in rule.ouiPrefixes) {
                val normalizedOui = normalizeHex(oui)
                if (normalizedOui.length >= 6 && normalizedMac.startsWith(normalizedOui)) {
                    return true
                }
            }
        }

        // 2. BLE Service UUID match (16-bit, 32-bit, and 128-bit)
        if (observation.source == SignalSource.BLE &&
            normalizedUuids.isNotEmpty() &&
            rule.bleServiceUuids.isNotEmpty()
        ) {
            for (ruleUuid in rule.bleServiceUuids) {
                val target = ruleUuid.trim().uppercase()
                if (target.isEmpty()) continue
                val expandedTarget = expandBleUuid(target)
                for (obsUuid in normalizedUuids) {
                    if (obsUuid == target || expandBleUuid(obsUuid) == expandedTarget) {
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

    private fun expandBleUuid(uuid: String): String = when (uuid.length) {
        4 -> "0000$uuid-0000-1000-8000-00805F9B34FB"
        8 -> "$uuid-0000-1000-8000-00805F9B34FB"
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
