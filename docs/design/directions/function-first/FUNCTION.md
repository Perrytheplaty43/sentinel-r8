# Function first: the driving screen, second try

This page wins over `kit/FINAL.md`, `kit/ROUND3.md` and `kit/EXPLORE.md`. `docs/design/brief.md` still holds for facts, contrast, sizes, honesty, cost and the two editions, except where this page says otherwise.

## What the owner said after seeing five polished designs

> I really dont like any of the designes but runway is definitly the best, but the button bar at the bottom looks straight out of 2010 iphone and its hard to get all the information you would want from an alert or multiple alerts at a glance and it is missing so much of the accurate ranging and direction and distance information at a glance, i want the ui to be truly impressive and super nice while being a functional as possible like it should be as optimal as possible functionally first then you make it look insanly nice and upto date

He is right, and the cause was our own rules: "at most four lines", "the second alert in one line, then +3", "no scale". They made calm posters. **They are cancelled.** He drives with this. He knows radar detectors. He wants an instrument that tells him everything that matters, fast.

## The job

At one glance (2 seconds, 60 cm, a mounted phone, 0 to 80 mph) the driver knows:

**About every live alert, up to five at once**
1. what it is (kind),
2. which way it is, as precisely as the app knows,
3. how far it is, as a number,
4. how sure that is (exact, or somewhere between A and B),
5. whether it comes closer, stays, or goes away, and for a fixed thing ahead about how long until he is there.

**About the whole picture**
6. how many there are, which matters most, which is nearest, whether anything is behind him,
7. his speed, whether the app hears everything, whether it will make a sound.

More than five: the rest is counted, and says what the count hides (muted, on another road).
One alert must be readable in half a second. Five must still be readable in one two-second glance: big number and direction for each, not one hero and a footnote.

## Truth (what the engine really knows)

`fn/scenes.json` holds the scenes with the real fields; `fn/scenes.js` gives the same as `window.SCENES`. Use nothing else. Fields you must show the meaning of:

- `bearing` (degrees from straight ahead, right positive) and `bearingUnc`. 15 or less: a point. More: a wedge or arc as wide as the doubt. `relative` only: the sector (ahead 110, ahead left or right 75, beside two arcs of 60 because radio cannot tell the side, behind 110). Unknown: all round, never "ahead".
- `ft`, `minFt`, `maxFt`, `exact`, `coarse`. Exact: the number. Estimate: `~` or `about` and **the span drawn to scale**, and readable as words where there is room ("250 to 800 ft"). Coarse: `100–300 ft`, `NEAR`, `FAR`. None: a strong form of its own. Never a stale or invented number.
- `trend` (closer, steady, away), `fastClosing`, `passed`, `silentS` (last heard), `strength` 1 to 8 (never in Harkway while the range is hidden), `confidence`, `ageMin` for reports, `altFt` and `circling` for aircraft.
- `etaS`: only for fixed things ahead (cameras, reports) = distance over speed. It is a display fact, computed from what is on screen. Say it like "7 s".

One scale for all alerts on the screen, so near looks near. The scale may be bent (logarithmic or stepped: 100 ft, 500 ft, 1000 ft, half a mile, 3 miles), but it must be labelled and the same for everybody. It may adapt to the farthest alert only in clear steps.

## Rules that stay

- Speed keeps one seat. No key changes its place or meaning under a finger. Driving targets 56 dp or more, *Mute this* and *Stop* 76 if they fit, at most four controls. Smallest text 19 px; every distance in a list 28 px or more; leader distance 72 or more. Alert text 7:1.
- Color is never the only signal. The kind has a pictogram (`kit/icons.js`) and a word. Four coding colors or fewer, no red with blue.
- Cannot hear (Bluetooth off) never looks like calm.
- Order must be steady: an alert may not jump about while its number changes. Say how your layout keeps things still when the leader changes up to 4 times a second.
- Calm: zero animation, light 4% or less. It is still the instrument at rest, ready, and worth looking at. It is not empty.
- Civil, never military: no crosshair, no target box, no sweep.
- Portrait and landscape are two compositions, not one squeezed.
- Cheap to draw in Compose: paths, gradients, text. No live blur.

## What looks old, and may not appear

An icon-above-label tab bar along the bottom with a gradient or curved top; glossy keys; a row of four equal grey squares; pills and thin borders on everything; monospace; a mirrored reflection; neon glow as the main effect; the same picture twice.

## Tools

- Pictograms `kit/icons.js`, map picture `kit/streets.js`, and at the end of every page `kit/kit.js`. Each frame: `<section data-frame="one-p" data-size="412x915" data-label="One alert">`. Look at `final/runway/drive.html` for how a page is made (not for its layout).
- Draw: `node --no-warnings --experimental-websocket "<scratchpad>/kit/frames.mjs" <page> <folder>/out --views grey,glance --board-name board`. It writes one PNG per frame, a board and a list of checks.
- `<scratchpad>` = `(the working folder)`. Write only inside your own folder there. Never change the repository, never touch a phone, start no server.

## The frames (`fn/scenes.js`), same ids in every folder

`calm-p one-p oneest-p nodir-p two-p three-p five-p five2-p behind-p passed-p mutedone-p deaf-p parked-p lab-p night5-p` (412x915), `calm-l one-l five-l` (915x412), `three-s` (360x640), `three-sl` (640x360).

Build your page as a small engine: one function per layout part that takes a scene and draws it, so that every scene comes out of the same code and a changed number moves the right mark by the right amount. Do not draw 20 pictures by hand.

- `five-p` then `five2-p` is the test for calm order: same five alerts 6 seconds later, another one leads.
- `say` in the scenes is how the app writes the distance today. You may write `1,050 ft`. Do not change the value.
- An estimate like *~450 ft* really means *225 to 900 ft*. That is what the radio can tell. Showing that honestly **is** the accurate ranging he asks for.
- `strength` is null when the app only computes it (cameras from memory, reports, aircraft). Then do not show it.
