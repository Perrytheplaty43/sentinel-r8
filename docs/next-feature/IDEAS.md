# Next feature: every idea, and what happened to it

This is the running record of the search for one new leading-edge feature (started 2026-12-23,
branch `next-feature`). It lists every idea, not only the finalists, so that ideas which were
not picked can be built later.

Each entry says what the idea does, where it came from, what happened to it, why (with the
measured number when there was a test), and what would have to change to bring it back.

No real coordinates, street names or device addresses appear here. The test data are three
private drive logs (December 20 to 22, 2026; about 480 km; about 181,000 radio sightings), kept
outside the repository.

**Fates used below:** *finalist*, *killed by a test*, *killed by the physics* (this includes
limits of Android on an unrooted phone), *ruled out by the brief*, *fails the bar* (it would
work but is not a new kind of answer), *not tested yet*.

## Facts the tests established

These shaped the fate of many ideas, so they are stated once here.

| Fact | Number |
|---|---|
| Wi-Fi is scanned once every 3.3 s (median), and that cannot be made faster | 7,470 scans |
| While moving at 15 mph or more, the phone gets exactly one look at most routers | 22,811 of 28,305 passes (80%); only 570 passes (2%) have four or more looks |
| Signature matches are mostly single faint looks | 46 of 68 encounters are one scan |
| Bluetooth gives more looks, but only at short range | 992 of 7,640 moving passes have four or more looks (logged at most once a second) |
| More than half of routers announce their own transmit power | 59% of Wi-Fi passes |
| Signals from ahead are not louder than signals from behind | difference under 1.5 dB at every distance, 146 passes |
| Android gives the microphone only after the user taps something | a scan started by the car's Bluetooth alone cannot listen |
| Seconds-to-pass cannot be read from how fast a signal grows | within 35% of the truth in 27% of cases; guessing scores 36% |
| The phone can time the automatic reply of ordinary routers that do nothing to help | none of 48 routers in reach supported ranging; 28 of 47 answered anyway |
| Standing still, one router gives about 3 distance readings a second, 2 m apart | 3.1 a second with scans paused, 1.6 a second with scans running flat out; spread 2.0 m on a strong router, 3.6 m median over 28 routers |
| Ranging takes radio time from scanning | scan results arrive every 7.8 s instead of 3.3 s while ranging runs without pause |
| A router heard weaker than about -84 dBm does not answer | 0 answers in 70 tries below -84 dBm; 23% at -84 to -80; 73% at -72 to -66; 80% above -60 |
| The raw reading is the true distance plus a fixed reply delay that depends on the router's maker and band | 2,800 to 3,300 m; routers of one maker and band sit within about 7 m of each other |
| About two in three signature meetings had a Wi-Fi look strong enough to be ranged | 31 of 46 meetings in 480 km (6.5 per 100 km); 23 of them while moving |

**What the tests add up to.** Every idea that tries to get more out of signal *strength* fails on
the same two facts: 4 to 6 dB of fading, and one look per router every 3.3 s. The direction
feature already sits at the edge of what strength can tell. The one measurement the phone can make
that fading does not disturb is *time* (idea 9).

## The recording that settles idea 9

`tools/rfprobe/` is a small separate app (its own package, so it installs beside the main builds
and replaces nothing). With one tap it records GPS, Wi-Fi scans with every beacon field, ranging
to the routers just heard, Bluetooth at full rate, motion sensors and raw satellite measurements
into one file in its own folder on the phone. Nothing leaves the phone. Ordinary house routers
grade the ranging without any labelling: they do not move, so their true closing speed at every
moment follows from the car's own GPS track. The same file also supplies the motion-sensor and
beacon-field data that ideas 19 and 25 are waiting for.

Build: `./gradlew -p tools/rfprobe :app:assembleDebug`

The same recorder also exists inside the lab app as `engine/diagnostics/DriveProbe.kt`, so the
owner can drive with the normal app and record at the same time. It is compiled in but does
nothing unless the build is made with `-PdriveProbe=true`. Inside the app it is deliberately
quieter than the standalone recorder: it requests no scan of its own, starts no Bluetooth scan,
does not turn GPS on by itself, ranges ordinary routers for one short window a minute (find one
that has just come into range, follow it until it stops answering, at most 20 s), and stays off
the air while an alert's own Wi-Fi tracks are active. Its file is written to `files/probe/` in
the app's own folder on the phone.

## What the road test has to show

Written on 23 December 2026 before any road data existed. The first half of the drive is for
tuning; only the second half is graded.

| Question | Passes if |
|---|---|
| Do routers answer from a moving car? | At 20 mph or more, routers heard at -80 dBm or stronger answer at least half of the requests, and at least 60% of the routers followed give 5 or more readings |
| Is the speed reading steady? | With the car stopped, the timed closing speed is within 3 mph of zero in at least 90% of 3-second stretches |
| Is a parked source called parked? | Ordinary routers do not move. While driving, they are called "oncoming" in at most 10% of 3-second stretches |
| Seconds until passing | Three seconds or more before the closest point, within 35% of the truth in at least 60% of cases (signal strength scored 27%, guessing 36%) |
| Is the router's reply delay the same for one maker? | For makers seen 5 times or more, at least 80% of units agree within 15 m |

If the first row fails, idea 9 is killed by its test and nothing reached the bar.

## Ideas

### 1. Direction from the car's own shadow
- **What:** The car body blocks radio from some directions more than others. If signals from ahead were clearly louder than from behind, the app could tell ahead from behind even when stopped at a light or when a signal holds steady, where today it shows no direction.
- **From:** Radio direction finding on foot, where the searcher's own body is used as a shield.
- **Fate:** Killed by a test.
- **Why:** On 146 passes of ordinary stationary Bluetooth devices, the level before and after the closest point differed by less than 1.5 dB at every distance. Devices were heard for 138 m before the closest point and 154 m after it (ratio 0.89, 95% range 0.72 to 1.05). Normal fading is 4 to 6 dB, so there is nothing to use.
- **Bring back:** A different phone position (low on the console, or against a metal pillar) might create a shadow. It would need a new measurement in that position.

### 2. Direction from the difference between two Wi-Fi bands
- **What:** Many routers send on 2.4 and 5 GHz at once. If the car body weakened one band more than the other from behind, the difference between the bands would show direction without knowing how strong the router is.
- **From:** Astronomy, where the colour of a star shows how much dust its light crossed.
- **Fate:** Killed by a test.
- **Why:** For 105 routers heard on both bands in two or more scans, the band difference changed by +0.5 dB (plus or minus 0.85) between the first and the last look. No effect.
- **Bring back:** Nothing obvious.

### 3. Turn scan
- **What:** When the car turns a corner, every signal's direction swings by the same angle within seconds. With an uneven antenna pattern, the change in level during the turn would reveal each signal's direction, even at low speed.
- **From:** Drift-scan radio telescopes, which let the sky turn past a fixed antenna.
- **Fate:** Killed by a test (the same one as idea 1: the pattern is flat front to back).
- **Bring back:** As for idea 1. A left-to-right difference was not measured separately; see idea 4.

### 4. Left or right on a straight road, learned from driving the road both ways
- **What:** A router on the right on the way out is on the left on the way back. Comparing the two passes labels each router's side, and those labels could train a single-pass left-or-right estimate.
- **From:** Self-supervised learning.
- **Fate:** Not tested yet. Unlikely to work, because idea 1 found no usable pattern and most routers get one look per pass.
- **Bring back:** A recording with several looks per router (Bluetooth at full rate, after the December 22 scan fix).

### 5. Countdown to passing ("looming")
- **What:** The rate at which a signal grows gives the time until the closest point directly, without knowing the distance or the transmitter's strength. The app would show "you pass it in 9 seconds".
- **From:** Aviation collision warning, which alerts on time to closest approach, and the way eyes judge an approaching object.
- **Fate:** Killed by a test for Bluetooth. Killed by the numbers for Wi-Fi: it needs three or more looks, and 96% of moving Wi-Fi passes have fewer.
- **Why:** Success was defined beforehand as "within 35% of the true time in at least half the cases, and clearly better than guessing". Tuned on 25 passes of one drive, graded on 56 passes of other drives (170 moments with 3 s or more to go). The signal was growing measurably in only 22% of moments. When it was, the estimate was within 35% of the truth 27% of the time. Always guessing the typical 8 seconds scored 36%. The app's present method (distance from level, divided by speed) scored 1%.
- **Caveat:** The logs keep one Bluetooth reading a second and the app sees up to eight. Fading stays similar for about half a second, so the real gain from the extra readings is small.
- **Bring back:** A measurement that fading does not disturb (idea 9). With true ranges, time to pass is range divided by closing speed.

### 6. Parked or moving, and which way
- **What:** Says whether the source is standing still, coming towards the car, or travelling the same way. A stationary source's signal depends only on where the car is; a moving one changes even when the car does not.
- **From:** Sonar target motion analysis, where a listener works out another vessel's course from its own manoeuvres.
- **Fate:** Not tested yet. Signal strength alone looks too weak with one to three looks; the part that works while the car itself is stopped is the most promising.
- **Bring back:** True range measurements (idea 9), or Bluetooth at full rate.

### 7. Hearing range ("can I trust the quiet?")
- **What:** Uses the ordinary routers passed in the last minute to measure how far the phone can hear right now, and shows it as a distance and as seconds of warning at the current speed. It also shows at once when the phone has gone deaf.
- **From:** Wildlife surveys, which estimate how many animals were missed from the distances at which the others were noticed; and the "fog of war" in strategy games.
- **Fate:** Set aside, not tested. With one look per router there is no "first heard" and "closest point" to compare, so the distance at which a router was first heard cannot be measured on a road driven once. It would work only on roads driven before, where router positions are already known.
- **Bring back:** A stored map of fixed routers built over weeks of drives, or more looks per pass.

### 8. Range from one look, calibrated on the surroundings
- **What:** Routers that announce their transmit power are "standard candles". The app would learn from the ordinary ones nearby how fast signals fade on this road today, and use that to turn a single faint look into a tighter distance.
- **From:** The astronomers' distance ladder.
- **Fate:** Not tested yet. Expected gain is limited: obstacles change a single reading by 6 to 8 dB, which is a factor of about 1.8 in distance however good the calibration.
- **Bring back:** A test on the existing logs.

### 9. Echo ranging: true distance by timing radio replies
- **What:** The phone sends a short frame to a router it has just heard and times the automatic acknowledgement. That gives real distance several times a second, and from it closing speed, time to pass, and parked or moving.
- **From:** Aircraft distance-measuring equipment. The app already uses this in a small way for closing speed.
- **Fate:** Finalist, half proven. It passed the test standing still at home on the Pixel 10a; the test from a moving car is the drive recording described above.
- **Measured standing still:** ordinary routers that support nothing special answer; about 3 readings a second on one router with 2 m between readings (1.6 a second while scanning runs flat out); no answer from routers heard weaker than about -84 dBm; the raw reading carries a fixed reply delay of 2,800 to 3,300 m that is the same to within about 7 m for routers of one maker and band. Following two routers at once more than halved the rate per router, so the design follows one.
- **What it would give the driver:** (a) parked, oncoming or travelling the same way, and the other vehicle's speed, from how fast the distance changes compared with the car's own speed. This needs only differences between readings, so the reply delay drops out. (b) True distance and seconds to reach it, which needs the reply delay of that router model, learned from ordinary routers of the same maker passed earlier.
- **Limits already known:** Bluetooth-only sources cannot be ranged. Single faint looks cannot be ranged (about one meeting in three). A source travelling the same way shows its distance and whether the gap is closing, but not whether it is ahead or behind, unless the car changes speed. Ranging takes radio time from scanning.
- **Still open:** answer rate, noise and closing-speed accuracy from a moving car; whether vehicle routers answer like house routers; how stable the reply delay is from one router to the next of the same model.
- **Closest existing work found:** research tools that range non-cooperating Wi-Fi devices from a drone or on foot, and a published table of reply delays per router model. No driver app, radar detector or patent found that turns timed distance into parked / oncoming / same way or into seconds to pass.
- **Google Play:** Not available there as things stand, because ranging was removed from the Play edition.

### 10. Something is stopped where nothing usually is
- **What:** Compares what the phone hears on a road with what it heard on earlier drives there, and flags a new stationary source close to the road.
- **From:** Astronomy's method for finding new stars: subtract last month's picture from tonight's.
- **Fate:** Killed by the numbers. "Stopped" has to be established before the car passes, and that needs several looks; Wi-Fi gives one look on 80% of passes, so a parked source cannot be told from one driving by. Bluetooth gives more looks, but every phone and watch in every passing car is "new here".
- **Bring back:** True range and closing speed for each source (idea 9), which would show at once that a source is not moving.

### 11. The scene as a cloud that sharpens
- **What:** Draws each source as a cloud of likely positions on the driving screen. Every new look, the car's own movement and the shape of the road shrink the cloud.
- **From:** Robot mapping with occupancy grids.
- **Fate:** Fails the bar on its own: it is a better drawing of direction and distance, and with one look per pass the cloud would rarely shrink.
- **Bring back:** More looks per pass (idea 9 or full-rate Bluetooth). It could then be the display for another idea.

### 12. The app trains itself on every router it passes
- **What:** Each ordinary router passed is a free training example: the past signal is the question and what happened next is the answer. A small on-device model would learn this car, this mount and this phone.
- **From:** Self-supervised machine learning.
- **Fate:** Not tested yet. It is a method rather than a feature; it could serve ideas 5, 7 and 8.

### 13. Alert timing by seconds, not by signal strength
- **What:** Speak when a source is a set number of seconds away, instead of when its signal crosses a level.
- **From:** Aviation collision warning.
- **Fate:** Fails the bar on its own (it changes when alerts sound, which needs the owner's approval), and depends on idea 5.

### 14. Line of sight or not
- **What:** A direct path gives a steady signal and a blocked path gives a rapidly fading one, so the pattern of fading could say whether a source has a clear line to the car.
- **From:** Mobile-network channel modelling.
- **Fate:** Killed by the physics. It needs dozens of readings within a second or two; Wi-Fi gives one per 3.3 s, and there is no ground truth in the logs to grade it.
- **Bring back:** Raw high-rate signal readings, which Android does not offer.

### 15. Range marks from ground reflection
- **What:** The direct signal and its reflection off the road cancel at exact distances that depend only on the two antenna heights, which would give distance without knowing transmitter strength.
- **From:** Sonar and radar ranging by surface reflection.
- **Fate:** Killed by the physics. The cancellation points are 10 to 60 m out and metres wide; catching them needs about ten readings a second.

### 16. Closing speed from frequency shift
- **What:** Measure the Doppler shift of the signal to get closing speed directly.
- **From:** Radar.
- **Fate:** Killed by the physics. Android exposes no carrier-frequency reading for Bluetooth or Wi-Fi.

### 17. Faster or single-channel Wi-Fi scans
- **What:** Scan only the channels of interest several times a second.
- **Fate:** Killed by the physics (Android limit). Channel selection is reserved for system apps. Wi-Fi Direct discovery can stay on one channel, but nothing documents that it refreshes ordinary scan results.
- **Bring back:** A device test of Wi-Fi Direct discovery, or a new public API.

### 18. Router uptime as "fixed or vehicle"
- **What:** A router in a vehicle restarts every shift; one in a building runs for weeks. The uptime counter in every beacon would separate them in a single look.
- **From:** Traffic analysis.
- **Fate:** Killed by the physics (Android limit). The counter is not given to ordinary apps.
- **Bring back:** A public API for the beacon timestamp.

### 19. More from the beacon's extra fields
- **What:** Read further optional fields that a router broadcasts, such as how many clients are connected or a venue type.
- **Fate:** Not tested yet. The drive logs do not store these fields, so nothing can be measured today.
- **Bring back:** A drive log that stores the extra fields.

### 20. Microphone: sirens and their direction
- **What:** Hear a siren and say where it is coming from.
- **Fate:** Killed by the physics (Android limit) and fails the bar. Android refuses the microphone to a scan that the car's Bluetooth started without a tap, and sirens are rare on ordinary drives.
- **Bring back:** Only for scans started from the app's own screen, a notification or a widget.

### 21. Microphone: hear a radar detector's tones
- **What:** Recognise the alert tones of any radar detector in the car, so the Play edition could combine them with its own alerts without a Bluetooth link.
- **Fate:** Fails the bar (another feed), and has the microphone limit of idea 20.

### 22. Light sensor for laser or flashing lights
- **What:** Use the ambient light sensor, not the camera, to notice laser speed measurement or flashing lights.
- **Fate:** Killed by the physics. Laser pulses last about 30 billionths of a second; the sensor averages over tens of milliseconds and faces the cabin.

### 23. Magnetometer senses nearby vehicles
- **Fate:** Killed by the physics. A vehicle 3 m away changes the field by less than the noise inside the car.

### 24. Barometer tells stacked roads apart
- **What:** Use air pressure to tell whether the car is on the upper or lower road at an interchange, to decide whether a source is on this road.
- **Fate:** Fails the bar (rarely matters).

### 25. Motion sensors for heading at low speed
- **What:** Gyroscope heading at 100 times a second, so the existing left-or-right solver works at junctions and below 8 mph.
- **Fate:** Fails the bar on its own (a better version of direction). Not testable on the logs, which hold no motion data.
- **Bring back:** A recording with motion sensors.

### 26. Raw satellite measurements
- **Fate:** Killed by the physics for this purpose: they describe the car's own motion only.

### 27. Bluetooth Channel Sounding, ultra-wideband, Wi-Fi Aware
- **Fate:** Killed by the physics. All need the other device to take part, and the phone has no ultra-wideband radio.

### 28. Classic Bluetooth discovery as a new source
- **What:** Search for classic (non-low-energy) Bluetooth devices, which some vehicle equipment uses.
- **Fate:** Fails the bar (another feed). It also transmits, and it interrupts the low-energy scan for 12 seconds at a time.

### 29. Unknown vehicle routers by novelty
- **What:** Flag a router never heard before at a place the phone knows well.
- **Fate:** Fails the bar. Ordinary cars carry hotspots and dash cameras, so "new here" says nothing about what it is.

### 30. Fingerprinting a device by its timing
- **Fate:** Ruled out by the brief. It would recognise one particular device again, which the feature must not do.

### 31. "The same device has stayed with you"
- **What:** Notice any device that has travelled with the car across several turns.
- **Fate:** Fails the bar and close to the brief's limit. It exists elsewhere (tracker alerts on phones, hobby projects), and the app already has pacing detection for signature matches.

### 32. Status fields in equipment broadcasts
- **Fate:** Ruled out by the brief. The feature is about the road ahead, not about what an officer's equipment is doing, and the logs hold no payloads to test with.

### 33. What the aircraft is doing
- **What:** Classify a tracked aircraft's path as passing through, circling one spot, or following a road.
- **Fate:** Fails the bar: aircraft are not on most drives, and circling detection already exists as public bots.

### 34. Will the report still be true when I get there?
- **What:** Give each crowd report a probability that it still holds, from how such reports usually age.
- **From:** Weather nowcasting.
- **Fate:** Fails the bar (statistics on an existing feed).

### 35. Blind crest ahead
- **What:** Use terrain data to say where, ahead on the route, the phone will be unable to hear.
- **From:** Map viewshed analysis.
- **Fate:** Not tested yet. Folded into idea 7 as a possible later addition; needs terrain data and a route.

### 36. Likely spots from road shape
- **What:** Score places ahead from map features alone.
- **Fate:** Fails the bar (map heuristics; the app already has spot memory from history).

### 37. Countdown to a radar source from the R8's signal strength
- **What:** Apply idea 5 to the radar detector's own strength readings.
- **Fate:** Not tested yet. Lab edition only; radar alerts in the logs are few.

### 38. How many units work this area
- **From:** Ecology's mark and recapture counts.
- **Fate:** Fails the bar (a statistic).

### 39. Exposure score
- **Fate:** Fails the bar (a statistic that combines existing features).

### 40. Steadier fading when travelling together
- **What:** Two vehicles moving together see a steadier signal between them than a moving car sees from a roadside source, which could separate "travelling with you" from "far away and stationary" faster than waiting.
- **Fate:** Not tested yet. No ground truth for moving sources in the logs.
- **Bring back:** A recording with a known second vehicle.

### 41. Ranging as a presence check for remembered addresses
- **What:** A router acknowledges a frame addressed to it whenever it is in range, so the phone could ask for a remembered address several times a second instead of waiting to hear its broadcast once every 3.3 s.
- **From:** The at-home ranging test, where routers answered between scans.
- **Fate:** Ruled out by the brief. It would mean transmitting to look for particular vehicles seen before, which goes beyond the one allowed exception to receive-only and comes close to finding a particular vehicle.
- **Bring back:** Nothing short of a change to the brief's limits.

### 42. Warning reach, measured live
- **What:** From the true distances at which ordinary routers are being heard right now, work out how far ahead a vehicle router would be heard on this stretch, and show it as seconds of warning at the current speed. It would also say when the car is outrunning its own warning.
- **From:** Idea 7, which had no way to measure distance; and the rule of never driving faster than your headlights reach.
- **Fate:** Not tested yet. It needs true distances (idea 9 with learned reply delays) and a way to carry over from house routers behind walls to a vehicle router with a roof antenna.
- **Bring back:** The drive recording: predict the first-heard distance of half the routers from the other half.

### 43. Hidden or in view
- **What:** With the true distance known, a signal that is much weaker than that distance explains means something solid is in the way. The alert could say whether the source is in the open or behind a building, a crest or a bend.
- **From:** Idea 14, which failed because strength alone cannot separate "far" from "blocked". A measured distance removes that confusion.
- **Fate:** Not tested yet.
- **Bring back:** The drive recording, checking weak-for-their-distance routers against where they sit.

### 44. Two radios of one box as two readings
- **What:** A vehicle router usually broadcasts on two bands and under several addresses. Ranging both gives two independent readings of the same distance and a check on each other.
- **Fate:** Method, not a feature. Costs rate: two targets on different channels more than halved the readings per target in the at-home test.
