# Sentinel R8

An offline-first Android (Kotlin + Jetpack Compose) BLE & Wi-Fi patrol/ALPR signal radar app built for Pixel devices to run as a second detection layer alongside a radar detector (e.g., Uniden R8).

## Key Features
- **Offline-First Local RF Scanning (BLE + Wi-Fi):** Continuous low-latency BLE scanning plus high-frequency Wi-Fi scanning for mobile patrol gear (Axon Signal/Body/Fleet, Cradlepoint, Sierra Wireless/AirLink, Peplink, Motorola Solutions, WatchGuard, Panasonic/Getac) and fixed ALPR/surveillance cameras (Flock Safety, Vigilant, ELSAG, Verkada).
- **Uniden R8-Style Intelligence:** Multi-factor confidence scoring (`HIGH` / `MEDIUM` / `LOW`), EWMA RSSI smoothing & approach trend (`APPROACHING` / `STEADY` / `RECEDING`), 1-tap GPS + MAC Lockouts (Mute Memory), and Quiet Ride speed-based auto-mute.
- **Optional Waze Live Crowd Alerts:** Toggleable online police-alert feed (Highway Radar style) with distance & heading filtering, gracefully degrading when offline.
- **Tactical OLED HUD & Dark OSM Map:** Pitch-black OLED dashboard (portrait & landscape) with an animated radar sweep, 8-segment threat bar, background foreground service, distinct TTS + synthesized tone audio with Bluetooth music ducking, zero-API-key dark OpenStreetMap (`osmdroid`) map, and CSV/JSON sightings export.

## Building & Installing

Requires Android SDK (API 35) and JDK 17/21 (e.g., Android Studio's JBR).

```powershell
# Run unit tests
.\gradlew.bat testDebugUnitTest

# Build debug APK
.\gradlew.bat assembleDebug

# Install on a connected Android device via ADB
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

### Recommended Android Setup (Unrooted)
For highway-speed Wi-Fi scanning (~3s interval instead of Android's 4-scans-per-2-minutes cap), turn **OFF** **Wi-Fi scan throttling** in Android **Developer Options** (accessible directly from the in-app **Setup** tab).

## Disclaimer
Sentinel R8 passively listens to standard, unencrypted public Wi-Fi and Bluetooth Low Energy (BLE) advertisement broadcasts using stock Android APIs. Wireless signatures (MAC OUIs, SSIDs, BLE UUIDs) indicate nearby hardware broadcasts for situational awareness only—they are contextual clues, not definitive proof of ownership or vehicle identity, and commercial fleets may share hardware vendors. Drive safely and obey local traffic laws.

## License
Released under the [MIT License](LICENSE).
