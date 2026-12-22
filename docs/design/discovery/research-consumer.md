# Research: consumer and navigation apps (consumer)

Checked 2026-12-22. **[V]** = read or seen on the linked page. **[S]** = search-result summary only, page not opened. **[M]** = from memory, unverified. **[J]** = my judgement. **[R]** = read in this repo.

## Bottom line

1. **Flighty is the main reference.** It is aviation design made calm for ordinary people: one line per item, one giant number, one borrowed signage yellow. It shows how a glass-cockpit direction can avoid looking military [J].
2. **The quiet screen is the product.** About 95% of drive time has no alert. Google's own stripped-down driving screen removes even the speed readout and every floating button [V][gm-psm]. Design that screen first, then let the alert replace it.
3. **Biggest gap today is size, not colour.** Google's in-car floor is 32 dp for decision text and 24 dp for secondary [V][car-vp]. Our alert name is 20 sp (16 sp in compact layouts) cut to one line, the quiet message 11 sp, and the HUD sets a size of 8 to 11 sp in ten places [R].
4. **People screenshot one of three things:** a strange-but-obvious number, an object they recognise, or a summary about themselves [J]. We can have all three without touching the driving screen.

```
 WHAT EACH APP TEACHES                       WHERE IT GOES HERE
 Flighty ........ one line, one big number -> alert card, encounter rows
 Google Maps PSM  remove until it hurts ----> quiet HUD
 Google Maps nav  banner on top, facts below> alert position
 Oura / WHOOP ... one thing, then detail ---> home, trip summary
 Linear ......... dim the chrome -----------> tabs, status, borders
 Halide ......... one colour = active ------> accent rule
 Family ......... delight where it is rare -> onboarding, trip end
 Strava ......... your drive as a drawing --> share card (opt-in)
```

## The state model to copy (Flighty)

```
  QUIET (~95%)              ALERT                     FADING
 +------------------+     +------------------+      +------------------+
 |                  |     | [^] PLATE CAMERA |      |                  |
 |       63         |     |                  |      |       63         |
 |       mph        | --> |     400 ft       | -->  |       mph        |
 |                  |     |     ahead        |      |                  |
 |  Listening       |     |  63 mph          |      | Last heard 12 s  |
 +------------------+     +------------------+      +------------------+
  speed is the hero        distance is the hero      speed returns
```
Same zones in every state; only the *content* and *size* change [J]. The app shows less, never more, when something matters. Which state applies must come from existing logic: this is presentation only. Where Harkway withholds distance (patrol cars at low speed), the hero is the *name*, never a blank or a guess [R].

## Tier 1: copy the mechanism

### Flighty (iOS)
- **Verified.** The founder models it on airport boards (one line per flight) and wants it to feel "almost boringly obvious". The team sketches 20 ideas and pushes past the first six or seven [V][fl-apple].
- **Seen on its site** [V][fl]: each flight row starts with a very large number ("1h") over a tiny unit ("38 minutes"); route in bold; status as a coloured word *plus* an arrow disc. Gates and belts sit in solid yellow signage chips with black text. In the app screens shown, yellow is kept almost entirely for those chips.
- **Seen on its site:** the detail card strikes out the old time next to the new one, so a change is visible without comparing.
- **Why it works:** hierarchy by size ratio, not by boxes. Colour is spent on status and signage only. The metaphor is public infrastructure, which reads as trustworthy.
- **Passport:** a yearly shareable travel record. The founder ranks it among the top three growth drivers, says a first year-in-review flopped, and says months went into details such as a black-light effect [V][fl-rc].
- A third-party study lists 15 context states [V][fl-bc]; its type sizes and hex values are that author's own, so do not cite them as Flighty's.
- **Transfers:** number-over-unit lockup, one signage colour, word + glyph status, was/now change display.
- **Does not:** its density. Flighty is read standing still.

### Google Maps driving, and its power saving mode
- **Power saving mode** (Pixel 10): black-and-white map, next turn on top, route facts at the bottom. Removed: assistant button, both bottom buttons, all right-side buttons, current speed [V][gm-psm]. Google claims up to four more hours [S].
- **Why it works:** it decides what a driver needs and deletes the rest. It is also an OLED power argument, close to our own constraint.
- **Immersive Navigation** (March 2026): lanes, signals and stop signs appear when they matter for a manoeuvre; it says why a route is offered; voice is phrased like a friend [V][gm-imm]. In Google's image the night map is one blue-violet family, and the route is the only bright line [V][gm-imm].
- **Counter-example:** a former Maps designer counted about 11 elements over the map after the 2023 update and argued that almost nothing should be allowed to cover the map [V][gm-lar]. Critics also said the two route blues were hard to tell apart while driving [S].
- **Transfers:** instruction on top, facts along the bottom, monochrome map with one bright layer, details shown only when relevant.
- **Does not:** 3D buildings. They cost battery and we have no manoeuvre to explain.

### Oura and WHOOP
- **Oura:** five tabs became three (Today, Vitals, My Health). Today leads with one highlight picked for the time of day; each metric opens in two steps, contributors then full detail [V][oura]. Parts of the app shift colour with the user's condition [V][oura-9].
- **WHOOP:** three dials at the top (Sleep, Recovery, Strain), each opening its own page [S]. A reviewer liked the look but said the amount shown can overwhelm new users, with over 20 screens linked from home [V][whoop-5k].
- **Why it works:** a verdict first, evidence on request. **Warning:** WHOOP shows how fast "three dials" grows into a dashboard.
- **Transfers:** parked home = one sentence of status ("Ready to drive"), then detail. After a drive = one sentence of result.
- **Does not:** scores. A "safety score" would invent a claim the app cannot support.

### Linear
- Two stated principles, in short: supporting parts step back so the task stands out, and layout is sensed rather than drawn with lines [V][ln-26]. Concretely: sidebar dimmed, fewer and smaller icons, coloured icon backgrounds removed, fewer and softer separators, cool blue-grey moved to a warmer, less saturated grey [V][ln-26].
- Themes went from 98 hand-set variables to three inputs (base, accent, contrast) in a perceptual colour space [V][ln-24].
- On mobile they skipped glass refraction because it can hurt reading in dense screens, and draw solid outlines when Increase Contrast is on [V][ln-lg].
- **Why it works:** restraint is applied to chrome, so content needs no decoration.
- **Transfers directly:** our palette is the cool blue-grey they left, with borders and tinted pills throughout [R]. Generate neutrals from one base; delete borders where spacing already groups.
- **Does not:** small, low-contrast grey text. Good at a desk, unreadable on a dash in sun.

## Tier 2: one idea each

| App | What it does | Why it works | Take | Leave |
|---|---|---|---|---|
| **Halide** | One yellow marks "active"; consistent gestures for muscle memory; rejected rivals' dial-heavy look [V][hal]. Commissioned a typeface inspired by lens engraving [V][hal-df] | Character comes from type and one colour, not from dials | Instrument feel through numerals and labels | Fake knobs, bezels, screws |
| **Halide, the failure** | Colour alone did not show which mode was on; their own tester shot in the wrong mode, so they redesigned the button [V][hal] | Proof that on/off needs shape or words | Mute must differ in icon, label *and* fill | Tint-only toggles |
| **Family** | The rarer the feature, the bigger the moment it may have. Each tray has one job; only the changed letters of a label move [V][fam] | Motion explains where you are | Bigger moments in onboarding and trip end; sheets with one job | Confetti, easter eggs near driving |
| **Citymapper** | Shows line colours as on the signs; stage-by-stage trip; a 2026 student critique found a stale stage highlight and no clear "trip complete" [V][city] | Matches the real world, so nothing to learn | A definite end state for a drive | Its jokes, near police topics |
| **Strava** | Map and live stats on one recording screen [V][str]. Transparent sticker with route line and three stats [S] | Your own line is a personal emblem | Drive line on a share card | Feeds, kudos, rankings |
| **Things** | Restraint as policy: requests are weighed so concepts get simpler [V][things]. Generous whitespace, one blue [M] | Calm comes from what was refused | Setup screen: fewer rows, plain names | Light, airy, thin type at speed |
| **(Not Boring)** | Puts most of the effort into one signature control, with thousands of iterations; keeps standard buttons elsewhere [V][nb]. Camera was Apple's 2026 iPhone App of the Year [S] | One unforgettable thing beats ten decorated ones | One signature element (see below) | Constant 3D and motion |
| **Overcast** | Playback controls stay fixed at the bottom while notes scroll [V][over] | The thumb never searches | Mute and Stop never move | - |
| **Arc** | Setup ends with a personal membership card [S] | Finishing feels like joining | A calm "You're set" screen | Hype; its account wall was criticised as deceptive design [S] |
| **Apple Maps** | Large maneuver glyph, short street name, muted night map [M] | Shape is read before text | Distinct silhouette per alert type | - |

## Lessons from failures

- **Apple Weather range bars.** Length, position and hue all carry meaning [V][aw-mr], yet several support threads exist just to ask what the bars mean [S]. A clever encoding that needs a legend fails in a glance. *Use here:* any signal-strength graphic needs a plain word beside it ("Close", "Fading").
- **Waze warning panel.** A beta reviewer found the big red bottom panel easy to notice but said it took too much room and pushed icons into each other [V][wz-panel]. *Use here:* reserve the alert space permanently, so nothing reflows or overlaps.
- **Waze stacking.** Waze planned one pop-up and one phrase for several hazards at once [V][wz-merge]. *Use here:* one primary alert plus a "+2 more" line, never a stack of cards.
- **Waze 2026 map.** Reported to use muted colours, cleaner icons and less clutter so reports stop competing with guidance [V, weak secondary source][wz-map]. Direction of travel is towards calm.
- **Expressive for its own sake.** In Google's tests a playlist with scattered album art looked modern but scored worse, and removing labels from email actions hurt usability [V][m3x].

## Platform patterns

### Material 3 Expressive
- **Evidence:** 46 studies, 18,000+ people; key controls found up to 4x faster; older users matched younger ones [V][m3x]. It is Google's own research. The winning example was simply a bigger button, closer to the thumb, in a contrasting colour.
- **Take:** size contrast, containment for *one* element, shape as meaning. **Leave:** playful morphing on the HUD.
- **Motion:** use the `standard` scheme, described for recurring, utilitarian elements; keep `expressive` for rare hero moments [V][m3-motion].
- **Dependency:** the project resolves material3 **1.3.1** [R]. `MotionScheme` and stable toolbars and button groups arrive in **1.5.0**, now stable; `LoadingIndicator` is still experimental [V][m3-rel]. A bump is needed to use them, or build the few pieces by hand.
- Wear guidance names a top tier built on strong hierarchy, customisation and product-specific hero moments [V][m3-lvl]: a useful definition of what we want.

### Android Live Updates
```
 status bar chip:  [icon|400 ft ]   max 96 dp; under 7 characters always shows in full
```
- Google lists **alerts** as an inappropriate use and says not to show ambient information about the user's surroundings; navigation and workouts are fine [V][lu-dev]. Design guidance adds: not where there is no clear end [V][lu-des].
- Harkway already removes this permission; only the lab build has the chip [R]. **Keep it that way.** An active-drive chip would still be a poor fit for Play.
- If the lab chip is restyled: standard template only, no custom layout, not colourised, must have a title [V][lu-dev].
- The ongoing notification still matters in both builds. It uses Android's stock compass as its icon [R]; a custom single-colour mark is a cheap, visible upgrade.

### Dynamic Island and Live Activities
- Medium weight or heavier text; same relative positions from compact to expanded; animate elements to new positions instead of swapping them; two-second limit; alert only for essentials; if used while driving, prefer content over buttons [V][la-hig].
- **Transfers:** exactly the rule for quiet to alert, and for the floating mini HUD: a smaller version of the *same* layout, not a second design.

### Driving rules that override taste
- 32 dp primary, 24 dp secondary, 4.5:1 contrast, 76 x 76 dp targets with 23 dp gaps; at night light-on-dark is required [V][car-vp]. Readable in 2 s [V][car-dp]. Those values are for built-in displays; our 56 dp floor is a phone compromise, so aim for 76 dp on Mute and Stop [J].
- CarPlay: most important content in the upper half, a limited palette, never one colour for both tappable and static things, test in a real car [V][cp].
- **Typeface:** in a 2026 simulator study of 30 young adults, square Eurostile gave about 60% more reading errors and 9.1% more screen time than Neue Frutiger; Monotype funded it and it is not yet peer-reviewed [V][ucf]. **Do not pick a square "cockpit" face.** Use an open humanist or grotesque with tabular figures.

## Map styling

- **Principle:** the basemap is a quiet stage. Stadia describes Alidade Smooth Dark as unobtrusive so data stands out [V][st-dark]. Mapbox recommends monochrome or faded themes when custom data sits on top [S].
- **Constraint:** we use osmdroid with raster tiles [R]. Stadia's free restyling route is vector (edit the style file, render with MapLibre); custom *raster* styles need a quote [V][st-cus].

| Option | Effort | Result |
|---|---|---|
| A. Stadia raster + colour filter to pull tiles to our neutral | small | Most of the look. Stadia's page does not say whether recolouring is allowed: ask support first [V][st-att] |
| B. Leave tiles alone, redraw only markers, own-car and route | smallest | Safe; markers carry the identity |
| C. Move to MapLibre with a bundled custom style | large | Best map; adds a native library; separate project |

Recommendation: **B now, A after Stadia confirms, C later** [J].
- Markers: one silhouette per type (camera, car, aircraft, community report), same neutral body, readable without colour. Cluster when dense.
- Credit "© Stadia Maps © OpenMapTiles © OpenStreetMap" must stay prominent [V][st-att].
- Nothing floats over the map except the credit, recentre and one filter control.

## Empty states and onboarding

- NN/g: say what the system is doing, teach what will appear, give a direct next step; never show "no records" while still loading [V][nng].
- **Our quiet HUD is not empty, it is working.** Today it is a 19 sp green title with a pulsing dot, then 11 sp monospace text; the lab build titles it "ARMED — ALL CLEAR" beside a shield, which sounds military and promises too much [R]. Better: a large calm "Listening" in both builds, with a static sign of life (the pulse breaks the "only alerts animate" rule). Say "Nothing nearby" only if the wording promises no more than the app knows; silence is not proof of absence [J].
- Trips and history: show a faint sample row marked "Example" plus one line on how the first real one appears.
- **Permission trust.** Android: ask in context and explain, more so when the request is surprising [V][perm]. One startup saw notification consent go from under 40% to 66% after explaining the benefit first [V][tc] (one company, 2014).
- We may restyle but not reorder these flows. Per screen: one permission, one plain reason, one honest limit ("Stays on this phone" *only where true*), a visible "Not now".
- End with a **sample alert** the user triggers. Seeing the real alert once is better proof than three feature slides [J].

## What makes people screenshot an app

| Trigger | Example | Ours |
|---|---|---|
| One number at absurd scale | Flighty's hours | Speed at rest; distance in an alert |
| A familiar object, translated | Departure board, passport, lens engraving | Cockpit annunciator: one lit tile on a dark panel |
| A summary about *me* | Passport, Strava sticker | "42 miles. 3 cameras. Quiet." after a drive |
| A signature nobody else has | (Not Boring)'s checkbox | The dark-to-lit transition below |
| Restraint at first sight | Google's black-and-white driving map | Near-black HUD with one figure |

A share card would be a new feature, so it needs the owner's yes. Privacy for Harkway: opt-in, no map, no start or end point, no police-position data. A route line alone can reveal a home. Cameras as a count only [J].

## Signature idea to test: the annunciator

In real cockpits, a dark panel means normal and a tile lights only when something needs you ("dark cockpit") [M]. That is our 95/5 split exactly, and it fits the owner's aviation preference without gun-sight or radar-sweep imagery.

```
  NORMAL                                   SOMETHING AHEAD
 +-------------------------------+        +-------------------------------+
 |                               |        | ############################# |
 |            63                 |        | ##  [cam]  PLATE CAMERA    ## |
 |            mph                |        | ##         400 ft ahead    ## |
 |                               |        | ############################# |
 |  Listening            [mute]  |        |  63 mph               [mute]  |
 +-------------------------------+        +-------------------------------+
   near-black, one figure                   one solid tile, dark text on it
```
- One **solid** fill replaces border + tint + glow. Black on our current amber is 11.5:1, on cyan 13.7:1; white on current crimson is only 3.7:1, so crimson fails as a white-text tile. As text on black, crimson is 5.6:1 (below AAA 7:1) and `TextDim` 4.3:1 (below AA) [computed].
- Type is told by silhouette + word; urgency by fill and size. That cuts seven accents to about two or three.
- The transition happens once, about 200 to 300 ms, then holds still. Reduced motion: instant swap [J].
- Risk: a large bright tile can dazzle at night. It needs a darker night fill that still keeps 7:1 text [J].

## Do and do not

| Do | Do not |
|---|---|
| One hero per screen, at least 3x the size of the next text | Several medium-size readouts in boxes |
| One signage colour, reserved | A colour per category |
| Word + shape + position for meaning | Dots, bars or tints alone |
| Fixed zones; content changes in place | Banners that push or cover other things |
| Sans with tabular figures | Monospace everywhere, or square "tech" faces |
| Dim chrome and drop borders | Grey text that vanishes in sunlight |
| Delight at setup and trip end | Delight while moving |

## Gaps and confidence

- No official source found for Waze's current alert styling, Apple Maps' guidance design, WHOOP's colour logic, or why Arc's card spread. Treat those rows as weak.
- "Screenshot triggers" is synthesis; only Flighty's Passport has a founder's statement behind it.
- No app here was used hands-on; product visuals come from the makers' own pages and press.
- Car sizes come from Google's in-car guides, not from phone-mount tests at 60 cm. Check on a real dash in sun.

## Sources

[fl]: https://flighty.com
[fl-apple]: https://developer.apple.com/news/?id=970ncww4
[fl-rc]: https://www.revenuecat.com/blog/growth/ryan-jones-flighty-launched-podcast-2025
[fl-bc]: https://blakecrosley.com/guides/design/flighty
[gm-psm]: https://9to5google.com/2025/11/27/google-maps-power-saving-pixel-10/
[gm-imm]: https://blog.google/products-and-platforms/products/maps/ask-maps-immersive-navigation/
[gm-lar]: https://bgr.com/tech/ex-google-maps-designer-hates-the-new-design-and-its-not-just-the-colors
[oura]: https://ouraring.com/blog/new-oura-app-experience/
[oura-9]: https://9to5google.com/2025/10/20/oura-app-redesign/
[whoop-5k]: https://the5krunner.com/2023/03/28/new-whoop-home-screen-looks-pretty-but-is-it-as-intuitive/
[ln-26]: https://linear.app/now/behind-the-latest-design-refresh
[ln-24]: https://linear.app/now/how-we-redesigned-the-linear-ui
[ln-lg]: https://linear.app/now/linear-liquid-glass
[hal]: https://developer.apple.com/news/?id=x6bv1a36
[hal-df]: https://daringfireball.net/2017/05/halide
[fam]: https://benji.org/family-values
[city]: https://ixd.prattsi.org/2026/09/design-critique-citymapper/
[str]: https://www.bikeradar.com/news/strava-redesigned-record-feature
[things]: https://apps.apple.com/us/story/id1462498106
[nb]: https://developer.apple.com/news/?id=9ab1g4r3
[over]: https://www.macstories.net/reviews/overcast-celebrates-its-tenth-anniversary-with-a-redesigned-interface/
[aw-mr]: https://www.macrumors.com/how-to/iphone-weather-app-bar/
[wz-panel]: https://www.autoevolution.com/news/google-begins-testing-new-warning-design-in-waze-navigation-app-on-android-142935.html
[wz-merge]: https://www.autoevolution.com/news/waze-will-merge-multiple-alerts-for-cleaner-navigation-254581.html
[wz-map]: https://www.webanditnews.com/2026/02/16/waze-finally-kills-its-polarizing-map-interface-and-drivers-everywhere-are-breathing-a-sigh-of-relief/
[m3x]: https://design.google/library/expressive-material-design-google-research
[m3-motion]: https://developer.android.com/reference/kotlin/androidx/compose/material3/MotionScheme
[m3-rel]: https://developer.android.com/jetpack/androidx/releases/compose-material3
[m3-lvl]: https://developer.android.com/design/ui/wear/guides/get-started/levels-expression
[lu-dev]: https://developer.android.com/develop/ui/views/notifications/live-update
[lu-des]: https://developer.android.com/design/ui/mobile/guides/home-screen/live-updates
[la-hig]: https://developer.apple.com/design/human-interface-guidelines/live-activities
[car-vp]: https://developers.google.com/cars/design/design-foundations/visual-principles
[car-dp]: https://docs.partner.android.com/drivingux/foundations/design-principles
[cp]: https://developer.apple.com/design/human-interface-guidelines/carplay
[ucf]: https://www.ucf.edu/news/typeface-choice-affects-how-quickly-accurately-drivers-read-in-car-screens/
[st-dark]: https://docs.stadiamaps.com/map-styles/alidade-smooth-dark
[st-cus]: https://docs.stadiamaps.com/custom-styles
[st-att]: https://docs.stadiamaps.com/attribution/
[nng]: https://www.nngroup.com/articles/empty-state-interface-design/
[perm]: https://developer.android.com/training/permissions/usage-notes
[tc]: https://techcrunch.com/2014/04/04/the-right-way-to-ask-users-for-ios-permissions/
