package com.sentinelr8

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat

/**
 * Intents that make the app act, not just open: start, stop, mute, test alert.
 *
 * They go to `.ControlEntry`, an alias of [MainActivity] that is not exported, so only this app's
 * own notifications, tile, widget and launcher shortcuts can send them. The exported launcher
 * entry ignores them: otherwise any installed app could stop scanning or mute the alerts.
 */
object ControlEntry {
    private const val ALIAS = "com.sentinelr8.ControlEntry"

    fun intent(context: Context, action: String): Intent =
        Intent(action).setComponent(ComponentName(context, ALIAS))

    /** Opens the HUD and starts scanning. */
    fun startIntent(context: Context): Intent =
        intent(context, MainActivity.ACTION_SHORTCUT_START)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    /** True when [intent] arrived through the non-exported alias. */
    fun isTrusted(intent: Intent): Boolean = isTrustedClass(intent.component?.className)

    internal fun isTrustedClass(className: String?): Boolean = className == ALIAS
}

/**
 * Long-press launcher shortcuts. Published at run time instead of from res/xml, where the target
 * package would have to be written out and could match only one edition's application id.
 */
object AppShortcuts {
    private const val TAG = "AppShortcuts"

    fun publish(context: Context) {
        fun shortcut(id: String, short: Int, long: Int, icon: Int, action: String, rank: Int) =
            ShortcutInfoCompat.Builder(context, id)
                .setShortLabel(context.getString(short))
                .setLongLabel(context.getString(long))
                .setIcon(IconCompat.createWithResource(context, icon))
                .setIntent(ControlEntry.intent(context, action))
                .setRank(rank)
                .build()
        runCatching {
            ShortcutManagerCompat.setDynamicShortcuts(
                context,
                listOf(
                    shortcut("start_scan", R.string.shortcut_start_short, R.string.shortcut_start_long, R.drawable.ic_shortcut_start, MainActivity.ACTION_SHORTCUT_START, 0),
                    shortcut("stop_scan", R.string.shortcut_stop_short, R.string.shortcut_stop_long, R.drawable.ic_shortcut_stop, MainActivity.ACTION_SHORTCUT_STOP, 1),
                    shortcut("toggle_mute", R.string.shortcut_mute_short, R.string.shortcut_mute_long, R.drawable.ic_shortcut_mute, MainActivity.ACTION_SHORTCUT_MUTE, 2),
                    shortcut("test_alert", R.string.shortcut_test_short, R.string.shortcut_test_long, R.drawable.ic_shortcut_test, MainActivity.ACTION_SHORTCUT_TEST, 3)
                )
            )
        }.onFailure { Log.w(TAG, "Launcher shortcuts were not published", it) }
    }
}
