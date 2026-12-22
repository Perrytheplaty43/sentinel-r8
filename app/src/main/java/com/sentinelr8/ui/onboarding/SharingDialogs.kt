package com.sentinelr8.ui.onboarding

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.sentinelr8.Edition

/** What each feature sends off the phone: the same words on the first-run page and in the dialogs. */
object SharingText {
    const val CROWD =
        "Only for people who installed a separate crowd-report plug-in app. Gives that app your precise location " +
            "every 30 seconds during a scan. It has its own privacy terms. Once the plug-in answers, your precise " +
            "location also goes to your phone's address service (Google on most phones) to match reports to your road. " +
            "The Same-Road filter in Setup turns that part off."

    const val SAVED_ALERTS =
        "Each alert is saved on this phone with its place, your speed and the time, and saved places are used to warn " +
            "you on later drives."

    val LOCATION =
        "${Edition.APP_NAME} collects your precise location while a scan is running, including when the app is in the " +
            "background or the screen is off, and while its map is open. It uses it to show your speed and place alerts " +
            "around you. " + SAVED_ALERTS + " Android only allows radio scans for apps that may use precise location.\n\n" +
            "The map, aircraft alerts and crowd reports send a location off your phone while you use them. The privacy " +
            "policy in Setup says what goes where."
}

/** Asked every time crowd reports go from off to on. */
@Composable
fun CrowdConsentDialog(onAgree: () -> Unit, onDismiss: () -> Unit) =
    DisclosureDialog("Turn on crowd reports?", SharingText.CROWD, "AGREE", onAgree, onDismiss)

/** Comes right before Android's own location prompt when that is shown after the first run. */
@Composable
fun LocationDisclosureDialog(onContinue: () -> Unit, onDismiss: () -> Unit) =
    DisclosureDialog("${Edition.APP_NAME} needs your location", SharingText.LOCATION, "CONTINUE", onContinue, onDismiss)

@Composable
private fun DisclosureDialog(title: String, text: String, agree: String, onAgree: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text, modifier = Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = onAgree) { Text(agree) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("NOT NOW") } }
    )
}
