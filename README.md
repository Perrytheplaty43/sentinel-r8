# Sentinel R8

An Android (Kotlin + Jetpack Compose) BLE & Wi-Fi patrol and ALPR signal radar for unrooted phones, made to run beside a radar detector. Detection works offline; the map, aircraft and crowd layers need a connection.

> **Two editions share this code.** This README describes **`lab`** ("Sentinel R8"), the experimental build for sideloading. **`play`** is **Harkway**, prepared for Google Play: no radar-detector bridge, never lists, maps or saves equipment that an officer may be carrying, coarser aircraft queries from one feed, no custom rules, no Wi-Fi ranging, no Seen Before, shortened patrol-car addresses, plainer wording. See [Building & Installing](#building--installing), the [privacy policy](docs/privacy-policy.md), [RELEASE.md](RELEASE.md) and [`play/`](play/) for the store material.
>
> Independent project. Product and company names here belong to their owners and are used only to say what the app recognizes or works with.

---

## Features

### 1. On-Device RF Detection (BLE 5.0 + High-Frequency Wi-Fi)
- **Continuous BLE 5.0 Scanning:** Low-latency aggressive scanning with Extended Advertising / Coded PHY support and automatic 25-minute scan cycling to prevent Android's 30-minute opportunistic downgrade on long highway trips.
- **Screen-off BLE (Android 13+):** Android pauses unfiltered BLE scans while the screen is off. Sentinel R8 then scans with catch-all advertising-data filters, so name and OUI rules (and the raw capture) keep working with the phone in a pocket. This costs some battery with the screen off. Older Android versions only match manufacturer-ID / service-UUID rules with the screen off.
- **High-Frequency Wi-Fi Scanning:** 3-second sweep loop (when Wi-Fi scan throttling is disabled in Developer Options) with real `ScanResult.timestamp` age filtering so stale cached entries never linger on the HUD. A result that arrives late is placed where the car was when it was received (from a 90 s location history), not where the car is now.
- **One Router, One Alert:** The 2.4 / 5 GHz radios of one router (consecutive BSSIDs) are tracked as one device: one alert, one log row, and more samples for direction.
- **Weak Single BLE Packets:** A BLE hit weaker than -90 dBm is shown on the HUD but only alerts once a second packet arrives within 5 s.
- **Verified Patrol & ALPR Signature Catalog:**
  - **Mobile Patrol BLE & Dual-Radio:** Axon Enterprise (`0x034D` BT SIG Company ID, `FE6B`/`FE6C`/`FC81` Service UUIDs, `00:25:DF` BLE+Wi-Fi OUI, `BWCDEVICE` payload tag), WatchGuard Video (`00:1D:96`), Motorola Solutions, Stalker Radar (`1C:82:59:D`), Kustom Signals (`58:E8:76:C`), Federal Signal (`08:3C:03:0`), Utility BodyWorn/RocketIoT (`00:16:ED`), Digital Ally (`00:23:BD`), Safe Fleet / Coban, Pro-Vision, i-PRO / Arbitrator, Whelen/SoundOff.
  - **In-Car Fleet Routers & MDTs:** Ericsson Cradlepoint (`00:30:44`, `00:E0:1C`), Sierra Wireless / Semtech AirLink (7 verified OUIs), Peplink, Digi, Getac, Panasonic Toughbook.
  - **Fixed & Mobile ALPR / Surveillance:** Flock Safety (`B4:1E:52`, Accessory GATT UUID `E8CCBB38-9532-46A8-9FE5-1814DF172E6F`, `FS Ext Battery` / `Penguin` / `0x09C8` battery pack), Genetec AutoVu (`0C:BF:15`, `00:BF:15`), Vigilant / Motorola LPR, Leonardo ELSAG (`00:40:DE`), Verkada (`E0:A7:00`).
  - **Civilian SSID Denylist:** The generic router vendors (Cradlepoint, Sierra/AirLink, Peplink, Digi) sell far more to buses, retail and kiosks than to police. An OUI-only match whose SSID is clearly civilian (shuttle, transit, guest, store, POS such as `GLPOS`, `IoT`, etc.) is dropped. Hidden SSIDs, police-looking names (`PD`, `WSP`, `Patrol`, `Public Safety`, `Sheriff`...), ruggedized factory-default vehicle router names (`IBR900-xxx`, `R920-xxx`, `PEPLINK_xxxx`), name-evidence matches and custom rules are never filtered (while office/branch models like `E110`/`E300`/`IBR200` downgrade to HUD-only fleet routers).
  - **Fleet and Fire / EMS Routers:** Any other configured SSID on a generic router OUI (a fleet or company name) is listed on the HUD as a *Fleet Router* but never voiced or made the top alert. Fire apparatus and ambulance names (`...FD`, `EMS`, `Medic`, `ePCR`...) show with their own icon and a `FIRE / EMS` badge; **Setup → Router Filters → Voice Fire / EMS Routers** turns their callouts on. A patrol BLE unit (e.g. Axon) heard alongside lifts either back to a normal alert.
  - **"Not Police" Button:** The bus button on a router card (or a long press on **MUTE** in the floating mini-HUD) adds that SSID to your own civilian list, so it never alerts again. Remove entries in **Setup → Router Filters**.
  - **Custom Rules:** Add, toggle, or delete your own MAC OUIs, SSID/BLE regexes, Service UUIDs, or Manufacturer IDs in-app.

### 2. How Direction & Distance Estimation Works
Sentinel R8 fuses up to **3 independent directional tiers** into an Arrow Cluster (`▲` / `◀ ▶` / `▼` / `↕`) and a **4-mode honest Radar Canvas** (pinpoint blip, 2D uncertainty wedge, 1D directional arc, or 360° range ring — never fake random dots):

1. **Tier 1 — Exact GPS Bearing & Countdown (`EXACT_GPS`):**
   - **Crowd / SABRE Police Reports (Optional, bring your own plugin):** Sentinel R8 is a **SABRE host**, like Highway Radar and JBV1. It asks your installed SABRE plugin for crowd police reports 1–3+ miles around you and shows them with exact relative bearing and distance (`1.2 mi`, `420 ft`) on the Arrow Cluster, Radar Canvas and Map, with voice callouts. See [Crowd Alerts via SABRE](#crowd-alerts-via-sabre).
   - **Auto-Learned Known Local Sites (`KnownSiteIndex`):** Sentinel R8 saves peak-RSSI GPS coordinates of fixed ALPRs (e.g., Flock poles) locally in Room. On every repeat drive, it projects those exact coordinates **up to 800 m (0.5 mi) ahead completely offline**, displaying an exact countdown (`▲ 420 ft`) before RF is even in range and co-fusing with live RF once detected.
2. **Tier 2 — Single-Phone Kinematic RF & Hardware Telemetry (`KINEMATIC_RF`):**
   - **Weighted Quadratic Regression:** Combines your car's GPS velocity with timestamped RSSI samples over a speed-adaptive window to compute denoised signal strength, slope (`dRSSI/dt`), and curvature (`d²RSSI/dt²`), classifying **`▲ AHEAD`**, **`▲⚡ ONCOMING`**, **`◀ ▶ BESIDE / PASSING`**, **`▼ BEHIND`**, and **`⇄ PACING`** while moving (≥ 8 mph).
   - **Wi-Fi Direction:** Wi-Fi scans land only every few seconds, so Wi-Fi uses an 18 s window (30 s fallback). A clear, significant rise or fall across 3+ scans gives a low-confidence `AHEAD` / `BEHIND` arc that is never spoken. Signals near the sensitivity floor get no RSSI-derived direction.
   - **`PASSED` & `Signal lost`:** While moving (≥ 8 mph), a strong peak followed by an 8 dB (Wi-Fi) / 10 dB (BLE) drop marks a track `PASSED`, stops its beeps and announces the pass once. A track silent for 8 s fades and shows `LAST HEARD Ns`; while you are moving, a Wi-Fi patrol router leaves the list after 25 s of silence (60 s when stopped, and for fixed ALPR cameras). *"Signal lost"* is spoken only after 45 s of Wi-Fi silence (15 s for BLE). A track heard again before that continues the same encounter without a new announcement, and a track that left the list keeps its signal history for another 90 s so its direction estimate resumes where it stopped. Track expiry uses your speed when the track was last heard, so pulling away from a light doesn't drop everything at once.
   - **Bayesian Curve Left/Right Solver:** For stationary emitters during significant turns (≥ 15° heading change + lateral trajectory spread), a profile-likelihood grid search resolves `AHEAD_LEFT` vs. `AHEAD_RIGHT` only when side confidence is high.
   - **Calibrated Distance (`~75 ft`, `~150 ft`, `~300 ft`):** Uses advertised BLE `txPower` / `txPowerLevel` and Wi-Fi 802.11h TPC Report (IE 35) when present—falling back to class-calibrated path-loss models—and fuses stationary kinematic scaling when available.
   - **Uncalibrated Wi-Fi Distance:** With no TX-power report, RTT or kinematic scale, a Wi-Fi RSSI cannot support a number in feet, so it is shown only as a band: `NEAR` (under ~100 ft), `100–300 ft` or `FAR`.
   - **Optional Wi-Fi One-Sided RTT (Active Ranging):** Opt-in toggle (off by default to keep scanning 100% passive). Uses Android's public `WifiRttManager` one-sided RTT API (`addNon80211mcCapableAccessPoint`) against matched patrol routers; `d(RTT)/dt` cancels the unknown AP turnaround offset to yield ~2–4 m closing/receding velocity.
3. **Tier 3 — Uniden R8 / R8w BLE Bridge (`UNIDEN_R8`, Experimental / Opt-In):**
   - Connects to a bonded Uniden R8/R8w (`R8@XX`) over BLE GATT (alert characteristic `6eb675ab-8bd1-1b9a-7444-621e52ec6823`) to mirror live Ka/K/X/Laser/MRCD arrows into Sentinel R8's HUD while keeping audio strictly on the physical R8 so it never double-beeps.
   - Reads the R8's own per-alert mute state (field 7, counting from 0, of each `&`-separated alert slot: muted, mute memory, auto-mute, blocked, Quiet Ride) and shows it as a badge.
   - **One-way hardware mute (Experimental, off by default; Setup → Send Mute to R8):** tapping Mute on an R8 alert also sends the R8 `BTreqMUTE:1` (write-without-response to `2c86686a-53dc-25b3-0c4a-f0e10c8dee20`). It is the only command the app contains: there is no unmute, and nothing is sent unless a fresh alert frame shows the tapped alert as the one the R8 is sounding, no other band active, and every active alert unmuted by the R8. At most one send per alert, no retries; the R8's `RDrptMUTE:1=1` reply or its mute code confirms it. Optional: Master Mute ON, or Sentinel lockouts (band + frequency, never Laser), can trigger the same request. The command comes from community captures of an R8w and is unverified on most firmware: enable the Drive Log, which records every R8 notification, read and write as hex, before turning it on.

### 3. Smart Driving Ergonomics
- **1-Tap GPS + MAC Lockouts (Mute Memory):** Silence recurring false positives (commercial vans, stationary store routers) from the HUD, notification, or Android Quick Settings tile, plus automatic `LockoutSuggester` prompts for repeat stationary hits (the HUD shows how many are waiting in **Logs**).
- **Learned Fixed Routers:** A router logged at the same spot on two occasions at least an hour apart is treated as mounted there. Near that spot it is listed with a `LIKELY FIXED • LOCK OUT?` badge but stays silent; anywhere else it alerts as usual.
- **Faint Router Hits Chirp:** A MEDIUM router seen only by Wi-Fi is spoken at -85 dBm or stronger, or when approaching; fainter ones get a short chirp. Lower-priority callouts queue behind the current sentence instead of cutting it off.
- **Quiet Ride Auto-Mute:** Suppresses low/medium audio below a configurable speed threshold (default 15 MPH). It needs a live GPS fix: with GPS lost, alerts play normally.
- **R8 and Sentinel Audio Together:** The R8 speaks for its own radar and laser alerts, so Sentinel stays silent for those. A patrol router, bodycam, camera, police report or aircraft that appears while an R8 alert is on screen is still announced by Sentinel.
- **Per-Signal R8 Mute:** Muting an R8 alert in Sentinel silences that band and frequency only. A second Ka signal on a different frequency still shows as live.
- **Dismissed Means Dismissed:** After you mute, lock out or mark an alert "not police", Sentinel does not announce "signal lost" for it later. Master Mute also stops a sentence that is being spoken.
- **Audio Engine:** Distinct synthesized non-R8 PCM tones + directional TTS callouts (*"Axon signal ahead, about 150 feet"*, *"Axon signal passing"*, *"Flock camera ahead, 400 feet"*), immediate Geiger cutoff once `BEHIND`, **Alert Volume (0–100%)** slider, and clean Bluetooth music ducking (`AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`).
- **R8 HUD Pill:** `R8 OFF` (bridge disabled, the default), `R8 SEARCHING`, `R8 LINKED` or `R8 NOT PAIRED`, plus permission / Bluetooth-off / error states.
- **Dark OLED HUD & Zero-Key Map:** Pitch-black OLED portrait/landscape dashboard, zero-API-key dark-filtered OpenStreetMap (`MAPNIK`) map (tiles you have viewed stay cached on the phone, up to 200 MB, and keep working offline), and formula-safe CSV/JSON sightings export.
- **Map Follows the Car:** The Map tab keeps your position centred as you drive. Drag the map to look around and it stops following; tap the recenter button to follow again. The screen stays on while scanning on the HUD and Map tabs.
- **Sightings History:** Sightings are kept for at least 90 days and the newest 10,000 are kept whatever their age; only rows that are both older and beyond that count are removed. Exports are written in pages, so a long history exports without running out of memory.

### 4. Field Capture & Diagnostics
- **15-Second Raw RF Capture:** Tap **`RAW RF`** on the HUD (also in **Logs** and **Setup**) right after passing a patrol car. It writes the last 15 seconds of every BLE packet (address, name, UUIDs, manufacturer and service bytes) and Wi-Fi result (BSSID, SSID, frequency, information elements) to a CSV, tags rows that match a signature or were filtered as civilian, and opens the share sheet. Scanning must already be running. The header records screen state, BLE mode (unfiltered / screen-off filtered), BLE packets per second and Wi-Fi scan state, so an empty capture explains itself.
- **Session Log (always on, on-device):** One compact row per minute in the local database: BLE mode and packet count, Wi-Fi scans, SABRE and ADS-B status, road-lookup successes and failures, speed and the number of active signals. Rows older than 14 days are deleted. Sightings also record the direction class and whether a pass was detected.
- **Drive Log CSV (opt-in, off by default):** **Setup → Field Diagnostics** records BLE (at most one line per device per second), Wi-Fi observations, `ADSB` poll summaries (status, usable/matched counts), and `CROWD` diagnostics (road, heading, speed, on-route count/details). The newest 14 daily files are kept, up to 200 MB in total; older ones are removed when logging starts. **DELETE DRIVE LOGS** in the same section removes them all. Drive logs are excluded from Android backup and device transfer.
- **Treat these files as private:** they contain your location and the identifiers of nearby people's devices. Don't post them publicly.

### 5. Smart Same-Road & Same-Direction SABRE Filtering
Crowd reports on a parallel street or the opposite carriageway are noise. Sentinel R8 keeps only the ones that can affect your drive, using three layers:
- **Layer A, heading:** the report's SABRE heading is compared with yours. Opposite-direction reports are muted. Crossing ones are muted beyond a short distance, so an intersection report right next to you stays live.
- **Layer B, normalized road name:** your current road is resolved with Android's `Geocoder` (`CurrentRoadResolver`, which asks for 5 results and only promotes a numbered highway from secondary candidates when moving at ≥ 35 mph; a change of road needs two lookups in a row to agree, `null` results never wipe a valid non-stale road, and leaving a highway for a local street at ≥ 45 mph needs three) and compared with the report's street after `RoadNameNormalizer` canonicalizes both (`Interstate 405` = `I-405 N`, `Northeast 116th Street` = `NE 116th St`). The opposite carriageway is muted, and a different road is muted beyond 50 m (at ≥ 45 mph, at any distance). At 45 mph or faster, a local street name for your road against an interstate report counts as unknown rather than different.
- **Layer C, smooth speed-aware corridor:** when no usable road names exist, reports behind you or outside the forward corridor are muted. Below 45 mph the corridor stays tight (`±35°`, capped at 400 m lateral); at ≥ 45 mph it is `±50°` and at most 320 m lateral out to 1.5 km, then widens smoothly to `±60°` by 3 km so reports ahead on a curving freeway stay live without lighting up parallel blocks. New crowd alerts require 3 consecutive 1 s `ON_ROUTE` ticks before voicing, except a high-confidence report (crowd-confirmed, or a mobile speed camera) directly ahead, which is voiced at once.
- **When unsure, it stays live:** a missed mute costs one callout, but a wrong mute could cost a real police report. A recent valid heading is retained for up to 90 s during red-light stops so route filtering stays active; from a cold parked start with no heading it makes no opposite-direction guesses.
- **Pre-muted off-route cards:** off-route reports are not discarded. They show on the HUD as muted cards and make no sound.
- **SABRE plugin restarts:** if the plugin stops answering, its restart screen is only opened while Sentinel R8 is on screen, never over your navigation app. Until then the status reads *open Sentinel to restart it*.
- **Geocoder note:** road names need a device `Geocoder` backend (Google Play services) and a network connection. If no road can be resolved, filtering falls back to the heading and corridor layers. Debug with `adb logcat -s CurrentRoadResolver SentinelSabre` and look for `road=`.

### 6. Police Aircraft ADS-B Detection
- **Live ADS-B feeds:** polls `api.adsb.lol` and falls back to `airplanes.live` if it fails. Both are free and public. Without a key, adsb.lol allows roughly 500 requests a day (about 4 hours of driving); after that the fallback is used automatically. (`play` uses adsb.lol only.)
- **Curated catalog:** 983 US law-enforcement airframes, bundled in `app/src/main/assets/police_aircraft.csv`. It is built by `tools/build_police_aircraft_catalog.py` from [`sdr-enthusiasts/plane-alert-db`](https://github.com/sdr-enthusiasts/plane-alert-db) and the public FAA aircraft registry. Aircraft are matched by ICAO hex code.
- **Orbit detection:** an aircraft circling over one spot, the pattern of surveillance or speed-enforcement flights, is flagged separately from one just passing through. A helicopter hovering or loitering slowly (under 30 kt) over one spot for a minute counts too. While a police aircraft is in range, ADS-B is polled every 15 s instead of 30 s.
- **HUD chip:** `AIR OK`, `AIR 429` (rate limited), `AIR KEY` (key rejected), `AIR OFFLINE`, `AIR ERR` (bad data from the feed), `AIR NO GPS`, `AIR OFF` (turned off), plain grey `AIR` (scanner idle).
- **Settings:** **Search Radius** (default 15 mi), **Max Altitude Ceiling** (default 8,000 ft above sea level, as aircraft report it: in high country such as Denver or Salt Lake, raise it so aircraft a few thousand feet above the ground still count) and an optional **API key** (sent as `x-api-key`) for a feed that needs one. The key is kept in a separate preferences file that is excluded from Android backup and device transfer.
- **Attribution:** the catalog is derived from ODbL-licensed data (plane-alert-db). Its attribution and share-alike terms apply to `police_aircraft.csv`.
- A plane in the air only means the airframe is registered to law enforcement. It doesn't mean enforcement is under way. Debug with `adb logcat -s SentinelAdsb`.

### 7. Floating Mini-HUD Overlay
A compact, pitch-black HUD that floats over Maps and other apps while Sentinel R8 scans in the background.
- **Permission:** needs the *Display over other apps* permission (`SYSTEM_ALERT_WINDOW`). Setup asks for it, or run `adb shell appops set com.sentinelr8 SYSTEM_ALERT_WINDOW allow`.
- **Modes (Setup → Floating Mini-HUD Overlay):** `OFF`, `ALERTS ONLY` (appears only while a threat is active) or `ALWAYS` (stays up while scanning).
- **Shows:** the direction arrow, the distance, signal-strength bars and the threat name.
- **Controls:** drag to reposition. **MUTE** silences the alert shown (one tap); a long press on a router alert marks its SSID "not police". Tapping anywhere else opens Sentinel R8.
- The overlay is removed when scanning stops.

---

### 8. Readiness Check (optional)
- **Spoken:** a few seconds after START, one sentence: "Sentinel ready. All systems online." or what is missing ("Sentinel armed, but no GPS yet and R8 not connected."). Each missing part is then announced once when it comes up ("GPS locked") during the first 5 minutes. Only parts you turned on are checked: scanners, GPS, R8 link, SABRE crowd, ADS-B aircraft. It follows the alert voice rules (Master Mute, Visual Only, tones only, zero volume and calls keep it silent) and never talks over an alert.
- **Card:** while scanning, an amber HUD card lists what is not working yet (e.g. `NOT READY • GPS: NO FIX YET • R8: SEARCHING`), after an 8 s grace period; a green READY card shows once when everything is up.
- Both are off by default; turn each on separately under Setup > Audio & R8 Filtering.

### 9. Car Automation (optional, all off by default)
Setup > Car Automation. Pick your car's Bluetooth (paired car-audio devices are listed first), then turn on what you want:
- **Start When Car Connects:** scanning starts when the phone connects to the car. Android 12+ allows this background start for Bluetooth events; if a phone refuses it, a "Car connected" notification starts it with one tap. If Android grants the start but not the location part, the "scanning without GPS" notification asks you to open Sentinel once.
- **Stop When Car Disconnects:** scanning stops 2 minutes after the car disconnects, unless it reconnects first (a Bluetooth hiccup, a quick engine restart at a pump).
- **Stop When Parked (10/20/30/60 min):** GPS below 3 mph for the whole time. Never while the car's Bluetooth is connected; without a car picked, a long standstill in traffic counts as parked.

An automatic stop posts a notification; tapping it starts scanning again.

### 10. Status Bar Chip & Watch Buzz (optional, off by default)
Setup > Status Bar & Watch.
- **Live Update Chip (Android 16+):** while an alert is live, the scan notification becomes a Live Update and a chip next to the clock shows the distance (`0.4 mi`, `450 ft`), the R8 band and frequency (`Ka 34.71`, `LASER`) or, without a real figure, what it is (`PATROL`, `AIR`, `POLICE`). Locked-out, muted and HUD-only entries never get a chip. If Live Updates are off for Sentinel in Android settings, Setup shows a button to allow them.
- **Watch Buzz:** strong (HIGH confidence) patrol, crowd and aircraft alerts also post a short vibrating notification without sound, which a paired Wear OS watch mirrors. Once per encounter (again after 10 minutes), at most one every 20 s, never for R8 alerts, fixed ALPR, locked-out or muted entries, or under Master Mute. The phone may vibrate too.

### 11. Heat & Battery Saver (optional, off by default)
Setup > Audio & R8 Filtering > Heat & Battery Saver. Every 5 s Sentinel reads Android's thermal status and 10-second thermal forecast, the battery level and Battery Saver, and steps down when needed:

| Level | When | What changes |
|---|---|---|
| Warm | thermal MODERATE, forecast ≥ 0.85, battery ≤ 20% unplugged, or Battery Saver | HUD reduced motion; ADS-B every 60 s; crowd polling ×2 |
| Hot | thermal SEVERE, forecast ≥ 1.0, or battery ≤ 10% unplugged | plus BLE in balanced mode, Wi-Fi scans ≥ 10 s apart, ADS-B every 2 min, crowd ×4 |
| Critical | thermal CRITICAL or worse | ADS-B paused (`AIR PAUSED`), Wi-Fi scans ≥ 30 s apart; BLE and Wi-Fi patrol detection keep running |

It steps up at once and back down after a minute of calmer readings. An amber HUD card shows the level and cause (`PHONE HOT • REDUCED SCANNING`). At Hot and Critical it says so once ("Phone is hot. Reduced scanning.") and again when full scanning resumes.

### 12. Display (optional, all off by default)
Setup > Display.
- **Night Mode** (Off / Auto / Always): dims the HUD and turns its whites amber (black stays black, alert reds stay red). Auto works out sunset and sunrise on the phone from the car's GPS position, with no network; before the first fix it uses 7 PM to 7 AM.
- **Burn-In Shift:** while scanning, the HUD moves ±2 dp each minute around a 3×3 loop, so the OLED panel doesn't keep a ghost of static pills and rings.
- **Alert Brightness Boost:** a strong alert (HIGH confidence, or any R8 alert) sets Sentinel's window to full brightness until 10 s after it clears. At night it only lifts the night dimming. Only Sentinel's own window changes; Android's brightness setting is untouched.

### 13. One-Tap Controls
Nothing changes until you add one.
- **Quick Settings tile "Sentinel scan":** add it from the Quick Settings edit panel. Lit while scanning, with `Scanning`, `Off` or the live alert (`450 ft`) underneath. A tap stops scanning, or opens the HUD and starts it.
- **Launcher shortcuts:** long-press the Sentinel icon for Start scan, Stop scan, Mute / Unmute and Test alert; drag any of them to the home screen.
- **Home-screen widget (2×1):** `Off`, `Armed` or `ALERT` with the alert and its distance, plus a START / STOP button. Tapping the text opens the HUD. It is redrawn only when its text changes.

Starting always goes through the app (Android lets an app start a location service only while it is on screen); stopping and muting do not need to.

### 14. Pacing Alerts (optional, off by default)
Setup > Audio & R8 Filtering > Pacing Alerts. BLE and Wi-Fi reach a few hundred metres, so a patrol radio (or a custom rule) still heard after the car has covered ¾ mile of GPS-backed travel and at least 90 s, with no gap longer than 20 s (BLE) or 70 s (Wi-Fi, whose scans may be throttled), cannot be roadside: it is travelling with you. Its card shows `PACING 1:35` and Sentinel says "Patrol unit pacing you." once per unit (again after 10 minutes). A pass ends it; fixed ALPR cameras never pace. Something riding in your own car (a device that matches a rule) would also pace: mark it Not Police, or mute it.

### 15. Alert Details (optional extras, off by default)
Tap any alert card for everything Sentinel knows: a 3-minute signal graph, why it matched, the radio and its siblings, signal now and peak, movement, an honest distance range (`200 ft – 0.2 mi` when only a range is known), direction, what it is fitted to, when it was first heard, and a SAY IT button. Setup > Audio & R8 Filtering adds:
- **Seen Before:** cards show earlier encounters with the same radio from the sightings log (`SEEN 3× • LAST DEC 16`; sightings 30+ minutes apart are separate encounters).
- **Scene Alerts:** two patrol cars together (two radios of the same kind of car equipment, e.g. two patrol routers; a router plus a light bar counts as one car), or one car with two officers' worn devices: a red `POLICE SCENE` card, said once ("Police scene ahead, 2 units.").
- **On-Foot Hint:** an officer-worn device (Axon body camera / sidearm sensor, Utility BodyWorn) heard for 20 s with no car equipment around gets `ON FOOT?`.
- **"What Is It?" Button:** reads out the top alert in full ("Axon body camera. High confidence. Getting closer. About 450 feet ahead. First heard 1 minute ago. Seen 2 times before, last on December 16, right around here.").

### 16. Fixed Routers vs Patrol Spots
Sentinel learns generic routers that are mounted somewhere (a business's LTE router by the road) and keeps them quiet near that spot (HUD only, lockout offered). Since a patrol car can park at the same place twice, a router is learned as fixed only if all of these hold:
- heard there on 3+ occasions an hour apart, or on 2 at least 20 h apart (not just one shift);
- never heard 1.5 km or more from that spot (Wi-Fi does not reach that far, so one such sighting proves it travels);
- never logged within 2 minutes and 500 m of a HIGH-confidence patrol BLE unit;
- heard on at least 60% of the car's separate visits to the spot, once there are 3+ visits (a mounted router is there every time; a cruiser comes and goes).

It always alerts away from the spot, and a patrol BLE unit next to it lifts it back to a full alert.

**Patrol Spot Memory** (optional, off by default; Setup > Audio & R8 Filtering): places where patrol radios were logged by the road (car moving 10+ mph) within 200 m of each other on 2+ different days. Within half a mile ahead an amber `PATROL SPOT AHEAD • 0.3 MI • SEEN 3 DAYS` card shows, and "Known patrol spot ahead." is said once (again after 30 minutes). It only warns; it never silences anything.

### 17. Drive History (Trips, Recaps, Review)
All optional and off by default (Setup > Drive History & R8 Extras). Everything stays on the phone.
- **Trip Recorder:** each scanning session becomes a trip with a light GPS trail (a point every 50 m; nothing while parked). Logs > TRIPS lists each one, e.g. `38 min, 24 mi • 2 patrol units, 1 ALPR camera • R8: 2 K, 1 Ka (1 with patrol) • 4 police reports`. Tap a trip to draw it on the Map. Kept 90 days.
- **Encounter Recap:** when a patrol unit is gone, a `LAST: AXON • CLOSEST ~150 FEET • 2 MIN • 3:12 PM` card shows for 90 s.
- **Encounter review** (always available): tap a sighting in Logs for its signal graph and what Sentinel called. While parked you can mark it **POLICE ✓**, **NOT POLICE** (offers a GPS lockout there) or **WRONG DIR**. A router marked police is never learned as a fixed router; "not police" sightings stay off the history map. The sheet shows your verdicts for that rule so far.

### 18. R8 History
- **R8 Hotspot Memory:** R8 alerts are kept (band, frequency, where they started, direction of travel; 1 year). Where Ka or laser went off on 3+ separate drives (30 min apart) within 250 m, driving the same way, a magenta `KA HISTORY AHEAD • 0.4 MI • 5 OF 9 PASSES` card shows within half a mile ahead and "Ka history ahead." is said once (passes need the trip recorder). K/X spots that fire on the same frequency every time are listed in Logs > TRIPS as likely door openers to add to the R8's own lockouts; they never warn. Nothing is ever sent to the R8.
- **R8 + Patrol Confirmation:** R8 Ka or laser while a high-confidence patrol radio (or a patrol router that is not a learned fixed one) is live and not measured far away: both cards get `CONFIRMED`, and "Ka with patrol signal." is said once. It waits until the phone is quiet and is dropped after 15 s; it never repeats the R8's own callout.
- **R8 Car Voltage (Experimental):** the R8's telemetry format is not documented and no capture of it exists yet. Sentinel only shows a voltage (`R8 LINKED • 12.4V`) if the telemetry spells one out as text in a car's 9–16.5 V range; anything else shows nothing.

### 19. History Map
Map > **HISTORY** draws months of sightings, R8 Ka/laser alerts and remembered police reports as ~150 m cells. Rows minutes apart count as one occasion. The next chips filter by kind and time (any time, now ±2 h, weekdays, weekends). Tap a cell for e.g. "Patrol signals: 6 times, mostly Tue/Thu, 7 AM–10 AM, last Dec 16". **LAST TRIP** draws the newest trip.

### 20. Voice
Setup > Voice: pick any installed English voice, the speech rate (default 1.12×), the wording (**FULL** "Axon body camera ahead, about 450 feet" / **BRIEF** "Axon body camera ahead" / **NAME ONLY**), metric spoken distances, and which alert types make sound at all (off = HUD only). **PREVIEW** plays a sample. The defaults are exactly the original voice and wording.

### 21. Android Auto Mode, Report Memory, Backup
- **Android Auto Mode** (off by default): while Android Auto is projecting (detected with Android's CarConnection signal; Sentinel is not an Android Auto app), there is no floating overlay on the phone and callouts always use full wording.
- **Remember Police Reports** (off by default): SABRE reports the plugin delivered are kept 90 days (place, time, type, closest approach) for the history map and trip summaries. Check that this fits your plugin's terms.
- **Backup:** Setup > Backup exports one JSON file (settings, lockouts, custom rules, turned-off built-in rules, civilian Wi-Fi list; never the ADS-B key or the car's Bluetooth pairing) through the system file picker. Import adds lockouts and rules to yours, and only replaces your settings if you tick that in the import dialog.

### Developer: drive-log replay
`DriveLogReplayTest` replays drive logs through the fusion engine and alert policy on the log's own clock. A synthetic Axon pass always runs. To replay real drives, point `SENTINEL_DRIVE_LOGS` at a folder of `drive-*.csv` files copied off the phone (keep them out of the repo: they hold other people's device addresses). It fails on any threat called out more than 6 times in 10 minutes, and prints each drive's most common callouts.

## Crowd Alerts via SABRE

Sentinel R8 does not fetch crowd reports itself. It speaks only the open **SABRE v1.2** broadcast protocol ([spec](https://sabre-landing.pages.dev/tech)) to a SABRE plugin that **you install**, such as [SABRE Plus](https://github.com/nicglazkov/highway-radar-sabre-plus) or `wzsabre`. Sentinel R8 contains no crowd-service URLs, tokens or scraping. Which sources the plugin uses, and on what terms, is between you and the plugin.

**How it works:** Sentinel R8 finds an installed `app.sabre.*` plugin, sends it an `app.sabre.HANDSHAKE`, and then every 30 s sends a fetch for your position and the **Lookahead Radius** (Setup → Crowd / SABRE Alerts). Police reports (`POLICE*` types) become crowd threats. Everything else the plugin sends (hazards, accidents, closures) is ignored. Sentinel R8 names itself in requests with `host_package` / `host_name`, and sends the plugin's `shutdown_action` when scanning stops.

**Plugin must answer other hosts:** SABRE Plus 1.11.1 and earlier answer **only Highway Radar**, so Sentinel R8 shows `SABRE ?`. A SABRE Plus build with the host allowlist ([upstream PR #57](https://github.com/nicglazkov/highway-radar-sabre-plus/pull/57)) answers other hosts once you allow them:

1. Install that SABRE Plus build. It replaces `wzsabre`, because only one `app.sabre.wzsabre` can be installed at a time. Open it once and allow notifications.
2. Start scanning in Sentinel R8. SABRE Plus shows a notification asking whether **Sentinel R8** may receive alerts. Tap **Allow**. You can also allow it in SABRE Plus → *Other apps*.
3. Within about 15 s the HUD chip turns `SABRE OK`.

**HUD chip:** `SABRE OK` (plugin answering), `SABRE ?` (plugin installed but not answering Sentinel R8: allow it in the plugin), `SABRE !` (plugin error or stopped answering; the last reports are kept, re-projected, for up to 2.5 minutes), `NO SABRE` (no plugin installed), `SABRE OFF` (crowd alerts turned off; tap the chip to toggle), plain grey `SABRE` (on, scanner idle).

Debug with `adb logcat -s SentinelSabre`. Reports are also filtered to your road and direction of travel (see feature 5).

---

## Honest Limitations (What Physics & Stock Android Can't Do)

- **RF-Silent Vehicles:** Passive phone scanning can only detect wireless broadcasts. Cruisers running wired Ethernet-only modems with Wi-Fi APs disabled and no active BLE bodycam/trigger will not emit detectable BLE/Wi-Fi signals. Use Sentinel R8 as one layer alongside a dedicated radar detector and crowd alerts.
- **Short RF Range vs. Radar:** Phone BLE/Wi-Fi range is typically **50–150 meters** (up to ~250 m line-of-sight). Crowd reports from your SABRE plugin and `KnownSiteIndex` provide longer-range advance warning.
- **Oncoming vs. Parked & Pacing Ambiguities:** On a straight road with a single omnidirectional phone antenna, scalar signal strength alone cannot distinguish a fast cruiser overtaking from behind from a slower/parked one ahead (both produce rising RSSI), nor pacing ahead from pacing behind (`⇄ PACING`).
- **Conservative Curve Left/Right:** Curve-resolved Left/Right triggers intentionally rarely—only when turn geometry strongly separates the two sides—because an honest 1D forward arc is far safer than a wrong left/right arrow.
- **Approximate RSSI Distance:** Wireless path-loss distance varies with traffic, glass, and multipath fading (±35–55%+), which is why RF distances are shown rounded (`~150 ft`), or for uncalibrated Wi-Fi only as `NEAR` / `100–300 ft` / `FAR`.
- **GPS Dropouts:** When GPS is lost (e.g., tunnels or underground garages), kinematic direction falls back to `UNKNOWN` rather than dead-reckoning. After 10 seconds without a fix the HUD shows `GPS SIGNAL LOST`; after 2 minutes crowd and aircraft distances stop being updated from the old position, and crowd polling pauses until a fix returns.
- **Restart in the Background:** If Android restarts scanning while the app is closed, it cannot be given location access (Android 14+ rule for apps with "while using the app" location). BLE and R8 scanning continue, a notification says GPS is paused, and location resumes when you open the app.
- **Uniden R8 BLE Bridge:** The GATT framing is based on community documentation and has not yet been verified against every R8/R8w firmware revision; check the live R8 status badge in **Setup**.

---

## Building & Installing

Requires Android SDK (API 36) and JDK 17/21 (e.g., Android Studio's JBR).

The project builds two editions from the same code:

| Edition | Application id | Name | Signing | Purpose |
|---|---|---|---|---|
| `lab` | `com.sentinelr8` | Sentinel R8 | debug key | The full experimental app described in this README, for sideloading. |
| `play` | `com.harkway.app` | Harkway | upload key, kept outside the repo | The Google Play edition. See the note at the top for what differs. |

```powershell
# Run unit tests for both editions
.\gradlew.bat testLabDebugUnitTest testPlayDebugUnitTest

# Build the lab APK
.\gradlew.bat assembleLabDebug

# Install it on a connected Android device via ADB
adb install -r app\build\outputs\apk\lab\debug\app-lab-debug.apk
```

`gradlew` / `gradlew.bat` download Gradle 8.11.1 on first use through `gradle/wrapper/gradle-wrapper.jar`. They pick a JDK in this order: `JAVA_HOME`, then Android Studio's bundled JBR, then `java` on `PATH` (the Android Gradle plugin needs JDK 17 or newer).

`bundlePlayRelease` writes the Play bundle, shrunk with R8 (`app/proguard-rules.pro`), to `app/build/outputs/bundle/playRelease/`. It is unsigned unless `play.keystoreProperties` in `local.properties`, or the `PLAY_KEYSTORE_PROPERTIES` environment variable, points to a `keystore.properties` file with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. Never put that file or the keystore in this repository.

The version lives in `gradle.properties`: raise `APP_BUILD` for every upload to Google Play. The full release steps are in [RELEASE.md](RELEASE.md).

### Recommended Pixel / Android Setup (No Root Required)
1. **Disable Wi-Fi Scan Throttling:** Open **Setup → Dev Options** in Sentinel R8 and turn **OFF** *Wi-Fi scan throttling* so Wi-Fi sweeps run every ~3 seconds instead of Android's default 4-scans-per-2-minutes cap.
2. **Unrestricted Battery:** Set Sentinel R8 to **Unrestricted** in Android battery settings (shortcut in **Setup**) so background scanning survives long highway drives behind a navigation app.

---

## Disclaimer
Sentinel R8 passively listens to standard, unencrypted public Wi-Fi and Bluetooth Low Energy (BLE) broadcasts using stock Android APIs (with optional user-enabled active Wi-Fi RTT). Wireless signatures (MAC OUIs, SSIDs, BLE UUIDs/Manufacturer IDs) indicate nearby hardware broadcasts for situational awareness only—they are contextual clues, not proof of ownership or vehicle identity, and commercial fleets share many hardware vendors. Drive safely and obey local traffic laws.

## License
Released under the [MIT License](LICENSE).
