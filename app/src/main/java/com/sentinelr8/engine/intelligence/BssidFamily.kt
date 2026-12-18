package com.sentinelr8.engine.intelligence

import java.util.Locale

/**
 * Groups the BSSIDs of one physical access point (pure Kotlin, unit tested).
 *
 * A dual- or tri-band router broadcasts one BSSID per radio / SSID, normally consecutive in the last
 * octet: field data had one shuttle as xx:..:34/35/36 and one bus as xx:..:65/69, each alerting (and
 * logging) two or three times. Radios of one unit share the first five octets and the high nibble
 * of the last one; a second unit from the same vendor block (xx:..:F4/F5/F6 on another shuttle)
 * differs in that nibble and stays separate.
 */
object BssidFamily {

    /** "00:30:44:00:A1:34" -> "00304400A13"; null when [bssid] is not a 6-octet MAC. */
    fun familyKey(bssid: String): String? {
        val sb = StringBuilder(12)
        for (ch in bssid) {
            if (ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F') sb.append(ch.uppercaseChar())
        }
        if (sb.length != 12) return null
        return sb.substring(0, 11).uppercase(Locale.US)
    }

    /** True when [a] and [b] look like two radios of the same access point. */
    fun sameDevice(a: String, b: String): Boolean {
        val ka = familyKey(a) ?: return false
        return ka == familyKey(b)
    }
}
