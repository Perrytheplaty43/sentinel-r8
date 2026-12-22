package com.sentinelr8.ui.hud

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sentinelr8.Edition
import com.sentinelr8.engine.power.KeepRunningGuide
import com.sentinelr8.engine.power.ScanSessionWatch
import com.sentinelr8.openWebPage
import java.text.DateFormat
import java.util.Date

/**
 * One-time hints for people new to the app (editions with [Edition.GUIDES_NEW_USERS]). What was
 * seen or dismissed is kept with the first-run agreements, not with the settings.
 */
object NewUserHints {
    private const val FILE = "first_run"
    private const val KEY_WIFI_SPEED = "wifi_speed_hint_dismissed"
    private const val KEY_KEEP_RUNNING = "keep_running_hint_seen"

    var wifiSpeedDismissed by mutableStateOf(false)
        private set
    var keepRunningSeen by mutableStateOf(false)
        private set
    /** When the phone ended the last scan by itself; cleared once the guide was opened. */
    var killedAtMs by mutableStateOf<Long?>(null)
        private set

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Once per process, before a scan can start. */
    fun load(context: Context) {
        if (!Edition.GUIDES_NEW_USERS) return
        wifiSpeedDismissed = prefs(context).getBoolean(KEY_WIFI_SPEED, false)
        keepRunningSeen = prefs(context).getBoolean(KEY_KEEP_RUNNING, false)
        killedAtMs = ScanSessionWatch.takeKilledAt(context)
    }

    fun dismissWifiSpeed(context: Context) {
        wifiSpeedDismissed = true
        prefs(context).edit().putBoolean(KEY_WIFI_SPEED, true).apply()
    }

    fun onKeepRunningOpened(context: Context) {
        keepRunningSeen = true
        killedAtMs = null
        prefs(context).edit().putBoolean(KEY_KEEP_RUNNING, true).apply()
    }

    val guide: KeepRunningGuide get() = KeepRunningGuide.forMaker(Build.MANUFACTURER.orEmpty(), Edition.SHORT_NAME)

    /** HUD line about the phone ending scans, or null. Makers known for it get one hint up front. */
    fun keepRunningNotice(scanning: Boolean, batteryUnrestricted: Boolean): String? {
        val killed = killedAtMs
        return when {
            killed != null -> "YOUR PHONE STOPPED THE LAST SCAN AT " +
                DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(killed)).uppercase() + " • TAP TO PREVENT IT"
            scanning && !batteryUnrestricted && !keepRunningSeen && guide.maker.isNotEmpty() ->
                "THIS PHONE MAY STOP LONG SCANS • TAP FOR THE FIX"
            else -> null
        }
    }
}

@Composable
fun KeepRunningDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val guide = NewUserHints.guide
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Keep ${Edition.SHORT_NAME} running") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "To save battery, " + (if (guide.maker.isEmpty()) "a phone" else "${guide.maker} phones") +
                        " can stop an app in the middle of a drive. To prevent it:"
                )
                guide.steps.forEachIndexed { i, step -> Text("${i + 1}. $step") }
                TextButton(onClick = { openWebPage(context, guide.url) }) { Text("MORE HELP FOR THIS PHONE") }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(intent) }
                onDismiss()
            }) { Text("OPEN APP INFO") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CLOSE") } }
    )
}

/**
 * The HUD is one screen of fixed panels read at a glance, with large type to begin with: past 1.15×
 * its labels would be cut off, so the system font size counts up to there. Every other screen
 * scrolls and follows it fully.
 */
@Composable
fun GlanceableFontScale(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    if (!Edition.GUIDES_NEW_USERS || density.fontScale <= MAX_GLANCE_SCALE) return content()
    CompositionLocalProvider(LocalDensity provides Density(density.density, MAX_GLANCE_SCALE), content = content)
}

private const val MAX_GLANCE_SCALE = 1.15f
