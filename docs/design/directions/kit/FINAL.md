# Finalist round

Sixteen directions were drawn and judged. Nobody reached award level. Five go on, merged and rebuilt. This page is the lead's decision and wins over `EXPLORE.md`; `docs/design/brief.md` still holds. The owner will see the five side by side, tap one, and live with it for years.

## What the judges said about the whole set, and you must answer

- *"Fifteen of sixteen are black with one amber thing, a big number and three grey keys. He will see five apps, not sixteen."* Yours must be recognisable as a thumbnail with the name covered.
- *"The owner asked for a glass cockpit. What makes one beautiful (fine line weights, layered depth, precise small marks, light that seems to come from inside) appears only in traces."* One crafted surface, at least, that is still cheap to draw: static gradients and fine hairlines are free, blur is not.
- *"A calm screen with desire. Most are a number, a word and black."* Calm is 95% of the drive and the first store picture.
- *"The moment of waking. That second is the product."* You draw it, frame by frame.
- *"The camera is a hammer, a webcam, a robot."* The pictograms come from one shared family now: `kit/icons.js`.
- *"The controls were placed, not designed."*

## Rules for all five

1. **Speed keeps one seat.** Same place and same size in calm and in every alert. It may only get quieter.
2. **No key changes its meaning or its place.** Stop, Sound (all), Menu. A fourth slot is empty in calm and holds *Mute this* while there is an alert. Say with words what a key does or what is on, never both ways at once. A crossed speaker means silent now, nothing else.
3. **Sharp = certain.** A point for a bearing known within 15 degrees, a blunt form for a sector, a closed symmetrical form for unknown. One rule for the driving screen, map, mini HUD and icon. The mark must have real mass: it has to survive the blur view, and may not hang on one hue against another (3:1 or more against what is next to it).
4. **The distance is the biggest thing in an alert** when there is one: 96 to 120 px, heavy. What and where come next. "Getting closer" is a small helper. At most four text lines about the leading alert.
5. **Unknown is a strong picture, not a gap.** *Radar controller* with no direction and no distance may be the most important alert there is. Print only *Direction unknown*. Never "distance not shown", "strong match", or an empty ruler.
6. **Deaf replaces calm.** When a source is lost, the word *Listening* leaves and the loss takes its place, with a broken or hatched form. It must be told from calm at the edge of vision.
7. **The default palette is the night palette of most people** (the night setting is off by default). Light budget, as printed by the checker: calm 4% or less, alert 14% or less, night alert 5% or less, night calm 2% or less. At night light one slot (the number), not a plate.
8. **The second alert is drawn on its own side,** quieter, and named in one line. Then "+3".
9. **A thread.** One element runs through everything: edge of the tab bar on Map, Logs and Setup, row marker in Logs, widget, mini HUD, notification glyph, icon. The icon is a piece of the screen, not a separate logo. The *Drive* tab icon shows the live state in small.
10. **No scale, tick or number without something to measure.** No mile marks in calm.
11. **Sound honesty.** Parked, one line says what is heard: *Bluetooth, Wi-Fi and GPS are on*. The app has no microphone.
12. **Type with character:** open license, tabular figures, open 6 and 9. Not Overpass, unless yours is Runway. Draw the big numerals yourself as SVG if that lifts them: digits 0 to 9 on one construction.

## Files, all in `docs/design/directions/finalists/<slug>/`

Load `../../kit/icons.js` (pictograms), `../../kit/streets.js` (map picture) and at the end `../../kit/kit.js`.

**`drive.html`**, frames in this order (412x915 unless noted). Facts not listed here are in `EXPLORE.md` under the same name.

| id | Facts |
|---|---|
| `calm-p` | 63 mph. Listening. No road name |
| `alert-p` | Flock camera, ahead right (exact bearing), 410 ft exact, getting closer, 63 mph |
| `nodist-p` | Radar controller, direction unknown, no distance, 6 mph |
| `faint-p` | Possible Flock battery, behind (rough), about 800 ft, 58 mph |
| `beside-p` | Radar controller, beside you, side unknown, about 150 ft, 35 mph |
| `several-p` | Radar controller ahead (rough) about 450 ft; Flock camera behind right 0.2 mi exact; +3; 47 mph |
| `passed-p` | Flock camera, passed, now behind, 300 ft, 63 mph |
| `deaf-p` | Bluetooth is off. Most signals are not heard. 63 mph |
| `muted-p` | `alert-p`, with this alert muted for 5 minutes |
| `area-p` | Play only: *Police activity nearby*, general area only. No direction, no distance, no object. 41 mph |
| `idle-p` | Parked, not listening. One start control. *Bluetooth, Wi-Fi and GPS are on* |
| `night-p`, `nightcalm-p` | `alert-p` and `calm-p` with the night setting on |
| `lab-p` | Sentinel R8 with its LAB mark: R8 detector *Ka*, ahead, 34.712 GHz, never a distance; second: Radar controller, ahead, about 300 ft; 55 mph; one key *Save signals* (today RAW RF) |
| `calm-l`, `alert-l` | 915x412: 63 mph, Listening, Highway 9 N; and `alert-p` sideways |
| `several-l` | 640x360: `several-p`, with all sound muted by the driver |

**`rest.html`**: `map-p` (412x915, own car, camera ahead right as the live alert, one remembered camera, one driver report, the alert itself visible, credits line `© Stadia Maps © OpenMapTiles © OpenStreetMap` readable, tabs Drive / Map / Logs / Setup), `logs-p` (412x915, parked: two drives today, about seven entries with kind, side, time), `setup-p` (412x915, parked: groups with summaries, one group open with three switches on and off, About & Privacy last), `first-p` (412x915, parked: page 1 of the first run with the real text from `docs/design/discovery/code-settings.md` section 7 or `FirstRunScreen.kt`, unchanged), `mini` (900x420, `data-parked data-nobars`: floating mini HUD over a light map: calm, alert, unknown, muted), `widget` (900x420, same attributes, system font Roboto only: 130, 180 and 340 px wide; listening, alert, off), `notif` (900x420, same: Android notification with the 24 px glyph, listening and alert), `icon` (900x420, same as in `EXPLORE.md`).

**`wake.html`**: one frame `wake-p` (412x915) and a function `window.wake(ms)` that draws the screen exactly as it is `ms` after the alert fired: 0 = calm, readable alert on the first drawn frame after 0, the form settles in 400 ms or less, then at most 3 slow pulses never below 60% strength, still from 3400 ms on. No CSS animation: a pure function of `ms`, so that it can be photographed. Capture: `frames.mjs wake.html out --wake 0,40,80,120,200,300,400,700,1000,1300,3400`.

**`tokens.json`**: `{ "name", "thesis", "colors": { role: { "default", "night", "use" } }, "type": { style: { "family", "weight", "size", "use" } }, "shape": {...}, "motion": {...} }`, true to the pages.

Drawing kit: `node --no-warnings --experimental-websocket "docs/design/directions/kit/frames.mjs" <page> <folder>/out --views grey,blur,sun,deutan`. Use `--board-name drive` or `--board-name rest` so that the two boards do not overwrite each other.
