# Next feature: handoff

Written 23 December 2026 for the session that takes this work further. Read
`docs/next-feature/IDEAS.md` first: it holds every idea, its test and its measured result.

## Where things stand

- **Newest of all (27 December 2026, midday): a second outside audit, checked.** It covered the 41 commits
  since the first audit (ideas 64 to 76). Nine of its 13 findings held in whole or in part and are fixed or
  written into the record; four did not hold; one fault it did not name was found while checking. All of it
  is in IDEAS.md under "A second outside audit, before the push". The ones that matter most:
  - The test switch stayed on across a stop and start of scanning. It is now cleared whenever asking starts
    or stops.
  - A timed reading was filed at the newest position fix, up to a second of driving behind the car. Fixed.
  - Idea 74's "it is not the level" was wrong, and two thirds of the requests on the move went to sources
    already behind the car, which answer 16 in 100 against 39 in 100 for those still ahead. So "the cycle is
    at its end" was said too early.
  - "Ahead or behind" (idea 64) did not hold on the next drive; the app's own check saw that and showed no
    guess.
  - Found here: a hidden network that sends zeros for a name passed for a named one when the receiver heard
    it. Fixed; it had not happened on any drive.
  - The two follow-ups the audit's numbers pointed to were then tried and closed (ideas 77 and 78): asking
    sources that are still coming first failed its marks (at the moment of asking the plan cannot tell, and
    at best it adds a tenth more answers), and taking the backward lean out is not built (the lean is not one
    number). **So the standing cycle is at its end again**, this time with the audit's objections answered:
    nothing left on the list can be settled from the recordings in hand and add much for an alert source.
  **These fixes are on the owner's phone since 27 December 2026, midday:** installed over the old build at
  the owner's word, the settings file unchanged byte for byte, the first-install date kept. Not opened
  since, so its first start is unchecked. The phone-build folder's five changed files equal this branch's.
  **Pushed on 27 December 2026 at the owner's word,** as a new branch on the server; the main branch was not
  touched. With it went the 15 commits of `ui-redesign` from before this branch was cut. The later commits
  of `ui-redesign` are not on the server. Any further push needs the owner's yes again.

- **Newest of all (27 December 2026, just after midnight): the first drive with timed replies is driven and
  graded. On the road the replies do not come.** The horseshoe again, out and back, the receiver live for
  the whole of it, the test switch on. Of 1,734 requests 359 were answered (21 in 100; on a desk 9 in 10):
  52 in 100 standing, 23 at 15 to 25 mph, 18 above. 310 failed outright, every one on a 2.4 GHz network
  with a double-width channel, which this phone refuses however the request is built. It is not the level,
  not the phone's own scanning, not a wrong channel from the receiver; an answered request brings back all
  its frames; it depends on the router (a quarter of them answer well, a quarter never). 182 meetings gave
  an answer, 5 gave five or more, **one router was given a place, and that place is right** (3 ft along the
  road from the receiver's close-pass place, 57 ft off the road). The engine said nothing false. Of idea
  74's eleven marks two passed on little, one held on little, two failed (the answering mark by far: 1.5
  in 100 against a half) and six could not be graded for want of sources. Table and reasons: IDEAS.md,
  idea 74, "The first drive, graded".
  - *What it means for an alert source:* asked alone it gets one reading in two to three seconds on the
    move; a place needs five with the distance seen to fall and rise. A standing source that answers well
    and is passed slowly gets a place and its distance off the road; a source that passes at speed gets
    next to nothing, and before the pass there is nothing in practice. **Idea 74 is measured and weak on
    the road.** It stays in the experimental build as it is: it has said nothing false.
  - *Idea 75 worked on the road for the first time:* the receiver raised three alert meetings of two boxes
    that the phone itself never heard once. All three are of a kind the rules only show, so the speaking
    path is still unseen; the recording does not write down what was spoken.
  - *Idea 71, same-day count only:* one of the two boxes stood at the same spot on all five recordings of
    the day. Not the mark (that needs a later day and ten meetings).
  - **Do not ask the owner for another drive for idea 74.** Four small repairs were made the same night
    (IDEAS.md, idea 74, "Repaired after the drive"): a double-width 2.4 GHz channel is asked on its main half
    alone; in the test the source that has just answered is asked alone (about one router a mile followed
    through its pass on a made-up street that answers as the road did, against none); in the test, standing,
    every other request carries 3 frames; and the recording writes down what the app speaks (SAID) and when it
    plays a tone (TONE). **The build with them is ON THE PHONE** (the owner's word; installed over the old
    one, the settings file unchanged byte for byte; not opened since, so its first start is unchecked). The
    phone-build folder holds the same three source files as the branch. With it on the phone, every ordinary
    drive with the receiver can be read for idea 75's speaking path and for whether the refused channel now
    answers.
  - **With this the standing cycle is at its end again.** Nothing measured so far can still improve where an
    alert source is placed on this phone and this receiver, short of the owner's own decisions (places kept
    between drives, parked at the owner's word; the push, which waits for the owner's second outside audit).
- **Before that (26 December 2026, close to midnight): the desk check overturned idea 74's method; the
  method was reworked and the corrected build is on the phone, not yet driven.** The owner ran the test switch at a desk for two minutes.
  Requests built from a channel alone are answered (0.91 times as often as scan-built ones). But **every
  timed reading is about two miles too long**: a router that does not speak the timing protocol waits a
  fixed moment before it answers, this phone does not take it out, and the wait differs from router to
  router by up to 1,600 ft while holding within some 20 ft for one router. The build on the phone drops
  every such reading, so it shows nothing timed at all.
  - *Reworked the same night* (IDEAS.md, idea 74, "Reworked on those readings"): one source a request;
    the extra length solved for with the place; **no distance before the pass, only the closing speed**; a
    place, the distance off the road and the true distance after it; "coming towards you" and "driving along
    with you" on stricter rules; "moving" removed. Replayed over the older road recordings with
    `TimedFixReplayTest` (private feed): it speaks twice in 24 passes, one place and one "driving along",
    both believable, neither with a truth.
  - **The corrected build is on the phone** (installed over the old one at the owner's word, the settings
    file unchanged byte for byte), and the owner ran a second two-minute desk check with it: one source a
    request, one way of asking per source, no fault. Two things came of it (IDEAS.md, idea 74, "The second
    desk check"): a request takes half a second with the app scanning, not a quarter; and routers asked by
    the channel alone answer the older kind of frame only half the time when they advertise the newer.
    **A build that tries both kinds in turn and keeps the one that is answered is ON THE PHONE** (the
    owner's word; settings file unchanged byte for byte). The branch and the phone hold the same code.
  - **Do next:** the drive. There is no third desk check: the first minute of the drive, standing with the
    test switch on, is the check (in the ASK lines, sources asked by the channel, CSv and CSh, should come
    to be answered about as often as scan-built ones, S1). The route is the horseshoe of the last drive
    again, on purpose: it is out and back, the receiver's places of its routers are known, and driven on a
    later day it also serves the mark of idea 71 and the later-day marks of idea 73. The
    first drive, receiver cabled in, test switch set at a standstill, **out
    and back along the same road** (the "same router twice" mark needs both directions). Grade against the
    five marks of idea 74 as written (the third fails in its first half, known beforehand) and the six
    added marks.
  - Lesson, twice now: read the raw readings before designing on them.
- **Before that (26 December 2026, towards midnight): ideas 74, 75 and 76 were built and put ON THE PHONE,
  not yet driven.** The owner answered the five decisions of the last report: yes to timed replies asked on the
  receiver's word ("implement literally anything you can think of to improve it"); places between drives
  stay parked; alerts that only the receiver hears should speak ("yes obviously"); the plan is all code into
  the experimental build, then the new design into it, then the production app; **no push until the owner
  has had a second outside audit made.** The owner also asked for a quick, practical driving screen for
  alerts only, to drive with until the new design is in.
  - *Timed replies (74):* `AskPlan` says whom to ask, `ListenerRanger` sends, `TimedFix` turns the distances
    into a place or into "coming towards you", "driving along". In this build it takes over the
    app's own ranging; the owner's "Wi-Fi ranging" setting switches it.
  - *The receiver raises alerts (75):* a matched hearing goes into the same queue as the phone's own, only at
    or above the owner's weakest-signal setting; the phone's hearing of that very network is left out while
    the receiver feeds it. The hooks are in `SentinelScanService.syncOptionalEngines()` and in the two
    `wifiScanner.start` callbacks; the phone-build folder's copy of that file differs from the branch's and
    got the same patch in place.
  - *The screen (76):* `SourcePinsPanel.kt`, alerts only.
  - The desk check named here as open has been made; see the bullet above for what it found and what is
    open now. The marks of idea 75 are still to be graded on the first drive.
  - The test switch sends timing requests to ordinary routers as well. It is off at every start of the app
    and is set by the owner's own tap; do not set it for them.
- **Before that (26 December 2026, late night): the owner's steer on places kept between drives, measured
  (idea 73). Not built into the app.** Asked whether places should be kept from one drive to the next, the
  owner said: only if it helps what the app was made to detect, such as quieting false alerts, and things
  that never move, such as plate-reader cameras.
  **The app already does both, from its own alert log** (copied from the phone read-only, 13 days):
  `FixedRouterLearner` has learned 14 routers as mounted and kept 31 of 282 router alerts quiet;
  `KnownSiteIndex` now holds the first plate-reader camera this phone has confirmed (matched by name on two
  days at one spot) and announces it ahead.
  **What the receiver adds, measured:** nothing for cameras (it passed within 13 ft of that camera and heard
  nothing from it). For routers a new engine, `PlaceBook`, keeps one place per router or the bare fact that
  it moves, and says "always here", "sometimes here" or "moves" when the router is heard again. Replayed
  over the receiver's two days in the order driven, it never called a travelling router "always here", but
  it would not have changed one of the phone's 40 router alerts: two of its four marks failed. One thing it
  seemed to catch, the app quieting a vehicle, was a mistake of the first rule: a strong mounted router is
  heard by the receiver at nearly a mile. The rule was changed for that (a far reading counts only when it
  is too strong to have come from the kept place).
  **State:** `PlaceBook`, `PlaceBookTest` (19 tests) and `PlaceBookReplayTest` are in the repository, wired
  to nothing. No build was made and nothing new is on the phone. **What brings it back:** more days. The
  recorder writes all the book needs, so every ordinary drive with the receiver can be replayed later; the
  marks for later days are in IDEAS.md. **Do not** feed the receiver's hearings to the app's own "never
  heard a mile away" test as they are.
  **With this the standing cycle has reached its end as far as recordings can take it,** and the final
  report was given to the owner. What could still improve where an alert source is placed is the owner's
  to decide: timed replies (idea 70) and places between drives (ideas 71 and 73).
- **Before that (26 December 2026, night): the horseshoe drive is driven and graded. All four marks passed.**
  Weaker passes remembered on streets not driven before: 83 of 100 inside 131 ft (42 boxes). A pass heard on
  one side only: the next pass within 131 ft for 95 of 100 pairs (301 pairs), none gone elsewhere. The class
  -80 to -85: 8 pairs in 10 within 196 ft (mark 200; 35 pairs). The one real turn-round found, and none at a
  corner; the phone's own engine wrote the same. Idea 71's mark (alert sources at the same spot on a later
  day) could NOT be graded: three meetings, none on a road the receiver had used on an earlier day. The owner
  also gave an account of a bus that followed the car for half a mile: it carried nothing the receiver hears,
  so it tested nothing. Table and all figures: IDEAS.md, "The horseshoe drive, graded".
  **Decided from a count, and not built:** the two widenings of the memory that the passed marks allow. They
  would add two alert sources drawn ahead in 169 miles, because a kept place is used only when the source is
  met again before the app is closed. They belong with places kept between drives (idea 71), if the owner
  ever allows that. The within-drive memory is finished as far as alert sources go.
  **Still open and the owner's:** whether places may be kept between drives (not asked; its evidence needs a
  later day's drive over roads already driven with the receiver, and any ordinary drive over them will do).
  **The replay test** now also takes `SENTINEL_PINS_REMEMBER_RSSI` and writes an `N` row for each turn-round
  the engine finds.
  **Then measured and closed the same night (idea 72): telling a source that travels with the car, or comes
  the other way, from its level.** A rule that calls a source a traveller when it stays strong over more
  ground than any standing source does (656 ft at -60, up to 1,148 ft at -70) labelled none of 618 standing
  boxes, and nothing else either: one box in 190 miles of recordings, not alert class, and not the patrol
  car that overtook on 25 December. A traveller is heard through two car bodies and is seldom strong. A
  source coming the other way cannot be told from the width of its pass: standing sources differ among
  themselves by a factor of four to eight. Not built.
  **What is left that could still improve where an alert source is placed:** two things, both the owner's
  decisions. Places kept from one drive to the next (idea 71): the only way to know a standing alert source
  before it is reached on an ordinary day; its evidence (13 meetings, all at the same spot) is too thin, and
  only a drive on a later day over roads already driven with the receiver can add to it. Timed replies
  asked the moment the receiver hears a source (idea 70): a true distance for about one alert meeting in
  six at best, and it transmits more than the one exception allows. Everything else has been measured out:
  see the fates in IDEAS.md of ideas 52, 62, 63, 64, 65 to 69 and 72.
- **Before that (26 December 2026, late evening): three changes to the engine (ideas 67, 68, 69), on the phone
  since the same evening.** All measured on recordings in hand, against marks committed first; no drive was
  asked for.
  (1) *Memory for passes that were not close* (`SourcePlacer.Config.rememberRssi` is -80, was -70;
  `rememberStrongRssi`, `rememberWeakLowM/HighM`). A pass of -70 to -80 gives a place the next pass confirms
  within 115 ft for 8 pairs in 10, and all three marks passed. Such a place gets a range of 131 ft; a place
  from a pass of -70 or better keeps 105 ft; where both kinds agree the stronger gives the place. Boxes drawn
  from memory about double (126, 138, 166 on the three drives become 269, 286, 339). The build's two marks
  passed.
  (2) *The place decides* (`SourcePlacer.cameRound`, `Config.roundBehindM/roundAwayM/roundDeg`): a source that
  metres driven put behind while its place lies ahead of the nose is drawn by its place. Its first mark
  FAILED (33 rows still over 1,000 ft out at one turn-round, 36 before), because the mark called a source
  "ahead" while the car was still pointing away from it in a slow loop. Every one of the 153 rows the rule
  changes that has a truth is nearer to it. It stays in; the mark stands as failed.
  (3) *The turn-round rule reads the phone's reported course* (`SourcePlacer.onFix(..., courseDeg)`,
  `Config.courseMinSpeedMps`; `SourcePinBoard.onFix` hands it on). Over 726 miles: 28 false turn-rounds where
  the rule had 68, 36 of 37 real ones still found, but it sees a turn about 30 ft later, so its wait mark
  FAILED. Built in all the same.
  Tests: four new ones in `SourcePlacerTest`; the two for (1) and (2) fail when the engine is set back to its
  old limits, and the one for (3) shows the old fault in its own first half. Whole suite 763, none failed.
  The replay test takes `SENTINEL_PINS_ROUND=0` to switch (2) off.
  **What this did not do:** it adds little for the sources the app alerts on. Of 153 passes of alert-class
  sources on five recordings, 15 were remembered before and 20 are now; 57 are left out because they were
  not heard on both sides of their place, 41 for having fewer than five readings, 35 for being weaker than
  -80. A first look at "how far off the road from the shape of a pass" (idea 52) with the only truth on hand
  found nothing (ten boxes).
  **Then:** a drive with a new road driven both ways and some slow corners, with four marks written first
  (IDEAS.md, "Marks for the next drive"). Driven and graded the same night: see the bullet above. Private
  scripts: `alert_census.py`,
  `weak_pass.py`, `feeds_all.py`, `grade3.py`, `turn_course.py`, `offroad_pilot.py`.
  **Ready for that drive:** a route is drawn and sent to the owner as a picture (a horseshoe of four streets
  driven out and back, 4.9 miles, 1.2 miles each way on streets the three graded drives did not use, three
  right-angled corners taken both ways, one turn-round; private `analysis/route2/route4.py`, `draw4.py`). How
  the marks are read on it is in IDEAS.md under the marks. The drive is graded by replay whichever build is on
  the phone.
  **On the phone since the evening of 26 December 2026, at the owner's word:** the three changes, with the
  experimental screen reworked for what the map can now do. The owner asked for a quick, crude rework before
  the next drive, and then, seeing the first try, for the map to be the main thing with the rest made small
  or laid over it. On the upright screen (`SourcePinsStage`) the map now has the full width and nearly all
  the height. Above it one thin strip: the receiver's cable, the car's position when it is rough, how many
  places the memory keeps and how many are drawn from it now, turn-rounds found, and "TURNED ROUND n s ago"
  for 20 s after the engine finds one, so that one found at an ordinary corner is seen as it happens. The
  map runs from 300 ft behind the car to 800 ft ahead, with figures at 200, 400 and 600 ft (it was 500
  behind to 300 ahead, from when nothing was known of a source before it was reached). The road runs a
  third of the way across from the left. Over the map's right float the speed and what is scanning (plain
  words in place of the cards), then a plate for each alert with the distance first, then what it is, then
  "HEARD NOW", "FROM MEMORY" or "PASSED", its range and its side, and last the key to the shapes. Nothing is
  drawn under the floating things: a place further right than the clear part is drawn at its edge. A shape
  says how a place is known (filled dot: heard now; diamond: from memory; small faint dot: passed). The
  app's list of alerts is one line while it is empty and has its usual cards when it is not. The sideways
  screen keeps its band and rows, with the new stretch and shapes. The app's own banner, notices and
  controls are untouched, and so is every alert. For it the engine gained three read-only counts
  (`SourcePlacer.turnRounds`, `lastTurnAtMs`, `memoryPlaces`) and the board's dots carry `remembered` and
  `passed`; nothing is placed differently. The recording has a new line, `TURN,count,seconds since it was
  found`, each time the engine on the phone finds a turn-round. Hold the status strip at a standstill to
  see made-up sources with every shape. Checked by eye on the phone at a standstill, empty and with the
  made-up sources: nothing is cut off, three plates fit, and the key shrinks to one line when they do. NOT
  CHECKED: the screen in a moving car, and with the app's own notices open above it, which take height
  from the map.
  **Looked at and left:** timing a source's reply the moment the rear receiver hears it (idea 70). Counted on
  the recordings before building anything: about one alert-class meeting in six stays within asking range for
  three seconds. It transmits more than the one exception allows, so it is the owner's decision; not built,
  not put to the owner as a request. Private script: `ask_window.py`.
  **Also counted, not built:** do alert-class sources come back to the same spot on a later day (idea 71)? On
  roads the receiver had been on an earlier day: 10 meetings, all 10 the same box at the same place. Too few
  to rest on; the next drive has a mark for it. Keeping places between drives is the owner's decision and has
  not been asked. Private script: `recur.py`.
  **How the owner wants this run from now on (26 December 2026):** as a standing cycle: pick the piece that
  adds most for alert sources, do everything possible from the recordings, ask for a drive only when they
  cannot settle a question and bundle the open questions into it, grade as written and go straight on. Stop
  and ask only before an install, before anything that transmits more than the app does today, stores places
  between drives or changes existing alerts, and before pushing. Stop when nothing left can meaningfully
  improve where alert sources are placed, and then report what the map can and cannot tell and why.
- **Before that: "ahead or behind" from a receiver at each end of the car (idea 64, 26 December 2026).** The owner
  said where the router sat: at the very back under the rear window on the afternoon drive, on a back seat of
  another car on the night drives. Tested on the afternoon drive by a rule committed first: for a source 100 to
  500 ft ahead the phone reads 4.5 dB stronger against the router than for one behind, at low speed too, so it
  is the car's body and not the clock; on the night drive there is nothing. One hearing by the phone decides
  rightly about three times in four. Limits: the cut belongs to one car and one pair of places, and the phone
  hears a source once per pass. Built as a crude hint: `engine/location/EndsGuess.kt` (pure; `EndsGuessTest`),
  fed by `SourcePinBoard` (`onListenerWifi` for the rear receiver, `onPhoneWifiBeside` for the phone while the
  box is live), shown on the alert's row as "AHEAD?" or "BEHIND?" with its difference, hearings and age
  (`SourcePinBoard.endsWords`), recorded as `END` (each comparison) and `EHINT` (each guess shown). It places
  nothing. Not done: a drive with it; any check that the rear receiver really is at the back (the hint shows
  whatever the difference says); the guard for the store edition, which the whole map still needs. The build
  with the hint is on the phone since 26 December (installed over the old one, settings unchanged, started
  without a fault; the hint itself not yet seen on its screen).
- **The hint checks itself (26 December 2026, later the same day).** After the car has passed a standing source
  its place is known, so the board judges the phone's earlier hearings of it as made ahead or behind
  (`SourcePinBoard.judgeEnds`, every 5 s; `EndsGuess.onJudged`). `EndsGuess.check()` then says UNCHECKED (fewer
  than 30 of each kind: the first car's cut is used), WORKS (ahead reads 3 dB or more stronger: the cut is set
  half way, as measured in this car) or ALIKE (no guess is given). One line on the panel says which
  (`SourcePinBoard.endsCheckWords`); the recording gets `ECHK` and `EJUD`. A guess now rests on the newest
  hearing and any within 5 s before it. The replay test takes `P` rows (the phone's own hearings beside the
  box) and writes `J` and `E` rows. Replayed: "works" on the afternoon drive from minute 6, "alike" on the
  evening drive. The marks for the next drive are under idea 64 in IDEAS.md, written before it is driven. The
  build with the check is on the phone since later that afternoon, with the owner's yes: installed over the old
  one, first-install date and settings file unchanged, every recording still there, opened once without a
  fault. The check line itself has not been seen on the phone's screen, and no drive has been made with it. The
  app was recording at the desk when it was replaced, so that one desk recording ends early.
- **The first drive with the check, graded, and a fault of the check fixed (26 December 2026, evening).** Out
  and back along one street in the larger car, rear receiver right under the rear window. The car's body
  carried 4.3 dB (mark passed), but the app's check read "alike" (mark failed) and so gave no guesses (third
  mark not reached). The cause was in `SourcePinBoard.judgeEnds`: the distance to a passed source was worked
  out through two counts of metres driven that drift apart, the placer's and the board's. It now uses the
  placer's alone (`SourcePlacer.drivenAt`), and a hearing counts only for the pass it was made on
  (`endsPassSlackMs`). Replayed: "works" on this drive and on the first car's, "alike" where the receiver sat
  on the back seat. One hearing is still a weak hint: right for 60 to 67 of 100 after "works". The same drive
  puts a single pass's place within about 20 ft along the road. All figures under idea 64 in IDEAS.md. The
  build with the fix is on the phone since that evening, with the owner's yes: installed over the old one,
  first-install date and settings file unchanged, every recording kept, opened once without a fault. Not yet
  driven.
- **After that drive: two fixes built, replayed and ON THE PHONE since the evening of 26 December 2026, not yet
  driven; idea 66 measured.** The marks for the first drive with the fixes are in IDEAS.md under idea 65
  ("Marks for its first drive, written before that drive"); the range mark counts only on a road other than
  the one driven twice that day. Do not move them. A T-shaped route on other roads was drawn for the owner
  (the picture is private); how the marks are read on that shape, and one more mark for a remembered source
  drawn to the side, are written under the same heading.
- **That drive, graded (26 December 2026).** The range of 105 ft PASSED on a road it was not fitted on (85 of
  100 boxes; mark 70). The turn-round mark FAILED by one of its halves: for about 10 s after a turn-round,
  until the rule can see it, a source passed just before the turn is still drawn behind (7 rows over 1,000
  ft wrong, one box). The side mark was NOT GRADED (one box where eight were needed). The rule also found
  one turn-round where the car only took a slow sharp bend. **On the phone itself nothing was drawn from
  memory: none of its five alert sources was passed closely enough for the rule.** Next, with no drive
  needed: measure on the three recordings of that evening whether weaker passes can be remembered honestly.
  Details in IDEAS.md under idea 65 ("That drive, graded"). Private scripts: `t_drive.py`,
  `t_drive_grade.py`, `t_drive_extra.py` beside the earlier ones. (1) `SourcePlacer.findTurn`/`splitAt`: a turn-round ends every pass in progress; a pass from before
  the turn with nothing heard since is drawn by its place. On the two drives no remembered box is left out any
  more and nothing ahead is drawn behind on straight road. (2) The range of a remembered place is 32 m either
  way, fitted on both drives of one route (80 of 100 over both; 91 and 67). One pass's place is what it is: at
  first sight within 60 ft for 55 to 66 of 100. (3) Idea 66, places averaged over the four passes of the two
  drives, both marks failed: averaging does not sharpen the usual case (31 ft alone, 36 ft averaged) but
  halves the bad cases; a pass predicts a same-direction pass better (about 30 ft) than an opposite one (45 to
  58 ft); a source predicted on the way out of a new drive from an earlier drive's passes: 35 ft. Storing
  places is the owner's decision and is not built. The install kept the owner's settings and recordings.
- **Idea 65 driven once and graded: all three marks failed, narrowly on two (26 December 2026).** Same route
  again. Place at first sight within 60 ft for 52 of 100 (mark 60; without the memory 0 of 100, 342 ft off);
  range holds for 55 of 100 (mark 70); 6 of 100 never or no longer from memory (mark 5). The phone's own rows
  agree with the replay. Causes found afterwards, in IDEAS.md under idea 65: a turn-round leaves passes open,
  so nothing is remembered near it and sources ahead are drawn behind (an older fault of the one-line count of
  metres); the place is poor in slow streets with corners; passes heard at -66 to -70 give a place twice as
  loose; the range of 72 ft is too tight. On the long street alone it matched the first drive (67 of 100,
  40 ft). Next, not done: end passes at a turn-round; an honest range; measure what averaging the four passes
  of the two drives gives. The same drive also showed the ahead-or-behind hint (idea 64) at 1.0 dB overall,
  5 dB on the straight street only: not to be relied on.
- **Idea 65 as built, before that drive (still ON THE PHONE): not yet driven. A source met before is drawn where it was.** The marks for its first drive are written
  in IDEAS.md under idea 65 ("Marks for the first drive it was not made from"); do not move them. `SourcePlacer` remembers a pass that was close and, when the source
  is heard again, gives the remembered place until that pass is over (`Pin.remembered`, `Pin.acrossM`); never for
  a source that moved or rode along, nor from further off than it was heard before, nor against a strong
  hearing elsewhere. `SourcePinBoard` marks the row (`Row.remembered`, `Row.awayM`, `memoryWords`, `whereWords`),
  the panel writes "FROM MEMORY: seen here N min ago", and the recording marks such rows `remembered`. Replay of
  the out-and-back drive (the one it was made from): on the straight street the first row for a box is 37 ft
  off in the middle case, against 378 ft with the memory switched off; the range shown, 72 ft either way, is
  fitted on that drive. Not graded: the place drawn to the side when the road turns before the source. Next: a
  second out-and-back drive, marks written first. The memory ends with the app's run; storing it is the owner's
  call. The install kept the owner's settings and recordings; the new wording has not been seen on the screen.
- **Idea 65 as first measured: a source met before, drawn ahead from memory.** On the way back of the same
  drive, a box placed on the way out could have been drawn about 340 ft ahead, ten seconds before the car
  reached it, to about 40 ft; the map as it stands draws it at the car. Early enough: passed (81 of 100, mark
  80). Right place: failed narrowly (65 of 100 within 60 ft, mark 70). No false memories: passed. It helps only
  for sources that stand and were passed before. The placer already keeps each source's earlier passes with
  their positions (`SourcePlacer.passesOf`), so within one drive it needs no new store; from one day to the
  next it would, and that is the owner's call.
- **Before that: an outside audit of the live-feed work, checked and acted on (26 December 2026).** A second AI system
  attacked the code, the record and the numbers; see "An outside audit" in IDEAS.md for all of it. Read the
  bullet below this one with these corrections: (1) a place along the road is good to about 45 ft in the middle
  case (30 ft under 45 mph, 60 ft over), not 35 and 17; (2) most of the router's "alert sources" were fleet, fire
  and ambulance routers that the app only shows: about patrol it is three times the phone's count, not eight;
  (3) the approach range holds an independent truth about two times in three at 200 ft short and six in seven at
  100 ft, which does not safely meet its mark at 200 ft; (4) the late drive was not a blind test and its last
  twenty minutes had no good positions. Changed in code: the map's drawing cannot stop the app; the map says
  when the car's own position is rough or missing; rows are worded as what the rule says (`ListenerAlerts`); the
  link counts as live on every line; a source heard by the router keeps its place up to two miles without a
  break (`withCarDenseM`); the recorder's Bluetooth work is off the screen's thread; feed lines are bounded. Not
  changed and not to be trusted: the "with you" label. A fixed correction for the backward lean was tested by a
  rule written first and failed (11 ft on one drive, 27 ft on the other). The strongest lead for the next step
  is a receiver at each end of the car, for "ahead or behind" before the pass.
- **Before that: the first two drives on the live feed, graded (26 December 2026).** 630,000 router readings over 150
  miles. The link itself held; the phone kept up; the clocks, tied by the phone, are right. Three things changed:
  (1) the "0.9 s late" of the bullet below is **wrong** and is out of the engine again: it was the lag of the
  laptop's tie of the clocks on the afternoon's drive, and on the live feed the readings need no correction
  (`listenerStampLateMs = 0`); a backward lean of 10 to 30 ft at every speed is left, cause unknown. (2) The road
  map stopped the app five times when it was given no room to draw in; fixed in `SourcePinsPanel.kt`. (3)
  `approachBand` was made again from the live recordings and now passes all three of its marks. A place is good
  to about 35 ft either way on fast road and 17 ft in town. The rules find about eight times as many alert sources
  in the router's hearings as the phone alerts on, most of them far off. The fixed build is built and not yet on
  the phone. Details under ideas 61 and 63 in IDEAS.md.
- **Newest of all, 25 December 2026 (late night): the replay graded, and two faults of the router-fed map found
  by it and fixed on the branch.** (1) The router's readings lie 0.9 s late against the phone's position fixes;
  placed that much earlier, a strong network seen from both directions comes out 36 ft apart in the middle case
  with no lean (`listenerStampLateMs`). (2) The "with you" rule fired for standing sources heard from afar; for a
  listener's hearings it now needs a mile and is taken back on a pass (`withYouDenseM`, `withYouRiseDb`). The
  build on the phone has neither fix: it was installed before the replay was graded. Details under idea 59 in
  IDEAS.md. Still open: the phone's own correction looks like 2.6 s, not 3.0 s (my measuring script added half a
  second to every lean it reported); the side of the road is named too seldom to grade (13 networks).
- **Also that night: what a listener can and cannot say before a source is reached (ideas 62 and 63).** It cannot
  say how far ahead a source is: all four marks of idea 62 failed, because a source 200 ft ahead is as weak as
  the many that never come close. It can give an honest range: `approachBand` stretches a row's range during the
  approach, and that range held the true place in 84 of 100 seconds on the leg it was not made from (68 before),
  92 of 100 at 100 ft short of a source passed closely (13 before), 27 of 100 at 200 ft short. A firm place
  comes about five seconds after the pass. Leads not followed: the phone hears about 5 dB better ahead than
  behind against the router, so two receivers at the two ends of a car carry "ahead or behind"; and a standing
  source can be drawn ahead from memory of an earlier pass.
- **Newest, 25 December 2026 (night): the listening router feeds the map live, with no laptop.**
  The router hands its readings to the phone over a network cable as they happen (`ListenerFeed`,
  `ListenerLink`, idea 61 in IDEAS.md). While the link is live the map's Wi-Fi hearings come from
  the router; the app's rules applied to them give rows marked "(router)" on the map only, without
  sound. Passed at the desk, not yet driven. The replay of the afternoon drive reproduces the
  phone's own rows exactly (580 of 580); its marks on the router's readings are not graded yet.
- **Newest, 25 December 2026 (evening): what limits the map is the phone's hearing, not the
  engine.** On a recorded drive of 22 miles each way, the phone got one reading of a source in
  the middle case as the car passed close by, and a listening router in the same car got 18.
  Fed the router's readings, the side fit commits on 28 of 100 bent passes and on no straight
  one; fed the phone's, on 2 of 100. On the phone's map that drive, 18 alerts got no side, one
  wrong lean and no labels. The three marks written before the drive: the phone-alone check of
  the three-second lateness passed, both checks against the router failed (IDEAS.md, idea 54,
  "Graded on that drive", and ideas 58 to 60). Next in line: replay the drive with the engine
  fed the router's readings, then decide whether to build a live feed from a listener.
- **Also seen on the way back that evening, not acted on:** for about 25 minutes the phone's
  motion sensors reported at a quarter of their rate, the way they do with the screen off or
  the app not in front, the phone was not on power, and in that time it got no fresh Wi-Fi scan
  in most minutes (18 a minute before) and under a tenth of its usual Bluetooth hearings. The
  recording does not log the screen, so the cause is inferred. No alert could have come from
  Wi-Fi in that time.
- **A lean must not be drawn from a near-even split.** The map brightens one side whenever the
  fits favour it at all; at 51 to 49 that is noise. Not changed yet (a drawing change only).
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
- **Three engines are built and tested:** the radar source tracker, the Bluetooth hearing
  meter and the source placer, all below. None is wired into the app as users get it. The
  source placer alone is fed and shown in the developer build (the build with the drive
  recorder), as a crude panel; see "The developer's pin board and the transmitter test".
- **The source placer is the first piece of the map (built 24 December 2026).** It pins every
  heard source on the road the car drove, relative to the car, with an honest range. Two laps
  of one loop put the same router within 16 m of itself in half the cases, and the same
  Bluetooth device within 5 m. It says nothing yet about distance off the road or side.
- **The phone stamps its Wi-Fi hearings three seconds late, and the pin board now allows for
  it (25 December 2026).** The first drive that passed the same networks in both directions
  showed each direction putting a network past its place: 294 ft apart between the two
  directions in the middle case, 78 ft with three seconds taken off every stamp, and the same
  three seconds on a second day. With the correction the engine's stated range held in 84 to
  86 cases of 100 on that drive; as it stood, in 23 to 27. Laps driven one way, which is all
  the earlier checks had, cannot show this. See IDEAS.md, idea 55. The corrected developer
  build also words its panel in feet, because the owner reads feet and not metres. It was
  built that day and is not on the phone until the owner says yes.
- **One real vehicle router with a known place (25 December 2026):** a public bus that drove
  ahead of the owner's car for a minute and a half and was then passed at a junction. It is
  the first known moving source. Its level stayed within a few dB while the car covered
  1,740 ft; the app's own distance figure was about right; the engine's finished place was
  within 80 ft of where the car passed it, and its live pin meant nothing, because the engine
  takes every source to be standing. Two earlier readings of this pass were wrong and are
  kept in the record. The app spoke for a bus; its box also sent an open passenger network,
  which is a way to tell (idea 57). IDEAS.md, after idea 55.
- **The router in the car is now the measure of truth along the road.** It takes about ten
  readings for each of the phone's and has its own clock, so where its level peaks is where
  the car passed the source. Against it, on 700 passes, the phone-fed engine was off by 134
  ft as it stood and 51 ft with the three seconds taken off, and its stated range held in 73
  of 100. The laptop's spoken check copies the router's log over the cable by itself, so the
  router stays in the car. IDEAS.md, idea 54.
- **The test panel is now a map, and in the experimental build it is the main element of the
  main screen, in place of the circle (25 December 2026, on the owner's phone).** Heading-up and
  to scale, 500 ft behind the car to 300 ft ahead and about 270 ft to each side; on the sideways
  screen a band with about 150 ft to each side. The nearest alert's place is written beside it.
  A long press on its title shows made-up sources, to check the symbols. Along the road is the engine's
  measured place; across the road is a guess (`SideGuess`, or the strongest level when there
  are under six hearings) and is drawn as one. It also labels a source that moves with the car
  and a likely bus, and writes what it showed for each alert into the recording as ROW lines.
  None of the guesses across the road has been checked against a true place. IDEAS.md, idea 58.

## What is in the branch

| Piece | Where | State |
|---|---|---|
| Radar source tracker | `app/src/main/java/com/sentinelr8/engine/r8/RadarSourceTracker.kt` | Pure Kotlin, 9 unit tests and a replay test pass. Not called from anywhere |
| Its tests | `app/src/test/java/com/sentinelr8/engine/r8/RadarSourceTrackerTest.kt` | Run with `./gradlew :app:testLabDebugUnitTest --tests "com.sentinelr8.engine.r8.RadarSourceTrackerTest"` |
| Bluetooth hearing meter | `app/src/main/java/com/sentinelr8/engine/scanner/BleHearingMeter.kt` | Pure Kotlin, 14 unit tests and a replay test pass. Not called from anywhere |
| Its tests | `app/src/test/java/com/sentinelr8/engine/scanner/BleHearingMeterTest.kt` | Same command with `com.sentinelr8.engine.scanner.BleHearingMeterTest`. The replay reads `SENTINEL_BLE_REPLAY` |
| Source placer | `app/src/main/java/com/sentinelr8/engine/location/SourcePlacer.kt` | Pure Kotlin, 15 unit tests and a replay test pass. Not called from anywhere |
| Its tests | `app/src/test/java/com/sentinelr8/engine/location/SourcePlacerTest.kt` | Same command with `com.sentinelr8.engine.location.SourcePlacerTest`. The replay reads `SENTINEL_PLACE_REPLAY` |
| Pin board | `app/src/main/java/com/sentinelr8/engine/location/SourcePinBoard.kt` | Pure Kotlin, 7 unit tests pass. Feeds the source placer and runs the transmitter test |
| Its tests | `app/src/test/java/com/sentinelr8/engine/location/SourcePinBoardTest.kt` | Same command with `com.sentinelr8.engine.location.SourcePinBoardTest` |
| Pin board, Android side | `engine/diagnostics/DevPins.kt`, `ui/dev/SourcePinsPanel.kt` | Developer build only (`BuildConfig.DRIVE_PROBE`). Hooked into `DriveProbe.kt` at five places and into `HudScreen.kt` with two lines |
| Drive recorder | `engine/diagnostics/DriveProbe.kt` | In the lab app, active only in builds made with `-PdriveProbe=true`. It only listens |
| Standalone recorder | `tools/rfprobe/` | Separate app, superseded by the built-in recorder |
| The record | `docs/next-feature/IDEAS.md` | 54 ideas with fates and numbers, and the prior-art searches for the radar ideas |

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

## The source placer

What it gives. For each source, a `Pin`: a point on the road the car drove (or just ahead of
the car), the metres along the road from the car to it (`alongM`, positive ahead), the range
that held the source in 8 cases of 10 on the test drive (`lowM` to `highM`), the straight-line
distance and direction from the car, the direction from the car's nose (`relativeDeg`), whether
the pass is still going on (`LIVE`) or over (`PASSED`, with the tighter range), and a word on
movement: `FIRST_PASS`, `SAME_PLACE`, `UNSURE`, `MOVED` or `WITH_CAR`.

How it works, in three rules. It keeps its own count of metres driven, from the speed of each
position fix. For each source it keeps the strongest hearing in every 5 m of road and puts the
source at the average of those places weighted by signal strength. A pass ends when the car has
driven 300 m without hearing the source; the place of a finished pass is remembered and the
next pass is compared with it.

What it cannot do. It places along the road only. Distance off the road and side are unknown,
and on a straight road they cannot be known from one listener. Its ranges were measured on
home routers and home devices behind walls; for a source in the open they are too narrow by an
amount nobody has measured. "Moved" is said only beyond 900 m between two passes, which is a
guess (IDEAS.md, "What the placing engine showed").

How to feed it (not done):

1. **Fixes.** Call `onFix(timeMs, lat, lon, speed)` for every location update, with the time
   taken from `Location.getElapsedRealtimeNanos() / 1_000_000`.
2. **Hearings.** Call `onLook(id, kind, rssi, heardAtMs)` for every Wi-Fi scan result and every
   Bluetooth broadcast, on the same clock: `ScanResult.timestamp / 1000` for Wi-Fi (it is in
   microseconds since the phone started, and is seconds older than the moment the result
   arrives), `ScanResult.getTimestampNanos() / 1_000_000` for Bluetooth. Feeding every source,
   not only alert sources, costs little and is what the table was measured with.
3. **One box, two radios.** To ask whether one router box was met twice, pass
   `SourcePlacer.boxKey(address)` as the id for Wi-Fi. The range table was measured with every
   radio by itself, so keep the plain address for placing if both are wanted.
4. **Read it.** `pinOf(id)` for the source behind an alert; `pins()` for everything the car is
   within 500 m of, nearest first. Call `clear()` when a drive ends.
5. **Showing it changes what the app shows,** so it needs the owner's yes, a new setting that
   is off by default, and the design rules of the redesign (direction first, readable in a
   glance, nothing to operate while moving). An honest display draws the range, not only the
   dot, and never draws a source off the road.

Do not store the places between drives for sources that moved. The engine remembers earlier
passes only while it lives, and only to tell "same place" from "elsewhere". A kept trail of
one vehicle is outside what this app is for.

Replay: the private file is made by `make_replay.py` in the owner's private analysis folder
(`analysis/drive_1224/`); run the test with `SENTINEL_PLACE_REPLAY=<file>` and `--rerun`.

## The developer's pin board and the transmitter test

The owner uses the build with the drive recorder as an experimental app while the polished
one is redesigned, and asked for the placer to be shown there in a crude form, with a test the
owner can do alone. That is the pin board. It exists only where `BuildConfig.DRIVE_PROBE` is true,
so never in the Play edition and not in an ordinary lab build. It adds no setting, starts no
scan, transmits nothing and changes no alert.

How it is fed. The recorder already receives every position fix, every Wi-Fi scan result and
every Bluetooth broadcast. `DriveProbe` hands each to `DevPins`, which passes it to a
`SourcePinBoard` holding a `SourcePlacer`. Once a second, on the recorder's tick, the board is
asked for a snapshot with the alerts then on screen, and the panel draws it. Wi-Fi sources are
named by `SourcePlacer.boxKey`, so the radios of one box are one source; the range table was
measured radio by radio, and the transmitter test grades the engine as it is fed here.

The late stamp. Since 25 December 2026 the board takes three seconds off the time of every
Wi-Fi hearing before the engine gets it (`SourcePinBoard.Config.wifiStampLateMs`; IDEAS.md,
idea 55): the phone stamps a whole scan with one time, about three seconds after the radio
heard it. Bluetooth times are passed on as they come. `SourcePlacer` is unchanged and still
wants the true time, so anything else that feeds it Wi-Fi from this phone must do the same.
The raw `WIFI` lines of a recording keep the phone's stamp; the `PIN` lines come from the
corrected board. The figure was the same on the two days measured; it may change with how
often the app scans, and the router's log (idea 54) can measure it directly.

What the panel shows (`SourcePinsPanel`, above the alert list). A strip of road from 500 ft
behind the car to 300 ft ahead with a tick every 100 ft, the car as a white arrow. The words
on the panel are in feet since 25 December 2026 (`SourcePinBoard.feet`); the engine, the
tests' made-up streets and the recording stay in metres. Blue dots: every placed source, with
its range as a faint line. Orange: a source behind an alert on screen, with a line in words
(feet ahead or behind, the range, and what is known from earlier passes). Green: the marked
test transmitter as the engine places it, and a white tick at its true place. A tap on the
title folds the panel to one line; that is not stored. Every dot is on the road, because the
engine knows nothing else.

The transmitter test. A spare phone with its hotspot on is put at a spot. The owner holds the
test phone against it and taps MARK TEST, which works only at a standstill. The board takes
the strongest Wi-Fi source of the last 60 seconds (it must read -30 or stronger, which takes
the two phones held together, so that another network is not taken by mistake; both numbers
come from the desk check of 24 December 2026, IDEAS.md idea 54; this version went onto the
phone the same evening with the owner's yes, over the existing app, and the 62
stored settings were compared before and after: none changed) and the average of ten
seconds of position fixes
as the true place, and says the network's name aloud so a wrong pick is heard. Then the owner
drives past. The phone says "Far enough" when the drive away from the spot is long enough to
turn round, and "Pass 1 saved", "Pass 2 saved" and so on when a pass is finished, which is
300 m of road after the last hearing. No route is needed; the voice says when to turn.

What the recording gets, on top of everything the recorder already writes:

| Line | Fields after the time and the word |
|---|---|
| `MARK` | label, the source's name in the engine, network name, latitude, longitude, accuracy in metres, strength when marked, number of fixes averaged |
| `PASS` | label, the source's name in the engine, number of finished passes so far |
| `PIN` | once a second within 600 m of the marked place: label, engine's metres along the road from the car, low end, high end, `live` or `passed`, true metres ahead, true metres to the right, straight-line metres, passes so far, the word on earlier passes |

The pass marks are in IDEAS.md, "What the transmitter test has to show", written before the
drive. Grade from the `PIN` lines and from the raw `WIFI` and `GPS` lines; the raw lines allow
the engine to be run again with other settings.

Privacy. The board lives as long as the app does, so it forgets every placed source once the
car has not moved for half an hour (`forgetAfterMs`): a new drive starts with an empty road,
and "same place as before" never reaches back to another day. A marked transmitter stays
marked. Nothing the board knows is written anywhere except the three lines above, and those
are about the owner's own transmitter.

Two things learned while building it. The engine files a pass away only when the source is
heard again, so "finished" must be read from the pin's state (`PASSED`), not from the list of
earlier passes. And the live pin does not use a rising signal (IDEAS.md, idea 53).

To move it to the polished app later: keep `SourcePinBoard` and its tests as they are, replace
`DevPins` with a feed from the app's own location and scan paths (not the recorder), drop the
test mark, and give the display a setting of its own that is off by default.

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
   December 2026, with the owner's yes. The installed build is the long-drive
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
3. **Place sources along the road: the engine is built (24 December 2026), nothing is shown.**
   See "The source placer" above. Two things are open, in this order:
   a. **A test with a transmitter whose true position is known.** Planned and built into the
   developer build on 24 December 2026 (section above); the owner has not driven it yet. It
   gives the engine's error against the truth for a source in the open, a floor for the
   distance beyond which "moved" can be said (now a guess of 900 m), and the first measurement
   of distance off the road. A transmitter on a second car, with a helper, comes after it.
   **Since 25 December 2026 this test is not asked for.** A drive that passed the same
   networks in both directions answered the roadside spot's three questions on several
   hundred networks and exposed the late stamp (IDEAS.md, idea 55); the spot back from the
   road asks for something the phone cannot see at driving speed. The owner wants a test in
   person only when it is necessary. The marks stay as written and ungraded.
   b. **Feed it and show it:** done in the developer build only. In the app as users get it,
   it still needs the owner's yes and the steps above.
   c. **A second listener in the car** (IDEAS.md, idea 54): the owner has a spare dual-band
   home router and asked whether it can ride along as a receiver. It would give several
   readings a second of every source and a second listening place, which is the one thing
   that might tell the side of the road. Pass marks for a desk check and a road check are
   written. Since then the owner put the replacement firmware on, and the router listens
   on both bands by itself from power-up, sends nothing by its own counters, and saves its
   log to its own storage. Measured alone: 1.7 readings a second per source when hopping
   three channels (under the mark of 2, about six times the phone), 3.5 when it stays on
   one channel. **The ten-minute desk check beside the phone was done on the evening of 24
   December 2026 and failed two of its four marks** (IDEAS.md, idea 54, "What the desk check
   showed"): it only listens and it hears what the phone hears, but it missed the speed mark
   (1.74 against 2) and its level cannot be compared with the phone's, because the phone's
   own level wanders. So telling the side of the road from the two levels is withdrawn, and
   the road marks are not driven as a test of the idea. If the owner still carries it on the
   transmitter test as a second recorder, exactly one question is put to its recording, the
   place mark, set before any road data. For that drive the laptop must ride along, cabled
   to both, to tie the two clocks (0.02 s at the desk); lining up without a laptop is
   untested. The router's scripts, logs and the grading scripts are in the owner's private
   folder, not in this repo.
   **The first drive with the router was made on 25 December 2026** (way home only, laptop
   along, eight clock ties). The phone's side of it is worked through (idea 55). The router's
   log was read the same afternoon: the one mark written for it failed by 3.45 s, which is
   the phone's late stamp seen by another device's clock, and the router's peaks now serve
   as the truth along the road. Three marks are written for the next drive with it (a drive
   to a city and back on the afternoon of 25 December, router on both legs): idea 54, "What
   has to hold on the next drive".
   d. **A source that travels with the car.** The engine pins every source to the road. A
   vehicle moving with the car has no place on the road; the engine should say "travelling
   with you, about so far" and show no pin. The mark is a level that stays within about 8 dB
   while the car covers 1,500 ft or more. Not built: one known example (the bus), and the
   limits should come from more. A census of 26 December 2026 found nine alert-class
   stretches of that kind on five recordings, but at -90 and weaker, where a far-off standing
   source reads the same; so the level alone will not settle it.
   f. **Count a box's networks together: done.** `SourcePlacer.boxKey` drops the first byte
   and the last digit of an address, so a box's second network and its other band share one
   name (measured on 700 passes: better, not worse).
   e. **Measure the range table again against the router's peaks.** The table was fitted on
   laps driven one way with late stamps; against the router it holds in 73 of 100, not 80.
   Side and distance off the road stay open after that. One listener on a straight road cannot
   tell them; a turn in the road, the map (a vehicle is on a road) or a second listener can.
4. **Idea 5 (countdown) was tested again at full Bluetooth hearing and failed again.** The other
   Bluetooth ideas have not been tested on full hearing.
5. **Seconds until a radar source is reached** (idea 37): 51% against 20% for guessing on 4
   graded passes. It needs about 20 passes.
6. **"Behind you now" after one Wi-Fi look** (idea 47): measured, not built, and it changes
   what an alert says.

## Limits that still apply

- Receive only, with the exceptions the owner has allowed and no others: the app's own Wi-Fi ranging on
  a router that has already raised an alert; and, at the owner's word of 26 December 2026, a timed reply
  asked of a source the rules match the moment the rear receiver hears it (idea 74). The test switch that
  asks ordinary routers as well is off whenever asking starts or stops, is set only by the owner's own tap
  at a standstill, and can be cleared at any speed; never set it for them.
- It is about the road ahead of the driver, never about identifying, following or finding a
  person. Other people's devices in the recordings are test signals only.
- Ask the owner before installing anything on the phone, changing stored settings, pushing, or
  changing how existing alerts behave.
- The repository is public. No real coordinates, street names or device addresses in it.
