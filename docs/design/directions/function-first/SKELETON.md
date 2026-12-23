# The two skeletons

`FUNCTION.md` holds. Eight grey layouts were drawn, read blind and judged. This page is the lead's decision. Two skeletons go on; everything else is out.

**ROAD** (3 of 4 judges, highest marks for several alerts): start from `layouts/free`, throw its thin ruler out, put the measured road of `layouts/road-gates` in its place, with the scale quality of `layouts/tape`. Every alert is written **once**.
**PICTURE** (the instrument designer's choice, highest promise of beauty): start from `layouts/scope-rows`, lay the road of `road-gates` through it, put the speed where the car is, as in `layouts/dial`.

Copy code from those folders as you like.

## Both

1. **Order of rows = place on the road.** Farthest ahead on top, nearest ahead, then the thin line with the little car, beside, then behind. A new leader never moves a row: only its fill and its number size change. Rows swap only after one alert has really passed another for 2 s; the leader is held 2 s unless a new one closes fast. Rows have equal height in a given count, and use the whole space.
2. **One row**, always the same seats: ring with the pictogram inside and the direction on its rim (solid pointer when known within 15 degrees, arc as wide as the doubt, two arcs for beside, dashed all round for unknown, `free` has it best); full direction word (*behind right*, not *behind*); name; **the number** (leader 72 to 78 px, others 54 to 60 in ROAD, 36 to 40 in PICTURE); trend as sign and word, or *in 17 s*; and **always the certainty in full-contrast text**: `225–900 ft`, `±80 ft`, `4 min old`, `from memory`, `likely`. In the blind test certainty was the weakest: it may not be small grey text, and *exact* is not said of a 4-minute-old report.
3. **The road and the scale:** fixed labels 100, 300, 1,000 ft, ½, 2, 6 mi (behind to ½ mi), logarithmic, never rescaled. Exact = one hard thin bar moved left or right by its bearing. Estimate = a slab from min to max with two bright ends and a bright line at the best guess. Coarse band = slab without the line. Beside = two short marks left and right of the car, one alert, not two cars. Direction unknown = hollow outline on both halves. No distance (R8 bands) = the edge of that half is lit, never a slab.
4. **Fast closing** has a sign you notice without reading (more than a second arrow) and the words *closing fast*. **Gone quiet** (`silentS`): the number goes hollow and the row says *heard 12 s ago*; it never looks live. **Passed**: behind the car line, quiet.
5. **Six or more, or three at nearly the same distance** (`jam-p`): decide it. Rows get lower in one step, never below 28 px numbers; marks on the road share the lane without covering each other. What does not fit is counted by direction.
6. **Two of the same kind** must be told apart, also on the mute key (*Mute / Radar, behind*).
7. **Head line:** hearing state only when it says something (*Listening* in calm, a loud full-width plate when deaf), the count by direction (▲3 ◀▶1 ▼1 from `board`), *+2 muted*, *Sound off* as a filled plate, LAB and R8 link in lab.
8. **Keys: the Deck.** One wide key *Mute* with sign and name of its target, 76 or more high; then *Mute all*, *Menu*, *Stop*, set apart, different in width. Floating on the dark, no docked strip, no picture above a word. Sideways they stand in a column on the driver's side. In calm the same place, quiet. A tap on a row mutes that row (undo in the row) [asked of the owner later]. In lab, *Save signals* has its own fixed place of 56 or more.
9. **One alert is a composition of its own** in the same seats: the row grows to about 300 high, number 110 to 130, ring about 120, seconds large, certainty and span spelled out. Two and three: taller rows.
10. **Calm** is the same instrument at rest: road, scale, speed, *Listening*. It must be worth looking at even in grey.
11. Speed never moves. Night and light come later, but leave tone room for them.

ROAD: road column about a third (0 to 120), speed on it as the car about 55 to 60 percent down; right-angled or straight short links to the rows, never crossing slanted lines.
PICTURE: car and speed hub in the picture, true bearings, fixed arcs, labels in one fixed column; marks carry pictograms, and only the leader's mark carries its number, the rows carry all numbers. Alerts that share a bearing and distance step aside by a fixed rule.

## Engine

`skeletons/<road|picture>/hud.js` exports `window.HUD = { draw(el, scene, opt) }` where `opt = { w, h }`. It fills `el` with the whole screen for any scene and any of the sizes 412x915, 915x412, 360x640, 640x360, and holds between calls what it needs for steady order (key it by `opt.key`, so that 24 frames on one page do not disturb each other). Every color, tone, font, radius, weight and gap comes from one theme object at the top of `theme.js`; every form (road, slab, ring, row, key, head line, link) is its own function that a look can replace. Three designers will build their looks on your file without touching the geometry engine: write it for them, with a short comment on each part.
`index.html`: all scenes of `scenes.js`. `live.html`: one 412x915 frame that plays `sim.js` through the same engine, once a second (`SIM(t)`), with `window.at(t)` to jump; plays by itself when opened normally, stands still with `?still`.
