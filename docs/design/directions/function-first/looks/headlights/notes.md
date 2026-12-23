# HEADLIGHTS

## Three ways to build it

1. **The windscreen.** The driver's own eye level, one vanishing point, alerts standing in the picture. *Lost:* 300 ft to 6 miles collapse into a few pixels, "behind" has no place at all, and the rows end up as a table under a picture. That is Runway again.
2. **Film titles.** No signs, no boxes: large letters on a dark landscape, light only on the ground beside the leader. *Lost:* beautiful with one alert, but with five nothing leads in a half-second glance, and it slides back to "a dark app with a nice font".
3. **The road from above, lit by your car. (Chosen.)** The measured road of the skeleton is a real road, seen from high behind your own car, all six miles of it up to the last glow of dusk. In front lies your headlight, behind lies your tail light. Every alert is a road sign on the verge, at its place. The signs that the beam does not reach show an edge and their lettering. The one that counts stands in full beam and burns, and throws its light on the ground and on its stretch of road.
   *Won because* the light does the work: which one leads, how far, ahead or behind, and whether the app hears anything (deaf or parked = lights off) are all said by what is lit.

## What each layer is

| Layer | Drawn as | When |
|---|---|---|
| **The picture**: dusk, clouds, hills, fields, verge, asphalt, worn paint, reflector posts, both lamps of your car, the car | one bitmap (`SCENERY` in `scene.js`) | once per screen size, edition (day / night) and state (lights on / off) |
| **The lit ground**: the same land and road under one even lamp, once amber, once white | two bitmaps, seen only through windows | once per size and edition |
| Light of the leader on the ground | the amber bitmap through a soft oval mask, blend mode screen | when the leader or its row changes |
| Marks on the road: exact = a lit bar; estimate = a window into the lit road, solid ends, a line at the best guess; no distance = the edge lines of that half burn; no direction = dashed ring around the car | paths, clip path, gradient | when the distance changes |
| Arm from the mark to the sign | path with gradient | same |
| **The leader**: reflective road sign in full beam. Amber, black letters, black keyline, 4 dp facets, hot spot where the arm meets it | radial gradient, tiled 4 dp pattern, 2 strokes | same |
| Other signs: the beam does not reach them. Dark face, the edge towards the car catches light. White edge = ahead, red edge = behind, taken from the alert's place on the road, not from its seat | 2 gradients, 1 stroke | same |
| Keys: dashboard keys with a lip of light at the bottom. Amber = mutes the leader, red = Stop | gradient, short line | when the target changes |

Colors with a meaning: amber (acts on you now), red (behind you, and Stop), white (everything else), grey (muted, passed, off). Each one is always doubled by place, form or word. Deaf or parked = the car has its lights off.

**Night** is its own exposure, not a filter: the land all but disappears and the sign turns over, amber letters on a dark plate. No white, no blue.

**An alert wakes up** (`wake` in `hud.js`, 400 ms, once, only when the leader changes): glare on the sign, *under* its letters; your light runs up the road to it; then its light settles on the ground. The words are complete in frame 0. At night the glare is 10 % instead of 78 %, because there the letters are the light. With "remove animations" switched on, nothing moves.

## What a Compose engineer must know

- **Paint the pictures off the main thread, before listening starts.** They are per-pixel noise: 0.8 to 1.5 s each in the browser here, at 2 px per dp. A phone with 3 px per dp can show them scaled up; the grain is soft enough, but look at it once on the device. Port `scene.js` as it is, or ship them as WebP per size class. The road's geometry (`roadOf`) and the picture must come from the same numbers.
- `drawWithCache` for the marks, `graphicsLayer { alpha }` for the wake. No blur, no shader needed. The mask is one `saveLayer` for the leader only.
- **Letters: Google Sans Flex** (OFL), axes `wght`, `wdth`, `opsz`. Text is fitted by width axis first, size second. In the browser each new width costs time on first use, up to 2.8 s for one step; so set every style once in the background (`warm` in `live.html`). After that a step takes 15 ms at most. Compose needs the same: a `TextMeasurer` cache, filled at start. Not measured on a phone.
- Text that stands straight on the picture (scale, head line) is only safe because the left verge is painted darker. Whoever brightens the picture must run `checks/contrast.mjs` again.

## What differs from the skeleton's engine (`hud.js`)

The road narrows to the horizon and the scale figures walk along its edge; road and list moved by a few dp; the camera's name takes two lines when it stands alone; margins in the rows; closer spacing of the head line's counts when there are four; parked keys form one group; the picture layer; `wake`. Seats, order, leader, mute target and all wording are untouched. The skeleton's checks pass (`checks/`). One of them, `truth.js`, now asks "does a text stand on the road" with the road's width *at that height*, because this road is no longer equally wide everywhere.
