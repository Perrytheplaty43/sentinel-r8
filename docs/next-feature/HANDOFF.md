# Next feature: handoff

Written 23 December 2026 for the session that takes this work further. Read
`docs/next-feature/IDEAS.md` first: it holds every idea, its test and its measured result.

## Where things stand

- **Nothing reached the owner's bar.** The closest candidate, timing the automatic replies of
  ordinary routers, failed its road test (2% of requests answered at speed; 50% was required).
- **The owner then widened the goal:** as much true information about each signal source as the
  data supports, position first, towards a live map that is as complete as a phone allows.
- **The biggest finding is a fault, not a feature.** While audio streams from the phone to the
  car over Bluetooth, the phone hears about 1 Bluetooth broadcast a second at a spot where it
  hears about 40 with no car link and about 8 with the link up and nothing playing. The app's
  scan is set up correctly and Android reports it as healthy the whole time. This comes from a
  parked test on the evening of 23 December. The first form of the finding ("the link alone")
  failed its pass mark and was withdrawn; see IDEAS.md, "What the parked test showed". Every
  Bluetooth idea in IDEAS.md was tested on data recorded with audio streaming.
- **The same holds on the road (measured 24 December 2026).** One loop driven three times: 0.7
  broadcasts a second with audio streaming, 5.7 with audio paused and the car connected, 10.2
  with the car's Bluetooth disconnected. Pausing gives back about half. The app's own spoken
  alert, played through the car, cut hearing to a tenth for as long as it played. See IDEAS.md,
  "What the three-loop drive showed".
- **Two engines are built and tested, and neither is wired into the app:** the radar source
  tracker and the Bluetooth hearing meter, both below.

## What is in the branch

| Piece | Where | State |
|---|---|---|
| Radar source tracker | `app/src/main/java/com/sentinelr8/engine/r8/RadarSourceTracker.kt` | Pure Kotlin, 9 unit tests and a replay test pass. Not called from anywhere |
| Its tests | `app/src/test/java/com/sentinelr8/engine/r8/RadarSourceTrackerTest.kt` | Run with `./gradlew :app:testLabDebugUnitTest --tests "com.sentinelr8.engine.r8.RadarSourceTrackerTest"` |
| Bluetooth hearing meter | `app/src/main/java/com/sentinelr8/engine/scanner/BleHearingMeter.kt` | Pure Kotlin, 14 unit tests and a replay test pass. Not called from anywhere |
| Its tests | `app/src/test/java/com/sentinelr8/engine/scanner/BleHearingMeterTest.kt` | Same command with `com.sentinelr8.engine.scanner.BleHearingMeterTest`. The replay reads `SENTINEL_BLE_REPLAY` |
| Drive recorder | `engine/diagnostics/DriveProbe.kt` | In the lab app, active only in builds made with `-PdriveProbe=true`. It only listens |
| Standalone recorder | `tools/rfprobe/` | Separate app, superseded by the built-in recorder |
| The record | `docs/next-feature/IDEAS.md` | 49 ideas with fates and numbers, and the prior-art searches for the radar ideas |

The owner's recordings are private and are kept outside the repository. The replay test reads
one exported file named by the environment variable `SENTINEL_RADAR_REPLAY` and is skipped when
it is not set. Never commit recordings or anything derived from them.

## The radar source tracker

**What it answers.** The radar detector reports each alert about twice a second with a band, a
frequency, a strength and an arrow (front, side, rear). The app names an alert by its frequency,
so one transmitter that drifts or drops out becomes many alerts. The tracker gives each
transmitter one stable id and says what it is doing: ahead, alongside, passed, behind,
travelling ahead of the car in the same direction, or following.

**How it decides.** Readings of the same band join when their frequencies are within 2 MHz plus
1 MHz for each minute of silence, for up to two minutes of silence. A source is *passed* when it
was mostly in front and is then heard from the rear three times in a row. A source is
*travelling ahead* when it has stayed in front for 3,000 m of road without being passed. Road is
counted from the car's own speed; without speed nothing is called.

**Measured on the two recorded days (2,345 readings).**

| Question | Result |
|---|---|
| How many alerts become how many sources? | 85 become 51 |
| Longest road a source stayed in front before it was passed | 2,423 m (16 passed sources) |
| Sources called travelling ahead | 1, the real ten-minute case, 147 s after it was first heard |
| Passed sources wrongly called travelling | 0 of 16 |

**What is not proven.** There is one true example of a source travelling ahead and no
independent ground truth. The 3,000 m rule rests on physics and on 16 passes. An earlier call
at 1,500 m was tried and removed because it gave a false call. The owner has no detector
available for now, so no new passes will arrive for a while.

## The Bluetooth hearing meter

**What it answers.** How much of the Bluetooth around it the phone is hearing right now, as a
share from 0 to 100%, with a level: good, reduced, poor or unknown. Android cannot tell the app
this: it reported a healthy scan while audio streaming to the car cut delivery forty times.

**How it decides.** Every broadcaster repeats at a fixed pace, so gaps between hearings of one
device are whole multiples of that pace. The meter recovers the pace from the gaps, even when
most broadcasts were missed, and divides hearings by broadcasts sent. It uses strong devices
only: fixed ones while the phone stands still, ones that travel in the cabin while it moves. A
device that falls silent alone has left; all falling silent together is deafness.

**Measured.** Replay of the evening of 23 December: 75 to 78% with no car link, 36% and 25% with
the link idle, 0 to 6% while audio streamed; the right level in 849 of 849 readings. See idea 49
in IDEAS.md for the limits. The largest: it needs one steady strong device nearby, and on the
drives there was exactly one.

**On the road (24 December 2026) it failed its mark.** With the car disconnected it read "good"
in 80 of 84 moving readings. With audio streaming it read "poor" in only 27 of 87, "reduced" in
29 and nothing in 31, and with audio paused it had no reading in 53 of 76. It never read "good"
with the car connected, so it tells full hearing from cut hearing, and no more than that. Do not
wire it in as a three-level display. The cause it was built to reveal can be read directly: the
car's audio link connected and sound playing.

**Wiring it in (not done).** Call `onAdvertisement` from `BleThreatScanner.emitResult` with the
address, the signal level and a number that identifies the layout of the broadcast (a hash of
its data-field types and lengths). Call `onSpeed` once a second. Read `reading(now)` every few
seconds and call `reset()` when a scan starts. Showing "Bluetooth hearing: poor" and the reason
(audio is streaming to the car: `BluetoothA2dp` connected and `AudioManager.isMusicActive`)
changes what the app shows, so it needs the owner's yes and a setting that is off by default.

## Plane alerts and the public camera map (built and installed 23 December 2026, not yet tried on a road)

The owner reported two faults and then said "implement all fixes for both". IDEAS.md, "Two faults
the owner reported", has the findings and the numbered list of what was built.

- **Planes.** `SentinelSettings.aircraftSoundEnabled` (key `aircraft_sound_enabled`, default
  off) and `SentinelSettings.isSoundOff(category)`. `ThreatFusionEngine.muteWhileAround` holds a
  mute until the plane has been off the feed for `MUTE_GONE_AFTER_MS` (20 minutes);
  `SentinelServiceController.muteThreatTemporarily` uses it for aircraft only. `AlertPolicy`
  treats a plane as the same encounter for 15 minutes away.
- **Shown, never sounded.** In `ThreatFusionEngine.fuse()` a plane with its sound off and a map
  camera with its sound off stay in `topThreat` (the banner) only while nothing that sounds is
  active, and are never `topAudibleThreat`. A type silenced by the older "Sound for" list
  (`silencedCategories`) behaves as before: out of the banner.
- **Weak remembered spot.** `KnownSite.weak` is set when every sighting behind a spot came from a
  rule of LOW confidence; such a spot is projected as LOW and `hudOnly`.
- **Camera map.** `engine/cameras/`: `CameraMap` (grid index, `sitesNear` gives `KnownSite`s with
  ids starting `OSM:`), `CameraMapSource` (squares, the Overpass question, reading a reply),
  `CameraMapUpdater` and `CameraMapStore` (download, files under the app's no-backup folder
  `camera-map/`, retry rules). `SentinelScanService.cameraMapLoop()` keeps
  `SentinelServiceController.latestCameraMap`; `evaluateNow()` adds its nearby cameras to the
  remembered spots. Gated by `Edition.HAS_CAMERA_MAP` (off in the Play edition, where
  `Edition.sanitize` also clears the two settings) and by `cameraMapEnabled`, default off.
- **Replay of a real reply:** save one Overpass reply to a file outside the repository and run
  `CameraMapUpdaterTest.replayOfARealReply` with `SENTINEL_CAMERA_REPLY=<file>` and `--rerun`.
- **Open:** it is installed but has not been seen working on a road. The first download depends on a public service
  that answered "busy" for ten minutes on end on 23 December before it answered. For a Play build the squares must come from a host
  of the app's own. A camera layer on the map screen is not built.

## Wiring the radar tracker in (not done; each step that changes an alert needs the owner's yes)

1. **Keep the fine reading.** `UnidenR8PacketParser.parseSlotRecord` validates the fifth field of
   a slot and then drops it. Add it to `R8Slot` as an optional number. It runs from about 20 to
   200, where the bars run from 1 to 8.
2. **Feed the tracker.** Where slot frames arrive, call `onReading` once per active slot, and
   call `onSpeed` once a second from the location updates. If a frame has no fine reading, pass
   a value derived from the bars; the level only drives the trend and the peak.
3. **Show it.** One block per source instead of one per frequency, using `Source.id`, with the
   words for its motion and the time it has been heard. Follow the design rules already agreed
   for the redesign: direction first, readable in a glance, nothing to operate while moving.
4. **Do not mute or hide anything on the strength of "travelling ahead".** It is information
   for the driver. Giving radar alerts a stable id changes when the app speaks, so it is a change
   to how existing alerts behave and needs the owner's approval. Put it behind a new setting
   that is off by default.

## Open work, in the order I would take it

0. **Try the plane and camera changes on a road.** They were installed on the phone on 23
   December 2026 at 21:34 local, with the owner's yes. The installed build is the long-drive
   build (the scratch folder `sentinel-r8-drive-build`, which has the drive recorder and fixes
   that are not on this branch) with this branch's commit f6398ab applied to `app/src` as a
   patch, uncommitted in that folder. Its tests pass (671). Stored settings were compared before
   and after the install: 59 keys, none changed. The camera map stays off until the owner
   switches it on.
1. **Done on 24 December 2026: the same thing measured on the road,** one loop in three parts.
   Results are in IDEAS.md ("What the three-loop drive showed"). The hearing meter (idea 49)
   failed its road mark there.
2. **Act on what that drive showed.** Each of these changes what the app shows or how an alert
   sounds, so each needs the owner's yes and a setting that is off by default:
   a line on screen when sound is playing through the car ("Bluetooth hearing is cut"), read
   from the audio state and not from the meter; and alerts played from the phone's own speaker
   when nothing else is playing through the car, so that an alert does not cut hearing. Neither
   is built, and the owner has since said that work must serve the goal of placing each source
   on a map, so do not offer these first.
3. **Place sources along the road (measured 24 December 2026, not built).** A standing source
   is placed from one pass to about 15 m (router) or 5 m (Bluetooth device, car disconnected),
   and at the first look it is already within a few tens of metres of the car. A source met
   twice at places far apart is moving. See IDEAS.md, "What placing a source along the road
   showed". Not measured: sources in the open on vehicles, distance off the road, side, and
   movement. Those need a transmitter whose true position is known.
4. **Idea 5 (countdown) was tested again at full Bluetooth hearing and failed again.** The other
   Bluetooth ideas have not been tested on full hearing.
5. **Seconds until a radar source is reached** (idea 37): 51% against 20% for guessing on 4
   graded passes. It needs about 20 passes.
6. **"Behind you now" after one Wi-Fi look** (idea 47): measured, not built, and it changes
   what an alert says.

## Limits that still apply

- Receive only. The existing Wi-Fi ranging on a router that has already raised an alert is the
  one exception.
- It is about the road ahead of the driver, never about identifying, following or finding a
  person. Other people's devices in the recordings are test signals only.
- Ask the owner before installing anything on the phone, changing stored settings, pushing, or
  changing how existing alerts behave.
- The repository is public. No real coordinates, street names or device addresses in it.
