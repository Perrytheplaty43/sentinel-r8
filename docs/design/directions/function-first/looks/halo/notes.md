# HALO: how it is built

**The idea.** Your car is a lamp on a wide disc of dark smoked glass, seen from above and behind, the way you see the road. The disc runs to the horizon: its edge is the 6 mile ring. An alert lights the same glass from within: exactly the piece where the thing can be, brightest where it most likely is. Its row is the same glass with the same light, falling in through the upper edge, where the car is. Two sources, no others: white from under the car, amber from the alert that acts on you now. Only "closing fast" fills a surface, in orange. So a full surface means one thing.

**The layers, from the ground up**

| layer | what it is | when it is drawn |
|---|---|---|
| 1 disc (`crystal.js`) | ground, steps, road, horizon with a tick every 10 degrees, ring of light around the speed, rings that stop at the dot of their label; at rest the light runs on behind the last ring | **static**: one bitmap per screen size and mode (calm, alert, not hearing, off, night calm, night alert) |
| 2 light of the leader (`F.light`) | a pool on the ground; the steps and road lines near it once more in its colour, exactly on their bright edge | when the leader changes |
| 3 blocks (`F.slab`) | from nearest to farthest: 1 dp edge, one ramp from full at the best guess to 35 % at both ends, bright line at the best guess. No best guess known: even, a little brighter at both ends | paths, as the numbers change |
| 4 signs | one pictogram per alert, filled. **Hollow = known only from memory** (picture, row and mute key). Exact: it stands on its bar. In a crowd or on a block: a dot at the true place, a hairline, and all signs on one arc outside, in the order of their bearings | paths and text |
| 5 rows | steps of the disc; the leader's band; text | paths and text |
| 6 keys | one straight bar, flat, 2 dp gaps, radius 24 outside and 6 inside | paths and text |

**Calm** is layer 1, "Listening", "Sound on", the scale and the keys. Nothing moves. The lamp has full power here and gives way to an alert (.72).

**An alert wakes up** (`live.html`, `wake.html`, `wake/`): every word, number and mark stands in its place at full strength on the first frame. Then once, in 400 ms, the block cools from near white to amber and the pool runs out over the ground. No loops. What moves slides in 280 ms.

**Type.** Size and width are fixed per row step (`steps` in `theme.js`). A string that does not fit gives way alone (`give` in `seats`); no other row changes with it. Units have one voice: half the size of their number, 23 dp at least. A frequency is set smaller than a distance and always says "no distance". Signs of movement are one family: two chevrons towards or away from the car (away: 60 %), three on a plate for closing fast, a bar with a dot for steady, turned by the side the thing is on.

**For Compose**
- Geometry (`polar` in `hud.js`): a point `r`, `b` on the disc is `X = r sin b`, `Z = r cos b`, `s = D / (D + Z)`, screen `x = cx + X s`, `y = cy - t Z s`. Distance to `r` is logarithmic between the six `rings`, never rescaled. `raw` is the way back. The LAB screen has its own, smaller rings (`lab`), because its bands need room outside the disc.
- Rings are not ellipses with one centre: draw them as cubic Beziers, one piece per 30 degrees, tangents from the same formula (`curve`).
- Gradients across a block: `RadialGradientShader` with a local matrix that squeezes y (`onDisc`), exact on the block's own bearing.
- Layer 1: compute once off the main thread into an `ImageBitmap` at device pixels, in linear light, with the one-step dither (without it the dark gradients band). `crystal.js` has the formula for one pixel; it could also be AGSL drawn once into the bitmap. Prepare the alert bitmap while it is calm, so that the first alert does not wait for it. The frames here use 2 px per dp, so fine edges look a little stepped when magnified; device pixels cure that.
- No `BlurEffect`, no `BlendMode`. Every soft edge is a gradient.
- The leader's band may reach up to 9 dp over the free space of its neighbours (11 when closing fast), so no row moves when the leader changes. The car line sits in the middle of what is left.
- Parked: Map, Logs and Setup lie where the keys were. After Stop let the bar take no tap for about 600 ms, or a double tap opens Setup.
- Font: Google Sans Flex (OFL), axes wdth, wght and opsz, `tnum`. With another font measure again.
- Night is its own set of tones and its own bitmaps. No full fill there, not even for closing fast.
- Reduced motion: skip the 400 ms, draw the end.
- Nothing of this has been tried in Compose yet.

**What changed in this round** (the version before it is in `prev2/`, the one before that in `prev/`)
Band and block are one material (the brown wall, the mirror and the lip are gone). Straight, flat bar of keys. Fixed type per step. Two and three alerts stack name over number, so both are larger. Far labels in one column, each tied to a dot on its own ring; no dark patches beside them. No distance in the picture any more, in any frame: the row says it. Smooth faces instead of facets. One family of movement signs. Ka and K: thick arcs outside the disc that say "no distance". Crowds on one arc. Side and distance unknown: a thin broken ring and a question mark. Calm and parked without empty rings.

**Asked for, and not done**
- *"steady" while the range is hidden below 10 mph.* The brief forbids it: no word may change with closeness there. The frame says only that the distance is hidden.
- *Calm sideways centred on the screen.* The speed keeps one seat, and alerts need the right half. The disc stays left; the seam and the panel are gone.
- *Units at exactly 48 %.* They would fall to 18 dp in the crowded rows. They stop at 23.

**Checked** (`draw.sh`, `tools/`)
- The kit: 23 frames, no failure, one warning (the LAB screen has five touch targets; Save signals is one more).
- `contrast.mjs` measures the pixels really behind each text: all alert text averages above 7:1. The lowest is the scale label "100 ft" at rest, 6.1, because it lies in the light of the lamp.
- `check.mjs`: the live scene second by second and all scenes on four sizes, plus 400 random ones. One law broken: in one random scene on the small phone sideways an aircraft covers 4 dp of the label "½ mi".
- `live.mjs` runs `live.html` through all 54 s: no motion longer than 400 ms, no loops, nothing running afterwards. `livemoments.mjs` photographs it; 12 moments and 18 replayed ones (`moments.html`) were looked at.

**Weak**
- The leader's distance is 72 dp or more with up to five alerts on the normal phone (71 for the long 100-300). It is 52 among six and with five sideways, and 54 with three on the small phone.
- The second line is 19 to 24 dp. In the blurred view it can be told that it is there, but not read. Number, block and band can.
- With one closing fast among four on the small phone the band almost touches the line above it.
- When something exact lies in the middle of the leader's block, the leader's sign steps to the side of its centre line. The block itself stays true.
- For 5 s after an alert has ended its seat stays empty, so one alert can stand between two empty steps.
- "+2 muted" is quiet on purpose, and a blind reader did not find it.
