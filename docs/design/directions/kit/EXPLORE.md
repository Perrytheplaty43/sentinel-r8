# Exploration round: what every direction delivers

Read first, in this order: `docs/design/brief.md` (whole file, it is the contract), then only the research files your assignment names. The current UI, for contrast: `docs/design/discovery/current/play-1-hud-02.png`.

You are one of the best interface designers alive, working on one direction. Others work on others: do not look at them. A stranger should want to screenshot your calm screen, and a driver at 70 mph should get your alert in one glance. "Fine" is a failure. So is "a normal dark app with a nicer font".

## The page

Your folder: `docs/design/directions/explore/<slug>/`. One file `index.html` holds all frames, inline CSS and SVG, no libraries. Copy nothing from other folders. At the end of the body: `<script src="../../kit/kit.js"></script>`.
Fonts: Google Fonts `<link>` (open licenses only) is fine. No raster images: draw everything in SVG or CSS.

Draw and check, from any folder:

    node --no-warnings --experimental-websocket "docs/design/directions/kit/frames.mjs" "<your folder>/index.html" "<your folder>/out" --views grey,blur,sun,deutan

It writes `out/<frame>.png`, `out/board.png` (all frames together) and the views, and prints failures: text size, contrast, clipping, overlap, touch size, share of black, light given off. Read the top of `kit/kit.js` for the attributes (`data-frame`, `data-size`, `data-touch`, `data-alert`, `data-parked`, `data-bg`). About 3 seconds a run. The kit draws the status bar (36 px, 26 in landscape) and the gesture bar: keep both areas free of your content. Keep 48 px free on the left in landscape (camera cut-out).

## The nine frames, in this order, with exactly these facts

Harkway edition unless noted. 1 px = 1 dp.

| id | size | Moment | Facts (nothing else is known; show no other data) |
|---|---|---|---|
| `calm-p` | 412x915 | Driving, nothing heard | 63 mph. Listening. Sound is on (normal, so it needs no words). **No road name**: most drivers have none |
| `faint-p` | 412x915 | A weak match | *Possible Flock battery* (22 characters). Behind, only roughly known. About 800 ft, an estimate. Match quality is low. 58 mph |
| `alert-p` | 412x915 | The hero moment | *Flock camera*. Ahead, right; the bearing is known within 15 degrees. 410 ft, exact. Getting closer. 63 mph |
| `nodist-p` | 412x915 | The hard case | *Radar controller*, a radio signal of a patrol car, strong match. **Direction unknown. Distance not shown**, on purpose, and nothing may hint at it. 6 mph. Must look finished, not like missing data |
| `deaf-p` | 412x915 | A sensor is down | Bluetooth is off, so patrol cars are not heard. Wi-Fi and the rest work. 63 mph. Must never be mistaken for calm, nor for an alert |
| `calm-l` | 915x412 | Calm, sideways, with a road | 63 mph. Listening. Road: *Highway 9 N* |
| `alert-l` | 640x360 | Small phone sideways, several at once | First: *Radar controller*, ahead (front sector, not exact), about 450 ft, getting closer. Second: *Flock camera*, behind, 0.2 mi. And 3 more. **Sound is muted by the driver.** 47 mph |
| `night-p` | 412x915 | `alert-p` with the night setting on | The same facts, your night palette |
| `icon` | 900x420, `data-parked data-nobars` | The mark | 512-style icon in a rounded square and in a circle; 48 px on a dark and on a light home screen; one-color themed version; 24 px status-bar glyph on black; the same with the LAB mark for Sentinel R8; the wordmark *Harkway* in your type |

Every driving frame also needs its controls (3 at most, `data-touch`) and shows how one reaches Map, Logs and Setup.
Words: use the brief's section 8. If you print a word that the app does not say today, that is allowed; list it in your answer.

## How to work

1. **Three ideas first.** Write down three really different ways to build your assignment. Pick the strongest and say in one line each why the others lost.
2. **The alert first,** then calm, then the rest. The calm screen must contain the seed of the alert: when it fires, the driver should feel that *this* screen woke up, not that a card was pasted on it.
3. **Look at your own pictures.** Open `out/board.png` and single frames with Read after every run. Judge them like a stranger who sees 20 apps a day. At least four rounds of real change, not just fixes. Look at the blur and grey views: what is left?
4. Zero FAIL lines from the checker at the end, or a reason per line.
5. Craft: optical alignment, one grid, numerals set with care (units smaller, baseline aligned), icons drawn on one construction with one stroke, deliberate empty space. No lorem, no invented data, no decoration that carries no fact.

If your assignment collides with the brief's hard constraints (section 4), the constraint wins. If it collides with an opinion, you may win: say so.
