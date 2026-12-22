# Code audit: Setup and first run

Read on branch `ui-redesign` at commit 0eb003c. Nothing was run on a phone. Line numbers are from that commit.

Short names used below: **S** = `ui/settings/SettingsAndSignaturesScreen.kt` (2,460 lines), **FR** = `ui/onboarding/FirstRunScreen.kt`, **SD** = `ui/onboarding/SharingDialogs.kt`, **LD** = `ui/settings/LicensesDialog.kt`, **E** = `Edition.kt`. "play" = Harkway, "lab" = Sentinel R8. **[C]** = worked out from the code or by arithmetic, not seen on a device.

## 1. Bottom line

- Setup is one scroll: 14 blocks in play, 15 in lab. It edits **55** stored settings in lab and **43** in play, plus one switch for each of 22 built-in signatures.
- The most basic choice (voice, tones or silent) is in the 9th block, below Backup. Quiet Ride's switch and its speed slider are 9 rows apart in play, 11 in lab.
- `AUDIO & FILTERING` holds 15 controls about 8 different things (17 in lab). In lab it is called "AUDIO & R8 FILTERING" and has no R8 control in it.
- Proposal: a Setup home with 11 rows in play (3 sources first), one page each, one second-level page (Voice), and search. Every key, default, range and write path stays as it is.
- The split is safe to do in two moves: first cut the file into section files with **no pixel change**, then regroup and restyle.
- Four things to get right or the redesign breaks behavior: crowd reports must keep going through `onToggleCrowd`; sliders must keep writing once, at the end of a drag; the page must be saveable or backup import loses its result; "About & Privacy" must stay the last row, because the privacy policy and the reviewer notes point there.
- One disclosure gap to decide on: in play the aircraft switch in Setup turns on sending an approximate location, and the text next to it does not say so (section 6.3).

## 2. The picture

```
TODAY: one long scroll (play)              PROPOSED: Setup home, then one page each

+--------------------------------+         +--------------------------------+
| 1  Setup & permissions         |         | Setup                 [search] |
| 2  Floating mini-HUD           |         | [ok] Ready to scan          >  |  <- or the problems, only
| 3  Car automation              |         |                                |
| 4  Watch                       |         | SOURCES                        |
| 5  Display                     |         |  Radio signals    22 on     >  |
| 6  Drive history (mixed bag)   |         |  Crowd reports    Off     [ ]> |
| 7  Voice                       |         |  Aircraft alerts  On      [x]> |
| 8  Backup                      |         | ALERTS                         |
| 9  AUDIO & FILTERING           |         |  Sound and voice  Voice 85% >  |
|     15 controls, 8 topics      |         |  Extra alerts     2 on      >  |
| 10 Router filters              |         |  Muted places     150 m     >  |
| 11 Crowd reports               |         | SCREEN AND CAR                 |
| 12 Aircraft                    |         |  Display          Night auto>  |
| 13 What it listens for (22)    |         |  Car              Not set   >  |
| 14 About & Privacy             |         | APP                            |
+--------------------------------+         |  Phone setup                >  |
  lab adds: ranging + R8, field            |  Drive history and backup   >  |
  diagnostics; has no About                |  About & Privacy            >  |  <- stays last
                                           +--------------------------------+
                                             lab adds: Uniden R8 (Sources), Lab tools (App)
```

## 3. Every setting

Defaults are what `SentinelRepository.loadSettings()` (lines 305-377) returns with nothing stored. All keys are in `sentinel_r8_prefs`, except where marked. "Both" = both editions. Text is quoted as shown; `{...}` is filled in at run time.

### A. Setup & permissions (S:187-318)

Title: play `SETUP & PERMISSIONS`, lab `PIXEL 10a SETUP & PERMISSIONS`. Nothing here is stored.

| ID | Label | What it shows or does | Edition |
| --- | --- | --- | --- |
| A1 | play "Nearby Devices (Bluetooth)", lab "Bluetooth Scan & Connect" | GRANTED / MISSING. Play checks SCAN only, lab checks SCAN and CONNECT (S:2098-2106) | Both |
| A2 | "Precise GPS Location" | GRANTED / MISSING | Both |
| A3 | "Foreground Notifications" | GRANTED / MISSING; always GRANTED below Android 13 | Both |
| A4 | "Wi-Fi Scan Throttling" | play: NOT CHECKED YET / WI-FI SCANNING OFF / STANDARD SPEED / FULL SPEED. lab: THROTTLED / UNTHROTTLED / OK, also when not scanning | Both |
| A5 | (text) | play "Android limits Wi-Fi scans to about one every 30 seconds. Bluetooth is not affected." lab "For 3-second Wi-Fi sweeps on Pixel 10a, disable 'Wi-Fi scan throttling' in Developer Options > Networking." | Both |
| A6 | "Battery: Unrestricted" | OK / OPTIMIZED; when not OK, a text and `BATTERY SETTINGS` (opens Android's list) | Both |
| A7 | `KEEP HARKWAY RUNNING` | Opens `KeepRunningDialog` (steps by phone maker) | play |
| A8 | `GRANT` | `onRequestPermissions()`; shown only while A1, A2 or A3 is missing | Both |
| A9 | `DEV OPTIONS` | Opens Developer options; always shown | lab |

### B. Floating mini-HUD overlay (S:320-388)

| ID | Label | Text | Field / key | Control | Default |
| --- | --- | --- | --- | --- | --- |
| B1 | "Display over other apps" | GRANTED / NEEDED. "A compact pitch-black HUD floats over Maps and other apps while scanning in the background. Drag to move, tap to open {app}, MUTE silences the shown alert." | not stored | `GRANT OVERLAY` while missing | - |
| B2 | "Show Mini-HUD" | none | `overlayMode` / `overlay_mode` | 3 chips: OFF, ALERTS ONLY, ALWAYS | ALERTS ONLY |

### C. Car automation (S:1159-1296)

Intro, lab: "Optional. {short name} can start itself when your phone connects to the car's Bluetooth and stop when you leave. Turn on the Spoken Readiness Check to hear that it started." Play: see section 6.

| ID | Label | Text | Field / key | Control | Default |
| --- | --- | --- | --- | --- | --- |
| C1 | "Car Bluetooth" | Device name, its address, or "Not set" | `carDeviceAddress`, `carDeviceName` / `car_device_address`, `car_device_name` (play: in `sentinel_r8_secrets`) | `CHOOSE` / `CHANGE` opens a picker dialog; `CLEAR` inside it | none |
| C2 | play "Remind Me When Car Connects", lab "Start When Car Connects" | play "Shows a notification when the phone connects to the car's Bluetooth. Tap it to start scanning." lab "Starts scanning when the phone connects to the car's Bluetooth. If Android blocks a background start, a notification starts it with one tap." | `autoStartOnCarConnect` / `auto_start_car_connect` | switch | off |
| C3 | "Stop When Car Disconnects" | "Stops scanning 2 minutes after the car's Bluetooth disconnects, unless it reconnects first." | `autoStopOnCarDisconnect` / `auto_stop_car_disconnect` | switch | off |
| C4 | "Stop When Parked" | "Parked means GPS below 3 mph for the whole time. It never stops while the car's Bluetooth is connected (engine on, so that's traffic). Without a car picked, a long standstill in traffic counts as parked." Play adds " A scan always ends after 30 minutes without driving." | `autoStopParkedMinutes` / `auto_stop_parked_minutes` | chips. lab OFF, 10, 20, 30, 60 MIN; play 10, 20, 30 MIN | 0 (lab shows OFF, play shows 30 MIN) |

### D. Status bar & watch (S:1343-1393)

Title: lab `STATUS BAR & WATCH`, play `WATCH`.

| ID | Label | Text | Field / key | Control | Default | Edition |
| --- | --- | --- | --- | --- | --- | --- |
| D1 | "Live Update Chip" | "While an alert is live, a chip next to the clock shows its distance or type ("0.4 mi", "PATROL"), even over other apps." Below Android 16: "Needs Android 16 or newer." | `liveUpdateChipEnabled` / `live_update_chip` | switch; plus `LIVE UPDATES ARE OFF FOR {APP} • ALLOW` when on but blocked by Android | off | lab |
| D2 | "Watch Buzz" | "Strong patrol alerts also post a short vibrating notification (no sound), which a paired Wear OS watch mirrors. Once per encounter. The phone may vibrate too." | `watchBuzzEnabled` / `watch_buzz` | switch | off | Both |

### E. Display (S:1298-1341)

| ID | Label | Text | Field / key | Control | Default |
| --- | --- | --- | --- | --- | --- |
| E1 | "Night Mode" | "Dims the HUD and turns its whites amber, so it doesn't glare or light up the cabin. AUTO: sunset to sunrise where the car is (7 PM to 7 AM before the first GPS fix)." | `nightMode` / `night_mode` | chips OFF, AUTO, ALWAYS | OFF |
| E2 | "Burn-In Shift" | "While scanning, the HUD moves a few pixels each minute in a slow loop, so the OLED screen doesn't keep a ghost of the pills and rings after long drives." | `burnInShiftEnabled` / `burn_in_shift` | switch | off |
| E3 | "Alert Brightness Boost" | "A strong alert (high confidence{lab: , or any R8 alert}) turns the screen to full brightness until 10 s after it clears. At night it only lifts the night dimming." | `alertBrightnessBoost` / `alert_brightness_boost` | switch | off |

### F. Drive history & R8 extras (S:2109-2166)

Title: lab `DRIVE HISTORY & R8 EXTRAS`, play `DRIVE HISTORY`. All switches, all off by default.

| ID | Label | Text | Field / key | Edition |
| --- | --- | --- | --- | --- |
| F1 | "Trip Recorder" | "Each scanning session becomes a trip: a light GPS trail (about one point per 50 m) and a summary in Logs > TRIPS (time, distance, patrol units, ALPR{lab: , R8 alerts}). Kept 90 days on this phone." | `tripRecorderEnabled` / `trip_recorder` | Both |
| F2 | "Encounter Recap" | "When a patrol unit is gone, a LAST card shows for 90 s: closest distance, how long, when." | `encounterRecapEnabled` / `encounter_recap` | Both |
| F3 | "R8 Hotspot Memory" | "Remembers R8 alerts. Where Ka or laser went off on 3+ separate drives the same way, a "Ka HISTORY AHEAD" card shows within half a mile and it is said once. Needs the R8 link." | `r8HotspotMemoryEnabled` / `r8_hotspot_memory` | lab |
| F4 | "R8 + Patrol Confirmation" | "R8 Ka or laser while a patrol radio is live: both cards get CONFIRMED and "Ka with patrol signal" is said once. It waits for the phone to be quiet; it never repeats the R8's own callout." | `r8CorroborationEnabled` / `r8_corroboration` | lab |
| F5 | "R8 Car Voltage (Experimental)" | "Shows the car's voltage next to the R8 pill if the R8's telemetry spells one out. Its format is unverified: nothing shows unless a plain voltage reading arrives." | `r8VoltageEnabled` / `r8_voltage` | lab |
| F6 | "Android Auto Mode" | "While Android Auto is connected: no floating overlay on the phone, and callouts always use full wording (distance included), since the HUD is out of sight." | `androidAutoModeEnabled` / `android_auto_mode` | Both |
| F7 | "Remember Police Reports" | "Keeps the police reports your crowd plug-in delivered (place, time, type) on this phone for 90 days, for the history map and trip summaries. Check that this fits your plugin's terms." | `crowdReportMemoryEnabled` / `crowd_report_memory` | Both |

### G. Voice (S:2168-2304)

| ID | Label | Text | Field / key | Control and range | Default |
| --- | --- | --- | --- | --- | --- |
| G1 | "Voice" | The stored engine name, or "System default (US English)" | `ttsVoiceName` / `tts_voice` | dropdown of installed offline English voices, US first | empty |
| G2 | "Speech Rate" | "{0.00}x" | `speechRate` / `speech_rate` | slider 0.7-1.8, saved in steps of 0.05 | 1.12 |
| G3 | "Wording" | none | `voiceVerbosity` / `voice_verbosity` | chips FULL, BRIEF, NAME ONLY | FULL |
| G4 | "Metric Distances" | "Spoken distances in meters and kilometers (aircraft altitude stays in feet)." | `spokenMetric` / `spoken_metric` | switch | off |
| G5 | "Sound for (off = HUD only, never sounded)" | none | `silencedCategories` / `silenced_categories` (stores the ones that are **off**) | multi-select chips PATROL BLE, ROUTERS, ALPR, REPORTS, AIRCRAFT; lab also CUSTOM | all on |
| G6 | `PREVIEW` | Speaks a sample with the chosen voice, rate, wording and units | not stored | button | - |

### H. Backup (S:2366-2460)

| ID | Label | Text | Control |
| --- | --- | --- | --- |
| H1 | `EXPORT` | "One file with your settings, GPS lockouts, {lab: custom rules, }turned-off built-in rules and civilian Wi-Fi list, for a new phone or a reinstall. It stays wherever you save it. The ADS-B key and car Bluetooth pairing are not included. Importing adds to what is here." | system file picker, `{app}-profile.json` |
| H2 | `IMPORT` | Dialog "Import profile?": "Lockouts, {lab: custom rules, }turned-off rules and civilian Wi-Fi names from the file are added to yours." | system file picker, 4 MB limit |
| H3 | "Also replace my settings" | "Off: your current settings stay exactly as they are." Play adds " Aircraft alerts and crowd reports stay as they are on this phone either way." | switch in the dialog, off each time, not stored |

### I. Audio & filtering (S:420-626)

Title: lab `AUDIO & R8 FILTERING`, play `AUDIO & FILTERING`. In screen order.

| ID | Label | Text | Field / key | Control and range | Default | Edition |
| --- | --- | --- | --- | --- | --- | --- |
| I1 | "Alert Audio Mode" | none | `audioMode` / `audio_mode` | chips VOICE+TONES, TONES ONLY, VISUAL ONLY | VOICE+TONES | Both |
| I2 | "Alert Volume" | "{n}%" | `alertVolume` / `alert_volume` | slider 0-100% (stored 0-1) | 85% | Both |
| I3 | "Quiet Ride Auto-Mute" | "Suppress low/medium audio below {n} MPH" | `quietRideEnabled` / `quiet_ride_enabled` | switch | **on** | Both |
| I4 | "Alerts Through Car Audio" | on "Navigation stream: plays over Bluetooth or Android Auto and ducks music"; off "Alarm stream: phone speaker, independent of media volume" | `alertsViaCarAudio` / `alerts_via_car_audio` | switch | **on** | Both |
| I5 | "Pacing Alerts" | "A patrol radio still heard after you've driven ¾ mile (and 90 s) is travelling with you, ahead or behind: its card shows PACING with a timer, and the voice says so once." | `pacingAlertsEnabled` / `pacing_alerts` | switch | off | Both |
| I6 | "Seen Before" | "Alert cards show earlier encounters with the same radio from your sightings log ("SEEN 3× • LAST DEC 16"): a regular local unit, or a new one." | `seenBeforeEnabled` / `seen_before` | switch | off | lab |
| I7 | "Scene Alerts" | play "Two or more patrol cars together (two patrol routers or light-bar controllers): a red POLICE SCENE card, said once." lab "Two or more patrol cars together (two patrol routers or light-bar controllers), or one car with two officers' devices around it: a red POLICE SCENE card, said once." | `sceneAlertsEnabled` / `scene_alerts` | switch | off | Both |
| I8 | "Patrol Spot Memory" | "Places where police were seen by the road on 2+ different days: an amber PATROL SPOT AHEAD card within half a mile, said once. It only warns; it never silences anything." | `patrolSpotMemoryEnabled` / `patrol_spot_memory` | switch | off | Both |
| I9 | "On-Foot Hint" | "An officer-worn device (body camera, sidearm sensor) heard for 20 s with no car equipment anywhere around gets an ON FOOT? badge." | `onFootHintEnabled` / `on_foot_hint` | switch | off | lab |
| I10 | ""What Is It?" Button" | "A HUD button that reads out everything about the top alert: what it is, how sure, where and how long. Tap any alert card for the same details on screen." (lab: "where, how long, and when it was seen before.") | `whatIsItButtonEnabled` / `what_is_it_button` | switch | off | Both |
| I11 | "Spoken Readiness Check" | "A few seconds after START: "{short name} ready", or what is missing (no GPS yet, {R8 or Wi-Fi} not connected...). Then once when each missing part comes up. Never talks over an alert." | `readinessVoiceEnabled` / `readiness_voice` | switch | off | Both |
| I12 | "Readiness Card" | "While scanning, an amber HUD card lists what is not working yet; a green READY card shows once when everything is up." | `readinessCardEnabled` / `readiness_card` | switch | off | Both |
| I13 | "Reduced Motion HUD" | "No radar sweep or pulsing (less distraction, less battery)" | `reducedMotionHud` / `reduced_motion_hud` | switch | off | Both |
| I14 | "Heat & Battery Saver" | "When the phone runs hot or the battery is low and not charging, scan lighter: calmer HUD, slower aircraft and crowd polling, then gentler Bluetooth and Wi-Fi scans. Patrol detection never stops. Full scanning returns a minute after it cools." | `powerGovernorEnabled` / `power_governor` | switch | off | Both |
| I15 | "Quiet Ride Threshold" | "{n} MPH" | `quietRideMph` / `quiet_ride_mph` | slider 5-45, step 1 | 15 | Both |
| I16 | "Min RSSI Sensitivity" | "{n} dBm" | `minRssiThreshold` / `min_rssi_threshold` | slider -100 to -55, step 1 | -98 | Both |
| I17 | "GPS Lockout Radius" | "{n} m" | `lockoutRadiusMeters` / `lockout_radius_meters` | slider 50-500, step 10 | 150 | Both |

### J. Router filters (S:628-660)

| ID | Label | Text | Field / key | Control | Default |
| --- | --- | --- | --- | --- | --- |
| J1 | "Voice Fire / EMS Routers" | "Fire apparatus and ambulance routers (by their network name) are listed on the HUD. Turn on to also hear them." | `voiceEmergencyRouters` / `voice_emergency_routers` | switch | off |
| J2 | (list) | empty "No networks marked "not police". Use the bus button on a router alert to add one."; else "Marked "not police" (never alert):" | `civilianSsids` / `civilian_ssids` (play: in `sentinel_r8_secrets`) | name + `Remove`; added from the HUD only | empty |

### K. Crowd reports (S:662-732)

Title: play `CROWD REPORTS`, lab `CROWD / SABRE ALERTS`.

| ID | Label | Text | Field / key | Control and range | Default |
| --- | --- | --- | --- | --- | --- |
| K1 | "Live Police Reports" | "Status: {crowdStatus}" + lab "Uses your installed SABRE plugin (e.g. SABRE Plus). {app} only speaks the open SABRE protocol; the plugin chooses the crowd source." Play: see section 6 | `crowdEnabled` / `crowd_sabre_enabled` | switch through `onToggleCrowd` | play **off**, lab **on** |
| K2 | "Lookahead Radius" | "{0.0} mi" | `crowdRadiusMiles` / `crowd_radius_miles` | slider 1-5, step 0.5 | 3.0 |
| K3 | "Same-Road & Direction Filter" | "Mutes side-street and opposite-direction reports (they stay on the HUD and map, dimmed) while nearby intersections stay active. Road lookup uses the Android Geocoder." | `crowdSameRoadOnly` / `crowd_same_road_only` | switch | on |
| K4 | "Quiet While Parked" | "After about a minute stopped, crowd reports more than a quarter mile away are shown but not voiced or beeped. Normal alerts resume as soon as you drive off." | `crowdParkedQuiet` / `crowd_parked_quiet` | switch | on |

### L. Police aircraft (S:734-814, key field S:1587-1639)

| ID | Label | Text | Field / key | Control and range | Default |
| --- | --- | --- | --- | --- | --- |
| L1 | "ADS-B Aircraft Alerts" | Status badge + "Warns of known and likely law-enforcement aircraft overhead, from public ADS-B data. Needs internet and a GPS fix." | `adsbEnabled` / `adsb_enabled` | switch | **on** (play: the first-run page sets it) |
| L2 | "Search Radius" | "{n} mi" | `adsbRadiusMiles` / `adsb_radius_miles` | slider 5-25, step 1 | 15 |
| L3 | "Max Altitude Ceiling" | "{n,nnn} ft MSL" | `adsbMaxAltitudeFt` / `adsb_max_altitude_ft` | slider 2,000-15,000, step 500 | 8,000 |
| L4 | "adsb.lol API Key (optional)" / "(saved)" | "Without a key, adsb.lol allows roughly 500 requests a day (about 4 hours of driving)" + play ". After that, aircraft alerts pause. " or lab "; {app} then falls back to airplanes.live automatically. " + "The key stays on this phone, outside backups and exports." | `adsbApiKey` / `adsb_api_key` in `sentinel_r8_secrets` | masked field, `SAVE KEY`, `CLEAR` | empty |

### M. Advanced direction & ranging (S:816-956), lab only

| ID | Label | Text | Field / key | Default |
| --- | --- | --- | --- | --- |
| M1 | "Wi-Fi One-Sided RTT" | SUPPORTED / UNAVAILABLE. "Active Ranging: transmits 802.11 frames to compute ~2–4m closing velocity against patrol routers. Off by default for 100% passive scanning." | `wifiRttEnabled` / `wifi_rtt_enabled` | off |
| M2 | "Uniden R8 / R8w BLE Bridge" | Status badge. "Pair your R8@XX detector in Android Bluetooth settings to fuse live Ka/K/Laser arrows into {app}'s HUD. Radar audio stays on the R8 to prevent double-beeps." | `unidenR8Enabled` / `uniden_r8_enabled` | off |
| M3 | "Send Mute to R8 (experimental)" | see section 6 | `r8HardwareMuteEnabled` / `r8_hardware_mute_enabled` | off |
| M4 | "Master Mute also mutes current R8 alert" | "Switching Master Mute on mutes the alert the R8 is sounding, once. Switching it off sends nothing." | `r8MuteWithMasterMute` / `r8_mute_with_master_mute` | off |
| M5 | "Auto-mute locked-out R8 alerts" | "R8 alerts inside a {short name} lockout (same band and frequency) are muted on the R8. Never Laser." | `r8AutoMuteLockedOut` / `r8_auto_mute_locked_out` | off |

### N. Field diagnostics (S:958-1029), lab only

| ID | Label | Text | Field / control |
| --- | --- | --- | --- |
| N1 | "Drive Log (CSV)" | "Records every BLE / Wi-Fi observation with GPS, plus crowd/SABRE status, to a local file. Off by default; uses storage." | `driveLogEnabled` / `drive_log_enabled`, switch, off |
| N2 | `SHARE DRIVE LOG` | toast when there is none | share sheet, newest file |
| N3 | `CAPTURE RAW RF` | "CAPTURE RAW RF saves the last 45 s of every BLE packet (MAC, name, UUIDs, manufacturer bytes) and Wi-Fi result (BSSID, SSID, frequency, vendor IEs). Tap it within about 30 s of passing a patrol car." | same action as on the HUD and in Logs |
| N4 | `DELETE DRIVE LOGS` | "{n} MB on this phone. Kept: newest 14 days, 200 MB at most." | off at 0 bytes; asks first |

### O. Signature list (S:1031-1108, row S:1695-1788, dialog S:1790-2021)

Title: play `WHAT IT LISTENS FOR`, lab `RF SIGNATURE CATALOG`.

| ID | What | Storage | Edition |
| --- | --- | --- | --- |
| O1 | 22 built-in rules, one switch each: 8 patrol equipment (Bluetooth), 8 routers and in-car computers, 6 plate cameras. Second line: play the maker, lab the matching details | database, `setBuiltInRuleEnabled`; only "off" is stored | Both |
| O2 | Custom rules: switch, delete (asks first), red note if the name pattern is unsafe | database | lab |
| O3 | `ADD RULE`: name, vendor, address prefixes, name pattern, service UUIDs, maker IDs, confidence, radios, category. Save needs a name, no errors, and at least one of the four match fields | database | lab |

### P. About & Privacy (S:2306-2364)

Shown only when the edition has a policy address (S:1110), so **play only**. Version line, `PRIVACY POLICY` (browser), `DATA SOURCES & LICENSES` (full-screen dialog), `DELETE ALL LOCATION DATA` (off while scanning; asks first).

### Messages that appear only sometimes

| Where | Text |
| --- | --- |
| S:255, battery not OK | "Battery optimization can stop scans during long drives. Open the list, pick {app} and choose "Unrestricted" / "Don't optimize"." |
| S:175, 1175, permission refused (toast) | "Wi-Fi ranging needs the Nearby devices permission." (lab) / "Choosing your car needs the Nearby devices permission." |
| S:1458, 1462, car picker | "{app} needs the Nearby devices permission and Bluetooth on to list paired devices." / "No paired devices. Pair the phone with your car first (Settings > Connected devices)." |
| S:2283, preview (toast) | "No English voice is installed on this phone" (play) |
| S:972, 992-994, drive logs (lab) | "No drive log yet: enable it and drive." / "Delete Drive Logs?" "This permanently deletes every drive log on this phone ({n} MB). Share any you need first." |
| S:1115-1116, custom rule (lab) | "Delete Custom Rule?" ""{name}" will stop matching. This cannot be undone; switch it off instead to keep it." |
| S:1760, custom rule (lab) | "Name pattern not used: nested repetition can freeze scanning. Delete and re-add it simplified." |
| S:946-952, R8 mute result (lab) | `r8MuteStatus` from the service, in amber under M3-M5 |
| Toasts | "Profile saved", "Export failed: ...", "Import failed: ...", "Imported: {n} lockouts{lab: , {n} custom rules}", "Location data deleted", "Could not delete everything. Try again." |

### Stored settings with no control in Setup

`masterMuted` / `master_muted` (HUD, tile, widget, shortcut, notification) and `overlayX`, `overlayY` (dragging the mini display).

### First run (play only)

| Page | Content | Buttons | Writes |
| --- | --- | --- | --- |
| 0 "Welcome to {app}" (FR:74-94) | what it does, drive first, obey the law, it will be wrong | `I UNDERSTAND` | `first_run` / `safety_notice_v1_accepted` |
| 1 "Your location and data" (FR:96-138) | location text, what leaves the phone, 2 switches (Aircraft **on**, Crowd **off**), what stays, policy link | `AGREE AND CONTINUE`, `NOT NOW` | agree: `adsbEnabled`, `crowdEnabled`, `privacy_disclosure_v1_accepted`. Not now: removes the agreement, crowd off, closes the app |
| 2 "Permissions" (FR:140-145) | location, nearby devices, notifications | `CONTINUE` | launches Android's prompts; done whatever the answers |

Back goes one page back and never counts as agreement. There is no "step 2 of 3". If the app is closed after page 1 was agreed to, page 2 is not shown again; the location dialog in `SharingDialogs.kt` covers that case at START.

## 4. What depends on what

`UI` = the screen shows or enforces it today. `hidden` = true in the engine, but Setup says nothing.

| Setting | Depends on | Shown? | Source |
| --- | --- | --- | --- |
| I2 Volume | off when I1 is VISUAL ONLY | UI | S:457 |
| I15 Quiet Ride speed | I3 | UI | S:597 |
| K2 Crowd radius | K1 | UI | S:708 |
| K3, K4 | K1 (no effect without it) | **hidden**, stay enabled | S:716-730 |
| F7 Remember reports | K1 | **hidden** | `DriveHistory.kt:71` |
| L2, L3, L4 field and SAVE | L1 | UI | S:787, 800, 810 |
| L4 CLEAR | a saved key; works with L1 off | UI | S:1626 |
| B2 Mini display | B1 permission, scanning, app in background | half: badge, but the chips stay enabled | `FloatingMiniHudController.kt:77-91` |
| B2 | hidden while F6 is on and Android Auto is connected | **hidden** (said only at F6) | same, line 82 |
| C2, C3 | C1. Turning one on without a car opens the picker, then applies it. Clearing the car turns both off | UI | S:1187-1194, 1241-1262 |
| C4 | paused while the car's Bluetooth is connected; play has a fixed 30 min limit that ignores Bluetooth | text | `AutoScan.kt:19-81` |
| D1 | Android 16+, and Android's own permission | UI | S:1350-1383 |
| D2, E3, B2 "alerts only", D1 | follow the **top** alert, so a type silenced in G5 never triggers them | **hidden** | `ThreatFusionEngine.kt:806-819` |
| D2 | not while master mute is on | **hidden** | `LiveAlerts.kt:85` |
| G1-G3, G6 | matter only in VOICE+TONES | **hidden**, stay enabled in TONES ONLY and VISUAL ONLY | `SentinelAudioEngine.kt:223` |
| G3 | always FULL while F6 is on and Android Auto is connected | said only at F6 | `VoiceStyle.kt:13` |
| G6 Preview | ignores I2 volume, I4 routing, I1 and master mute | **hidden** | S:2286-2296 |
| I11 Spoken readiness | VOICE+TONES, not muted, volume above 0 | **hidden** | `SentinelAudioEngine.kt:307-308` |
| I13 Reduced motion | I14 can also turn motion down by itself | **hidden** | `HudScreen.kt:155` |
| F3, F4, F5 | M2 (in a different block) | text at F3 only | S:2128-2150 |
| F1 or F3 | either one saves R8 alerts | **hidden** | `DriveHistory.kt:69` |
| M1 | hardware support or already on; asks for Nearby devices when turned on. The badge says UNAVAILABLE until the scan service has run once, because only the service checks | UI, misleading | S:854-858, `SentinelScanService.kt:1244` |
| M3 | shown only when M2 is on | UI | S:923 |
| M4, M5 | shown only when M3 is on | UI | S:932 |
| P Delete | scan stopped | UI | S:2353 |

## 5. Problems

### Grouping

1. **A setting and its value are far apart.** I3 (switch) at S:464, I15 (its speed) at S:592, with 9 rows between them in play and 11 in lab.
2. **`AUDIO & FILTERING` is a junk drawer.** Of 17 controls in lab (15 in play), 5 are about sound (I1-I4, I15). The rest: 5 alert kinds (I5-I9), 3 HUD items (I10, I12, I13), 1 spoken status (I11), 1 battery (I14), 1 reception (I16), 1 muting (I17).
3. **`DRIVE HISTORY` holds Android Auto (F6), a HUD card (F2) and a crowd setting (F7).** Only F1 is drive history.
4. **Sound is in two blocks** with Backup between them: Voice is 7th, Audio 9th. "Sound for" (G5) is under Voice but also silences tones.
5. **The R8 is in two blocks** (M and F), 7 controls, and F3-F5 stay enabled with the bridge off.
6. **Crowd is in two blocks**: K1-K4 and F7.
7. **"Make it stop" is in four places**: lockout radius (I17), not-police networks (J2), rule switches (O1), and the lockout list itself, which is in Logs.
8. **Order follows build history, not use.** Backup, rarely needed, comes before volume. Source switches are 11th and 12th.
9. **The permission card takes the first screen forever**, even when everything is granted.
10. **Names drift.** "Muted places" (delete dialog), "GPS lockouts" (backup), "GPS Lockout Radius" (slider) are one thing. So are "not police", "civilian Wi-Fi" and "bus button". The first-run page and the policy say "Aircraft alerts" and "Crowd reports"; Setup says "ADS-B Aircraft Alerts" and "Live Police Reports". The tab is "Setup", but the HUD toast says "undo in Settings" (`MainActivity.kt:426`).
11. **Lab has no version number, license page or delete button** (S:1110). A bundled font needs its license to be reachable there too.

### Reading and use

12. **Walls of 11 sp monospace.** 33 uses of `SettingSwitchRow`, each with its full text always shown; the longest has about 50 words.
13. **"Min RSSI Sensitivity" runs backwards**: further right means fewer signals heard.
14. **Radio-button chips and multi-select chips look the same** (`AudioModeChip` is used for I1, B2, E1, C4, G3 and for G5).
15. **Raw engine names** such as `en-us-x-iob-local` are the voice names people see (S:2202, 2218).
16. **The default speech rate cannot be set again.** It is 1.12; the slider saves 1.10 or 1.15. There is no reset anywhere in Setup.
17. **A mini-display mode can be picked while the permission is missing**, and then nothing happens.
18. **Lab says "UNTHROTTLED / OK" when not scanning**; play already says NOT CHECKED YET (S:205-211).

### Accessibility

19. **Switches have no name for TalkBack.** The label and the `Switch` are separate, and only the switch can be tapped (S:2030-2047). First run already does it right with `toggleable` (FR:211-231).
20. **Sliders have no name or spoken value** (S:1674-1691).
21. **Crowd radius may be stuck under TalkBack [C].** A step without `steps` is 1/20 of the range, 0.2 mi, which rounds back to the same half mile. Test on a device.
22. **Chips have no role or selected state, and are about 28 dp high [C]** (8 dp padding, 9 sp text, S:1563-1580).
23. **Chips clip at large text [C].** At font scale 2.0 "VOICE+TONES" needs about 136 dp and has about 108 dp on a 412 dp phone; one line, no ellipsis. Setup follows the full system font size.
24. **Section titles are not headings** (S:1513). In first run and Licenses they are.
25. **An "off" switch almost disappears.** Its thumb is `outline` #262D36 on Material's default track #36343B: 1.13:1 [C]. The need is 3:1.
26. **`TextDim` text fails AA**: 3.91:1 on the card, 3.58:1 on a raised card [C]. Used for the night-mode text (S:1313) and the backup text (S:2404).
27. **Dialogs have two backgrounds.** The car picker, both sharing dialogs and the keep-running dialog use Material's default container, because `SentinelTheme.kt:127-150` sets no `surfaceContainer` colors; the others set `ElevatedCard`.

### Engineering

28. **The whole `hudState` is passed in**, so every visible card is rebuilt each second while scanning. Setup needs 9 of its fields.
29. **A speech engine is started each time the Voice card scrolls into view**, and shut down when it leaves (S:2177-2195).
30. **A half-typed API key is lost when the aircraft card scrolls away** (`remember` inside a lazy item, S:1593).
31. **Settings use pieces that live in other screens' files**: `StatusBadge` and `openDeveloperOptions` in `HudScreen.kt`, `captureAndShareRawRf` and `shareExportFile` in `SightingsLogScreen.kt`. This collides with the HUD split unless it goes first.

## 6. Texts whose meaning is locked

Rule from the project brief: meaning stays; wording may be tightened, and every change is reported. `play/data-safety.md:44` says the policy, the first-run page, the dialogs and the store description must agree: change one, change all four.

### 6.1 Consent and privacy (play)

| Where | Text (quoted) | What must survive |
| --- | --- | --- |
| FR:79-81 | "...helps you stay aware of traffic enforcement while you drive. It listens for radio signals given off by patrol-car equipment and license-plate cameras, and can add police aircraft and crowd reports." | what the app is |
| FR:83 | "Set it up while parked. Let it speak, and keep your eyes on the road." | safety |
| FR:86-87 | "Follow every traffic law and speed limit. Rules about driving aids differ from place to place, so check yours. Never use this app to find, follow or get in the way of police officers." | all three sentences |
| FR:91-92 | "It misses vehicles that give off no signal, and it can mistake a bus, tow truck or business for a patrol car. No alert does not mean no police." | both limits |
| FR:106-108 | "{app} collects your precise location while a scan is running, including when the app is in the background or the screen is off, and while its map is open, to show your speed, place alerts around you and remember the places you mute. A scan runs only after you start it. It ends when you stop it, or after about 30 minutes without driving." | the word "collects", precise, background, screen off, map, purpose, start and end |
| SD:21-22 | "Each alert is saved on this phone with its place, your speed and the time, and saved places are used to warn you on later drives." | what is saved, and the use on later drives |
| FR:113-115 | "• Map: when you open it, the area it shows goes to the map provider, Stadia Maps. It opens centered on your location, so this shows them where you are.\n• The two features below, while they are switched on." | receiver named; "shows them where you are" |
| FR:119-120 | "Sends your approximate location (rounded to about 2 miles) to the public aircraft feed adsb.lol every 15 to 30 seconds during a scan." | approximate, 2 miles, receiver, how often |
| SD:15-18 | "Only for people who installed a separate crowd-report plug-in app. Gives that app your precise location every 30 seconds during a scan. It has its own privacy terms. Once the plug-in answers, your precise location also goes to your phone's address service (Google on most phones) to match reports to your road. The Same-Road filter in Setup turns that part off." | all of it. A test needs "address service" and "precise location" |
| FR:130-131 | "Everything {app} hears, and your alert history. There is no account, no advertising and no analytics, and we have no server that receives your data. You can delete the history in Setup." | all of it, and "in Setup" must stay true |
| SD:25-29 | the location dialog, ending "The map, aircraft alerts and crowd reports send a location off your phone while you use them. The privacy policy in Setup says what goes where." | same as FR:106-108. A test needs "background" and "saved on this phone" |
| FR:142-144 | "Android only allows radio scans for apps that may use precise location." / "To hear Bluetooth signals. {app} listens; it does not pair with or control those devices." / "To show that a scan is running, with buttons to mute and stop it." | the reason for each permission |

Also locked on these pages, as behavior: the data page comes **before** any Android prompt; Aircraft starts on and Crowd starts off; only its own button counts as agreement; `NOT NOW` stays as easy to find as it is; the crowd dialog appears **every** time it goes from off to on. The button names `I UNDERSTAND`, `AGREE AND CONTINUE`, `CONTINUE` are in the video shot list (`play/fgs-declarations.md:38-39`) and the reviewer notes (`play/reviewer-access.md:7`). A change of case is fine; a change of words means editing both.

### 6.2 Setup

| Where | Text (quoted) | Edition |
| --- | --- | --- |
| S:685-687 | "Optional. Works with a compatible SABRE crowd-report plug-in that you install separately. While this is on, the plug-in gets your precise location every 30 seconds during a scan; its own privacy terms apply. {app} has no crowd service of its own." | play |
| S:719 | "Road lookup uses the Android Geocoder." (the only mention in Setup that position goes to the address service) | Both |
| S:1074-1076 | "These are fitted to vehicles and roadside cameras. Equipment recognized as something an officer may be carrying is not listed, placed on the map or saved: it only gives a short "Police activity nearby" notice for the general area, and only while you are driving. Switching a rule off switches off its notice too." | play |
| S:1209-1210 | "Optional. {short name} can remind you to start when your phone connects to the car's Bluetooth, and stop when you leave. A scan never starts by itself." | play |
| S:1238 | "Shows a notification when the phone connects to the car's Bluetooth. Tap it to start scanning." | play |
| S:1291 | " A scan always ends after {30} minutes without driving." | play |
| S:1630-1634 | the key: daily limit, what happens after it, "The key stays on this phone, outside backups and exports." | Both |
| S:2118 | "Kept 90 days on this phone." | Both |
| S:2160-2161 | "Keeps the police reports your crowd plug-in delivered (place, time, type) on this phone for 90 days, for the history map and trip summaries. Check that this fits your plugin's terms." | Both |
| S:2319-2320 | "This permanently deletes your alert history, trips, saved reports, muted places and stored map images from this phone. Your settings stay. It cannot be undone." | play |
| S:2336 | "Your alert history stays on this phone." | play |
| S:2358 | "STOP THE SCAN TO DELETE LOCATION DATA" / "DELETE ALL LOCATION DATA" | play |
| S:2400-2402, 2428, 2433-2434 | what a backup holds and leaves out; importing adds; sharing choices never change | Both |
| S:926-928 | "Tapping Mute on an R8 alert also mutes it on the R8. {short name} only ever sends Mute: it never unmutes the R8 or overrides its own mute, auto-mute or Quiet Ride, and sends nothing when unsure. The command is untested on most firmware: turn on the Drive Log first." | lab |
| S:935, 941 | "...mutes the alert the R8 is sounding, once. Switching it off sends nothing." / "...muted on the R8. Never Laser." | lab |
| S:847 | "Active Ranging: transmits 802.11 frames..." (the only setting that makes the phone transmit to equipment) | lab |

**Keep word for word:** LD:41-105 (map, aircraft and license credits, the MIT text, the trademark note). New fonts and icons are added as new entries. The object must stay `com.sentinelr8.ui.settings.Licenses`, and `SharingText` in `ui.onboarding`: `PlayEditionTest` reads both.

**These locked texts must never be folded behind a "more" link**: S:685-687, 719, 1074-1076, 1209-1210, and 2319-2320.

### 6.3 Raise with the owner; do not just change

1. **Aircraft switch (S:766-767).** In play it starts sending an approximate location to adsb.lol, and the text does not say so. The first-run page does (FR:119-120), and the comment at E:94-98 says sharing is switched on "only behind a text that says so". Someone who said no at first run and turns it on later is not told. Suggested: show the FR:119-120 sentence under the switch in play. That adds text only.
2. **S:719** says "Android Geocoder"; the policy and first run say "your phone's address service (Google on most phones)". Suggested: use the policy's words.
3. **LD:41-51** credits Stadia Maps. Lab uses OpenStreetMap's own tiles (E:74), so if lab gets a license page this entry needs a lab version.

## 7. Proposed structure

### Alternatives

| Option | For | Against | Verdict |
| --- | --- | --- | --- |
| 1. Keep one scroll, reorder, add a jump bar | least code; nothing is hidden | still about 65 switches and sliders in one list; no room for calm type at large text | no |
| 2. **Home + one page per topic + search** | each page fits 1-2 screens; the home doubles as a status board; two panes in landscape | one more tap; needs Back handling | **yes** |
| 3. Basic / Advanced switch | very short first view | needs a new stored setting; people cannot guess which side something is on | no |

### Pages

IDs refer to section 3. Every stored setting appears exactly once: 43 in play, 55 in lab.

| Home group | Page | Contents, in order | Stored settings (play / lab) |
| --- | --- | --- | --- |
| (top) | **status row** | "Ready to scan", or only the problems: A1-A3 missing, A6 not OK, A4 (lab: throttled; play: Wi-Fi scanning off during a scan). Opens Phone setup. A missing overlay permission is **not** a problem here: B2 starts at ALERTS ONLY, so every new user would see a warning. The Display page says it instead | - |
| Sources | **Radio signals** | O1 in 3 groups (patrol equipment, routers, plate cameras) with S:1074-1076 on top; J1; I16; O2 and O3 (lab) | 2 / 2 |
| | **Crowd reports** | K1, K2, K3, K4, F7 | 5 / 5 |
| | **Aircraft alerts** | L1, L2, L3, L4 | 4 / 4 |
| | **Uniden R8** (lab) | M2; then Muting: M3, M4, M5; then Extras: F4, F3, F5 | 0 / 7 |
| Alerts | **Sound and voice** | I1, I2, I4; Quiet Ride: I3 + I15 together; G5; I11; link to Voice | 7 / 7 |
| | - **Voice** (second level) | G1, G2, G3, G4, G6 | 4 / 4 |
| | **Extra alerts** | I5, I7, I8, F2; lab also I6, I9 | 4 / 6 |
| | **Muted places and networks** | I17, link to the lockout list in Logs, J2 | 2 / 2 |
| Screen and car | **Display** | On the main screen: E1, I13, E3, E2, I12, I10. Outside the app: B1 + B2, D1 (lab), D2 | 8 / 9 |
| | **Car** | C1, C2, C3, C4, F6 | 5 / 5 |
| App | **Phone setup** | A1-A9, B1 again as a status line, I14 | 1 / 1 |
| | **Drive history and backup** | F1, H1, H2 | 1 / 1 |
| | **Lab tools** (lab) | N1-N4, M1 | 0 / 2 |
| | **About & Privacy** | P, always last. Play only until the owner decides (section 9) | - |

Why Voice is the only second level: opening it is a natural moment to start the speech engine, and leaving it to stop it (problem 29).

### Row rules

- A home row shows its current value: "Voice and tones, 85%", "Off", "150 m", "2 on". It reads existing state and stores nothing.
- Crowd, Aircraft and R8 rows have two targets: the text opens the page, the switch switches. The crowd switch still opens the consent dialog in play.
- Each setting shows one line. Longer text opens under the row on tap, except the texts in 6.2 that may not be folded.
- A setting that has no effect right now is dimmed **and says why** ("Needs voice", "Turn on crowd reports first"). Its stored value is shown and kept. Do not write a new value because a parent is off.
- Do not hide children, except M3-M5, which hide today.

### Labels that would change (key and meaning do not)

| Now | Proposed | One visible line |
| --- | --- | --- |
| Alert Audio Mode | How alerts sound | Voice and tones / Tones only / Silent, on screen only |
| Quiet Ride Auto-Mute + Threshold | Quiet Ride | Below {15} mph, only high-confidence alerts sound |
| Alerts Through Car Audio | Play through car speakers | On: over the car, lowers music. Off: phone speaker |
| Sound for | Which alerts make sound | Off: listed on screen, never sounded |
| Pacing Alerts | Patrol car keeping pace | Says once when one has stayed with you for ¾ mile |
| Scene Alerts | Several patrol cars together | One card, said once |
| Patrol Spot Memory | Places seen before | Warns near places seen on 2 or more days |
| Encounter Recap | Recap after a patrol car | Closest distance and time, shown for 90 s |
| Min RSSI Sensitivity | Weakest signal to use | Left: hear more, more false alerts. Right: fewer, nearer signals |
| GPS Lockout Radius | Muted place size | How far around a muted place stays quiet |
| ADS-B Aircraft Alerts | Aircraft alerts | (the 6.3 sentence) |
| Live Police Reports | Crowd reports | (S:685-687) |
| Show Mini-HUD | Floating mini display | Off / Only during alerts / Always while scanning |
| Heat & Battery Saver | Heat and battery saver | Scans lighter when hot or low. Patrol detection never stops |

"Places seen before" must not be mixed up with "Seen Before" (I6), which play does not have. If that is too close, use "Regular patrol spots".

Texts elsewhere that name a place in Setup and need the same edit: `TripsPanel.kt:59` ("Setup > Drive History"), `MainActivity.kt:426` ("undo in Settings"), and the README (about 20 lines name a place in Setup). `RadarMapScreen.kt:465`, FR:131, SD:18, SD:29, `docs/privacy-policy.md:59` and `play/reviewer-access.md:12` stay true as long as the tab is called **Setup**, the last row is **About & Privacy**, the button is **Delete all location data**, and the crowd page has a **Same-Road** filter.

### Moving around

- `SettingsPage` is kept with `rememberSaveable`. `BackHandler` goes to the parent page, and is off on the home page, so Back leaves the app from there as today.
- Each page keeps its own scroll position (`rememberSaveableStateHolder`), as each tab does now.
- 720 dp or wider: home on the left, page on the right.
- Tapping the Setup tab again returns to the home page. That is a small edit in `MainActivity.kt`, later.

### Search

- A fixed list in code, one entry per setting and action, plus the 22 rule names. Nothing is stored, sent or logged.
- An entry is hidden when its edition does not have it, by the same `Edition` flag as the row.
- Matching: lower case, every typed word must be in the title, the visible line, or the other names. Titles rank first.
- Other names keep old words findable: ADS-B, SABRE, plugin, RSSI, dBm, lockout, mute, civilian, not police, bus, overlay, bubble, TTS, speech, ALPR, Flock, radar detector, OLED, dim, meters, key.
- A result shows its page name. Tapping it opens the page and scrolls to the row, marked with a still outline for 2 s.
- Nothing found: "No setting called "...". Try "sound", "night" or "crowd"."

## 8. Split plan

### Must not change (check each in review)

| # | Rule | Today |
| --- | --- | --- |
| 1 | Crowd on/off only through `onToggleCrowd`: consent dialog in play, and it clears live reports when turned off | S:695, `MainActivity.kt:245-248` |
| 2 | All other writes pass a function that copies the **current** settings, never a stored copy | `onUpdateSettings { it.copy(...) }` |
| 3 | A slider writes once, when the drag ends; same rounding and limits | S:1651-1684 |
| 4 | Turning on C2 or C3 without a car: pick first, then one write with both. Cancel writes nothing | S:1170-1262 |
| 5 | `CLEAR` in the car picker also turns C2 and C3 off | S:1189 |
| 6 | C4 in play has no OFF, and shows 30 for a stored 0 without writing it | S:1274-1286 |
| 7 | D1 below Android 16 shows off and writes nothing | S:1367-1368 |
| 8 | M1 asks for its permission only when turned on | S:855-858 |
| 9 | A saved API key is never shown; it is trimmed; `CLEAR` works with aircraft off | S:1592-1628 |
| 10 | Built-in rules: `setBuiltInRuleEnabled`. Custom rules: `saveCustomSignature`. Never the other way round | S:1087-1105 |
| 11 | After an import, the running scanner gets the new settings | S:2446-2447 |
| 12 | Delete all stays off while scanning; deletes ask first | S:2353, 1139-1157 |
| 13 | Import and export launchers and the current page survive the activity being recreated while the file picker is open | new risk with pages |
| 14 | No new preference keys, and no write on opening a page | - |

### Files and signatures

`ui/settings/` unless noted. Line counts are today's code before restyling.

```kotlin
typealias UpdateSettings = ((SentinelSettings) -> SentinelSettings) -> Unit

// SettingsAndSignaturesScreen.kt: the host only. Same name and parameters, so MainActivity is not touched.
@Composable fun SettingsAndSignaturesScreen(hudState: SentinelHudState, onUpdateSettings: UpdateSettings,
    onToggleCrowd: (Boolean) -> Unit, onRequestPermissions: () -> Unit, modifier: Modifier = Modifier)

// SetupStatus.kt: the 9 HUD fields Setup reads. Equal from second to second, so pages are skipped.
@Immutable data class SetupStatus(val scanning: Boolean, val wifiThrottled: Boolean, val wifiScanningOff: Boolean,
    val batteryUnrestricted: Boolean, val crowdStatus: String, val adsbStatus: String,
    val wifiRttSupported: Boolean, val r8Status: String, val r8MuteStatus: String?)
fun SentinelHudState.toSetupStatus(): SetupStatus

// SetupPermissions.kt
@Immutable data class SetupPermissions(val bluetooth: Boolean, val location: Boolean, val notifications: Boolean,
    val overlay: Boolean, val battery: Boolean)
@Composable fun rememberSetupPermissions(batteryHint: Boolean): SetupPermissions      // re-read on resume
@Composable internal fun rememberPermissionGate(permission: String, sinceSdk: Int, denied: String): (() -> Unit) -> Unit

// SettingsControls.kt: the only place that draws. Restyling happens here.
@Composable fun SettingsGroup(title: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit)
@Composable fun SwitchRow(title: String, line: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true, disabledReason: String? = null, details: String? = null, status: (@Composable () -> Unit)? = null)
@Composable fun SliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, format: (Float) -> String,
    onCommit: (Float) -> Unit, enabled: Boolean = true, disabledReason: String? = null, accessibilityStep: Float? = null)
@Composable fun <T> ChoiceRow(title: String?, options: List<Pair<String, T>>, selected: T?, onSelect: (T) -> Unit,
    enabled: Boolean = true, line: String? = null)                                    // one of several
@Composable fun <T> MultiChoiceRow(title: String, options: List<Pair<String, T>>, selected: Set<T>, onToggle: (T, Boolean) -> Unit)
data class SwitchState(val checked: Boolean, val onChange: (Boolean) -> Unit)
@Composable fun LinkRow(title: String, value: String?, onClick: () -> Unit, switch: SwitchState? = null)
@Composable fun ActionRow(title: String, line: String?, onClick: () -> Unit, enabled: Boolean = true, destructive: Boolean = false)
@Composable fun StatusLine(label: String, state: String, level: PillLevel)            // icon + word + color
@Composable fun ConfirmDeleteDialog(title: String, message: String, onConfirm: () -> Unit, onDismiss: () -> Unit)

// One file per section. (settings, status, callbacks) in; no repository, controller or speech engine inside.
@Composable fun PhoneSetupSection(permissions: SetupPermissions, status: SetupStatus, onRequestPermissions: () -> Unit)
@Composable fun MiniDisplaySection(settings: SentinelSettings, overlayGranted: Boolean, onUpdate: UpdateSettings)
@Composable fun CarSection(settings: SentinelSettings, onUpdate: UpdateSettings)          // + CarDevicePickerDialog
@Composable fun ChipAndWatchSection(settings: SentinelSettings, onUpdate: UpdateSettings)
@Composable fun DisplaySection(settings: SentinelSettings, onUpdate: UpdateSettings)
@Composable fun HistorySection(settings: SentinelSettings, onUpdate: UpdateSettings)
@Composable fun VoiceSection(settings: SentinelSettings, voices: List<VoiceOption>, onUpdate: UpdateSettings, onPreview: () -> Unit)
@Composable fun AudioFilteringSection(settings: SentinelSettings, onUpdate: UpdateSettings)   // cut up in step 5
@Composable fun RouterFiltersSection(settings: SentinelSettings, onUpdate: UpdateSettings)
@Composable fun CrowdSection(settings: SentinelSettings, crowdStatus: String, onToggleCrowd: (Boolean) -> Unit, onUpdate: UpdateSettings)
@Composable fun AircraftSection(settings: SentinelSettings, adsbStatus: String, onUpdate: UpdateSettings)
@Composable fun RangingAndR8Section(settings: SentinelSettings, status: SetupStatus, onUpdate: UpdateSettings)   // lab
@Composable fun DiagnosticsSection(settings: SentinelSettings, onUpdate: UpdateSettings)                         // lab
@Composable fun BackupSection()                                                           // keeps its two launchers
@Composable fun AboutSection(scanning: Boolean, onDeleteAll: () -> Unit)
fun LazyListScope.signatureItems(builtIn: List<SignatureRule>, custom: List<SignatureRule>, actions: RuleActions)
@Composable fun CustomRuleDialog(onDismiss: () -> Unit, onSave: (SignatureRule) -> Unit)  // lab

@Stable interface RuleActions { fun setBuiltIn(id: String, on: Boolean); fun setCustom(rule: SignatureRule, on: Boolean)
    fun delete(rule: SignatureRule); fun add() }

// VoicePreviewer.kt: the only owner of a TextToSpeech in Setup.
data class VoiceOption(val name: String, val label: String)       // name is stored; label is what people read
@Composable fun rememberVoicePreviewer(): VoicePreviewer           // starts on enter, shuts down on leave

// SettingsPages.kt (step 5), SettingsHome.kt (step 5), SettingsSearch.kt (step 7)
enum class SettingsPage(val parent: SettingsPage?) { HOME(null), PHONE(HOME), RADIO(HOME), CROWD(HOME), AIRCRAFT(HOME),
    R8(HOME), SOUND(HOME), VOICE(SOUND), EXTRA(HOME), MUTED(HOME), DISPLAY(HOME), CAR(HOME), HISTORY(HOME), LAB(HOME), ABOUT(HOME) }
data class SettingEntry(val id: String, val page: SettingsPage, val title: String, val line: String,
    val otherNames: List<String>, val fields: Set<String>, val available: Boolean)
object SettingsSearch { val entries: List<SettingEntry>; fun find(query: String): List<SettingEntry> }   // plain Kotlin

// ui/onboarding/FirstRunPages.kt: the three pages without state, so each can be rendered in a test.
@Composable fun SafetyPage(onUnderstand: () -> Unit)
@Composable fun DataPage(aircraft: Boolean, crowd: Boolean, onAircraft: (Boolean) -> Unit, onCrowd: (Boolean) -> Unit,
    onAgree: () -> Unit, onDecline: () -> Unit, onPolicy: () -> Unit)
@Composable fun PermissionsPage(onContinue: () -> Unit)
```

| New file | From (S lines) | Lines, about |
| --- | --- | --- |
| `SettingsControls.kt` | 1138-1157, 1496-1583, 1641-1693, 2023-2072 | 210 |
| `SetupPermissions.kt`, `SetupStatus.kt` | 148-172, 1395-1418, 2074-2106 (without the rule helpers) | 120 |
| `PhoneSetupSection.kt` | 186-318 | 135 |
| `MiniDisplaySection.kt` | 320-388 | 70 |
| `CarSection.kt` | 1159-1296, 1420-1494 | 215 |
| `ChipAndWatchSection.kt`, `DisplaySection.kt` | 1298-1393 | 95 |
| `AudioFilteringSection.kt` | 420-626 | 205 |
| `RouterFiltersSection.kt`, `CrowdSection.kt` | 628-732 | 105 |
| `AircraftSection.kt` | 734-814, 1585-1639 | 135 |
| `RangingAndR8Section.kt`, `DiagnosticsSection.kt` | 816-1029 | 215 |
| `SignatureSection.kt` | 1031-1108, 1695-1788 | 175 |
| `CustomRuleDialog.kt` | 1790-2021, 2074-2080 | 240 |
| `HistorySection.kt`, `BackupSection.kt`, `AboutSection.kt` | 2109-2166, 2306-2460 | 215 |
| `VoiceSection.kt`, `VoicePreviewer.kt` | 2168-2304 | 140 |
| host (what is left) | 121-184, 1113-1136 | 100 |

### Order

| Step | What | Who | Done when |
| --- | --- | --- | --- |
| 0 | Renders of today's Setup and first run, both editions, scale 1.0 and 2.0 | render agent | PNGs saved as the baseline |
| 1 | Move `StatusBadge`, `openDeveloperOptions` and the two sharing helpers to neutral files. **Before the HUD and Logs splits start** | 1 agent | both editions compile; no pixel changes |
| 2 | Cut out `SettingsControls.kt`, `SetupPermissions.kt` | 1 agent | no pixel changes |
| 3 | Cut out the section files, code unchanged | same agent (all edits hit one file) | no pixel changes; host about 100 lines |
| 4 | Take the repository, controller and speech engine out of the sections; pass `SetupStatus` instead of `hudState` | same agent | sections render without a service; section 8 rules 1-12 checked |
| 5 | Pages, home, Back; cut `AudioFilteringSection` up by the table in section 7 | 1 agent | a test finds every settings field on exactly one page; import survives a rotation with the picker open |
| 6 | Restyle: `SettingsControls.kt` first and alone, then one agent per section file | parallel | renders at 1.0, 1.3 and 2.0; nothing clipped; each control has a name, a role and a value |
| 7 | Search | 1 agent | the entry test below passes |
| 8 | Texts outside Setup (section 7), README, report of every locked wording change | 1 agent | list handed to the owner |

**Tests worth adding** (plain JVM, both editions):

- Every field name in `SentinelSettings.serializer().descriptor`, plus `adsbApiKey` (it is `@Transient`, so not in the list), minus `masterMuted`, `overlayX`, `overlayY`, is covered by exactly one entry group. `available` must agree with what `Edition.sanitize` turns off.
- `find("ADS-B")`, `find("lockout")` and `find("sabre")` return the right pages.
- The car picker, rounding and "shown versus stored" rules (3-7) as small pure functions with tests.

Tests that must keep passing unchanged: `PlayEditionTest`, `LabEditionTest`, `ProfileBackupTest`, `RepositoryHelpersTest`.

Rendering notes: `BackupSection`, `CarSection` and the permission gate use activity-result launchers, and Voice uses a speech engine. Give each a stateless inner function, or the JVM renders will fail or need fakes.

## 9. Questions for the owner

1. Say what the aircraft switch sends, next to the switch, in play? (6.3, recommended yes)
2. Give lab an About page: version, licenses (needed for a bundled font), and also "Delete all location data"? The first two are display only; the delete button would be new to lab.
3. A "Reset to 1.12x" for speech rate? It writes a value nobody can reach today, so it counts as behavior.
4. Should `PREVIEW` play at the chosen volume and through the chosen speaker? Also behavior.
