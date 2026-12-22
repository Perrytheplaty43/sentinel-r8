# Research: aviation, marine and weather instruments (aviation)

Checked 2026-12-22. **[V]** = read on the page or PDF linked. **[S]** = search-result summary only. **[M]** = from memory, unverified. **[J]** = my judgement. **[C]** = calculated here. **[Code]** = read in this repo.

## Bottom line
1. **Take the grammar, not the costume.** Glass cockpits work because each color, shape and position has one meaning. Bezels, horizons, compass roses and green monochrome are the costume, and they are also the part that reads as military [J].
2. **Dark when normal, but never dead.** 95% of a drive should be near-black with road, speed and one steady "listening" mark. Saab shipped this in cars.
3. **Amber = alert, cyan = information, white = data.** By the aviation definition of "warning" almost nothing here earns red [J].
4. **Split the three questions the app now mixes:** *what is it* = glyph, *how urgent* = color + container + size, *how sure* = outline and arrow type.
5. **Never draw a position the radio did not give.** Traffic displays write a text line when bearing is unknown. Our radar already draws wedges and full rings instead of fake dots [Code]. Keep that honesty when the round scope goes.
6. **Night is its own color table, not a tint over the day one.**

```
 IDLE (95% of the time)          ALERT, DAY                      ALERT, NIGHT
+-------------------------+   +-------------------------+   +-------------------------+
|                         |   |#########################|   | |                       |
|                         |   |## [cam]  Plate camera ##|   | | [cam]  Plate camera   |
|          63             |   |##   ^    400 ft       ##|   | |   ^    400 ft         |
|          mph            |   |#########################|   | |                       |
|                         |   |          63 mph         |   |          63 mph         |
|  Main St                |   |  Main St                |   |  Main St                |
|  . Listening            |   |  . Listening      +1    |   |  . Listening      +1    |
+-------------------------+   +-------------------------+   +-------------------------+
 alert slot is empty,           ### = solid amber field,      same slot, same layout:
 no status banner in it         black text (beats sun)        amber edge + amber text
```

## 1. The master class: traffic symbols
Sources: FAA TCAS II booklet [V][tcas], EUROCONTROL ACAS Guide 2025 [V][acas], G1000 guide [V][g1000], IMO ship-target symbols [V][imo].

```
  hollow diamond      filled diamond       filled circle        filled square
       /\                  /\                  ____                 _______
      /  \                /##\                /####\               |#######|
      \  /                \##/                \####/               |#######|
       \/                  \/                  ----                 -------
  cyan or white       cyan or white         amber/yellow            red
  "it exists"         "it is near"          "look for it"           "act now"
                      <6 NM, <1200 ft       ~20-48 s before         ~15-35 s before
```

**Why it works**
- The quiet step (exists, near) changes fill. The loud steps (look, act) change shape **and** color together. Lose the color to sun, night or color blindness and the order still reads.
- Most traffic stays in the two calm forms, so amber is rare and therefore noticed.
- The booklet says the filled "near" state exists so that pilots get it from a glance instead of working it out from numbers.
- Own aircraft must not share its color with other traffic. "Me" and "them" cannot be confused.
- The tag's **position** carries the sign: above the symbol if higher, below if lower. A small arrow appears only when the climb or descent is over 500 ft/min.
- Alert off the edge of the range: a **half symbol** sits on the edge at the right bearing. Nothing vanishes silently.
- Alert with no bearing: **no symbol at all**, only a colored text line (level, distance, height, arrow).
- Newer sets add an arrowhead when direction is known, and Garmin has a separate symbol for "direction known, position poor". Uncertainty is drawn, not hidden.
- Ships do the same: small triangle = sleeping, larger = activated, bold red = dangerous and flashing **until acknowledged**, crossed out = lost.

**Transfer: one grammar for every source** [J]. All inputs below already exist in the model [Code].

| Aviation state | App state | Draw |
|---|---|---|
| Other | far, `OFF_ROUTE_MUTED`, or low confidence | hollow container, cyan or grey, small |
| Proximate | live and near, not the top item | filled container, cyan |
| Traffic advisory | top threat, any alert | amber field, large glyph |
| Resolution advisory | existing `isStrongAlert` | same amber, larger and heavier; red only if the lead wants a second step |
| Directional | `hasExactBearing` | arrow at the real angle |
| Degraded | `hasSectorArc` | wide soft wedge, no point |
| No bearing | direction `UNKNOWN` | words: "Nearby, direction unknown". Today: a full ring on the scope, honest but needs decoding |
| Off scale | beyond map or tape range | half symbol on the edge |
| Lost | `isStale` | dimmed, hollow, time since heard |

Glyph inside the container = kind: camera, car, aircraft, people, radar band, custom. Containers must not double as glyphs, or shape means two things.

**Do not transfer:** jargon tags (TA, RA, TFC), a red square as a target box, IMO's corner brackets for "selected" (reads as target lock; use a filled row or thick ring).

## 2. Color law
FAA AC 25-11B sections 5.8 to 5.11 [V][ac] and the alerting rule 14 CFR 25.1322 [V][rule].

| Rule | Harkway today [Code] | Do |
|---|---|---|
| Six coding colors or fewer | 8 accents plus grey steps | 4: white, cyan, amber, green. Red held back |
| One color, one meaning | **Red = patrol BLE, HIGH confidence, APPROACHING and errors. Cyan = plate camera, LOW confidence and every primary button. Amber = router, MEDIUM, STEADY and muted** | Color = urgency only |
| Color plus one more cue, always | Kind is mostly hue on one pill shape | Glyph + container + words |
| Do not ask people to tell shades of one hue apart | Fades carry meaning in places | Use fill or outline |
| Avoid: red on black, blue on black, magenta on black (unless minor), saturated red with green or blue | Red, blue and magenta text on black | Alert text is black on amber, or white |
| Warning = act immediately. Caution = know now, act after. Advisory = know | Red used for a first sighting | A sighting is a caution: amber |
| Red and amber used for non-alerts must be limited | Amber "MUTED", red trend | Status is white or grey |
| Advisories may not be red or green | Large green idle banner | No banner; one small mark |

Recommended functional colors in the same circular: red warnings, amber cautions, white scales and values, green normal or engaged, light grey labels and units, cyan or white armed and selected. Magenta = the line you follow, so use it only for an active route on the map, if at all.

**Why amber + cyan is the right pair** [J, built on V facts]
- Strong sunlight shifts and washes out most hues; yellow and some blues are the exceptions [V][fsf].
- The aging eye focuses poorly on red and mixes up blue and green [V][ac]. So cyan and green must never be the only difference between two states.
- Amber versus cyan sits near the blue-orange axis that is safest for the common color deficiencies [S]. Must be checked in a simulator before it is final.
- It avoids red + blue, which on this product looks like a light bar.

Contrast on the real values [C]: black on current amber `#FFB020` = 11.5:1 (AAA). White on current crimson `#FF2A3B` = 3.7:1 (fails AA). White needs about `#A8101C` or darker to reach 7:1. Current crimson on black = 5.7:1, not AAA. Red is a poor alert color on OLED before any psychology is counted.

## 3. Quiet, dark cockpit
**The idea:** nothing is shown until something needs the crew; engine displays show only what the current phase needs [V][aea]. An ATR document says the same: in normal operation all lights are out [V][atr].

**The known flaw** [V][aea]: dark can mean "all fine" or "broken". Trust drifts into complacency, and people learn to ignore repeated signals. The traffic booklet names crew confidence that the system is working as one purpose of the display [V][tcas].

**The fix, proven in a car: Saab Night Panel** [V][saab]. One button and everything goes dark except the speedometer, and only up to 87 mph. Each gauge returns alone when it matters: fuel under 4 gallons, engine too hot, high revs, speed over 84 mph. Adjusting audio or climate brings that display back for 10 seconds. Warning lights keep working. Why it works: one useful thing stays lit, so the panel is clearly alive, and each return is itself the message.

- Idle = speed, road, one steady "Listening" mark. No green banner, no counters, no source list.
- Source health appears **only when it is bad** ("Bluetooth is off"). It then outranks idle content and does not look like an alert.
- Touch wakes secondary controls for about 10 s, then they recede. Start/stop and mute stay visible: AC 25-11B wants hidden items easy to call back, and hidden controls are a hazard for new users.
- A suppressed alert state needs an unmistakable, permanent mark [V][rule]. "Muted" is never hidden by quiet mode.

**Today [Code: `ui/hud/HudScreen.kt`]** the opposite is true: with no alert, a radar sweep turns every 3.2 s and the ARMED dot pulses for the whole drive (unless reduced motion is on). That is motion at the wrong time, frames drawn for nothing, and it spends the attention the alert will need. Windy users report the same failure: endless particles drain phones, and they ask for the last frame to be frozen [V][windy].

## 4. Attention: motion that ends

| Rule | Source | Transfer |
|---|---|---|
| Blink 0.8 to 4 Hz, sparingly; over ~10 s needs a way to stop it | [V][ac] | Pulse 2 or 3 times at about 1 Hz, then hold steady |
| New mode gets a white box for 10 s, then plain | [V][fma] simulator docs | New or changed item gets a ring for a few seconds. "New" needs no word |
| A text change alone does not get noticed | [V][ac] | If the top alert changes kind, re-run the entrance once |
| Same item dismissed must not pop up again without a new event | [V][ac] | Visual entrance follows existing alert events only |
| More items waiting: say so | [V][ac] | "+2" in a fixed corner |
| Alert that calms down stays yellow 15 s so it can still be found | [V][ff] ForeFlight | Hold, then fade. Never cut to idle |
| Trend arrow appears above 2 kt of change, leaves below 1 kt | [V][tape] simulator docs | Same gap for the approach arrow, so it cannot flicker |

Today's rates [C from Code]: high-confidence banner 1.04 Hz, other banners 0.56 Hz (below the useful range), arrows up to 1.9 Hz, all endless while the threat is live. Several run at once at different speeds, so the screen shimmers instead of pointing.

## 5. Fixed places
**Flight mode strip (Airbus/Boeing)** [V][fma]. Five columns in a fixed order; green = active, cyan = armed. It works because the eye learns a place and then only checks it [J]. AC 25-11B adds: annunciate the **actual** state, not the switch position.

```
 today :  [SENTINEL] [ARMED] [BLE*] [WIFI*] [AIR*] [CROWD] [R8 LINK] [MUTED]  many pills (sketch)
 idea  :  Listening          Sound off            R8 linked                    3 fixed slots, no boxes
```
Slot text is a real state: "Listening" only if packets are arriving, else "Not hearing Bluetooth".
**Tape + number.** A lone number hides how close the limit is; a scale next to it shows margin [V][ac]. For us: distance number plus a short bar that empties as you approach.
- Exact places (camera, aircraft, crowd report): continuous bar.
- Estimates marked `coarse`: three steps (far, mid, near), the bands the model already has. A smooth bar would lie.

**Orientation:** left is left, ahead is up, and every small view on screen uses the same orientation [V][ac]. **Pop-ups must not cover needed data** [V][ac]. Reserve the alert slot at all times so nothing jumps when it fills.

## 6. Day, dusk, night
Marine charts solved this. IHO S-52 [V][s52] ships three separate tables. Its points:
- Design for the two extremes first (bright sun, dark bridge); normal light then takes care of itself.
- Day = large light areas with dark detail, the best contrast in sun. Night = dark ground with thin bright lines. Maximum area brightness drops from 80 to 1.3 cd/m2.
- Dimming the day table at night instead of switching tables loses information.
- A side text panel must never emit more light than the main content.
- White is the clearest text color on dark; other colors cost legibility.

Dive computers agree: Shearwater ships Standard, Sunlight and Night color themes and colors titles apart from values [V][shear]. Red light at night protects dark vision but **erases color coding** and is harder to focus for older eyes; airliners mostly stayed with white [V][fsf].

**Today [Code: `ui/display/DisplayCare.kt`]** night mode multiplies the whole screen by one amber tint. Calculated result [C], contrast on black (true-black OLED in a dark car looks somewhat better than this formula says):

| Token | Day | Night tint | What happens |
|---|---|---|---|
| Primary text | 19.1 | 4.2 | below AA for body text |
| Muted text | 8.3 | 2.3 | barely visible |
| Plate-camera cyan | 13.7 | 2.7 | turns dark green |
| Crowd blue | 5.7 | 1.7 | near-black |
| Patrol red / radar magenta | 5.7 / 7.2 | 2.5 / 2.6 | become nearly the same red |

A strong alert lifts the tint when that setting is on (amber 8.2, red 5.4), so the loss falls on idle content and ordinary alerts.
**Do:** real night tokens (dim warm white, dim amber, dim cyan, each checked), no full-screen blend, alert drawn as edge + text instead of a filled field. The setting itself stays as it is. Removing the offscreen layer also saves work per frame [J]. Do the reverse in sun: the filled amber field is the one large bright area on a dark screen. That gives day contrast without giving up dark-first.

## 7. Type and size
- **B612**: Airbus-sponsored cockpit typeface, humanist forms, regular and bold, plus a mono [V][b612]. Open humanist shapes help keep 6/8 and 3/9 apart [J]. Candidate for numerals and labels; check the license (OFL listed, EPL mentioned in history), tabular figures and how it looks at 48 sp and up.
- ustwo's car cluster chose humanist sans over square grotesques, citing research that square ones lengthen glances, and sized type by visual angle, not points [V][ustwo].
- AC 25-11B: sans serif for extreme light; capitals are fine for labels only; avoid abbreviations. Labels and units light grey, values white. That two-tone split does more for hierarchy than any box.
- Monospace is not what makes cockpits look precise. Fixed-width **digits** are [J].

Visual angle at 60 cm, cap height 0.71 of size [C]. The 12 / 16 / 20 arcmin levels (minimum / acceptable / recommended, ISO 15008) are [M]; the 2017 edition changed the height clause, so verify.

| Size | Angle | Use |
|---|---|---|
| 8 to 11 sp (common on today's HUD [Code]) | 5 to 7' | too small while driving: delete or enlarge |
| 19 sp | 12' | absolute floor for anything on the driving view |
| 25 sp | 16' | road, status |
| 31 sp | 20' | alert name |
| 48 sp and up | 31'+ | distance, speed |

## 8. Other references

| Reference | Why it works | Take | Leave |
|---|---|---|---|
| **Garmin Autoland** passenger screens [V][auto] | Same avionics, re-worded for a stranger: tapes say "speed" and "altitude", messages say what happens next | Model for the two editions: one instrument, plain words in Harkway, technical detail in lab | Long safety messages |
| **Garmin GI 275** [V][gi] | One subject in the middle, four small data boxes in the corners, strong glare handling, generous touch zones, declutter option. Reviewer still calls it a little crowded | Center + corners for landscape; declutter by default | Round bezel, synthetic terrain |
| **Voice + picture** (G1000) [V][g1000] | Voice says clock direction, high/low, miles; the symbol shows the same facts | Screen order matches the existing spoken order. No voice change | Clock directions as text |
| **ForeFlight** [V][ff] | Yellow at 45 s, red at 25 s: prediction, not raw distance | Calm-to-loud pacing on a map; big plain symbols | Teal/yellow/red icons on busy charts |
| **Flighty** [V][fl] | Airport board as model: one line per flight, decades of edits. Aims to feel "boringly obvious" | One line per detection: glyph, name, distance, direction. Best use when things go wrong | Card stacks, travel stats on the main view |
| **Apple Weather** [V][ios] | Every row shares one scale, so bars compare without reading. Users still argue what the dot means [S] | Shared scale for history and map lists. Every mark gets a label | Moving scenic backgrounds |
| **CARROT Weather** [V][car] | Built for the watch first, then grown: the glance version set the priorities. Personality can be switched off | Design the mini overlay first, HUD second | Jokes |
| **Windy** [V][windy] | Color field shows amount, streaks show direction: two variables, two channels | Two-channel idea for the map | Endless particles |
| **RadarScope** [S] | Nearly full-screen data, instant panning, trusted by professionals | Map: content edge to edge, few controls | Raw data for experts |
| **Radar colormaps** (BAMS 2024) [V][bams] | Red next to green at equal lightness fails about 8% of men; fix is steady lightness steps | Signal strength = lightness and length of one hue | Rainbow scales |
| **Sonar palettes** [S] | Humminbird's default amber works in most light: one hue, brightness = strength | Supports an amber-only strength scale | Waterfall view (surveillance feel) |
| **B&G Nemesis** (sailing) [V][bg] | Senses upwind, downwind, pre-start and changes what is prominent. At most 12 fields | Layout by state: parked, driving, alert | Changing layout mid-drive for anything but an alert. S-52 wants automatic changes under user control |
| **ustwo cluster** [V][ustwo] | Circle = information, diamond = needs action; unneeded items shrink; large color blocks stay readable when partly covered | Color block for the alert; shapes people know from road signs | Constant resizing |

## 9. What would a stranger screenshot? Four civil "signatures" [J]
```
 A  THE LAMP            B  THE TAPE            C  THE STRIP          D  THE HORIZON LINE
 +--------------+       +--------------+       +--------------+      +--------------+
 |              |       |  |  1.0      |       |Listening|Snd |      |      /\      |
 | ############ |       |  |           |       |--------------|      |     /  \     |
 | # [c] 400ft# |       |  O<camera    |       |              |      | [c]/    \    |
 | ############ |       |  |  0.5      |       |      63      |      |   /  63  \   |
 |      63      |       |  ^ you  63   |       |   Main St    |      |  /        \  |
 +--------------+       +--------------+       +--------------+      +--------------+
 one amber field on     road distance as a     three fixed words     road ahead as the
 black, nothing else    vertical scale         on top, no pills      only drawing
```
- **A** is the strongest and cheapest. Combine with **C**.
- **B** suits exact places only (camera, aircraft, crowd). Radio-only items get the three-step version.
- **D** is ownable and says "road", not "scope", but must never place a radio-only signal on the road.

## 10. Traps

| Looks like aviation | Why not here |
|---|---|
| Green monochrome head-up graphics, reticles, corner brackets, diamonds that lock | Weapon sight. Breaks product truth 4 |
| Rotating sweep, concentric rings | A scope promises range and bearing that radio-only items often lack; constant motion |
| Artificial horizon, compass rose, screws, bezels, hazard stripes | Costume with no information |
| All-caps abbreviations (ALPR, BLE, RF, TFC) | Pilots train for months; a stranger does not |
| Copying cockpit density | Pilots scan constantly and share the work. A driver has one glance |
| Red master-warning look | Reads as emergency. Overstates a sighting and causes braking |
| Full dark with no sign of life | "Is it working?" is the first support question |

## 11. Open for the lead
1. Is red used at all outside errors? My advice: no. If yes, only for the existing strong-alert condition, always with a second shape.
2. Users who learned kind by color lose that link. Glyph and first word must carry it from day one.
3. Night palette replaces the tint: same setting, visibly different result. Needs a check in a real dark car.
4. Amber, cyan and green need a color-deficiency simulation, including the rare blue-yellow type, where cyan and white may merge.
5. Aviation rules assume trained crews. They justify consistency and restraint; they do not prove driving safety. NHTSA and Android for Cars win any conflict.

Not reached: FAA site (blocked; AC 25-11B read from SKYbrary's copy), Airbus and Boeing's own manuals (mode-strip and speed-tape details come from simulator documentation), the FAA/Volpe display handbook, the ENAC study behind B612.

[ac]: https://skybrary.aero/sites/default/files/bookshelf/3530.pdf
[rule]: https://www.govinfo.gov/content/pkg/FR-2010-11-02/pdf/2010-27629.pdf
[tcas]: https://skybrary.aero/sites/default/files/bookshelf/3340.pdf
[acas]: https://www.eurocontrol.int/archive_download/all/node/10809
[g1000]: https://static.garmin.com/pumac/190-00384-13_0B_Web.pdf
[imo]: https://www.navcen.uscg.gov/sites/default/files/pdf/IMO_SN1_Circ243_Rev_2_Corr_1NavPresentation.pdf
[s52]: https://iho.int/uploads/user/pubs/standards/s-52/S-52%20Edition%206.1.1%20-%20June%202015.pdf
[fsf]: https://www.flightsafety.org/hf/hf_sept-oct03.pdf
[aea]: https://aea.net/AvionicsNews/ANArchives/DesignDisplayOct03.pdf
[atr]: https://www.scribd.com/document/663431724/COLOUR-PHILOSPHY
[saab]: https://www.manualsdir.com/manuals/746406/saab-2000-9-5.html?page=59
[fma]: https://docs.flybywiresim.com/pilots-corner/a32nx/a32nx-briefing/pfd/fma/
[tape]: https://docs.flybywiresim.com/pilots-corner/a32nx/a32nx-briefing/pfd/speedtape/
[ff]: https://foreflight.com/enhancements/improved-traffic-alerting
[fl]: https://developer.apple.com/news/?id=970ncww4
[car]: https://developer.apple.com/news/?id=kf623ldf
[ios]: https://www.macrumors.com/guide/ios-15-weather-app/amp
[windy]: https://community.windy.com/topic/8459/disable-particle-animation-but-show-wind-direction
[bams]: https://repository.library.noaa.gov/view/noaa/69256
[bg]: https://www.yacht.de/en/equipment/electronics/b-and-g-nemesis-compact-display-for-sailing-data/
[shear]: https://shearwater.com/blogs/community/customise-your-colours
[gi]: https://www.kitplanes.com/product-review-garmin-gi-275-efis/
[auto]: https://planeandpilotmag.com/garmin-autoland-activation-sequence/
[b612]: https://fontsource.org/fonts/b612/about
[ustwo]: https://ustwo.com/blog/ustwo-reimagines-the-in-car-cluster/
