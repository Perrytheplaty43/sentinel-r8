# Code audit: every surface outside the Compose screens

Branch `ui-redesign`, commit `0eb003c`, read 2026-12-22. No code was changed. Line numbers are for that commit. Paths are relative to `app/src/main/` unless they say otherwise;
`K/` stands for `app/src/main/java/com/sentinelr8/`. "Harkway" = `play`, "Sentinel" = `lab`.

How sure each statement is:

- No mark: read in the code, or in the Android documentation (links at the end).
- **[measured]**: drawn from the values in the code in a browser with stand-in fonts (Arial and Consolas, scaled to
  Roboto and Droid Sans Mono widths). Good to a few percent, not a device test.
- **[inferred]**: follows from the code or from general Android knowledge, not seen on a device.

Fixed limits from the owner (`docs/design/decisions.md`): **no sound or vibration change**, and when an alert fires and what it
says stays the same.

## 1. The eight findings that matter most

1. **The status-bar icon is a crosshair.** Every notification uses the framework drawable `android.R.drawable.ic_menu_compass`.
   Android tints only its alpha channel, and that shape is a ring with four spikes: it reads as a gunsight **[measured]**. It is the most
   visible brand mark in the app, on screen for the whole drive, and exactly the look the brief forbids. The start/stop tile uses it too.
2. **The app has no icon of its own at small size.** No notification icon, no tile icons, and the themed-icon layer reuses the
   full-color launcher art. One 24 dp glyph would fix six surfaces.
3. **Harkway and Sentinel have the same launcher icon**: radar rings, a sweep and a red blip on black, with the center commented
   "Center reticle". There is no `src/lab/res` or `src/play/res`, so there is nowhere for the LAB mark to live yet.
4. **The floating mini-HUD is not readable while driving.** Text is 7, 8, 9, 9.5 and 12 sp in a fixed 240×70 dp window. The privacy-safe notice
   "POLICE ACTIVITY NEARBY" is cut to "POLICE ACTIVITY N…", and at font scale 2.0 the badge and signal bar are cut off **[measured]**.
5. **The widget says "Scanning, all clear" while the HUD says police activity is nearby.** `QuickStatus.of` never looks at `areaActivity`
   (the area notice exists only in Harkway).
   Harkway's HUD avoids the words "all clear" on purpose; its widget still uses them.
6. **One state has six names**: "LISTENING", "ARMED", "Armed", "Scanning", "SCANNING" and "Harkway · Armed". See section 12.
7. **Machine values reach the driver**: `ALERT: … (HIGH)`, `Bars 6/8 · APPROACHING`, `BLE+Wi-Fi active`, and `POLICE_HIDING` in the mini-HUD.
8. **There is no designed splash screen.** Android 12+ shows the launcher icon on black by default; Android 10 and 11 show plain black.

## 2. Inventory

| Surface | File | Harkway | Sentinel | Shown when | Default |
|---|---|---|---|---|---|
| Floating mini-HUD | `K/ui/overlay/FloatingMiniHudController.kt` | yes | yes | Scanning, app not visible, overlay permission granted | Alerts only |
| Home-screen widget | `res/layout/widget_quick.xml`, `K/service/QuickWidget.kt` | yes | yes | User places it | none placed |
| Scan notification (8088) | `K/service/SentinelScanService.kt:2747` | yes | yes | Whole scan | always |
| Live Update chip | same, `:2788`; `K/service/LiveAlerts.kt:17` | **no** | yes, Android 16+ | An alert is live | off |
| "Scanning without GPS" (8089) | same, `:2507` | yes | yes | Service runs without its location type | automatic |
| Auto start / stop (8090) | `K/service/CarBluetoothReceiver.kt:48` | yes | yes | Car or parking automation | automatic |
| Watch buzz (8091) | `SentinelScanService.kt:2798` | yes | yes | Strong patrol alert | off |
| Start/stop tile | `K/service/ScanTileService.kt` | yes | yes | User adds it | not added |
| Lock-out tile | `K/service/LockoutTileService.kt` | yes | yes | User adds it | not added |
| Launcher shortcuts (4) | `K/AppShortcuts.kt` | yes | yes | Long press on the icon | always |
| Launcher icon | `res/mipmap-anydpi/`, `res/drawable/ic_launcher_*` | same art | same art | always | |
| Splash | none; `res/values/themes.xml` | default | default | Cold and warm start | |
| Toasts | section 9 | 24 call sites | 30 call sites | After an action | |
| Tones and voice | `K/engine/audio/SentinelAudioEngine.kt` | yes | yes | Section 11 | voice and tones |

There is no `Vibrator` call, no `setSound` other than "none", no `MediaPlayer`, no audio file, no font file and no PNG in the app sources.
All other colors and dimensions of these surfaces are typed in by hand; there is no `colors.xml`, `dimens.xml` or `values-night`.

## 3. Floating mini-HUD

`FloatingMiniHudController.kt` draws, `FloatingOverlayPolicy.kt` decides what it says. Plain Views, because a Service has no Compose lifecycle owners (`:30-35`).

### When it shows

`shouldShowOverlay` (`FloatingOverlayPolicy.kt:58`): permission granted, scanning, app not in the foreground, mode not Off.
"Always" shows it for the whole scan. "Alerts only" shows it for an audible top alert or the area notice.
Hidden while Android Auto projects, if that option is on (`FloatingMiniHudController.kt:82`).

### Layout as built (`:177-266`)

Fixed window **240×70 dp** (`:398-399`), black, 14 dp corners, 2 dp border in the accent color, padding 8/6/6/6 dp.

| Part | Size | Style | Content |
|---|---|---|---|
| Left column | 38 dp wide | arrow 22 sp (15 sp for two glyphs), bold, **10 dp glow** | one text glyph |
| Source tag | | 8 sp mono bold `#9CA3AF` | `RF` `GPS` `R8` `AIR` |
| Badge | | **7 sp** mono bold, accent on 20% accent, 60% accent border | table below |
| Title | 128 dp wide | 12 sp bold `#F3F4F6`, one line, ellipsis | alert name |
| Second line | | 9.5 sp mono `#D1D5DB`, one line, ellipsis | distance and details |
| Signal bar | 8 segments, 4 dp high | accent or `#262D36` | 0 to 8 |
| MUTE button | **48×58 dp** | 9 sp mono bold | `MUTE` / `MUTED` |

### Exact strings

| Field | Values |
|---|---|
| Title, no alert | Harkway `LISTENING`; Sentinel `ARMED — ALL CLEAR` (`FloatingOverlayPolicy.kt:46`) |
| Title, area notice | `POLICE ACTIVITY NEARBY` (`:93`) |
| Title, alert | `threat.displayName`, e.g. `Axon In-Car Equipment`, `Police Hiding · <street>`, `R8 Ka 34.712 GHz` |
| Second line, no alert | `SCANNING · 45 mph` |
| Second line, alert | distance, then altitude / speed / `ORBITING`, or sub-type, or maker: `1.2 mi · 2,400 ft · 95 kt`; `—` if empty |
| Badge | `ARMED` `AREA` `PATROL BLE` `PATROL ROUTER` `FIXED ALPR` `CROWD POLICE` `R8 RADAR` `POLICE AIR` `CUSTOM RF` |
| Arrow | ahead `▲`, ahead left `↖`, ahead right `↗`, beside `◀▶`, behind `▼`, pacing `↕`, unknown `•` (`:118`) |
| Spoken label, card | `Harkway mini HUD. Opens Harkway` (fixed) |
| Spoken label, button | `Mute alert. Long press on a router alert: not police, never alert on this network name` (fixed) |
| Toast after the long press | `"<network>" won't alert again` |

Accents: patrol `#FF2A3B`, router `#FFB020`, plate camera `#00E5FF`, crowd `#3B82F6`, radar `#FF3DF0`, aircraft `#B794F6`, custom `#A855F7`,
all clear `#22C55E`. They are a **second hand-kept copy** of `SentinelColors` (`:48`), so new tokens must be changed in both places or shared.

### Problems

- **Too small.** The badge, the only text that names the kind of alert, is 7 sp. The distance is 9.5 sp.
- **Cut off at normal font size [measured]:** `POLICE ACTIVITY NEARBY` needs about 150 of 128 dp. `1.2 mi · 2,400 ft · 95 kt` and
  `~350 ft · Axon Enterprise` need about 142 dp. The street name of a crowd report is nearly always lost.
- **Font scale 2.0 [measured]:** content needs about 76 dp and has 58. The badge is half gone and the signal bar is fully gone. Text is in sp, the window in dp.
- **Raw enum:** crowd reports put `alert.subtype` in the second line (`FloatingOverlayPolicy.kt:177`), so a real report reads `0.5 mi · POLICE_HIDING`,
  repeating the title in machine form. Test alerts use clean words, so testing never shows it.
- **Contrast:** 7 sp badge text on its tint is 4.8:1 (red), 4.7:1 (blue), 4.5:1 (purple). Passes AA, misses AAA for alert text.
- **Always-on neon.** With nothing to report, the card still has a green border, a green glow and a green badge. That is the opposite of a quiet, dark cockpit, for about 95% of the drive.
- **Arrows are font glyphs.** `↖ ↗ ↕ ◀ ▶` are not in Roboto and come from a fallback font; some phones may draw them as emoji **[inferred]**.
- **TalkBack hears nothing.** The card's label is fixed, so it hides the alert text, and there is no live region. The MUTE label does not say whether it is muted.
- **MUTE is 48 dp wide**, under the 56 dp driving target. The card itself is one tap area that opens the app, right beside it.
- **Redraws about once a second while driving** in "Always" mode: the exact speed is part of the second line. The notification rounds to 5 mph for this reason.

### Constraints

- Views only, or a bitmap / custom `View.onDraw`. A custom view can use the app's own font and draw arrows as paths. Keep the "skip if the model did not change" check (`:148`).
- Window type `TYPE_APPLICATION_OVERLAY` with `FLAG_NOT_FOCUSABLE` (`:121-127`). Android hides it over permission dialogs and some settings pages.
- The position is stored in **pixels** (`overlayX/Y`, default 24, 220) and clamped with the window size. A larger window stays on screen without touching the keys.
- `VIEW_W_DP` and `VIEW_H_DP` are plain constants. The window could use `WRAP_CONTENT` height, but `attach` clamps with the constants (`:118-120`), so both must change together.
- Drag anywhere, tap to open, tap MUTE, long press MUTE: gestures stay as they are.

**May change:** size, shape, colors, type, drawn arrows, order, number of elements, what is quiet when nothing is happening, spoken labels, live region.
**Must not change:** when it shows, what MUTE does, the gestures, the stored position.

## 4. Home-screen widget

Layout `res/layout/widget_quick.xml`, provider info `res/xml/widget_quick_info.xml`, code `K/service/QuickWidget.kt`, text `K/service/QuickControls.kt:26`.

### What it shows

| State | Line 1 (11 sp mono `#9CA3AF`) | Line 2 (16 sp mono bold) | Line 3 (12 sp `#D1D5DB`) | Button |
|---|---|---|---|---|
| Off | app name | `Off`, grey | `Tap START to scan` | `START` |
| Scanning | app name | `Armed`, green | `Scanning, all clear` | `STOP` |
| Scanning, muted | app name | `Armed · muted`, green | `Scanning, all clear` | `STOP` |
| Alert | app name | `ALERT`, red | `Axon In-Car Equipment · 450 ft` | `STOP` |

Picker description: `Scan status, the live alert, and a Start / Stop button`. Background `#F20D1117` with a `#3B4452` line and 18 dp corners;
button `#161B22` with a green line and 12 dp corners. START opens the app and starts; STOP is a broadcast; the body opens the app.

### Problems

- **The area notice is ignored** (finding 5). The same gap is in the tile subtitle.
- **Too narrow at its own target size [measured].** It asks for 2×1 cells. On a five-column grid that is 130 dp: the text gets 44 dp, so `Armed` is clipped and line 3 reads `Scan…`.
  At 170 dp `Armed · muted` is cut to `Armed · m` with **no ellipsis**, because the headline has `maxLines` but no `ellipsize`. The muted state is what gets lost.
- **The button is about 34 dp high [measured]**, under Android's 48 dp minimum. The button line stays green in every state, STOP included.
- **State is mostly color.** No icon, no direction, and no category.
- **Font scale and landscape [inferred].** Three text lines plus padding need about 66 dp; a landscape cell is about 51 dp high.
- **Stale after a crash [inferred].** It is redrawn only when the app process runs (`updatePeriodMillis="0"`), so `Armed` can remain after Android kills the app.

### Constraints

- RemoteViews: only the framework's own view classes (LinearLayout, FrameLayout, RelativeLayout, GridLayout, TextView, ImageView, Button, ProgressBar, Chronometer and a few more). No Compose, no custom view.
- **App fonts are ignored**: widgets inflate in a restricted context and `TextView` then skips font resources (Android 14 sources, `TextView.java:4280`, `RemoteViews.java:6030`). Use a system family, or draw text into a bitmap and give it a content description. Bitmaps have a memory limit, and drawn text does not follow the user's font size.
- Android 12+: give the background `@android:id/background` for a smooth open animation, use the launcher's own widget corner radius, and send several layouts for several widths with `RemoteViews(Map<SizeF, RemoteViews>)`.
- `RemoteViews` built with a size map is Android 12+; Android 10 and 11 need the single layout.
- `QuickStatusTest` pins `Off`, `Tap START to scan`, `START`, `Armed`, `STOP`, `Armed · muted`, `Axon Body · 450 ft`.

**May change:** everything visual, extra sizes, an icon per state, content descriptions, target size. **Must not change:** the three actions and "redraw only when the situation changes".

## 5. Notifications

### Channels (visible to users in system settings)

| Id | Name | Description | Importance | Sound / vibration | Badge |
|---|---|---|---|---|---|
| `sentinel_r8_scan` (`SentinelScanService.kt:2679`) | `<app> Active Scan` | `Live RF threat scanning status and quick mute controls` | Low | none | no |
| `sentinel_r8_auto` (`CarBluetoothReceiver.kt:66`) | `<app> auto start / stop` | `When scanning was stopped automatically, or could not start by itself` | Default | system default sound | no |
| `sentinel_r8_watch` (`SentinelScanService.kt:2801`) | `<app> watch buzz` | `Strong patrol alerts, so a paired watch vibrates. No sound.` | Default | no sound; vibration 0-250-120-250 ms | no |

- `<app>` is `Harkway` or `Sentinel R8`. **Harkway users read "Live RF threat scanning" in system settings.**
- Name and description can be changed at any time by creating the channel again with the same id. Sound, vibration and importance cannot (and are frozen anyway).
- Do not change the ids in `lab`: the owner's channel settings would be lost. In both builds a new id would also reset the user's choice.

### The four notifications

| | Scan (8088) | Without GPS (8089) | Auto start / stop (8090) | Watch buzz (8091) |
|---|---|---|---|---|
| Title | table below | `<app> is scanning without GPS` | `<app> stopped` or `Car connected` | `threat.displayName` |
| Text | table below | `Tap to open <short name> and restore location, lockouts and crowd alerts.` | `<reason>. Tap to start scanning again.` or `<reason> Tap to start <app>.` | same as the scan text |
| Style | plain | plain | BigText | plain |
| Icon | `ic_menu_compass` | same | same | same |
| Color | none set | none | none | none |
| Category | Harkway service; Sentinel navigation | none | status | same as scan |
| Flags | ongoing, alert once, immediate | auto-cancel | auto-cancel | auto-cancel, alert once, gone after 60 s |
| Tap | opens the app | opens the app | opens the app **and starts the scan** | opens the app |
| Actions | `Mute`/`Unmute`, `Lock out`, `Stop` | none | none | none |

`<short name>` is `Harkway` or `Sentinel`.

**Scan notification text** (`:2722-2745`, `ScanNotificationText.kt:15-26`):

| State | Title | Text |
|---|---|---|
| No alert | `Harkway · Armed` | `BLE+Wi-Fi active · 45 MPH`, plus ` · MUTED`. Also `BLE active`, `Wi-Fi active`, `Standby active` |
| Area notice | `Police activity nearby` | same technical line |
| Alert | `ALERT: Axon In-Car Equipment (HIGH)` | `Bars 6/8 · APPROACHING` |
| Aircraft | `ALERT: <operator> · <type> (HIGH)` | `1.2 mi · 2400 ft · ORBITING` |

`Lock out` appears only for Bluetooth and Wi-Fi alerts (`ScanNotificationText.kt:33`).

**Auto start / stop reasons:** `Parked for N minutes`, `Not driving for 30 minutes` (Harkway), `Car Bluetooth disconnected`, `Android closed the app` (Harkway),
`Ready when you are.` (Harkway), `<app> needs precise location before it can start by itself.`, `Android did not let <app> start in the background.`

### Problems

- **Crosshair icon**, no accent color, no large icon: at a glance nothing says which app this is. `LiveAlerts.kt:28` says "the status-bar icon says it is Sentinel"; it is a stock Android drawable.
- **The most useful fact is missing.** For a patrol alert the notification gives no distance and no direction, though both exist; the widget and tile do show the distance.
- **`(HIGH)` is confidence**, but "ALERT … (HIGH)" reads as danger level.
- **Long titles.** The longest built-in name gives a 59-character title; `ALERT: ` and `(MEDIUM)` use 16 of them. One line is cut in the collapsed view **[inferred]**.
- **The GPS warning has no BigText style**, so its 68 characters may be cut before the useful part **[inferred]**.
- **`MPH` here, `mph` in the mini-HUD.**

### Constraints

- The scan notification is the foreground-service notification: ongoing, on this channel, posted at once. Google Play was told it has **Mute and Stop buttons** and shows the alert (`play/fgs-declarations.md:15,41-45`). Keep both labels, or update the declaration and the video.
- Small icon: one color on transparent, 24 dp vector. Only alpha counts. `setColor` tints it in the shade; the status bar is always white or black.
- At most three action buttons, text only on phones (action icons are 0 today). Android decides the layout; custom layouts are possible but rule out the Live Update chip, so avoid them.
- No lock-screen visibility is set, so Android's default applies: on a locked phone that hides sensitive content, the alert text is hidden. Changing that is a privacy choice, not styling.
- It is posted again only when its text changes (`:2701-2703`). New fields must change as rarely as today: rounded distance, not raw.
- `ScanNotificationTextTest` pins the alert strings; `LabEditionTest:47` pins the category "navigation" in `lab`.

**May change without touching behavior:** small icon, accent color, BigText on the GPS warning, channel names and descriptions, large icon.
**Needs the lead's decision:** the alert title and text. The owner fixed "what an alert says". The safe reading covers the spoken words and names; the wording around them (`ALERT:`, `(HIGH)`, `Bars 6/8`) is presentation, but ask before changing it.

### Live Update chip (Sentinel only, Android 16+, off by default)

- Text (`LiveAlerts.kt:30`): a distance such as `0.4 mi` or `450 ft`; else `PATROL` `ALPR` `POLICE` `AIR` `ALERT`; for the R8 `Ka 34.71`, `K 24.15`, `X 10.53`, `LASER`, `RADAR`.
- Built with the platform builder and an extra (`SentinelScanService.kt:2788`), because `androidx.core` 1.15 has no method for it (1.17+ does). **`ProgressStyle` is not used anywhere.**
- Android's rules: plain, BigText, Call, Progress or Metric style; ongoing; has a title; no custom layout; not colorized; the chip is at most 96 dp and always shows the small icon; text under 7 characters is always shown whole, longer text only if it fits. `Ka 34.71` is 8.
- The chip shows the small icon, so today it shows the crosshair.
- Google lists "alerts" as an unsuitable use, which is why Harkway does not have it. `ProgressStyle` would need a start and an end; an alert has neither. Recommendation: do not add it.

### Wear OS

- There is no watch app, no `WearableExtender` and no `setLocalOnly`. Everything on the watch is Android's own copy of phone notifications.
- Ongoing notifications are not copied, so the scan notification stays on the phone. The chip version may be copied, depending on the watch.
- What can reach the watch: watch buzz, auto start / stop, the GPS warning. The watch shows small icon, app name, title and text, so the crosshair and `Bars 6/8 · APPROACHING` land on the wrist.
- May change: icon and color. The buzz itself is frozen.

## 6. Quick Settings tiles

| | Start/stop tile | Lock-out tile |
|---|---|---|
| Manifest | `AndroidManifest.xml:104` | `AndroidManifest.xml:93` |
| Label | `Harkway scan` / `Sentinel scan` | `Lock out threat` (typed into the manifest and the code, same in both builds) |
| Subtitle | `Off`, `Scanning`, `Scanning · muted`, or during an alert the chip text (`450 ft`, `PATROL`) | name of the alert, or empty |
| Icon | `@android:drawable/ic_menu_compass` (crosshair) | `@android:drawable/ic_menu_close_clear_cancel` (an X) |
| Lit when | scanning | there is something to lock out |
| Tap | stops, or opens the app and starts (asks to unlock first) | locks out the top alert, then a toast |

- Both icons are old grey bitmaps with a dark outline. Android asks for a **solid white 24 dp vector**.
- An X that is lit when it can be pressed looks like "close" or "error". "Lock out threat" is lab language in a store app.
- The start tile's subtitle ignores the area notice.
- Neither tile sets `contentDescription` or `stateDescription`. The start tile is a true on/off switch but is not marked `TOGGLEABLE_TILE`, so TalkBack does not call it a switch.
- Limits: the system draws and colors the tile. An app controls only icon, label (18 characters at most in the manifest), subtitle and state.

**May change:** both icons, a different icon per state, labels, descriptions, the toggle mark. **Must not change:** what a tap does. Making the lock-out tile "unavailable" when idle would remove its "No RF threat to lock out" toast, so that is behavior.

## 7. Launcher shortcuts

`K/AppShortcuts.kt:42`, published when the app starts, in this order. Strings in `res/values/strings.xml:5-12`.

| Id | Short label | Long label | Icon | Glyph color |
|---|---|---|---|---|
| `start_scan` | `Start scan` | `Start scanning` | `ic_shortcut_start` play | `#22C55E` |
| `stop_scan` | `Stop scan` | `Stop scanning` | `ic_shortcut_stop` square | `#FF2A3B` |
| `toggle_mute` | `Mute / Unmute` | `Toggle Master Mute` | `ic_shortcut_mute` crossed speaker | `#FFB020` |
| `test_alert` | `Test alert` | `Play a test alert` | `ic_shortcut_test` lightning bolt | `#00E5FF` |

- Each icon is a `#161B22` disc with a glyph at 60%. They are plain vectors, not adaptive icons, so a launcher may shrink them onto a light plate **[inferred]**.
- Four colors for four commands, and red means "stop" here but "patrol car" everywhere else.
- Android suggests 10 characters for the short label and 25 for the long one. `Mute / Unmute` is 13.
- Start and Stop are both always listed, whatever the state.

**May change:** icons, labels. **Must not change:** ids (users can pin them), actions, order.

## 8. Launcher icon, themed icon, splash, theme

### Launcher icon

- `res/mipmap-anydpi/ic_launcher.xml` and `ic_launcher_round.xml` are identical adaptive icons. No bitmap versions, which is right for Android 10+.
- Foreground: cyan ring 64 dp wide with a 2.5 dp line, green ring, cyan sweep, red blip, white dot. Background: black with a `#0D1117` disc.
- The outer ring reaches 66.5 dp, just past the 66 dp safe zone. At 48 dp the rings are hairlines and the blip is a red speck **[measured]**.
- Rings, sweep and blip are the standard image of radar and of tracking apps. Any app in this field could use it, and it works against "calm awareness, never a tracker".
- **The themed layer exists but is not designed:** `<monochrome>` points at the color foreground. Only alpha is used, so the sweep turns to a faint smear and the red blip loses its meaning **[measured]**.
- The same art is in `play/listing/en-US/graphics/icon-512.png` and `feature-graphic-1024x500.png`. A new icon means new store graphics **before** the first upload.
- Specification: 108×108 dp layers, logo 48 to 66 dp, no baked-in mask or shadow, separate one-color layer.

### LAB mark

Android merges `app/src/lab/res/` over `app/src/main/res/` by file name. A LAB icon is one file, `app/src/lab/res/drawable/ic_launcher_foreground.xml` (plus the monochrome one), with no code change.
The same works for a LAB notification icon, but keep one small glyph for both unless the badge is legible at 24 dp.

### Splash

- No `core-splashscreen` library, no `windowSplashScreen*` attribute, no `values-v31`.
- Android 12+ therefore uses the launcher icon on `windowBackground` (`#000000`). Android 10 and 11 show a black window.
- To design it: `windowSplashScreenBackground` (one opaque color) and `windowSplashScreenAnimatedIcon` in `values-v31`. Icon 288 dp with the art inside a 192 dp circle, or 240 dp with a 160 dp circle when it has its own background. Motion at most 1,000 ms. The library (1.2.0) brings the same look to Android 10 and 11.
- The widget, tile and shortcuts start the app through this screen in the car, so it must never hold back the HUD. Recommendation: still icon, no brand line, no added delay.

### Theme XML (`res/values/themes.xml`)

- `Theme.SentinelR8`, parent `android:Theme.Material.NoActionBar`: black window, black bars, no forced dark, `adjustResize`.
- `statusBarColor` and `navigationBarColor` have no effect on Android 15+ with target SDK 36; `MainActivity.kt:87` already draws edge to edge. They still count on older phones before the first frame.
- `colorAccent` is not set, so any framework widget would use Material's default teal **[inferred]**.
- The window background should become the new base color, or the first frame will jump from black to it.

## 9. Toasts

Plain `Toast.makeText`. On Android 12+ the system draws them: **two lines at most, with the launcher icon beside the text**, no styling. So the new icon restyles them by itself.

| Where | Text |
|---|---|
| `MainActivity.kt:146` | `Master Mute on` / `Master Mute off` |
| `MainActivity.kt:151` | `Start scanning first, then run the test alert` |
| `MainActivity.kt:413` | `No GPS fix yet: lockout will be saved at the next fix` |
| `MainActivity.kt:416` | `Lockout removed` |
| `MainActivity.kt:425` | `"<network>" won't alert again (undo in Settings)` (the tab is called Setup) |
| `MainActivity.kt:466` | `No web browser found: <url>` |
| `FloatingMiniHudController.kt:288` | `"<network>" won't alert again` |
| `LockoutTileService.kt:51-54` | `Top threat locked out here` · `Lockout will be saved at the next GPS fix` · `Lockout removed` · `No RF threat to lock out` |
| `RadarMapScreen.kt:465, 472` | `Grant Location permission in Setup first` · `Acquiring GPS fix…` |
| `EncounterReviewSheet.kt:127, 163, 164` | `Couldn't save: <error>` · `Locked out here` · `Couldn't add lockout: <error>` |
| `SightingsLogScreen.kt:211, 228, 759` | `Export failed: <error>` (twice) · `Share failed: <error>` |
| `SightingsLogScreen.kt:717, 723, 726` (Sentinel) | `Start scanning first: the capture holds only the last 45 s of live RF.` · `Captured N KB of raw RF` · `Capture failed: <error>` |
| `SettingsAndSignaturesScreen.kt:972, 975, 1000` (Sentinel) | `No drive log yet: enable it and drive.` · `Share failed: <error>` · `Deleted N drive log file(s)` |
| `SettingsAndSignaturesScreen.kt:1406` | `Choosing your car needs the Nearby devices permission.` · `Wi-Fi ranging needs the Nearby devices permission.` (Sentinel) |
| `SettingsAndSignaturesScreen.kt:2283, 2328` | `No English voice is installed on this phone` · `Location data deleted` / `Could not delete everything. Try again.` |
| `SettingsAndSignaturesScreen.kt:2379, 2380, 2395, 2449, 2451` | `Profile saved` · `Export failed: <error>` · `Import failed: <error>` (twice) · `Imported: N lockouts…` |

- `<error>` is the raw exception message.
- **A successful lock-out from the HUD says nothing** (`MainActivity.kt:419`); from the tile it does.
- A lock-out is a lasting choice made with one tap while driving, and no toast can offer Undo. A snackbar inside the app could. Inside the app, toasts can become snackbars freely. The tile and the mini-HUD have no window of their own for one and must keep toasts.
- Android may drop a toast from the background when the app's notifications are off **[inferred]**.

## 10. Dialogs and system sheets outside the screens

| Dialog | File | Title | Buttons |
|---|---|---|---|
| Permission problem | `MainActivity.kt:271` | `Permission needed` | `APP SETTINGS` / `CLOSE` |
| Location disclosure (Harkway) | `K/ui/onboarding/SharingDialogs.kt:39` | `Harkway needs your location` | `CONTINUE` / `NOT NOW` |
| Crowd consent (Harkway) | `SharingDialogs.kt:34` | `Turn on crowd reports?` | `AGREE` / `NOT NOW` |
| Keep running (Harkway) | `K/ui/hud/NewUserGuides.kt:86` | `Keep Harkway running` | `OPEN APP INFO` / `CLOSE`, and `MORE HELP FOR THIS PHONE` |

- All are Material 3 `AlertDialog`s with default shape and type, so they follow the theme once it changes. Not one is a framework dialog.
- The two disclosure texts are Play policy text: restyle them, do not reword or shorten them. `PlayEditionTest` checks phrases in both.
- Permission prompts, the share sheet and the file pickers are Android's. The app controls only the share title: `<app> Sightings (CSV)`, `<app> Sightings (JSON)`, `<app> drive log <file>`, `<app> raw RF capture <file>`.
- First run, licenses and the bottom sheets are Compose screens and are covered by the screen audits.

## 11. Sound and vibration (frozen: a record of what exists)

### Tones (`SentinelAudioEngine.kt:861`)

Sine waves made in code, 44.1 kHz mono, amplitude 0.42, fades up to 8 ms. "–" is a gap.

| Category | Announcement chime | Repeat pulse |
|---|---|---|
| Patrol, Bluetooth | 587 Hz 80 ms – 35 ms – 880 Hz 100 ms (rising) | 880 Hz 55 ms |
| Patrol, router | 523 Hz 75 ms – 35 ms – 659 Hz 90 ms (rising) | 659 Hz 55 ms |
| Plate camera | 440 Hz 110 ms | 440 Hz 50 ms |
| Crowd report | 698 Hz 65 ms – 25 ms – 523 Hz 65 ms – 25 ms – 784 Hz 85 ms (down, then up) | 784 Hz 50 ms |
| Aircraft | 1175 Hz 120 ms (single high) | 932 Hz 40 ms |
| Radar band | 1047 Hz 75 ms | 1047 Hz 45 ms |
| Custom rule | 622 Hz 90 ms | 622 Hz 50 ms |

Radar-band tones are never heard for real R8 alerts: the R8 sounds its own (`:369`). The area notice uses the patrol Bluetooth chime (`SentinelScanService.kt:1740`).

**Repeat interval by signal bars** (`:849`): 1 = 3.5 s, 2 = 2.8 s, 3 = 2.1 s, 4 = 1.6 s, 5 = 1.2 s, 6 = 0.9 s, 7 = 0.65 s, 8 = 0.45 s. The visual signal bar uses the same 1 to 8 value, so what is seen and what is heard already agree. Keep that.

**Order:** 150 ms silent lead-in, chime, 60 ms pause, voice. At least 3.5 s between announcements. Music is lowered while the tone session is open.
**Silent when:** Master Mute, Visual only, volume 0, locked out, muted, HUD-only, off-route, Quiet Ride below high confidence, crowd report behind, in a call (`:360`).

### Voice (US English, 1.12× speed; on-device voices only in Harkway)

| Kind | Example | Source |
|---|---|---|
| Alert | `Axon in-car unit ahead, about 350 feet` · `… oncoming` · `… passing` · `… behind` · `… pacing` · `…, strong` · `… passed` | `SentinelAudioEngine.kt:1025` |
| Crowd | `Police reported, 0.5 miles ahead` · `Police hiding` · `Mobile speed camera` | `:1039` |
| Aircraft | `Police aircraft, 3.8 miles ahead, 2 thousand feet` · `Police aircraft orbiting, 1.5 miles ahead` | `:989` |
| Lost | `<name> signal lost` | `:918` |
| Area notice | `Police activity nearby` | `AreaActivity.kt:159` |
| Pacing (option) | `Patrol unit pacing you.` | `PacingAnnouncer.kt:36` |
| Patrol spot (option) | `Known patrol spot ahead.` | `PatrolSpotLearner.kt:83` |
| Scene (option) | `Police scene ahead, 3 units.` | `AlertInsights.kt:181` |
| Readiness (option) | `Harkway ready. All systems online.` · `Harkway armed, but no GPS yet.` | `ReadinessCheck.kt:97` |
| Power (option) | `Phone is hot. Reduced scanning.` · `Battery low. Reduced scanning.` · `Full scanning resumed.` | `PowerGovernor.kt:172` |
| "What is it?" (option) | full description; with no alert `No alerts. All clear.` | `AlertInsights.kt:119` |
| R8 (Sentinel) | `<band> history ahead.` · `Ka with patrol signal.` · `Laser with patrol signal.` | `SentinelScanService.kt:1865`, `EncounterInsights.kt:45` |

What the visual design should take from this: the screen should appear with the chime, before the voice, and use the same words as the voice where it can.

### Vibration

- **One pattern in the whole app:** watch buzz, 0-250-120-250 ms, set on the channel (`SentinelScanService.kt:2805`). Off by default, high confidence only, once per encounter in 10 minutes, at most every 20 s (`LiveAlerts.kt:78`).
- The auto start / stop channel plays the system's default notification sound.
- Android adds its own long-press tick on the mini-HUD's MUTE button. There is no other touch feedback in the app code, and the owner chose not to add any.

## 12. One state, many words

| State | HUD | Mini-HUD | Notification | Widget | Tile |
|---|---|---|---|---|---|
| Off | `STANDBY` | hidden | none | `Off` | `Off` |
| Nothing heard, Harkway | `LISTENING` | `ARMED` + `LISTENING` + `SCANNING` | `Harkway · Armed` | `Armed` + `Scanning, all clear` | `Scanning` |
| Nothing heard, Sentinel | `ARMED — ALL CLEAR` | `ARMED` + same + `SCANNING` | `Sentinel R8 · Armed` | same as above | `Scanning` |
| Area notice | `STAY ALERT` | `AREA` + `POLICE ACTIVITY NEARBY` | `Police activity nearby` | **`Scanning, all clear`** | **`Scanning`** |
| Muted | see HUD audit | button `MUTED` | ` · MUTED` | `Armed · muted` | `Scanning · muted` |
| Alert | see HUD audit | badge + name | `ALERT: <name> (HIGH)` | `ALERT` + name + distance | distance or type |

"Armed" is weapon and alarm language; Harkway's own HUD already moved to "Listening". Recommendation: one word per state on every surface, from one place in the code, with "Listening" for Harkway.
This is not alert wording, so it does not touch the owner's limit, but tests pin several of these strings.

## 13. Missing pieces

| Missing | Effect | Size of the fix |
|---|---|---|
| Notification glyph (24 dp, one color) | Crosshair in the status bar, shade, chip and watch | one vector, four call sites |
| Tile icons | Old grey bitmaps | two or more vectors, manifest |
| Designed monochrome launcher layer | Weak themed icon | one vector |
| Icon per edition / LAB mark | The two apps look the same side by side | `src/lab/res` files |
| Splash design | Default, or plain black before Android 12 | theme attributes, maybe one library |
| Notification accent color | No brand in the shade | one line per builder |
| Shared color source for Views, widget and Compose | Five hand-kept copies: theme, mini-HUD, widget code, widget XML, shortcut XML | one `colors.xml` plus constants |
| Widget sizes and Android 12 background id | Clipped text, abrupt open animation | layouts, provider info |
| Picker preview with real content | Shows the layout in its `Off` state; on Android 10 and 11 only the app icon **[inferred]** | preview layout, image |
| TalkBack on the mini-HUD, tiles and widget button | Alerts are not announced over a navigation app (the voice does speak them) | labels, live region |
| Undo right after a one-tap lasting choice | A lock-out is undone in Logs, "not police" in Setup, both screens away from the HUD | snackbar inside the app |

## 14. What tests will stop

| Test | Pins |
|---|---|
| `FloatingOverlayPolicyTest` | badge words, source tags, arrow glyphs, accent constants, second-line format, when it shows |
| `QuickStatusTest` | widget and tile strings |
| `ScanNotificationTextTest` | `Bars 4/8 · STEADY`, `ALERT: … (MEDIUM)`, altitude rounding |
| `LiveAlertsTest` | chip text, watch-buzz rules |
| `LabEditionTest` | "navigation" category, `lab` identity |
| `PlayEditionTest` | app name, disclosure phrases, no alert text that mentions an officer |

Drawing arrows as shapes does not need a policy change: keep `arrowGlyph` as the model value and map it to a path in the view, or add a field beside it.

## 15. Behavior issues seen on the way (not design; for the lead)

1. **A second watch buzz within 60 s probably does not vibrate.** All buzzes use id 8091 with "alert once", and the first stays for 60 s, while the policy allows one every 20 s.
   If the first is still showing, Android updates it silently **[inferred, not tested on a watch]**. A fix changes when a vibration plays, so it needs the owner's yes.
2. **Widget and tile miss the area notice** (section 4). Fixing it is display only, but it is a new state for both.
3. **`POLICE_HIDING` in the mini-HUD** (section 3). `CrowdAlertProjector.formatSubtypeLabel` already has the clean words, and the title already uses them.
4. **The widget can show `Armed` after the app was killed** (section 4).

## Sources

- [Live Updates](https://developer.android.com/develop/ui/views/notifications/live-update)
- [Notification bridging to Wear OS](https://developer.android.com/training/wearables/notifications/bridger)
- [Splash screens](https://developer.android.com/develop/ui/views/launch/splash-screen)
- [Adaptive icons](https://developer.android.com/develop/ui/views/launch/icon_design_adaptive)
- [Quick Settings tiles](https://developer.android.com/develop/ui/views/quicksettings-tiles)
- [Widget enhancements](https://developer.android.com/develop/ui/views/appwidgets/enhance) and [widget layouts](https://developer.android.com/develop/ui/views/appwidgets/layouts)
- [Toasts](https://developer.android.com/guide/topics/ui/notifiers/toasts)
- [Shortcut best practices](https://developer.android.com/develop/ui/views/launch/shortcuts/best-practices)
