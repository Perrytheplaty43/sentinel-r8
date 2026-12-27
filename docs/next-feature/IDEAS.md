# Next feature: every idea, and what happened to it

This is the running record of the search for one new leading-edge feature (started 2026-12-23,
branch `next-feature`). It lists every idea, not only the finalists, so that ideas which were
not picked can be built later.

Each entry says what the idea does, where it came from, what happened to it, why (with the
measured number when there was a test), and what would have to change to bring it back.

No real coordinates, street names or device addresses appear here. The test data are three
private drive logs (December 20 to 22, 2026; about 480 km; about 181,000 radio sightings) and one
wide recording of a 5.1-hour drive on December 23, 2026 (about 326 km, made with the built-in
recorder described below), all kept outside the repository.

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
| From a moving car, ordinary routers almost never answer a timing request | at 20 mph or more and -80 dBm or stronger: 2% of 618 requests answered; 1 router in 98 gave five readings (December 23 drive) |
| The reason is that the router is already gone | at 30 mph or more, 79% of 8,081 passes are a single look, and the look is 3.3 s old (59 m of driving) when the first request goes out |
| Silence after a look means the source has been left behind | after two silent scans at 30 mph or more, the router is heard again within a minute in 2.4% of 6,956 cases |
| The app's own ranging of matched routers rarely gets an answer on the road | 21 answers in 121 attempts; 6 of 44 matched routers answered at all; at 20 mph or more only above -72 dBm |
| On a real drive the direction feature said nothing for most Wi-Fi alerts | 36 of 39 Wi-Fi alert episodes showed no direction from start to end; 23 of the 39 rested on one look |
| The radar detector sends a much finer signal reading than its bars | values from 20 to 200 at two readings a second, against 8 bars; the app reads the bars only |
| A radar signal tracks closeness far better than Wi-Fi or Bluetooth do | per pass, correlation of the fine reading with closeness: median 0.81 over 9 passes |
| In the car the phone receives far less Bluetooth than on a desk | 60 broadcasts a second on the desk, 1.4 a second in the first 90 s of each drive session, 0.4 a second at 30 mph or more |
| On December 22 sightings jumped each time the car's Bluetooth link dropped (whether audio was playing was not recorded) | December 22, parked, app running: the link dropped three times and sightings per 45 s went from 79 to 784, 43 to 1,925 and 11 to 223; it came back twice and they fell from 638 to 45 and 123 to 23 |
| A headphone-type audio link does not do this | when one ended, sightings went from 423 to 344 per 45 s |
| On the day drive, pauses in the audio made no difference | 1.29 broadcasts a second while audio streamed (4,109 s) against 1.34 while it was silent (336 s, in pauses of 6 to 99 s), same drive, at road speed |
| Standing still that evening, audio streaming to the car made the largest difference of all | broadcasts heard a second, phone stopped: 38 with no car link (27 ten-second periods), 7.6 with the link up and nothing playing (20 periods), 0.9 with the link up and audio streaming (37 periods) |
| Each start of audio streaming cut hearing within 5 s and each stop restored it within 10 s | 3 starts and 2 stops in Android's own record; at the cleanest start, with the car standing, 12.0 a second fell to 1.4 |
| Both evening drives ran with the link up and audio streaming throughout | 0.4 broadcasts a second, median of 216 ten-second periods while moving |
| The car being switched on is not the cause | 42 a second with the car running and disconnected, 50 with the car off, same spot |
| The recorder's count and Android's own count agree | 42.5 and 42.0, 54.1 and 55.8, 6.8 and 6.7 a second in the same 20 s |
| The app can measure its own hearing from the steady pace of the devices around it | replay of that evening: the right level in 849 of 849 readings across three known levels (idea 49) |
| While audio streamed on the drives the phone often heard nothing at all | half of the driving time lay inside silences longer than 3 s with no broadcast from any device; the longest was 529 s |
| The car asks the phone for a network connection about every 13 s and is refused | 16 requests in 3 minutes of Android's own Bluetooth record; Bluetooth tethering was off on the phone |
| Those requests are not what cuts the hearing | none at all in 97 snapshots on the evening of December 23, and hearing collapsed all the same |
| Android reports the scan as healthy throughout | full-rate mode for 14 h 35 min of 14 h 36 min, never demoted, top priority |
| The built-in recorder costs few Wi-Fi looks | 2.3% of looks while moving (about 103 of 4,400) |

**What the tests add up to.** Every idea that tries to get more out of signal *strength* fails on
the same two facts: 4 to 6 dB of fading, and one look per router every 3.3 s. The direction
feature already sits at the edge of what strength can tell. The one measurement the phone can make
that fading does not disturb is *time* (idea 9), and the road test of December 23 showed that it
fails on the second fact too: a router heard once is out of reach before it can be asked.

So nothing reached the bar. What limits the live picture is how little the phone hears of each
source, not how the readings are processed. The one source that is heard continuously and in line
of sight is radar through the detector, and that is where the December 23 data point (ideas 37,
45 and 46).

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

## What the road test showed

Recorded on 23 December 2026: 5.1 hours, 424 ordinary routers followed, 2,995 timing requests,
329 answered. Morning leg for tuning, afternoon leg graded; the result is the same on both.

| Question | Needed | Measured | Result |
|---|---|---|---|
| Do routers answer from a moving car? | 50% of requests; 60% of routers with 5 readings | 2% of 618 requests; 1% of 98 routers (afternoon: 2% and 0%) | Fails |
| Is the speed reading steady? | within 3 mph in 90% of 3-second stretches | 35% of 17 stretches; median error 3.6 mph | Fails |
| Is a parked source called parked? | "oncoming" in at most 10% | 1 of 10 stretches at 20 mph or more; 36% of 25 stretches at 5 to 20 mph fall outside what is physically possible | Too few readings to grade; fails at low speed |
| Seconds until passing | within 35% in 60% of cases | 6 passes had readings on both sides of the closest point | Cannot be graded |
| Same reply delay for one maker? | 80% of units within 15 m | same 6 passes | Cannot be graded |

Why it fails: the phone learns of a router from a scan result that is 3.3 s old (median), by which
time the car has driven 59 m, and 79% of routers are heard in one scan only. Of the routers that
were heard again later, 29% of requests were answered; of those never heard again, 0.6%. Below
5 mph the answer rate was 31%.

Idea 9 is therefore killed by its test, and with it ideas 42 and 43, which needed its distances.

## Why the phone hears so little Bluetooth in the car

**Corrected on the evening of 23 December 2026.** The parked test failed its first pass mark,
so the finding in this section is withdrawn in the form given here. The corrected finding is
under "What the parked test showed" below. The text of this section is kept as the record of
what was claimed before the test.

Found on 23 December 2026 from data already recorded. The app's scan is set up correctly and
Android reports it as running at full rate. What takes the radio away is the classic Bluetooth
link between the car and the phone. A phone has one Bluetooth radio, and that link has priority
over listening for broadcasts.

- **Evidence.** The five switches of the car link on December 22 listed in the table above, all
  with the car standing, each followed within seconds by a jump or a collapse in sightings. The
  drive log stores at most one sighting per device per second, so the jumps are understated.
- **Ruled out.** Audio streaming (same reception with and without). The radar detector's link
  (reception was equally poor before it connected). Android demoting the scan (its own record
  says it never did). The app's Wi-Fi scanning explains a factor of two to three inside each
  scan cycle, not a factor of thirty.
- **Still open.** When the link dropped, the car was probably also switched off, so the car's
  power and the Bluetooth link are not yet separated. The mechanism is not established either:
  the phone is the secondary side of that link, and the car's refused network request every 13 s
  wakes the link each time.
- **Consequence for the record below.** Every Bluetooth test in this file was made on data
  recorded with the car link up, with the phone hearing a tenth or less of what was broadcast
  near it. Idea 5 (countdown from Bluetooth) and the Bluetooth half of the "one look per pass"
  finding should be tested again once the cause is confirmed and avoided.

### What the parked test has to show

Written on 23 December 2026 before the test. The owner runs the app in the parked car through
five stages of about a minute each: at the desk; in the car with the link up; with the car's
"Internet access" switch off; with the car disconnected in the phone's settings while the car
stays on; reconnected from the phone. A read-only script on a laptop saves Android's Bluetooth
record once a minute.

| Question | Passes if |
|---|---|
| Is the car link the cause, and not the car's power? | Broadcasts received per second with the car disconnected (car still on) are at least 5 times the rate with the link up, before and after |
| Is the refused network request the mechanism? | Switching "Internet access" off alone brings back at least half of the disconnected rate |
| Does it matter which side starts the link? | After reconnecting from the phone, the rate stays at half of the disconnected rate or more |

If the first row fails, the cause is something else that goes away when the car is switched off,
and the finding above is withdrawn.

### What the parked test showed (23 December 2026, evening)

The owner ran the test from a guide on the laptop that saved the time of each step. Two
independent counts, the app's recorder and Android's own counter, agree throughout.

| Question | Measured, broadcasts heard a second | Result |
|---|---|---|
| Is the car link the cause, and not the car's power? | Car on and disconnected: 42. Link up before that: 23, a factor of 1.8. Link up after it: 7, a factor of 6 | **Failed**, on the comparison before. The car's power is ruled out all the same: 42 with the car on against 50 with it off |
| Is the refused network request the mechanism? | The phone offers no "Internet access" switch for this car, and the car made no such request all evening | **Not testable, and not supported** |
| Does it matter which side starts the link? | 7 after reconnecting from the phone, against 42 disconnected | **Failed.** It was lower, not higher |

**The finding as first written is withdrawn:** the link alone does not cut hearing to a tenth.

**What the test showed instead.** The same spot, the car standing, gave three levels: about 40
broadcasts a second with no link, about 8 with the link up and nothing playing, and about 1 once
audio was streaming to the car. Android's own record has three starts and two stops of the audio
stream that evening. Hearing fell to about 1 a second within 5 s of each start and came back
within 10 s of each stop. While audio streams the link never goes into its power-saving mode:
Android logged 5 to 18 such changes a minute with the link idle and none after streaming began.

- **What was wrong before.** "Audio streaming ruled out" rested on pauses of 6 to 99 s inside a
  streaming session on the open road, where the phone was hearing about 1.3 a second either way.
  That comparison could not see the effect.
- **What is still not known.** What the phone hears *on the road* with the link up and nothing
  playing, or with no link. Both evening drives were made with audio streaming from start to end
  (0.4 a second while moving), so they repeat the bad state and add no good one.
- **The test guide gave wrong advice.** It said "no real difference, drive as usual". A repeated
  measurement of the disconnected step had overwritten 42 with 27, taken in a minute when
  fewer broadcasts were being sent nearby (the meter of idea 49, built afterwards, shows the
  phone's hearing was unchanged in that minute), and the guide had no step for audio at all.
- **Next test.** One drive on a known road in three parts: audio streaming, audio paused with
  the link up, and the car's Bluetooth disconnected.

### What the three-loop drive has to show

Written on the evening of 23 December 2026, before the drive's recording was read. The owner drives the
same loop three times: audio streaming to the car; audio paused with the car still connected;
the car's Bluetooth disconnected. Only stretches at 10 mph or more are compared.

| Question | Passes if |
|---|---|
| Does audio streaming cut hearing on the road as it does standing still? | Broadcasts heard per second in the disconnected loop are at least 5 times those in the audio loop |
| Is pausing the audio enough? | The paused loop hears at least half of what the disconnected loop hears. Between a fifth and a half counts as "partly". Under a fifth means the link itself costs most of it on the road |
| Does the hearing meter work on the road? | It reads "poor" in at least 8 of 10 readings in the audio loop, and "good" in at least 8 of 10 readings that are not "unknown" in the disconnected loop. The share of "unknown" readings is reported, with no pass mark |

If the first row fails, the standstill finding does not carry over to the road, and what limits
hearing while moving is something else.

### What the three-loop drive showed (24 December 2026)

The owner drove one loop of 3.2 miles three times from the same start, with one minute standing
before each lap: audio streaming to the car, audio paused with the car still connected, and the
car's Bluetooth disconnected. One recording, 42 minutes, 23,768 Bluetooth broadcasts. A guide on
the laptop followed the recording over the cable, checked the phone's audio state before each lap
and logged every step. Graded with the script and the marks written the evening before.

Stretches at 10 mph or more, in 10-second periods:

| State | Periods | Broadcasts heard a second, mean (median) | Different devices heard a minute |
|---|---|---|---|
| Audio streaming to the car | 45 | 0.69 (0.50) | 33 |
| Audio paused, car connected | 42 | 5.71 (4.65) | 112 |
| Car's Bluetooth disconnected | 43 | 10.23 (9.60) | 160 |

Standing at the start point before each lap: 0.9, 5.8 and 11.2 a second.

| Question | Result |
|---|---|
| Does audio streaming cut hearing on the road as it does standing still? | **Passed.** The disconnected lap heard 14.9 times what the audio lap heard (5 times was required) |
| Is pausing the audio enough? | **Passed, narrowly.** The paused lap heard 56% of the disconnected lap (half was required). Pausing gives back about half, not all |
| Does the hearing meter work on the road? | **Failed.** Disconnected lap: "good" in 80 of 84 readings, none "unknown", which meets its half of the mark. Audio lap: "poor" in 27 of 87 readings, "reduced" in 29, "unknown" in 31, where 8 of 10 "poor" was required |

- **The parked finding carries over to the road.** With audio streaming the phone hears about a
  fifteenth of the broadcasts and notices about a fifth of the devices that it does with the car
  disconnected, on the same road minutes apart.
- **What the meter can and cannot do while moving.** It never read "good" while the car was
  connected (0 of 163 readings across the audio and paused laps) and read "good" in 95% of the
  readings with the car disconnected, so it tells full hearing from cut hearing. It does not
  grade how deep the cut is: in the audio lap its middle reading was 27% of broadcasts caught,
  where the two drives of the evening before read 0 to 6% and the raw count says about 7% of the
  disconnected lap. The cause of the higher reading was not found. It also had no reading in a
  third of the audio lap and in 53 of 76 readings of the paused lap. Standing still in the audio
  state it read 3%, as before.
- **A simpler signal does the job the meter was built for.** The phone's own audio state
  (the car's audio link connected, and sound playing) separated the three laps exactly: every
  change of that state was followed by the change in hearing. The app can read that state
  directly, so "hearing is cut because sound is playing through the car" needs no meter.

Three things the recording showed that the drive was not planned to test. Each is one event:

- **The app's own alert sound cuts its hearing.** In the paused lap the app spoke an alert
  through the car for 27 seconds. The phone's audio state changed to streaming in the same
  second, and broadcasts heard fell from 5.8 a second in the minute before to 0.5 during the
  alert, then returned. So while the app speaks through the car it hears a tenth of what it
  heard a moment earlier, at the moment something is near. Not built: playing alerts from the
  phone's own speaker when nothing else is playing through the car. It changes how alerts
  behave, so it needs the owner's yes.
- **One plate-reader camera match, in the disconnected lap only.** A single broadcast at the
  weakest level the phone reports. It was shown on screen and not spoken, because the app waits
  for a second broadcast before it speaks. Passing the same spot in the first two laps the phone
  heard nothing from that device. One broadcast cannot show why.
- **One box matched the router rule on the first two laps, and it was not standing still.**
  *Corrected the same day:* this entry first said the two matches were "at the same spot" and
  that the source therefore stood still. That was read off clock times, not positions, and it
  was wrong. By position the two looks were 331 m apart on one straight road, from two addresses
  that differ in the last digit (one box, two radios; see idea 44), and the box was not heard at
  all on the third lap. A router that stands still was placed more than 300 m apart by two laps
  in 1 case of about 3,000 (see "What placing a source along the road showed"), so this box
  very probably moved between laps: it behaves like a vehicle. On the third lap a different
  router matched elsewhere on the loop and stayed on screen only.
  *Corrected again that evening:* "very probably moved" was too strong. On the same straight
  road another router was heard weakly from three places up to 306 m apart, on two laps 14
  minutes apart, which a passing vehicle does not do; it stands there and is heard along more
  than 300 m of that road. The longest stretch over which one pass heard a single router was
  437 m. Two weak hearings 330 m apart on that road therefore do not show movement. Whether
  this box moved cannot be told from the recording (see "What the placing engine showed").

The guide itself: it followed the live recording, spoke every turn on all three laps, and
noticed the car reconnecting by itself 24 seconds after it was disconnected, so that stretch was
not counted. Its numbers agree with the grading script (0.7, 5.7 and 10 a second). Two faults:
it told the driver "music is playing, pause it" when the sound was the app's own alert, and it
waited 20 seconds of standing before ending a lap, so the driver ended each lap with a key.

### What placing a source along the road has to show

Written on the afternoon of 24 December 2026, after counting the looks in that day's recording and before
any place was worked out from it. The owner's goal is to put each alert source on a map relative
to the car. That takes three things for each source: where along the road it is, how far off the
road and on which side, and whether and how it moves. The three laps of one loop give a check on
the first of these for sources that stand still: a source's place along the road worked out from
one lap can be compared with its place worked out from another lap. They give no check on side,
distance off the road or movement, because nothing in the recording says where a source truly is.

Counts first, at 10 mph or more. Wi-Fi: about 1,700 routers a lap, three quarters of them with one
look, 2% with four or more; 712 routers were heard on all three laps. Bluetooth devices with ten
or more looks in a lap: none with audio streaming, 57 with audio paused, 109 with the car
disconnected; 88 devices kept their address and had four or more looks on both of the last two
laps.

"Place along the road" is the average of where the car was at each look, weighted by signal
strength; with one look it is where the car was at that look. Nothing is tuned.

| Question | Passes if |
|---|---|
| Can a router be placed along the road from one pass? (Wi-Fi, all three laps) | For the same router, the places from two different laps differ by 50 m or less in half the cases and by 150 m or less in 9 of 10 |
| Does full Bluetooth hearing place a device along the road closely? (laps two and three) | The two places differ by 20 m or less in half the cases and by 60 m or less in 9 of 10 |
| Does the countdown of idea 5 work now that Bluetooth is heard at full rate? (tuned on lap two, graded on lap three) | The mark of idea 5, unchanged: within 35% of the true time to passing in at least half the graded moments, and clearly better than always guessing the typical time |

### What placing a source along the road showed (24 December 2026)

| Question | Result |
|---|---|
| Can a router be placed along the road from one pass? | **Passed.** 2,957 pairs of passes of the same router on different laps: the two places differ by 16 m or less in half the cases and by 55 m or less in 9 of 10. One pass in 2,958 disagreed by more than 300 m |
| Does full Bluetooth hearing place a device along the road closely? | **Passed.** 86 devices on laps two and three: 4 m or less in half the cases, 13 m or less in 9 of 10 |
| Does the countdown of idea 5 work at full Bluetooth rate? | **Failed again.** 80 graded moments on lap three: the signal was growing in 52, and the estimate was within 35% of the true time in 12 of those (23%). Always guessing 8 seconds scored 32% |

- **Even one look places a router.** Passes with a single look on both laps: 18 m in half the
  cases, 58 m in 9 of 10. With three or more looks on both: 10 m and 31 m.
- **What the phone can say at the moment it first hears a source** (the source's place taken from
  the other laps; "+" is ahead of the car along the road):

| Source | Middle case | 8 cases in 10 |
|---|---|---|
| Router, first look, all strengths (3,761 first looks) | 9 m ahead | from 28 m behind to 60 m ahead |
| Router, first look at -70 or stronger | 5 m ahead | from 28 m behind to 32 m ahead |
| Router, first look weaker than -88 | 20 m ahead | from 56 m behind to 79 m ahead |
| Router that goes on to give three or more looks | 51 m ahead | from 16 m to 114 m ahead |
| Bluetooth device, car disconnected (85 devices) | 21 m ahead | from 5 m to 44 m ahead |

- **So the phone hears most standing sources only when the car is nearly beside them.** "Where
  the car was when it heard it" is already a place good to a few tens of metres, and after the
  pass it is good to about 15 m for a router and about 5 m for a Bluetooth device. This is also
  why the countdown fails: there are only a few seconds between first hearing and passing, and
  in them obstacles change the signal more than the approach does.
- **Audio streaming removes the Bluetooth half of this.** Devices with four or more looks on
  both laps: 86 for laps two and three, 6 for laps one and three.
- **Standing shows up when a source is met twice; moving only when the two places are far
  apart.** 9 in 10 pairs of passes put a standing router within 51 m of itself. The box under
  the router rule was placed about 330 m apart on two laps. That is further than nearly every
  standing home router, but not further than one router on that same road was heard from, so
  it does not settle whether the box moved (corrected; see "What the placing engine showed").
- **Limits.** The comparison is between laps, so it shows that the place is repeatable, not that
  it is true: a source heard through a gap between buildings would be placed at the gap on every
  lap. Nearly all of these sources are home routers and home devices behind walls, heard at short
  range. A router on a vehicle in the open carries further, so its first look comes from further
  away, and there is no measurement of that yet. Nothing here says how far off the road a source
  is, on which side, or how it moves. One listener on a straight road cannot tell left from
  right at all, because the two cases give the same readings; that takes a turn in the road, a
  second listener in the car, or the map (a vehicle is on a road).

### What the placing engine has to show

Written on 24 December 2026 in the evening, before the Kotlin engine was written or run. The owner
asked for the engine to be built from what the section above proved.

What it does. For every source it keeps the strongest hearing in each 5 metres of road driven,
and puts the source at the average of those places, weighted by signal strength. It states a
range along the road that should hold the source in 8 cases of 10, taken from a table measured
on this recording. A group of hearings ends when the car has driven 300 m without hearing the
source again. When a source is met again it says whether that was at the same place.

How its numbers were set, and what that means for these marks. The table was measured with a
plain script on the same recording. The honest check of the table was done there: ranges set on
half of the sources (split by a hash of the address) held the other half's sources in 79.8% of
6,501 cases, against a claim of 8 in 10. That result was already known when these marks were
written. So the replay marks below do not test the idea again. They test that the engine as
written in Kotlin does what the measurement did. The made-up drives test it where the truth is
known exactly.

| Question | Passes if |
|---|---|
| Replay: does it place a router as the measurement did? | The same router on two laps: 20 m or less apart in half the cases, 60 m or less in 9 of 10 |
| Replay: and a Bluetooth device (laps two and three, four or more looks)? | 8 m or less in half the cases, 25 m or less in 9 of 10 |
| Replay: are its stated ranges honest? | The source's place from the other laps lies inside the stated range in 75% to 85% of all cases, and in at least 70% in every group of 200 cases or more |
| Replay: does it leave standing routers standing? | Of the routers met on two or more passes, none is called "moved" and at least 85% are called "same place" |
| Replay: does it catch what travels with the car? | Each of the 5 devices known to ride in the car is called "moved" or "travels with the car" |
| Made-up drive, truth known: one pass at 30 mph, a look every metre | The place is within 5 m of the truth |
| Made-up drive: the same pass with two minutes at a red light 40 m before the source | The place moves by 5 m or less |
| Made-up drive: a Wi-Fi result handed over 4 seconds late | The source is placed where the car was when it was heard, not where the car is when the result arrives |
| Made-up drive: a source met again 2 km away | Called "moved". Met again within 30 m: called "same place" |

No mark is set for the box that matched the router rule, because nothing says where it truly
was. Its verdict is reported.

### What the placing engine showed (24 December 2026)

The engine is `SourcePlacer` (idea 51). Every mark passed.

| Question | Result |
|---|---|
| Replay: does it place a router as the measurement did? | **Passed.** 3,050 pairs of passes of the same router on two laps: 16 m or less apart in half the cases, 54 m or less in 9 of 10 |
| Replay: and a Bluetooth device? | **Passed.** 94 pairs: 5 m or less in half the cases, 16 m or less in 9 of 10 |
| Replay: are its stated ranges honest? | **Passed.** The source's place from the other laps lay inside the stated range in 10,377 of 12,975 cases (80.0%). Each of the 19 groups was between 78% and 83% |
| Replay: does it leave standing routers standing? | **Passed.** 1,644 routers were met on two or more passes: 1,506 called "same place" (92%), 138 "cannot tell", none "moved" |
| Replay: does it catch what travels with the car? | **Passed.** Of the 5 devices known to ride in the car, 4 are called "moved" and 1 "travels with the car" |
| Made-up drives with the truth known | **Passed,** 15 tests: a pass at 30 mph places the source within 5 m; two minutes at a red light 40 m short of it moves the place by less than 5 m; a Wi-Fi result handed over 4 s late is placed where the car was when it was heard; a source met again 2 km away is "moved", within 20 m "same place" |

What these results are worth. The replay numbers are the measurement again, done by the Kotlin
engine, and the ranges were set on the same recording, so the 80.0% is no surprise. The check
that counts is the earlier one on halves: ranges set on one half of the sources held the other
half's sources in 79% of about 6,500 cases. The made-up drives are the only tests here where
the truth is known exactly.

What the engine states for a source, in metres along the road from where the hearings put it
("+" is ahead of the car, the range holds 8 cases of 10):

| Source and state | Typical place | Range |
|---|---|---|
| Router, first look, strong (-70 or more) | 5 m ahead | 22 m behind to 38 m ahead |
| Router, first look, weak (-81 to -88) | 11 m ahead | 26 m behind to 74 m ahead |
| Router, heard from three or more places, signal now falling | 1 m ahead | 16 m behind to 26 m ahead |
| Router, after the pass, heard from three or more places | at the place | 22 m behind to 25 m ahead |
| Bluetooth device, first look | 14 m ahead | 11 m behind to 38 m ahead |
| Bluetooth device, heard from four or more places, signal now falling | 2 m ahead | 10 m behind to 15 m ahead |
| Bluetooth device, after the pass, heard from four or more places | at the place | 10 m behind to 11 m ahead |

Found while building it:

- **"Moved" needs more than I first said.** The first version called a source "moved" when two
  passes put it more than 300 m apart. That rule called three routers moved: the box under the
  router rule (330 m), a router heard twice within one lap 558 m apart, and a router that
  plainly stands (heard on two laps along the same 300 m of one straight road). One pass heard
  a single router over 437 m of road. So the engine says "moved" only beyond 900 m, twice that
  stretch, and "cannot tell" between 60 m and 900 m. The factor of two is a guess at sources
  in the open, which this drive did not have. Under this rule nothing in the recording but the
  devices riding in the car is called "moved".
- **The box under the router rule: cannot tell.** Two passes, one weak hearing each, 330 m
  apart, 10 minutes apart, and nothing on the third lap. This replaces "very probably moved".
- **A long wait must not count many times.** Without the rule of one hearing per 5 m of road,
  two minutes at a red light 40 m short of a source drags its place 31 m towards the light
  (worked out with the signal model of the made-up drive). With the rule it moves by about 1 m.
- **A hearing is placed where the car is at that instant,** worked out between two position
  fixes, and for Wi-Fi at the moment the radio heard it, which is seconds before the result
  reaches the app.

Limits. Home routers and home devices behind walls, one loop, one afternoon. Nothing for
sources in the open or on vehicles, so for those the ranges are too narrow by an unknown
amount, and "moved" is set by a guess. The Bluetooth ranges come from the two laps without
audio streaming; with audio streaming the phone hears too little Bluetooth to place much.

### What the transmitter test has to show (written 24 December 2026, before the drive)

Everything above compares one lap with another. Nothing yet compares the engine with the
truth, because no source in the recordings has a known position. This test supplies one. A
spare phone with its hotspot on is the transmitter. The owner stands next to it with the test
phone (since the evening of 24 December 2026: holds the test phone against it, see idea 54,
"What the desk check showed") and marks it (ten seconds of position fixes, averaged), then
drives past it six times,
three in each direction, each time driving on until the engine calls the pass finished. Two
spots:

- **Spot A, at the roadside:** at the edge of a street the car drives straight past, about
  waist high, in the open.
- **Spot B, back from the road:** about 15 m down a short side street off the road the car
  drives. This is the case of a source that is not on the road driven.

The marks, set before any of it is driven:

| Question | Pass mark |
|---|---|
| Spot A: is a finished pass pinned at the true place along the road? | Half of the passes within 20 m, none beyond 60 m. These are the figures two laps agreed to on 24 December |
| Spot A: is the stated range honest for a source in the open? | The true place is inside the range in at least 8 of 10 of the once-a-second readings, counted from the first hearing of a pass until the pass is finished |
| Spot A: is the transmitter called "same place" from the second pass on? | Never "moved"; "same place" in at least 4 of the 5 passes that have an earlier pass |
| Spot B: can the shape of a pass tell 15 m back from at the roadside? | The stretch of road over which the transmitter is heard within 6 dB of its strongest is longer in every pass of spot B than in every pass of spot A. If the two sets overlap, the shape cannot tell them apart at the rate Wi-Fi is heard |

Measured without a mark, because nothing is known yet: how far along the road the transmitter
is first and last heard (this sets the distance beyond which "moved" may be said, now a guess
of 900 m), how far the live pin is from the truth second by second while the car approaches,
and how the strongest level differs between the two spots.

What the test cannot show. A phone's hotspot is weaker than a router with an antenna outside
a vehicle, so the distance at which it is heard is a floor, not the figure for the sources the
app warns about. One transmitter, two spots, twelve passes: enough to fail a mark plainly, not
enough for a figure like "9 in 10". The passes are in a quiet neighbourhood at low speed, so
the car gets more hearings per pass than on a fast road. Nothing here is about Bluetooth, or
about a source that moves.

Not driven as of 25 December 2026, and not asked for now: a drive that passed the same
networks in both directions answered most of what the roadside spot was for, and showed that
the engine as it stood would have failed it. See idea 55, "What this means for the
transmitter test". The marks above stay as written.
Bluetooth devices change their address every few minutes, so "met again" mostly works for
routers. The 138 routers called "cannot tell" were not looked at one by one. The engine says
nothing about distance off the road or side. It is not wired into the app and nothing is shown.

## Two faults the owner reported (23 December 2026, night)

Looked into by reading the code and the recordings of that day. The owner then asked for all of
the fixes; what was built is under "What was built for the two faults" below.

### A muted plane alert comes back and speaks again

- **Cause.** A tap mutes one alert for 5 minutes (`ThreatFusionEngine.DEFAULT_TEMP_MUTE_MS`). The
  same tap erases what the app remembers of having announced it
  (`SentinelServiceController.muteThreatTemporarily` calls `forgetAudioEncounters`). When the 5
  minutes end, the plane is announced by voice as if it had just appeared. A patrol car is gone
  within 5 minutes; a plane stays for an hour.
- **Measured on the day drive.** Two planes were in range for 81 minutes and the log holds 15
  spoken plane alerts. Of the eight gaps between repeats of the same plane, five were between
  5 min 4 s and 5 min 7 s. With two planes that is one spoken alert about every two and a half
  minutes. 11 of the 15 were for a plane more than 10 km away.
- **Not checked.** Three of the 15 were at about 24 km, the edge of the 15-mile search radius. A
  plane that drifts out of the radius and back in is probably announced as new each time.
- **A setting did cover it, and I first said none did.** Setup, Voice, "Sound for" has a switch
  per alert type, AIRCRAFT among them, and it was already in the build on the phone. With it off
  a plane made no sound. It also left the main banner of the screen and stayed only in the list.
- **Second cause, found while fixing.** A plane that leaves the feed for a minute and returns was
  announced as new: an alert counted as a new encounter after 60 seconds away. On the day drive
  the two planes came back after 62 s, 77 s, 623 s, 1,382 s and 1,591 s away.

### Almost no plate-reader camera alerts

- **Not a matching fault.** In about six and a half hours of recordings on 23 December the phone
  received 121,815 Bluetooth broadcasts and 45,917 Wi-Fi sightings. None matched any part of the
  camera rules: no address prefix, no name, no service id, no maker id. In the app's own logs of
  20 to 23 December the main camera rule matched 0 times.
- **Not a setting, as far as could be checked.** Each built-in rule has a switch in the rule list
  at the bottom of the settings screen. The phone was not connected, so the switch was not read.
  It would not change the result: there was nothing to match.
- **Where the two spoken camera alerts of 23 December came from.** Both were one remembered spot.
  It was built from a single hearing on 21 December that lasted one second: 4 rows from 3 devices
  matching the low-confidence hint rule `flock_battery_ble`, the strongest at -84 dBm.
  `KnownSiteIndex` turns any camera-category sighting of -85 dBm or stronger into a remembered
  spot and announces it at medium confidence, whatever the confidence of the rule that logged it.
  Whether a camera stands there is unknown.
- **Why the phone hears nothing.** Two searches on 23 December found hobbyist detector projects
  and articles, none verified. They say such cameras are found mainly by a kind of Wi-Fi frame
  that needs a radio in a listening mode a phone app does not have. A phone can receive two other
  things, a Wi-Fi access point and Bluetooth broadcasts. The same sources report the access point
  as switched off in normal use and the broadcasts as limited to some hardware. On top of that,
  the phone caught 2 to 6% of Bluetooth broadcasts in the car that day.
- **Next:** idea 50.

### What was built for the two faults (23 December 2026, late evening)

The owner's words: "implement all fixes for both". Built on `next-feature`, with unit tests.
Installed on the phone that evening with the owner's yes (settings kept, 59 stored keys
unchanged). Not yet tried on a road.

1. **Planes make no sound unless switched on.** New stored setting `aircraft_sound_enabled`, off
   by default; the AIRCRAFT switch under Setup, Voice, "Sound for" now reads and writes it. A
   silent plane keeps its place on the screen, main banner included, but never takes the banner
   from an alert that sounds. Nothing that was stored before is changed.
2. **A muted plane stays muted for as long as it is around.** The mute ends when the plane has
   been off the feed for 20 minutes, or on a second tap. Everything else is still muted for 5
   minutes. The hint on the screen says which ("MUTED UNTIL IT LEAVES").
3. **A plane that drops out and returns is the same plane** for 15 minutes, so with sound on it
   is not announced again after a one-minute gap.
4. **A remembered camera spot built only from a low-confidence hint is shown, never sounded,** at
   low confidence. This is the spot behind both spoken camera alerts of 23 December.
5. **Idea 50, cameras from the public map,** below.

Tests: 29 in three new test files, more added to four existing ones; the whole suite passes for
both editions (691 and 695 tests, none failed).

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
- **Fate:** Killed by a test for Bluetooth. Killed by the numbers for Wi-Fi: it needs three or more looks, and 96% of moving Wi-Fi passes have fewer. Tested again on 24 December 2026 with Bluetooth heard at full rate and the car disconnected, and it failed again (23% within 35% of the truth, against 32% for guessing).
- **Why:** Success was defined beforehand as "within 35% of the true time in at least half the cases, and clearly better than guessing". Tuned on 25 passes of one drive, graded on 56 passes of other drives (170 moments with 3 s or more to go). The signal was growing measurably in only 22% of moments. When it was, the estimate was within 35% of the truth 27% of the time. Always guessing the typical 8 seconds scored 36%. The app's present method (distance from level, divided by speed) scored 1%.
- **Caveat:** The logs keep one Bluetooth reading a second and the app sees up to eight. Fading stays similar for about half a second, so the real gain from the extra readings is small.
- **Bring back:** A measurement that fading does not disturb (idea 9). With true ranges, time to pass is range divided by closing speed.

### 6. Parked or moving, and which way
- **What:** Says whether the source is standing still, coming towards the car, or travelling the same way. A stationary source's signal depends only on where the car is; a moving one changes even when the car does not.
- **From:** Sonar target motion analysis, where a listener works out another vessel's course from its own manoeuvres.
- **Fate:** Not tested yet. Signal strength alone looks too weak with one to three looks; the part that works while the car itself is stopped is the most promising.
- **Bring back:** True range measurements (idea 9), or Bluetooth at full rate.
- **Update (25 December 2026):** The first known moving source is in the recordings: a bus that drove ahead of the car. Its level stayed within a few dB while the car covered 1,740 ft, which no standing source did. See "One real vehicle router, seen by the owner" after idea 55.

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
- **Fate:** Killed by its road test (see "What the road test showed"). It passed standing still at home on the owner's phone and failed from a moving car: 2% of requests answered where 50% was required.
- **Bring back:** A way to ask a router within a fraction of a second of first hearing it, which Android's scan timing does not allow; or use at a standstill only, where 31% of requests were answered and the closing-speed reading was still too noisy (35% of stretches within 3 mph, 90% required).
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
- **What:** Apply idea 5 to the radar detector's own strength readings, and show the seconds until the source is reached.
- **Fate:** Tested once, promising, too few cases to call. Lab edition only.
- **Why:** The detector's fine reading (idea 45) was used. Same criterion as idea 5, written before the run: with 3 s or more to go, within 35% of the true time in at least half the moments and clearly better than guessing. Truth is the moment the detector's arrow turns from front to rear. Tuned on 5 passes of December 21, graded on 4 passes of December 23 (245 moments): from the level, 51% of moments within 35% (per pass 21%); from how fast the level grows, 47% (per pass 40%); always guessing 21 s scored 20% (per pass 14%). It beats guessing, but four passes prove nothing.
- **Limits seen:** the reading peaks a few seconds before the source is reached and then falls, and single passes are irregular.
- **Bring back:** About 20 clean passes. Every drive with the detector adds some, and the app's drive log already stores the fine reading. The owner has no detector available for now (23 December 2026).
- **Prior art:** No app, detector or patent searched turns the signal's growth into a time or distance to the source. One app computes a growth rate without an estimate from it.

### 38. How many units work this area
- **From:** Ecology's mark and recapture counts.
- **Fate:** Fails the bar (a statistic).

### 39. Exposure score
- **Fate:** Fails the bar (a statistic that combines existing features).

### 40. Steadier fading when travelling together
- **What:** Two vehicles moving together see a steadier signal between them than a moving car sees from a roadside source, which could separate "travelling with you" from "far away and stationary" faster than waiting.
- **Fate:** Not tested yet. No ground truth for moving sources in the logs.
- **Bring back:** A recording with a known second vehicle.
- **Update (25 December 2026):** There is one now, a bus that drove ahead of the car (after idea 55). What separated it was the level staying put over distance, not steadier fading; the fading itself was not looked at.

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

### 45. The radar detector's fine signal reading
- **What:** The detector reports each alert's strength twice a second as a number from about 20 to 200, as well as in 8 bars. The app reads only the bars. The fine reading gives a smooth curve of the signal growing or fading, which the bars cannot.
- **From:** The December 23 recording, while looking for any signal that tracks closeness.
- **Fate:** Not built. The data are in hand: 2,345 readings in 61 radar encounters over two days.
- **Why it matters:** over 9 passes the fine reading follows closeness with a median correlation of 0.81, which no Wi-Fi or Bluetooth reading in these logs comes near. One bar is about 12 steps of the fine reading. It is the input for ideas 37 and 46.
- **Prior art:** Found. At least two phone apps for this family of detectors already draw the fine reading over time, and community projects document the field. So reading it is not new; what is done with it might be (ideas 37 and 46).

### 46. One radar source, and whether it travels with you
- **What:** Join radar alerts that are the same transmitter (same band, frequency drifting slowly) into one source, even across gaps, and say what it is doing: ahead and being approached, passed, or travelling the same way ahead of the car.
- **From:** A real stretch of the December 23 drive. For ten minutes and 17 km at about 64 mph the detector kept reporting one Ka-band source, always in front, never passed, its frequency drifting by 4 MHz. The app showed it as 8 separate alerts, because it names a radar alert by its frequency. Two other Ka sources that day rose, flipped from front to rear and were gone within 25 and 100 s, as a source at the roadside does.
- **Fate:** Built and replayed (`engine/r8/RadarSourceTracker.kt`, with unit tests and a replay test). Not wired into the app, and not yet tried live.
- **Measured on the two recorded days (2,345 readings):** 85 separate alerts join into 51 sources. 16 sources were passed; the longest road any of them stayed in front first was 2,423 m. The rule "in front for 3,000 m of road without being passed" called 1 source as travelling ahead, the ten-minute one, 147 s after it was first heard, and called none of the 16 passed sources. One source heard only from behind for over 3,000 m was called following.
- **What failed:** an earlier call at 1,500 m when the signal had not grown. It wrongly called one of the two long roadside approaches and missed the real case, so it was removed.
- **Limits:** one true example and no independent ground truth; the rule rests on the physics that a roadside source cannot stay ahead for kilometres. It needs the car's speed; without it nothing is called.
- **How it would decide:** a source at the roadside is passed within the distance at which it can be heard (the longest passes in the logs took 2.0 and 2.8 km). A source still in front after more road than that, with no steady growth in its reading, is moving the same way.
- **Bring back:** More examples. Radar from other cars' driver-assistance sensors on the K band behaves the same way and is in the logs in number, which would allow a first test without waiting for rare cases.
- **Prior art:** Joining one transmitter across drift and gaps was found only for muting known false alerts across visits, not for a live track. Telling the driver that a source travels with them was not found as a feature in any app, detector or patent searched; the closest is a paragraph of advice to the driver in one detector's manual, and a patent that silences steady signals as other cars' sensors. 38 searches, listed at the end of this file.
- **Note:** The app's pacing detection covers Wi-Fi and Bluetooth matches only.

### 47. "Behind you now" after one look
- **What:** Most Wi-Fi alerts rest on one look, and the app then shows the same distance for about 25 s while the car drives on. Once two scans have passed in silence at speed, the app could say that the source has been left behind, and pin the single look to the place on the map where it was heard instead of to the moving car.
- **From:** The December 23 recording.
- **Fate:** Not built. The fact behind it is measured: after two silent scans at 30 mph or more, a router is heard again within a minute in 2.4% of 6,956 cases (5.4% after one silent scan, 1.5% after three). A faint first look that does return is 6 dB or more stronger the second time in 42% of cases, so the rule must not hide an alert, only change what it says.
- **Fails the bar on its own:** it is a truer display of an existing alert, and it would change how alerts read, which needs the owner's approval.

### 48. Timed replies at a standstill only
- **What:** Idea 9 restricted to the case where it still gets answers: the car stopped or crawling next to a source that stays in earshot.
- **Fate:** Not good enough as measured. Below 5 mph, 31% of requests were answered, and the closing speed over 3 s was within 3 mph of the truth in 35% of 17 stretches.
- **Bring back:** Longer averaging (10 s instead of 3 s) and rejecting stray readings might reach a useful "it is moving" or "it is standing" at a red light. Not tested.

### 49. The app measures how much Bluetooth it is hearing
- **What:** Every Bluetooth broadcaster repeats at its own fixed pace, so the gaps between hearings of one device are whole multiples of that pace. From the gaps the app can work out what share of a nearby device's broadcasts it caught, and so tell the driver when Bluetooth detection is impaired instead of staying silent about it.
- **From:** The search for why reception is thin in the car. Android reported a healthy scan the whole time, so the app has no other way to know.
- **Fate:** Built and graded (`engine/scanner/BleHearingMeter.kt`, with 14 unit tests and a replay test). Not wired into the app. **Failed its road mark on 24 December 2026:** while moving it tells full hearing from cut hearing, but it does not grade the cut and is often without a reading. The phone's audio state gives the same warning more simply. See "What the three-loop drive showed".
- **Measured on the evening of 23 December 2026** (replay of the recording, one reading every 5 s, skipping the first minute of each state):

| State | Share of strong devices' broadcasts caught | Readings with the right level |
|---|---|---|
| No car link (desk, in the car, car on and disconnected) | 75%, 75%, 78%, 77% | "good" in 342 of 342 |
| Link up, nothing playing (two connections) | 36% and 25% | "reduced" in 31 of 31 |
| Audio streaming, both drives | 0 to 6% | "poor" in 476 of 476 |

- **On the six-hour drive of the same day** (car connected, audio streaming most of the time): while moving the meter read "poor" in 2,813 of 3,153 readings, "reduced" in 159, "unknown" in 181 and never "good"; the share caught was 2 to 6%.
- **It measures hearing, not how much is around.** In one minute with no link the raw count fell from 42 to 27 broadcasts a second. The meter stayed at 77%: fewer broadcasts were being sent nearby, and the phone was hearing them as well as before.
- **What a reading means for a device coming the other way** (in range for 1.7 s, broadcasting every 0.3 s): missed 1 time in 2,500 at 75%, 1 time in 5 at 25%, and 5 times in 6 at 3%. This treats each broadcast as caught or missed on its own. Checked against the silences actually measured: the chance of hearing nothing from a nearby device for 3 s was 13.5% measured against 10.2% predicted with no link, 40.9% against 37.7% with the link idle, and 97.4% against 97.4% with audio streaming.
- **Limits.** It needs one strong device nearby that keeps a steady pace. On both drives exactly one such device travelled in the cabin and the reading rested on it alone; with none, the reading while moving is "unknown". Devices that repeat faster than about every 60 ms are not used, because the phone's time stamps scatter by 5 to 12 ms. It reacts in about a minute. One phone, one car, one evening.
- **Prior art:** 43 searches on 23 December 2026, listed at the end of this file. The whole idea was not found. Its parts exist separately.
- **Bring back / next:** Grade it on a drive with good hearing. Wiring it in changes what the app shows, so it needs the owner's yes.

### 50. Plate-reader cameras from the public map of their positions

- **What:** Warn of a camera ahead from a public, crowd-sourced list of camera positions
  (OpenStreetMap data, which the DeFlock project maps), by GPS, with distance and direction, the
  way the app already shows a remembered spot.
- **Where from:** The owner asked on 23 December 2026 why the app gives almost no camera alerts.
- **Fate:** Built on 23 December 2026 at the owner's request, off by default, in the developer's
  build only. Installed that evening; not tried on a road.
- **Reason:** By radio the phone received nothing it could recognise as a camera in six and a
  half hours of recordings (see "Almost no plate-reader camera alerts" above). A map does not
  depend on what the phone hears.
- **Against the bar:** Not new. The map already exists as an app, so it fails the third point.
  It answers the owner's question on ordinary drives, which the radio rules do not.
- **What it does:** With "Show Mapped Plate Cameras" on (Setup, card "PLATE CAMERAS (PUBLIC
  MAP)"), a camera on the map within 800 m ahead, or within 150 m while passing, is shown like a
  remembered spot: direction and distance by GPS, medium confidence, "Public map
  (OpenStreetMap)" as the evidence, and which way it faces when the map says. It makes no sound
  unless "Sound For Mapped Cameras" is on. At most three are shown at once, the nearest. Cameras
  within 20 m of each other are one entry. One within 75 m of a spot the phone learned by itself
  is left to that spot.
- **Where the data comes from:** OpenStreetMap, everything tagged `man_made=surveillance` with
  `surveillance:type=ALPR`, asked for through the public Overpass service one whole one-degree
  square at a time (about 110 km a side), so the service learns which square the car is in and
  nothing finer. Kept on the phone, fetched again after a week, the old copy kept if that fails.
- **Measured:** One real answer for a square around a large city unrelated to the owner: 4,732
  cameras, 1.7 MB of text, 132 KB as sent. Read in 0.19 s, indexed in 0.06 s; "what is within
  1 km" takes under a tenth of a millisecond. Which way the camera faces was given for 4,716 of
  the 4,732, the maker for 4,667, the operator for 151. Worldwide the map held 163,250 such
  cameras on 23 December, about 150,000 of them in the United States.
- **Weak point, measured:** the main public service answered "busy" on 6 tries in a row over
  five minutes that evening, then answered on a 7th try ten minutes later. The second copy the
  app asks answered "busy" on its one try. A third public copy answered at once; it is run by a
  company in Russia and is not asked by the app, because that choice is the owner's. The app
  retries after 1 minute, then 2, 4 and so on up to 6 hours, and says in the settings card why
  it has no cameras yet.
- **Not known:** how complete the map is on the owner's roads; how many listed cameras are gone.
- **Why only the developer's build:** the public service is run for people and for apps with few
  users. A Google Play build needs the same squares served from a host of its own (the DeFlock
  project publishes the generator it uses for its own, under the MIT licence), or that project's
  written permission to use its files. Their terms do not say third parties may.
- **Searches and reading:** done by a research helper on 23 December 2026, which reported about
  20 lookups; its list of search words was not kept, only the pages it read, named below.
- **Sources read for this (23 December 2026):** the OpenStreetMap wiki pages for
  `surveillance:type=ALPR`, `Key:direction` and the Overpass API; the Overpass usage notes at
  dev.overpass-api.de; the OpenStreetMap Foundation's attribution guidelines; the public DeFlock
  source code (web app, mobile app, and the job that builds its files) and its terms page; the
  taginfo counts.
- **Bring back / next:** a camera layer on the app's map; a host of its own for a Play build.

### 51. Every source pinned on the road the car drove

- **What:** For each heard source, a pin on the road relative to the car: so many metres ahead
  or behind, with a range that holds it in 8 cases of 10, tightened after the pass, and a word
  on whether a source met again is at the same place.
- **Where from:** The owner's goal of 24 December 2026, to place each alert source on a map
  relative to the car, and that day's three laps of one loop, which let a source's place from
  one lap be checked against another lap.
- **Fate:** Built as an engine on 24 December 2026 (`SourcePlacer`), with 15 unit tests and a
  replay of the recording. Every pass mark was met. Not wired into the app; nothing is shown.
- **Reason:** The phone hears nearly every standing source only when the car is almost beside
  it, so where the car was at the hearing is the source's place along the road: two laps agree
  within 16 m in half the cases for a router and within 5 m for a Bluetooth device.
- **Limits:** Along the road only. It cannot say how far off the road a source is or on which
  side, and its numbers come from home routers and devices behind walls. See "What the placing
  engine showed".
- **Would improve with:** a test with a transmitter whose true position is known, in the open
  and on a second car. That would give the ranges for the sources that matter, the distance at
  which "moved" can be said, and a first measurement of distance off the road.
- **Later that day:** shown in the developer build only, as a crude panel on the driving
  screen (the pin board), together with the tool for the transmitter test. See "What the
  transmitter test has to show" and HANDOFF.md.

### 52. How far off the road, from the shape of a pass

- **What:** A source at the roadside is heard strongly over a short stretch of road and fades
  fast on both sides. A source 15 m or 30 m back is heard at nearly its strongest over a much
  longer stretch. So the length of road over which a source is heard within a few decibels of
  its strongest says how far off the road it is, without knowing how strongly it transmits.
- **Where from:** Writing the transmitter test, 24 December 2026. Signal strength alone cannot
  give the distance, because the transmit power of a stranger's device is unknown; the shape
  does not depend on it.
- **Fate:** Untested. Spot B of the transmitter test is its first measurement, with a pass
  mark written before the drive.
- **Reason for doubt:** Wi-Fi is heard once every 3 to 4 seconds, which is 25 to 50 m of road,
  so one pass gives two or three points of the shape. It may need several passes laid over one
  another, which only helps for a source that stands still. Bluetooth is heard far more often
  and is the better candidate; the test has no Bluetooth transmitter.
- **A first look with a truth (26 December 2026): no sign of it.** The rear receiver gives some 15
  readings before the strongest point of a pass, so the shape is there to read. The one truth on
  hand is the crossing of the T-shaped route: a box passed on both roads has a place on each, and
  its place along one road says how far it is off the other. Ten boxes, 49 passes, from 3 ft to
  450 ft off the road. The rank correlation of the true distance with the road length heard within
  6 dB of the strongest is +0.16, within 10 dB +0.06, with the drop in level 100 ft and 200 ft
  either side -0.09 and +0.07, with the strongest level itself -0.06. Boxes within 60 ft of the
  road were heard within 6 dB over 164 ft in the middle case; boxes 120 to 250 ft off, over 230
  ft; boxes 60 to 120 ft off, over 131 ft. No mark was written, and ten boxes at one crossing is
  thin. But nothing in it says a pass's shape tells distance off the road in built-up streets,
  where walls shape a pass more than distance does. A drive is not asked for on its account.

### 53. A rising signal pushes the live pin ahead

- **What:** While the car approaches a source, each hearing is stronger than the last. The
  engine puts the pin near the strongest hearing so far, which is behind the car by the time
  it is shown. A signal that is still rising says the source is further ahead than that.
- **Where from:** A made-up drive in the pin board's unit test, 24 December 2026: the car was
  9 m short of the source, the engine's middle value was 30 m behind the car, and the true
  place was inside the stated range but near its far end.
- **Fate:** Not built. The range table has cells for a signal that is falling and one that is
  holding, and none for one that is rising. The transmitter test records the engine's live pin
  beside the truth once a second, which is the data a rising cell would be set from.

### 54. A second listener in the car: a spare home router that only listens

- **What:** An ordinary home router rides in the car and does nothing but listen for the
  announcements every Wi-Fi network sends about ten times a second. It writes down, for each
  one it hears, the network's address, its name, its channel, the level and the time. The
  phone does the same thing once every 3 to 4 seconds; a radio that does nothing else can do
  it several times a second, and it sits at another place in the car than the phone.
- **Where from:** The owner, 24 December 2026: a spare dual-band router with three outside
  antennas was lying unused, and the owner asked whether it could be a receiver in the car and
  gave a free hand with it and its software.
- **What it could give, in the order I trust it:**
  1. *Rate.* Several readings a second of every source instead of one every 3 to 4 seconds.
     That is what ideas 52 and 53 lack (the shape of a pass, a signal that is rising), and it
     closes the gap an oncoming source can slip through between two looks of the phone.
  2. *Reach.* Outside antennas hear further than a phone behind a windscreen, so a source is
     known earlier. How much earlier is not known.
  3. *Side of the road.* The phone alone cannot tell left from right on a straight road. Two
     listeners at different places in the car are shadowed differently by the car's body, so
     the difference between their levels may lean one way for a source on the right and the
     other way for one on the left. This is the least certain of the three.
- **Limits known before any test:** It is a second box in the car with its own power, so it
  is not a phone feature; if it works, the app would need a link to it, as it has to the radar
  detector. Its three antennas sit a hand's width apart, so the box by itself is one listening
  place, not three. Its radios are a kind that open firmware supports only in part, so the
  first question is whether any firmware lets it listen fast enough.
- **Receive only:** it sends nothing. No requests to networks, no access point on the radio
  that listens. It keeps only what a network announces to everyone: address, name, channel,
  level. No traffic of any kind is captured and no phones or other client devices are
  recorded. Its files are private like the phone's recordings.
- **Fate:** Being checked. Nothing has been done to the router yet. What is known from reading
  (24 December 2026): the model takes two replacement firmwares that keep the maker's radio
  driver, in which both radios work and a listen-only look at chosen channels can be asked for
  again and again; and an open firmware whose open driver runs the 2.4 GHz radio in a simple
  mode and leaves the 5 GHz radio out or experimental. Whether either gives readings fast
  enough has to be measured on the device.

Pass marks, written before the router is touched.

At the desk, router and phone side by side, ten minutes, nothing moving:

| Question | Pass mark |
|---|---|
| Does it only listen? | The phone, recording next to it, never hears the listening radio of the router in the ten minutes |
| Is it faster than the phone? | For the sources the phone hears at -75 or stronger on the three most used 2.4 GHz channels, the router gets at least 2 readings a second in the middle case |
| Does it hear what the phone hears? | At least 95 of 100 of those sources are also in the router's file |
| Are its levels steady enough to compare with the phone's? | For half of the sources heard by both, the difference between the router's level and the phone's level varies by no more than 3 dB over the ten minutes |

On the road, with the transmitter test of this section's sister, "What the transmitter test
has to show" (the spare phone is the transmitter, at a marked place at the roadside, the
router rides at the right rear window):

| Question | Pass mark |
|---|---|
| Side of the road | Over the passes with the transmitter on the right and the passes with it on the left, the level difference router minus phone, averaged within 30 m of the closest point, is higher in every right-side pass than in every left-side pass. If the two sets overlap, this pair of listeners cannot tell the side |
| Place along the road at full rate | The strongest point of the router's readings, smoothed, is within 10 m of the true place in half of the passes and never beyond 30 m. That is twice as tight as the mark for the phone |
| Reach | Written down, not marked: how many metres before the phone's first hearing the router first hears the transmitter |

If the desk marks fail, the router goes back to being a test transmitter (it is a better one
than a phone: stronger, two bands, never asleep) and the road marks are not driven.

What was measured on the router alone, the evening of 24 December 2026 (the phone was not
beside it yet, so none of the desk marks is settled):

- **It can listen without sending.** With replacement firmware that keeps the maker's radio
  driver, each radio is set to be no network, joined to none, and told to look passively.
  The radio's own counters of frames sent and announcements sent stayed at zero from
  power-up through several minutes of listening, on both radios. The check from outside,
  the phone beside it, is still to do.
- **Rate, hopping over the three main 2.4 GHz channels.** A look at all three takes about
  half a second. For sources at -75 or stronger, the middle source got 1.7 readings a second
  at the best listening time per channel (140 ms); shorter and longer times both gave fewer.
  **That is under the mark of 2 written above.** The phone gets about 0.3 a second, so it is
  roughly six times the phone, but the mark is the mark.
- **Why not more:** a network announces itself about ten times a second, and each visit to a
  channel loses roughly half its time before the radio is really listening. With three
  channels the ceiling of this method is about 2 a second.
- **Rate, staying on one channel:** the middle source got 3.5 readings a second. For a test
  with one known transmitter the radio can simply stay on its channel.
- **The second radio** covers nine 5 GHz channels at the same time, about 0.8 readings a
  second each source. The phone cannot listen on both bands at once.
- **It runs by itself.** At power-up it starts listening after about 22 seconds and saves its
  log to its own storage every 20 seconds, so it needs no laptop in the car and a power cut
  loses at most 20 seconds.
- **Not possible yet:** every single announcement (ten a second). That needs a capture
  program the firmware does not carry.
- **One trap found:** the script the firmware runs at power-up must return at once. The
  first version waited for the radio driver and held up the router's own start-up for four
  minutes, because the firmware waits for that script before it loads the driver.

What the desk check showed (24 December 2026, evening). The router, the test phone and the
spare phone with its hotspot on lay side by side for ten minutes, nothing moving. The grading
script was written while the ten minutes ran. One loose wording in the fourth mark was pinned
down before any phone data was looked at: per source, the middle level of each minute on each
device; the difference of the two; and "varies by" is the largest minus the smallest of those
differences over the minutes in which both heard the source.

| Question | Mark | Result |
|---|---|---|
| Does it only listen? | The phone never hears the router | **Passed.** No reading of the router's radios in the phone's recording. The router's own counters of frames sent stayed at zero on both radios |
| Is it faster than the phone? | 2 readings a second, middle case | **Failed: 1.74.** Sixteen sources, lowest 1.02, highest 1.89. The phone, lying still, got a new reading of the same sources once every 18 seconds |
| Does it hear what the phone hears? | 95 of 100 | **Passed: 16 of 16.** Over all levels and both bands, 60 sources were heard by both, 31 by the router only (weak ones, middle level -87) and 8 by the phone only, all on 2.4 GHz channels the router was not visiting |
| Are its levels steady enough to compare with the phone's? | Half of the shared sources within 3 dB | **Failed: 8 of 41.** The middle source's difference moved by 5 dB |

Why the fourth mark failed. Taken one device at a time, same sources and same minutes: the
router's level moved by 2.0 dB in the middle case (35 of 41 within 3 dB), from about 80
readings a minute. The phone's moved by 5.0 dB (9 of 41 within 3 dB), from about 2.4 readings
a minute. The unsteady side is the phone, which gets too few readings in a minute for a middle
value to settle. The mark is failed all the same: it asked whether the two levels can be
compared, and they cannot.

What follows, by the rule written above. Two of the four desk marks failed, so the road marks
of this idea are not driven as a test of it. **The side of the road from the difference of the
two levels is withdrawn**; it needs exactly the comparison that failed. What the check does
establish is narrower: as a receiver the router listens without sending, hears everything the
phone hears and a third more sources, reads a source about six times as often as the moving
phone (thirty times as often as the phone lying still), and holds its level to 2 dB.

Whether the router still rides along on the transmitter test, as a second recorder and not as
a test of this idea, is the owner's choice. If it does, one question is put to its recording,
and it is set here before any road data exists: the place mark exactly as in the table above
(the strongest point of the router's readings, smoothed, within 10 m of the true place in
half of the passes and never beyond 30 m), reported beside the phone's result for the same
passes. Reach is written down as before. Nothing is claimed about the side.

Other things the desk check showed:

- **A phone lying still hears one network rarely.** The hotspot lying against the test phone
  was read afresh every 10 seconds in the middle case, with gaps of up to 67 seconds. The
  MARK TEST button asked for a reading no older than 15 seconds, and would have had one in 62
  of 100 moments. In the others it would have refused, or taken the strongest other network,
  which in that room read -35 and so passed the old limit of -55. Changed the same evening:
  the board keeps each source's readings of the last 60 seconds and takes the strongest (one
  was on hand in 99 of 100 moments), and it asks for -30 or stronger. Two phones touching
  read about -10.
- **The hotspot fell silent ten minutes, less one second, after it was first heard,** on both
  listeners at once. A phone switches its hotspot off after ten minutes with no device
  connected to it unless that is turned off in its settings. If that is what happened, the
  transmitter would fall silent in the middle of a test; to be settled with the owner before
  the drive.
- **A setting for a test with one transmitter.** The 2.4 GHz radio stays on the transmitter's
  channel for four looks out of five and looks at all three main channels on the fifth.
  Measured: about 3 to 3.6 readings a second for strong sources on that channel, about 0.5 on
  the other two, so a hotspot that comes up on another channel is still heard. The second
  radio goes on covering the 5 GHz channels. The setting survives a restart: listening began
  24 seconds after power-up, nothing sent.
- **Tying the two clocks.** The router's log counts seconds from its power-up and the phone's
  recording counts from the phone's start-up. With both cabled to one laptop, the two counters
  were read within the same second and tied directly, with no wall clock in between: four
  ties agreed to within 0.02 s. Lining the recordings up without a laptop, from sources both
  heard, could not be tested on a desk, where no level rises and falls; it needs one drive
  with the laptop along as the reference.

What the first drive with the router has to show (written 25 December 2026, before the drive).
The owner drives to a shop to buy the power converter and drives home with the router running
in the car, the laptop along and cabled to router and phone. The phone records both ways; the
router only on the way home. This is not the transmitter test and no true position is known,
so only one thing is marked:

| Question | Pass mark |
|---|---|
| Can the two recordings be lined up in time without a laptop? | The time shift worked out from sources both heard (each one's rise and fall as the car passes) is within 0.3 s of the shift measured over the cables. If it holds, later drives need no laptop |

Written down, not marked, because there is no truth to grade against and the two legs run in
opposite directions: how many sources each listener heard on the way home; how many metres
before the phone's first hearing the router first hears a source; and, for sources the phone
placed on the way out, how far the router's place and the phone's place on the way home lie
from that.

What the first drive with the router showed (25 December 2026). The drive was made: 6.0 miles
out with the phone alone, 6.4 miles home with the router running in the car and the laptop
along. The spoken check on the laptop needed nothing operated: the router was listening 20
seconds after it got power, the check said so aloud, and it tied the two clocks eight times
over the 16 minutes of the way home. **The router's own log of the way home has not been read
yet;** at the time of writing the router is still in the car. So the one mark above is not
graded.

Written before that log is read: the phone's recordings of this drive showed that the phone
stamps its Wi-Fi hearings about three seconds late (idea 55). The router stamps its own. If
idea 55 is right, the time shift worked out from sources both heard will miss the cable tie by
about three seconds and the mark above fails as written; the size of the miss is then a
second, direct measurement of the lateness. The mark stays as it is.

What the router's log showed (read the same afternoon). The owner cabled the laptop to the
router in the car, and the laptop's check, which now copies the router's saved log by itself,
brought it over whole and compared it with the router's copy by fingerprint. On the way home
the router took 45,220 readings of 4,361 networks while the phone took 4,215 of 2,466, in
the same 15.6 minutes; 1,103 networks were heard by both.

| Question | Pass mark | Result |
|---|---|---|
| Can the two recordings be lined up in time without a laptop? | Shift from sources both heard within 0.3 s of the shift over the cables | **Failed, as written above before the log was read:** off by 3.45 s (756 passes, middle value, good to about 0.1 s) |

The miss is the phone's late stamp, measured a second way and by another device's clock.
Sliding every phone reading against the router's level curve of the same network gives the
same answer: the two fit best with the phone's stamps moved 3.25 s earlier (levels then agree
to 4.1 dB, against 7.5 dB as stamped).

The router as the measure of truth along the road. With about ten readings for each of the
phone's and a clock of its own, the router shows where the car passed a source: where its
level peaked. Against that, the engine fed by the phone, 700 clear passes:

| | As on the phone that day | Stamps 3.0 s earlier |
|---|---|---|
| The place leans past the source by | 130 ft | 12 ft |
| The same under 25 mph, at 25 to 40, over 40 | 88, 159, 201 ft | 11, 12, -12 ft |
| Off by, in the middle case | 134 ft | 51 ft |
| Off by, in 9 of 10 | 293 ft | 185 ft |
| Within 66 ft | 20 in 100 | 59 in 100 |
| Beyond 197 ft | 182 passes | 55 passes |
| The stated range held the place | 35 in 100 | 73 in 100 |

This is the hardest of the three checks of idea 55, and it lowers one figure: against the
midpoint of two directions the stated range held in 84 to 86 of 100, against the router in
73. The engine's ranges are a little too narrow for a phone that gets one reading per pass
at an uncertain moment within a scan. The range table should be measured again against the
router.

What has to hold on the next drive (written 25 December 2026, before a drive to a city and
back that afternoon with router, laptop and phone, both legs recorded by both):

| Question | Pass mark |
|---|---|
| Can the clocks now be tied without a laptop, knowing the lateness? | On each power-up with 300 or more shared passes: the shift from shared passes, less 3.45 s, is within 0.3 s of the shift over the cables |
| Does the three-second correction hold on a drive it was not measured on? | Networks placed by the phone in both directions: the lean along the road is within 30 ft overall and within 60 ft in every speed band with 50 or more pairs, with the 3.0 s fixed beforehand |
| Does it hold against the router? | Phone-fed engine against the router's peak: the lean is within 30 ft and the middle error is 66 ft or less |

Written down, not marked: how closely the router alone puts one network from its two
directions; idea 56 tried on that; every rule-matched source with its level curve.
Added before the drive, after the owner named the bus: how many rule-matched routers carry an
open or passenger-named second network from the same box (idea 57), and which sources hold
their level within 8 dB over 1,500 ft or more of travel.

**Graded on that drive (25 December 2026, evening).** Both legs were recorded by the phone and
by the router, about 22 miles each way, mostly motorway. The laptop tied the clocks over the
cables on the whole way out and on the first quarter of the way back, until its battery ran
out. The marks are graded as they were written and were not moved.

| Question | Result |
|---|---|
| Clocks tied without a laptop | **Failed.** Way out: 1,072 shared passes put the phone 1.30 s behind the router, where the mark needed 3.45 s give or take 0.3. Way back: 141 shared passes, under the 300 the mark asks for, so it is not counted |
| The 3.0 s correction on a new drive, phone alone | **Passed.** 139 networks placed in both directions: a lean of 2 ft per leg (46 ft as recorded, without the correction). The one speed band with 50 or more pairs, under 25 mph, 96 pairs: 2 ft |
| The correction against the router | **Failed on the lean, passed on the middle error.** 1,649 passes with boxes joined: a lean of 47 ft the other way (the engine now puts a source before the router's peak), middle error 59 ft, range held 69 of 100 |

Why two marks failed while the phone-alone mark passed. This was worked out after grading and
changes no grade. The first mark takes the middle of the time differences between the two
receivers, which is right only if lateness is the one thing that differs between them. A late
stamp shifts a place by seconds times speed; a receiver that hears better to the front or to
the back shifts it by the same distance at every speed. Fitting the shift in feet against
speed separates the two:

| Measurement | Lateness | Fixed offset |
|---|---|---|
| Morning, phone against router | 3.3 s (2.7 to 3.7) | 1 ft |
| Afternoon, phone against router | 2.3 s (2.0 to 2.6) | 36 ft before the router's peak |
| Morning, phone alone, both directions | 3.7 s (3.0 to 3.9) | 10 ft before |
| Afternoon, phone alone, both directions | 3.1 s (2.7 to 3.7) | 12 ft before |

So the lateness is real and near three seconds on all four measurements, but it is not known
to better than about half a second either way, which is 45 ft at 60 mph. And in the afternoon
a fixed offset of some 36 ft stood between phone and router that was not there in the morning.
Most passes on the way out were slow, and at 10 mph a 36 ft offset looks like two and a half
seconds, which is what pulled the first mark's figure down to 1.30 s.

The cause of that offset is not established. Checked and ruled out: the router's log format
and look timing (the same on every power-up), the cable-tie code (the same in both versions,
and the ties lie on a line within 4 ms), the phone's two clocks (the one the tie reads and the
one the recording uses agree within 0.02 s), the phone's scan pattern (the same rate on both
days, and one stamp per batch of results), and band and channel (about the same lateness on
every group of channels). Left open: where the two receivers sat in the car that afternoon.
The 3.0 s correction stays. Tying the clocks from shared passes without a laptop is not good
enough as it stands; it would need the offset fitted along with the shift.

### 55. The phone's Wi-Fi time stamps run three seconds late

- **What:** The placing engine (idea 51) puts a source where the car was when it heard the
  source most strongly, so it needs the time of each hearing. The phone gives every result of
  one Wi-Fi scan the same time, and that time is about three seconds after the radio heard
  it. At 30 mph that is 130 ft of road. The error leans the way the car is driving, so the
  engine put every router past its true place.
- **Where from:** The drive of 25 December 2026, the first that passed the same networks in
  both directions (2.8 miles of the way home ran on the roads of the way out). Nobody was
  looking for it: the two directions simply disagreed about where each network was.
- **Fate:** Found, measured, checked on a second day, and corrected in the developer's pin
  board (`SourcePinBoard.Config.wifiStampLateMs`, 3,000 ms, with a unit test). The corrected
  build was made on 25 December 2026 and needs the owner's yes to go on the phone. The engine
  itself is unchanged: it still takes the true time of a hearing, and the board takes the
  three seconds off before handing a Wi-Fi hearing over. Bluetooth is handed over as it comes.
- **Why it hid:** every earlier check compared laps driven in the same direction (24
  December). All of them were late alike, so they agreed with each other.

What was measured (in feet, as the owner reads them; 480 networks placed on both legs, in
opposite directions):

| Question | Result |
|---|---|
| How far apart do the two directions put one network, as recorded? | 294 ft in the middle case, 419 ft in 8 of 10 |
| Is it a lean or a scatter? | A lean: in 459 of 480 the way-home place lies further along the way home |
| Does it grow with speed? | Yes: 161 ft at 4 to 20 mph, 193 ft at 20 to 29, 321 ft at 29 to 38, 381 ft above 38. So it is a time, not a distance |
| Does it differ between bands? | No: 281 to 315 ft in five groups of channels across both bands |
| What do the stamps look like? | Inside one delivery of results every stamp is the same, a quarter of a second before delivery; deliveries come 3.4 s apart |
| Control: Bluetooth, which carries its own times | 171 devices: 52 ft; the 82 with three or more readings on both legs: 16 ft |
| Which correction removes the lean? | 2.5 s leaves +50 ft, 3.0 s leaves +3 ft, 3.5 s leaves -47 ft |
| How far apart after 3.0 s? | 78 ft in the middle case, 168 ft in 8 of 10, 240 ft in 9 of 10. Tried on two random halves of the networks: 72 ft and 63 ft |
| A second day: the evening drive of 23 December, 21 miles, about 210 such pairs | 252 ft as recorded; 2.5 s leaves +38 ft, 3.0 s leaves -9 ft, 3.5 s leaves -55 ft |

What it does to the engine. Taking the midpoint of a network's two corrected places as its
true place (the lean flips with the direction of travel, so it cancels there), every pass of
both legs was run through the engine again, 911 passes:

| | As the engine stood on the day | With the three seconds taken off |
|---|---|---|
| Live pin, once a second: the stated range held the place | 23 seconds in 100 | 84 in 100 |
| Live pin off by, in the middle case | 166 ft | 48 ft |
| After the pass: the stated range held the place | 27 passes in 100 | 86 in 100 |
| After the pass: place off by | 147 ft in the middle case, 248 ft in 9 of 10 | 39 ft, 132 ft in 9 of 10 |
| The second pass lands within 197 ft of the first (the engine's "same place") | 116 of 480 | 390 of 456 |

The range table of idea 51 promised 8 in 10. With the correction it keeps that promise on a
drive it was not measured on; without it, it did not.

What this cannot show. The midpoint flatters each pass a little, because each pass is half of
its own truth. Most of these networks gave the phone one reading per pass. Three seconds is
the middle value: a single hearing can fall anywhere in a scan, so one reading stays uncertain
by a second or two (at 30 mph, 45 to 90 ft). The cause inside the phone is not known, and the
figure may change with how often the app scans; it was the same on the two days measured. The
router's log of the same drive (idea 54) can measure it reading by reading.

**What this means for the transmitter test.** It has not been driven, and the owner is not
asked to drive it now; the owner has said to ask for a test in person only when it is
necessary. Its three marks for the roadside spot ask how far the engine's place is from the
truth, whether the stated range holds, and whether a second pass says "same place". The
two-direction drive answers the same three questions on several hundred networks instead of
one transmitter: as the engine stood it would have failed all three, for the reason above;
corrected, the figures are in the table. Those figures are not a grade of the written marks,
which need a transmitter at a surveyed place and stay as written. The mark for the spot back
from the road (idea 52) asks for the length of road over which a source is heard near its
strongest. The phone cannot see that at driving speed: of 809 passes of strong networks on
this drive, 628 gave it a single reading within 6 dB of the strongest. Only a faster listener
can, so that spot waits for the router's log. A transmitter at a known place becomes necessary
again once there is a way to read distance off the road, or side, that wants checking.
Added the same afternoon: the router's log gives the truth along the road for every pass
both heard (idea 54, "The router as the measure of truth along the road"), which is what the
roadside spot was for.

One real vehicle router, seen by the owner (25 December 2026). On the way home the app spoke
an alert for a source that matched its vehicle-router rule, and the owner saw what carried
it: a public bus. It drove ahead of the car along a straight road, stopped or crept at a
junction waiting to go straight on, and the owner passed it down the turn lane on its right,
about 20 ft away, and turned right. It is the first rule-matched source in any recording
whose place is known, and the first known source that was moving.

How this was reached, with two wrong readings on the way.

1. From the phone alone (nine readings), with a point on the map that the owner gave for a
   maintenance truck seen at the same junction and said to doubt: the engine came out 380 ft
   short. The point was the wrong vehicle.
2. From the router (149 readings): a standing source that explains the levels around the pass
   has to be within about 25 ft of the car's path, on its left, where the turn began (fit to
   4.4 dB, against 9 dB for the map point). Shown that place, the owner said a bus had been
   exactly there. This part holds.
3. The bus was then taken to have stood there for the whole approach, and three things were
   reported from that: heard from 3,300 ft, the app's distance figure six to seven times too
   small, and the engine's live pin wrong for a source heard from far. All three were wrong.
   The owner said the bus had been in front of the car, and the levels say the same once the
   assumption is dropped.

| What | Figure |
|---|---|
| Fall-off with distance, measured after the pass, bus standing, car driving away in view of it | 21 dB for each tenfold of distance (open air is 20): -52 at 25 ft, -71 at 200 ft |
| Level on the approach | -82 to -78 for 70 seconds, a change of 3.5 dB, while the car covered 1,740 ft at 26 mph straight towards the place of the pass |
| A bus standing at that place would have | Risen by 11 dB over that stretch, and started 12 dB weaker than it was |
| So the bus was | Travelling ahead and being caught up slowly: 650 closing to 440 ft by its own fall-off, or 270 closing to 180 ft if the back of the bus costs 8 dB, which the last 100 ft suggest |
| The owner's memory, asked afterwards | Caught up with the bus after turning onto the road; it was directly in front on the way to the junction, and right behind it about five seconds before passing. That favours the near figures or nearer |
| First heard | 88 seconds before the pass, 350 to 850 ft ahead |
| The app's own distance figure | 277 ft falling to 181 ft over that time: inside the range above. It lagged at the end: 233 ft one second before the pass, with the bus 20 to 40 ft away |
| The engine's finished place | 17 to 80 ft from where the car passed the bus, whichever way it was fed; the stated range held |
| The engine's live pin on the approach | A place on the road behind the car. It means nothing: the engine takes every source to be standing |

What it shows.

- **A source can travel with the car, and the mark is plain:** the level stays put while the
  car covers ground. A standing source cannot do that on a road that leads to it. Of 265
  other sources that came as strong as the bus, three were heard at all from 1,000 ft or
  more before their place. Tried as a test (level within 8 dB over a stretch of travel, car
  above 10 mph): on the phone the bus's box held it over 2,010 ft; of 243 boxes with five or
  more readings on both legs, two held it over 1,500 ft and were ever as strong as -70, the
  bus and one not identified. On the router (within 10 dB) the bus held it over 2,270 ft;
  seven of 1,278 networks pass the same test, two of them the bus's. The others were not
  looked into; devices in the owner's own car and other cars in the same traffic do travel
  with the car and would pass. For such a source the engine should say "travelling with
  you, about so far" and show no pin. Not built: one known example. Ideas 6 and 40 waited
  for a known moving source, and this is the first.
- **Ahead or behind is not in the level.** A bus the same distance behind would have looked
  the same until the pass.
- **Nor is the distance, closer than a factor of about three.** The bus's own body hid its
  router from a car behind it: the level rose 10 dB in one second as the car drew out from
  behind it into the next lane, where the 20 ft travelled account for 4. A level read off
  the side of a vehicle and one read off its back differ by 8 dB or more, which is two and a
  half times in distance, and one receiver cannot say which side faces the car. The owner's
  memory put the bus nearer than the levels alone would.
- **The box sent two networks.** The one the rule matched has a hidden name and a password.
  A second, from the same box (same address apart from the first byte), is open and has a
  name of the passenger kind. The phone heard the second 15 times against 9. The engine's
  box key joins addresses that differ in the last digit only, so it worked from 9 readings
  where it could have had 24.
- **The app spoke for a bus.** The second network is a way to tell: idea 57.
- **Before saying a source was heard from far, measure its level against its own fall-off.**
  A level that does not rise while the car closes in means the source is moving too. This
  is the mirror of an earlier lesson (before saying a source moved, check how far apart a
  standing source is heard on that road).

### 56. Side of the road from the two directions of travel

- **What:** A car keeps to its own side of the road. Driving one way, a source on the right is
  a road's width nearer than when driving the other way. So of two passes in opposite
  directions, the one with the stronger peak has the source on its right, and the size of the
  difference says roughly how far off the road it is: about 10 dB for a source 30 ft from the
  middle of the road, 3 dB at 100 ft, under 1 dB at 300 ft.
- **Where from:** The two-direction drive of 25 December 2026: the two legs' places lie 28 ft
  apart sideways, which is the width between the lanes driven.
- **Fate:** Set aside, not tested. It needs a second pass in the other direction, so it says
  nothing about a source met once, which is the case the app warns about. And the phone gets
  one reading per pass at an unknown point of the rise and fall, while its level wanders by 5
  dB standing still (idea 54, the desk check); the differences above are smaller than that
  except right at the roadside.
- **Bring back:** With the router as the listener (several readings a second, level steady to
  2 dB) on a road driven both ways. The drive of 25 December had the router on one leg only.

### 57. What kind of vehicle: a second network from the same box
- **What:** When a rule-matched vehicle router is heard, look in the same scans for another network from the same box (the same address apart from the first byte or the last digit). If that one is open, or carries a name of the passenger kind (a generic word such as wifi, ride, bus, transit, guest, free, public, passenger), the vehicle offers Wi-Fi to the public: a bus or similar, not a patrol vehicle. The app could then show what it is and stay silent.
- **From:** The bus of 25 December 2026, which the app spoke an alert for.
- **Fate:** One example, known only because the owner saw the bus. On that drive nine routers matched a vehicle-router rule over both legs; only the bus had such a second network. Two fixed boxes had other radios of the same box, all with ordinary names. Built the same afternoon as a label on the test panel only ("likely a bus"); which alerts speak is unchanged, because that is the owner's decision and one example is not a rule.
- **Limits:** It sorts by kind only. Nothing is remembered about any one vehicle.
- **Bring back:** A drive through a city, where buses are many: count the rule-matched routers with and without such a network, and check against what the owner saw.

### 58. A map across the road: side and distance off it, as guesses
- **What:** The test panel draws a map to scale, 500 ft behind the car to 300 ft ahead and about 150 ft to each side. Along the road a source sits where the engine measured it. Across the road it sits where a guess puts it. With six or more hearings of a pass, every place on a grid is tried for how well "the level falls with distance" explains the levels (SideGuess); the best place gives the distance off the road, and the side counts only when three quarters of the places that fit about as well lie on it. With fewer hearings the distance is read off the strongest level and the side is unknown. A committed side is one filled dot; an unknown side is two rings mirrored across the road.
- **From:** The owner, 25 December 2026: draw it anyway, the build is experimental, and a passenger can watch it and say where it is wrong. The method is the one that placed the bus.
- **Fate:** Built and on the owner's phone the same afternoon, before a drive to a city and back. Run on that morning's two recordings as the app runs it: a side was committed on none of 46 passes along straight road, where it cannot be known, and on 13 of 46 where the path bent. The guessed distance off the road was 70 to 90 ft in the middle case with six or more hearings and 130 to 190 ft read off the strongest level. Nothing here has been checked against a true place: only the bus's side is known, and the bus was moving.
- **Also in the same build:** the label "WITH YOU?" for a source whose level holds over 1,000 ft of driving; the label "likely a bus" (idea 57); and the box key now joins networks that differ in the first byte as well as the last digit, which on the 700 passes with a true place made the pins better (off by 47 ft in the middle case and 147 ft in 9 of 10, range held in 78 of 100; counted singly 51 ft, 185 ft and 73).
- **Made the main element the same afternoon, at the owner's ask:** in the experimental build the map stands where the circle stood on the main screen, heading-up (the car's arrow points up, left is left), with 800 ft of road top to bottom and about 270 ft to each side. Beside it, the nearest alert in three short lines: how far ahead or behind, which side, how far off the road. An alert that is showing but has too few hearings to be placed is a broken ring round the car and the words "no place yet". A long press on the map's title shows made-up sources for half a minute, to check every symbol at a standstill; nothing made up reaches the engine or the recording. The circle is still what the ordinary build shows. What the circle showed and the map does not: an alert that has no address to place, such as an aircraft or a report from other drivers, now appears only in the banner and the list.
- **Bring back:** The owner's notes of where the map was wrong, and the second receiver's logs for the true place along the road. A true side needs something else: a known source beside a bend, or the two-direction method of idea 56.
- **Graded against the owner's notes (25 December 2026):** The owner watched the map on the way out and wrote six notes, each with the side a source was on. The way out had 18 alerts. The map committed to a side on none of them. It showed one lean, to the left, for a source that was most likely on the right; that lean came from a 51-to-49 split of the fits, which is no evidence and should not be drawn as a lean. The "with you" and bus labels never showed. A distance off the road was drawn for every alert, from the phone's strongest level alone, and was too far: for a bus the car passed within a lane or two it said 272 ft. Note by note, with what the router's log adds:

| The owner saw | The map drew | The router's log adds |
|---|---|---|
| A patrol car overtaking on the left on a motorway | Behind the car and falling away, no side, then a jump of 1,950 ft. No "with you" label: the phone heard it 3 times and the label needs 5 | Heard 87 times over two miles of driving, its level rising for 100 seconds to its strongest at the moment the owner saw it pass |
| Something unseen on a bridge, probably oncoming | A Bluetooth source for 8 seconds, no side | Nothing: the router does not hear Bluetooth |
| A bus standing on the right at a junction | Four fleet routers in 90 seconds: no side for three, the wrong lean for one. The phone heard them 1, 8, 4 and 3 times | Heard 81, 70, 120 and 74 times. One held its level while the car stood at the light and was then passed at a very strong level as the car pulled away, which is the owner's account of the bus; fed these readings, the side fit commits to the right for it. Two of the others changed level by 20 dB or more while the car stood, so they were moving |
| A bus crossing in front and passing on the left while the car crawled | No alert | No radio of the alerting family was in the air for those five minutes on either receiver. The silence was right |
| A patrol car on the left | Three alerts, no side. The phone heard them 2, 9 and 1 times | Two lean left at 58 and 53 of 100 fits, which commits to nothing |
| Three standing in one junction, the nearest on the left | Seven alerts, no side. The phone heard them 1 to 7 times | The strongest leans left at 56 of 100 fits; two others commit to the right, which the note does not cover |

### 59. The phone hears a close source once; a listener that never looks away hears it eighteen times
- **What:** A count, per pass, of how many readings each receiver gets of a source the car drives close by, and what the map's engine can do with each.
- **From:** Grading idea 58 against the owner's notes, 25 December 2026: the map had almost nothing to draw, and the router's log of the same seconds was full.
- **Result:** On the way out there were 1,039 close passes (the router's strongest reading at -65 or better, car moving). Readings per pass: the router 18 in the middle case, the phone 1. The phone heard the network at all in 66 of 100 close passes. Its strongest reading was 15 to 17 dB under the router's strongest, although at the same moment the two differ by only 8 or 9 dB: the rest is the phone not looking at the moment the source is closest. The morning drive gives the same figures, so this is how a phone scans (one short look at each channel every 3.3 seconds) and not where it sat. Six or more readings of a pass, which the side fit needs: the router on all 1,039, the phone on 45.
- **The side fit fed by each,** on 520 of those passes drawn at random. Straight passes (248), where the side cannot be known: fed the router's readings it commits on none, as it must; fed the phone's it makes no guess at all. Bent passes (173): the router's readings give a committed side on 49, the phone's on 3. Where the first commits and the second says anything, they name the same side 7 times of 7.
- **What it means:** The engine is not the limit; the phone's hearing is. Place along the road, side, distance off the road, "travels with you" and "is moving" all come out when the engine gets 10 to 100 readings of a pass, and next to nothing comes out of one. Two ways on: a listener in the car that feeds the phone, which the router did here as a logger only; or more readings out of the phone itself, for which no way is known (a scan is one look per channel).
- **Fate:** Measured. Not built: a live feed from the listener to the phone. Not yet done: a replay of the drive with the engine fed the router's readings, graded on place, side and labels.
- **What the replay has to show (written 25 December 2026, before it was run).** The drive is run again through the app's own map code, once fed what the phone heard (to check the replay itself) and once fed what the router heard. Already seen before these marks were written, so not marked: the side fit on the six noted moments and on 520 passes of the way out. Not yet seen: anything below.

| Question | Pass mark | My guess beforehand |
|---|---|---|
| Is the replay faithful? | Fed the phone's own hearings and alerts, it gives the rows the phone recorded: the place along the road within 10 ft on 95 of 100 rows. If this fails, nothing below is read until it is fixed | Passes |
| Place along the road, with no second receiver as the judge | Networks the router-fed engine places on both legs: the two places within 50 ft of each other in the middle case (the phone: 68 ft) and within 200 ft in 9 of 10; a lean of 15 ft or less per leg | About 40 ft; the lean fails at about 25 ft past the source, if the 36 ft offset of the afternoon sits in the router |
| Side of the road | Networks for which the router-fed fit names a side on both legs: the two sides are opposite, as they must be for a source that stands, in 80 of 100 or more. Fewer than 30 such networks: not counted. Chance gives 50 | 85 to 90 |
| Travelling with the car | The patrol car that overtook carries the "with you" label on at least half of the seconds the replayed map shows it. The bus that stood never carries it | Passes |

Written down, not marked: how many alert sources the app's rules find in the router's log against the number the phone alerted on; how often an alert row gets a side; how far off the road the two legs put the same network; the six noted moments drawn both ways. The alerts of the router-fed replay are simplified: an alert is up from the first hearing that matches a rule until 20 seconds after the last, with none of the app's other conditions.

**The replay, graded (25 December 2026, night).** The marks stand as written above.

| Question | Result |
|---|---|
| Is the replay faithful? | **Passed.** All 580 rows the phone recorded come out identical in every field. It first came out at 94.5 of 100; the cause was the feed's order, not the engine: a position fix carries its own time, which is up to a tenth of a second before the app receives it, so a feed sorted by time fed fixes to the engine before updates that in the car ran first. Fed in the recording's written order, it is exact |
| Place along the road | **Failed, badly.** 4,178 networks placed on both legs: the two places 235 ft apart in the middle case (mark: 50), 9 of 10 within 602 ft (mark: 200), a lean of 112 ft forward per leg (mark: 15). My guess of about 40 ft was far too kind |
| Side of the road | **Not counted.** The fit named a side on both legs for 13 networks only (11 of them on opposite sides, as they must be); 30 were needed. Where it only leaned, without naming a side, the two legs agreed no better than chance: 374 of 643 |
| Travelling with the car | **Failed.** The patrol car that overtook carried the label on 267 of its 365 seconds, which passes its half. But the bus that stood at the light carried it on 90 of its 108 seconds |

**Corrected on 26 December 2026: point 2 below is wrong, and with it the "20 ft" at the end.** The first drive on
the live feed, where the phone ties the two clocks itself, shows that the router's readings need no time
correction (idea 61, "The first drive, graded"). The 0.9 s was the lag of the laptop's tie of the two clocks on
this one drive. I had ruled the tie out by comparing it with plain reads of both clocks, but those went through
the same laptop and carried the same lag. For this drive's data, taking the readings 0.9 s earlier was still the
right repair, so the replay figures stand as figures; what does not stand is the cause, the engine setting built
on it, and the accuracy claimed from a correction fitted on the same data it was judged on. Points 1 and 3 stand.

**Why the place mark failed: three things, found by taking the lean apart by speed.** A lean that grows with speed is
a time error; one that is the same at every speed is a matter of hearing.

1. **Half a second was my own measuring.** The script that turns a place on the road into a map point took the next
   position fix, not the point between two fixes. That adds half a second of driving to every lean it has ever
   reported, the phone's included: the phone's stamps are about 2.6 s late by this check, not 3.1, and the app's
   correction of 3.0 s is a little too much. Left as it is until a second both-way drive says the same.
2. **The router's readings lie 0.9 s late against the phone's position fixes.** With the measuring put right, strong
   networks whose whole rise and fall was heard still leaned forward by 0.7 to 1.0 s of driving at every speed, alike
   on both radios. Placed 0.9 s earlier, 393 such networks come out 36 ft apart in the middle case and within 138 ft
   in 9 of 10, with a lean of 3 ft; 0.6 s leaves a lean and 1.2 s leans the other way. Ruled out as the cause: the
   tie between the clocks (it agrees with plain reads of both clocks to a few tenths of a second), old readings
   repeated by the router (a level repeats from one look to the next in 30 of 100 cases, as fresh measurements do),
   and a level smoothed over time (a pass is as wide on the road at 60 mph as at 16: 92 ft against 77). Not known:
   whether the lag is in the router's readings or in the position fixes; for the map it is the same.
3. **Weak, far networks are heard better behind the car than ahead**, which puts them forward of where they are
   however well the clocks agree: with every network counted, 0.9 s still leaves 99 ft between the two places.

**A test of where the 0.9 s comes from, fixed before looking (the same night).** The phone's Bluetooth hearings
carry their own exact time and never went through the router. If standing Bluetooth sources seen from both
directions lean forward by 0.6 s of driving or more, the lag is in the position fixes, and every hearing lies that
much late, the phone's own included. If by 0.3 s or less, the lag is the router's. In between, with fewer than 30
such sources, or with too little spread of speeds to fit a line: undecided. My guess: too few sources, because most
Bluetooth devices change their address within minutes; if it can be decided, the position fixes.

*Result: undecided by the rule, 21 sources where 30 were needed.* Of 1,254 Bluetooth sources with a pass on the
way out and 869 on the way back, 41 kept their address, and 21 of those were seen from opposite directions on one
road. What there is points away from the position fixes: those 21 lean 11 ft backward, not forward (fitted: 0.56 s
early, between 1.07 s early and 0.03 s late in 9 of 10 tries), and their two places lie 27 ft apart in the middle
case. A backward lean is what a phone that hears better ahead than behind would give (idea 62). So my second guess
looks wrong, and the lag is more likely the router's own or the laptop's tie of the two clocks. The first drive on
the live feed can tell those two apart, because there the phone ties the clocks itself (idea 61, last note).

So, with a listener in the car and a source that is passed closely, the place along the road is good to about 20 ft
either way in the middle case, judged by nothing but the same network seen from the two directions. The phone alone:
about 40 ft, on the few networks it hears twice. This is fitted and judged on the same drive, so it is a
measurement to be confirmed, not yet a result.

**Why the "with you" mark failed.** A listener hears a standing source from far off, at a level that hardly changes
for a long stretch of road. Fed the router's readings, the rule (level within 8 dB over 1,000 ft of road) labelled
186 of the 6,337 boxes heard on the way out, nearly all of them on fast roads, and the bus, whose level stayed weak
and flat for 1,250 ft of approach and then rose 40 dB in the last 200 ft. Level alone cannot tell a traveller from
a far standing source: the patrol car that followed was as weak as they are. What differs is how long it lasts, and
what happens next. The rule for a listener's hearings is now a mile of steady level, and the label is taken back
when the level then rises 12 dB above it, because that is a pass. Replayed: on the way out only the patrol car
carries the label (on 83 of its 365 seconds: it needs its mile first, and loses the label while it overtakes), the
bus never; on the way back nothing does, where five sources did before. The rule was changed after seeing this
drive, so this is not a test of it. The phone-fed map is unchanged: all 580 recorded rows still come out identical.

Also written down: the app's rules find 33 alert sources in the router's hearings of the way out, where the phone
alerted on 18. A gap in my own analysis, found the same night: the router writes the channel of a wide 5 GHz
network with its width after it, and my scripts skipped such lines, so the counts above in this idea and the first
replay lack those networks (one reading in five). The second replay and the place figures under point 2 have them.

### 60. Moving or standing, and which way, from a dense log
- **What:** Two readings of a source's motion that need many readings per minute. First, while the car stands, a standing source holds its level and a moving one does not. Second, a source that stays in range far longer than a roadside source could is travelling the same way as the car, and a slow rise in its level says the gap is closing.
- **From:** The router's log of the stretches the owner wrote notes about, 25 December 2026.
- **Result:** At a red light the standing bus held within 4 dB on 45 readings, while two fleet routers in the same stop moved through 20 dB or more. On five minutes of crawling traffic, 57 of 513 strong sources swung 15 dB or more while the car moved under 5 mph. The overtaking patrol car was in range for two miles at 60 to 70 mph, where a roadside source is in range for a few hundred feet.
- **Fate:** Observed on the router's log, on a handful of cases with an eyewitness. The phone alone has too few readings for either, except when it stands for a long time. No pass mark was written beforehand, so this is a lead and not a result.

### 61. The listening router feeds the phone's map live, over a cable, with no laptop

**Status: built and installed in the experimental build on 25 December 2026 (night); passed at the desk; not yet driven.**

Idea 59 showed that the map is limited by how seldom the phone hears a source, and that a spare router that only
listens hears the same source about eighteen times as often. Until now its readings reached the map only afterwards,
through a laptop. Now the router sends each reading down a network cable to the phone as it happens, the phone's map
engine is fed from it, and no laptop is in the car.

- **The router's side** is a small program that hands every new line of its log to whoever is connected on the cable,
  and states its own clock about once a second. It sends nothing over the air: both radios still only listen.
- **The phone's side** (`ListenerFeed`, pure Kotlin with tests, and `ListenerLink`) reads those lines over a wired
  network adapter only. It ties the two clocks from the router's clock lines: a line can arrive late but never early,
  so the smallest difference of the last half minute is the true one. A reading is placed at the middle of its
  channel's share of the look, as in the analysis. Eight decibels (2.4 GHz) or five (5 GHz) are taken off, because the
  router reads that much stronger than a phone and the map's tables were measured on a phone.
- **While the link is live** the map takes its Wi-Fi hearings from the router and none from the phone's own scans
  (Bluetooth still comes from the phone). If the link is silent for five seconds the phone's own hearings feed the
  map again. The first build, the one driven on 25 December, corrected nothing for a late stamp; the replay graded
  the same night (idea 59) showed the router's readings lie 0.9 s late, and the engine now places them that much
  earlier. That change is on the branch and not yet on the phone.
- **The app's rules are applied to the router's hearings too.** A match is shown on the map as a row of its own,
  marked "(router)". It makes no sound, and the app's own alerts are unchanged.
- **Every reading goes into the recording** (lines of kind RTR, with LSN for the state of the link and LAL for a
  row the rules raised), so a drive can be graded without a second log.

At the desk the phone took about 76 readings a second from the router, each about a third of a second old (2.4 GHz)
to two thirds (5 GHz), with none dropped. One gap of about twenty seconds was seen in which the router could not be
reached at all; its cause was not found, and the link came back by itself.

**Not known yet:** whether the phone accepts the wired adapter in the car; how the map behaves on the road with
twenty times the hearings; how often the link drops.

**What the first drive has to show (written 25 December 2026 at night, while the car was out and before any of its
data was seen).** Everything is graded from the phone's own recording of that drive.

| Question | Pass mark | My guess beforehand |
|---|---|---|
| Does the link hold? | From the first moment it is live to the end of the drive, the router's readings arrive in at least 95 of 100 seconds | Passes, with one to three short gaps |
| Does the phone keep up with twenty times the hearings? | The map's once-a-second update is on time (no more than 1.5 s after the one before) for 99 of 100 updates, and the position fixes keep coming once a second | Passes |
| Enough readings | While the car moves, at least 40 readings a second from the router in the middle minute | 60 to 80 |
| Are the two clocks tied rightly? Networks heard by both the phone and the router, the shift between their strongest moments fitted against speed, as on the earlier drives | The phone's stamps come out 2.7 to 3.7 s late and the fixed offset within 15 ft. This afternoon, with the clocks tied through a laptop, the same fit gave 2.3 to 2.45 s and an unexplained 36 ft; if the live tie gives about 3.3 s and no offset, the laptop's tie was the odd one. Fewer than 300 shared passes: not counted | 3.0 to 3.4 s, offset under 15 ft |
| Place along the road, if the route has stretches driven both ways | Networks the router-fed engine places in both directions: a lean of 15 ft or less per direction. Fewer than 50 such networks: not counted | Not enough both-way road to count |

**Added the same night, still before any of that drive's data was seen.** Grading this afternoon's replay (idea 59)
showed that the router's readings lie about 0.9 s late against the phone's position fixes, and the build that is out
on this drive corrects nothing. So two more guesses are written down now. On the both-way mark, the map as it ran
(no correction) will lean forward by 0.9 s of driving, 40 ft at 30 mph and 80 ft at 60 mph, and fail; the same
readings placed 0.9 s earlier will pass it. And on the clock mark, the phone's stamps will come out about 1.7 s later
than the router's, not 2.7 to 3.7 s, because that fit measures the phone against the router, and both are late: the
phone by about 2.6 s and the router by about 0.9 s. If so, the clock mark as written fails, and the tie itself is
not at fault. Both numbers come from this afternoon's drive, so tonight's drive is their first test on new data.

Written down, not marked, because nobody is noting what is really there: how many alert sources the rules raise from
the router's hearings against the phone's own alerts (guess: one and a half to three times as many); on what share
of their seconds such a row has a place, a side, or the "with you" label. One thing is expected to look wrong on
the screen, found on this afternoon's replay while the car was out: the "with you" label fires for ordinary
standing sources heard from far away (see idea 59, graded below), so the map's count of sources "with you" will
be well above the true number, most of all on fast roads.

**One more note before the data, after trying the grader on a stand-in made of this afternoon's drive.** There the
clock mark's fit gives 2.57 s and an offset of 39 ft, and the phone's strongest moment comes 1.20 s after the
router's in the middle case. So the "about 1.7 s" above was loosely derived, and the fair test is this: if the live
feed gives about the same two numbers as this afternoon, the 0.9 s lag is real and the laptop's tie was not at
fault; if both come out about 0.9 s larger, the laptop's tie was late and the live feed needs no correction.

**After the first look at the first drive (26 December 2026): how the time correction for the live feed is to be
set, fixed before the fit is made.** As the map ran, with no correction, places lean backward by 15 to 20 ft, not
forward by 0.9 s of driving; taking the readings 0.9 s earlier makes it far worse. So the 0.9 s is out. What is
left is set like this: a line is fitted through lean against speed for the networks seen from both directions on
the evening's drive; its slope is the correction in seconds and what remains at a standstill is a matter of
hearing, not of time. The slope, rounded to a tenth of a second, becomes the correction if it lies between half a
second early and half a second late; outside that, something else is wrong and nothing is corrected. It is then
judged on the late-night drive, which had no part in the fit: with it the lean there must be 15 ft or less, for
all networks and for strong ones heard through their whole rise and fall. My guess: readings stamped 0.2 s early,
5 ft left at a standstill, and the late-night drive passes.

**The first drive, graded (26 December 2026).** Two drives in one night on the first build: an evening one of 85
miles in two and three-quarter hours, and a late one of 66 miles in an hour and a half; 630,000 router readings
in all. The marks are graded on the evening drive, as written, with the late drive beside each.

| Question | Result |
|---|---|
| Does the link hold? | **Failed as written:** readings in 79 of 100 seconds (late drive: 68). The link itself was not at fault. The count starts at the desk test, so it holds the five minutes of carrying the router to the car; it holds the last 27 minutes, when the phone's battery had run down to 5% and the hub came out for a charger; and on the late drive it holds 23 minutes in which the app was not running (below). Every other gap, 6 to 20 s long, lies on fast road where the phone's own radio heard nothing either: empty road. My guess (passes, one to three short gaps) was wrong on the count |
| Does the phone keep up? | **Passed.** 99.4 of 100 map updates on time (late: 99.8). A reading is written 0.46 s after it was heard in the middle case, 99 of 100 within 1.4 s |
| Enough readings? | **Passed.** 50 a second in the middle minute (my guess: 60 to 80). On the late drive, on emptier road, 20 |
| Are the clocks tied rightly? | **Passed.** The phone's stamps lie 3.08 s later than the router's, with 8 ft left at a standstill; 2,945 shared passes. Late drive: 3.65 s and 29 ft, which is outside the mark for the offset. My first guess (3.0 to 3.4 s) held; my second ("about 1.7 s") did not |
| Place along the road, both ways | **Failed by a hair, and the other way round from my guess.** 1,884 networks seen from both directions: a lean of 15.4 ft backward per direction (mark: 15), the two places 76 ft apart in the middle case. Strong ones heard through their whole rise and fall (108): 20 ft backward, 61 ft apart. Late drive: 21 and 29 ft backward, 78 and 72 ft apart |

Checked against the router's own log of each drive, copied off it afterwards: while the link was up the phone
received 443,970 of the 444,128 readings the router wrote down on the evening drive, and 162,890 of 163,009 on the
late one. The link loses nothing worth counting. The router kept listening through both holes, so its log has
what the phone missed, though for the 23 minutes without the app there are no position fixes to place it by.

Written down, not marked. The app's rules found 122 alert sources in the router's hearings on the evening drive,
where the phone alerted on 16 (late: 63 against 3). My guess was one and a half to three times as many; it is
about eight times. *(Corrected the same day by the outside audit below: most of these are fleet, fire and
ambulance routers that the app shows and never speaks; counted as the app itself would alert, it is three times.)*
Most are far off: the strongest level of such a source is -85 in the middle case, 17 of the 122
came close (-70 or better), and the phone itself never heard 110 of them. The label "with you" stood on 204
seconds of rows (late: 102) under the first build's rule; replayed under the rule of idea 59, on none. A side of
the road was named surely on none of the 2,543 router rows.

**What the drive overturned: the 0.9 s.** My second guess said the map would lean forward by 0.9 s of driving and
that taking the readings 0.9 s earlier would cure it. The opposite happened: as the map ran the lean is 15 ft
backward, and taken 0.9 s earlier it is 84 ft backward. So the lag found on the afternoon's replay belonged to the
laptop's tie of the clocks, and the correction, which sat in the engine for a few hours and was never on a phone,
is out again. Set by the rule written beforehand, the correction would be a tenth of a second the other way
(fitted: 0.09 s early, between 0.17 and 0.01 in 9 of 10 tries); judged on the late drive it brings the lean to
14 ft for all networks, which passes, and to 25 ft for the strong ones, which fails, so it is not adopted. The
late drive's own fit has the other sign. What is left on both drives is a backward lean of 10 to 30 ft at every
speed, which is not a time error; its cause is not known.

**What this says about the place along the road.** Seen from the two directions, a network's two places lie 76 ft
apart in the middle case on roads driven mostly at 60 mph and more, and 34 ft apart on the town part of the
evening (231 networks). So a place is good to about 35 ft either way on fast road and about 17 ft in town, with
nothing fitted on the data it is judged on. *(Too kind, as the outside audit below showed: halving the distance
is right only if all of it were lean. About 45 ft in the middle case, 30 ft under 45 mph and 60 ft over.)* The "20 ft" of idea 59 was town speed and a fitted correction.

**The app stopped five times, on this build and the one before it.** Each time the road map had been given no
room to draw in and its drawing code could not cope: it tried to keep a point inside an area of no size. Most
likely the notices above the map had taken the whole column on the sideways screen. Four times the app came back
by itself within seconds; the fifth time it stayed down for 23 minutes and 14 miles of driving, with no alerts of
any kind. Fixed: the map draws nothing while it has no room. This was a fault of the experimental map, not of
the link or the engine; the engine's replay of both drives runs through without a fault.

**A gap found in the earlier analysis while building this:** the router writes the channel of a wide 5 GHz network
with its width after it, and the analysis scripts skipped such lines. The counts of idea 59 and the replay's feeds
therefore lack the wide 5 GHz networks; the live feed reads them.

### 62. Ahead of the car: how far before reaching a source can the map say where it is?

**Status: measured the same night. All four marks failed. The level cannot say how far ahead a source is.**

- **What:** The map's place for a source is good once the car has passed it. A live map needs it before: "200 ft
  ahead", while there is still time to look. The phone alone cannot do this, with one reading per pass. A listener
  in the car gets a dozen readings on the approach, and the level climbs as the car closes in.
- **The method fixed beforehand.** A table read off one leg of the drive of 25 December and tried on the other. For
  every second a source is in range: the strongest level of the last 2 s (in steps of 3 dB), and whether that is at
  least 2 dB up, at least 2 dB down or neither against the 2 s before. For each such case the table holds where the
  sources of the first leg truly were at that moment, along the road, ahead or behind: the middle, and the band that
  holds 8 of 10. The truth is the place the whole pass gives afterwards, with the router's readings taken 0.9 s
  earlier. The table is made on the way out and judged on the way back, and not changed after the first look.

| Question | Pass mark | My guess beforehand |
|---|---|---|
| Is a source heard early enough at all? Sources passed closely (strongest level -70 or better, whole rise and fall heard, car at 10 mph or more) | 8 of 10 have been heard three times or more when the car is 200 ft short of them | 9 of 10 |
| The place at 200 ft short of the source | Within 100 ft of the truth in 2 of 3 cases, and the table's band holds the truth in 75 of 100 | Within 100 ft in about half: fails narrowly. The band holds in 80 |
| The place at 100 ft short | Within 60 ft in 2 of 3 cases | Passes |
| False alarms: sources that are never passed closely (strongest level under -75, ten readings or more) | The table puts no more than 1 in 10 of them within 150 ft ahead of the car at any moment | About 15 in 100: fails |

Written down, not marked: what the engine as it stands says at the same moments. My guess: at 200 ft short of the
source it puts it about 150 ft too near, at the car or behind it, because it averages over the road already driven.

**Graded (25 December 2026, late night).** The table was made of 4,685 passes of the way out and judged on 863
sources passed closely on the way back. It was not changed after the first look.

| Question | Result |
|---|---|
| Heard early enough? | **Failed.** At 200 ft short of the source, 50 of 100 had been heard three times or more (mark: 80). At 300 ft, 33; at 100 ft, 75. My guess of 9 in 10 was wrong |
| The place at 200 ft short | **Failed.** Within 100 ft of the truth in 1 case of 863. In the middle case the table puts the source 295 ft too near, that is, at the car. Its band held the truth in 74 of 100 |
| The place at 100 ft short | **Failed.** Within 60 ft in 7 cases of 863; 131 ft too near in the middle case |
| False alarms | **Failed.** 92 of 100 sources that were never passed closely were at some moment put within 150 ft ahead |

The engine as it stands, at the same moments: 255 ft too near at 200 ft short (my guess: 150), and its range held
the truth in 6 of 100.

**What the table itself says, and it is the finding.** Whatever the level and whether it is rising or steady, the
middle of where the source truly is lies within about 40 ft of the car, and the band that holds 8 of 10 is 250 to
500 ft wide. A source at -60 and rising: 3 ft behind in the middle case, between 122 ft behind and 91 ft ahead. The
reason is the shape of a pass: a source is heard strongly only while it is nearly beside the car (a pass is about
80 ft wide at 6 dB down), and at 200 ft short it is some 20 dB weaker, no stronger than a hundred others that will
never come close. So the level of one receiver, however often it listens, tells "near me now", not "200 ft ahead".
Only a falling level carries a direction: the source is then behind the car in about 9 cases of 10.

**What this means for the map.** For a source met for the first time, a listener in the car gives the place as the
car passes it, to about 20 ft, and not before. Before the pass the honest statement is "near, within about 250 ft,
not yet passed", and the map should say that, not a place. Ways to see ahead that this does not rule out, none of
them tried: a second listener at the other end of the car, since each end hears better on its own side; an
antenna that hears forward; and, for sources that stand, remembering the place from an earlier pass, so that the
next time it is drawn ahead from the position fix alone.

**Looked at afterwards, with no mark written first: do the two receivers hear the same way ahead and behind?** For
1,542 sources passed closely (2.4 GHz, both legs), the phone's level was set against the router's at the same
stretch of road. With the source ahead of the car the phone is 6 to 8 dB under the router; with the source 100 to
400 ft behind, 11 to 13 dB under. So the phone, at the windscreen, hears about 5 dB better forward than backward,
measured against the router. Counts say the same: beyond 100 ft the phone has 372 hearings ahead and 175 behind,
the router 10,846 ahead and 14,522 behind. It also explains the 39 ft by which the phone's places sit before the
router's in the clock check of idea 61. A difference of 5 dB is small against the scatter of single readings, so
this is a lead and not a method: two receivers at the two ends of a car do carry "ahead or behind".

### 63. An honest range while a source is still being approached

**Status: measured the same night and built into the engine. Two marks passed, one passed in part. Not yet on the phone.**

- **What:** Idea 62 showed that before a source is passed the map's range holds the true place in 6 cases of 100:
  it draws the source at the car with a short range when it is still 200 ft ahead. The place cannot be known then,
  but the range can be honest. For a listener's hearings, while the level of a source has not yet fallen from its
  top, the range is widened to where such sources truly were.
- **The method fixed beforehand.** At each second, only readings the phone would have by then count: a reading
  reaches the map about 1.3 s after it was heard (0.9 s late, 0.4 s on the way). "Not yet fallen" means the
  strongest level of the last 2 s of readings is less than 6 dB under the strongest of the pass so far. For such
  seconds, by the level of the last 2 s in steps of 6 dB: where the source truly was against the car, the band that
  holds 8 of 10 (way out). The engine's range is stretched to cover that band and never shortened; once the level
  has fallen it is the engine's own. Judged on the way back, all sources with ten readings or more.

| Question | Pass mark | My guess beforehand |
|---|---|---|
| Does the widened range hold the truth, at every second before the level has fallen? | 75 of 100 or more (the range as it stands is written down beside it) | 77; as it stands about 30 |
| For sources passed closely, at 200 ft and at 100 ft short of them | 70 of 100 at 200 ft, 80 of 100 at 100 ft | 70 and 85 |
| Is the range still of use? For a source at -65 or stronger (as the phone would hear it) | No longer than 400 ft in the middle case | About 350 ft |

Written down, not marked: how soon after the car has passed a source the level has fallen 6 dB, and how far the
engine's place is from the truth at that moment. My guess: 3 s after, and within 60 ft.

**Graded (25 December 2026, late night).** The table was read off 4,685 passes of the way out and judged on 4,008
passes of the way back, unchanged after the first look.

| Question | Result |
|---|---|
| Does the widened range hold the truth before the level has fallen? | **Passed.** 84 of 100 seconds (mark: 75). As it stood: 68, so my guess of 30 was far too low: most sources in range are never passed closely, and for those "at the car" is roughly right |
| Sources passed closely, at 200 ft and at 100 ft short | **Failed at 200 ft:** 27 of 100 (mark: 70; as it stood, 9). **Passed at 100 ft:** 92 of 100 (mark: 80; as it stood, 13). At 200 ft short the map has a row at all for 509 of the 863 sources, at 100 ft for 694 |
| Still of use? | **Passed.** At -65 or stronger the range is 238 ft long in the middle case (mark: 400) |

The band, by the level of the last two seconds as a phone would hear it (feet against the car; minus is behind):

| Level | The source is between |
|---|---|
| -53 or stronger | 93 ft behind and the car |
| -59 to -54 | 151 ft behind and 20 ft ahead |
| -71 to -60 | about 160 ft behind and 65 ft ahead |
| -77 to -72 | 167 ft behind and 134 ft ahead |
| -83 to -78 | 178 ft behind and 198 ft ahead |
| -84 or weaker | 80 ft behind and 212 ft ahead |

**What it says.** A strong level means the source is beside the car or already behind it, never ahead, because a
reading is 1.3 s old when it reaches the map, and at 60 mph the car drives 115 ft in that time. A weak level means
"within about 200 ft either way". After a close pass the map knows the level has fallen 5.3 s later in the middle
case (my guess: 3 s), and the place it then gives is 9 ft from the truth in the middle case and within 60 ft in 89
of 100. So the order of events for a source met for the first time, with a listener in the car: "near, somewhere
in this band" during the approach, honest but wide; a firm place about five seconds after passing it.

**Built:** `SourcePinBoard.approachBand` and two settings beside it; a row heard by a listening box has its range
stretched to the band until its level has fallen 6 dB from its top. The place itself and everything fed by the
phone's own hearings are unchanged. Checked by replaying the afternoon's drive: the phone-fed map still comes out
identical on all 580 recorded rows; on the router-fed map the range is longer on 1,652 of 3,222 rows that are
still coming up, shorter on none, and no other field moved. The share of the 1.3 s that is the 0.9 s lag might be recovered if the lag
turns out to be in the position fixes and not in the router; that is not known.

**To be made again from the first drive on the live feed (26 December 2026); fixed before it is made.** The table
above was read off the afternoon's drive on the belief that a reading is 1.3 s old when it reaches the map. The
first look at the live feed says otherwise: there the router's readings need no correction at all, so a reading
is about half a second old, and the 0.9 s belonged to the laptop's tie of the two clocks (idea 61). So the table
is made again from the recording itself: at each second only the readings already written by then count, and
the truth is the place the whole pass gives, with the times as the feed stamps them. Made from the second of the
evening's three recordings and judged on the other two and on the late-night drive. The same three marks. My
guess: the bands move forward by about 0.9 s of driving and get no wider; the widened range holds the truth in
about 84 of 100 seconds again; at 200 ft short of a source it still fails.

*Made again, 26 December 2026.* From 3,435 passes of one recording, judged on 10,830 passes of the three others.

| Question | Result |
|---|---|
| Does the widened range hold the truth before the level has fallen? | **Passed.** 89 of 100 seconds (mark: 75); as it stood, 52 |
| Sources passed closely (4,121), at 200 ft and at 100 ft short | **Passed both.** 82 of 100 at 200 ft (mark: 70; as it stood, 11) and 94 of 100 at 100 ft (mark: 80; as it stood, 15) |
| Still of use? | **Passed.** At -65 or stronger the range is 252 ft long in the middle case (mark: 400) |

| Level | The source is between |
|---|---|
| -60 or stronger | about 160 ft behind and 15 ft ahead |
| -71 to -66 | 154 ft behind and 91 ft ahead |
| -77 to -72 | 135 ft behind and 182 ft ahead |
| -83 to -78 | 133 ft behind and 207 ft ahead |
| -84 or weaker | 164 ft behind and 516 ft ahead |

My guesses: the range held in 89 of 100, not 84; at 200 ft short it now passes, where I said it would still
fail; and the bands did not simply move forward. A strong level still means "beside the car or behind it", but
for another reason than I gave: the strongest reading of the last two seconds is a second old on average, and
these drives were fast. A weak level reaches much further ahead than on the afternoon's drive, because on fast
road a source is first heard from further off. That is also why 200 ft short now passes. After a close pass the
map knows the level has fallen 4.1 s later in the middle case, and the place it then gives is 8 ft from the
truth in the middle case and within 60 ft in 93 of 100. *(These two figures, and the 82 and 94 of 100 above,
measure the map against a truth taken from the same pass. Against a truth it had no part in they are lower: see
the outside audit below.)* The engine now carries this table. A band that scales
with the car's speed would be shorter in town; not done.

### 64. Ahead or behind, from a receiver at each end of the car

- **Where it comes from:** Idea 62 failed on one point: a single receiver cannot say how far ahead a source is, or
  even whether it is ahead, because a level says "near" and not "where". Two leads pointed the same way: on the
  afternoon drive of 25 December the phone heard sources ahead about 5 dB better than the router did, and the
  outside audit found that advantage gone on the two night drives. Asked where the router sat, the owner
  answered (26 December 2026): on the afternoon drive it lay on the shelf under the rear window, behind the back
  seats of a small car; on the night drives it sat on the middle back seat of a larger car. So the afternoon
  drive was, unplanned, the arrangement this idea needs: one receiver at the front (the phone) and one at the
  very back, with the whole car and its passengers between the rear one and the road ahead.
- **What it would give:** for a source that is not standing, the one thing a level cannot: whether it is ahead of
  the car or behind it. A standing source gives that away by rising or falling. A vehicle that travels along does
  not, and that is the case that matters most.
- **Why it may be nothing:** the afternoon's clocks were tied by a laptop whose tie ran 0.9 s late (idea 61). A
  receiver whose readings are placed late looks weaker than it was for a source being approached and stronger
  for one being left behind, which is the same pattern. At 60 mph and 300 ft that is worth about 3 dB: as much
  as the lead itself. The night drives, where the lead vanished, were also the drives with the clocks tied
  rightly. So the test has to separate the car's body from the clock.

**How it is tested, fixed before any of it is computed (26 December 2026).** The data lay on disk when this was
written, and the average of about 5 dB is known from before; what is not known is whether it survives the clock
correction, whether it is there at low speed, and whether it is of use for one source. On the way out of the
afternoon drive: every network the router passed closely (strongest level -70 or better, heard through its rise
and its fall, the car at 10 mph or more), its place taken from the router's own pass. The router's readings are
taken 0.9 s earlier than the laptop's tie says and the phone's 3.0 s earlier than stamped. For every hearing by
the phone while such a source is 100 to 500 ft ahead of the car or 100 to 500 ft behind it along the road: the
phone's level minus the router's level of the same moment (the router's readings within three quarters of a
second, as a phone would hear them).

1. **Is it the car's body and not the clock?** The middle difference for sources ahead is at least 3 dB above
   the middle difference for sources behind, and it is still at least 3 dB when only hearings at under 25 mph
   are counted, where half a second of clock error is under 20 ft of road. Written down beside it: the same with
   the router's readings not moved, and with the phone's taken 2.5 s and 3.5 s earlier.
2. **Is it of use?** One cut on the difference, set on half of the sources, says "ahead" or "behind" rightly for
   at least 70 of 100 hearings of the other half. Written down, not marked: the same for a source with five or
   more hearings on one side, by their average.

Written down, not marked: the same measure on the evening drive of that night (router on the middle back seat
of the larger car, clocks tied by the phone); and the one moving source with a known course, the patrol car of
the owner's note that came up from behind and overtook: whether its difference is lower before it passed than
after.

My guesses: about 3 dB over all, about 2 dB under 25 mph, so the first mark fails narrowly; 60 to 65 of 100 for
single hearings, so the second fails; sources with five or more hearings, about 80 of 100; the evening drive
under 1 dB; the overtaking car lower before than after, by 3 dB or more.

**Graded (26 December 2026).** 1,242 sources passed closely on the way out; the phone heard them 546 times while
they were 100 to 500 ft off along the road, 396 times ahead and 150 times behind.

| Question | Result |
|---|---|
| Is it the car's body and not the clock? | **Passed.** For a source ahead the phone reads 0.5 dB under the router in the middle case, for a source behind 5.0 dB under: ahead is 4.5 dB higher. Under 25 mph it is 4.5 dB as well (302 and 72 hearings), at 25 to 45 mph 3.0, above 45 mph 4.0. With the router's readings not moved it is 6.5; with the phone's taken 2.5 s and 3.5 s earlier, 3.0 and 5.5. Never under 3 |
| Is it of use? | **Passed by the words of the mark and failed by my own grading script, which asked for 70 with ahead and behind weighed alike and printed "failed" (corrected 27 December 2026; first written here as "passed as written"). It did not hold on a later drive: see "A second outside audit" below.** Flattered by an uneven mix. A cut at -3.5 dB, set on 322 hearings, is right for 74 of 100 of the other 224. But it is right for 79 of 100 of the hearings ahead and 59 of 100 of those behind; with the two weighed alike, 69. Sources with five or more hearings on one side: three, all three right, which is too few to say anything |

Written down. The evening drive of the first night, router on the middle back seat of the larger car: ahead is
1.0 dB *lower* than behind (3.0 dB lower under 25 mph; 569 and 480 hearings). So there is no front advantage
there, and the effect belongs to where the rear receiver sits and to what stands between it and the road ahead,
as the owner's answer suggested. The overtaking patrol car: the router heard it 151 times over six and a half
minutes; the phone's Wi-Fi heard it three times with a router reading beside it, 14.5 dB under the router before
it passed (two hearings) and 11.0 dB under after (one). That is the direction guessed, and at three hearings it
is no evidence.

My guesses: I said the first mark would fail narrowly, with about 3 dB over all and 2 dB at low speed; it passed
with 4.5 and 4.5, so the clock was not the cause. For single hearings I said 60 to 65 of 100; it is 74 as written
and 69 with the two kinds weighed alike. For the evening I said under 1 dB; it is 1.0 the other way.

**What this says.** A receiver at the very back of the car and one at the front do carry "ahead or behind", by
about 4.5 dB, with the hardware already in hand. Two things limit it. The cut belongs to one car and one pair of
places: on another car with the router on a seat there was nothing. And the front receiver is the phone, which
hears a passing source once where the router hears it eighteen times (idea 59): one hearing decides rightly
three times in four, and there is seldom a second to average with. A front receiver that hears as often as the
rear one would let the difference be averaged over a few seconds.

**Built the same day, as a crude hint in the experimental build.** `EndsGuess` (pure Kotlin, six tests) keeps
the rear receiver's readings of the last 12 s for each network and sets every hearing of the phone, 3.0 s taken
off its stamp, beside the readings within three quarters of a second of it. Their difference, held against
the cut of -3.5 dB, puts "AHEAD?" or "BEHIND?" on the
alert's row, with the difference, the number of hearings and the age of the newest written beside it: a guess
that rests on one hearing 12 s old is seen to be that. While the listening box is live the phone's own hearings
still place nothing on the road. Every comparison goes into the recording (lines of kind END) and every guess
as it was shown (EHINT), so the next drive grades the hint against the place the pass gives afterwards.

Checked: fed the afternoon drive in the order the readings would have arrived, the class gives the script's
figures to the hearing (396 ahead, 150 behind, 117 without a reading of the rear receiver; the same middles).
Not checked: on the road. What the hint does not guard against: it shows whatever the difference says wherever
the rear receiver lies, so with the box on a seat it means nothing; within 100 ft and beyond 500 ft the
difference was never measured; and a source the phone heard once carries its guess for up to 20 s.

**A flaw found by a test, and a check the hint now makes of itself (the same day).** As first built, the guess
was the average of the phone's hearings of the last 20 s. A drive made up for a test showed what that does: for
a source just passed, the hearings made while it was still ahead outvote the new one, and the row goes on
saying "AHEAD?". Now a guess rests on the newest hearing and on any within 5 s before it, two scans of the
phone at most, and is shown for up to 20 s with its age.

The hint also no longer takes the car on trust. Once the car has passed a standing source the place of that
source is known, so the app knows whether each earlier hearing was made with it ahead or behind, and it keeps
the last 150 of each kind. Only a source passed closely and heard from at least 200 ft before its place and
200 ft after counts, and only hearings made 100 to 500 ft off. With 30 of each kind the app says what it finds.
If sources ahead read at least 3 dB stronger than sources behind (the mark of this idea), the hint goes on,
with the cut set half way between the two kinds as measured in this car. If they read alike, the hint is
withheld, and the screen says so and asks whether the router is at the very back. Until then the cut of the
first car is used and the screen shows the count. All of it goes into the recording (ECHK, and EJUD for each
judged hearing).

Run through the engine as the app would have run it: on the afternoon drive (rear receiver under the rear
window) the check read "works" from minute 6 to the end, with a gap of 5.0 dB and a cut of -3.5. On the evening
drive (rear receiver on a back seat of the other car) it read "alike" from the first minute it had enough
hearings to the end, with a gap of 2.3 dB. That corrects a figure above: by the script's judging the evening's
gap is 1.0 dB the wrong way, by the app's own it is about 2 dB the right way. Either is too little to use.

Said plainly: the rule for which sources count was tightened after a first replay, in which sources heard from
where the car stood parked and then left behind hid the afternoon's gap for its first minutes, and the numbers
30, 150 and 200 ft were chosen with both drives in view. So the two drives show that the check can be made to
read them rightly, not that it will read the next one rightly. The whole suite: 752 tests, none failed.

**The next drive, fixed before it is driven.** Rear receiver at the very back under the rear window, cabled
to the phone in its mount at the front. About ten minutes through built-up streets at 20 to 35 mph, then back
the same way, so that every source is passed in both directions. The truth for a source passed closely both
ways is the point half way between its two places; where it was passed once, its own place. A hearing of the
phone is judged when that point lay 100 to 500 ft ahead or behind.

1. *The car's body, on the road:* the middle difference for sources ahead is at least 3 dB above that for
   sources behind.
2. *The app's own check:* it reads "works" within the first 15 minutes of driving and does not fall back.
3. *The hint as the app would show it:* for every hearing set beside the router after the check first read
   "works", the guess the app's rule gives at that moment is right for at least 70 of 100, and for at least 60
   of 100 of the hearings ahead and of those behind taken apart.

Written down, not marked: how many alerts carried a hint on their row and how many of those were right; and, if
the owner drives a stretch with buildings on one side only, whether the direction with the stronger top level
has the source on its near side, which there is the built side, for at least 80 of 100 sources passed closely
both ways (idea 56; it counts only with 20 sources or more).

My guesses. In the car of the afternoon drive: 4 to 5 dB, "works" by minute 8, the hint right for 72 of 100
but for only 57 of 100 of the hearings behind, so the third mark fails on those. In the other car, which has no
shelf under its rear window: 2 to 3 dB, the first mark fails narrowly and the check reads "alike". The two
directions give the built side for 85 of 100.

**The drive, graded (26 December 2026, the same day).** The owner drove it: out and back along one street, 2.1
miles each way, in the larger car, with the rear receiver on the cover of the luggage space right under the rear
window and the phone in its mount. 13.5 minutes, 23 mph in the middle. 274 addresses were passed closely in both
directions and 353 in one.

1. *The car's body, on the road:* **passed.** 175 hearings of the phone with the source ahead and 133 with it
   behind: phone minus rear receiver +1.0 dB ahead, -3.3 dB behind, so 4.3 dB. Beside it: 5.8 dB where the truth
   is the half-way point of two passes (118 and 97 hearings), 1.3 dB where it is the place of one pass (57 and
   36); 4.0 dB under 25 mph, 1.4 dB at 25 mph and over (86 and 51); 4.0 dB on the 2.4 GHz band, 3.0 dB on the
   5 GHz band.
2. *The app's own check:* **failed.** It read "alike" from minute 8 to the end: 2.4 dB on the last 150 and 89
   hearings it judged, 1.0 dB over all 318.
3. *The hint as the app would show it:* **not reached.** The check never read "works", so no hearing came
   after it. Beside it, single hearings judged by the script: at the first car's cut the guess is right for 68
   of 100 (82 of the hearings ahead, 49 of those behind).

Written down: one row carried a hint, "AHEAD?" on one hearing, for 20 seconds; its source was not passed
closely, so there is no truth for it. No stretch with buildings on one side only was driven as such, so idea 56
was not marked.

Against my guesses: I guessed the first mark would fail narrowly in this car. It passed: with the receiver at
the very back, this car's body carries about as much as the first car's. I guessed the check would read "alike".
It did, but for a reason I had not seen, which follows.

**Why the check was wrong: a fault of mine, found from the recording.** The check judges a hearing in hindsight
by how far ahead the source lay when the phone heard it. It worked that out through two different counts of
metres driven: the source's place in the placer's count, summed from the speeds, and the car's travel since the
hearing in the board's count, summed from the distances between fixes. The second runs a little longer, and a
hearing is judged about a minute after it is made. Set hearing by hearing against the script: where both place
the source, the app put it on the same side for 109 of 122, but 34 ft further ahead in the middle, and by 64 ft
either way typically. So it counted 75 hearings made nearer than 100 ft, where a source is beside the car more
than ahead of it, left out half of the hearings ahead and two thirds of those behind, and the difference sank
below the check's 3 dB. *Fixed:* the distance is now the place minus where the car was at the hearing, both in
the placer's count (`SourcePlacer.drivenAt`), and a hearing counts only for the pass it was made on. A unit
test drives a made-up road whose fixes lie 8 of 100 further apart than the speed says; it fails on the old code.

**Replayed through the corrected engine.** These are the same recordings, so this shows that the fault is gone,
not that the hint is proven. This drive: "works" from minute 5 to the end, 3.9 dB over the drive (165 ahead and
116 behind judged), against the script's 4.3. The first car's afternoon drive: "works" from minute 5 (it was
minute 6), 6.0 dB. The evening drive with the receiver on the back seat: "alike", 0.7 dB, which is what a check
should say there. The hint's rule on the hearings after "works": right for 60 of 100 on this drive (70 of the
hearings ahead, 44 of those behind) and for 67 of 100 on the first car's (69 and 64). So the third mark's bar is
not met on replay either. The difference is real in both cars with the receiver at the very back, but it shows
in the middle of many hearings; one hearing of the phone is a weak hint, and the phone gives one every 3.3 s.

**What the drive adds for the place of a source.** Driving every source in both directions also grades the
place a single pass gives. For the 143 boxes passed closely both ways, the place from the way out and the place
from the way back lie 36 ft apart in the middle. So one pass of the rear receiver puts a source within about 20
ft along the road, one in ten beyond 56 ft, leaning 9 ft further along the direction of travel. Placing by the
strongest stretches only (within 3 to 20 dB of the top) changes none of it. The half-way point is made from the
same two passes, so an error that both passes share does not show in this figure.

**A second drive of the same route the same evening, the receiver in the same place (written down, not
marked; first drive of the corrected check).** By the same script: phone minus rear receiver came to 1.0 dB
higher for sources ahead than behind (109 and 79 hearings), against 4.3 dB two hours before. It was 5.0 dB on
the long straight street and 3.5 dB the *other* way in the streets near the start. The app's own check read
"alike" first, changed its mind many times and ended on "works" at 3.1 dB (106 and 100 judged). Single hearings
were right for 53 of 100, which is a coin. One row carried a hint, "behind", for a source that was then beside
the car. So the difference is real on open straight road and not elsewhere; as a hint for one source it is not
to be relied on, and the check that guards it is not steady either.

### 65. A source met before is drawn ahead from memory

**Status: measured on the out-and-back drive of 26 December 2026 (two marks passed, the place mark failed narrowly), then built into the experimental map the same day and installed on the owner's phone. Replayed on that drive; not yet driven. Marks for its first drive are written below.**

- **What:** Idea 62 showed that for a source met for the first time no level says how far ahead it is; the place
  comes as the car passes it. It left three ways open. One was a receiver at each end of the car (idea 64: real,
  but weak on one hearing). Another was memory: a source that stands was placed the last time the car passed it,
  so the next time it is heard its place is already known, and the map can draw it ahead of the car, with a
  distance and a direction, from the first reading on. That needs no new receiver. It was never measured.
- **Where it comes from:** the out-and-back drive of idea 64. Every source of the way out is met again on the
  way back, so the way back grades what a memory of the way out would have shown.
- **The method fixed beforehand.** A box (the networks of one router) is *remembered* if on the way out it was
  passed closely by the rule the app uses for a firm place: strongest level -70 or better as a phone would hear
  it, and heard from at least 200 ft before its place to 200 ft after. Its remembered place is the one the map's
  own rule gives for that pass. The moment judged is the first reading of that box by the rear receiver after
  the car has turned round. The truth is the place the return pass gives by the same rule, where the return
  pass is itself close.

| Question | Pass mark | My guess beforehand |
|---|---|---|
| Early enough? At the first reading on the way back, how far ahead of the car is the remembered place | 200 ft or more for 80 of 100 remembered boxes that are heard again | 90 of 100; 450 ft in the middle case |
| The right place? Remembered place against the place of the return pass | Within 60 ft for 70 of 100, and within 150 ft for 90 of 100 | 72 and 93. Not blind: idea 64 found the two places 36 ft apart in the middle case by a slightly stricter rule |
| No false memories? | At least 85 of 100 remembered boxes are heard again on the way back; and of those with a close return pass no more than 5 of 100 lie over 300 ft from the remembered place | 93 heard again; 2 of 100 moved |

Written down, not marked: what the map as it stands shows at that same first reading; and how many seconds
before the pass the memory would have put the source on the map, at the speed driven.

**Graded (26 December 2026).** Of 1,705 boxes heard on the way out, 124 were remembered by the rule. Nothing was
changed after the first look.

| Question | Result |
|---|---|
| Early enough? | **Passed, narrowly.** At the first reading on the way back the remembered place is 200 ft or more ahead for 81 of 100 (mark: 80). 340 ft ahead in the middle case, one in ten nearer than 169 ft. My guess of 450 ft was too far |
| The right place? | **Failed, narrowly.** Within 60 ft of the return pass's place for 65 of 100 (mark: 70); within 150 ft for 96 of 100 (mark: 90). 37 ft in the middle case, one in ten beyond 94 ft; 83 boxes had a close return pass |
| No false memories? | **Passed.** All 124 were heard again; none with a close return pass lay over 300 ft from its remembered place |

Written down: the first reading comes 10 s before the pass in the middle case, one in ten under 6 s, at a level
of -92 as a phone would hear it, far too weak to say anything by itself. At that moment the map as it stands
draws the source at the car, 336 ft too near in the middle case. From memory the error is the 37 ft above,
whatever the distance.

**What it says.** For a source that stands and has been passed once, the map could show where it is from the
first faint reading on: about 340 ft ahead and ten seconds before the car reaches it, to about 40 ft, against
"at the car" now. That is a place ahead of the car, which idea 62 found no level can give. It says nothing
about a source met for the first time, or one that moves: a patrol car on the road is neither remembered nor
standing. On this drive nothing remembered had moved, but the drive was a quarter of an hour long; over days
some will have. And the memory here lasted one drive: keeping places from one day to the next means storing
them on the phone, which is the owner's decision.

**Built (26 December 2026), at the owner's word, as a crude version that lasts one drive.**

- *The rule (`SourcePlacer`).* A finished pass is remembered when it was close by the rule above (`rememberRssi`,
  `rememberThroughM`). When the source is heard again, and until the car is 300 m past its last hearing, the
  pin is the remembered place, not the place this pass's own hearings give: `Pin.remembered`, with the straight
  distance, the direction, and how far the place lies across the car's path (`Pin.acrossM`). Several
  remembered passes that agree are averaged. After the pass the pin is the pass's own place, as before.
- *When memory is not used.* Never for a source that has moved or travelled with the car. Not while the car is
  further from the remembered place than the source could be heard from on that pass (one and a half times that
  reach plus 100 m; these two numbers are a guess with room above what the drive showed). Not once this pass
  has a hearing as strong as a source close by (-60) more than 100 m from the remembered place. In each case the
  source is drawn as any source just heard.
- *On the screen.* The row says "FROM MEMORY: seen here 9 min ago". That wording is deliberate: it is where the
  source was. Its range is 72 ft either way. A place that lies off to one side, as when the road turns before
  it, is given as its straight distance and its side ("310 ft, LEFT") and drawn there on the map, since "ahead"
  would be wrong. The grey dots of sources that are not alerts are drawn from memory the same way. The
  recording marks such rows `remembered`.
- *Nothing is stored.* The memory lives in the engine object and ends with the app's run, as before.

**Replayed (26 December 2026).** The recording of the out-and-back drive went through the engine twice, with the
memory and with it switched off (`SENTINEL_PINS_MEMORY=0`), a row written each second for each of the 124
remembered boxes while it was heard on the way back. This is the drive the rule was made from and its range
fitted on, so it shows that the build does what was measured, and no more.

| On the long straight street, against the place the return pass gives | With the memory | Without |
|---|---|---|
| At the first row for a box | 37 ft off in the middle case | 378 ft |
| 200 ft short of it | 38 ft | 238 ft |
| 100 ft short of it | 37 ft | 150 ft |
| The range shown holds the true place, at those three points | 80, 80 and 71 of 100 boxes | |

- 122 of the 124 were drawn from memory from their first row. No box had its memory given up before the car
  reached it. Sixteen had it given up between 650 and 1,500 ft *after* the pass, when the rear receiver still
  heard them faintly from further than they had been heard before; the row then shows the pass's own place,
  which is the same place.
- The range was first taken from the earlier measurement (33 ft short to 92 ft beyond) and held the truth for
  only 70 of 100 boxes: the engine's places do not lean the way that measurement's did. It was made even, 72 ft
  either way, to hold 8 of 10 on this drive. That is a fit, to be checked on a drive it was not fitted on.
- In the streets near the start, with six corners in half a mile, the distance "ahead" read 83 ft off at the
  first row and 38 ft at 100 ft short. Much of that is the measure and not the place: the truth here is feet
  along the road, the row gives the part of the way that lies straight ahead, and the two differ when the road
  turns in between. Whether the place drawn to the side is right in those cases was not graded.
- Unit tests: a source passed closely is drawn 140 m ahead when next heard, where the engine without the memory
  draws it at the car; memory is not used from further off than the source was heard before, nor against a
  strong hearing elsewhere, nor for a weak first pass, nor for a source that has moved. The three tests that
  need the memory fail with it switched off. Whole suite: 757 run, 0 failed, 6 skipped.

**Still open.** It has not been driven. A second out-and-back drive would be its first test on data it was not
made from; its marks are to be written before that drive. Nothing here was tested on a source that had moved in
between, because none had. Keeping places from one day to the next is not built and is the owner's decision.

**On the phone (26 December 2026).** At the owner's word the build with the memory was installed over the one
before it, the owner's settings and recordings untouched. Opened once without a fault. The new wording has not
been seen on the screen: it shows only for a source met a second time on a drive.

**Marks for the first drive it was not made from, written before that drive.** Any drive that comes back the
way it went, with the rear receiver cabled in and the recorder running. It is graded as above: the recording
is replayed through the engine with the memory and without, a row each second for each remembered box, because
the recording itself holds rows only for the few sources that are alerts. Rows the phone itself recorded as
`remembered`, if there are any, are set beside the replay's rows for the same second, to show the phone did
what the replay does. Only moments on straight road count: those where the straight distance from the car to
the true place is at least 95 of 100 parts of the distance along the road. The truth is the place the return
pass gives, as before.

| Question | Pass mark | My guess beforehand |
|---|---|---|
| The right place at first sight? Drawn distance against the true one, at the first row for a box | Within 60 ft for at least 60 of 100 remembered boxes | 65 of 100; 40 ft in the middle case |
| Is the range honest? The range shown at that first row holds the true place | For at least 70 of 100 boxes | 72: it was fitted to hold 80 on the drive before, and a fit loses some on new road |
| Given up wrongly, or kept wrongly? | No more than 5 of 100 remembered boxes lose their memory before the car reaches them; no more than 5 of 100 are drawn from memory over 300 ft from where the return pass puts them | 1 and 2 of 100 |

The marks count only if at least 30 remembered boxes have a close return pass. With fewer, the drive is written
down and not graded.

**The first drive with the build, graded (26 December 2026). All three marks failed.** The owner drove the same
out-and-back route again the same evening, the rear receiver where it had been. One recording, the app running
throughout. 137 boxes were remembered from the way out by the rule; 78 had a close return pass, which gives the
truth (30 were needed). 58 of those had their first row on straight road. At that row the source was 395 ft
ahead in the middle case.

| Question | Mark | Result |
|---|---|---|
| The right place at first sight? | Within 60 ft for 60 of 100 | **Failed: 52 of 100.** 58 ft off in the middle case, one in ten beyond 226 ft. Without the memory, same boxes and moments: 0 of 100, 342 ft off |
| Is the range honest? | Holds the true place for 70 of 100 | **Failed: 55 of 100.** The range is 72 ft either way; the error ran from 223 ft short to 139 ft beyond for 8 of 10 |
| Given up wrongly, or kept wrongly? | No more than 5 of 100 each | **Failed on the first half: 6 of 100.** Of 137 boxes, 1 lost its memory before the car reached it and 7 were never drawn from memory. None was drawn from memory over 300 ft wrong at its first row |

So the memory still puts a source far nearer its place than the map without it (58 ft against 342 ft, about
400 ft before the car reaches it), but it is not as good as the replay of the first drive made it look, and the
range it shows claims more than it knows. The marks stand as failed. My guesses (65, 72, 1 and 2) were all too
kind.

**The phone did what the replay does.** One alert source was passed on the way out and met again on the way
back. The phone itself recorded 33 rows for it as drawn from memory; the replay drew the same 33 from memory,
the two distances the same in the middle case and 62 ft apart at most. Its first such row read "311 ft ahead,
seen here 6 min ago" when the return pass puts it 186 ft ahead: 126 ft off, one of the poorer cases. That row
came only four seconds before the pass, because a row appears when the alert is raised, not when the source is
first heard.

**Looked at after the marks were graded, so none of this changes them.**

- *The turn-round.* All seven boxes never drawn from memory, and the two worst errors of all (over 2,000 ft),
  lie within 1,100 ft before the point where the car turned round. Their pass of the way out had not ended when
  the car came back, so nothing was remembered yet; and the engine counts a pass along one line of metres
  driven, so after the turn it drew them behind the car when they were ahead. That is a fault of the engine at
  a turn-round, older than the memory, and the memory does not reach it.
- *The long street against the streets near the start.* On the long straight street, boxes drawn from memory at
  their first row: 45; within 60 ft for 67 of 100; 40 ft off in the middle case; the range holds for 71 of 100.
  That is what the first drive showed there (68 of 100, 37 ft). In the streets near the start the place is
  poor: by the straight distance the screen shows, within 60 ft for 41 of 100 and 85 ft off in the middle case
  (27 boxes). The two passes' own places lie 90 ft apart there against 31 ft on the long street, so it is the
  places that are worse where the car is slow and turning, not the memory's use of them.
- *How strongly the remembered pass was heard.* On the long street: remembered at -65 or stronger, within 60 ft
  for 79 of 100 (28 boxes, about 33 ft off in the middle case); remembered at -66 to -70, 47 of 100 (17 boxes,
  60 ft). The rule of -70 lets in passes whose place is twice as loose.
- *The measure.* Half of the rows drawn from memory at first sight were shown to one side, with their straight
  distance. Graded by that number against the true straight distance, all 74 boxes drawn from memory at their
  first row: within 60 ft for 62 of 100, 45 ft off in the middle case. This reading was made after the result
  was known and is not the mark.
- *The truth carries its own error.* It is one pass's place, as the remembered place is. Two such places 58 ft
  apart in the middle case mean each is wrong by about 40 ft, which is what the audit found for one pass.

**What follows from it, not yet done.** (1) A turn-round should end every pass in progress, so that what was
just passed is remembered and nothing is drawn behind the car that lies ahead of it. (2) The range of a
remembered place should be what two drives show, and wider for a pass heard weakly, or such passes should not
be remembered at all. (3) Both drives passed the same sources, four passes of each in all: whether a place
averaged over several passes is better than one pass's place can now be measured without another drive, and
that is the measure of what keeping places from one day to the next would add.

**The two fixes, and what their replay has to show (written before they were built).** At the owner's word.
(1) A turn-round ends every pass in progress. (2) The range of a remembered place is set from both drives, by
how strongly the remembered pass was heard. Replayed on the two drives the faults were found on, which shows a
fault is gone and proves nothing more: after the fix no more than 3 of 100 remembered boxes are never drawn from
memory (a box within 200 ft of the turn cannot be remembered by the rule), and no row for a remembered box that
is still ahead is drawn more than 1,000 ft wrong. The range is a fit to these two drives of one route; how well
a range fitted on one drive holds on the other is written down beside it.

**The two fixes, built and replayed (26 December 2026).**

- *The turn-round (`SourcePlacer.findTurn`, `splitAt`).* The car has turned round when a point of the road it
  drove 40 to 400 m ago lies within 25 m of it and was driven the opposite way. The part of each pass heard
  before the turn ends there and can be remembered; what was heard since begins a new pass; a pass with nothing
  heard since the turn is drawn by its place, not by metres driven. Unit tests: a source passed 120 m before a
  turn-round is drawn 50 m ahead on the way back, where metres driven alone say 190 m behind (the test fails
  with the rule switched off); a right-angled corner and a second lap round a block cut nothing.
- *What the replay had to show.* Never drawn from memory: 0 of 124 boxes on the first drive and 0 of 137 on the
  second (they were 2 and 7; allowed 3 of 100). Rows over 1,000 ft wrong for a remembered box still ahead: on
  straight road none on either drive, where there were 75 and 70. **Over all rows it is not met as I wrote
  it:** 41 of 1,220 rows and 39 of 952 still differ by more than 1,000 ft from the distance along the road, all
  of them at moments when the road to the source is not straight, where a row's "feet ahead" is the part of the
  way that lies before the car's nose and never was the distance by road. I wrote the criterion without the
  words "on straight road", so by its letter it failed. What it was written to catch, a source ahead drawn
  behind the car after a turn-round, is gone.
- *The range.* Taken per box as the middle of its error over the straight-road moments of its approach, which
  is the place itself and not a moment at a corner: 47 ft off in the middle case over both drives (34 ft on the
  long street, 62 ft in the streets near the start), 8 of 10 within 107 ft. One even range of 32 m, 105 ft
  either way, holds the place for 80 of 100 boxes over both drives: 91 on the first, 67 on the second. A range
  fitted on one drive and judged on the other held 67 of 100 one way and 90 the other, so "8 in 10" is good to
  a dozen either way. By how strongly the remembered pass was heard: 41 ft in the middle case at -65 or
  stronger, 57 ft weaker, but the same width for 8 of 10, so there is one range. What I wrote above about weak
  passes being twice as loose was the long street's and did not hold over all streets.
- *The drive's marks again, with both fixes.* Not a new test: the range is fitted on these drives. Second
  drive: place at first sight within 60 ft for 55 of 100 (still under the mark of 60: the fixes do not touch
  how good one pass's place is), range holds for 71, left out 1 of 100. First drive: 66, 84 and 0.
- Whole suite: 759 run, 0 failed, 6 skipped. Not yet driven.

**On the phone (26 December 2026).** At the owner's word the build with both fixes was installed over the one
before it, the owner's settings and recordings untouched; opened once without a fault. Not yet driven.

**Marks for its first drive, written before that drive.** Any drive that comes back the way it went, the rear
receiver cabled in, the recorder running; graded by replay as before, on straight road, against the place the
return pass gives. At least 30 remembered boxes with a close return pass are needed.

| Question | Pass mark | My guess beforehand |
|---|---|---|
| Does the turn-round rule hold on the phone? | No more than 3 of 100 remembered boxes are never drawn from memory, and no straight-road row for a remembered box still ahead is over 1,000 ft wrong | 0 and 0, as in the replays |
| Is the range of 105 ft honest? Per box, the middle of its error over the straight-road moments of its approach lies inside the range | For at least 70 of 100 boxes. **Counts only on a road other than the one driven twice on 26 December**, which the range was fitted on; on that road it is written down and not marked | 75 on a new road: a fit loses some, and the two drives it was fitted on gave 91 and 67 |

Written down, not marked: the place at first sight within 60 ft (55 and 66 of 100 so far; the fixes do not
change it), and whether the phone's own rows agree with the replay.

**The route for that drive, and how its shape is read (written before the drive).** The owner asked for a
route on other roads. It was picked from the street data on the laptop and from how many sources earlier
drives heard per mile on each street near the start. It has the shape of a T. The stem is the usual way out,
about a mile of road already used. The bar is a new road that crosses it: driven from the crossing to one
end, back along its whole length to the other end, and back to the crossing; then home by the stem. 4.1
miles, two turn-rounds, 2.2 miles of driving on road no test of this idea has used. On the one stretch of
the new road that earlier drives touched (0.3 mile) the phone heard about as many sources per mile as on
the road driven twice on 26 December; the rest of it is judged only by how built-up the street data shows
it to be, and its last quarter mile looks thinner.

How the marks above are read on this shape, fixed now and not to be moved:

- A box on the bar is remembered from its first pass and judged against the place its next pass gives: for
  the first arm the way out along it and the way back, for the second arm the long run and the last leg.
- The range mark counts the boxes of the bar only. If fewer than 30 of them have a close second pass, it is
  not graded, and that is said.
- The turn-round mark counts every remembered box of the drive, and both turn-rounds. Two turn-rounds in one
  drive have never been replayed, so this can fail in a way the replays could not show.

One more mark, for something never graded: a remembered source drawn to the side of the car. When the car
runs along the bar and crosses the stem, the sources it passed on the stem on the way out lie to its right,
and on the last leg to its left.

| Question | Pass mark | My guess beforehand |
|---|---|---|
| Is a remembered source drawn on the correct side, at the right distance? Counted over the rows of the replay that are drawn from memory with a side, written while the car is on the bar, for boxes first passed on the stem on the way out, where the true place lies more than 100 ft to the side of the car's line of travel. The true place is the one the box's pass on the way home gives | The side is right in at least 90 of 100 such rows, and the straight-line distance drawn is within 105 ft of the true one in at least 70 of 100. Needs at least 30 such rows from at least 8 boxes; with fewer it is not graded, and that is said | 95 and 60. The side follows from the map unless the place is badly wrong or a sign is turned. The distance carries the error of the place, and my guesses so far have all been too kind |

**That drive, graded (26 December 2026).** The owner drove the T, a little longer than drawn: the first arm
was followed half a mile past its planned end, to a main road. 5.1 miles, 17.5 minutes, the rear receiver
cabled in. The recording was replayed through the engine as it is on the phone. A copy of the engine's rule
run on the recorded track finds five turn-rounds: the two real ones on the new road (the far one twice, 160
ft apart, as the car turned in two moves), one at the end of the drive, and one where the car did not turn
round at all. The receiver heard 1,954 boxes; 222 are remembered by the rule; 166 of those were heard again
in a later pass; 101 have a close later pass on another leg, which gives the truth: 52 on the new road, 47
on the stem, 2 at the crossing. "The next pass" was read as the first later close pass on another leg, so
that the two halves of a pass cut at a turn-round do not grade each other.

| Mark | Result | My guess had been |
|---|---|---|
| Turn-round rule, first half: no more than 3 of 100 remembered boxes never drawn from memory | Held: 0 of 166 | 0 |
| Turn-round rule, second half: no straight-road row over 1,000 ft wrong for a remembered box still ahead | **Not held: 7 rows, all of one box. The mark FAILED** | 0 |
| The range of 105 ft on a road it was not fitted on: the middle error of at least 70 of 100 boxes inside it | **PASSED: 85 of 100** (41 boxes with enough straight-road moments, of 52 with a close second pass). Middle 44 ft off, 8 in 10 within 76 ft. First arm 89 of 100 (28 boxes), second arm 77 of 100 (13 boxes) | 75 |
| A remembered source drawn to the side: needs 30 rows from 8 boxes | **Not graded: 41 rows, but all from one box.** Of the 47 stem boxes with a close pass both ways, 46 stand more than 600 ft from the crossing; one was heard from the new road. For that one the side was right in 41 of 41 rows, and the distance within 105 ft in 63 of 100, drawn 100 ft short in the middle | 95 and 60 |

*Why the turn-round mark failed.* The rule cannot see a turn-round until the car has come back along its own
road. By the copy of the rule, that is 2 to 12 s and 18 to 89 ft of driving after the turning point; at the
second turn-round on the new road it was 10 s, most of it the turning itself. In those 10 s four boxes that
had been passed shortly before the turn, and so lay ahead again, were still drawn behind by the count of
metres driven: 520 to 1,380 ft wrong, one of them over 1,000 ft for 7 rows. After that all four were drawn
from memory. The replays of the two earlier drives had no such row.

*A turn-round found where there was none.* On the way out the road takes a sharp bend at a junction, taken at
under 10 mph. The phone's position stood almost still for some seconds while its speed did not, so two points
140 ft apart by the count of metres driven lay 43 ft apart on the map, and one direction worked out from
those positions was 80 degrees off. 66 boxes were being heard across that point. By the copy of the rule, 5
of them that would have been remembered were not; in the replay all 5 were heard again on the way back and
none was drawn from memory, which is what a cut pass gives. No row over 1,000 ft wrong came of it. The course
the phone itself reports stayed right through that bend (143 to 148 degrees where the positions gave 201 to
226). At the two real turn-rounds the reported course shows the reversal 3 s and 8 s after the turning
point: sooner than the rule by about 2 s at best, so it would cure the false turn-round and not the wait.

Written down, not marked:

- *Place at first sight.* New road, first row of the second pass on straight road (37 boxes, the source then
  357 ft ahead in the middle case): within 60 ft for 54 of 100, middle 60 ft off; without the memory 0 of
  100 and 357 ft off. Old road and the crossing (23 boxes): 35 of 100, middle 100 ft off, against 55 and 66
  of 100 on the two earlier drives; over the whole approach 73 of 100 boxes inside the range, middle 77 ft.
  Why the old road did worse this time has not been looked into.
- *The phone's own rows.* 192 rows for five alert sources. The replay gives the same state in all 192 and a
  distance 3 ft apart in the middle case, within 43 ft in 9 of 10. **None of the five was drawn from memory
  on the phone**: none was passed closely enough for the rule. Their strongest level, as a phone would hear
  it, lay between -73 and -94; the rule asks for -70 and for 200 ft of hearing on either side. So on this
  drive the memory changed nothing on the owner's screen, and everything graded above comes from the other
  boxes the receiver heard.
- *Looked at afterwards, not a mark.* Every row from memory that shows a side, where the true place lies over
  100 ft to the side of the car: 1,669 rows from 96 boxes, two thirds of them on the bends of the way home.
  The side was right in 97 of 100 and the straight-line distance within 105 ft in 88 of 100, middle error
  45 ft. This is wider than the mark and was chosen after the data was seen; it says only that nothing is
  turned left for right.

What follows from it:

1. **The rule for what is remembered leaves out the sources the app alerts on.** The range holds on a new
   road, but for boxes passed closely, and on this drive no alert source was one. The next measurement needs
   no drive: on the three recordings of this evening, how well a weaker pass (down to about -90) gives a
   place that the next pass confirms, and what range would be honest for it.
2. The wait after a turn-round is mostly the turning itself; the false turn-round comes from working out
   direction from positions. Neither is built on.

### 66. A place kept from earlier drives, averaged over several passes

**Status: measured 26 December 2026 against marks written first. Both marks failed. It answers the question of what keeping places would add; nothing is built or stored.**

- **What:** Idea 65 remembers a source for one drive, from one pass. If places were kept between drives, a
  source would have several passes behind it, from both directions, and it would be known before it is first
  heard on a new drive. Whether that is worth storing anything for was never measured.
- **Where it comes from:** the two out-and-back drives of 26 December 2026 passed the same sources four times:
  out and back, twice, two hours apart.
- **The method fixed beforehand.** Every pass's place is found by the map's own rule and laid onto one line: the
  way out of the first drive. A pass counts when it is close by the rule of idea 65. Only boxes with all four
  passes close are used, so every row below is about the same boxes; at least 30 are needed. What is judged is
  how far a predicted place lies from the place the way back of the second drive gives. Three predictions:
  **A**, the way out of the second drive alone, which is what the build does now; **B**, the two passes of the
  first drive averaged, with nothing from the second drive, which is what kept places would give before the
  source is heard at all; **C**, all three earlier passes averaged.

| Question | Pass mark | My guess beforehand |
|---|---|---|
| Does averaging help? | C's error in the middle case is at least 15 of 100 parts smaller than A's, and C is within 60 ft for at least 8 more boxes of 100 than A | 20 parts smaller (about 40 ft down to 32); 9 more of 100. Three passes with errors of their own should give 18 parts by plain arithmetic, and two directions cancel a lean besides |
| Are kept places good enough with no pass today? | B's error in the middle case is no more than 1.1 times A's | B a little better than A, about 35 ft against 40, though the phone's position on another drive is off by some feet of its own |

Written down, not marked: the same for the way *out* of the second drive predicted from the first drive's two
passes, which is the case only kept places make possible (a source drawn ahead the first time it is heard on a
drive); and by how much the two drives' positions disagree with each other as a whole.

**Graded (26 December 2026). Both marks failed.** 44 boxes had all four passes close (30 were needed). Nothing
was changed after the first look.

| The place the way back of the second drive gives, predicted from | Middle case | Within 60 ft | One in ten beyond |
|---|---|---|---|
| A, the way out of the second drive alone (the build now) | 31 ft off | 68 of 100 | 154 ft |
| B, the first drive's two passes averaged | 38 ft | 75 of 100 | 80 ft |
| C, all three earlier passes averaged | 36 ft | 68 of 100 | 97 ft |

- *Does averaging help?* **Failed.** C's middle case is 18 parts in 100 larger than A's, where the mark asked
  for 15 smaller, and no more boxes come within 60 ft. My guess was wrong in its direction.
- *Are kept places good enough with no pass today?* **Failed.** B's middle case is 1.26 times A's (mark 1.1),
  though B is ahead on the other two columns.

Written down:

- Averaging does not sharpen the usual case. It halves the bad ones: one in ten beyond 154 ft becomes one in ten
  beyond 80 to 97 ft.
- A pass predicts another pass in the same direction of travel better than one in the opposite direction: 29
  and 34 ft in the middle case against 45 and 58 ft. So the error of a place is not all chance; part of it
  belongs to the direction the car came from. It is not one lean that could be taken out: the way back lay
  22 ft before the way out on the first drive and 14 ft beyond it on the second, in the middle case.
- The way *out* of the second drive, predicted from the first drive's two passes: 35 ft off in the middle
  case, within 60 ft for 73 of 100, one in ten beyond 113 ft. This is the case only kept places allow.
- The two drives agree as wholes: 3 ft apart in the middle case, half of the boxes within 22 ft. Position
  from one drive to the next, two hours apart, cost nothing here.
- On the long street A and C are both 27 ft off in the middle case (30 boxes); in the streets near the start
  70 and 76 ft (14 boxes).

**What it says.** Keeping places between drives would not make a remembered place better in the usual case.
It would do two other things. It would let a source the car has passed on an earlier day be drawn ahead the
first time it is heard on a drive, to about 35 ft, where today every source is unplaced until the car has
passed it once that drive. And it would make gross misplacements rarer. Whether that is worth storing places
on the phone is the owner's decision; this measurement neither forces nor forbids it. If places are ever kept,
keeping one per direction of travel is what the numbers point to.

### 67. A source that was not passed closely: can its place be kept, and how wide is its honest range?

**Status: measured on 26 December 2026 against marks written first; all three marks passed for both classes. Built into the engine the same evening; the two marks for the build passed. Not on the phone. The test of its range is the next drive.**

- **Why:** On the T-shaped drive the phone raised five alerts and none was drawn from memory, because the
  rule for what is remembered asks for a close pass (strongest level -70 or better, heard for 200 ft on
  either side of its place). So the first thing looked at was how the sources the app alerts on are heard
  at all.
- **A census, no marks (computed before this was written).** On the five recordings that carry the rear
  receiver's readings (164 miles, 4.9 hours, night and evening), every stretch in which a source was heard
  three times or more with no gap over 30 s was counted: 41,120 such stretches, 152 of them for a source
  whose address fits one of the app's own rules.

  | | Alert-class sources (152) | All other sources (40,968) |
  |---|---|---|
  | Fewer than five readings | 27 of 100 | 25 of 100 |
  | A clear rise and fall with a strongest level of -75 or better | 15 of 100 | 12 of 100 |
  | Level steady while the car covers 1,500 ft or more | 6 of 100 | 2 of 100 |
  | None of these: heard, never close | 52 of 100 | 62 of 100 |
  | Where there is a clear rise and fall: first heard before the strongest point | 337 ft, 9 s, 13 readings (middle) | 324 ft, 8 s, 15 readings |

  So an alert-class source is heard no earlier than a house's router. Idea 62 showed that the level cannot
  say how far ahead a source is in those seconds, and nothing here changes that. And about 8 in 10
  alert-class sources are never passed closely at all: for them the only place the map can ever have is
  the one a weak pass gives.
- **The question.** For a pass that is weaker than the rule allows, how far is its place from the place
  the next pass of the same source gives? If that is tight enough, such a source can be drawn from memory
  with a wider range, and the same range is the honest one for its place once passed.
- **The method, fixed beforehand.** The three recordings of the evening of 26 December (two on one road,
  the T on another). A pass is the readings of one box with no 1,000 ft of driving between them and no
  real turn-round between them (a real turn-round: 650 ft later the car is back within 200 ft of where it
  was 650 ft before it). Its place is taken as the engine takes it. A pass counts when it has five
  readings or more and was heard for 200 ft on either side of its place. Pairs are a counted pass and the
  next counted pass of the same box. The first pass of a pair is put in a class by its strongest level,
  as a phone would hear it: -70 or better (the present rule), -70 to -75, -75 to -80, -80 to -85, under
  -85. The measure is the distance between the two places along the road at the second pass.

| Question | Pass mark | My guess beforehand |
|---|---|---|
| Is a weaker class tight enough to be worth a place? On the two drives of one road, the distance that holds 8 pairs in 10 | 200 ft or less, for the classes -70 to -75 and -75 to -80, each on its own. Under that a remembered place still says ahead or behind when a source is first heard, some 340 ft off; over it, it says no more than "near" | 130 ft and 180 ft: both pass. -80 to -85 about 260 ft, under -85 worse |
| Is that range honest on another drive? The distance taken from the two drives of one road, tried on the pairs of the T | It holds at least 70 pairs in 100 of the same class. Needs 30 pairs in the class, or it is not graded | 75 and 70: one passes, one at the mark |
| Is the source still there? Pairs more than 500 ft apart, over all three drives | No more than 5 in 100 in a class that is taken up | 3 and 6: the weaker class fails narrowly |

Written down, not marked: the two weakest classes; passes not heard on both sides; how many more boxes
each class would add to what is remembered; and how many of the 152 alert-class stretches of the census
each class would take in.

**Measured (26 December 2026, the same evening).** 2,707, 2,767 and 2,782 passes on the three recordings;
738, 770 and 880 of them counted. One real turn-round on each drive of the first road, two on the T. 517
pairs on the first road, 315 on the T. Where the method left room it was read like this: a pair lies within
one recording, because the engine keeps places only for one drive; "apart" is the straight line.

| Strongest level of the first pass | First road: pairs | middle | 8 in 10 within | The T: pairs | middle | 8 in 10 within | T pairs inside the first road's distance | Over 500 ft apart, all three drives |
|---|---|---|---|---|---|---|---|---|
| -70 or better (the present rule) | 218 | 47 ft | 101 ft | 142 | 51 ft | 104 ft | 79 of 100 | 3 of 360 |
| -70 to -75 | 102 | 46 ft | 115 ft | 58 | 53 ft | 144 ft | 74 of 100 | 1 of 160 |
| -75 to -80 | 90 | 67 ft | 112 ft | 61 | 71 ft | 148 ft | 70 of 100 | 0 of 151 |
| -80 to -85 | 69 | 86 ft | 201 ft | 35 | 107 ft | 158 ft | 89 of 100 | 1 of 104 |
| under -85 | 38 | 104 ft | 222 ft | 19 | 76 ft | 141 ft | 89 of 100 | 1 of 57 |

| Question | -70 to -75 | -75 to -80 | Against my guess |
|---|---|---|---|
| Tight enough (200 ft)? | **Passed:** 115 ft | **Passed:** 112 ft | I said 130 and 180; the weaker class is no wider than the stronger |
| Honest on another drive (70 of 100)? | **Passed:** 74 of 100, 58 pairs | **Passed, exactly at the mark:** 70 of 100, 61 pairs | I said 75 and 70 |
| Still there (5 in 100)? | **Passed:** 0.6 in 100 | **Passed:** 0 in 100 | I said 3 and 6; standing sources do not wander off between passes |

A check on the measure itself: for the class the engine already remembers it gives 101 ft and 104 ft, and
the range of 105 ft in the engine was set from another measure (the engine's rows against the return pass).
The two agree.

Over all three drives the two classes together have 8 pairs in 10 within 127 ft; 131 ft (40 m) holds 80 of
100, where 105 ft holds 72. So a place remembered from such a pass gets a range of 131 ft either way.

Written down, not marked:
- **What it adds for sources in general: about double.** Boxes whose best counted pass is -70 or better:
  161, 188 and 233 on the three drives. With the two classes added: 341, 370 and 431.
- **What it adds for the sources the app alerts on: little.** Of 153 passes of alert-class sources on the
  five recordings of the census, 15 are remembered by the present rule and 5 more would be by the new one.
  The rest are left out for other reasons: 57 were not heard for 200 ft on both sides of their place, 41
  had fewer than five readings, 35 were weaker than -80. So the strength limit is not what keeps an alert
  source off the map; how briefly it is heard is.
- **-80 to -85:** 8 in 10 within 201 ft on the first road (I said 260) and 158 ft on the T; 176 ft over all
  three. No mark was written for it, so it is not taken up. It is the next class to mark before a drive.
- **Passes not heard on both sides (a lead, not a result).** 1,960 pairs in which at least one pass was not
  heard for 200 ft on both sides, leaving out hearings cut in two by a turn-round: the two places lie as
  near each other as in the counted pairs (middle 43 to 58 ft by class; 8 in 10 within 94 to 138 ft). Where
  it is the first pass that was not heard on both sides: 8 in 10 within 89 to 136 ft. So the condition may
  not be needed for a place to repeat, and it is the one that leaves out most alert-class passes. It needs
  a mark of its own, and a look at whether such a place is where the source is or only where it can be
  heard from.

**What is built from it, and the marks for the build (written before the build is replayed).** The engine
remembers a pass whose strongest level is -80 or better. A place kept from a pass of -70 or better keeps its
range of 105 ft; one kept only from weaker passes gets 131 ft. Where a source has passes of both kinds that
agree, the stronger ones give the place. The three recordings are replayed through the engine before and
after. The truth for a box at a moment is the place of the next counted pass of -80 or better that the car
makes of it; only moments on straight road count (the straight line to that place is at least 0.95 of the
road to it).

| Question | Pass mark | My guess |
|---|---|---|
| Does the engine hold the range it states for the newly remembered boxes? Per box, the middle of drawn-minus-true over its moments from memory with the source more than 50 ft ahead (three or more moments) | Inside 131 ft for at least 70 of 100 boxes, on the two drives of the first road together and on the T, each needing 30 boxes | 78 and 72 |
| Are the boxes it already remembered left alone? Their share inside 105 ft | Within 2 in 100 of what it was | Unchanged |

This is a check that the engine does what the measurement says, on the drives the range was set on. It is
not a test of the range; the next drive is.

**The build, graded (26 December 2026).** Each recording was replayed through the engine before and after,
with every box named in the feed, so that all of them have rows.

| Question | First road, two drives | The T | Verdict |
|---|---|---|---|
| Newly remembered boxes: inside 131 ft | 87 of 100 (158 boxes); middle 41 ft off | 78 of 100 (78 boxes); middle 60 ft off | **Passed** on both. I said 78 and 72 |
| Boxes already remembered: inside 105 ft, before and after | 80 and 80 of 100 (204 boxes) | 78 and 77 of 100 (112 boxes) | **Passed** |

Written down: boxes drawn from memory at some moment rose from 126, 138 and 166 on the three drives to 269,
286 and 339. For a newly remembered box, the first row of its second pass (the source then some 270 to 310
ft ahead) was within 60 ft of the truth for 1, 0 and 2 of 100 before, drawn at the car as any source just
heard; after, for 56, 54 and 45 of 100, and the middle error fell from about 270 ft to 54, 56 and 78 ft. On
the T the newly remembered boxes are drawn 38 ft short in the middle case, which was not looked into.

### 68. Where a place lies ahead of the car and the metres driven say it is behind, the place decides

**Status: built on 26 December 2026. Its first mark failed, on a mark that was written wrongly; the second passed. Every row the rule changes is nearer the truth. Not on the phone.**

- **Why:** The turn-round mark failed on the T by a wait of ten seconds: until the turn-round rule can see
  that the car has turned, a source passed before the turn is drawn further and further behind, by metres
  driven, while the car is driving back towards it. And a car can come back to a place with no turn-round
  at all, round a block.
- **What:** A place is a point on the ground. When metres driven put a source more than 100 ft behind
  while that point lies within 60 degrees of the car's nose and more than 100 ft off, the source is drawn
  by where the point is, as it already is after a turn-round has been found. The phone's reported course,
  when it has one, must agree that the point is ahead.
- **Method.** The same three recordings, replayed before and after, with the same truth as in idea 67.
  Rows of every state count, for a source still ahead on straight road. There are four real turn-rounds.
  The rule was thought of from one of them (the west end of the T); the other three are new to it.

| Question | Pass mark | My guess |
|---|---|---|
| In the 30 seconds after each real turn-round: rows more than 1,000 ft from the truth | None after the change, at all four | The present engine has such rows at three of the four; none after |
| Is anything else made worse? Rows outside those 30 seconds | The share within 105 ft of the truth falls by no more than 1 in 100, and the number over 1,000 ft out does not rise | No change outside them |

**Graded (26 December 2026). The first mark failed; the second passed.** The replays hold the three changes
of this evening together (ideas 67, 68 and 69).

| Question | Result |
|---|---|
| Rows over 1,000 ft out in the 30 s after a real turn-round | **Failed.** Three of the four turn-rounds had none before and have none after. The west end of the T had 36 such rows in 4 boxes and still has 33. My guess that three of the four had such rows was wrong: one had |
| Anything else made worse? | **Passed.** Within 105 ft of the truth: 34.0, 26.4 and 30.4 of 100 rows before; 42.9, 33.4 and 36.1 after. Over 1,000 ft out: 31, 41 and 102 rows before; 31, 41 and 80 after |

**Why it failed, and what the mark got wrong.** At the west end of the T the car did not turn on the spot.
It slowed to 5 mph, swung off the road and came round in a loop that took 17 seconds. For the first nine of
them it still pointed away from the sources it had just passed; then it swept round through a half circle in
six seconds. My mark called a source "ahead" from the moment the road left to drive to it began to shrink,
which is the turning point. For a car pointing the other way that is not where the source is. The rule
cannot fire while the place lies behind the nose, and should not.

After the fact, not marks:
- **The truth taken against the car's nose** (the phone's reported course), for boxes whose next pass lies
  within 1,000 ft of road, in the same 30 seconds. Rows more than 300 ft out, before and after: 29 and 17 of
  100 at the turn-round of the first drive, 26 and 15 at that of the second, none either way at the east end
  of the T, 26 and 13 at its west end. Over 1,000 ft out: 5 rows before and 1 after, all at the west end of
  the T. So the wrong rows after a turn-round are about halved by the three changes together.
- **What this rule alone changes.** Each drive was replayed a third time with only this rule switched off.
  It changes 72, 149 and 2 rows on the three drives, in 14, 40 and 2 boxes. For 153 of them a truth against
  the nose is known: all 153 are nearer to it with the rule, none further. A typical one: drawn 318 ft
  behind without the rule and 134 ft ahead with it, truly 161 ft ahead. About half of the changed rows lie
  in the 30 seconds after a turn-round; the rest are in the home streets, where the car comes back to places
  it passed without turning round.

The rule stays in the build on that: it makes the rows it touches better and none worse. Its mark stands as
failed.

### 69. The turn-round rule takes the car's direction from the phone's reported course

**Status: measured on 26 December 2026 against marks written first: two passed, the wait mark failed. Built into the engine. Not on the phone.**

- **Why:** On the T the rule found a turn-round where there was none: at a slow, sharp bend the phone's
  position stood still for a moment while the metres driven went on, and the direction worked out from
  positions swung by 60 to 80 degrees. The course the phone reports stayed right there. Five sources lost
  their memory to that cut.
- **What:** Each position fix keeps the course the phone reported with it, when the phone gives one and the
  car is doing 4.5 mph or more; below that, the last such course. The rule compares those courses. Where
  the phone has never given a course it works from positions as before.
- **Method.** A copy of the rule in both forms, run over every recording with a track of 200 fixes or more
  (22 recordings). A turn-round that a form finds is real when the car, 260 ft of driving after it, is
  within 130 ft of where it was 260 ft before it; otherwise it is false. Two forms have found the same one
  when their turning points lie within 330 ft of driving of each other.

| Question | Pass mark | My guess |
|---|---|---|
| Does it still find the real ones? Of the real turn-rounds the present form finds | At least 95 of 100 | All but one of about 40 |
| Fewer false ones? | At most half as many as the present form. Needs six in the present form, or it is not graded | 10 now, 2 after |
| No longer a wait? Road driven between the turning point and the moment the rule sees it, middle case | Not longer than now | 60 ft against 75 ft now |

**Graded (26 December 2026). Two marks passed, the third failed.** There are 27 recordings with a track of
200 fixes or more, not 22 as written above; all 27 were used, 726 miles.

| Question | Result | Against my guess |
|---|---|---|
| Does it still find the real ones? | **Passed:** 36 of the 37 the present form finds, 97 of 100. The one it misses is 250 ft into a recording, leaving a parking place | I said all but one of about 40 |
| Fewer false ones? | **Passed:** 28, where the present form finds 68 | I said 10 now and 2 after. Both forms find far more false ones than I thought; the present one finds nearly two false for every real one |
| No longer a wait? | **Failed:** 99 ft in the middle case, against 71 ft | I said shorter. The reported course lags a slow turn by about a second |

It is built in all the same. A false turn-round cuts every pass in progress and loses those places, and 40
fewer of them in 726 miles is worth one more second of wait; idea 68 draws a source rightly in that second
where its place has come in front of the car. The 28 false ones that remain were not looked into.

### Marks for the next drive, written before it (26 December 2026)

The next drive should have a road not driven before with the rear receiver, driven both ways, and several
right-angled corners taken slowly. It is graded from its recording by replay through the engine of this
evening, whichever build is on the phone. Passes, counted passes, pairs and real turn-rounds are as in idea
67.

| Question | Pass mark | My guess |
|---|---|---|
| Idea 67 on a new road: newly remembered boxes (first passed at -70 to -80), per box as in the build's check | Inside 131 ft for at least 70 of 100; needs 30 boxes | 76 |
| A pass not heard on both sides: pairs whose first pass has five readings or more and -80 or better but was not heard for 200 ft on both sides of its place, leaving out hearings cut in two by a turn-round | The two places within 131 ft along the road for at least 70 of 100 pairs, and no more than 5 in 100 over 500 ft apart; needs 30 pairs | 80, and 1 in 100. Seen on this evening's drives after the fact; this is its first mark |
| The class -80 to -85 | 8 pairs in 10 within 200 ft; needs 30 pairs | 185 ft: passes narrowly |
| Idea 69: turn-rounds found by the rule on the drive | Every real one found; none found at a corner | One false one |

**The route drawn for it (26 December 2026, before the drive).** A horseshoe of four streets from the usual
start, 2.5 miles one way, driven out and back the same way: 4.9 miles and one turn-round, at the far end. Of each
way, 1.2 miles are on two streets that none of the three graded drives used (the shorter one was driven for a
third of its length on an earlier night drive with the receiver); the rest is the first road and the west arm of
the T. Earlier recordings by the phone alone heard about 210 and about 110 different sources per mile on the two
new streets. Three right-angled corners are each taken in both directions, besides those near the start.

How the marks are read on it. The first is counted on the two new streets only, and needs its 30 boxes there;
the figure for the roads driven before is given beside it and is not the mark. The second and third are counted
over the whole recording, as written, with the figure for the two new streets alone beside them. For the fourth,
the real turn-round is the one at the far end and "a corner" is every right-angled corner of the route. What the
route cannot do: with one real turn-round, "every real one found" rests on a single case.

**What the phone itself writes down on that drive (added 26 December 2026, before the drive).** The build on
the phone now writes a line into the recording each time its engine finds a turn-round, with the count and how
many seconds ago it was. Mark 4 is still graded by replay, as written; the lines only show beside it what the
phone did at the time, and a difference between the two is reported as a difference, not as a pass or a fail.
The screen shows the same for 20 s, so a turn-round found at an ordinary corner can be noted by whoever rides
along.

### The horseshoe drive, graded (26 December 2026, late evening)

The owner drove the route as drawn: 4.98 miles in 13 minutes, one turn-round at the far end, the receiver's
feed live throughout (92 readings a second). The two new streets are miles 1.21 to 3.89 of the drive, between
the two passes of the corner where they begin. Graded by replay through the engine as it stood before the
drive. "Before" below is the same engine with the memory rule set back to -70 (the replay test takes
`SENTINEL_PINS_REMEMBER_RSSI` for that); "newly remembered" is counted against it. How each mark is read was
written into the grading script before it printed a result.

| Mark, as written | Result | Verdict |
|---|---|---|
| Newly remembered boxes inside 131 ft for at least 70 of 100; needs 30 boxes; on the two new streets | 42 boxes, 83 of 100 inside 131 ft; middle 55 ft off; drawn 23 ft short in the middle. Beside it, roads driven before: 41 boxes, 85 of 100 | **Passed** (my guess 76) |
| A first pass of -80 or better not heard on both sides: the next pass within 131 ft along the road for 70 of 100 pairs, no more than 5 in 100 over 500 ft apart; needs 30 pairs | 301 pairs: 95 of 100 within 131 ft, none over 500 ft apart, middle 46 ft. The new streets alone: 138 pairs, 95 of 100 | **Passed** (my guess 80, and 1 in 100) |
| The class -80 to -85: 8 pairs in 10 within 200 ft; needs 30 pairs | 35 pairs: 8 in 10 within 196 ft, middle 56 ft, none over 500 ft apart | **Passed, narrowly** (my guess 185 ft) |
| Turn-rounds: every real one found; none found at a corner | The one real turn-round was found 88 ft after its middle, and none at any of the eleven corners and bends of 60 degrees or more. The engine on the phone wrote the same one into the recording, 96 ft after | **Passed**, on one case, as said beforehand |

Written down, not marked. In the 30 s after the turn-round none of 197 rows for a source still ahead was more
than 1,000 ft out (the mark of idea 68 that failed on the T). Boxes drawn from memory at some moment: 340,
against 192 under the -70 rule. Boxes remembered under both rules were inside 105 ft for 81 of 100 on the new
streets and 92 of 100 on the roads driven before, the same under either rule. The other classes, for
comparison (pairs; 8 in 10 within): -70 or better 155, 83 ft; -70 to -75 57, 107 ft; -75 to -80 53, 132 ft;
under -85 19, 228 ft.

**Idea 71's mark was not graded.** The drive met alert-class sources three times, none of them on a stretch
that an earlier day's recording with the receiver had used. Counted the other way the mark allowed, against
the same day's earlier recordings: three of three were the same box at the same spot. Days are what the
question is about, and one day says nothing about them. It needs a drive on a later day over roads the
receiver has already been on, and the four drives of 26 December are such roads.

**What the phone showed for the three sources it alerted on,** against the place the receiver's own pass
gives. The first was passed at -75 and heard for 400 ft either side. While it was 320 to 30 ft ahead the map
drew it at the car or up to 130 ft behind it, with a range reaching 515 ft ahead; from the pass on it was
within about 50 ft. That is the engine as built: before a pass the level cannot say how far ahead a source is
(idea 62), and the range says so (idea 63). It was not heard on the way back, so it had gone. The second
stands near a corner of the route and was heard both ways at the same spot, at -81 and -83 and on one side
only each time. On the way back the map had it 49 ft ahead when it was 82 ft ahead, but not from memory: both
passes fall outside the memory rule, on two counts. The third was heard by the phone alone.

**The owner's account of a bus, used as a check.** On the way back a bus stood ahead and to the right of the
car at a red light, crossed first, stopped just past the junction, was passed there, and then followed about
100 ft behind for half a mile. What that predicts was written down before the stretch was read. The receiver
was live there (85 readings a second) and no box of any kind rode along: the widest-heard box on that half
mile was heard over 1,300 ft of it, and stood. So this bus carried nothing the receiver hears on Wi-Fi, and
the map was right to show nothing for it. My guess that it would be an alert source (70 in 100) was wrong.
One Bluetooth sender fits the account second for second: four weak hearings while the car stood at the
light, the strongest as the car passed the standing bus, two more just before the car turned off. Nine
hearings in 85 s are far too few to place anything. The account could therefore not test the question it
would have been most useful for: whether a source that follows the car is shown as following.

**What the passed marks would buy for alert sources: counted, and not built.** Every pass of an alert-class
source on the six recordings with the receiver's readings (169 miles), by what the memory would do with it:

| Pass of an alert-class source | Passes | Of them, the source was met again later in the same recording |
|---|---|---|
| Kept now: heard on both sides, -80 or better | 21 | 4 |
| One side only, -80 or better (mark passed on this drive) | 17 | 2 |
| Both sides, -80 to -85 (mark passed on this drive, narrowly) | 9 | 0 |
| One side only, -80 to -85 (no mark) | 10 | 2 |
| Weaker than -85, five readings or more | 58 | 13 |
| Under five readings | 41 | 5 |
| All | 156 | 26 |

Building the two widenings whose marks passed would put 47 of 156 alert-class passes into the memory in place
of 21. But a place in the memory is used only when the source is met again before the app is closed. That
happened for 4 of the 21, and would for 2 of the 26 added: two more alert sources drawn ahead in 169 miles.
For sources of every kind the memory would about double again, which fills the map and tells the driver
nothing new about an alert. **Not built,** by the owner's rule of 26 December that a direction which adds
little for alert sources is not polished further. **What would bring it back:** places kept from one drive
to the next (idea 71, the owner's decision). Then this rule decides how many alert sources have a kept place
at all, 21 or 47 of 156, and both widenings should go in with it. The same count shows where alert sources
are lost: 99 of 156 passes are weaker than -85 or have fewer than five readings, and no rule about passes
places those.

Private scripts: `horseshoe.py` (the feed and the drive's facts), `horseshoe_grade.py`, `recur_horseshoe.py`,
`bus_check.py` and its two follow-ups, `phone_rows5.py`, `alert_memory_census.py`.

### 70. Timed replies, asked for the moment the rear receiver hears a source

- **What:** Idea 9 again (the phone times a router's automatic reply and so gets a true distance), with the one thing it lacked: the rear receiver's live feed names a source and its channel within a fraction of a second of first hearing it, where the phone learns of it from a scan result that is seconds old.
- **From:** Idea 9's "bring back" line.
- **What it would add to the place of a source:** a true distance while the source is still ahead, which nothing else here gives (idea 62), and the distance off the road at the closest point (idea 52 found no sign of it in the level).
- **Counted before anything was built (26 December 2026; the five recordings with the receiver's readings, 164 miles; a count, no marks):** how long a source stays within asking range after the receiver first hears it so, and how much of that time is left when the phone itself learns of the source. "Within asking range" is -84 or better on the phone's scale, the weakest level at which a reply came standing still.

| | Alert-class sources | All other sources |
|---|---|---|
| Meetings (three readings or more) | 152 | 40,968 |
| Ever within asking range | 39 of 100 | 47 of 100 |
| Of those: within asking range for 3 s or more, and for 10 s or more | 42 and 19 of 100 | 42 and 16 of 100 |
| Of those: the phone itself never reports the source during the meeting | 76 of 100 | 65 of 100 |
| Of those: 3 s or more of that time still left when the phone learns of it | 8 of 100 | 12 of 100 |

- **What the count says:** the receiver's hearing gives about five times as many sources with three seconds in which to ask (42 against 8 of 100). But 61 of 100 alert-class meetings never come within asking range, so the ceiling is about one alert-class meeting in six with three seconds to ask in, and about 7 in 100 with ten. Whether a router answers a prompt request from a moving car is not known: on 23 December routers that were still in reach answered 29 of 100 requests, against 2 of 100 over all.
- **Fate:** Not built, and not put to the owner as a request. It transmits to a source that the phone itself has not yet heard, which is more than the one exception to "receive only", so it is the owner's decision; and its ceiling is modest.
- **Bring back:** the owner's yes; then a road test on ordinary routers with marks written first (replies per request at 20 mph or more, readings per meeting, and the spread of the timed distance against the place a close pass gives).

### 71. An alert source that is always in the same spot: known before it is passed, and marked as fixed

- **What:** Ideas 65 and 67 draw a source ahead only if it was passed earlier on the same drive. If the place of a source that has never been heard anywhere else were kept from one drive to the next, a source of the alert class that stands in the same spot every day would be drawn ahead at its place the moment it is heard, and marked "always here": a fixed installation or a vehicle that does not leave, not a patrol car on the move.
- **From:** The stored "false alert" places of radar detectors.
- **Counted before anything was built (26 December 2026; every recording on the laptop, five days, two of them with the rear receiver; a count, no marks).** A meeting counts as "on a road used before" when an earlier day's track with the same kind of receiver came within about 150 ft of the place where the source was heard strongest.

| | Heard by the rear receiver | Heard by the phone alone |
|---|---|---|
| Alert-class meetings | 292 | 141 |
| Of them on a road used on an earlier day | 10 | 29 |
| Of those, within 300 ft of an earlier day's meeting with the same box | 10 | 7 |
| Of those, near an earlier meeting with a different box only | 0 | 5 |
| Different alert-class boxes met; met on two days or more; of those always within 600 ft of one place | 97; 11; 10 | 95; 6; 5 |

- **My guess, written before the count:** 30 of 100 at the same place with the same box. Wrong for the receiver (10 of 10) and near for the phone (24 of 100), which misses many sources on any one pass. Ten meetings are far too few to rest anything on: nearly all of these recordings are long journeys made once.
- **What it would and would not give:** on roads driven before, a place ahead of time and the word "fixed" for the sources that come back; nothing on a road driven for the first time, and nothing for a patrol car on the move, which is the source that matters most.
- **The limit it touches:** it stores places between drives, which this work has not done, and a vehicle that is always parked in one spot would be held as a place. If built: only sources never heard anywhere else, under a scrambled key and not the address, no times, and a source dropped for good the first time it is heard somewhere else. The owner's decision; not asked yet, because ten cases do not carry a request.
- **Fate:** Not built. The phone stores nothing between drives.
- **Mark for the next drive, written before it:** alert-class meetings by the rear receiver on stretches that an earlier day's recording with the receiver also used: at least 60 of 100 lie within 300 ft of an earlier day's meeting with the same box; needs 10 meetings; my guess 80. If the drive falls on the same day as the earlier ones, the same is counted against recordings that ended an hour or more before and is reported as that, not as the mark. Passing does not build anything: it is what would make the request to the owner worth making.
- **Counted on the drive of 26 December, close to midnight (the same day as four earlier recordings with the receiver, so this is the count the mark allows for that case, not the mark).** One box, met twice, out and back: both meetings lie within 300 ft of where the same box was heard on all four earlier recordings of that day (40 to 270 ft). It stands. The other box was met once, on a road that a recording of the day before also used: 419 ft from that day's meeting, each from one to three faint hearings, so neither place is worth much. One meeting against an earlier day where the mark needs ten: not graded.
- **The later-day marks of idea 73** could not be graded on this drive for the same reason: it fell on the same day.

### 72. A source that stays strong over more road than a standing one can is travelling with the car

**Status: measured 26 December 2026 (night) against marks written first. Safe, and almost silent: not built.**

- **What:** The engine takes every source to be standing. One that travels with the car, such as a vehicle
  just behind or just ahead, is drawn as a place that was passed and falls further behind with every foot
  driven, until the "with you" label sees it. For the receiver's hearings that label needs a mile of steady
  level (idea 59 showed why: a standing source heard from far off is weak and flat for a long way, and so is
  a follower far behind). The argument here is about strong levels only. A standing source can be strong
  only while the car is near it, so it cannot stay strong over more than a certain length of road. A source
  that does is moving with the car, and that can be said after that length and not after a mile.
- **Why now:** it is the one thing about an alert source that the map gets most wrong when it happens. A
  patrol car that sits behind the car is shown as passed and a long way back. The record has called this
  rule "worth building next" since the outside audit; the memory took its place and is now finished as far
  as alert sources go.
- **What it cannot do, known beforehand:** say anything about a follower so far back that it is weak; and
  it says nothing about a source coming the other way (see the last row).
- **The method fixed beforehand.** The rear receiver's readings, levels as a phone would hear them. The road
  is cut into stretches of 164 ft; a box's level in a stretch is its strongest reading there. A *strong run
  at S* is a row of stretches without a gap in which the box's level is S or better; its length is the
  number of stretches times 164 ft. A box is *known to stand* when it has two passes of -80 or better, each
  with five readings and heard 200 ft either side, whose places lie within 200 ft of each other, in one
  recording or in two of the same evening. For S of -60, -65 and -70, D(S) is the longest strong run of any
  box known to stand on the two night drives of 25 December (151 miles), plus a third, rounded up to a
  whole stretch. The rule: a box is travelling with the car from the moment one of its strong runs reaches
  D(S), for any of the three levels. D is fitted on the night drives and judged on the four evening drives
  of 26 December and on the afternoon drive of 25 December, and is not changed after the first look.

| Question | Pass mark | My guess beforehand |
|---|---|---|
| False labels: boxes known to stand on the four evening drives of 26 December | No more than 1 in 200 ever carries the label; needs 400 boxes | 1 in 1,000: passes |
| How soon the rule can speak: D at -60, the shortest of the three | No more than 1,000 ft of road, about 20 s at 35 mph | 700 ft: passes |
| The patrol car that overtook on the afternoon drive of 25 December (the owner's note; in range for two miles) | Carries the label at some moment | No: it was weak while it followed, and alongside too briefly. 40 in 100 |
| The bus that stood at a light and the other standing sources of the owner's notes on that drive | None carries the label | Passes |
| Boxes that ride in the car (heard in 9 of every 10 minutes of a recording) | Each carries the label by the time the car has driven twice the longest D; needs 2 boxes | Not graded: I expect fewer than 2 such boxes on the receiver |

- **One thing in the method changed before anything was computed** (same night, a few minutes after the
  marks were committed; no reading had been looked at). The length of a strong run is not the road driven
  in it but the straight-line distance between the two places of the car within it that lie furthest apart.
  At a turn-round, round a block or in a car park the car drives a long way while it stays near one
  standing source, and road driven would call that source a traveller. The argument is about distance from
  the source, so distance is what is measured; D(S) is in the same measure. The marks are as written.
- **Written down, not marked:** how many boxes carry the label on each recording and what each did
  afterwards (its strong run went on, or it fell away); how many of them are alert-class; how long the
  present rule took for the same boxes.
- **A count on the side, with its guess: a source coming the other way.** Its rise and fall takes up less
  of the car's road than a standing source's, half as much at equal speeds. Counted: for boxes known to
  stand, the length of road over which the level is within 10 dB of its top, by the top level. My guess: at
  any one top level, 8 in 10 standing sources span a factor of four or more in that length, so a source at
  half the usual length cannot be told from a standing one. If so, this half of the audit's idea is dead,
  for a physical reason.

- **Measured the same night. Three marks passed, one failed, one could not be graded. Not built.**
  The fit, on the two night drives: 480 boxes known to stand. Their longest strong runs were 386 ft at -60 or
  better (31 boxes had a run at that level), 578 ft at -65 (82 boxes) and 788 ft at -70 (204 boxes), which
  sets the limits at 656, 820 and 1,148 ft.

| Question | Result | Verdict |
|---|---|---|
| False labels on the four evening drives of 26 December (18.7 miles) | 618 boxes known to stand; none carries the label. Their longest strong runs: 581, 674 and 777 ft against limits of 656, 820 and 1,148 | **Passed**; the margin at -60 is thin |
| How soon: the limit at -60 | 656 ft | **Passed** (my guess 700) |
| The patrol car that overtook on the afternoon drive of 25 December | In range over 2.5 miles of road, strongest reading -62. No run at -60, 251 ft at -65, 499 ft at -70: never labelled | **Failed**, as guessed |
| The standing sources of the owner's notes on that drive | None labelled; the longest strong run among them was 766 ft at -70 | **Passed** |
| Boxes that ride in the car | None on the receiver's readings on any evening drive | Not graded |

- **Written down.** Over every recording with the receiver the rule speaks once: on the way out of the
  afternoon drive (22 miles, 10,389 boxes) for one box that was heard over 7.6 miles of road in 8 minutes, a
  real traveller, 856 ft after its strong run began; it is not alert class. On the four evening drives it
  speaks for none of about 2,000 boxes each, on the two night drives for none of 29,858 and 13,202. No
  alert-class box carries it anywhere. The present rule, taken in outline (a mile of road with the level
  inside 8 dB), labels none of the 188 alert-class boxes of the night drives either.
- **What this means.** The rule is safe and almost never speaks. The physical reason: a vehicle that travels
  with the car is heard through two car bodies, so it is seldom strong, and a traveller that is not strong
  looks for its first mile exactly like a standing source a long way off. The one real case on record, a
  patrol car that sat behind and then overtook, was at -70 or better over less than half the ground the
  rule needs.
- **The side count: a source coming the other way cannot be told from the width of its pass.** For boxes
  known to stand (six recordings), the ground over which the level is within 10 dB of its top:

| Top level about | Passes | Middle | 8 in 10 between | Passes no longer than half the middle |
|---|---|---|---|---|
| -55 | 283 | 143 ft | 46 and 384 ft | 17 in 100 |
| -60 | 262 | 168 ft | 55 and 350 ft | 18 in 100 |
| -65 | 521 | 195 ft | 77 and 443 ft | 16 in 100 |
| -70 | 749 | 244 ft | 101 and 535 ft | 15 in 100 |
| -75 | 766 | 382 ft | 174 and 786 ft | 12 in 100 |
| -80 | 465 | 514 ft | 273 and 1,016 ft | 9 in 100 |

  Standing sources differ among themselves by a factor of four to eight (3.7 at -80, a little under my guess
  of four), far more than the factor of two that oncoming speed makes, and about one standing pass in six is
  already as short as an oncoming one would be. Dead, for that reason.
- **Fate:** Not built; the "with you" label stays as it is. **What would bring it back:** a measurement
  showing that a vehicle travelling close to the car is heard at -70 or better for 1,150 ft at a stretch,
  which would take a receiver the car's own body does not shade, or a staged follower that turns out
  stronger than the patrol car was.
- Private scripts: `rides.py` (the fit), `rides_judge.py`, `rides_sea.py`, `rides_more.py`.

### 73. A place memory between drives that serves the alerts: which routers stay, which come and go, which travel

**Status: built and replayed 26 December 2026 (night). Two of its four marks failed, and one passed on a wrong
premise and is withdrawn. Wired to nothing and not on the phone. It needs more days, which ordinary drives with
the receiver supply.**

- **Where from:** the owner, on being asked about idea 71: places kept between drives are wanted only if they
  help with what the app was made to detect, such as quieting false alerts, and things that never move,
  such as plate-reader cameras.
- **What the app already does** (read in the code, then counted on the app's own alert log, copied from the
  phone read-only: 13 days, 327 logged alerts, 282 of them routers of the patrol class, 135 different
  routers). The app has kept places between drives all along, in that log:
  - `FixedRouterLearner`: a router logged at one spot on separate occasions, never far from it, never beside
    a police Bluetooth unit, and there on most visits, is shown and not spoken near that spot. On the log it
    has learned 14 routers, and as the log grew 31 of the 282 router alerts fell on a router already learned
    (11 in 100).
  - `KnownSiteIndex`: a camera heard strongly once, or twice at one spot, is remembered and announced ahead.
    The log holds nine camera-class rows, seven from the low-confidence hint. One camera was matched by its
    name on two days, 240 ft apart: the first plate-reader camera this phone has confirmed, and the rule now
    holds it.
  - Also a suggested mute by place (`LockoutSuggester`), a known patrol spot ahead (`PatrolSpotLearner`) and
    the "seen before" badge.
  What these rules lack is evidence. They know only what the phone itself alerted on, and 115 of the 135
  routers were logged on a single day.
- **What the receiver in the car adds, counted before anything was built** (its recordings of two days, 213
  miles; 103 patrol-class routers, 170 passes; a count with hindsight, no marks):

| | Routers |
|---|---|
| Heard on one occasion only | 68 |
| At one place on two occasions or more | 21 |
| Heard a mile or more apart: they travel (eight of them do; see the mistake below) | 9 |
| In between: places 500 ft to a mile apart | 5 |

  - Of the 14 routers the app has learned as mounted, the receiver has passed nine. It agrees on the place
    for seven, heard one only once, and **heard one a mile or more from the spot where the app keeps it
    quiet: that one travels.** The phone never logged it elsewhere, so the app's own test for that could
    not see it. *(Wrong, and corrected the same night: it does not travel. See the mistake below.)*
  - Of the phone's 40 router alerts on those two days, 10 were kept quiet by the app's rule, and 7 were for
    routers the receiver knows to travel. *(Five of those seven were that same router.)*
  - **Cameras: the receiver hears none.** It passed within 13 ft of the camera named above and heard 226
    boxes there, none with a camera's address prefix; over every recording, no box with a plate-reader
    prefix. Cameras stay with the phone's Bluetooth and the existing rule. Nothing to build there.
- **The idea.** A small book kept on the phone between drives, for Wi-Fi routers the app alerts on and
  nothing else, fed by the receiver (or by the phone when there is none). For each router it keeps one of
  two things: one place with a few counts, or the bare fact that the router moves. From that it says, the
  moment a router is heard again:
  - **always here**: found at this place on two days or more, and there whenever the car passed with a
    receiver that would have heard it;
  - **sometimes here**: found at this place before, but missing on four passes in ten or more: a vehicle
    that parks here and leaves. For a patrol-class router that is the opposite of a false alert;
  - **moves**: heard before a mile or more from here: a vehicle;
  - nothing, for a router met for the first time.
  It can then do three things for the real alerts: stop the app from quieting a router that travels or
  comes and goes; let it quiet a mounted router after two days and not whenever the phone happens to log
  it again; and draw the kept places on the map before they are heard.
- **What is kept, and what is not.** One place per router, the number of days it was found there, the hour
  of the last such day, the number of passes and of passes on which it was heard, and its best level. Under
  a scrambled key, not the address. For a router that moves, the place is thrown away and only the word
  "moves" stays: no trail of any vehicle is kept. Nothing at all about Bluetooth units, which people wear.
  On the phone only. This is less than the app's alert log already holds about the same routers.
- **The engine's rules, fixed beforehand** (the app's own figures where it has one): a hearing's place is
  where the car was at its strongest reading; within 500 ft of the kept place is the same place; a mile
  (5,000 ft) or more away means it moves; a day is counted when the router is found at its place 20 hours
  or more after the last counted day; "always here" needs two days; a pass counts when the car comes
  within 200 ft of a kept place with the receiver live and the place was once heard at -80 or better;
  "sometimes here" is three passes or more with the router heard on fewer than six in ten.

| Question | Pass mark | My guess beforehand |
|---|---|---|
| Safety, by replay in the order driven (the book carried from one recording to the next): the routers the whole set shows travelling | None of them is ever called "always here"; needs 5 such routers met on two occasions or more | Passes |
| The word "moves" comes in time: later occasions of those routers | On 80 of 100 the book says "moves" from the first reading of the occasion | 90 |
| The phone's own alerts: the router alerts it logged on the two receiver days (40), each given the word the book had at that moment, the book built only from the receiver's hearings before it | At least 4 of 40 carry "moves" or "always here" | 4. The count above gave 7 with hindsight; at the moment it must be fewer |
| The router the app keeps quiet although it travels | The book says "moves" for it before the end of the recordings | Passes |
| Later days, cannot be graded yet: passes of a place the book calls "always here", with the receiver live | The router is heard on 90 of 100; needs 20 passes | 95 |
| Later days, cannot be graded yet: alerts the owner notes as a real patrol car | None is called "always here" | Passes |

- **What it does not do, until the owner says so:** it changes no alert. In the experimental build it only
  shows its word on the map and writes it into the recording beside what the app's own rule did, so that
  a few days of ordinary driving can be graded before anything is quieted or un-quieted.
- **First replay, graded as written** (the eight recordings with the receiver in the order driven, the book
  written to text and read back between them, as the phone would between drives):

| Mark | Result | Verdict |
|---|---|---|
| No travelling router is ever called "always here" | Nine routers, none | Passed |
| "Moves" from the first reading on 80 of 100 later occasions | 18 of 23: 78 in 100 | **Failed**, narrowly |
| At least 4 of the phone's 40 router alerts carry "moves" or "always here" | 3 | **Failed** |
| The router the app keeps quiet although it travels is called "moves" | It was | Passed, **and withdrawn**: see the next point |

- **A mistake of mine, found by looking at where that router was heard.** It does not travel. The receiver
  passed it at one spot on six passes, at -61 to -71 and audible over half a mile of road each time, and
  caught it once more at -93 from another road 4,900 ft away. It is a strong router mounted beside a main
  road. The app was right to keep it quiet; the count above and the rule "a mile away means it moves" were
  wrong. The app's rule makes the same assumption but is fed only by the phone, which does not hear that
  far. The other eight routers were heard 2.6 to 11.5 miles from their strongest pass: those do travel.
  All three alerts in the third mark were this one router's. So the claim made before the build, that the
  receiver had caught the app quieting a vehicle, is withdrawn, and the fourth mark with it.
- **The rule, changed after seeing that** (so what follows is not a mark). A reading far from the kept place
  counts only when it is stronger than the router could be from that place: its best level there, less
  what open air takes off between 1,000 ft and where the car is. Open air is the best case for a far
  hearing. And a router met once and missing on three later passes is forgotten: it was a vehicle passing,
  and where it was met is not a place.
- **Second replay, with the changed rule.** The eight routers that travel are never called "always here".
  "Moves" is said from the first reading on 13 of 17 of their later occasions (76 in 100); of the other
  four, two were too faint or too near to say, one first meeting had been too short to keep, and one was
  met again where it had been before it left. Of the phone's 40 router alerts **none** carries "moves" or
  "always here": 30 were of routers the book had never met, 5 of routers with a place found once, 5 it
  could not say. The app's own rule kept 10 of the 40 quiet, from its 13 days of log.
- **The book after two days:** 99 routers: 93 with a place found on one day, 5 that move, one "sometimes
  here" (heard on 3 of 8 passes of its place in one evening), none "always here". No router was found at
  its place on two days 20 hours apart: the two days share few roads. Passes of kept places counted: 18,
  the router heard on 12.
- **For the map (idea 71's question, now in the order driven):** at the first reading of 59 of 263 hearings
  (22 in 100) the book already held a place within 1,000 ft, so the source could have been drawn there at
  once. Most of those are the way back along a road driven out a few hours before.
- **Verdict.** Safe, and it knows its vehicles. But on the evidence in hand it would not have changed one of
  the phone's alerts, and the owner's condition was that it must. The app's own rule already does the
  quieting, and the one case where the two disagreed was this idea's mistake.
- **Fate:** the engine stands in the repository with its tests (`PlaceBook`, 19 unit tests, and a replay
  test), wired to nothing. Nothing is stored on the phone that was not stored before, and no build was
  made. **What would bring it back:** days. The recorder already writes everything the book needs, so every
  ordinary drive with the receiver adds to a later replay; no build is needed for that. The two marks for
  later days stand as written. It earns a place in the app when a replay over more days shows it saying
  "always here" or "sometimes here" at alerts the app's own rule got wrong or had not yet learned.
- **A warning for the app's own rule:** its test "never heard a mile from the spot" must not be fed the
  receiver's hearings as they are. The receiver hears a strong router at nearly a mile.
- **The camera, for the record:** on the horseshoe drive the phone logged the named camera on the way back,
  and the experimental map showed it as an alert row. With two sightings at one spot the existing rule
  announces it ahead on the next pass.
- Private scripts, in `places`: `applog.py` (the app's log and a line-for-line port of its rule),
  `cam_wifi.py`, `witness.py`, `book_feed.py`, `book_grade.py`.

### 74. Timed replies on the receiver's word, built (idea 70 with the owner's yes)

**Status: method and marks written 26 December 2026 (late night), before the code was written or anything was
sent.** The owner's words on idea 70: "yes implement literally anything you can think of to improve it".

- **What:** the phone asks a source for a timed reply the moment the rear receiver hears it, and keeps asking
  while it is in reach. The receiver's line names the source and its channel, so the request is built from
  that line; the phone need not have scanned the source itself. (Until now a request could only be built
  from the phone's own scan result, which is seconds old: idea 9 failed on that.)
- **What is built on top, all at once at the owner's word:**
  1. *Whom to ask* (`AskPlan`, pure): sources the app's rules match come first; a source is asked while the
     receiver hears it at -76 or better on its own scale (-84 on the phone's, the weakest level at which a
     reply came standing still); both bands and every network of one box are asked; a source that does not
     answer is left alone until it is clearly stronger.
  2. *Distance into place* (`TimedFix`, pure): several timed distances taken from different points of the
     car's path give a place, with the distance off the road, which nothing else here gives. A router adds
     an unknown fixed length to every reply, so that length is solved for with the place. On a straight
     road the side stays open; where the path bends it does not.
  3. *Standing, oncoming or travelling along*: timed distances that fit no standing place mean the source
     moves; how fast the distance shrinks against the car's own speed says which way.
  4. *The phone's level at each reply* is set beside the receiver's for "ahead or behind" (idea 64), which
     had one phone hearing per pass to go on.
  5. *On the map*: the timed distance on the alert's plate and as a ring round the car; a timed place
     replaces the guessed one.
- **What it transmits:** timing requests to the sources named above, a few a second for as long as one is in
  reach. For alert sources that is what the app's own ranging already did once the phone had scanned them;
  new is that it starts on the receiver's word. **A test switch** (off at every start of the app, to be set
  only at a standstill) also asks ordinary routers: alert sources are too rare to grade anything on, and
  idea 70's "bring back" line named a road test on ordinary routers.
- **Marks for the first drive with it, test switch on** (the receiver cabled in; graded from the recording's
  ASK and ANS lines against the place a close pass of the receiver gives):

| Mark | Passes if | My guess beforehand |
|---|---|---|
| A request built from the receiver's line is as good as one built from the phone's own scan | Answered at least 0.8 times as often, on sources asked both ways (desk or road) | Passes |
| Routers answer when asked at once | At 20 mph or more, of sources that stay in asking range for 3 s or more, at least half give 3 or more timed distances | Uncertain; 4 in 10 |
| The distance is right | For sources then passed closely: a source's middle error within 50 ft for 70 of 100 sources, and 80 of 100 readings within 30 ft of their source's own middle | The spread passes; the middle error may not (the unknown fixed length) |
| A place from timed distances | Sources with 5 or more timed distances over 100 ft or more of driving: within 60 ft along the road of the close-pass place for 60 of 100 (needs 20 such sources) | Fails narrowly or too few |
| Standing sources are not called moving | Of ordinary routers with 5 or more timed distances, no more than 5 in 100 are called moving | Passes |

  Written down, not marked: how many alert-class meetings were asked and how many answered; the distance off
  the road the fit gives (there is no truth for it); answers by band and by how the request was built.
- **Built (26 December 2026, late night), and on the owner's phone in the experimental build.** New:
  `AskPlan` and `TimedFix` (pure Kotlin, `engine/location`), `ListenerRanger` (`engine/diagnostics`, the part
  that sends), and a timed path through `SourcePinBoard` and `DevPins`. 29 new unit tests; the whole suite is
  812 run, none failed.
  - *Where the build differs from the method above, changed before any request was sent:* of one box at most
    two networks go into a request, one on each band, not every network (three sources fit in a request, and
    one box should not fill it). Channels a phone has to share with weather radar, and the band above
    5.9 GHz, are heard and never asked.
  - *How a request is built:* from the phone's own scan result when it has one no older than 20 s, otherwise
    from the receiver's line alone (address, channel, width of the block, and the plainest frame such a
    network is sure to take). With the test switch on, a source the phone has also scanned is asked both
    ways in turn, which is what the first mark needs. Once per source the recording gets Android's own
    reading of how to tune to it beside this code's reading from the channel alone (ACFG), so a wrong block
    centre shows as a mismatch and not as a silent miss.
  - *In this build it takes over the app's own ranging:* alert sources the phone has scanned are asked here
    too, and their closing speed goes to the alert engine as before. The owner's "Wi-Fi ranging" setting
    switches it.
  - *The place:* searched on a grid along the car's path, coarse then fine (a grid cannot run away the way a
    step-by-step solver can on few, noisy distances). The router's own fixed length is held near zero with a
    spread of 50 ft: **an assumption, not measured.** A place needs four distances over 80 ft of driving that
    miss it by no more than 23 ft in the usual case. Which side is decided by comparing the place with its
    mirror image across the car's line: on a straight road the two fit alike and the side stays open.
  - *Moving:* "coming towards you" needs four distances over two seconds that shrink at least 13 mph faster
    than the car drove over that same stretch. A weakness found on review, before the first drive: the bar
    was first the car's speed now, and braking hard at a standing source ahead would have cleared it. A test
    for exactly that was added and passes with the fix.
  - *In the recording:* ASK (each request: how many sources, whether the receiver was live, whether the test
    was on, and per source how the request was built, its level, frequency and width), ANS (each answer:
    status, distance, its spread, level, attempts, the phone's own time stamp, how long it took), AFAIL (a
    request that failed whole), ACFG, ATEST (the test switch), TROW (what the map made of it each second).
  - **Checked on the phone:** the build installs over the old one with the owner's settings file unchanged
    byte for byte; a scan starts without a fault; the status line reads "0 of 0 answered", so the asking loop
    runs; the test switch appears at a standstill. **Not checked: that this phone gets an answer to a request
    built from a channel alone.** Nothing was asked: no source the rules match was in reach of the desk, the
    receiver was not cabled in, and the test switch, which sends to ordinary routers, was left for the owner
    to set.
- **The desk check, and what it overturned (26 December 2026, late night).** The owner set the test switch
  at a desk for about two minutes: six ordinary routers in reach, the receiver not cabled in, so the channel
  of each request came from the phone's own scan and not yet from the receiver's line.
  - *A request built from a channel alone is answered on this phone.* Built that way 98 of 111 were answered
    (0.88), built from the scan result 105 of 108 (0.97): 0.91 times as often, against the 0.8 the first mark
    asks. All of the shortfall is one router (10 of 20 against 20 of 21); the other five answered 0.96 of the
    time either way. No request failed whole. The first mark passes at the desk; the same from the
    receiver's own line is still to be shown on the road.
  - **Every reading is about two miles too long.** The six routers read 9,200 to 10,800 ft from a few yards
    away. A router that does not speak the timing protocol waits a fixed moment of its own before it answers,
    and this phone does not take that wait out. The extra length differs from router to router by up to
    1,600 ft, and for one router it holds within 6 to 37 ft. **The same is in the recordings of 22 and 23
    December, and was never looked at: the method above was written without one raw timed distance being
    read. That is the mistake of idea 73 again.**
  - *What that meant for the build on the phone:* the sender dropped every distance over 1,640 ft, so not
    one timed distance would have reached the map, and the fit held the fixed length near zero, so it could
    not have worked on them either. Nothing wrong was shown; nothing was shown at all.
  - *Also read off the desk:* two networks of one box answer within 9 to 34 ft of each other on the lower
    band, and 177 ft apart on one box's two upper-band networks, so networks of a box cannot be pooled. Two
    boxes of one make (one pair only) read within 20 to 47 ft of each other. For two routers the two ways
    of building a request read 30 to 40 ft apart (a different kind of frame), so one source has to be asked
    one way throughout. For a plain narrow channel Android names the channel's own frequency as the centre
    of the block and this code named none; corrected.
  - *How long a request takes:* one source in a request, a quarter of a second (**wrong for the road:
    half a second with the app scanning; see the second desk check below**); three, a second and a half
    (older desk recordings agree: two sources, over a second). Fewer frames per source save one part in
    seven of the time and make the scatter twenty times wider. So: one source a request, eight frames.
- **Reworked on those readings (the same night; a method changed after seeing data, and labelled so).**
  - *What a reading can and cannot say.* One reading says nothing. How fast the readings shrink is how fast
    the source comes nearer, whatever the extra length. A place needs the pass: before it the readings only
    fall, and a nearer place with a longer wait fits them as well as a further place with a shorter one.
    After it they fall and rise, and one place and one extra length fit them. **So timing gives no distance
    to a source ahead; it gives the closing speed at once, and after the pass the place, the distance off
    the road and, from then on, the true distance.**
  - *The sender:* readings go on whole. One source a request; up to three sources are followed, asked in
    turn; while a source the rules match is in reach nothing else is asked; one network of a box only.
  - *The place:* the extra length is solved for freely with the place. A place is given only once the
    readings have fallen and risen again by 33 ft and by three times what they miss the fit by, with two
    readings or more either side of the nearest; not when the best place lies at the edge of where it is
    looked for (readings that hardly change fit a place far off to the side as well as any); and only when
    the readings miss the fit by 20 ft or less in the usual case. Readings that miss it widely are left out
    of a second fit.
  - *The speed:* the middle one of the speeds between every two readings of the last five seconds, which
    one wild reading does not move.
  - *"Coming towards you":* seven readings over two seconds or more, all but one within 26 ft of one line,
    closing at least 18 mph faster than the car drove over the same stretch and by three and a half times
    what the scatter leaves open. Kept for eight seconds, since it stops being true as it passes. **A known
    limit:** a source met at motorway speeds is in reach for two or three seconds; it will pass unsaid.
  - *"Driving along with you", a new rule.* While the car covers a straight stretch, the reading of a
    standing source has to change by a least amount, the less the further off it stands, and no reply
    comes from further than some 980 ft. A source whose readings changed by less than six tenths of that
    least amount over 660 ft or more is not standing.
  - *"Moving" is gone.* Readings that fit no standing place were called movement. On the road, scatter
    alone does that (below).
  - *The screen:* no distance is shown before the router's extra length is known. Until then the plate
    reads "TIMED · 7 replies · closing 31 mph", and an alert without a place is headed "CLOSING 31 mph".
- **Replayed over the older road recordings** (`TimedFixReplayTest`, fed from private recordings: 465
  readings of 52 routers, 60 passes, 24 of them with five readings or more; the older engine asked seldom,
  so most passes are fragments).
  - The first rework said "coming towards you" of a standing router on the strength of one first reply that
    read 390 ft long, and "moving" of three routers whose replies jump by 100 ft from one to the next. Real
    readings carry such things: about one reply in fifteen is wild, either way. The rules above are what
    came of it.
  - As it stands the engine says nothing of 22 of the 24. **It gives one place:** a pass with 36 readings
    that fell 275 ft and rose 156 ft; they miss the fit by 9 ft, the place came two seconds after the
    nearest point and then held within 3 ft, and the router's extra length came out at 9,923 ft. **It says
    "driving along" once:** a source that answered over 1,680 ft of motorway at 65 mph while its reading
    changed by 111 ft, smoothly, at 5 to 8 mph. No standing router can do that; it reads like a vehicle
    slowly caught up with. There is no truth for either.
  - **These rules were set with these 24 passes in sight. The first drive is their first test.**
  - 823 unit tests run, none failed. New among them: readings carry a two-mile extra length throughout; no
    place before the pass; one wild reading neither makes a source come towards the car nor spoils a place;
    readings that scatter widely say nothing; a source slowly caught up with is "driving along"; a standing
    source far off the road, heard over a quarter of a mile, is not.
- **Marks for the first drive, as they now stand.** The five marks above are graded as written. The third
  will fail in its first half (a middle error within 50 ft) by two miles on every source: known now, and the
  mark is not moved. The fourth counts every source with five timed distances; sources that are given no
  place count against it. Added for the reworked method, **before any drive** (the truth for a place is the
  place a close pass of the receiver gives; the route goes out and back along the same road):

| Mark | Passes if | My guess beforehand |
|---|---|---|
| Enough passes give a place | Of sources passed closely with 8 or more readings, some before and some after the nearest point: at least half are given a timed place | Uncertain; 4 in 10 |
| A given place is right | Of sources given a timed place: within 60 ft along the road of the close-pass place for 80 of 100 (needs 10) | Passes |
| The same router twice | Routers given a timed place both on the way out and on the way back (needs 8): the two places within 50 ft of each other for 70 of 100, and the two extra lengths within 30 ft for 80 of 100 | The lengths pass; the places uncertain |
| One make, one length | Makes with 3 or more routers that were given a place: a router's extra length within 50 ft of its make's middle for 70 of 100 routers | Fails; 3 in 10 |
| No wrong words | Of standing sources (passed closely, by the receiver) with 5 or more readings: "coming towards you" or "driving along" for no more than 2 in 100 | Passes |
| The closing speed is right | Looks taken 100 ft or more before the pass of a source later placed within 30 ft of the road: the closing speed within 5 mph of the car's own for 70 of 100 | Passes narrowly |

  "One make, one length" decides whether a distance can be had from the first reply: with the make's length
  known beforehand, the reading less that length is the distance. That would mean keeping a short table of
  lengths by make between drives, which names no source and no place; it is asked before it is kept.
- **The second desk check, with the corrected build (26 December 2026, close to midnight).** Two minutes
  at the owner's desk with the test switch on: eleven routers in reach, the receiver not cabled in.
  - *Held:* 202 requests, one source in each; no source asked more than one way; no request failed whole;
    no fault; the centre of the block now agrees with Android's for every source.
  - **A correction: a request takes about half a second, not a quarter.** The quarter came from older desk
    recordings made with the app's scanning paused. With the scanning running, as it always is on the road,
    a request for one source took 545 ms in the middle case. So one source a request is no faster overall
    than three in one (a second and a half); what it gives is that a source the rules match gets every
    request, about two readings a second. "Coming towards you" needs seven readings, so three and a half
    seconds. A source met at 45 mph between the two cars is in reach for some six seconds, which is in
    time; at 65 mph and more the word comes as the source passes, or not at all.
  - *The kind of frame matters.* Asked by the channel alone with the older kind of frame, routers that
    advertise the newer kind answered 2 of 5 here and 10 of 20 in the first check; asked with the newer
    kind (the requests built from the scan) the same routers answered 9 times in 10. The channel does not
    say which kind a router takes, and a router that does not know the newer kind cannot answer it.
    **Changed:** the two kinds are tried in turn, the newer first, until one is answered, and that one is
    kept for the source (the two read some 40 ft apart, so they are never mixed). The ASK line of the
    recording now says which kind went out (v or h after C or CS).
  - *Nothing the phone reports gives a wild reading away.* Over both desk checks (364 readings of sources
    asked five times or more): the phone's own figure for the spread of a reading is under 3 ft for all but
    one of them, wild or not, and readings with all eight frames answered are wild as often as readings
    with three. One router on the upper band, at a weak level, gave readings in two clusters some 350 ft
    apart. So no reading is thrown out on arrival; the engine's own handling of wild readings stands.
- **What the test switch will catch on a street, simulated before the drive** (`AskPlanStreetTest`; a
  made-up street with a router every 32 ft of road, every number of it a guess of roughly the right size).
  A timed place needs a router asked both before and after the car is nearest. With three routers followed
  in turn at two requests a second, the plan as built follows a router through its whole pass 4 to 5 times
  a mile at 24 mph, 11 times at 15 mph and twice at 33 mph. Following two in place of three, and letting a
  router go once the car is past it, gave up to half as many again at 24 mph and fewer at 15 mph: within
  what a made-up street can say, so the rules were left as they are on the phone. What limits it is the
  number of requests a second, far more than which routers are picked. A source the rules match is not
  touched by any of this: it has every request to itself.
- **The first drive, graded (26 December 2026, close to midnight).** The horseshoe route out and back, 5.2
  miles in 15 minutes, the receiver cabled in and live for the whole of it, the test switch set at a
  standstill. The recording is whole and the app did not crash. 1,734 requests went out, each to one source.

  **The main finding: on the road a request is seldom answered.** Of the 1,734, 359 were answered (21 in
  100), 1,065 were not, and 310 failed outright. On a desk it was 9 in 10.

| The car | Requests (outright failures left out; *and, unsaid until 27 December 2026, the 231 requests with no position fix near them, of which 28 in 100 were answered*) | Answered |
|---|---|---|
| Standing | 89 | 52 in 100 |
| Under 15 mph | 178 | 29 in 100 |
| 15 to 25 mph | 550 | 23 in 100 |
| Over 25 mph | 376 | 18 in 100 |

  - *The 310 outright failures are one kind of channel:* a 2.4 GHz network that uses a block twice as wide
    (40 MHz). The phone refuses such a request within a hundredth of a second however it is built: 302 of
    302, the 9 that Android built from its own scan included. *(Corrected 27 December 2026: 302 of the 310.
    The other 8 were requests on plain 2.4 GHz channels.)*
  - *It is not the level.* Networks the phone itself had just read at -65 or better answered 31 in 100; at
    -76 to -85, 24 in 100. ***Wrong.** That was counted on the phone's own scan level, which is seconds old,
    and only for networks the phone had scanned. By the level the request was made on, the answered share
    falls from 35 to 4 in 100. See "A second outside audit" below.*
  - *It is not the phone's own scanning.* The answered share is the same at every moment between two scans
    (18 to 30 in 100, with no pattern).
  - *It is not a wrong channel from the receiver.* Its channel is the one in the phone's own scan for 1,492
    of the 1,493 networks both heard.
  - *It is all or nothing.* An answered request brings back all 8 of its frames in the usual case, at any
    speed. So more frames in a request would not help; fewer might cost nothing.
  - *It depends on the router.* Of 111 networks asked four times or more, 24 answered 6 times in 10 or
    better and 28 never. After an answer the next request to the same network is answered 46 in 100; after
    none, 17 in 100.
  - *The frame change holds standing still.* Before the car moved: asked by the channel alone 21 of 27
    answered, built from the scan 9 of 17.
  - *What it comes to:* 0.39 answers a second over the drive, with a middle of 20 boxes within asking range
    at any moment. 182 meetings of a network gave an answer; 122 of them gave one, 27 gave three or more, 5
    gave five or more, 1 gave eight or more.
  - *The simulation before the drive was wrong* by the one number it guessed worst: it took 6 requests in 10
    as answered. With 2 in 10 the test followed one router through its pass, not 4 to 5 a mile.

  **The marks, as written:**

| Mark | Result |
|---|---|
| A request built from the receiver's line is as good as one built from the phone's own scan | **Passed, on little.** 25 networks were asked both ways: 27 of 67 answered against 26 of 59, a ratio of 0.91 (mark 0.8). Over all requests at the same level, those asked by the channel alone were answered 0.6 to 0.8 times as often, but those are not the same sources |
| Routers answer when asked at once | **Failed.** Of 724 stays of 3 s or more within asking range at 20 mph or more, 11 gave three or more timed distances: 1.5 in 100 against the half that was asked. 635 gave none |
| The distance is right | **Failed.** The first half as known beforehand: every reading 9,800 to 10,500 ft too long. The second half too: 54 in 100 readings within 30 ft of their source's own middle against 80 (17 sources, 63 readings; measured against the place on the road, so the unknown distance off the road is in it) |
| A place from timed distances | **Not gradable.** 2 sources of the 20 it needs |
| Standing sources are not called moving | **Passed, on little.** 0 of 5 |
| Enough passes give a place | **Not gradable.** No source gave 8 readings. (With 5 or more: 2, of which 1 was given a place) |
| A given place is right | **Not gradable.** 1 of the 10 it needs. That one is right: 7 readings over 346 ft of driving at 9 to 21 mph; a place from the fifth reading on; 3 ft along the road from the place the receiver's close pass gives (345 hearings, best level -51); 57 ft off the road; it misses its readings by 5 ft and moved 25 ft between the fifth reading and the seventh; extra length 9,953 ft |
| The same router twice | **Not gradable.** None |
| One make, one length | **Not gradable.** None |
| No wrong words | **Held, on little.** 0 of 2 (0 of 5 with the sources not passed closely). Over all 296 readings of the drive the engine never said "coming towards you" or "driving along" |
| The closing speed is right | **Not gradable.** No look. A closing speed came out at all after 26 of 296 readings |

  **Alert-class sources on this drive:** two boxes in three meetings, all three raised by the receiver (idea
  75). They got 5 requests and answered none, at levels of -73 to -82 on the phone's scale, where ordinary
  routers answered one request in five to ten.

  **What it means for an alert source.** Asked alone it gets about two requests a second, and at the rate
  ordinary routers answered on the move that is one reading in two to three seconds. A place needs five
  readings with the distance seen to fall and to rise; "coming towards you" needs seven. A source met at
  speed is within asking range for a few seconds (idea 70: one alert meeting in six stays 3 s, 7 in 100 stay
  10 s). So timed replies give a place, and the distance off the road, for a standing source that answers
  well and is passed slowly, as the one router above; for a source that passes at speed they give next to
  nothing, and before the pass nothing in practice.
- **Fate: measured on the road, and weak there.** The engine did nothing wrong on the little it was given;
  the replies do not come. The feature stays in the experimental build as it is: outside the test it asks
  only a source the rules match, and it has said nothing false.
- **Bring back:** more answers a second. Three things are untried, none of them certain: asking a network
  on a double-width 2.4 GHz channel on its main half alone (a fifth of all requests fail outright today);
  fewer frames in a request (an answered request brings all of its frames back, so little is lost, and a
  request may then take less than its half second); and in the test staying with the one router that
  answers through its whole pass, so that one drive gives enough placed routers to grade the marks above.
  Beyond those: a radio that is answered more often on the move, which neither this phone nor this receiver
  is known to be.
- **Repaired after the drive (27 December 2026, the small hours); on the owner's phone since the same
  night** (installed over the old build at the owner's word, the settings file unchanged byte for byte; not
  opened since, so its first start is unchecked). Four small things. None of them changes when the app alerts.
  1. *The channel the phone refuses.* A network on a double-width channel at 2.4 GHz is asked on its main
     half alone (`AskPlan.asAsked`), and the request is then built by hand even where the phone has a scan
     result, because Android's own request names the wide block. Not checked: whether such a router answers.
  2. *Stay with the one that answers.* In the test the source that has just answered is asked alone for as
     long as it goes on answering. And any source that has just answered, a matched one too, is allowed four
     requests with no answer before it is left alone, where one that never answered gets two. On a made-up
     street that answers as the drive did (`AskPlanStreetTest`, six miles): asked in turn, as on the drive,
     no router is followed through its whole pass at 15, 24 or 33 mph; staying gives 5, 5 and 2. About one a
     mile, which is still few. Tried on the same street and left out because it gave no more (2 to 4):
     asking sources whose level is still rising first, and letting a source go once it is past its best.
  3. *Fewer frames.* In the test, while the car stands, every other request carries 3 frames in place of 8
     and says so in the recording (ABST), to learn whether a shorter request takes less than its half second.
  4. *What was spoken.* The recording now writes down each time the app speaks (SAID, with the alert) or
     plays a tone (TONE), so the marks of idea 75 about what is spoken can be graded from any drive.

  Whole suite: 828 unit tests run, none failed. **No further drive is asked of the owner for this idea.** An
  ordinary drive with the receiver records what the first and the fourth need; the second and the third
  only with the test switch on.

### 75. The receiver's hearings raise real alerts

**Status: method and marks written 26 December 2026 (late night), before the code was written.** The owner,
asked whether alerts that only the receiver hears should also speak: "yes obviously".

- **What:** a hearing of the receiver that the app's built-in rules match is handed to the app's own alert
  engine as if the phone had heard it, at the level a phone would have read. Everything the engine already
  does then applies unchanged: the owner's own weakest-signal setting, mutes, places kept quiet, sources
  only shown and never spoken, routers learned as mounted, the log. While the receiver feeds a source, the
  phone's own sparser and weaker hearings of that source are left out, so the two scales do not mix.
- **Why it should help:** on a close pass the phone gets one reading where the receiver gets eighteen, hears
  the source at all in 66 of 100 passes, and learns of it three seconds late.
- **The risk, said beforehand:** more alerts, some of sources further off than the phone would hear. The
  owner's weakest-signal setting bounds it. The app's test "never heard a mile from its spot" (idea 73's
  warning) is kept safe by the same bound: a reading faint enough to come from a mile is under it.
- **Marks for the first drive with it** (graded from the recording: the app's alerts, the receiver's readings
  and the phone's own scans are all in it):

| Mark | Passes if | My guess beforehand |
|---|---|---|
| Earlier | For alert meetings both receivers heard: the alert is up at least as early as the phone's own first hearing in 90 of 100, and 3 s earlier in the middle case | Passes |
| Nothing quiet is spoken | No alert is spoken for a source the app has muted or learned as mounted, or that its rules only show | Passes (it is the same engine) |
| Not a flood | Spoken router alerts per 10 miles no more than 3 times the count the phone's own hearings of that drive would have raised | Uncertain |

- **Built (26 December 2026, late night), in the same build.** A matched hearing of the receiver is turned
  into the very kind of hearing the phone's own scanner makes and put into the same queue, so there is no
  second alert path to keep in step. The built-in rules decide whether a hearing is handed over; the alert
  engine then matches it again with the owner's own rules, and those decide.
  - *Where the build differs from the method above, and why:* "while the receiver feeds a source, the phone's
    own hearings of that source are left out" could have lost an alert. The receiver's reading, brought to
    the phone's scale, can be under the owner's weakest-signal setting while the phone's own is over it (a
    source ahead of the car is nearer the phone). So a hearing is handed over only at or above that setting,
    and the phone's own hearing is left out only for the very network handed over within the last six
    seconds, not for the whole box. No alert the phone would raise by itself is lost by it.
  - The alert engine smooths and judges by time, not by count of hearings, so readings several times a second
    need nothing changed in it (checked in its code; Bluetooth already feeds it that fast).
  - The map-only rows for the receiver's matches are gone: what the alert engine makes of them is on the map.
  - *In the recording:* LFED, the moment the receiver begins to feed the alert engine a network.
  - **Not checked on the phone:** the receiver was not cabled in.
- **The first drive with the receiver cabled in, graded (26 December 2026, close to midnight; the drive of
  idea 74).** The receiver raised three alert meetings of two boxes. The phone itself did not hear either box
  once in the whole drive, so without the receiver none of the three would have been on the map. Each was on
  the map within a second of the receiver's first matched hearing. All three are of a kind the owner's rules
  only show.

| Mark | Result |
|---|---|
| Earlier | **Not gradable as written:** no meeting that both heard. What the drive shows in its place: 3 of 3 alert meetings were the receiver's alone |
| Nothing quiet is spoken | **Not gradable** (first written here as "held, as far as the recording says", which was kinder than the mark; corrected 27 December 2026). All three carry the "shown only" flag for their whole time on the screen, but the recording of this drive does not write down what was spoken, and no alert of a speaking kind was raised |
| Not a flood | **Held, emptily:** the receiver raised no alert of a speaking kind, and the phone's own hearings would have raised none |

  One of the three came from a single hearing at -97 on the phone's scale, which the owner's own
  weakest-signal setting lets through. Not seen on the road yet: an alert of a speaking kind raised by the
  receiver.
- **Fate:** on the phone and working. The speaking path waits for a drive that meets such a source; any
  ordinary drive with the receiver will do.

### 76. A driving screen for alerts only

- **What:** the owner asked for "a functionality information practical focused hud design that shows all
  positional information for actual alerts only", quick and crude, to drive with until the new design is in.
  The map draws alert sources only. Each alert has a plate with, in one fixed order: how far and which way,
  what it is, how its place is known, the range, the side and the distance off the road, the timed distance
  and how fast it shrinks, ahead or behind by the two receivers. The developer's counts leave the screen
  and stay in the recording.
- **Built (26 December 2026, late night), in the same build.** The blue signs for every ordinary source are
  gone from the map. Above it two short lines: the receiver's cable and the timed replies (asked and
  answered). The note on the car's own position stays, since every place hangs on it; the note that the two
  receivers cannot tell ahead from behind shows only when that is so. A timed distance is a thin circle
  round the car, broken while the source has no place; a place from timed distances is a dot in a white
  ring, drawn on both sides of the road while the side is open. An alert without a place still has a plate,
  with its timed distance and "ahead?" or "behind?" if either is known. The test switch of idea 74 is on the
  screen only while the car stands still, and is taken only then.
  **Seen on the phone** at a standstill with no alert showing; the plates were not seen with a real alert.
- **Fate:** built with ideas 74 and 75; a matter of taste and use, no marks.

### 77. Ask the source that is still coming first

- **Where it comes from:** the second outside audit (below). On the move the plan asks the strongest fresh
  source, and at a receiver in the back of the car the strongest is the one just passed. Looking back over
  the drive of idea 74, a source still coming nearer answered 39 requests in 100 and one already falling away
  16; two thirds of the requests on the move went to the second kind.
- **Who it serves, said plainly:** the test with ordinary routers (set by the owner's tap), which is the only
  way timed places can be graded, and the rare moment when more than three alert sources are in reach at
  once. **For one alert source alone it changes nothing:** that one is asked as before. What the finding says
  for an alert source without any change: its replies come mostly before the pass, which is when they are
  wanted, and few after it.
- **What the plan can know at the moment of asking** (hindsight it has not): the slope of the receiver's
  level over the last 4 s. Counted on the same drive before this entry was written, so already seen:

  | The receiver's level over the last 4 s | Requests on the move | Answered |
  |---|---|---|
  | Rising by 1 dB a second or more | 371 | 32 in 100 |
  | About level | 185 | 21 in 100 |
  | Falling by 1 dB a second or more | 154 | 16 in 100 |
  | Too few readings to say | 350 | 17 in 100 |

- **The rule:** a source is ranked by its level, plus 5 dB while its level rises by 1 dB a second or more,
  less 5 dB while it falls by as much. The slope is taken from the receiver's readings of the last 4 s, four
  or more of them over a second and a half or more; the phone's own scans do not count, they are on another
  scale. Everything else stays: a matched source first, one that has just answered next, one network of a
  box, and staying with the one that answers.
- **Marks, written before the count.** On that drive's 1,060 requests on the move, the sources the plan
  could have asked are rebuilt at each request and ranked by the new rule.
  1. Requests whose source is among the new rule's first three (the plan follows three) are answered at
     least 1.4 times as often as the rest, with 150 requests or more on each side.
  2. The same in each half of the drive taken alone: at least 1.2 times in both.
  3. The new rule would have sent at least one request in four to another source. Less, and it changes too
     little to matter.

  My guess: 28 against 16 in 100, and a third sent elsewhere. **This is not a blind test:** the table above
  was counted on the same drive, and what a replaced request would have brought is not known. Passing earns
  the rule a place in the test build. Its real grade is a drive: more answers a second on the move than the
  0.39 of the first drive.
- **Graded (27 December 2026), as written: failed.** The rebuilding put the source that was really asked
  among the present rule's first three for 540 of the 1,060 requests, and the count is made on those; for the
  other half the rebuilding does not know what the plan knew, which is a weakness of the count.

  | Mark | Result |
  |---|---|
  | 1. Kept requests answered 1.4 times as often, 150 on each side | **Failed on the number of requests.** Kept by the new rule: 137 of 464, 30 in 100. Sent elsewhere by it: 14 of 76, 18 in 100. The ratio is 1.6; the smaller side has 76 where 150 were asked |
  | 2. At least 1.2 times in each half | **Passed:** 1.5 and 1.7 |
  | 3. One request in four sent elsewhere | **Failed:** one in seven (14 in 100) |

  My guess of 28 against 16 was near; my guess of a third sent elsewhere was far off.
- **Why it changes so little.** The three sources the plan follows are the three strongest, and of those
  three only one in six is falling at the moment of asking. "Two thirds of the requests went to sources
  already behind the car" is true looking back over 15 s either side; at the moment of asking the level has
  not yet said so. Looked at after the grade, so worth less: with 10 dB in place of 5 the rule moves one
  request in five, and with 20 dB one in four, each time from a kind answered 16 to 18 in 100 to a kind
  answered 31 or 32. Over all requests that is about a tenth more answers.
- **Fate: not built.** It failed its marks, and at its best it would add about a tenth.
- **Bring back:** something that says ahead or behind at the moment of asking, before the level turns. The
  two receivers compared (idea 64) would be that if it held from drive to drive, and it did not; a receiver
  at the front of the car would.

### 78. Take the backward lean out of every pass place

- **Where it comes from:** the same audit. A place read off the levels of one pass lies behind the true one
  along the direction of travel, and the audit proposed to move every such place forward by about 20 ft.
- **What is known, from counts made before any mark was written, so none of it is a test:** on the four
  drives it was measured on, the lean was 11, 27, 19 and 32 ft a pass. Taking from each drive the average of
  the other three leaves 15, 6, 4 and 13 ft: better on three drives, worse on one. The first audit's test of
  a fixed length failed for the same reason: the lean is real and it is not one number.
- **What it would buy:** a place is some 40 ft from the truth in the middle case, most of it chance. Taking
  20 ft of lean out of that moves the middle case by a few feet.
- **Fate: not built.** It adds little, and a wrong length makes a drive worse.
- **Bring back:** knowing why the lean differs from drive to drive. The likeliest cause is where the
  receiver sits in the car, which changed between drives. One car and one fixed spot for the receiver over
  three drives would show whether the lean is then one number.

## An outside audit of the live-feed work (26 December 2026)

After the first two drives on the live feed were graded, the owner had the whole of this work attacked by a
second AI system from another maker, told to act as a hostile reviewer: the code, this record, the numbers and
the recordings, with a free hand to propose improvements. Its report has 20 findings and 17 ideas. It is another
machine's work, so nothing in it was acted on before it was checked here. Most of it held. Its most alarming
finding rested on code that does not exist. What follows is what held, what did not, and what was changed.

### What held, with the check made here

1. **Most of the router's "patrol" alerts were not about patrol.** The app's rules also match a router of a
   common make whose network name is a fleet's, a fire engine's or an ambulance's, but only to show it: the app
   never speaks such a match. The map worded every match by its category, so all of them read "Patrol router".
   Counted here by running every router hearing of both drives through the app's own rules: 73 of the 122 boxes
   matched on the evening drive and 45 of the 63 on the late one are of the show-only kind. So "about eight times
   as many alert sources as the phone" was wrong as a statement about patrol: counted as the app would alert it
   is 49 against 16, three times. *Changed:* a row now says what the rule says ("Fleet router, not patrol",
   "Fire or EMS router, not patrol"), and rows about patrol come first (`ListenerAlerts`).
2. **A place was called better than it is.** "Good to about 35 ft on fast road and 17 ft in town" halved the
   distance between the places the two directions of travel give one source. Halving is right only if all of
   that distance were a lean; the part that is chance must be divided by 1.4. Made again here from the 589
   sources passed closely that were also passed in the opposite direction: the two places lie 66 ft apart in the
   middle case (91 ft over 45 mph, 56 ft under), of which a backward lean is 11 ft per pass on the evening drive
   and 27 ft on the late one. That makes one pass's place wrong by about 45 ft in the middle case: about 30 ft
   under 45 mph, about 60 ft over. Against the point half way between the two directions the place is within
   60 ft in 72 of 100. All of this is along the road, after the pass; nothing here measures the side.
3. **The approach range was graded against itself.** The range that is shown while a source is still coming up
   (idea 63) was judged against the place the same pass gives in the end. For the same 589 sources, at 200 ft
   short the range held that place in 70 of 100; the place the opposite pass gives, which the range had no part
   in, in 58 of 100; the point half way, in 68 of 100. At 100 ft short: 90, 78 and 87. So the mark of 70 at
   200 ft is not safely met, and "82 of 100" was too high. The range is still far better than none (11 of 100
   without it), and it holds roughly two times in three at 200 ft and six times in seven at 100 ft.
4. **The late drive was not a blind test, and its last twenty minutes had no good positions.** Its grades were
   computed before the rule it was to be judged by was committed. And in its last recording the phone's own
   position was good to 281 ft in the middle case, 98 of 100 fixes worse than 164 ft, with three and a half
   minutes at motorway speed without any fix: the sky's signal was 10 to 15 dB down, as if the phone had not been
   back at the windscreen after the app was restarted by hand. The map drew places through all of it and said
   nothing. *Changed:* the map now says "POSITION ROUGH" with the figure, or "NO POSITION", above the road
   (`roughFixM`). The late drive's worse figures in the tables above are partly this.
5. **Why the fifth stop of the app lasted 23 minutes.** The first four came after long runs, and the system
   started the app again within seconds. The fifth came 24 seconds after the fourth; an app that stops twice in
   a row is not started again until its owner opens it. *Changed:* besides drawing nothing without room, the
   map's drawing now runs inside a guard, so a fault in it costs one frame and a line in the recording, never the
   app.
6. **"Live" meant "a reading in the last five seconds".** On empty road the router hears nothing for longer
   than that while the cable is as good as ever, and each time the map fell back on the phone's own hearings,
   which are three seconds late, in the middle of a pass. *Changed:* every line the router sends counts, its
   time signals too. One gap of 18 s on the evening drive, at 5 mph shortly before the hub was unplugged, was a
   real drop of the link and not empty road, as the table above has it.
7. **"Travels with you" is not reliable either way.** The older rule, heard without a break over 900 m, was
   written for a phone. The router heard a source without a break over more than 900 m 167 times on the two
   drives, and at least 72 of those stood: the car met them again at the same place on the way back. Such a
   source lost its place and its dot. None of the rows shown as alerts was hit, by luck. *Changed:* for the
   router's hearings the rule needs two miles (`withCarDenseM`); beyond that, 19 passes, one of which stood.
   The newer rule, a mile of steady level, the audit found to miss 10 of 11 vehicles that truly rode along for
   a mile or more, and to name four standing sources at the edge of hearing among its eight labels on the late
   drive. Not checked again here and not changed: the row carries a question mark, and the label should be
   treated as a guess until it is replaced (see the ideas below).
8. **The router's own storage.** Left listening on the desk for eight hours, its built-in storage filled, the
   script that saves the log stopped, and with it the trimming of the copy in memory, which would have filled in
   a few more hours. *Changed on the router:* saving stops when storage is nearly full but trimming goes on, and
   room for a new power-up is made by deleting the oldest power-up's logs by number, since the router has no
   clock and file dates say nothing.
9. **Smaller faults, all changed.** The recorder handled every Bluetooth broadcast on the thread that draws the
   screen, behind two locks; it now does that work on its own thread. A line from the feed could be of any
   length; it is cut off at 600 characters and the connection made afresh (`ListenerFeed.readLine`). A source
   once heard by the router kept the router's wide range on later passes heard by the phone alone. The made-up
   sample map could be switched on by a long press at any speed; now only at a standstill. One test asserted
   something that is always true. The developer's map exists only in the owner's own edition now: the edition
   for the store withholds a patrol source's distance below 10 mph, and the map must go through that guard
   before it moves there.
10. **A gap in the earlier analysis, wider than the one already noted.** The script that reads the router's own
    log skipped every reading whose channel is written with a letter (a 40 MHz network), 6 to 7 of 100 readings,
    besides the wide 5 GHz ones. The app's own reader never skipped either. The counts of idea 59 and the check
    of the link against the router's log were made with that script. Fixed in the script; the earlier counts
    were not made again.
11. **On how the marks were set.** Several marks in this record were written when the recording they are judged
    on already lay on disk. "Written before" here has always meant before the result was computed, never before
    the data existed. A reader should weigh those marks accordingly; the audit is right that this is weaker.

Not checked at first and taken as the audit's word: that the phone's advantage of about 5 dB towards the front over
the router (ideas 59 and 62) was there on the afternoon drive and gone on the two night drives, which points to
where the router sat in the car. *(Checked the same day, once the owner had answered: idea 64. It holds.)* That would also explain the backward lean: a router that hears better towards
the front puts a source behind where it is. The owner is asked where the router sat.

### What did not hold

- **"The map silently threw away 98 of 100 positions in the last recording through a gate at 164 ft."** There is
  no such gate in the code. The fault was the opposite one (4 above): the map used every rough position without
  a word.
- **"Trim the channels the router cannot use from its scan list."** The list already holds none.
- **"The router's own networks may send for eight seconds at every start-up."** Both radios are switched off in
  the router's stored settings and stay off until the listening script puts them into listen-only mode; checked
  on the router.
- **The cause it gave for the poor reception**, the power supply in the car: the same power state was present
  earlier that night with normal reception.

### A test made on the way, with its rule written first

If the backward lean were a fixed length it could simply be taken out. Rule, written before the split was read:
take the lean from the evening drive, move every place of the late drive forward by it, and adopt it only if the
late drive's lean then comes within 15 ft of nothing and its two directions come closer together. My guess: a
lean of about 23 ft, and it passes. **Failed.** The evening's lean is 11 ft and the late drive's 27 ft; with 11 ft
taken out the late drive still leans 16 ft per pass. The lean is real and not one number, so nothing was put
into the engine for it.

### The audit's ideas, as they stand

Recorded as proposed; none is built. In each case the question is what it would add to knowing where a source is.

| Idea | Adds | Judgement here |
|---|---|---|
| A second receiver at the other end of the car, or the router moved to the back on a longer cable | Ahead or behind, before the pass | **The strongest lead; now idea 64, tested on the afternoon drive.** It is the one thing the approach cannot be given by one receiver (idea 62 failed on exactly this), and the afternoon's 5 dB says the car's body does the work. Needs the owner to say where the router sat, then one ordinary drive |
| Standing, coming towards you, or riding along: one rule from how fast the level rises and falls against the car's speed | Replaces both "with you" rules; says which sources are worth a place | Worth building next; can be made and judged on the recordings in hand |
| Weigh the hearings near the top of a pass more, and take the place from a fitted curve | Takes out part of the lean and of the chance error | Worth trying on the recordings in hand; the failed test above says a plain shift is not it |
| A range that shortens with the car's speed | A shorter, truer range in town | Small; noted under idea 63 already |
| After a drop of the link, the router sends what was missed | No holes in a pass | Small and safe |
| Side of the road from the two directions of travel (idea 56) | Left or right, for sources passed twice | The audit found it works on straight road; only for the way back |
| Read how long a source has been switched on, and how many devices are joined to it, from its broadcasts | What kind of thing it is: a vehicle started minutes ago against a building's router | New information of the kind the owner asked for. Needs a capture program on the router that it does not have |
| One tool in the app's own language for all grading | No more differences between the scripts and the engine | Would have prevented four of the faults above |
| One display to glance at | Safe use | Belongs to the screen redesign |
| Power into the hub, so the phone charges while linked | Longer drives | The owner's choice of hardware |
| A faster listening loop | More hearings per pass | The loop is already near what the radio allows; small |
| A five-minute loop with a second phone as a known source | Ground truth | Only if nothing else decides a question |
| Road shape from a public map; height from the air-pressure sensor | Which road a source is on; which level | Larger; the app has a road lookup to build on |
| More small receivers; antennas set apart | Direction directly | Hardware |
| Direction from the phase of the signal; shadows cast by vehicles; listening to raw radio energy | Direction, presence | Not possible with this router's radio as it is driven; recorded as wild |

## A second outside audit, before the push (27 December 2026)

A second outside audit went over the 41 commits made since the first one: ideas 64 to 76. It was read-only,
ran on about half the budget of the first, and gave 13 findings and 10 ideas. Its report is private. As before,
every finding was checked here against the code and the recordings before anything was changed. Nine held in
whole or in part. Four did not. One fault that it did not name was found while checking.

### What held, with the check made here

1. **The test switch outlived the scanning it was set in.** It was cleared only when the app's process ended.
   Stopping and starting the scan, or opening the app again while it was still in memory, left it on, and it
   could not be cleared while moving. *Check:* by reading the code. *Fixed:* it is cleared whenever asking
   starts or stops; clearing is taken at any speed; setting needs a standstill that a position fix of the
   last ten seconds confirms, where it used to trust the last fix however old.
2. **A timed reading was filed at the newest position fix, not where the car was.** On the road an answer
   comes between two fixes, and the car was left at the earlier one: up to a second of driving behind.
   *Check:* a new test at 34 mph put the timed place 36 ft behind the true one on the old code. *Fixed:* the
   car is carried on from the newest fix at the pace and in the direction of the last stretch. The one place
   reported from the first drive (idea 74) was made afterwards with the car's place taken between fixes, so
   it stands; the phone itself would have been off as the test shows. No timed place has been on the phone's
   screen on any drive so far.
3. **"It is not the level" was wrong, and "at its end" was too early** (idea 74). Counted again here:

   | Level the request was made on (the receiver's, on a phone's scale) | Requests | Answered |
   |---|---|---|
   | -65 or better | 397 | 35 in 100 |
   | -66 to -70 | 359 | 32 in 100 |
   | -71 to -75 | 326 | 20 in 100 |
   | -76 to -80 | 261 | 15 in 100 |
   | -81 to -85 | 81 | 4 in 100 |

   And a thing neither of us had counted until the audit did: **whether the source is still ahead.** Taking
   the receiver's level in the 15 s before and after each request to say whether the source was still
   coming nearer:

   | While the car moves | Requests | Answered |
   |---|---|---|
   | Source still coming nearer | 216 | 39 in 100 |
   | Near its strongest | 194 | 25 in 100 |
   | Source already falling away | 650 | 16 in 100 |

   The same holds at every level (at -71 to -77: 45, 12 and 11 in 100). Standing there is no such difference.
   The phone sits at the front of the car and the receiver at the back; a source behind the car is strong at
   the receiver and out of the phone's reach. **Two thirds of the requests on the move went to sources already
   behind the car.** The plan asks the strongest fresh source, and at the back of the car that is the one
   just passed. This is in-sample, one drive; it is the ground for idea 77.

   Also true as the audit said: 8 of the 310 refused requests were on plain channels; and the 231 requests
   with no position fix near them were left out of the table by speed without a word. Not reproduced: its
   figure of 10 in 100 for networks the phone had not scanned (here 23 in 100, against 27 for scanned ones
   asked the same way). The phone's own level lay 2 dB (2.4 GHz) and 9 dB (5 GHz) under the level the
   request was made on, for networks it could hear at all, so the receiver's lead over the phone in this
   car is larger than the 8 and 5 dB the feed takes off. Left as it is: the map's tables rest on those two
   numbers.
4. **"Ahead or behind" (idea 64) did not hold on the next drive.** On the horseshoe drive the phone read 2 dB
   under the receiver for a source ahead and 7 dB under for one behind; on the same route three hours later,
   2 and 2.5 dB (448 comparisons). A cut set on the first half of that drive is right for 51 in 100 of the
   second half. The cause was not found; the comparisons that came from timed answers are not it (16 of the
   448). **The guard held:** the app's own running check called the two alike for the whole drive and the map
   showed no guess. So the guess stays, behind its check, and the claim "right for 74 in 100" comes down to:
   on some drives, and the app can tell which.
5. **A request that never called back was not counted as a failure,** so a source that cannot be reached
   could have been asked again and again; and the phone's scan list was not gone through again when a new
   alert came up, so such a source waited for the next scan. *Check:* by reading. Neither happened on the
   road: all 1,734 requests called back. *Fixed.*
6. **Channels at the edges.** The rule "sources on radar channels are heard and never asked" looked at the
   main channel only, so a 160 MHz block that starts on channel 36 would have been asked across radar
   channels; and the top of 2.4 GHz and of 5 GHz counted as free. No such request was sent on the drive.
   *Fixed:* channels 1 to 11, 36 to 48 and 149 to 165 only, and a wider block is narrowed to the part inside.
7. **The first kind of frame tried.** At 2.4 GHz the newer kind was tried first, where Android itself would
   choose the older for 97 of 166 scanned networks. The kind Android would choose was answered a little more
   often (41 against 35 in 100, and 27 against 20), a small difference on few requests. *Changed:* Android's
   own choice first where the phone has scanned the network, else the older kind at 2.4 GHz. Not taken: a
   third kind at 5 GHz, which Android itself chose for none of the 48 networks there.
8. **Three grades in this record were kinder than their marks,** and are corrected in place: idea 64's second
   mark (my own script printed "failed"), idea 75's "nothing quiet is spoken" (not gradable: the drive did
   not record speech), and idea 74's table by speed (231 requests left out unsaid). And a plain statement
   that was missing: for ideas 64 to 69, 72 and 73 the marks were written and committed minutes before the
   count, on recordings that were already on the laptop and partly known from earlier work. Such marks keep
   a bar from being moved after the count. They are not blind tests; only a mark written before a drive is.
9. **A call that needs a newer Android** was not guarded (it was caught, at the cost of every answer on an
   older phone), and numbers that are not numbers were not turned away at the door. *Fixed.*

### What did not hold

- **"The receiver often gives no name for a network that has one, so a fleet's or a neighbour's router is
  spoken as a patrol alert."** The receiver's nameless networks are nameless on the phone too. On four
  drives, of about 5,000 networks each, 1 to 4 were named in some readings and nameless in others; and of
  the networks the rules know by address, 59 were nameless at the receiver, none of which the phone scanned
  at all (weak, two readings each in the middle case). A hidden network of a make the rules know alerts by
  the app's own rule, from the phone as from the receiver.
- **"The memory figure of 83 in 100 rests on four filters; the true figure is 67 to 69."** The four are the
  mark's own wording, written first: a box counts when the map drew it ahead and a pass then gave a place to
  compare. The audit's lower figure is made with places from its own simple method, not the engine's. Two of
  its points are fair and were missing here: the truth in that mark is the same receiver's next pass, which
  leans the other way (idea 78 takes that up); and **no alert has yet been drawn from memory on any drive**:
  all 127 alert rows of the horseshoe drive were live ones.
- **"The driving screen breaks the two-second glance: the list of alerts opens under the map."** That list is
  the app's own, with its mute and keep-quiet controls, and it is left as it is on purpose until the new
  screen design goes in. A judgement, noted for that design.
- **"The place search can stall the app while it holds a lock."** A search is a few thousand distance sums,
  made again only for a source whose readings changed; five sources of the whole drive had enough readings
  for one.
- **"The phone's model name is in the branch's history."** It is in six files and two commit messages of the
  main branch already. And "alerts raised by the receiver reach the app's log and its learning of routers
  that are always in one spot": that is how idea 75 was built and recorded; the owner is told again.

### A fault found while checking, which the audit did not name

A hidden network can send nothing for a name, or zeros. The receiver writes the zeros out as text, and the
rules took that text for a name someone had typed: a hidden router of a make they know would have been shown
as a fleet's and never spoken, and the phone's own hearing of it, which reads it rightly as hidden, would
have been left out while the receiver fed it. That is the opposite of what the audit feared, and the worse
direction: a missed alert. **It had not happened:** of 831 such networks on ten recordings, none is of a make
the rules know. *Fixed* in the feed: a name is turned back into what a phone gives, byte for byte.

All of the fixes: three new tests, each seen to fail on the old code; 831 unit tests run, none failed.

### The audit's ideas, as they stand

| Idea | For the map | Where it stands |
|---|---|---|
| File a timed reading where the car was; a sounder first frame kind | Timed places not a second of driving behind | Done (2 and 7 above) |
| Ask sources that are still ahead first | Twice the answers on the move, and they are the ones before the pass | Idea 77: failed its marks. At the moment of asking the plan cannot tell; about a tenth more answers at best |
| Take the backward lean out of every pass place | Every place some 20 ft nearer the truth | Idea 78: not built. The lean was 11 to 32 ft on four drives, so one length helps three and hurts one, and it would move the middle case by a few feet |
| Mark scripts frozen before a drive; a half-minute desk check of a new recording line | Fewer wasted drives | Taken as a habit |
| How long a source has been switched on, which every beacon carries | A vehicle's router restarts with the ignition, a mounted one runs for weeks: vehicle or fixed, at the first hearing | Idea 18 was dropped because a phone does not show it. The receiver's scan command does not show it either (checked 27 December 2026); it needs a capture program on the router, as the first audit's table says, which the owner has set aside |
| What kinds of frame a router knows, from its beacon | The right frame at the first request | Small beside the step above; with it |
| Shorter requests on the move | More requests a second | The test of 3 frames standing is on the phone; no reading yet |
| Level per antenna of the receiver; a second receiver at the front on one clock | Direction in a fraction of a second | Hardware or a different driver; a second receiver was put aside by the owner before |

## Prior-art searches for the radar ideas (23 December 2026)

Thirty-eight web searches. Two forums refused automated reading, so claims from them rest on
search summaries; closed apps were not installed; patents were found through web search, not a
systematic claims review.

1. JBV1 Valentine One app raw signal strength ramp graph
2. Uniden R8 Bluetooth protocol reverse engineered GitHub
3. Highway Radar app Uniden R8 signal strength graph tracking sources
4. V1Driver iOS Valentine One signal ramp plot raw strength log
5. radar detector patent signal strength rate of change estimate time until encounter radar source
6. patent radar detector classify signal source moving or stationary based on vehicle speed and signal history
7. Highway Radar Android signal strength chart raw strength alerts update changelog
8. rdforum JBV1 moving radar source pacing same direction K band detect "traveling with you"
9. radar detector app alert "moving source" police car following you detected same direction feature
10. JBV1 frequency drift box combine alerts same source tracking "drift" mute persistence
11. Valentine One Gen2 V1connection app raw signal strength graph front rear hex values ESP specification
12. radar detector countdown distance to radar gun from signal strength ramp app seconds to source
13. Escort Drive Smarter app radar signal strength graph distance to radar Redline 360c MAX 3
14. Radenso DS1 Theia signal strength raw value app track radar source moving stationary AI
15. Theia radar detector AI identifies moving radar source "same direction" car pacing you blind spot tracking signal over time
16. Cobra iRadar app radar detector signal strength graph Drive Smarter Road Scout 2025 threat tracking
17. Whistler radar detector Bluetooth phone app signal strength
18. Stinger radar detector app VIP card signal strength graph Bluetooth remote radar receiver phone
19. Uniden R/TACH app Uniden R8 official Bluetooth app features signal strength
20. Google Patents radar detector track emitter frequency drift treat as same signal source lockout frequency window intermittent signal
21. patent police radar warning receiver predict time to arrival from increasing received signal power inverse square vehicle speed distance to transmitter
22. academic paper estimating distance to roadside radar emitter from received signal strength moving receiver passive localization time-to-go signal amplitude
23. Escort patent radar detector automotive radar false alert determine source traveling same direction as vehicle signal duration GPS distance traveled
24. Highway Radar Book custom processing rules radar signal tracking duration signal strength trend "tracked" frequency tolerance
25. "signal graph" raw signal strength by antenna radar app 0.9.66 released rdforum
26. rdforum app idea estimate distance to cop from signal ramp rate "time to" radar source countdown JBV1 request
27. patent vehicle radar detector determine whether radar source is moving with vehicle signal persists while vehicle travels distance mute mobile false source
28. V1connection LE app features logging signal strength record playback alerts Valentine Research app
29. "moving mode" radar detector BSM filter signal stays with you for miles muted as vehicle following you Valentine One "K Verifier" OR "Traffic Monitor Filter" tracking same source
30. github radar detector android app signal strength chart time to source estimate Valentine One ESP library raw strength plot
31. radar detector patent "rate of increase" of signal strength alert approaching police radar ramp rate determines warning urgency "time to intercept"
32. Uniden R8 third party app Android 2026 Radar-Auto OpenRadar signal history graph source tracking raw strength "R8"
33. JBV1 feature "ramp" rate distance traveled alert log "moving" source detection same frequency re-acquired grouping V1 alerts JBV1 "persistence" drift +/- MHz
34. passive ranging using rate of change of received signal amplitude radar warning receiver patent time-to-go from power increase own velocity
35. radar warning receiver patent emitter track association frequency drift tolerance dropout coasting track same emitter
36. Genevo OR K40 OR Cobra Road Scout app radar alert shows estimated distance to police radar signal not crowdsourced signal strength
37. JBV1 alert track time duration same bogey "tracked" distance "mi" overlay radar alert how far since first detected app V1Driver bogey tracking across drift
38. Vortex Radar "signal strength" graph Highway Radar percent raw signal Uniden R8 priority alert history chart review

## Prior-art searches for the hearing meter (23 December 2026)

Run by a separate search agent; 43 searches. "Not found" means not found in these searches.

| Part of the idea | Result | Closest thing found |
|---|---|---|
| Working out a listener's own share of broadcasts caught from the pace of bystander devices | Partly | Estimating a device's pace from the gaps exists (Home Assistant's `habluetooth` library, nRF Connect, a Broadcom patent US8737917 that uses it to narrow the scan window). None turns it into the listener's own share caught. The mathematics of finding a period from sparse timing data is established in radar signal processing (Sadler and Casey; Sidiropoulos and others). For Wi-Fi, counting an access point's regular beacons to estimate a sniffer's losses was published in 2007 (Mahanti and others) |
| A live "how much Bluetooth am I hearing" reading in an app | Not found | Scanner apps show counts and signal strength. One method needs a sequence number sent by a cooperating device |
| A stated chance of missing a passing device, from a live measurement | Not found | The theory exists in papers on detection within a dwell time; no app feeds it a measured share |
| Loss of Bluetooth listening during audio streaming to a car | Partly | Reported in forum posts without measurements (one for car audio on other phones, where an ordinary speaker did not cause it). One report says turning off the phone's audio hardware offload helped partly. No measurement near the factor of forty found here |
| Reception measured with known test transmitters | Found | Several studies with their own transmitters; none uses bystanders |

Queries:

1. BLE advertisement reception ratio estimation passive scanner
2. estimate BLE advertising interval from received timestamps multiples of interval packet loss
3. Android BLE scan results drop while A2DP Bluetooth audio streaming
4. BLE scanning classic Bluetooth A2DP coexistence scan starvation measurement
5. Android BLE scan efficiency measurement app advertisements per second "scan performance"
6. patent determining Bluetooth scan effectiveness quality indicator advertisement reception rate display user
7. exposure notification BLE scan reception probability measurement beacons Google Apple contact tracing packet reception ratio smartphones
8. BLE neighbor discovery latency model advertising interval scan window scan interval discovery probability within dwell time
9. Wi-Fi Bluetooth coexistence Android phone BLE scan missed advertisements Wi-Fi traffic measurement study smartphones
10. github Android BLE scanner stops receiving advertisements when music playing Bluetooth headphones issue
11. Android issue tracker BLE scan slow when connected to car Bluetooth audio few results AltBeacon A2DP beacon detection
12. estimate scanner sniffer capture ratio from periodic beacons of bystander devices self-calibration crowd counting BLE
13. Wi-Fi beacon frames passive packet loss estimation capture completeness sniffer periodicity estimate missed frames
14. nRF Connect advertising interval estimate how calculated missed packets scanner app
15. app "scan health" OR "scan quality" Bluetooth tracker detector AirTag scanner shows how reliably scanning
16. AOSP ScanManager downgrade scan mode A2DP active BLE scan window interval Bluetooth stack connecting profile
17. Nordic DevZone Android phone not receiving advertisements during music streaming A2DP scan miss rate
18. "A2DP" "BLE scan" interference beacons car audio iOS iBeacon detection delayed while streaming music
19. tracker detection app probability of missing device dwell time shown to user Bluetooth detection likelihood surveillance camera detector app
20. scan duty cycle estimation from inter-arrival times of advertisements "scanning duty cycle" infer receiver losses smartphone without reference beacon
21. patent scanning device estimates advertising interval of neighboring BLE devices determines missed advertisements adjusts scan window coexistence
22. Google Patents measure scan success rate Bluetooth low energy scanning using ambient advertisements from unknown devices adaptively coexistence A2DP
23. arXiv inferring BLE advertising intervals in the wild from smartphone scans lost packets greatest common divisor estimator
24. estimating period of periodic signal with missing observations sparse noisy timing data PRI estimation Bluetooth Sidiropoulos modified Euclidean algorithm
25. habluetooth advertisement_tracker learn advertising interval Home Assistant Bluetooth scanner
26. BLE scanner app shows packet reception rate percentage missed packets sequence number RuuviTag reception statistics gateway
27. Android Bluetooth audio playing BLE scanning very slow reddit OR stackoverflow "while playing music" beacon scan results few
28. issuetracker.google.com BLE scanning performance degraded when A2DP audio playing Pixel
29. Leith Farrell contact tracing Bluetooth received packets measurement Android scanning every few minutes reception rate GAEN scan instantaneous 4 seconds probability of detection
30. Samsung developer forum cannot find nearby BLE beacons when streaming Bluetooth audio in car Galaxy
31. patent BLE scan window during A2DP streaming 23 ms beacon scanning short slots audio gap not noticeable
32. "Flock" OR "AirTag" detector open source ESP32 probability of catching beacon as you drive past dwell time advertising interval miss probability
33. Waze beacons BLE tunnel reception while music streaming car Bluetooth phone scanning problem OBD BLE drops A2DP Android measurement packets per second
34. "Bermuda" OR "Home Assistant" Bluetooth proxy scanner reception percentage per scanner advertisements missed statistics "advertisement monitor"
35. Bluetooth roadside detection probability moving vehicle speed advertising interval contact time BLE scanner analytical "probability of detection" passing
36. BLE scanner app live advertisements per second meter radio health indicator "scan rate" app Play Store Bluetooth receive performance
37. radar detector companion app BLE Highway Radar OR V1 scanning body camera Axon detection Bluetooth audio car reduces detection warning users
38. smartphone BLE scanning loss during WiFi scanning measurement beacons percentage Android experiment classic Bluetooth connection reduces received advertisements by factor
39. contact tracing app Bluetooth headphones music streaming reduces exposure notification detection scanning loss study
40. "Smartphones & BLE Services: Empirical Insights" beacon miss rate scan interval Android, and "Connection-less BLE performance evaluation on smartphones" method
41. "BLE" "while streaming A2DP" advertisements received percent measured ESP32 coexistence scan loss numbers packets dropped
42. A query in Chinese for lost Bluetooth broadcasts while a phone plays music over Bluetooth
43. software "estimate packet loss" from advertising interval gaps BLE unknown devices github "capture ratio" sniffer advertisements missed estimate per device
