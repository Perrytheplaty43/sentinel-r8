package com.sentinelr8.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sentinelr8.Edition
import com.sentinelr8.FirstRun
import com.sentinelr8.openWebPage
import com.sentinelr8.service.SentinelServiceController
import com.sentinelr8.ui.theme.SentinelColors

private val Title = TextStyle(fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp)
private val Heading = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp)
private val Body = TextStyle(fontSize = 15.sp, lineHeight = 22.sp)

/**
 * Shown before anything is scanned or sent: safety and law, then exactly what leaves the phone
 * (with the two online features as choices), then the permissions. The data page comes before any
 * permission dialog and only its own button counts as agreement; Back never does.
 */
@Composable
fun FirstRunScreen(permissions: Array<String>, onDecline: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    var page by rememberSaveable { mutableIntStateOf(if (FirstRun.safetyAccepted(context)) 1 else 0) }
    // The aircraft feeds and crowd app are the features that send a position off the phone.
    var aircraft by rememberSaveable { mutableStateOf(true) }
    var crowd by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onDone() }

    BackHandler(enabled = page > 0) { page-- }

    when (page) {
        0 -> Page("Welcome to ${Edition.APP_NAME}", "I UNDERSTAND", onNext = {
            FirstRun.acceptSafety(context)
            page = 1
        }) {
            Paragraph(
                "${Edition.APP_NAME} helps you stay aware of traffic enforcement while you drive. It listens for radio " +
                    "signals given off by patrol-car equipment and license-plate cameras, and can add police aircraft and " +
                    "crowd reports."
            )
            Section("Drive first", "Set it up while parked. Let it speak, and keep your eyes on the road.")
            Section(
                "Obey the law",
                "Follow every traffic law and speed limit. Rules about driving aids differ from place to place, so check yours. " +
                    "Never use this app to find, follow or get in the way of police officers."
            )
            Section(
                "It will be wrong sometimes",
                "It misses vehicles that give off no signal, and it can mistake a bus, tow truck or business for a patrol car. " +
                    "No alert does not mean no police."
            )
        }

        1 -> Page("Your location and data", "AGREE AND CONTINUE", onDecline = onDecline, onNext = {
            SentinelServiceController.updateSettings { it.copy(adsbEnabled = aircraft, crowdEnabled = crowd) }
            FirstRun.acceptDisclosure(context)
            page = 2
        }) {
            Paragraph(
                "${Edition.APP_NAME} collects your precise location while a scan is running, including when the app is in " +
                    "the background or the screen is off, and while its map is open, to show your speed, place alerts around you and remember the " +
                    "places you mute. A scan runs only after you start it. It ends when you stop it, or after about 30 minutes without driving."
            )
            Section(
                "What leaves your phone",
                "• Map: when you open it, the area it shows goes to the map provider, Stadia Maps. It opens centered on your " +
                    "location, so this shows them where you are.\n" +
                    "• The two features below, while they are switched on."
            )
            Choice(
                "Aircraft alerts",
                "Sends your approximate location (rounded to about 2 miles) to the public aircraft feeds adsb.lol and " +
                    "airplanes.live every 15 to 30 seconds.",
                aircraft
            ) { aircraft = it }
            Choice(
                "Crowd reports",
                "Only for people who installed a separate crowd-report plug-in app. Gives that app your precise location " +
                    "every 30 seconds. It has its own privacy terms. To match reports to your road, your precise location also " +
                    "goes to your phone's address service (Google on most phones).",
                crowd
            ) { crowd = it }
            Section(
                "What stays on your phone",
                "Everything ${Edition.APP_NAME} hears, and your alert history. There is no account, no advertising and no " +
                    "analytics, and we have no server that receives your data. You can delete the history in Setup."
            )
            if (Edition.PRIVACY_POLICY_URL.isNotEmpty()) {
                TextButton(onClick = { openWebPage(context, Edition.PRIVACY_POLICY_URL) }) {
                    Text("READ THE PRIVACY POLICY", color = SentinelColors.FixedAlprCyan)
                }
            }
        }

        else -> Page("Permissions", "CONTINUE", onNext = { launcher.launch(permissions) }) {
            Paragraph("Android will now ask you for these:")
            Section("Location: precise, while using the app", "Android only allows radio scans for apps that may use precise location.")
            Section("Nearby devices", "To hear Bluetooth signals. ${Edition.APP_NAME} listens; it does not pair with or control those devices.")
            Section("Notifications", "To show that a scan is running, with buttons to mute and stop it.")
        }
    }
}

@Composable
private fun Page(
    title: String,
    button: String,
    onNext: () -> Unit,
    onDecline: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SentinelColors.PitchBlack)
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Text(title, style = Title, color = SentinelColors.TextPrimary, modifier = Modifier.semantics { heading() })
            content()
        }
        Button(
            onClick = onNext,
            modifier = Modifier
                .padding(top = 12.dp)
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .heightIn(min = 52.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = SentinelColors.FixedAlprCyan,
                contentColor = SentinelColors.PitchBlack
            )
        ) { Text(button, fontWeight = FontWeight.Bold) }
        if (onDecline != null) {
            TextButton(onClick = onDecline, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("NOT NOW", color = SentinelColors.TextSecondary)
            }
        }
    }
}

@Composable
private fun Paragraph(text: String) = Text(text, style = Body, color = SentinelColors.TextPrimary)

@Composable
private fun Section(title: String, text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = Heading, color = SentinelColors.TextPrimary, modifier = Modifier.semantics { heading() })
        Text(text, style = Body, color = SentinelColors.TextSecondary)
    }
}

@Composable
private fun Choice(title: String, text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Surface(shape = RoundedCornerShape(12.dp), color = SentinelColors.ElevatedCard) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = Heading, color = SentinelColors.TextPrimary)
                Text(text, style = Body, color = SentinelColors.TextSecondary)
            }
            Switch(
                checked = checked,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = SentinelColors.PitchBlack,
                    checkedTrackColor = SentinelColors.FixedAlprCyan
                )
            )
        }
    }
}
