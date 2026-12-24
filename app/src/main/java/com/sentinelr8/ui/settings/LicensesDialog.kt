package com.sentinelr8.ui.settings

import com.sentinelr8.Edition
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sentinelr8.openWebPage
import com.sentinelr8.ui.theme.SentinelColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One thing the app uses, who made it and on what terms. */
data class LicenseEntry(val title: String, val text: String, val links: List<Pair<String, String>>)

object Licenses {
    private const val REPO = "https://github.com/Perrytheplaty43/sentinel-r8"
    private val ODBL = "ODbL 1.0" to "https://opendatacommons.org/licenses/odbl/1-0/"
    const val APACHE_ASSET = "apache-2.0.txt"

    val DATA = listOfNotNull(
        LicenseEntry(
            "Map",
            "Map tiles © Stadia Maps, © OpenMapTiles. Map data © OpenStreetMap contributors, available under the " +
                "Open Database License.",
            listOf(
                "Stadia Maps" to "https://stadiamaps.com/",
                "OpenMapTiles" to "https://openmaptiles.org/",
                "OpenStreetMap" to "https://www.openstreetmap.org/copyright"
            )
        ),
        LicenseEntry(
            "Plate camera positions",
            "Camera positions © OpenStreetMap contributors, available under the Open Database License. They are " +
                "fetched through the Overpass API, one large area at a time, and kept on this phone.",
            listOf(
                "OpenStreetMap" to "https://www.openstreetmap.org/copyright",
                "Overpass API" to "https://overpass-api.de/",
                ODBL
            )
        ).takeIf { Edition.HAS_CAMERA_MAP },
        LicenseEntry(
            "Aircraft positions",
            "Contains information from adsb.lol, made available under the Open Database License (ODbL) 1.0." +
                if (Edition.HAS_AIRCRAFT_FALLBACK) " When adsb.lol is busy, positions come from airplanes.live." else "",
            listOfNotNull(
                "adsb.lol" to "https://www.adsb.lol/",
                ("airplanes.live" to "https://airplanes.live/").takeIf { Edition.HAS_AIRCRAFT_FALLBACK },
                ODBL
            )
        ),
        LicenseEntry(
            "Police aircraft list",
            "Built from plane-alert-db, © SDR-Enthusiasts, Ramon F. Kolb (kx1t) and contributors, ODbL 1.0, and from " +
                "the FAA aircraft registry (public domain). The resulting list is available under the ODbL 1.0.",
            listOf(
                "plane-alert-db" to "https://github.com/sdr-enthusiasts/plane-alert-db",
                "This list" to "$REPO/blob/main/app/src/main/assets/police_aircraft.csv",
                "How it is built" to "$REPO/blob/main/tools/build_police_aircraft_catalog.py",
                ODBL
            )
        )
    )

    val SOFTWARE = listOf(
        LicenseEntry(
            "Open-source software",
            "AndroidX and Jetpack Compose (The Android Open Source Project), Kotlin and kotlinx libraries (JetBrains " +
                "and contributors), osmdroid (its contributors), Guava, Error Prone and J2ObjC annotations (Google), " +
                "JSR-305 annotations. Licensed under the Apache License 2.0, below.",
            emptyList()
        ),
        LicenseEntry(
            "Checker Framework qualifiers (MIT License)",
            "Copyright 2004-present by the Checker Framework developers\n\n" +
                "Permission is hereby granted, free of charge, to any person obtaining a copy of this software and " +
                "associated documentation files (the \"Software\"), to deal in the Software without restriction, " +
                "including without limitation the rights to use, copy, modify, merge, publish, distribute, " +
                "sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is " +
                "furnished to do so, subject to the following conditions:\n\nThe above copyright notice and this " +
                "permission notice shall be included in all copies or substantial portions of the Software.\n\n" +
                "THE SOFTWARE IS PROVIDED \"AS IS\", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT " +
                "NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND " +
                "NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES " +
                "OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN " +
                "CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.",
            emptyList()
        ),
        LicenseEntry(
            "Trademarks",
            "Equipment makers are named only to say what a signal comes from. Their names and trademarks belong to " +
                "their owners, who have no connection with this app.",
            emptyList()
        )
    )
}

@Composable
fun LicensesDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val apache by produceState(emptyList<String>()) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open(Licenses.APACHE_ASSET).bufferedReader().readText().split("\n\n")
            }.getOrDefault(emptyList())
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = SentinelColors.PitchBlack) {
            Column(Modifier.systemBarsPadding().padding(horizontal = 20.dp)) {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    item { LicenseHeading("Data sources and licenses", 22) }
                    items(Licenses.DATA + Licenses.SOFTWARE) { entry ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LicenseHeading(entry.title, 16)
                            Text(entry.text, color = SentinelColors.TextSecondary, fontSize = 14.sp, lineHeight = 20.sp)
                            entry.links.forEach { (label, url) ->
                                TextButton(onClick = { openWebPage(context, url) }) {
                                    Text(label, color = SentinelColors.FixedAlprCyan)
                                }
                            }
                        }
                    }
                    item { LicenseHeading("Apache License 2.0", 16) }
                    items(apache) { Text(it, color = SentinelColors.TextSecondary, fontSize = 11.sp, lineHeight = 15.sp) }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text("CLOSE", color = SentinelColors.TextPrimary, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun LicenseHeading(text: String, size: Int) = Text(
    text,
    color = SentinelColors.TextPrimary,
    fontWeight = FontWeight.SemiBold,
    fontSize = size.sp,
    modifier = Modifier.semantics { heading() }
)
