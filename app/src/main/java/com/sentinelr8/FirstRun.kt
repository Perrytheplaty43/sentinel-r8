package com.sentinelr8

import android.content.Context

/**
 * What the driver has agreed to on the first-run screens. Kept in a prefs file of its own that is
 * excluded from backup: agreement given on one phone does not carry over to the next. Raising a
 * version in a key shows that screen again (when the text changes in a way people must see).
 */
object FirstRun {
    private const val FILE = "first_run"
    private const val KEY_SAFETY = "safety_notice_v1_accepted"
    private const val KEY_DISCLOSURE = "privacy_disclosure_v1_accepted"

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun safetyAccepted(context: Context): Boolean = prefs(context).getBoolean(KEY_SAFETY, false)
    fun acceptSafety(context: Context) = prefs(context).edit().putBoolean(KEY_SAFETY, true).apply()
    fun acceptDisclosure(context: Context) = prefs(context).edit().putBoolean(KEY_DISCLOSURE, true).apply()

    /** "Not now" after an earlier AGREE (Back, then NOT NOW): the page must be shown again. */
    fun withdrawDisclosure(context: Context) = prefs(context).edit().remove(KEY_DISCLOSURE).apply()

    /** True when scanning may start. Always true in an edition without first-run screens. */
    fun isComplete(context: Context): Boolean =
        !Edition.HAS_FIRST_RUN || (safetyAccepted(context) && prefs(context).getBoolean(KEY_DISCLOSURE, false))
}
