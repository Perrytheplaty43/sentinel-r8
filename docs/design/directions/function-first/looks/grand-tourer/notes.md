# Grand tourer

## The idea

A very good car has no cards on its display, because it has none on its body. The screen is one dark satin surface in night blue, and that surface is also the land the car drives through. Every step of the scale (100 ft, 300, 1,000, ½ mi, 2 mi, 6 mi) is a crease that leaves the road at its height and runs away as a ridge. An alert opens the body at its own spot on the road and becomes a row. There is no link line in the normal case: row and mark are one piece.

There are two lights, and both say something:

- **Last light behind the horizon**, cool. It catches the crests and turns far folds to haze. It steps back as soon as an alert is on the screen.
- **Headlights**, warm, two cones. They reach as far as the car drives in ten seconds (`REACH`, from the speed). At rest the end is printed: "10 s ahead". Behind the car there is no headlight, so ahead and behind differ without a word.

| What | Material | Says it without color |
|---|---|---|
| acts on you now | the sheet, with one band of lacquer behind ring and number: light upper lip, one oblique sheen, darker lower side | largest number, the only light surface |
| closes fast | the whole sheet is lacquer | words "closing fast" or "fast", chevrons on the road |
| live | dark satin with a lit upper lip | white words |
| muted, passed | sunk, almost black | the word itself, gray |
| no longer heard | hollow | dashed outline, hollow figures, "heard 12 s ago" |

**One car, one line.** The dial is the car; there is no second car sign. Its rim shows every live alert: a tooth for a known direction, an arc as wide as the doubt, two arcs for either side, a broken ring for unknown. The ring in each row uses the same signs. One lit line leaves the right side of the rim and runs under the last row that is ahead. What stands under it is beside or behind.

**Distance shows in the row.** Under 1,000 ft, up to a mile, and farther are three steps (`stepOf`, 6 % slack so that a row does not flicker between two). Each step has smaller figures (58, 52, 44 dp in a full list), a smaller ring and a cooler tone, and the farthest sheet lets the land through.

**The leader comes first.** Its figures are set first; then every other number is held to a limit (`CAPS`, `capOf`) so that the leader is always at least 1.25 times the largest of them.

## Files

`hud.js` where everything stands and what it says. `theme.js` how it looks. `land.js` the static picture behind it. `signs.js` the signs of the kinds, on a 32 dp grid, for rings and keys. `checks/before` holds the version before the last polish.

## Layers, from back to front

1. **Land** (`land.js`). STATIC. One bitmap per screen size, edition, day or night, reach of the light (steps of 4 dp), and with or without alerts. It is darker behind the labels of the scale and quiet behind "Listening" and "10 s ahead".
2. **Orange light on the land** (`spill`). One radial gradient at the leader's mark.
3. **Scale** (`road`). STATIC per screen size. Ticks and labels.
4. **Marks on the road**: `slab` (exactly the span of the estimate, white line = best guess), `around` (direction unknown: thin brackets on the left half of the road, once ahead and once behind, because it is one alert in two possible places), `beside`, `closing` (chevrons).
5. **Sheets** (`body`), the leader last, each with its words in one group. Between two sheets: a seam of 1.5 dp and a soft shadow downward. No outlines.
6. **Marks on top**: `edge` (a direction without a distance: a glow at the car that runs out, so it cannot be read as a range) and `bar` (exact place).
7. **Dial**. Glass and bezel STATIC, number and direction signs dynamic.
8. **Car line, counts, keys**. Only the Mute key changes with the alert. Stop stands apart by 12 dp.

With more than five alerts (four on a small phone) sheets cannot grow from the road without crossing. Rows then stand alone; the leader keeps a solid 8 dp ribbon, the others get thin threads, each in its own lane, and the car line has a lane too (`threadsOf`).

## A new alert: 400 ms, once

| Time | What happens |
|---|---|
| 0 | The sheet stands at full size in its seat, dark, with every word light and readable. A spark at its mark on the road. |
| 50 to 200 ms | Light runs from the mark along the nose and stops before the first word. |
| 60 to 235 ms | A soft front goes over the sheet from left to right. Behind it the sheet is lit and the ink is dark. |
| 220 to 400 ms | The orange light on the land comes up. |

- The dark sheet is a second copy of row and words (`unlitOf`), laid over the finished one and wiped away by a mask. In Compose: draw the row twice, and fade the upper one out with a gradient mask 64 dp wide that moves to the right.
- The same happens when a sheet starts or stops being all lacquer. It never slides then.
- Rows that make room slide for 200 ms, measured from middle to middle, so a sheet that grows never cuts its own words. A row never slides through a sheet that has just opened; there it simply stands in its new place.
- With "remove animations" the finished picture is simply there.
- After 400 ms nothing moves except the number and, with the speed, the reach of the light.

## For the Compose engineer

- **Land.** Draw `land.js` once into an `ImageBitmap`. Better: three bitmaps (land, sky glow, headlight), the two lights drawn with `BlendMode.Plus`. Then "sky steps back" is an alpha, and the reach is a gradient mask instead of a new picture. Nothing in it runs per frame.
- **Sheet.** `sheet()` always gives the same path commands, so an old and a new outline can be interpolated figure by figure. Exception: the change between grown sheets and lone rows (sixth alert) uses another path; cross-fade there in 120 ms. `nosesOf` keeps neighbors in order where they leave the road; port it as it stands.
- **Lip and glow** are a few wide faint strokes and one thin one, clipped to the sheet. Use one `BlurMaskFilter` stroke each, or draw them into the cached layer of the row.
- **Font.** Archivo variable (OFL): one width for words (84), one for figures (100), one for scale labels (71). A text that does not fit gets smaller or shorter, never narrower. Two exceptions: a band such as 100–300 may go down to 84, NEAR and FAR to 90. "~" and "–" inside a number are set smaller and lifted. Measure each row's words against its own width (`fit`, `share`); never let them run on.
- **Three voices in a row.** The name is quiet (500), the trend speaks up (700), the certainty states a fact (600).
- **Keys.** 76 dp high upright. "Mute all" has its words first and the crossed bell below. A key pressed right after the leader changed (`GUARD`) still mutes the old one, and for `UNDO` seconds it takes the muting back (`press`, `release`).

## Checks

Run from this folder, with `node --no-warnings --experimental-websocket`:

- `checks/contrast.mjs [page]` reads the drawn pixels behind every word. The kit only compares the tones given in `data-bg`.
- `checks/drive.mjs index.html --file checks/truth.js`: what is drawn against the raw facts. Also with `checks/stress.html` and `"live.html?still"`.
- `checks/drive.mjs index.html --file checks/lead.js`: leader against the largest other number. Same three pages.
- `checks/drive.mjs index.html --file checks/keys.js` and `order.js`; `verify.js` with `"live.html?still"`.
- `../../../kit/frames.mjs checks/moments.html <folder>`: twelve moments of the drive.
- `checks/tokens.mjs` writes `tokens.json` from `theme.js`.

Last run: 23 frames and 32 hard cases, no failures. Lowest contrast on drawn pixels 7.18 in the frames and 6.98 in the hard cases (one number). Leader at least 1.27 times the next number in the frames, 1.26 in the drive.

## Known limits

- **The leader does not always reach 72 dp.** In a list, a band ("100–300 ft") reaches 56 to 58 dp, four figures with "~" 57 to 58 dp. The text column is 189 dp wide and figures are not squeezed. In hard cases: 63 dp under the Bluetooth plate, 52 dp for a band among three rows sideways. On a small phone 60 dp among three rows, 41 to 43 among five.
- **"+2 muted" is not explained.** A blind reader noted it, and it is still so.
- **Short names.** "Radar ctrl" stands where "nearest" shares the line, "Flock cam" only on a small phone sideways.
- **During the wipe** the few letters under the light front are gray for one or two frames.
- In LAB there are five touch targets, because "Save signals" is added.
- By day the leader has dark ink on orange, at night light ink on burnt red-brown.
- The land, the haze and the lips disappear in direct sun. Nothing depends on them.
