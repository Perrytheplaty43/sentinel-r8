package com.sentinelr8.domain.signatures

import java.util.Locale

/**
 * Rejects OUI-only matches on generic cellular-router vendors (Cradlepoint, Sierra/AirLink,
 * Peplink, Digi) when the broadcast SSID clearly belongs to a civilian deployment.
 *
 * Field data (Dec 16 2026): every patrol-router alert of the day was a civilian
 * unit matched by OUI alone: "Shuttle WiFi" (commuter shuttles), "GLPOS" (a store point-of-sale
 * router) and "H&R Block IoT". These vendors sell far more routers to buses, retail and kiosks
 * than to police, so a civilian SSID outweighs the OUI.
 *
 * Rules:
 *  - Only the four generic router rules in [GENERIC_ROUTER_RULE_IDS] are filtered, and only when
 *    the evidence is an OUI prefix. A hidden SSID is never filtered.
 *  - Police-looking SSIDs ("Springfield PD", "WSP-Unit", "Public Safety", "Patrol") are never
 *    filtered, even if they also contain a civilian word.
 *  - Long words match as substrings ("ShuttleWiFi"). Short words (bus, pos, atm, rv, iot) must be
 *    a whole token after splitting on punctuation, camelCase and letter/digit boundaries, so
 *    "Business" or "Server" do not match. "pos" also matches as the end of a short all-caps token
 *    ("GLPOS", "EPOS").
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
        "coach", "customer", "visitor", "cafe", "coffee", "hotel", "restaurant", "register"
    )

    /** Must equal a whole token. */
    private val CIVILIAN_TOKENS = setOf("bus", "pos", "atm", "rv", "iot", "wifi4bus")

    /** Police words: an SSID containing one of these is never treated as civilian. */
    private val POLICE_SUBSTRINGS = listOf(
        "police", "sheriff", "patrol", "trooper", "cruiser", "squad", "publicsafety", "public safety",
        "public-safety", "public_safety"
    )
    private val POLICE_TOKENS = setOf("pd", "wsp", "kcso", "snoco", "mdt", "leo")

    private val NON_ALNUM = Regex("[^\\p{L}\\p{N}]+")

    fun isGenericRouterRule(ruleId: String): Boolean = ruleId in GENERIC_ROUTER_RULE_IDS

    /** True when [ssid] reads as a civilian bus / retail / business network. */
    fun isCivilian(ssid: String?): Boolean {
        val raw = ssid?.trim().orEmpty()
        if (raw.isEmpty()) return false
        val lower = raw.lowercase(Locale.US)
        // Both splits: camelCase/digit splitting finds "Bus" in "Bus42", while a plain punctuation
        // split keeps acronyms such as "IoT" whole.
        val tokens = (tokenize(raw) + lower.split(NON_ALNUM)).filter { it.isNotEmpty() }.toSet()

        if (POLICE_SUBSTRINGS.any { lower.contains(it) } || tokens.any { it in POLICE_TOKENS }) return false

        if (CIVILIAN_SUBSTRINGS.any { lower.contains(it) }) return true
        if (tokens.any { it in CIVILIAN_TOKENS }) return true
        // Short all-caps point-of-sale names: GLPOS, EPOS, MPOS.
        return tokens.any { it.length in 4..6 && it.endsWith("pos") }
    }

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
