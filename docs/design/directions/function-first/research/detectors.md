# How drivers' tools show several threats at once

Checked 2026-12-22. **[S]** = I read only a search extract, because rdforum.org and vortexradar.com refuse direct reading. **Opinion** = mine. Owners' words are paraphrased.

## The short answer

- Radar tools show **strength, not distance**. Map apps show **distance**, but only for things with a known place. I found no tool that shows an estimate with its span: that gap is our chance (opinion).
- Detector screens show one alert well and shrink the rest. Phone apps fix that by giving **every** alert its own arrow and strength.
- Two things in the brief did not check out: Highway Radar's manual describes **no timeline and no ETA**, and I found no description of how Radenso Theia shows several alerts.

## Tool by tool

| Tool | Shown per alert | Order and new leader | Praised / hated |
|---|---|---|---|
| **Valentine One Gen2** ([manual](https://rigpix.com/radar/valentine_onegen2_manual.pdf)) | One shared set of 3 arrows, one strength bar, a count digit. | An arrow glows per direction; the most urgent **blinks** and the sound follows it. Nothing moves. Each added signal has its own tone and raises the count. | Praised: [arrows and counter](https://www.corvetteforum.com/forums/audio-electronics/1353749-valentine-radar.html). Hated: one source can count as up to [9](https://www.rdforum.org/threads/104148/) [S]. |
| **V1connection** ([store](https://apps.apple.com/us/app/id651690266)) | An arrow for every threat, **growing with strength**; or a list with arrow and frequency each. | Priority arrow flashes. | Hated: mute target too small. |
| **Uniden R8** ([manual](https://rigpix.com/radar/uniden_r8_manual.pdf), p. 18, 30, 36-37) | Up to 4. Main: band, frequency, arrow, strength. Others: band and strength blocks in a small left box. Style 3 also shows the second in full. | Strongest first, or Ka first. A muted leader turns gray in the box and the next takes its place. "All Threat" is **off** by default. | [Tester](https://www.techgearlab.com/reviews/tools/radar-detector/uniden-r8): style 3 is too small to read at a glance; arrows sometimes do not flip after passing. |
| **Escort Redline / MAX 360c** ([manual](https://cdn.shopify.com/s/files/1/1724/5219/files/ESCORT_REDLINE_360c_WEB_MANUAL.pdf)) | Expert FR: up to 4, each with band, front and rear strength. Other modes: 1 or 2 plus a total. | Fixed rank: laser, Ka, K, X. Leader's arrow blinks. Arrows can be colored by band. Locked-out alerts are gray. | Praised: [Expert FR with band colors](https://www.rdforum.org/threads/47266/) [S]. Hated: arrows about [4 s late](https://www.vortexradar.com/2015/12/valentine-one-vs-escort-max360-head-to-head-comparison/) (2015) [S]. |
| **Radenso Theia** ([shop](https://radenso.com/products/radenso-theia)) | Color OLED, front and rear arrows. | Not found. | Not found. |
| **JBV1** ([features](https://john-boy-software.gitbook.io/jbv1/overview/features), [settings](https://john-boy-software.gitbook.io/jbv1/reference/settings/general/v1)) | Frequency, strength and direction of **all** radar threats at once; graphs over time; overlay on any app. [Marks](https://play.google.com/store/apps/details?id=com.johnboysoftware.jbv1) show distance and bearing. | Sorted: unmuted, band, front or rear before side, strength. Top row leads, unless the V1's choice is used. Others: ahead or behind, then distance ([log](https://www.rdforum.org/threads/81100/) [S]). | Loved, but Android only. Sorting by strength can make rows swap (opinion). |
| **Highway Radar** ([screen](https://highwayradar-book-prod.pages.dev/basic/screen_overview), [display](https://highwayradar-book-prod.pages.dev/features/display/index.html)) | One row each: 1-5 severity dots, **big arrow to it**, small arrow for its heading, kind, details, age, **distance at the right edge**. Radar rows show strength instead. | Order not documented; in the maker's overlay picture the nearest (0.6 mi) is the **bottom** row. Muted rows are striped. Hidden rows are counted, with how many are active. | No owner views on this found. Best model for one row per alert, but details are too loud (opinion). |
| **V1Driver** ([store](https://apps.apple.com/us/app/v1driver/id1081009674)) | Bogeys on a 2D map, with the **rate of strengthening for each**. | The road map shows only the strongest. An update fixed a wrong priority order. | Aim: show position before the arrows flip. |
| **R8 Companion** ([store](https://apps.apple.com/app/id6461348120)) | Leader: fine meter. Others: band, strength, frequency, count **and direction**. | Leader and "secondary" areas. | Praised: far better awareness than the R8's own screen. |
| **Waze, Google, Apple** | A pop-up as you approach. Apple: speed checks only as [notices during directions](https://support.apple.com/guide/iphone/report-traffic-incidents-iph4bda412a5/14.0) [S]. | Waze [ranks and limits alerts and times them by speed](https://support.google.com/waze/answer/13786535?hl=en). Several at once: not found. | Hated: [warning too late](https://www.waze.com/discuss/t/notification-distance-is-too-short/381880), so they stare at the screen; [card hides the road](https://www.waze.com/discuss/t/speedtrap-hazard-popup-obstructs-view/100825) (2013). Wanted: [report age](https://waze.uservoice.com/forums/59223-waze-suggestion-box/suggestions/36004975--xx-min-ago-on-alert-popup). |

## What experienced users need with 3 to 5 alerts

I found no survey; this is put together from posts and manuals.

1. **How many, and is that more than normal?** V1 manual, situation 6: "any time you detect more bogeys than normal, watch out."
2. **Is there another one after this one?** The classic trap. An owner passed one sheriff, saw Ahead *and* Behind lit and doubted the V1, until the counter showed two ([story](https://www.valentine1.com/v1-moments/two-sheriffs-maintaining-the-peace/) on the maker's site). A [Corvette owner](https://www.corvetteforum.com/forums/audio-electronics/1918070-radar-detectors.html) fears the same.
3. **Which arrow belongs to which alert?** Shared arrows cannot say; owners open an app to see each signal ([thread](https://www.rdforum.org/threads/102955/) [S]).
4. **Closer or going away?** A growing rear signal may be a car catching up ([thread](https://www.rdforum.org/threads/115622/) [S]).
5. **When is it over?** Arrows tell them when they can speed up again ([forum](https://www.corvetteforum.com/forums/audio-electronics/1353749-valentine-radar.html)).

The other side: some owners do not care about direction and simply slow down ([forum](https://www.corvetteforum.com/forums/audio-electronics/1918070-radar-detectors.html)). For them the leader and the sound must be enough.

## 10 rules for our screen

The rules are my opinion; each names the fact behind it.

1. **One alert, one row, one direction mark.** Kind (picture and word), direction and distance sit together for all five. No shared arrows, no bare "+3". *JBV1, Highway Radar, R8 Companion; the V1's shared arrows as a warning.*
2. **Always show the total, split by direction** ("4: 3 ahead, 1 behind"). Count things, not signals. *V1 counter; ghost counts up to 9 [S].*
3. **The leader is bigger, but 2 to 5 stay readable at arm's length.** Take space from details, never from distance or direction. *Test of the R8's style 3.*
4. **Distance has a fixed place at the right edge and says what it is:** exact, `~` with its span, or none. Never pass off strength as distance. *Highway Radar's rows.*
5. **One labelled distance scale for all alerts,** so near looks near. *Highway Radar's map, with up to 4 distance circles.*
6. **When the leader changes, move the highlight, not the rows.** Reorder only when an alert comes or ends, or a new leader has held for about 2 s (my number, to be tested). *The V1 moves only the blink; JBV1 sorts by strength.*
7. **A new alert gets its own short sound, a higher count and a "new" mark,** even when it does not lead. *V1's extra-bogey tone; Escort Standard+ double beep.*
8. **Muted alerts stay visible, gray or striped, at the bottom, and never lead.** *R8, Escort, Highway Radar, JBV1's order.*
9. **Every row says closer, steady, away or passed, and a passed alert stays for a while.** If direction is late or unsure, show that. *Two-sheriffs story; 4 s arrow delay [S]; V1Driver's rate per bogey.*
10. **Fixed things ahead show distance, seconds to go and report age, and warn by time, not feet.** The warning never covers speed or other alerts. *Waze help and the Waze complaints above.*
