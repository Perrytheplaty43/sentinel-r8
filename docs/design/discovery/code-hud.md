# HUD code audit

What the HUD can show, when, how often it changes, what it costs to draw, and how to rebuild it without changing behavior.
Written for designers who will not read the code and for the engineer who will.

Read in full: `ui/hud/*`, `ui/theme/SentinelTheme.kt`, `ui/display/*`, `MainActivity.kt`, plus the parts of the service, fusion,
readiness, power and privacy code that feed them. Paths are under `app/src/main/java/com/sentinelr8/`. Line numbers are from
`HudScreen.kt` on branch `ui-redesign`, 2026-12-22.

How sure each number is:

- **Code**: read from source. This is the default; anything not marked otherwise is this.
- **Computed**: contrast ratios (WCAG formula), text wrapping (0.6 em monospace) and text sizes at 60 cm.
- **Seen**: measured on the store screenshots in `play/listing/en-US/graphics/phone/`, which show a 360 dp wide phone.
- **Inferred**: reasoned from code, not measured. All frame, battery and TalkBack claims are this. No device or profiler was used.

`play` = Harkway. `lab` = Sentinel R8. Unmarked rows apply to both.

---

## 0. The ten things to know first

1. **The normal screen is "nothing found".** About 95% of drive time has no alert (figure from the brief), yet that state is where the current HUD animates
   the most (radar sweep and a pulsing dot, at full display refresh rate).
2. **Built-in names do not fit.** All 22 built-in names are 17 to 43 characters. The alert title has room for about 16 at
   360 dp and about 20 at 412 dp. Every signature already carries a short spoken name (`spokenLabel`, 11 to 22 characters: "Flock
   camera", "Patrol router") that the HUD never shows. That is the ready-made glance title, and it matches what the driver hears.
3. **Distance is often missing by design.** In `play`, patrol cars have no distance and no dBm below 10 mph or without fresh GPS.
   R8 alerts never have one. Direction can also be unknown. The alert layout must look complete with either or both absent.
4. **"No alert at the top" does not mean "nothing around".** Muted, locked-out, off-route, silenced and show-only items stay in the
   list while the banner says LISTENING or ALL CLEAR.
5. **Notices stack with no cap and no order of importance**: up to 8 warning rows in `play` (5 in `lab`), plus up to 7 optional ones. The
   list or the radar is squeezed towards zero height.
6. **Colors mean several things each.** Red is a patrol radio, high confidence, approaching, STOP, an error and a strong signal.
7. **Several states are never told honestly**: Visual Only mode still shows "AUDIO"; speed reads 0 before the first GPS fix; an alert
   in the banner hides the MUTED badge. See section 1.9.
8. **The HUD never puts direction into words.** Only the detail sheet does, so TalkBack users get none from the alert itself.
9. **Night mode multiplies every color by brown.** Crowd blue drops to 1.65:1 on black. Any new palette must be checked under it.
10. **The nav bar takes 80 dp in landscape.** On a 360 dp tall phone the HUD is left with about 216 dp.

```
 PORTRAIT TODAY (360 x 780 dp)          LANDSCAPE TODAY (780 x 360 dp)
 +--------------------------+           +----------------+-------------------+
 | banner       70-105 dp   |           | banner         | speed + pills     |
 | notices      0..n rows   |           | notices 0..n   | road, quiet ride  |
 | +----------+-----------+ |           |                | controls   48 dp  |
 | | radar    | speed     | |           | radar          +-------------------+
 | | 210 dp   | pills     | |           | (what is left) | list              |
 | +----------+-----------+ |           |                | (what is left)    |
 | controls     48 dp       |           +----------------+-------------------+
 | list (what is left)      |           | nav bar  80 dp + gesture area      |
 +--------------------------+           +------------------------------------+
 | nav bar      80 dp       |
 +--------------------------+
```

---

## 1. Data contract

### Priority scale

| | Meaning | Test |
|---|---|---|
| **P0** | Must be understood in the first half second, from 60 cm, without reading | Driving, alert just fired |
| **P1** | Readable inside a 2 second glance | Driving |
| **P2** | Findable while stopped, or by looking on purpose | Traffic light |
| **P3** | Detail sheet, Logs or Setup. Not on the driving surface | Parked |

### 1.1 Overall state

| Information | Source | When | Text today | Changes | Priority |
|---|---|---|---|---|---|
| Scanning or not | `isScanning` | always | title, START/STOP button, sweep | on tap | **P0** |
| Nothing found | `topThreat == null` or off route | scanning | `play` "LISTENING"; `lab` "ARMED — ALL CLEAR" | rarely | **P0** |
| Idle | not scanning | idle | "STANDBY" / `play` "Tap START before you drive", `lab` "Tap START to arm passive RF sweep" | on tap | **P0** |
| Area activity | `areaActivity` | `play` only; 20 s, only at 15 mph or more | title "STAY ALERT" + notice N13 | rare | **P0** |
| Which sources are on | settings + `bluetoothOff`, `wifiScanningOff` | scanning, no alert | "BLE + Wi-Fi + R8 + Crowd + Air Active", "No source Active" | rarely | P2 |
| Master mute | `settings.masterMuted` | always on the button; a banner badge only with **no** alert | "MUTED" | on tap | **P1** |

"Which sources are on" is built from settings, not from health. It says "Air" while the aircraft feed is offline.

### 1.2 The top alert

**Which alert is on top** (`ThreatFusionEngine`): the highest score among all that are not locked out, muted, off route, show-only
(`hudOnly`) or of a silenced type. Score = confidence x 10 + signal bars, with R8 pushed up and crowd (-15), remembered sites (-5),
receding (-10) and aircraft (capped at 30) pushed down. There is **no minimum time on top**. It can swap on any evaluation, up to
about 4 times a second. A design must survive a swap without a big transition, and should not morph one alert into another.

| Information | Source | When | Text today (longest) | Changes | Priority |
|---|---|---|---|---|---|
| Alert exists | `topThreat` | - | colored banner | event | **P0** |
| Type | `category` | always | 7 values, table 1.3 | per alert | **P0** |
| Short name | `spokenLabel` | live radio, aircraft and R8 alerts. **Missing** for crowd reports, remembered cameras and some custom rules: use the crowd type or a type word ("Plate camera") | **not shown today** (22) | per alert | **P0** (proposed) |
| Full name | `displayName` | always | 43 chars; one line, cut | per alert | P2 |
| Direction | `direction.relative` | may be UNKNOWN | 4-arrow cluster, table 1.4 | 1/s, smoothed | **P0** |
| Exact bearing | `direction.relativeBearingDeg` + `angularUncertaintyDeg` | fixed sites, crowd, aircraft; rarely RF | radar only | 1/s | P1 |
| Distance | `distanceEstimate` | often absent, table 1.5 | "100–300 ft" (10) | 1/s | **P0** when present |
| Strength | `signalBars` 1 to 8 | always; meaningless for crowd | 8-segment bar + "6/8" | up to 4/s | P1, **P0** when no distance |
| Trend | `trend` | not when stale or passed | "▲ APPROACHING", "● STEADY", "▼ RECEDING" | seconds | P1 |
| Fast closing | `direction.isFastClosing` | RF ahead, moving | **only** a 260 ms arrow blink; invisible with reduced motion | seconds | **P0** (proposed: a static form) |
| Passed | `passed` | RF, after the peak | "PASSED" | once | **P0** |
| Gone quiet | `silentForMs` ≥ 8 s | BLE and Wi-Fi only | "LAST HEARD 12s", whole banner at 55% opacity | 1/s | **P0** |
| Confidence | `confidence` | hidden when stale; crowd only when HIGH | "HIGH" "MEDIUM" "LOW" | rarely | P2 |
| Circling | `isOrbiting` | aircraft | "ORBITING", pulsing | rarely | P1 |
| Pacing | `pacingForMs` | opt-in | "PACING 1:35" | 1/s | P1 |
| Confirmed by R8 | `enforcementCorroborated` | `lab`, opt-in | "CONFIRMED" | rarely | P1 |
| Report age | now - `firstSeenMs` | crowd | "just now", "59 min ago", "2 h ago" | 1/min | P1 |
| Crowd type | `subtype` | crowd | "Mobile Speed Camera", "Police Hiding" | per alert | P1 |
| Altitude | `altitudeFeet` | aircraft, may be missing | "2,400 ft" | ~1/30 s | P2 |
| Aircraft id | `registration`, `aircraftType` | aircraft | "N305DK · B407" | per alert | P3 |
| Vendor | `vendor` | always | "Stalker / Kustom / Whelen / FedSig" (34); an aircraft operator reaches 53 | per alert | P3 |
| dBm | `smoothedRssi` | BLE, Wi-Fi; not when `rangeHidden` | "-62 dBm" | up to 4/s | P3 |
| Direction source | `direction.source` | always | GPS, RF, R8, 2X, — at 8 sp | rarely | P3 |

The banner cannot be tapped. There is no way to mute or open the top alert from it; the driver must find its card in the list.

### 1.3 Types, words and colors

| Category | Badge today | Color today | Comes from | Editions | Notes |
|---|---|---|---|---|---|
| `MOBILE_PATROL_BLE` | PATROL BLE | red | in-car and (lab) worn devices | both | In `play` worn devices never become an alert; they can only raise the area notice |
| `MOBILE_PATROL_ROUTER` | PATROL ROUTER | amber | car Wi-Fi routers | both | may be fire/EMS (`emergencyServices`) or a bus fleet |
| `FIXED_ALPR` | FIXED ALPR | cyan | plate cameras, live or remembered (`LOCAL_MAP`) | both | |
| `CROWD_POLICE` | CROWD POLICE | blue | plug-in reports | both; off by default in `play` | shield-star icon today |
| `RADAR_BAND` | R8 RADAR | magenta | Uniden R8 | `lab` | "R8 Ka 34.712 GHz", "R8 Laser" |
| `POLICE_AIRCRAFT` | POLICE AIR | violet | public ADS-B | both | |
| `CUSTOM` | CUSTOM RF | purple | user rules | `lab` | name is user text, any length |

"BLE", "ALPR" and "RF" are jargon for a Harkway user.

Longest realistic names:

| | Example | Chars |
|---|---|---|
| Catalog | Possible Flock Ext Battery (XUNTONG module) | 43 |
| Catalog | Safe Fleet / Safety Vision / Coban Video | 40 |
| Catalog with suffix | Sierra Wireless AirLink Router (fleet) | 38 |
| Crowd | Mobile Speed Camera · I-405 N Exp Toll Ln | 41 |
| Aircraft | King County Sheriff · Bell 407. Unabbreviated operators reach 53 before the type | 30 to 66 |
| R8 (`lab`) | R8 MRCD 24.150 GHz | 18 |
| Spoken name | Possible Flock battery | 22 |
| `play` renames | Axon In-Car Equipment, Utility In-Car Router, Digital Ally In-Car Video | 21 to 25 |

### 1.4 Direction: what the engine can really say

| Value | Meaning | Arrow cluster | Radar | List glyph | Words (sheet only) |
|---|---|---|---|---|---|
| AHEAD | front | up | 110° arc + chevron | ▲ | Ahead |
| AHEAD_LEFT / RIGHT | front, one side | up + side | 75° arc | ↖ ↗ | Ahead, left / right |
| BESIDE | level with the car | left **and** right | two side arcs | ◀▶ | Beside you |
| BEHIND | rear | down | 110° arc | ▼ | Behind |
| PACING | moving with the car | amber ↕ | dashed front and rear arcs | ↕ | Moving with you |
| UNKNOWN | no honest direction | dot | full dashed ring | • | (nothing) |

Rules a design must keep:

- **Never draw a point where only a sector or a range is known.** A dot appears only when the uncertainty is 15° or less. Between
  that and a sector there is a "wedge" for RF with a computed bearing.
- **BESIDE usually has no side.** Radio cannot tell left from right. Fixed sites, crowd and aircraft do have a bearing, so the side
  can be shown for those; today both arrows light anyway.
- UNKNOWN is common for radio alerts, and is their only possible value below 8 mph or without a fresh GPS fix. Crowd reports and aircraft need
  5 mph. A remembered camera uses the last heading for up to 90 s after stopping. The R8's own arrow works at any speed.
- While a new direction is being confirmed the display goes blank for a moment on purpose, so arrows can come and go.

### 1.5 Distance

| Kind | Example | When |
|---|---|---|
| Exact | "320 ft" (10 ft steps), "1.3 mi" from 0.25 mi | crowd, aircraft, remembered sites |
| Estimated | "~25 ft" to "~2600 ft", "~0.5 mi" | radio with a usable model |
| Band | "NEAR", "100–300 ft", "FAR" | Wi-Fi without a model |
| None | nothing | R8 always; some radio; `play` patrol cars below 10 mph or without fresh GPS |

- "NEAR" and "FAR" are words, not numbers. A big numeral slot must accept them.
- Always feet and miles. There is no metric display, although speech has a metric setting (`spokenMetric`).
- The sheet uses other rounding (50 ft steps, miles from 0.1 mi). 620 ft on the card is "~0.1 mi" in the sheet.

### 1.6 Driving data and source health

| Information | Source | When | Text today | Changes | Priority |
|---|---|---|---|---|---|
| Speed | `speedMph` | always | whole number, 44 sp / 26 sp landscape, "MPH" | 1/s | **P1** |
| Heading | `headingDegrees`, `headingValid` | "—" when slow or no bearing | N, NE ... NW | 1/s | P3 |
| Road | `currentRoadName` | only while crowd is on; `play` also needs the plug-in answering and Same Road on | "ON: I-405 N Exp Toll Ln" | on road change | P2 |
| Quiet Ride | `quietRideActive` | on by default, below 15 mph with fresh GPS | "QUIET RIDE <15" | at the threshold | P2 |
| Bluetooth health | `bleActive`, packet count | always | "BLE 1.4M" | 1/s (own flow) | P2 health, P3 count |
| Wi-Fi health | `wifiActive`, scan count | always | "WIFI 412" | 1/s (own flow) | P2 health, P3 count |
| Aircraft feed | `adsbEnabled`, `adsbStatus` | always | AIR + OK, OFF, 429, KEY, OFFLINE, NO GPS, PAUSED, ERR, a 3-digit code, … | 30 s | P2 |
| R8 link | `unidenR8Status` | `lab` | R8 + OFF, SEARCHING, LINKED, NOT PAIRED, NO PERMISSION, BT OFF, ERROR | on change | P1 in `lab` |
| R8 voltage | `r8Voltage` | `lab`, opt-in, only when linked | "R8 LINKED • 12.4V" | seconds | P3 |
| Crowd link | `crowdEnabled`, `crowdState` | always, inside the crowd button | label + OFF, (none), OK, ?, !, …; `play` "NO PLUG-IN", `lab` "NO SABRE" | 15 to 30 s | P2 |
| Wi-Fi scans limited | `wifiThrottledDetected` | until dismissed in `play` | `play` "WI-FI SPEED", `lab` "WI-FI THROTTLED • TAP FOR FIX" | once | P3 |

Health levels are OFF (grey), OK (green; violet for aircraft, blue for crowd), PENDING (amber) and ERROR (red). Only the
color and the words separate them. "429", "KEY" and "ERR" mean nothing to most people.

On the 360 dp store screenshot the BLE count is cut to a sliver and the WIFI count is gone.

### 1.7 The list ("ACTIVE SIGNALS")

All alerts, sorted: locked-out and muted at the bottom, then by score, then by signal. It re-sorts live. It includes the top alert again.

| Element | Rule | Text today | Priority |
|---|---|---|---|
| Header | always | "ACTIVE SIGNALS (4) • 1 QUIET" | P2 |
| Unmute hint | a driver mute exists | "MUTED 5 MIN • TAP AGAIN TO UNMUTE" | P2 |
| Empty, idle | not scanning | "Scanner idle" | P2 |
| Empty, scanning, `play` | no items | "Listening for police equipment. Hearing nothing is normal, above all at home. Below 15 mph, minor alerts are shown but not spoken. Tap TEST to see and hear an alert." (166 chars; the middle sentence only with Quiet Ride on) | P2 |
| Empty, scanning, `lab` | no items | "No matched RF or crowd threats in range" | P2 |

One card:

| Element | Rule | Longest | Priority |
|---|---|---|---|
| Source icon | BLE, Wi-Fi, crowd, remembered, R8, aircraft; fire/EMS has its own | - | P1 |
| Title | crowd: the street first; otherwise the full name | 43, one line, cut | P1 |
| Glyph + distance | table 1.4 and 1.5 | "◀▶ 100–300 ft • -62 dBm" | P1, dBm P3 |
| Crowd line | type, age, route | "SPEED CAM • 59 min ago • PARKED – SILENT" | P1 |
| Aircraft line | operator, id, altitude | "King County Sheriff • N305DK · B407" | P3 |
| Radio line | vendor, address | "Motorola Solutions / WatchGuard • 00:30:44:12:34:56"; `play` cuts a patrol car's address to "00:30:44:…" | P3 |
| Evidence | why it matched | up to ~100 chars, cut | P3 |
| Signal bar | always | 8 segments | P2 |
| R8 mute result | `lab`, R8 cards, 8 s | "R8 not muted: the R8 is sounding a different alert" | P1 while shown |

State badges. Several can be true at once:

| Badge | Rule | Editions | Priority |
|---|---|---|---|
| MUTED | driver mute, 5 min | both | P1 |
| LOCKED | locked out at this place | both | P2 |
| OFF-ROUTE (MUTED) | crowd, not on this road | both | P2 |
| MUTED ON R8, R8 MUTE MEMORY, R8 AUTO-MUTE, R8 BLOCKED, R8 QUIET RIDE | the R8 muted it itself | `lab` | P2 |
| ORBITING, PASSED, LAST HEARD 12s | as in the banner | both | P1 |
| FIRE / EMS | emergency router | both | P1 |
| LIKELY FIXED • LOCK OUT? | seen here on separate occasions | both | P2 |
| CONFIRMED, PACING 1:35 | opt-in; mostly invisible, defect D1 | `lab` / both | P1 |
| ON FOOT?, SEEN 3× • LAST DEC 16 | opt-in; mostly invisible, defect D1 | `lab` | P2 |

"Show-only" items (`hudOnly`: generic fleet routers, far crowd reports while parked) have no badge, except that a crowd card says
PARKED – SILENT. They look like live alerts that never made a sound.

**Detail sheet** (tap a card): name, vendor, signal graph (up to 3 min), then label and value rows: Confidence, Why, Heard as, Radio,
Signal, Frequency, Movement, Distance, Direction, Altitude, Aircraft, Fitted to, First heard, Seen before (`lab`), Status. Rows appear only
when they have a value. "SAY IT" reads it aloud, only while scanning. The sheet closes by itself when the alert ends. Its title is 10 sp,
the smallest text on it, and is colored by confidence, while everything else in the app colors by type. This sheet is
the right home for all P3 data.

### 1.8 Notices

Order today, top to bottom. N1 to N10 are one amber group; the rest follow.

| # | Rule | Text | Tap | Ed. | Priority |
|---|---|---|---|---|---|
| N1 | scanning, Wi-Fi scanning off | WI-FI SCANNING IS OFF • ROUTERS AND SOME CAMERAS ARE NOT HEARD • TAP TO TURN ON | Wi-Fi panel | both | **P0** |
| N2 | scanning, Bluetooth off | BLUETOOTH IS OFF • MOST SIGNALS ARE NOT HEARD • TAP TO TURN ON | Bluetooth settings | `play` | **P0** |
| N3 | scanning, no English voice, mode is voice + tones | NO ENGLISH VOICE ON THIS PHONE • ALERTS HAVE TONES ONLY • TAP TO INSTALL | voice install | `play` | P2 |
| N4 | scanning, notifications off | NOTIFICATIONS ARE OFF • STOP ONLY WORKS IN THE APP • TAP TO ALLOW | app notification settings | `play` | P2 |
| N5a | the phone killed the last scan (also when idle) | YOUR PHONE STOPPED THE LAST SCAN AT 12:45 PM • TAP TO PREVENT IT | guide dialog | `play` | P1 idle, P2 driving |
| N5b | scanning, battery restricted, known maker, not seen yet | THIS PHONE MAY STOP LONG SCANS • TAP FOR THE FIX | guide dialog | `play` | P2 |
| N6 | scanning, Location off | LOCATION IS OFF • NO WI-FI RESULTS, NO LOCKOUTS • TAP TO TURN ON | location settings | both | **P0** |
| N7 | scanning, had a fix, none for 10 s | GPS SIGNAL LOST • SPEED, DIRECTION AND DISTANCES ARE FROM THE LAST FIX | - | both | **P0** |
| N8 | scanning, battery restricted | BATTERY OPTIMIZED • SCANS MAY STOP • TAP: SET SENTINEL TO "UNRESTRICTED" | battery settings | `lab` | P2 |
| N9 | count > 0 (also when idle) | 3 LOCKOUT SUGGESTION(S) • SEE LOGS TAB | - | both | P3 |
| N10 | count > 0 | 1 LOCKOUT(S) WAITING FOR A GPS FIX | - | both | P3 |
| N11 | opt-in, scanning, after 8 s | NOT READY • GPS: NO FIX YET • R8: SEARCHING • CROWD: SABRE NOT INSTALLED • AIR: OFFLINE; once for 5 s: READY • ALL SYSTEMS ONLINE | Bluetooth settings, only if that is a cause | both | P1 |
| N12 | opt-in, scanning, power saving active | PHONE HOT • REDUCED SCANNING, PHONE VERY HOT • PATROL SCANNING ONLY, BATTERY 18% • LIGHTER SCANNING, BATTERY SAVER • LIGHTER SCANNING | - | both | P2, critical P1 |
| N13 | scanning, area activity | POLICE ACTIVITY NEARBY • GENERAL AREA ONLY | - | `play` | **P0** |
| N14 | opt-in, scanning, several units | POLICE SCENE • 3 UNITS; `lab` also POLICE SCENE • OFFICERS OUT | - | both | **P0** |
| N15 | opt-in, scanning, known spot ahead | PATROL SPOT AHEAD • 0.3 MI • SEEN 4 DAYS | - | both | P1 |
| N16 | opt-in, scanning, R8 hotspot ahead | KA HISTORY AHEAD • 0.4 MI • 4 OF 9 PASSES | - | `lab` | P1 |
| N17 | opt-in, for 90 s after a unit is gone | LAST: PATROL ROUTER • CLOSEST ~150 FEET • 2 MIN • 4:32 PM | - | both | P3 |
| N18 | opt-in, Android Auto connected | ANDROID AUTO • FULL CALLOUTS, NO OVERLAY | - | both | P3 |

Facts for the design:

- Three different things share one look: **warnings about the road** (N13 to N16), **"I cannot see" warnings** (N1, N2, N6, N7, N11)
  and **housekeeping** (the rest). They need three treatments. Housekeeping can wait until the car is stopped or the scan is idle.
- Suggested rule, for the lead to accept: while driving show at most one "cannot see" line and one road line, with "+2 more" opening the
  rest. In idle show all.
- No notice can be dismissed except N5 (by opening the guide) and the Wi-Fi speed pill (`play`).
- Tappable notices are about 30 dp tall, or 43 dp with two lines. The target is 56 dp.
- Text is 10 sp and limited to two lines with no ellipsis. On a 360 dp phone at font scale 1.15, N1 and N3 need three lines, so the
  "TAP TO ..." part is cut off (computed). The full N11 needs three lines at normal size.
- In `lab`, Bluetooth being off has no notice of its own. It shows only as a grey BLE pill.

### 1.9 Where today's HUD is not honest

These are display facts, not detection logic, so the redesign can fix them. Copy changes need the lead's yes.

| | Today | Should convey |
|---|---|---|
| H1 | Audio mode "Visual Only", or volume at zero, still shows a speaker and "AUDIO" | alerts are silent |
| H2 | Speed is "0" from START until the first fix | no speed yet |
| H3 | GPS lost: speed freezes at full strength, with only a notice to explain it | the number is old |
| H4 | After STOP, the last speed, heading and Quiet Ride badge can stay on screen | idle |
| H5 | Master mute on and an alert on top: no mute mark on the banner | visual only, by your choice |
| H6 | Top item muted or silenced: banner says all clear, the list shows it | "1 muted" near the all-clear |
| H7 | "BLE + Wi-Fi + Air Active" while the aircraft feed is offline | real health |
| H8 | Aircraft altitude and report age can be old, with no mark | age, where it matters |

### 1.10 Controls and callbacks

| Control | Where | Size today | Action | Ed. |
|---|---|---|---|---|
| START / STOP | controls | 1.35 share x 48 dp | `onToggleScan`. START may open a disclosure or permission dialog | both |
| AUDIO / MUTED | controls | 0.85 share x 48 | `onToggleMasterMute` | both |
| CROWD (SABRE in `lab`) | controls | 0.85 share x 48 | `onToggleCrowd(!on)`. Turning on opens a consent dialog in `play` | both |
| RAW RF | controls | 56 x 48 | saves the last 45 s of raw radio, then the share sheet | `lab` |
| TEST | controls | 56 x 48 word; `lab` 44 x 48 bug icon | `onTriggerTestAlert`: an 18 s demo with one alert per type. Also works when idle, but then silently | both |
| Wi-Fi speed pill | speed card | ~24 dp tall | opens an explanation. `play` can dismiss it for good | both |
| WHAT IS IT? | above the radar | full width x 40, opt-in | speaks the top alert | both |
| Notices | see 1.8 | ~30 dp tall | settings or guide | both |
| Card | list | whole card | opens the detail sheet | both |
| Mute / unmute | card | 48 x 48, 18 dp icon | `onMuteThreat(muteKey)`: 5 min toggle. Hidden for off-route, and for alerts the R8 muted itself | both |
| Not police (bus or fleet) | card | 48 x 48 | `onMarkNotPolice`. Only patrol routers with a visible network name. A toast confirms | both |
| Lock out here / remove | card | 48 x 48 | `onLockoutThreat`. Not for crowd or aircraft. A toast appears for "waiting for GPS" and "removed", **none for "saved"** | both |
| SAY IT | detail sheet | full width | speaks this alert | both |
| HUD, MAP, LOGS, SETUP | nav bar | 80 dp | tabs | both |

A card can carry three buttons, 144 dp, which leaves about 150 dp for text at 360 dp.
STOP is the biggest and brightest object on the screen for the whole drive.

### 1.11 `play` and `lab` side by side

| | `play` (Harkway) | `lab` (Sentinel R8) |
|---|---|---|
| R8 pill, alerts, voltage, hardware mute, hotspots, CONFIRMED | - | yes |
| RAW RF, custom rules, SEEN BEFORE, ON FOOT? | - | yes |
| Worn devices | area notice only | full alerts |
| Patrol car address | shortened | full |
| Patrol car distance and dBm | hidden below 10 mph or without fresh GPS | always |
| Crowd | off by default, consent first, "NO PLUG-IN" is grey | on by default, "NO SABRE" is red |
| Hints for new users, N2 to N5, long empty text | yes | - |
| Smallest pill text | 11 sp | 9 sp, some 8 sp |
| Font scale | capped at 1.15 | follows the system |
| Quiet title | LISTENING | ARMED — ALL CLEAR |

A test (`PlayEditionTest.noAlertTextMentionsAnOfficer`) fails the build if `play` alert text mentions an officer, on foot, body, worn or sidearm.
The LAB mark is new: nothing on the HUD tells the two apps apart today except the words above.

### 1.12 How often things change

| Event | Rate | Visible effect |
|---|---|---|
| GPS fix | ~1/s | speed, heading, exact bearings and distances |
| Service tick | 1/s | silent-for, pacing, distances, re-sort |
| New detection | up to 4/s | top alert may change |
| R8 frame (`lab`) | up to 4/s | bars, direction, mute state |
| Packet counters | 1/s, in their own flow | two pills only |
| Crowd and aircraft positions | re-projected 1/s, data every 30 s | bearing, distance |
| Phone checks | 3 s (battery 30 s, power 5 s) | notices |

A track leaves the list after 25 s of silence (patrol router), 60 s (Wi-Fi) or a speed-dependent time (Bluetooth).

### 1.13 States every design must draw

| # | State | What it stresses |
|---|---|---|
| S1 | Idle, first ever open | what to do next |
| S2 | Quiet scan, 63 mph, all healthy | **the main screen**; calm, static, not empty |
| S3 | Quiet scan, no GPS yet | speed unknown |
| S4 | Camera, ahead right, 410 ft, approaching | the ideal alert |
| S5 | Patrol router, `play`, 6 mph: no distance, no direction | the poorest alert must still look finished |
| S6 | Same alert gone quiet for 12 s, then passed | fading without vanishing |
| S7 | Crowd report: street, 4 min old | text-led alert |
| S8 | Circling aircraft, 3.2 mi | far, low urgency |
| S9 | R8 Ka plus patrol radio (`lab`) | two strong alerts at once |
| S10 | Five alerts, two quiet | list order and overflow |
| S11 | Quiet at the top, one muted item in the list | H6 |
| S12 | Area activity with no alert (`play`) | no direction, no distance, no object |
| S13 | Location off while driving | the app is blind |
| S14 | Everything wrong: N1, N2, N3, N4, N5b, N12 together | the notice cap |
| S15 | Alert on top while master mute or Visual Only is on | H1, H5 |
| S16 | S4 at font scale 2.0, in landscape at 360 dp tall, and with the night tint | the breakers |

---

## 2. What it costs to draw

### 2.1 What runs when

| Runs | Trigger | Rate while scanning |
|---|---|---|
| Radar canvas | endless sweep (3.2 s a turn) and blip pulse (0.7 s) | **every display frame**, alert or not |
| Banner dot | endless pulse (0.9 s) | **every display frame** in the no-alert state |
| Banner background and border | endless pulse (0.48 s HIGH, 0.9 s others) | every frame during an alert |
| Arrow cluster | endless blink (0.26 s fast closing, 0.55 s pacing) | every frame in those cases |
| ORBITING badge | endless pulse (0.65 s), one per badge | every frame |
| `SentinelRootApp`, the Scaffold and `HudScreen` | any new `hudState` | 1 to 4 per second |
| Notice functions, speed card, pills, controls | they take the whole `hudState` | 1 to 4 per second |
| Banner, list, cards | a new alert object | 1 to 4 per second with alerts, rarely without |
| BLE and WIFI pills | own counter flow | 1/s, only these two. **The pattern to copy** |

Kotlin 2.0.21 has strong skipping on, so a composable is skipped when it gets the *same instance* back. That already protects the banner
and list on a pure GPS update. It does not protect anything that takes `hudState`, because that is a new object each time, even when
only latitude changed and nothing on screen uses it.

### 2.2 Findings (inferred, not measured)

| | Finding | Where |
|---|---|---|
| C1 | **The empty state never lets the screen rest.** The sweep and dot ask for a new frame at 60 to 120 Hz for hours. It is the largest avoidable cost, and it breaks "nothing animates except the alert" | 943-1060, 372-389 |
| C2 | With night mode the whole HUD is drawn into an offscreen buffer and multiplied, so each sweep frame redoes a full-screen composite | `DisplayCare.kt` |
| C3 | The banner pulse is drawn in `drawBehind` with no layer of its own, so its parent layer is likely re-recorded each frame. `alpha(1f)` creates no layer | 403-424 |
| C4 | The radar allocates each frame: a `Stroke` per ring, arc and outline, an iterator, local functions. Paths, dashes and the gradient are cached | 1019-1340 |
| C5 | Each signal bar is 8 weighted, clipped boxes. Five cards and the banner make 48 layout nodes that change up to 4 times a second | 882-907 |
| C6 | Per update: notices list rebuilt, readiness re-evaluated, `String.format` and `buildString` for each card | 2343-2495, 2191-2254 |
| C7 | The signal graph builds a new `Path` on each draw | `ThreatDetailSheet.kt` |
| C8 | The app never reads the system "Remove animations" setting. Compose itself then freezes endless animations at their last value (checked in the library, 1.7.x), so the cost stops, but the radar arm stays painted, stuck pointing right | 155, 1043 |

### 2.3 Rules for the new HUD

1. **No alert means no frames.** Between data updates the quiet screen requests nothing. Show "alive" with something that changes at most once
   a second as data arrives.
2. An alert may animate once on arrival (about 300 ms), then hold still. If a pulse is kept, limit it to the first few seconds.
3. Reduced motion = app switch, power saver **or** the system setting, read in one place and passed down. Every meaning carried by motion needs a still form,
   first of all "fast closing".
4. Anything that animates gets its own `graphicsLayer`, and its value is read only in the draw or layer block.
5. No blur, no animated gradient, no whole-screen alpha or offscreen layer. Fade stale items with color tokens, not `alpha`.
6. Build paths, strokes and text layouts in `drawWithCache` or `remember`. Allocate nothing in a per-frame draw.
7. Give each panel a small immutable model, never `hudState`. Round before comparing (whole mph, 10 ft, 5°), so an unseen change is no change.
8. Draw the signal meter as one canvas node.
9. Fixed-width digits for every number that ticks, so nothing shifts sideways.
10. Night as a second palette, not a filter. See 2.4.

### 2.4 Contrast and size today (computed)

| Pair | Ratio | Needs |
|---|---|---|
| Alert title on its tinted banner | 12.5 to 16.5 | passes AAA |
| Red label on dark red (area notice, scene notice) | 4.16 | **fails** AA for small text |
| Crowd blue on its dark blue | 4.09 | **fails** |
| White on red (STOP) | 3.72 | **fails** for 13 sp |
| Dim grey on a card or surface | 3.58 to 3.91 | **fails** |
| Stale card (55%): grey text / red text | 2.87 / 2.14 | **fails** |
| Card border on surface | 1.36 | decoration only |

Night tint (`#9C6A34` multiply, measured against black): white 4.19, amber 3.37, cyan 2.69, red 2.50, violet 2.42, green 2.25, **crowd
blue 1.65**. It also turns cyan green and blue grey-green, so type colors stop matching their meaning.

| Text size | Letter height at 60 cm |
|---|---|
| 8 to 10 sp (most labels today) | 5 to 6.5 arcmin |
| 16 sp (banner distance) | 10 arcmin |
| 20 sp (banner title) | 13 arcmin |
| 26 sp (landscape speed) | 17 arcmin |
| 44 sp (portrait speed) | 28 arcmin |

To reach 16 arcmin takes about 25 sp. 20 arcmin takes 31 sp and 24 arcmin takes 37 sp. The distance, the number a driver wants most, is
smaller than the title above it and about a third the size of the speed.

---

## 3. A component split that keeps behavior

### 3.1 Files

All stay in package `com.sentinelr8.ui.hud`, so callers outside do not change.

| New file | Takes over | Needs |
|---|---|---|
| `HudUiModel.kt` (pure Kotlin) | mapping `SentinelHudState` to small models | state, now |
| `HudNoticeRules.kt` (pure Kotlin) | every rule in 1.8, their order and priority | state, now, hints |
| `HudBadges.kt` | `StatusBadge`, `SignalStrengthBar`, `TrendBadge`, `OrbitingBadge` | values |
| `HudDirection.kt` | arrow cluster, `compactGlyph`, direction in words | `DirectionEstimate` |
| `HudScope.kt` | the radar or whatever replaces it | markers, top id, heading |
| `HudAlertPanel.kt` | the banner | `AlertUi?`, quiet model |
| `HudInstruments.kt` | speed, road, source health, portrait and landscape | `SpeedUi`, `SourcesUi` |
| `HudControls.kt` | the control row, RAW RF | `ControlsUi`, callbacks |
| `HudFeed.kt` | list and card | `FeedUi`, callbacks |
| `HudNotices.kt` | drawing notices, dialogs, settings intents | `List<HudNotice>` |
| `HudScreen.kt` | the two layouts and the detail sheet | all of the above |

### 3.2 Signatures

```kotlin
// Unchanged. MainActivity and the screen renders call this.
@Composable fun HudScreen(hudState: SentinelHudState, onToggleScan: () -> Unit, onToggleMasterMute: () -> Unit,
    onToggleCrowd: (Boolean) -> Unit, onMuteThreat: (String) -> Unit, onLockoutThreat: (DetectedThreat) -> Unit,
    onTriggerTestAlert: () -> Unit, modifier: Modifier = Modifier, onMarkNotPolice: (DetectedThreat) -> Unit = {})

// HudNoticeRules.kt: no Context, no Compose, no Edition reads inside.
enum class NoticeKind { ROAD, BLIND, HOUSEKEEPING }
enum class NoticeAction { WIFI_PANEL, BLUETOOTH, TTS_INSTALL, NOTIFICATIONS, KEEP_RUNNING, LOCATION, BATTERY }
@Immutable data class HudNotice(val id: String, val kind: NoticeKind, val text: String, val action: NoticeAction?)
data class HintState(val guidesNewUsers: Boolean, val keepRunningText: String?)
internal fun hudNotices(state: SentinelHudState, hints: HintState): List<HudNotice>   // today's order, uncapped
internal fun drivingNotices(all: List<HudNotice>): List<HudNotice>                    // the new cap, a separate step

// HudUiModel.kt
@Immutable data class AlertUi(val id: String, val category: ThreatCategory, val title: String, val fullName: String,
    val direction: RelativeDirection, val bearingDeg: Int?, val fastClosing: Boolean, val distance: String?,
    val bars: Int, val trend: ApproachTrend?, val state: AlertState, val detail: String?, val flags: Set<AlertFlag>)
@Immutable data class SpeedUi(val mph: String?, val fresh: Boolean, val road: String?, val quietBelow: Int?)
@Immutable data class SourcesUi(val items: List<PillState>)
@Immutable data class ControlsUi(val scanning: Boolean, val sound: SoundState, val crowd: PillState)
internal fun alertUi(t: DetectedThreat, nowMs: Long): AlertUi
internal fun speedUi(s: SentinelHudState): SpeedUi

// Panels: no hudState, no Context.
@Composable internal fun HudAlertPanel(alert: AlertUi?, quiet: QuietUi, compact: Boolean, reducedMotion: Boolean, modifier: Modifier)
@Composable internal fun HudSpeed(speed: SpeedUi, compact: Boolean, modifier: Modifier)
@Composable internal fun HudControls(ui: ControlsUi, callbacks: HudCallbacks, modifier: Modifier)
@Composable internal fun HudFeed(items: List<DetectedThreat>, callbacks: HudCallbacks, modifier: Modifier)
```

### 3.3 Order

Each step is one commit, builds both flavors, and looks the same until step 9.

| Step | Do | Guard |
|---|---|---|
| 0 | Tests that pin today: notice rules, one render for each state in 1.13, semantics labels | new |
| 1 | Move badges, direction helpers, dialogs, intents | renders |
| 2 | Extract `hudNotices()` | step 0 rules |
| 3 | Move the radar | renders |
| 4 | Move the controls | renders, semantics |
| 5 | Move speed and source health | `HudStatusTextTest`, renders |
| 6 | Move the banner | renders |
| 7 | Move list and card | `HudCrowdTextTest`, renders |
| 8 | Add the small models; panels stop taking `hudState`; read state below the Scaffold | model tests |
| 9 | New tokens, type and layouts, one panel at a time | new renders |

### 3.4 Small behaviors that are easy to lose

| | Behavior | Line |
|---|---|---|
| B1 | An off-route crowd report never takes the banner | 157 |
| B2 | The sheet closes when its alert ends, and survives rotation | 167-171 |
| B3 | A card sorted above the first one is kept in view if the driver has not scrolled | 2018-2026 |
| B4 | `uniqueKeys`: two entries with one id would crash the list | 2010 |
| B5 | R8 alerts mute by band and frequency (`ThreatFusionEngine.muteKey`), not by id | 2038 |
| B6 | No mute button on an alert the R8 muted itself | 2280 |
| B7 | Only BLE and Wi-Fi alerts go stale; a stale top alert stops pulsing | 367-372 |
| B8 | Crowd cards never show the raw id or the raw type | 2197-2199 |
| B9 | `rangeHidden` hides distance **and** dBm **and** peak **and** the graph. Any new place that shows strength must respect it | 583, 2228, 2249 |
| B10 | A crowd report's confidence shows only when HIGH | 508 |
| B11 | Screen stays on while scanning, on HUD and MAP only | `MainActivity` |
| B12 | Tab, scroll and pending permission flags survive rotation | `MainActivity` |
| B13 | START and crowd-on may open a disclosure first | `MainActivity` |
| B14 | Counters are collected with the lifecycle, so not in the background | 931-937 |

### 3.5 Links to other files

- `ReadinessCheck` builds N11 **and what the voice says** from the pill text (`removePrefix("R8")`, `removePrefix("AIR")`), and
  the HUD then filters its result by exact English strings (2460). Renaming a pill label changes speech logic. Keep `HudStatusText` as is and map to new
  display words in the UI model.
- `FloatingOverlayPolicy` holds its own copy of the theme colors and owns the quiet title. It must change together with the palette.
- `StatusBadge` and `openDeveloperOptions` are used by Logs and Setup, `SignalGraph` by the encounter review, `HudStatusText` by the map.

### 3.6 Tests

| Exists | Covers |
|---|---|
| `HudStatusTextTest`, `HudCrowdTextTest` | pill, distance, counter, crowd and header text, unique keys |
| `AlertInsightsTest`, `PatrolCarPrivacyTest` | detail rows, hidden range |
| `PacingAnnouncerTest`, `PowerGovernorTest`, `ReadinessCheckTest`, `KeepRunningTest` | text those notices use |
| `ThreatFusionEngineTest`, `FusionAuditRegressionTest` | order and top alert |
| `FloatingOverlayPolicyTest`, `DisplayCarePolicyTest` | overlay text, night, boost |
| `PlayEditionTest`, `LabEditionTest`, `EditionTest` | what each edition may show |

**Nothing tests the HUD itself**: no notice rule, no layout, no semantics. A JVM render harness (`-Pscreenshots`, Robolectric and
Roborazzi, plus the Compose test library) is being added in the working tree. It is what makes step 0 possible.

Write first: notice rules (one test per row of 1.8, both editions), `alertUi` with missing distance, direction and short name, and a semantics
test for each label in section 4.

---

## 4. TalkBack and font size

### 4.1 Exists today and must survive

| Where | What is said |
|---|---|
| Banner name | polite live region: a new top alert is announced by its full name |
| Mute button | "Master Mute" + the visible word |
| Crowd button | `play` "Crowd reports: <status>", `lab` "Crowd / SABRE: <status>"; the status is full text such as "No answer from <plug-in> · allow Harkway in the plugin", found nowhere else on the HUD |
| TEST | action "Play a test alert"; `lab` icon "Test Alert" |
| RAW RF | action "Capture last 45 seconds of raw RF" |
| Card | action "Alert details" |
| Card mute | "Mute threat for 5 minutes", "Unmute threat", or for R8 "Unmute in Sentinel only. The R8 is not changed" |
| Card, not police | "Not police (bus or fleet): never alert on this network name" |
| Card, lockout | "Lock out here", "Remove lockout" |
| Nav icons | none on purpose; the label is enough (TalkBack used to say it twice) |

### 4.2 Missing

| | Gap | Suggested |
|---|---|---|
| A1 | Direction has no words. The cluster and radar are silent; list glyphs are read as symbols | reuse the sheet's words: "ahead, right" |
| A2 | The announcement is the name only: no direction, no distance | one sentence, "Flock camera, ahead right, 400 feet", spoken when the alert, its direction or "passed" changes, never on each distance tick |
| A3 | Area activity, scene, Location off and GPS lost are not announced | polite live region for P0 notices |
| A4 | The signal bar is 8 anonymous boxes | "signal 6 of 8" |
| A5 | Mute and crowd are plain clickable surfaces | toggle role with on/off state |
| A6 | A card is many small stops | merge into one, with the buttons as custom actions |
| A7 | No headings, no test tags | heading on the list title; tags for renders |
| A8 | Pill color is the only sign of health for BLE and WIFI (dot green or grey) | words: "Bluetooth listening" / "off" |

Whether TalkBack speaks a live region the moment it first appears was not tested. Check on a device.

### 4.3 Font scale

| Edition | Today |
|---|---|
| `play` | `GlanceableFontScale` caps the HUD at **1.15**. Other tabs follow the system in full |
| `lab` | follows the system, and clips |

The product goal is 2.0 without clipping, so the cap must go, or stay only for text that is already glance-sized (an open decision for the
lead). What breaks when it goes:

- the 210 dp row that holds radar and speed, the 48 dp control row, the 40 dp button
- all `softWrap = false` text: pills, badges, distance, speed
- badge rows: "PATROL ROUTER", "MEDIUM" and "▲ APPROACHING" need 248 dp and have 242 dp on a 360 dp phone **already at 1.0**; with PACING they need 340 dp
- two-line notices, which need four or five lines at 2.0
- in portrait the page does not scroll, so growth is taken from the list

What helps: text that starts large needs little growth, so let small text grow to 2.0 and cap only numerals of about 40 sp or more; replace
badge rows by one status phrase; let controls stack in two rows; make the area below the alert scroll at large sizes. Dialogs and the
detail sheet open in their own window and probably already get the full scale. Check that too.

---

## 5. Defects found while reading

Existing bugs, listed for the lead to decide. Nothing was changed.

| | Defect | Effect | Where |
|---|---|---|---|
| D1 | The second badge row shows only if the alert is passed, stale, likely fixed or fire/EMS | CONFIRMED, PACING, ON FOOT? and SEEN BEFORE are normally invisible on cards, although Setup promises them there | 2156 |
| D2 | A successful lockout gives no feedback; only "waiting" and "removed" do | looks like the tap did nothing | `MainActivity` |
| D3 | Visual Only still shows AUDIO (H1) | the driver expects sound | 1651-1689 |
| D4 | Fast closing exists only as a blink | lost with reduced motion | 666-682 |
| D5 | Card, sheet and voice round distance differently: the card cuts down to 10 ft, the voice rounds, the sheet goes to miles at 0.1 | one alert can be "410 ft" on screen and "420 feet" aloud; "620 ft" on the card is "~0.1 mi" in the sheet | `formatDisplay`, `ThreatDetailText` |
| D6 | "LOCKOUT(S)", "SUGGESTION(S)" | unfinished copy | 2391-2394 |
| D7 | No notice in `lab` when Bluetooth is off | a grey pill is the only sign | 2353 |
| D8 | BESIDE lights both sides even when the bearing is known | loses a true left or right | 698-699 |
| D9 | With the system "Remove animations" on, the radar arm is drawn frozen instead of hidden (C8) | looks broken | 155, 1043 |
