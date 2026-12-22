package com.sentinelr8.screenshots

import com.sentinelr8.Edition

/** On-screen texts the renders look for or click. When a redesign rewords one, change it here. */
object UiText {
    val WIFI_SPEED = if (Edition.GUIDES_NEW_USERS) "WI-FI SPEED" else "WI-FI THROTTLED • TAP FOR FIX"
    const val MAP_HISTORY = "HISTORY"
    const val EXPORT = "EXPORT"
    const val CLEAR_HISTORY = "Clear history"
    const val LOCKOUTS = "LOCKOUTS ("
    const val FIND_LOCKOUTS = "FIND"
    const val DELETE_LOCKOUT = "Delete Lockout"
    const val TRIPS = "TRIPS"
    const val AGREE = "AGREE AND CONTINUE"
    const val CHOOSE_CAR = "CHOOSE"
    const val ADD_RULE = "ADD RULE"
    const val DELETE_LOCATION_DATA = "DELETE ALL LOCATION DATA"
    const val START = "START"
    const val GRANT = "GRANT"
    const val CONTINUE = "CONTINUE"
    const val IMPORT = "IMPORT"
    const val DEFAULT_VOICE = "System default (US English)"
    const val DELETE_RULE = "Delete custom rule"
    const val DELETE_DRIVE_LOGS = "DELETE DRIVE LOGS"

    /** Setup's sections in order: the name in the file, and the title to look for. */
    val SETUP_SECTIONS: List<Pair<String, String>> = listOfNotNull(
        "floating-mini-hud" to "FLOATING MINI-HUD OVERLAY",
        "car-automation" to "CAR AUTOMATION",
        "status-bar-and-watch" to if (Edition.HAS_LIVE_UPDATE_CHIP) "STATUS BAR & WATCH" else "WATCH",
        "display" to "DISPLAY",
        "drive-history" to if (Edition.HAS_R8_BRIDGE) "DRIVE HISTORY & R8 EXTRAS" else "DRIVE HISTORY",
        "voice" to "VOICE",
        "backup" to "BACKUP",
        "audio-and-filtering" to if (Edition.HAS_R8_BRIDGE) "AUDIO & R8 FILTERING" else "AUDIO & FILTERING",
        "router-filters" to "ROUTER FILTERS",
        "crowd-reports" to if (Edition.EXPECTS_CROWD_PLUGIN) "CROWD / SABRE ALERTS" else "CROWD REPORTS",
        "police-aircraft" to "POLICE AIRCRAFT (ADS-B)",
        ("direction-and-ranging" to "ADVANCED DIRECTION & RANGING").takeIf { Edition.HAS_WIFI_RANGING || Edition.HAS_R8_BRIDGE },
        ("field-diagnostics" to "FIELD DIAGNOSTICS").takeIf { Edition.HAS_RF_DIAGNOSTICS },
        "signatures" to if (Edition.TRACKS_CARRIED_DEVICES) "RF SIGNATURE CATALOG" else "WHAT IT LISTENS FOR",
        ("about-and-privacy" to "ABOUT & PRIVACY").takeIf { Edition.PRIVACY_POLICY_URL.isNotEmpty() }
    )
}
