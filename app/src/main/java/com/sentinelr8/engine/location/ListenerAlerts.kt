package com.sentinelr8.engine.location

import com.sentinelr8.domain.model.ThreatCategory
import com.sentinelr8.domain.signatures.MatchResult
import java.util.Locale

/**
 * How a match of the app's rules on a hearing of the listening box is worded on the developer's map.
 *
 * The rules give more than a category. A router of a common make whose network name is a fleet's, a fire
 * engine's or an ambulance's is matched too, but only to be shown: the app itself never speaks it and never
 * makes it the first alert ([MatchResult.hudOnly]). The map first worded every match by its category alone, so
 * all of those read "Patrol router". An outside audit of the first two drives on the live feed (26 December
 * 2026) found that most of the map's router alerts were of that kind. They are now worded as what the rule
 * says they are, and they stand behind the alerts that are about patrol.
 */
object ListenerAlerts {
    /**
     * @property label the words on the map
     * @property patrol false for a match the app only shows and never speaks; such a row yields its place on the
     *   map to one that is about patrol
     */
    data class Shown(val label: String, val patrol: Boolean)

    fun of(m: MatchResult): Shown = when {
        m.hudOnly -> Shown((m.rule.spokenLabel ?: "Fleet router") + ", not patrol", false)
        m.rule.category == ThreatCategory.MOBILE_PATROL_ROUTER -> Shown("Patrol router", true)
        // A rule written for patrol gear that speaks Bluetooth has matched a Wi-Fi hearing: the same gear's Wi-Fi side.
        m.rule.category == ThreatCategory.MOBILE_PATROL_BLE -> Shown("Patrol gear (Wi-Fi)", true)
        // Not every camera the rules know reads plates; the rule's own words say which kind this is.
        m.rule.category == ThreatCategory.FIXED_ALPR -> Shown(m.rule.spokenLabel ?: "Plate camera", true)
        else -> Shown(m.rule.category.name.lowercase(Locale.US).replace('_', ' ').replaceFirstChar { it.uppercase() }, true)
    }
}
