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
    private val EMERGENCY_SUBSTRINGS = listOf("fire", "ambulance", "medic", "epcr", "rescue", "apparatus")
    private val EMERGENCY_TOKENS = setOf("ems", "amr", "gmr", "fd", "efd", "ladder", "engine", "medic")
    /** "SFD", "KFD", "ABCFD", "QRSFD": an all-letters token of 1-4 letters plus "fd". */
    private val FIRE_DEPT_TOKEN = Regex("^[a-z]{1,4}fd$")

    /** Police words: an SSID containing one of these is never civilian, fleet or EMS. */
    private val POLICE_SUBSTRINGS = listOf(
        "police", "sheriff", "patrol", "trooper", "cruiser", "squad", "publicsafety", "public safety",
        "public-safety", "public_safety", "deputy", "constable"
    )
    private val POLICE_TOKENS = setOf(
        "pd", "wsp", "kcso", "snoco", "mdt", "leo", "pcso", "ccso", "scso", "kcsheriff",
        // Western state patrols: Oregon, California, Nevada, Utah, Montana, Wyoming, Arizona DPS.
        "osp", "chp", "nhp", "uhp", "mhp", "whp", "dps"
    )
    /** "SPD", "BPD", "LAPD", "SFPD": an all-letters token of 1-3 letters plus "pd". */
    private val POLICE_DEPT_TOKEN = Regex("^[a-z]{1,3}pd$")
    /**
     * Court / US marshals ("SeaMuniMarshal-35097" on a Cradlepoint at 60 mph, Dec 21 2026 drive).
     * Matched in the lower-cased SSID so all-caps run-ons ("USMARSHALS", "SEAMUNIMARSHAL") count,
     * but the word must END there: "marshal", "marshall" or "marshals" followed by a non-letter or
     * the end. So the store "Marshalls" (and "Marshall's") is not police.
     */
    private val MARSHAL_WORD = Regex("marshal(?:l|s)?(?![\\p{L}'\u2019])")
    /** A fire marshal is fire service, not police: left to the emergency-services check. */
    private val FIRE_MARSHAL = Regex("fire[-_ ]?marshal")

    private val NON_ALNUM = Regex("[^\\p{L}\\p{N}]+")
    private val WORD = Regex("[\\p{L}\\p{N}]+")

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
        val raw = cleaned(ssid)
        if (raw.isEmpty()) return RouterSsidClass.HIDDEN
        if (userCivilian.isNotEmpty() && normalizeUserSsid(raw) in userCivilian) return RouterSsidClass.CIVILIAN
        val lower = raw.lowercase(Locale.US)
        val tokens = tokensOf(raw, lower)
        if (isPolice(lower, tokens)) return RouterSsidClass.POLICE
        if (isDefaultModelName) {
            // A factory name ends in random MAC hex ("IBR900-bfd", "PEPLINK_CAFE") that can spell
            // "fd", "efd", "cafe"... Judge only the descriptive words, or 1 in ~150 factory names
            // would be silenced as a fire router or dropped as a cafe. Only words shaped like a
            // factory suffix are skipped: joined by '-' or '_' and in one case, so a name someone
            // typed ("Pepwave Cafe", "Pepwave_Cafe") is still read.
            val descriptive = descriptiveWords(raw).joinToString(" ")
            val descLower = descriptive.lowercase(Locale.US)
            val descTokens = tokensOf(descriptive, descLower)
            if (isCivilianText(descLower, descTokens)) return RouterSsidClass.CIVILIAN
            if (isEmergency(descLower, descTokens)) return RouterSsidClass.EMERGENCY_SERVICES
            return RouterSsidClass.DEFAULT_MODEL
        }
        if (isCivilianText(lower, tokens)) return RouterSsidClass.CIVILIAN
        if (isEmergency(lower, tokens)) return RouterSsidClass.EMERGENCY_SERVICES
        return RouterSsidClass.OTHER_NAMED
    }

    /** The form a user-muted SSID is stored and compared in: trimmed, lower case. */
    fun normalizeUserSsid(ssid: String): String = ssid.trim().lowercase(Locale.US)

    /**
     * Trimmed of whitespace and control characters. An SSID made only of NUL bytes is how some
     * APs hide their name; it must classify as hidden, not as a named (HUD-only) fleet router.
     */
    private fun cleaned(ssid: String?): String =
        ssid?.trim { it.isWhitespace() || it.isISOControl() }.orEmpty()

    private fun isHexOnly(s: String): Boolean =
        s.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }

    /** The words of a factory-model SSID minus the MAC-derived hex suffix words. */
    private fun descriptiveWords(raw: String): List<String> {
        val words = mutableListOf<String>()
        var prevEnd = 0
        for (m in WORD.findAll(raw)) {
            val word = m.value
            val separator = raw.substring(prevEnd, m.range.first)
            prevEnd = m.range.last + 1
            val oneCase = word.none { it.isLowerCase() } || word.none { it.isUpperCase() }
            val factorySuffix = words.isNotEmpty() && isHexOnly(word) && oneCase &&
                separator.isNotEmpty() && separator.all { it == '-' || it == '_' }
            if (!factorySuffix) words += word
        }
        return words
    }

    /** True when [ssid] reads as a civilian bus / retail / business network (dropped outright). */
    fun isCivilian(ssid: String?): Boolean {
        val raw = cleaned(ssid)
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
            tokens.any { it in POLICE_TOKENS || POLICE_DEPT_TOKEN.matches(it) } ||
            (MARSHAL_WORD.containsMatchIn(lower) && !FIRE_MARSHAL.containsMatchIn(lower))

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
