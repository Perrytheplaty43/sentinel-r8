# Synthetic Vision

**An alert is light on the land, from the horizon to your feet.** The range scale lies down into an evening landscape. The rows are the near ground of the same land, terrace below terrace. Where a signal can be, the land is lit; the leader's terrace is lit from edge to edge; soft light runs down the road from the one to the other.

## What this round changed
1. **Terraces, not table rows.** Each has a lit front lip that swells about 10 dp and drops a 13 dp shadow on the ground below. The land shows through in the outer 60 dp. Over a mile away: smaller number and sign, paler ink, darker ground.
2. **One alert uses the same lit terrace**, 148 dp tall with the number at 170 dp. When a second alert comes, it shrinks and moves; nothing is swapped.
3. **Amber on four things**: area with its sign, tag, terrace, light on the road. Rings, road, dial rim and the Mute icon are white or teal; the dial has one amber pointer.
4. **The wire is gone.** The tag stands at its area (22 dp text).
5. **Signs keep their place.** The leader's sign stands in the middle of its area. Others slide along their own ring, never past the next one, and a line ties them to their true spot. Exact places closer than 30 dp become white dots and one sign that counts them.
6. **Two number widths**, 92 for single values and 72 for ranges. Room is kept for the widest value of the type, so digits do not make a row jump.
7. **Flat keys**: one Mute key, the rest plain with hairlines.

## Layers, from the back
| Layer | What it is | Changes? |
|---|---|---|
| Land (dusk, dead, night) | sky, horizon core, contour sheets, road, shade under the scale labels | static, one picture per size |
| Land, warm and cool | the same land lit amber (leader) and pale (others), seen only through windows | static |
| Rings, road lines, scale | 2 dp near the driver, .7 dp and hazier at the horizon; a ring breaks at its label; 2 mi and 6 mi fade out over 30 degrees | static per size |
| Beam | one soft sprite, stretched from the place to the terrace | with the leader |
| Slab, pool, sky arc, ring with `?` | area, exact place, no distance, unknown side | with the alerts |
| Terraces | ground, shadow, lip; the leader's is amber | with order and leader |
| Signs, tag, rows, keys | text and flat faces | text each second |

## Colour
Amber: acts on you now. All amber turns orange when it closes fast. White: any other live alert. Teal: land, scale, rest. Each also differs in shape, size and word. At night only the leader is `#FFB43C`; all else is `#B89A74`, there is no ground under the rows, and each terrace is one thin warm edge.

## For the Compose engineer
- **Pictures.** `land.js` is plain arithmetic: render at build time, one WebP per size class, or once off the main thread. Hold only the current mode in memory; `warm` and `cool` may be half size. Keep the 2 levels of grain, they stop banding.
- **Tilt.** `rise(r) = r0 + (r - r0) * tilt`. `LAND.rise`, `inv`, `horizon`, `roadHalf` are shared by land and engine. Place everything with `P(r, bearing)`, never with a plain circle. Distances to the round dial must be measured on the screen, not along the ring (`clear` in `hud.js`).
- **Rings** are filled bands between two ellipses, because their thickness changes along the way: one `Path` each, cached per size.
- **Beam** is one ready-made alpha image (`LAND.beam`), drawn with a matrix at 18 %. No blur at run time.
- **Terrace** = one path (13 points, spline), a vertical gradient, seven strokes of 20 % along its upper edge, clipped to it, for the shadow. The trace of the land uses `BlendMode.Screen`; leave it out on slow phones.
- **Sliding.** Terrace, lip and words share one key and one offset. Words of the other rows are clipped along the leader's edge, so they come out from behind it and never cross it.
- **Waking**, once: terrace, words and full colour stand on the first frame. Only light is added: a bright edge runs left to right in 250 ms, the glow settles from 140 to 100 % by 400 ms. Rows and signs slide 280 ms, words of a new quiet row fade in over 200 ms. No loops; calm has no animation.
- **Start.** The dark picture stays on top: its words fade in 180 ms, light runs once round the rim (450 ms), and a soft edge wipes the dark away from the horizon down (150 to 750 ms). Listening starts with the tap, not after the show.
- **Font**: Saira variable (SIL OFL 1.1), weight 100 to 900, width 50 to 125, tabular figures. Cap height .688: place by baseline.

## Decided against, and why
- **`= steady` while the range is hidden**: nothing on any surface may follow closeness then (audit, row 6). The words moved down to close the gap instead.
- **Labels on one radius at 120 degrees**: rings are only 10 to 13 dp apart there, the text is 13 dp tall. They stand on one slanted line across the rings.
- **Labels at 3:1**: the kit asks 4.5:1 or more. They print at 4.7 to 7; the two around the leader are white.
- **Mute icon in the leader's colour**: amber stays on its four things. White = live, grey = passed or muted.

## Needs the owner's yes
**Turn on** in the Bluetooth strip is new: the app has no such action today, and it makes a fifth target. Without it the strip works and just gets wider.

## Measured, in a browser only
Kit: 23 frames, no failures. In the sun view the dark words on amber fade more than the white rows; the big number holds. `tools/check.mjs 120`: 482 screens (every second of the live scene and all scenes on four sizes, 120 random ones), no law broken. `tools/pixels.mjs` hides each text and measures the ground behind it: only scale labels are under 7:1, the lowest 4.9 at night. **Nothing has run in Compose or on a phone.**

## Files
`theme.js` tones, sizes, seats; `land.js` pictures; `hud.js` engine; `forms.js` one function per part; `tokens.json` is written by `node tools/tokens.mjs`. `live.html`: `?night`, `?t=20`, `?still`, `?parked`, `window.at(t)`, `window.wake(ms, t)`, `window.start(ms)`. `bash draw.sh --only five-p` draws. `tools/probe.mjs` shows any scene on any size. `out/` holds every frame with flash, grey, deutan and sun.
