# Merged heuristic audit

Six reviewers (driver safety, accessibility, Nielsen heuristics, visual craft, enthusiast, Play reviewer) audited the renders and the code. A second pass checked each finding. This file merges the duplicates into 37 problems and ranks them.

**How to read it**

- Severity: 4 = can mislead or fail a driver, or sink the store review. 3 = major. 2 = minor. When merged findings differed, the verified, corrected level is used.
- Pictures are baseline render names, `edition/screen__state__config.png`. Code lines are from the baseline and may have moved.
- Sizes in arc minutes (') are at 60 cm: 1 dp = 0.91'. The comfortable reading size is 20', the usual minimum 16', the hard floor 12'.
- **[U]** = not verified, or only partly. Read what is written next to it before relying on it. Nothing in this audit was tested on a phone, in sunlight, at night or with TalkBack running.
- "Lab" and "play" are given only when a problem belongs to one edition.

```
What a driver can read today at 60 cm      0'    5'   10'   15'   20'   25'   30'
                                                        12'   16'   20'
                                                      floor  min  good
speed, portrait                 30.5'  |#############################|
speed, landscape                18.4'  |##################|
alert title, portrait           13.5'  |#############|
alert distance, portrait        10.7'  |##########|
alert title, landscape          10.4'  |##########|
lit direction arrow              9.0'  |#########|
badges, trend ("APPROACHING")    6.9'  |#######|
mini HUD distance               ~6'    |######|
```

Measured on the renders, where the speed is set in a monospace face. `research-safety-standards.md` gives 28.5' and 16.8' for the same sizes in Roboto; both are right.

The one number that passes is the speed. The alert, which is why the app exists, does not.

## Severity 4

| # | Problem | Evidence | A fix must achieve |
|---|---|---|---|
| 1 | **The alert is too small to read.** Title 20 sp and distance 16 sp in portrait, 16 and 14 sp in landscape; trend and badges about 10 sp. The banner takes 11% of the height while about 29% of the screen below it is empty. | `hud__alert-patrol-ble-high__phone`, `__phone-land`, `__small-land`; HudScreen.kt:355, 566-625 | What, where and how far each at 20' or more (about 32 sp); a direction sign of 66 dp or more may carry "where", with its word at 25 sp (open, L3 in `decisions.md`). Distance at 56 sp or more when there is one. Landscape never smaller than portrait. Nothing the driver needs under 16'. The layout must look complete with no distance. |
| 2 | **No alert on Map, Logs or Setup.** The Map keeps the screen awake while driving but never shows the top alert. The mini HUD hides itself while the app is open, and the tab bar has no badge. The voice still speaks unless muted. Level 4 is for the Map, 3 for Logs and Setup. | `map__busy__phone`; FloatingOverlayPolicy.kt:66; RadarMapScreen.kt has no top alert | The same alert, in the same place, on every tab. Listening and mute state readable everywhere. |
| 3 | **It says all is well when it cannot hear.** With Bluetooth off, the big sign stays green; only 2.4% of the pixels change. Lab shows a green "ARMED — ALL CLEAR" and no notice at all. The "Crowd + Air" part of the line under it comes from settings, not from whether they work. Play does add an amber notice, so play alone is a 3. | `hud__bluetooth-off`, `hud__location-off`, `hud__feeds-offline`, `hud__crowd-no-plugin`, `hud__just-started`; HudScreen.kt:162, 394 | The main sign changes word, shape and color when a main source is down. A calm sign appears only when the main sources really work. Both editions. |
| 4 | **Notices have no limit and no rank, and they push out the controls.** Two two-line notices plus an alert leave the control row 46 dp on 360x640; three leave 2 dp. In landscape the radar circle is drawn over the notices and the alert (about four notices at 915x412, three at 640x360). "Wi-Fi off" is listed above "Bluetooth off". One notice lays out fine, and 412x915 keeps STOP. | `hud__worst-case__small`, `__phone-land`, `__small-land`; `hud__lockouts-waiting`; HudScreen.kt:201-245, 2343-2432 | Reserved space for alert, speed, mute and stop. While moving: at most one "cannot hear" line, one road line, and a count. Three ranks that look different. Housekeeping waits until parked. The graphic shrinks first. |
| 5 | **The mini HUD cannot be read.** A fixed 240x70 dp box with text of 7 to 12 sp. At font scale 2.0 lines are sliced. It cuts "POLICE ACTIVITY NE…" and can show the raw word POLICE_HIDING. By default it covers the navigation app's turn banner. A muted alert hides the card, so there is no undo, and a long press silences a network for good. | `mini-hud__patrol__phone`; FloatingMiniHudController.kt:124, 195-262, 395-399 | Direction, short name, distance: nothing else. 16' or more. Mute at 56 dp or more. Grows instead of clipping. |
| 6 | **Play: the hidden distance leaks through the signal.** Below 10 mph, or without fresh GPS, the distance to a patrol car is hidden on purpose. But the bars, "7/8", the scope radius, APPROACHING and the notification's "Bars n/8" keep changing with closeness. The dBm figure and the graph are already hidden. The render shows 63 MPH, which cannot happen; `play/hud__gps-lost` and `play/hud__worst-case` show "~450 ft", which play hides without fresh GPS. These are fixture mistakes. | `play/hud__alert-range-hidden__phone`; PatrolCarPrivacy.kt:40; HudScreen.kt:612, 1074; ScanNotificationText.kt:16-26 | While the range is hidden, nothing on any surface changes with closeness. The reason, in words, covers both low speed and no GPS. (The beep rate also follows the bars. Sound is out of scope: owner decision.) |
| 7 | **A radar sweep is the hero, and it never stops.** The wedge covers 22,196 px; the arc that shows the real direction covers 2,263 px. It turns every 3.2 s and means nothing. A red ring is always lit. The Radar tab icon repeats it. "Remove animations" does stop it, but leaves a frozen wedge. Fast closing is shown only as a blink. | `hud__scanning-clear__phone`; HudScreen.kt:957-1062; MainActivity.kt:79 | No motion while quiet. One short cue on arrival. A still form for every meaning that motion carries. No sweep, crosshair or red at rest. Looks right with animations off. |

## Severity 3: the driving screen

| # | Problem | Evidence | A fix must achieve |
|---|---|---|---|
| 8 | **The scope lies about distance.** Radius comes from signal bars, and each source has its own scale. A camera at 410 ft and a crowd report at 0.4 mi land on the same pixel; an aircraft at 1.3 mi sits as near as a radio at 250 ft. The top alert is painted first, so others cover it. | `hud__several__phone`; `lab/hud__r8-and-radio__phone`; `hud__longest-text__phone` | Either nearness is true and comparable, or only direction is drawn. The top alert is drawn last. |
| 9 | **Names are cut, full of jargon, and differ from the voice.** "Radar / Lightbar Cont…", "Mobile Speed Camera…", "APPROA". The short spoken names exist ("Flock camera", 11 to 22 characters) but the screen never uses them. BLE, RF, ALPR and ADS-B are never explained. | `hud__several__phone`, `hud__longest-text__phone` | A plain name of about 18 characters that matches the voice and is never cut at 360 dp or font 2.0. One small vocabulary on all surfaces. |
| 10 | **Direction is small and ambiguous.** The lit arrow is 9.9 dp. The unlit ones have 1.3:1 to 1.4:1 contrast. "Ahead, right" lights two arrows. The same triangle means "ahead" and "getting closer". No direction word on the HUD. The camera and the router share one Wi-Fi icon. | `hud__alert-camera-high__phone`, `hud__several__phone` | One direction sign of 66 dp or more plus a word. Closing and leaving use another mark. Honest forms for beside, moving with you, and unknown. |
| 11 | **Color means everything at once.** Red is patrol, high, approaching, STOP and error. Cyan is camera, low, brand and own car. A rainbow meter sits on every card, even where no signal exists. APPROACHING has 3.69:1 to 4.4:1. To a deuteranope, blue and purple differ by a color distance of only 0.9, which is the same color. Sunlight figures are a model, not a measurement **[U]**. | `hud__several__phone`, `detail__camera__phone`; CrowdAlertProjector.kt:120 | Color is for urgency only. Kind is a symbol plus a word. Alert text is near-white, or black on a light fill. Strength is one hue, shown once, only where a signal exists. |
| 12 | **STOP is the loudest thing on the screen.** It gives off 23.4% of the light. White on red is 3.72:1. | `hud__scanning-clear__phone` | Quiet, easy to hit, 4.5:1 or more, not the alert color. TEST and the crowd button leave the driving row. RAW RF (lab) saves only the last 45 s, so it is needed right after passing a car: quieter, but still one tap away. |
| 13 | **The calm screen was never designed.** 24 text items. An empty box takes 41% of the height and, in play, holds a 30-word paragraph. Packet counters ("BLE 4.8k"). | `hud__scanning-clear__phone` | Calm is its own composition: speed and one listening sign. Teaching text when parked. Counters in details. Errors in words, not "AIR 429". |
| 14 | **An alert says everything several times.** 33 text items with one alert, 46 with five. Signal strength is shown six ways. The order in which eyes read it is the auditors' estimate **[U]**. | `hud__several__phone` | Three facts, once. The second alert is one compact "also" line, then a count. |
| 15 | **Old values look live.** After GPS is lost the speed stays at 63. Before the first fix it says 0 MPH. Position expires after 120 s and heading after 90 s; speed never does. | `hud__gps-lost__phone`, `hud__just-started__phone` | Unknown is never a number. A stale value is marked on the value itself. |
| 16 | **Play: activity in the area looks like all-clear.** A green STAY ALERT sits above a small red strip at 4.16:1. The widget and quick tile still say "Scanning, all clear". | `play/hud__area-activity__phone` | Its own state, between calm and a located alert. One element. It says "general area only". |
| 17 | **The layout jumps when an alert arrives (portrait).** STOP moves 39 dp, and by hundreds of pixels with notices. The list re-sorts every second. | `hud__scanning-clear__phone` against `hud__several__phone` | Fixed zones and reserved alert space. No reordering under a finger. |
| 18 | **All alerts are equally loud.** A weak camera match gets the same plate as a strong patrol match; only pulse speed differs. | `hud__alert-camera-low__phone` against `hud__alert-patrol-ble-high__phone` | At least two visual weights, taken from facts the app already has, that survive greyscale. |
| 19 | **Passed and lost look live.** Only 2% of pixels change. "LAST HEARD 12s" falls to 2.9:1 because the whole card fades. | `hud__alert-passed__phone`, `hud__alert-signal-lost__phone` | Calmer states of their own, in which the state word gains contrast. |
| 20 | **It is hard to tell what is muted, and for how long.** A muted banner looks the same. "Visual Only" still says AUDIO. Card icons show the action; the button shows the state. The mini HUD's MUTE becomes Master Mute when nothing is on top. The notification's MUTE is always Master Mute. | `hud__alert-muted-one__phone`, `hud__alert-muted-master__phone`, `hud__muted-clear__phone` | Silence is visible both in calm and in an alert. One rule for icons. Each mute label says what it covers and how long. |
| 21 | **No action next to the alert, and permanent actions are one tap away.** Card icons touch each other. "Not police" and lockout sit beside mute. Corrections: lockout shows a LOCKED badge and can be undone; WCAG 2.5.8 is not broken. | `hud__several__phone` | One large, fixed mute for the top alert. Permanent actions only when parked, with a label and an undo. |
| 22 | **"7/8" sits in the distance slot when there is no distance** (severity 2). | `play/hud__alert-range-hidden__phone` | A missing distance looks like a decision, never like another number. |
| 23 | **Landscape is portrait's leftovers.** The tab bar and gesture area take 25% of the height (36% on small). Speed shrinks from 44 to 26 sp. | `hud__alert-patrol-ble-high__phone-land` | Its own composition. Sizes at least as large as portrait. Tabs on the long edge, or gone while driving. |
| 24 | **Night is a filter over the HUD only.** It pushes the alert title to 3.8:1, STOP to 1.8:1 and CROWD OK to 1.5:1, while the cyan tab icon stays at 13.7:1. It is off by default. | `hud__night__phone`; DisplayCare.kt:66-90; MainActivity.kt:435 | A designed night palette on every surface. The alert stays at 7:1 or more and is the brightest thing. |
| 25 | **Font scale 2.0 breaks.** Play caps the HUD at 1.15, so tab labels outgrow the alert. Lab wraps STAR/T and STO/P. At 2.0 the widget looks the same for "alert" and "listening". Correction: a bare "SABRE" or "AIR" when idle is intended. | any `*__phone-f200`, `*__small`; NewUserGuides.kt:126 | Large base sizes, then reflow. No hidden cap. The state word is the last thing to disappear. |
| 26 | **TalkBack gets fragments.** One live region, on the name only. No roles or states, unnamed switches, map markers that are only pixels. Read from code; behavior on a device not tested **[U]**. | HudScreen.kt | One short sentence per alert: what, where, how far. No live region on values that tick. Every switch named. |

## Severity 3: other screens and surfaces

| # | Problem | Evidence | A fix must achieve |
|---|---|---|---|
| 27 | **Map.** Own car and camera are nearly the same cyan dot (8.5 and 8 dp). In play, a drawing-order bug can hide the car. Coordinates are the headline. Filter chips are see-through and about 25 dp high. Trips are not framed. History squares are red. Contrast over real streets is not measured; the harness draws invented ones **[U]**. | `map__busy__phone`; RadarMapScreen.kt:659 | The car is unmistakable and always on top. Kinds differ by shape. "Heard here" is not "car is here". The road, not coordinates. Credits always visible. |
| 28 | **Logs, trips and export.** "TELEMETRY LOGS", OUI and hex on the first level; no grouping by day or place. Clearing removes learned cameras without saying so. Exports carry full addresses and coordinates; read from code, no export was made **[U]**. | `logs__*` (including `logs__trips`) | A drive history by day and drive, in plain words. Technical data one step deeper. A warning about what clearing loses. (Masking exports: owner decision.) |
| 29 | **Detail sheet.** The title is the smallest text on it (10 sp). The distance can differ from the card ("100–300 ft" against "100–450 ft"). It closes while being read. The graph has no labels. | `detail__*` | The title is a title. One distance everywhere. The sheet stays until closed and says "last heard". |
| 30 | **Setup.** 11 screens long (21 at font 2.0; lab 12 and 25). An "off" switch has 1.13:1. "On" comes in several colors. The ways to silence something are spread over five or more places. | `setup__*` | Short groups with summaries. One switch style, visible when off. All silencing in one place. The tab stays "Setup"; "About & Privacy" stays last. |
| 31 | **Idle, first run and sample alert.** Problems appear only after START. No step count. TEST shows five things at once. | `hud__idle__phone`, `first-run__*`; TEST button in HudScreen.kt | Problems are visible before START. The sample shows one clean alert and is labelled as a sample. |
| 32 | **Words and claims.** Up to six names for one state. "HIGH" means match confidence but reads as danger. A fire or EMS router is headed PATROL ROUTER. "~" is used unevenly. Aircraft tail numbers on the HUD. | `hud__several__phone`, `widget__*`, `notification__*`, `mini-hud__clear` | One state word list for all surfaces. Confidence in words ("strong match", "possible"). "About" for estimates, always. |
| 33 | **Icon and store pictures.** The launcher icon is a target. The notifications use the system compass, a crosshair. Listing picture 1 is overloaded and picture 4 shows settings. How the icon looks on a store shelf or in the real status bar is inferred **[U]**. | `icon__launcher`; SentinelScanService.kt:2523, 2764, 2819; CarBluetoothReceiver.kt:81 | One mark for launcher, notification, tile and empty states. No target, crosshair, badge or shield. |
| 34 | **Type and boxes.** Monospace nearly everywhere, about 32% wider than needed. Surfaces differ by 1.09:1 to 1.11:1, so about 38 borders do the grouping. Dim text at 3.58:1 to 4.34:1. | all HUD renders | Space and size do the grouping. A readable sans. Dim text passes AA, or 7:1 on driving screens. |
| 35 | **Facts the app has earned are never shown on cards.** SEEN, ON FOOT, CONFIRMED and PACING are hidden by a condition. Mostly lab; PACING also play. | HudScreen.kt:2156 | Each fact has a place, or is removed on purpose. ON FOOT and SEEN stay out of play. |
| 36 | **Back leaves the app** from any tab. Read from code, not tried **[U]**. | MainActivity.kt | Back returns to the driving screen first. |
| 37 | **Lab has no mark of its own** (severity 2, owner requirement). Lab and play renders are easy to mix up. | any lab HUD render | A LAB mark visible in the app, launcher, widget and notification, that never competes with an alert. |

## Severity 2 and 1, short

- Battery-critical text 3.43:1; log badges 3.65:1 to 4.05:1 (part of 11).
- "Surveillance camera" for a generic Verkada node (part of 32). "POLICE HIDING" and counts of units moving with you read as tracking.
- "Hunting" words in Setup (severity 1).

## What must survive

The current app gets real things right. A redesign that loses these is worse, however it looks.

**On the driving screen**

- Speed is a true glance number (30.5', 17:1). Keep it that good or better.
- The engine picks one top alert, and it is always at the top. The whole top area changes when it arrives.
- Direction is honest: a wedge when it is rough, two arcs for "beside, side unknown", a dashed ring for unknown. No invented dot.
- Distance is honest: "~450 ft", "100–300 ft", "NEAR", or nothing.
- Heading-up. Shapes differ by kind (diamond camera, plane, ringed dot, arc).
- True black. Alert text at 12.5:1 to 16.5:1.
- One tap to mute, one tap to stop, each with an icon and a word.
- Muted and off-route items stay listed, dimmed, and never become the main alert.
- LAST HEARD and PASSED exist as states. The reduced-motion version is complete.
- In landscape the alert and the instruments sit side by side.
- A fault notice says what is lost and how to fix it.

**Around it**

- Four labelled tabs that keep their state. "Setup" and "About & Privacy" (last) are named in the store documents.
- First run is the best screen in the app for tone and accessibility. Keep its texts and consents word for word.
- Area activity stays vague on purpose: no direction, no distance, not on the map.
- Depth is one level down, not gone: signal graph, evidence, verdict buttons, "SAY IT".
- Memory features: learned cameras, muted places, trips. Verdicts only when parked. Destructive actions ask first.
- Map follow and recenter, dark tiles, visible credits.
- Labels for screen readers that explain consequences.
- Privacy: hidden range and masked address in play. Crowd reports off by default, with age and route shown.
- "Listening. Calm until it matters" is the right promise. Night as warm and dim is the right intent.

## Open points between reviewers

| Point | Positions |
|---|---|
| Touch target while driving | Owner's floor is 56 dp. Euro NCAP is about 64 dp. Research prefers 76 dp for mute and stop. |
| Red | None at all, faults only, or a second step for the strongest alert. |
| Alert wording | Voice and logic are frozen. Whether the screen may use the short spoken name is open. |
| Font scale cap | Accessibility wants it gone. The cap was added to keep the HUD in one piece. |
| Beep rate in play | It leaks closeness when the range is hidden, but sound is frozen. |
| Exports | Useful evidence for the owner; a location file about police for a reviewer. |
| Cockpit style | The owner's first choice; a careless version looks tactical. |
