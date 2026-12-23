# RACING GREEN

**One dial of deep green enamel, lit from your car.** Under the enamel lies a fine sunray engraving, as on a good watch, cut in terraces at 300 ft, 1,000 ft, ½, 2 and 6 miles. Near is high and bright, far is low and dark, so distance is seen before a number is read. What acts on you now gets no box on top: the enamel itself turns yellow there, with the same rays running through it. Orange only when it closes fast.

## Four words of material
- **Window.** Slab, tag, leader's panel and keys are holes into a second picture of the same dial in another light. That is why the rays run on from the dial into the panel.
- **Terrace.** A thin lit edge above, a shadow below. Rings and rows are steps of one stair: a row under half a mile is lit, one beyond two miles lies deep.
- **Polish.** Road, speed boss and the wells of the signs are not engraved. Quiet, dark ground for what must be read. In calm the road runs from the horizon to your feet.
- **Fall-off.** With one or two alerts the panel is a single window: green at the top, dark gold, then full light under the number. Cream letters above, dark ones below, one shape.

## Layers, back to front
| Layer | What it is | Changes |
|---|---|---|
| Picture `rest` | rays, terraces, road and its paint, one lamp at 11 o'clock | never |
| Lit edges, scale | hair lines, live; the ring opens for its label. The scale crosses to the other side as a whole when a slab lies on it | seldom |
| Slab and tag | one outline, clip into `lit` or `hot`, light fades to the edges, one line at the best guess | per second |
| Signs | cream disc: known. Dimmer and smaller: beyond half a mile. Yellow: the leader. One `?` at 10 o'clock: direction not known | per second |
| Rows | steps cut from `step`, small road with your car, signs on it in road order | per second |
| Panel, key plate | clip into `lit`, `hot`, `step`, plus edge and shadow. All keys are parts of one plate, Mute is the raised part | leader, target |

Closer is a full arrow landing on a bar (the bar is you), away is a thin one leaving it, and it points the way the thing moves on the screen. **Night:** own ramp, no lit area; the leader is amber writing over an ember, and only the near part of the road is painted.

## Waking up (400 ms, once, no loops)
0–160 ms a bright arc runs from the boss out to the alert. 120–300 the slab opens from its middle to both ends. 160–400 the panel lights from its sign outward. Every word stands at full strength on the first frame, on 80 % of the light. Strip: `out/wake/wake.png`.

## What a Compose engineer must know
- Four still pictures per window size, day or night (`rest`, `step`, `lit`, `hot`). `enamel.js` paints them per pixel: port it to a worker thread or ship them as WebP. `rest` in full size (about 10 MB at 1080 x 2400), the others do in half size (2.6 MB each). Keep the dither and ARGB_8888, else the dark greens band on an OLED.
- A window is `clipPath(path) { drawImage(picture) }`. The fade of the slab is one `saveLayer` with a radial gradient in `BlendMode.DstIn`. No live blur, no shader; minSdk 26 is enough. Shadows and the light round the panel are a few wide shapes at low alpha.
- Slab and tag are one path (`blob()` in `hud.js`: distance fields joined with a 10 dp fillet). Work it out when a place changes, not per frame.
- The wake is one 400 ms clock that drives a scale, a fan-shaped clip and a circular clip.
- Sizes are fixed per number of alerts (`steps` in `theme.js`). A new leader changes its own seat only; no row moves. The leader's number is always the largest.
- Numbers are never condensed below width 78, they get smaller. A name narrows, then goes to 19, then is said in short ("Likely router"). Fallback font: Roboto Flex.

## Points of the last review taken another way
- Mirror image of the boss on the road: `FUNCTION.md` bans it. The road has a soft sheen instead.
- Glyphs above the key words: against rule 8 of `SKELETON.md`. The Stop square stands beside its word.
- "?" on top of the ring and "Close": the top means ahead, and the engine does not know "close". So 10 o'clock and "Direction unknown", in a light that fades out and names no distance.
- A thin arc for a rough range would claim precision. The band keeps its true width, only fainter.
- Darker names at night (#8F7C55) would be 5:1. They have the darkest tone that holds 7:1.
- Dial in the middle of the sideways calm screen: the speed keeps its one seat. The enamel fills the width.
- 10 dp between panel and neighbours: rows are equal and never move, so it is 5 to 8 dp.

## Checks in this folder
`tools/check.mjs` runs the laws of the skeleton over all scenes, the drive and random scenes on four sizes (522 screens, none broken). `tools/truecontrast.mjs` reads the real pixels behind each text (lowest 7.0). `out/kit.txt` is the last run of the kit: 23 frames, no failure.

## Weak points
1. One and two alerts stand at 12 to 14 % light, deaf at 15.6 %, close to the limit of 16.
2. Six alerts are full: the leader falls to 54 dp, on a 360 dp phone with four or more to 46 dp, and "Likely patrol router" becomes "Likely router" there.
3. In the first 0.3 s of a wake the panel is at 80 % light, so its dark writing has about 6:1 on yellow and 5:1 on orange instead of 8.6 and 8.
4. "300 ft" has two seats and gives way when something stands beside you; on small phones a slab often hides one label of the scale.
5. The rays are fine. On a poor LCD in sunlight they vanish and a plain green dial remains.
6. The Mute key says "Controller", the panel "Radar controller": the long name has no room at a readable width.
7. Tested on renders only. Glare, reach and a real night drive are still to be seen.
