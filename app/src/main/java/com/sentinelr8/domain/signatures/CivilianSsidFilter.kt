package com.sentinelr8.domain.signatures

import java.util.Locale

/** How a generic cellular-router SSID reads (see [CivilianSsidFilter.classify]). */
enum class RouterSsidClass {
    /** No SSID broadcast. Many patrol installs hide it: alert as usual. */
    HIDDEN,
    /** Contains a police word or agency abbreviation: alert as usual. */
    POLICE,
    /** The vendor's factory SSID ("IBR900-a1b", "R920-a1b", "PEPLINK_1A2B"): alert as usual. */
    DEFAULT_MODEL,
    /** Bus, shuttle, store, kiosk...: dropped entirely. */
    CIVILIAN,
    /** Fire apparatus / ambulance ("ABCFD", "GMREPCR"): shown on the HUD only, never voiced. */
    EMERGENCY_SERVICES,
    /** Any other configured name ("rc", "Ops-Net"): a fleet router, shown on the HUD only. */
    OTHER_NAMED
}

/**
 * Classifies OUI-only matches on generic cellular-router vendors (Cradlepoint, Sierra/AirLink,
 * Peplink, Digi) by the SSID they broadcast.
 *
 * Field data:
 *  - Dec 16 2026 afternoon: "Shuttle WiFi" (commuter shuttles), "GLPOS" (a store point-of-sale
 *    router) and "H&R Block IoT" all alerted on OUI alone.
 *  - Dec 16-17 2026, after the first version of this filter: 34 of 35 router alerts were still not
 *    police: "XBUS" x18 (a corporate commuter bus), "GMREPCR" x5 (ambulance ePCR routers), "ABCFD"
 *    x3 (fire apparatus), transit and other fleet names. Only a hidden SSID was plausible.
 *
 * These vendors sell far more routers to buses, retail and fleets than to police, and patrol
 * installs either hide the SSID, keep the factory name or use an agency name. So for these rules:
 *  - [RouterSsidClass.CIVILIAN] is dropped;
 *  - [RouterSsidClass.EMERGENCY_SERVICES] and [RouterSsidClass.OTHER_NAMED] are kept LOW and
 *    HUD-only (no voice, never the top alert) unless corroborated by patrol BLE nearby;
 *  - hidden, police and factory-default SSIDs alert at the rule's confidence.
 *
 * Tokens: long words match as substrings ("ShuttleWiFi"). Short words (bus, pos, atm, rv, iot, fd)
 * must be a whole token after splitting on punctuation, camelCase and letter/digit boundaries, so
 * "Business" or "Server" do not match. A few suffix forms cover all-caps run-ons: "GLPOS", "XBUS",
 * "ABCFD", "SPD".
 */
object CivilianSsidFilter {

    val GENERIC_ROUTER_RULE_IDS: Set<String> = setOf(
        "cradlepoint_router",
        "sierra_airlink_router",
        "peplink_router",
        "digi_router"
    )

    /** Matched anywhere in the lower-cased SSID. Each is 4+ characters, so false hits are rare. */
    private val CIVILIAN_SUBSTRINGS = listOf(
        "shuttle", "transit", "metro", "guest", "public", "free", "kiosk", "starbucks", "retail",
        "store", "shop", "truck", "camper", "h&r block", "h&rblock", "hrblock", "passenger",
        "coach", "customer", "visitor", "cafe", "coffee", "hotel", "restaurant", "register",
        "ridewifi", "rideshare", "vanpool", "commuter", "school"
    )

    /** Must equal a whole token. */
    private val CIVILIAN_TOKENS = setOf("bus", "pos", "atm", "rv", "iot", "wifi4bus", "ride", "rider", "riders")

    /** Fire / EMS apparatus. Substrings (4+ characters). */
    private val EMERGENCY_SUBSTRINGS = listOf("fire", "ambulance", "medic", "epcr", "rescue")
    private val EMERGENCY_TOKENS = setOf("ems", "amr", "gmr", "fd", "efd", "ladder", "engine", "medic")
    /** "ABCFD", "XYFD", "ABFD", "QRSFD": an all-letters token of 2-4 letters plus "fd". */
    private val FIRE_DEPT_TOKEN = Regex("^[a-z]{2,4}fd$")

    /** Police words: an SSID containing one of these is never civilian, fleet or EMS. */
    private val POLICE_SUBSTRINGS = listOf(
        "police", "sheriff", "patrol", "trooper", "cruiser", "squad", "publicsafety", "public safety",
        "public-safety", "public_safety", "deputy"
    )
    private val POLICE_TOKENS = setOf(
        "pd", "wsp", "kcso", "snoco", "mdt", "leo", "pcso", "ccso", "scso", "kcsheriff",
        // Western state patrols: Oregon, California, Nevada, Utah, Montana, Wyoming, Arizona DPS.
        "osp", "chp", "nhp", "uhp", "mhp", "whp", "dps"
    )
    /** "SPD", "BPD", "LAPD", "SFPD": an all-letters token of 1-3 letters plus "pd". */
    private val POLICE_DEPT_TOKEN = Regex("^[a-z]{1,3}pd$")

    private val NON_ALNUM = Regex("[^\\p{L}\\p{N}]+")

    fun isGenericRouterRule(ruleId: String): Boolean = ruleId in GENERIC_ROUTER_RULE_IDS

    /**
     * @param isDefaultModelName true when [ssid] matches the rule's own factory-SSID pattern.
     */
    fun classify(
        ssid: String?,
        isDefaultModelName: Boolean = false,
        /** SSIDs the user marked "not police" (normalized with [normalizeUserSsid]). */
        userCivilian: Set<String> = emptySet()
    ): RouterSsidClass {
        val raw = ssid?.trim().orEmpty()
        if (raw.isEmpty()) return RouterSsidClass.HIDDEN
        if (userCivilian.isNotEmpty() && normalizeUserSsid(raw) in userCivilian) return RouterSsidClass.CIVILIAN
        val lower = raw.lowercase(Locale.US)
        val tokens = tokensOf(raw, lower)
        if (isPolice(lower, tokens)) return RouterSsidClass.POLICE
        if (isCivilianText(lower, tokens)) return RouterSsidClass.CIVILIAN
        if (isEmergency(lower, tokens)) return RouterSsidClass.EMERGENCY_SERVICES
        if (isDefaultModelName) return RouterSsidClass.DEFAULT_MODEL
        return RouterSsidClass.OTHER_NAMED
    }

    /** The form a user-muted SSID is stored and compared in: trimmed, lower case. */
    fun normalizeUserSsid(ssid: String): String = ssid.trim().lowercase(Locale.US)

    /** True when [ssid] reads as a civilian bus / retail / business network (dropped outright). */
    fun isCivilian(ssid: String?): Boolean {
        val raw = ssid?.trim().orEmpty()
        if (raw.isEmpty()) return false
        val lower = raw.lowercase(Locale.US)
        val tokens = tokensOf(raw, lower)
        if (isPolice(lower, tokens)) return false
        return isCivilianText(lower, tokens)
    }

    private fun tokensOf(raw: String, lower: String): Set<String> =
        // Both splits: camelCase/digit splitting finds "Bus" in "Bus42", while a plain punctuation
        // split keeps acronyms such as "IoT" whole.
        (tokenize(raw) + lower.split(NON_ALNUM)).filter { it.isNotEmpty() }.toSet()

    private fun isPolice(lower: String, tokens: Set<String>): Boolean =
        POLICE_SUBSTRINGS.any { lower.contains(it) } ||
            tokens.any { it in POLICE_TOKENS || POLICE_DEPT_TOKEN.matches(it) }

    private fun isCivilianText(lower: String, tokens: Set<String>): Boolean {
        if (CIVILIAN_SUBSTRINGS.any { lower.contains(it) }) return true
        if (tokens.any { it in CIVILIAN_TOKENS }) return true
        // Short all-caps run-ons: point of sale (GLPOS, EPOS, MPOS) and buses (XBUS, MBUS, MYBUS).
        return tokens.any { it.length in 4..6 && (it.endsWith("pos") || it.endsWith("bus")) }
    }

    private fun isEmergency(lower: String, tokens: Set<String>): Boolean =
        EMERGENCY_SUBSTRINGS.any { lower.contains(it) } ||
            tokens.any { it in EMERGENCY_TOKENS || FIRE_DEPT_TOKEN.matches(it) }

    /**
     * Splits on non-alphanumerics, lower-to-upper camelCase boundaries and letter/digit boundaries.
     * "ShuttleWiFi" -> [shuttle, wi, fi]; "Bus42" -> [bus, 42]; "GLPOS" -> [glpos].
     */
    fun tokenize(raw: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        fun flush() {
            if (sb.isNotEmpty()) {
                out += sb.toString().lowercase(Locale.US)
                sb.setLength(0)
            }
        }
        var prev: Char? = null
        for (ch in raw) {
            if (!ch.isLetterOrDigit()) {
                flush()
                prev = null
                continue
            }
            val p = prev
            if (p != null) {
                val camel = p.isLowerCase() && ch.isUpperCase()
                val digitBoundary = p.isDigit() != ch.isDigit()
                if (camel || digitBoundary) flush()
            }
            sb.append(ch)
            prev = ch
        }
        flush()
        return out
    }
}
