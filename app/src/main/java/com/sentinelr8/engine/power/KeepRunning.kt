package com.sentinelr8.engine.power

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.util.Log
import java.util.Locale

/**
 * How to stop a phone maker's own battery manager from ending a scan. Android's "Unrestricted"
 * setting is not enough on these phones. Menu names move between versions, so each guide links to
 * dontkillmyapp.com for the current steps.
 */
data class KeepRunningGuide(val maker: String, val steps: List<String>, val url: String) {
    companion object {
        private const val SITE = "https://dontkillmyapp.com"

        fun forMaker(manufacturer: String, appName: String): KeepRunningGuide {
            val battery = "Open $appName's battery settings and choose \"Unrestricted\"."
            val lock = "Open Recents, hold the $appName card and lock it."
            return when (manufacturer.trim().lowercase(Locale.US)) {
                "samsung" -> KeepRunningGuide(
                    "Samsung",
                    listOf(
                        battery,
                        "Settings > Battery > Background usage limits: add $appName to \"Never auto sleeping apps\".",
                        "Check that $appName is not under \"Sleeping apps\" or \"Deep sleeping apps\"."
                    ),
                    "$SITE/samsung"
                )
                "xiaomi", "redmi", "poco" -> KeepRunningGuide(
                    "Xiaomi",
                    listOf(
                        "Open $appName's app info and set Battery saver to \"No restrictions\".",
                        "In the same place, turn on Autostart. The car reminder needs it.",
                        lock
                    ),
                    "$SITE/xiaomi"
                )
                "oneplus", "oppo", "realme" -> KeepRunningGuide(
                    "OnePlus, Oppo and Realme",
                    listOf(battery, "In $appName's app info, allow auto-launch and background activity if they are listed.", lock),
                    "$SITE/${manufacturer.trim().lowercase(Locale.US)}"
                )
                "huawei", "honor" -> KeepRunningGuide(
                    "Huawei and Honor",
                    listOf("Settings > Battery > App launch: set $appName to \"Manage manually\" and allow all three switches.", lock),
                    "$SITE/huawei"
                )
                else -> KeepRunningGuide("", listOf(battery), SITE)
            }
        }
    }
}

/** Notices a scan that the phone ended without the driver (an app killed mid-drive cannot say so itself). */
object ScanSessionWatch {
    private const val TAG = "ScanSessionWatch"
    private const val FILE = "first_run"
    private const val KEY_OPEN_SINCE = "scan_session_open_since"

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun onStarted(context: Context, nowMs: Long) = prefs(context).edit().putLong(KEY_OPEN_SINCE, nowMs).apply()
    fun onStopped(context: Context) = prefs(context).edit().remove(KEY_OPEN_SINCE).apply()

    /** When the phone ended the last scan, or null if the driver did, or it is not known. Asked once per launch. */
    fun takeKilledAt(context: Context): Long? {
        val since = prefs(context).getLong(KEY_OPEN_SINCE, 0L).takeIf { it > 0L } ?: return null
        onStopped(context)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return try {
            context.getSystemService(ActivityManager::class.java)
                ?.getHistoricalProcessExitReasons(context.packageName, 0, 5)
                ?.firstOrNull { it.timestamp >= since }
                ?.takeIf { endedByPhone(it.reason) }
                ?.timestamp
        } catch (t: Throwable) {
            Log.w(TAG, "Exit reasons unavailable", t)
            null
        }
    }

    /** Ended to save memory or battery: what the keep-running steps can prevent. */
    fun endedByPhone(reason: Int): Boolean = when (reason) {
        ApplicationExitInfo.REASON_LOW_MEMORY,
        ApplicationExitInfo.REASON_SIGNALED,
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE,
        ApplicationExitInfo.REASON_FREEZER,
        ApplicationExitInfo.REASON_OTHER -> true
        else -> false
    }
}
