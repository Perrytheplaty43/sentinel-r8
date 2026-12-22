# Rendering every screen on a PC

Every screen and state of both editions can be drawn to PNG without a phone, an emulator or a network.
The pictures are for judging a design, and for noticing when a change alters something it should not.

## How to render

    tools/render.sh                          every screen, both editions (about 3.5 minutes)
    tools/render.sh play                     one edition: play (Harkway) or lab (Sentinel R8)
    tools/render.sh play hud__alert          only names containing this (about 20 seconds)
    tools/render.sh lab 'hud__*__small'      * stands for anything
    tools/render.sh play hud --full          on all ten phone / orientation / font-size combinations
    tools/render.sh play motion --frames 16  more frames of the animations
    tools/render.sh play --verify            compare with the pictures already there; fails on a difference
    tools/render.sh play --compare           the same without failing

Pictures go to `app/build/outputs/roborazzi/<edition>/<screen>__<state>__<config>.png`. A scrolled page or an
animation adds a part to the state: `setup__all-03__phone.png`, `motion__alert-f02__phone.png`.
`--verify` and `--compare` put `<name>_compare.png` (before, difference, after) beside a picture that changed.

Without the script: `./gradlew :app:testPlayDebugUnitTest -Pscreenshots`, with `-Pshots=...`, `-Pmatrix=full`,
`-Pframes=...`, `-PrenderForks=...`, or Gradle's own `--tests "*HudRenders*"`. `-Pscreenshots=verify` compares.
Without `-Pscreenshots` the render classes are left out and the unit tests run as before.

### As a regression net

1. Before a change: `tools/render.sh play`.
2. Make the change.
3. `tools/render.sh play --verify`, then look at the `_compare.png` files.

Two runs of the same code give the same pictures, so any difference comes from the change. The pictures are not
committed (`app/build` is ignored). Fonts and drawing come from the Robolectric version, so compare only
pictures made with the same version.

## What is rendered

| Screen | States |
|---|---|
| `hud` | idle, scanning, just started, parked, muted, night, reduced motion; every kind of alert at high, medium and low confidence, each level from another side and moving another way; beside, behind, unknown direction, passed, pacing, no distance, signal lost; several at once; crowd and aircraft; every fault (GPS lost, Bluetooth, Wi-Fi or location off, slow Wi-Fi, feeds offline, battery, heat, no voice, no notifications) and all of them at once; every notice |
| `detail` | the sheet behind an alert, for each source |
| `dialog` | Wi-Fi speed, keep running, permission needed, blocked and still denied |
| `map` | busy, clear, history, trip, a tapped marker, waiting for GPS, no map key (play) |
| `logs` | sightings, lockouts, suggestions, trips, each filled and empty; export menu; delete dialogs; encounter review, also marked and while driving |
| `setup` | the whole page scrolled from top to bottom, as installed and with everything on; each section by name; permissions missing; sharing dialogs, licenses, car picker, voice menu, import, add and delete rule and delete drive logs (lab), delete location data (play) |
| `first-run` | the three pages, scrolled (play) |
| `mini-hud` | the floating window over a stand-in navigation screen |
| `widget` | off, armed, muted, alert, each at three sizes |
| `notification` | scan, alert, aircraft, muted, area activity, car connected, stopped, no GPS, watch buzz; folded and unfolded |
| `icon` | the launcher icon, the shortcut icons |
| `motion` | eight frames of the radar sweep and of the alert pulse |

The lab edition also has the R8 detector's states (`hud__r8-*`, `hud__alert-radar-band-*`) and custom rules.

### Phones

| Config | Size | Font |
|---|---|---|
| `phone`, `phone-land` | 412 x 915 dp, 420 dpi, gesture navigation, camera cutout beside the landscape screen | 1.0 |
| `phone-f130`, `phone-f200` | the same, upright | 1.3, 2.0 |
| `small`, `small-land` | 360 x 640 dp, 320 dpi, three-button navigation | 1.0 |
| `phone-land-f130`, `phone-land-f200`, `small-f130`, `small-f200` | only with `--full` | 1.3, 2.0 |

Each state names a set in `RenderConfig.kt`: `ONE` (a detail), `DRIVE` (upright and sideways), `READ` (pages that
are read), `KEY` (the six above that every decision has to survive). By default that is 383 pictures for
each edition. With `--full` it was 1995 for play and 2109 for lab before `GapRenders.kt` was added, about five minutes for each
edition; it has not been counted again. `app/build/outputs/roborazzi/lab` may hold 17 more, left by a `--full` run of a few states.

## How it works

The code is in `app/src/test/java/com/sentinelr8/screenshots`.

- `DemoData.kt` holds all data. The place, streets, addresses, tail numbers and times are invented. The clock
  stands at Tuesday, June 16 2026, 5:42 PM.
- `DemoTiles.kt` draws the invented town as map tiles and puts them into the map's own cache.
- `RenderTest.kt` starts each picture in a fresh app: an in-memory database, all permissions, no network. The
  scanner is never started.
- `Stage.kt` is the phone. It shows the app, moves the animation clock and takes the picture of all windows.
- `HudRenders.kt`, `PageRenders.kt`, `SystemRenders.kt` and `GapRenders.kt` list the states. `UiText.kt` holds the texts they
  click; when a redesign rewords one, change it there.

To add a state, add a line:

    hud("tunnel", Configs.DRIVE) { driving().copy(gpsStale = true) }

The app is closed after each picture (`Stage.close`). Leave that in: without it every app stays in memory, and the
full matrix runs out.

Animations run on Compose's test clock, which moves only when told to. Pictures are taken 4 seconds after the
screen opens, so a looping animation is always caught at the same point. `atMs` picks another time.

The app itself needed one change, in `MainActivity.kt`: `SentinelRootApp` and `SentinelTab` are `internal`
instead of `private`, and `SentinelRootApp` takes the HUD state and the first tab as parameters whose defaults
are what it used before.

## Known gaps

- **Not a phone.** Text, shadows and layers go through Android's own drawing code, and the HUD matches the store
  screenshots, which were taken from the running app. The status bar, clock and navigation bar are drawn by the harness, with
  typical heights. A final check on a phone is still needed.
- **Android 15.** Robolectric draws Android 16 only on Java 21, and this build uses Java 17. So the Android 16
  status-bar chip (lab) is not rendered.
- **Dialog size.** Robolectric gives a dialog the whole screen. The harness applies Android's preferred dialog
  width (320 dp) and keeps it clear of the bars. It comes from Android's defaults; a phone maker may differ.
- **Map.** Streets are invented, so the pictures do not show how alerts read over real map colours and labels.
- **Notifications.** The text and buttons are Android's own template. The shade around them is ours, and phone
  makers style it. The watch buzz is drawn as the phone shows it, not as a watch does.
- **Widget.** Home screens differ in cell size; three sizes stand in for them.
- **Not rendered:** the system's own permission and file dialogs, toasts, the quick-settings tiles, the launcher's
  shortcut menu, the splash, screen transitions, and brightness (the alert boost changes the panel, not the picture).
- **States without a fixture, and pictures of states that cannot happen,** are listed at the end of `inventory.md`.
- **Add rule (lab)** never reports itself finished in the test environment. The harness does not wait for it; the
  picture is right.

## Why Roborazzi with Robolectric, and not Paparazzi

Paparazzi draws one composable with the renderer from Android Studio's preview. It is fast, and it suits a library
of components. This app needs more than that:

- Dialogs, bottom sheets and menus are separate windows. The mini HUD is a window of its own, the widget and the
  notifications are `RemoteViews`, and the map is a classic `MapView` with a tile database. Robolectric runs the
  real Android window, database and service code, so all of them can be drawn as they are.
- The screens read a Room database, shared settings and a controller object. Under Robolectric they work
  unchanged. For Paparazzi each would have had to be separated from its data first, in an app whose behaviour
  must not change.
- Paparazzi was made for library modules; this project has one application module with two editions.

The cost is a slower start (about 10 seconds for each test process). After that a picture takes about a third of a
second.

Only the Roborazzi library is used, not its Gradle plugin. The plugin adds tasks and rules for every build, while
the two things needed here, writing and comparing pictures, are switched by a system property.
