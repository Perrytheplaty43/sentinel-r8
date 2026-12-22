# Brand research: meaning of the name and an ownable signature

Question: what single visual idea can carry the name, the launcher icon and the HUD? Evidence and 17 territories; no pick.
Evidence marks: **[V]** read on the linked page. **[S]** seen only in a search excerpt of the linked page. **[L]** looked at directly (Google Play US web search, logged out, 2026-12-22, first 20 results per query, or our own code). **[T]** my own rough silhouette test at 108, 48 and 24 dp. **[M]** from memory.

## 1. Findings that should steer the choice

1. **The category owns navy, arcs, cars and cameras.** Of the first 20 icons for "radar detector": 14 sit on black, navy or blue; 9 draw a vehicle; 7 to 8 draw radiating arcs; 7 draw a camera; 6 contain words [L]. A dark icon with rings is camouflage there.
2. **Today's icon is that camouflage.** Two thin rings, a sweep wedge and a red blip: the same object as WiFiBle Radar, Flightradar24, AirNav RadarBox and Lighthouse on Play [L]. The rings are 1.3 to 1.7 dp thick at 48 dp, and the wedge is 27 % opaque.
3. **The themed icon reuses that colored foreground** as its monochrome layer, so red blip, cyan ring and green ring become one tint and the hierarchy disappears [L][T].
4. **The status bar icon is Android's stock compass** (`ic_menu_compass`), in all four notifications [L]. That is the brand surface a driver sees most, at 24 dp in one color. The signature must work there first.
5. **"Listening" can be misread as "microphone".** The app has no microphone permission [L], but ears, waveforms and sound rings are the visual language of voice recorders, hearing amplifiers and "ear spy" apps [L]. Any sound metaphor needs the line "listens for radio signals, not to you" near it.
6. **Do not draw what the app does not know.** The code already separates four cases: exact bearing, uncertain wedge, ahead/behind sector, and unknown direction [L]. A radio hit is often "present, getting stronger", with no direction. Metaphors that need a compass position (radar, swiveling ears, traffic display) must have an honest "somewhere near" state.
7. **Quiet must not mean "clear".** The app cannot prove that nothing is there. Dark = "listening, nothing heard". Avoid a green "all clear" look.
8. **"Hark" is also a fox-hunting cry** (hark away) [S]. Hounds, horns and a fox turn the name into pursuit. This rules out a whole family of otherwise charming logos.

## 2. The name

| Layer | Evidence | Use | Avoid |
|---|---|---|---|
| hark = listen closely, mostly an imperative, archaic | [Merriam-Webster](https://www.merriam-webster.com/dictionary/Hark), [Wiktionary](https://en.wiktionary.org/wiki/hark) [S] | The app does the listening so the driver keeps eyes on the road. One word that is an instruction and a promise | Medieval or "ye olde" styling |
| Same root as "hear" | [Etymonline](https://www.etymonline.com/word/hearken) [S] | Attention, not surveillance: hearing is passive | Eyes, lenses, scopes |
| Hunting cry, "hark back", "hark away" | [Etymonline](https://www.etymonline.com/word/hearken), [Inky Fool](https://blog.inkyfool.com/2011/10/harking-back-forward-and-away.html) [S] | Nothing | Hounds, hunting horn, fox, chase |
| "Hark! The Herald Angels Sing" | [M] | Nothing; US ears will hear it every December | Trumpets, angels, stars with rays |
| -way = road, also "manner of doing" | [M] | It reads as a road class: Highway, Parkway, Tollway, **Harkway** | |

- **Confusion risk.** A search for Harkway as an app, company or trademark returned Highway App Inc. and Headway, and no Harkway [L]. Good for ownership, bad for spelling: people and search boxes will read "Highway". The wordmark should make the **rk** pair the most memorable part, and first-run screens should show the word large.
- **Neighbors called Hark.** Hark Pro (500K+): a white concave horn on black. Hark Audio (50K+): half-disc arcs in orange and brown on cream. hear.com HORIZON (50K+): an "h" with an arc on navy [L]. Avoid all three shapes. A US application for HARK for property and personal protection was filed in late 2025 ([Justia](https://trademarks.justia.com/995/48/hark-99548596.html)) [S]. None of this is legal clearance.
- **"Driver awareness" as a search phrase returns driving schools** (Aceable, DKT, NDT, NHSA) [L]. That is a calm shelf to stand on, and very different from "police radar alerts", which returns badges, light bars and walkie-talkies.
- Voice that fits: short, spoken, low. "Listening." "Heard: plate camera, ahead." Never "scan", "threat", "target", "tactical", "armed". Code names such as `TacticalRadarCanvas` and `ArmedGreen` show how the old idea crept in.

## 3. Icon landscape on Android

### Rules (official)
| Rule | Value | Source |
|---|---|---|
| Layers | 108 x 108 dp; outer 18 dp per side reserved for mask and parallax | [Adaptive icons](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive) [V] |
| Never clipped | centered 66 x 66 dp; logo at least 48 x 48 dp | same [V] |
| Themed icon | one monochrome layer; may be a separate drawable from the foreground | same [V] |
| No monochrome layer | Android 16 QPR2 and later themes the icon automatically | same [V] |
| Play icon | 512 px, 32-bit PNG, sRGB, full square; Play adds a 30 % corner radius and shadow | [Play icon spec](https://developer.android.com/distribute/google-play/resources/icon-design-specifications) [V] |
| Forbidden | ranking, price, Play-program marks, misleading symbols such as a fake message dot | same, and [metadata policy](https://support.google.com/googleplay/android-developer/answer/9898842) [V] |

Consequence: draw **three** assets from one shape: color foreground (may have two tones), monochrome (solid, no alpha, gaps at least 2 dp at 48 dp), and a 24 dp notification glyph. A red dot in a corner of the icon could read as a fake notification dot.

### What the shelves look like [L]
| Shelf | What is there | Lesson |
|---|---|---|
| radar detector | see 1.1 | Leave navy, cyan, arcs, cars, cameras |
| police radar alerts | badges, red and blue light bars, radios, the word POLICE | Leave red+blue pairs, shields, stars |
| plate-camera maps | raven with a camera head (DeFlock, 100K+), crossed-out cameras, cyan arch over a red target (Flock U) | Activist tone. Leave cameras, birds, red targets |
| navigation | pins, arrows, folded maps, road S-curves; Waze stands apart as a face | Pins and arrows are full |
| sound identification | S-shapes, waveform bars, a deer or bird beside a waveform | A waveform means "music" or "voice" |
| hearing amplifier | about 16 of 20 show an ear, most with arcs | An ear means "hearing aid" or "spy" |
| owl / rabbit / deer / fox | cartoons and kids' games / cartoons, HareBNB / antlers and **rifle scopes** / Fox News, Firefox | Animals carry baggage; deer brings hunting |
| lighthouse | about 11 of 20 are literal towers | Crowded and generic |

**Best icon in the category: Highway Radar** (100K+). One flat orange arrow on black. Why it works: one shape, two tones, no scene, no words; it survives 24 dp. Transfers: the discipline. Does not transfer: orange on black and arrows are now theirs.

**Waze** ([Pentagram](https://www.pentagram.com/work/waze/story)) [V]: the symbol, moods, speech bubbles and icons were redrawn on one geometric grid; the silhouette is a speech bubble, so the shape says what the company is about. Transfers: one construction grid for logo, category glyphs and HUD marks. Does not transfer: cuteness and mood play; an alert about a patrol car should not smile.

### What gets found
- Search is slower when icons share colors ([Trapp & Wienrich 2018](https://link.springer.com/article/10.1186/s41235-018-0133-4)) [S]. So choose the ground color against the neighbors, not in isolation.
- Making icons more distinct in color or shape did not improve learning, but concrete imagery did ([Graphics Interface 2020](https://graphicsinterface.org/wp-content/uploads/gi2020-12.pdf), toolbars, not home screens) [S]. So a mark that can be named ("the road H") beats a pure abstraction.
- **Shelf test [T]:** I placed four rough marks between the real first 12 competitors on three grounds. On ink, all of them sank into the row. On terracotta they fought with Highway Radar. On a pale warm neutral (bone) they were the calmest and the most visible item. Pale ground also separates the store icon (day) from the dark HUD (night). Two icons in the 20 already use pure white, none a warm neutral.

## 4. Evidence bank: mechanisms worth stealing

| Reference | Mechanism | Transfers | Does not transfer |
|---|---|---|---|
| **Dark cockpit**, [Airbus deck at ICAO](https://www2023.icao.int/ESAF/Documents/meetings/2017/AFI%20FOSAS%202017/Day%201%20Docs/Day_1_2_Airbuspihlo.pdf) [S] | In normal operation the lights are out, so any light is news | 95 % of drive time is quiet: the quiet screen is the brand | Pilots are trained to read darkness as "normal"; a new user reads it as "broken". One steady "listening" mark must remain |
| **Flight-deck alert rule**, [14 CFR 25.1322](https://www.law.cornell.edu/cfr/text/14/25.1322) [V] | Red = warning, amber = caution, advisories any other color except red and green; those colors limited elsewhere; two senses for urgent alerts | Reserve red and amber for alerts, so the **brand color cannot be red, amber or orange** | Full certification logic |
| **TCAS symbols**, [Garmin](https://www8.garmin.com/manuals/webhelp/GUID-7317DC85-4516-4684-BBAF-FD7BE84D5E86/EN-US/GUID-8147FECA-1654-41F8-8E2C-0E53A44CF28A.html) [S] | Hollow diamond, solid diamond, amber circle, red square: shape and fill change with urgency, not only color | One glyph family that fills in as urgency rises | Exact positions: we often have none |
| **Pathway-in-the-sky**, [NASA study](https://ntrs.nasa.gov/citations/20040000685) [V] | Stronger tunnel graphics lowered felt workload but **made pilots worse at spotting traffic** | If the HUD draws a road, keep it thin and dim. A pretty road costs attention | A bold 3D road |
| **PAPI lights**, [FAA](https://www.faa.gov/about/office_org/headquarters_offices/ato/service_units/techops/navservices/lsg/papi) and [Wikipedia](https://en.wikipedia.org/wiki/Precision_approach_path_indicator) [S] | Four lamps; the **count** of red against white is the reading | Strength as a count of 4 lamps reads faster than 8 thin bars | Red/white pairing (color vision) |
| **Leading lights**, [Wikipedia](https://en.wikipedia.org/wiki/Leading_lights) [S] | Two marks that line up when you are on course; the misalignment is the information | Two marks close as something nears | Implies steering guidance |
| **Light characteristics**, [Wikipedia](https://en.wikipedia.org/wiki/Light_characteristic) [V] | Each light is known by rhythm, color and period, written `Fl(2) W 10s` | Category identity without color: 1, 2 or 3 marks per type, drawn still | Real blinking: motion and photosensitivity |
| **Cat's eye road stud** (Percy Shaw, 1934), [Wikipedia](https://en.wikipedia.org/wiki/Cat%27s_eye_(road)) [V] | Has no power; returns your own light only when you approach; also gives sound and feel when driven over | "Wakes only for you"; road-native; real driver safety object | The UK color code (red left, amber right, green slip road) is unknown in the US. LED studs were once suspended over flash worries |
| **Rumble strip**, [FHWA](https://www.fhwa.dot.gov/publications/research/safety/15048) [S] | The road itself warns by sound; combined strips: head-on crash factor 0.632 | The strongest existing case of "the road speaks to you" | Associated with drifting off the road |
| **Musical road**, [99% Invisible](https://99percentinvisible.org/article/groovy-roads-musical-highways-can-fun-functional/) [S] | Groove spacing sets pitch and rhythm: a road that is a waveform | A static mark spacing motif | Novelty |
| **Lane dashes**, [MUTCD](https://mutcd.fhwa.dot.gov/htm/2009/part3/part3a.htm) [S] | 10 ft line, 30 ft gap: a 1:3 rhythm every US driver knows | Use 1:3 for dividers, timelines, empty states. Subtle and ownable | Moving dashes |
| **Magic eye tube**, [Wikipedia](https://en.wikipedia.org/wiki/Magic_eye_tube) [V] | A glowing disc with a dark sector that closes as the signal gets stronger; existed because the ear alone could not find the peak | One angle = signal strength; radio-true; claims no direction | Retro green glow |
| **Squelch**, [Wikipedia](https://en.wikipedia.org/wiki/Squelch) [S] | Receiver stays silent until a signal passes a threshold | The honest word for the quiet state | Jargon: never in the interface |
| **Merlin Sound ID**, [All About Birds](https://www.allaboutbirds.org/news/whats-that-bird-song-merlin-bird-id-can-tell-you/) [S] | Live spectrogram proves it is listening; heard birds join a stable list; a name lights up again on repeat ([user report](https://www.dailykos.com/stories/2023/6/4/2172370/-Dawn-Chorus-Merlin-a-magical-tool-for-birdwatchers), one source) [S] | Items keep their place and re-light when heard again; no re-sorting while driving | The scrolling spectrogram: constant motion, battery |
| **Valentine One arrows**, [maker](https://valentine1.com/the-v1-difference/radar-locator) [S] | Three positions (ahead, beside, behind) answer "where" before "what" | Direction gets fixed slots, and the slot stays empty when unknown | Red LED look, "bogey" language |
| **Sonos pulse mark**, [Fast Company](https://www.fastcompany.com/3041367/sonoss-hot-new-viral-logo-was-a-happy-accident) [S] | Static concentric lines seem to vibrate while scrolling: energy with no animation | Motion can be implied by spacing | Moire on a screen seen in a moving car is a hazard |
| **Unknown Pleasures / pulsar CP 1919**, [Scientific American](https://www.scientificamerican.com/blog/sa-visual/pop-culture-pulsar-origin-story-of-joy-division-s-unknown-pleasures-album-cover-video/) [S] | Stacked radio traces read as a landscape; it is real radio data | Drive history as stacked traces, off-road screens only | Overused; too fine for the HUD |
| **Google and Red Dot**, [404 Media, Oct 2025](https://www.404media.co/google-calls-ice-agents-a-vulnerable-group-removes-ice-spotting-app-red-dot/) [V] | Google removed the app because it shared the location of a group it called vulnerable | Brand must be about the driver and the road, never about officers | |

## 5. Seventeen territories

Play risk = how the picture could be read by a reviewer or a stranger. "24 dp" = result of the rough silhouette test [T]; a skilled drawing can improve it. "Cockpit" = how naturally it lives in an aviation glass-cockpit style.

| # | Territory | Distinct on the shelf | 24 dp | Play risk | Drives the HUD | Honest without direction | Cockpit |
|---|---|---|---|---|---|---|---|
| 1 | Quiet dark, one glint | medium | medium | very low | very strong | yes | strong |
| 2 | Road studs that wake | high | strong | very low | very strong | yes | medium |
| 3 | The road H | high | **strongest** | very low | strong | yes | strong |
| 4 | Magic eye | **highest** | strong | low | very strong | **best** | strong |
| 5 | Sound horizon | medium | weak as arcs | very low | very strong | yes | strong |
| 6 | Attitude horizon | medium | strong | very low | strong | medium | **native** |
| 7 | Leading lights | medium | reads as a sort arrow | very low | medium | yes | strong |
| 8 | Lighthouse rhythm | low | **reads as a camera on a pole** | medium | medium | yes | low |
| 9 | Rumble strip | high | not tested | very low | medium | yes | low |
| 10 | Road as waveform | low | generic voice app | medium (mic) | medium | yes | medium |
| 11 | Tuner scale | medium | generic waveform | low | strong | yes | strong |
| 12 | Owl face disc | low | strong, slightly skull-like | medium (eyes) | medium | no | low |
| 13 | Hare, fennec, deer ears | low | strong, "Easter bunny" | low; deer medium | medium | no | none |
| 14 | Sound mirror, ear trumpet | medium | reads as a crescent moon | medium (military past) | medium | no | low |
| 15 | Human ear | very low | strong, "hearing aid" | **high (eavesdropping)** | weak | yes | none |
| 16 | Echo, ripple | very low | weak | medium (radar, sonar) | medium | yes | medium |
| 17 | Parkway sign | medium | strong if just a shape | medium (official sign, badge) | medium | yes | low |

### 1. Quiet dark, one glint
- **Idea:** a night road with nothing on it, then one point of light. Silence is the product; a sound is the exception.
- **HUD:** near-black screen, one steady "listening" mark, speed and clock at low brightness. An alert is the only bright object. All the contrast budget goes to it.
- **Icon:** horizon line, two lane dashes, one glint. At 24 dp the star shrinks to a crumb; use a disc.
- **For:** OLED-friendly, low battery, matches the dark-cockpit logic, very un-default. **Against:** a new user may think it is off; the store screenshot of an empty screen sells poorly, so show the quiet-to-alert pair. A four-point star now means "AI" [M].

### 2. Road studs that wake (cat's eyes)
- **Idea:** small reflectors that stay dark until your own light reaches them. The road tells you, for you, only when needed.
- **HUD:** a vertical chain of 5 to 7 studs in perspective. Quiet: faint outlines. Heard: studs fill from far to near as the signal strengthens. Lit count = strength, so it works in one color. Unknown direction: the whole chain warms evenly. Ahead or behind: the chain lights from the top or the bottom.
- **Icon:** three to five discs growing toward the viewer. Bold at 24 dp, but three single discs look like a snowman or a loading menu; **pairs** of discs would say "road stud" and hint at ears.
- **For:** a familiar road-safety object; lit count is color-blind safe; cheap to draw. **Against:** "cat's eye" is a British term (US: reflectors, Botts' dots); needs one line of explanation; the lit chain must not look like a distance scale when no distance is known.

### 3. The road H
- **Idea:** two uprights leaning together are lane edges in perspective, and also a pair of raised ears; the crossbar is the horizon. Name, road and listening in one letter.
- **HUD:** the same three strokes frame the screen: two thin edge lines and one horizon. Alerts sit on the crossbar. The crossbar can rise or thicken with strength. In landscape the uprights become the column edges.
- **Icon:** best legibility of the 16 shapes tested, including one-color and 24 dp.
- **For:** can be named, drawn from memory and typed; gives the wordmark its first letter; easy to add a small LAB marker for the other edition. **Against:** can be read as an "A" (keep the top open and wide). White H on blue is the US hospital sign ([MUTCD D9-2](https://mutcd.fhwa.dot.gov/htm/2009/part2/part2i.htm)) [S]: never on blue. Letter marks are common; the perspective must be exact to be special.

### 4. Magic eye
- **Idea:** the 1930s tuning indicator: a glowing disc whose dark wedge closes when the station is found. A picture of "how well do I hear it".
- **HUD:** the central instrument. Wide-open wedge = listening. Wedge closing = stronger. Closed ring = right here. One angle, readable from the corner of the eye, no needle, no rotation, no claim of direction. A small outer tick can add direction only when it is known.
- **Icon:** disc with a notch and a center dot; nobody else on the 20-icon shelf has it. It also looks like an animal's face with two ears, a happy double meaning.
- **For:** true to radio; unique in the category; one drawn arc per second. **Against:** the notch can point like an arrow, so it needs a fixed position; Pac-Man at some angles; the word "eye" must never appear in public text; phosphor green would drag it into retro.

### 5. Sound horizon (radio horizon)
- **Idea:** how far you can hear. [Radio horizon](https://en.wikipedia.org/wiki/Radio_horizon) is a real limit set by antenna height [V]; you hear over the hill before you see over it.
- **HUD:** one long horizontal line across the screen at rest. A signal lifts it like something coming over a crest; height = strength, width = uncertainty. A narrow peak when the bearing is known, a broad swell when it is not. Works very well in landscape and beside large numbers.
- **Icon:** arcs over a line read as Wi-Fi, a cast button or a rainbow. A single hill with a lit rim is better.
- **For:** the most beautiful quiet state; shows uncertainty with no legend. **Against:** the icon needs invention; a moving line can look like a heart monitor; "Horizon" is a crowded brand word (hear.com, Meta, banks) [L].

### 6. Attitude horizon
- **Idea:** the artificial horizon: calm, level, trusted by people who cannot afford mistakes.
- **HUD:** sky and ground split, fixed center reference, tapes at the sides (speed left, signal right), alerts in one fixed annunciator slot. Strong fit in landscape.
- **Icon:** split circle with a road wedge. Strong at 24 dp, but it can read as a user avatar or a steering wheel.
- **For:** proven order of information; precise and civil. **Against:** no listening in it, so the name is not explained; copying a real attitude indicator that does not move with the car would be fake data; too many tapes means clutter; avoid pitch ladders and gun-sight brackets, which read as a fighter jet.

### 7. Leading lights
- **Idea:** two lights that line up when you are on course.
- **HUD:** two marks approach each other as signal and confidence grow; aligned = confirmed. A clean way to show confidence.
- **Icon:** two triangles read as the "sort" or "expand" control [T].
- **For:** simple, geometric. **Against:** suggests steering; weak as a logo, good as a detail.

### 8. Lighthouse rhythm
- **Idea:** every light has its own signature rhythm.
- **HUD:** give each category a still rhythm mark: one bar, two bars, long-short. The same code in the alert, the map, the log and the notification.
- **Icon:** at 48 dp a tower with a beam looks like **a surveillance camera on a pole** [T]. Disqualifying as a logo here.
- **For:** the best color-free category code. **Against:** cliche as a picture; no blinking while driving.

### 9. Rumble strip
- **Idea:** the road speaks through grooves.
- **HUD:** alert entry as a short row of thick transverse bars at the screen edge; bar count = urgency. Also a texture for dividers and progress.
- **Icon:** three to five short bars narrowing in perspective between two edges.
- **For:** native to US drivers; genuinely about safety. **Against:** can look like a menu or signal icon; the feeling is "you are drifting", which is negative.

### 10. Road as waveform
- **HUD:** the lane line becomes a trace when something is heard.
- **For:** explains name in one second. **Against:** the most used cliche in audio; implies recording; live waveforms cost redraws. Only the version where a **1:3 lane dash** changes height is worth exploring.

### 11. Tuner scale
- **Idea:** a radio dial with one needle finding a station.
- **HUD:** horizontal scale with fixed zones per category (car, camera, aircraft, crowd); the needle or lit zone shows what was heard. Fixed places are learned quickly, as on a real dial.
- **For:** precise, elegant, color-free by position; links to cockpit tapes. **Against:** four radio types on one scale is a fiction, so label zones; the icon looks like a waveform [T]; retro risk.

### 12. Owl face disc
- **Idea:** an owl's face is a dish: [the ruff collects and focuses sound, and offset ears give direction](https://en.wikipedia.org/wiki/Sound_localization_in_owls) [V]. Hearing in the dark.
- **HUD:** a wide heart-shaped frame that focuses toward the center; weak link.
- **For:** the most accurate "hears at night" animal; heart outline is friendly. **Against:** people see eyes, so they think "watching"; Play is full of owls (education, sleep, Owl Labs) [L]; a night predator.

### 13. Hare, fennec and deer ears
- **Idea:** a prey animal that listens to stay safe. Rabbit-family ears swivel to find where a sound is ([vet article](https://www.veterinaryirelandjournal.com/small-animal/161-companion-rabbits-a-case-study-concerning-human-directed-aggression)) [S].
- **HUD:** two ear strokes that lean; needs direction to be honest.
- **For:** hare is the right moral position: alert, not hunting. **Against:** silhouette reads as Easter, Playboy or games [T]; fennec is taken by a French driving app that shows the animal on a night road (Fennec, 100+) and by Firefox [L]; deer sits among rifle scopes [L]. The usable part is **two leaning strokes**, already present in territory 3.

### 14. Sound mirror and ear trumpet
- **Idea:** the [concrete listening dishes at Denge](https://en.wikipedia.org/wiki/RAF_Denge), built to hear aircraft before radar [S]. Beautiful monumental shapes.
- **HUD:** a concave arc that gathers toward a focus point; strength moves the point to the focus.
- **For:** a real, little-known story, literally "hearing aircraft". **Against:** military air defense; Hark Pro already uses a concave horn; at small size it is a crescent moon.

### 15. Human ear
- **For:** instant "listen". **Against:** hearing-aid shelf; "ear spy" apps; body parts look odd in a car; implies the microphone. Use at most as a small accessibility icon for sound settings.

### 16. Echo and ripple
- **HUD:** rings from the center. That is today's radar.
- **For:** familiar. **Against:** the emptiest cliche, active sonar meaning (we send nothing), implies distance rings we may not have.

### 17. Parkway sign
- **Idea:** treat Harkway as a road class with its own sign system.
- **HUD:** alerts as road signs: one plate, big legend, high contrast, familiar reading order.
- **For:** the most legible typography tradition for drivers. **Against:** shields look like police badges; copying official signs could mislead; the look says "navigation". Use the typography, not the shield.

## 6. Combinations

**Reinforce each other**
- 3 + 1: H frame, dark until heard. One geometry for icon and screen.
- 4 + 1: a single instrument that opens and closes on a dark screen.
- 5 + 6: a horizon that is both the calm line and the cockpit reference.
- 2 + 8: stud count for strength, rhythm marks for category. No color needed at all.
- 11 + 6: tuner scale as a cockpit tape.

**Fight each other**
- 4 with 6: two round instruments. 2 with a full road picture: clutter, and the NASA result warns against it.
- Any animal with a cockpit style: toy against instrument.
- 10, 15 or 16 with the promise "no microphone".

**Avoid in every direction:** reticle, crosshair, brackets around a target, hexagon armor, stencil type, badge, star, red beside blue, sirens, camera pictures as the logo, rotating sweep, "threat" wording.

## 7. Requirements for the signature

1. Reads in one color at 24 dp, 48 dp and as a large HUD element.
2. Has a visible, still **listening** state, different from **stopped**.
3. Strength is shown by count, length or angle, not only by color.
4. Has an honest state for "heard, direction unknown".
5. Changes only when data changes. No idle loop. One entry motion for an alert, removed under reduced motion.
6. Brand hue is outside red, amber, orange and police blue. Neutral ground plus one quiet hue is enough.
7. Leaves a corner free for a LAB marker, so both editions share one system.
8. A stranger can describe it in five words, and none of them is radar, police, target or spy.

## 8. Cheap tests before choosing
- **Shelf:** place each icon among the real first 12 for "radar detector" and for "driver awareness", light and dark launcher, themed on and off.
- **Two seconds:** show the HUD for 2 s at arm's length, then ask: is it on, did it hear something, how strong?
- **Five words:** ask five people what the icon shows. Reject on "camera", "Wi-Fi", "rabbit", "police".
- **Misreading:** say "Harkway" aloud and ask people to type it.

## 9. Gaps
- Owl, hare and deer hearing comes from general pages, not primary studies.
- Icon-search studies were read as excerpts (pages blocked access). Icon counts are one US session on one day, by eye.
- Silhouettes were quick drawings; a weak result is a warning, not a verdict.
- Trademark status needs a proper search.
