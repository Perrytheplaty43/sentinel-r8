# Runway Lights

**The idea.** You are on the approach at night. The screen is one piece of wet ground, and nothing on it glows but lamps. A lamp says what is true now: white is a runway that is on, green is the threshold you stand on (it is listening), amber is the one that acts on you. A dark lamp is off, so "nothing is heard" looks like an airfield without power. Every alert is one light with one path: its gate burns in the runway, the light runs along a groove and enters the slab beside it. That slab is the row.

**Why it is no string of Christmas lights.** Lamps are small, hard and white hot in the middle; the color is only in the glass. Light falls off within a few dp and breaks up on wet stone. Lamps stand in rows with one spacing law (24 dp near the car, 6.6 dp far away). Amber never decorates. Nothing blinks.

## The three ways

1. **The long approach.** One true perspective picture: the runway runs to a vanishing point, alerts are gantries on it, rows are signs that stand beside it. *Lost: perspective squeezes everything beyond 1,000 ft into a few pixels, so the measured road, the best thing the skeleton has, would be gone.*
2. **The sign field.** Rows are the lit guidance signs of an airfield, black on yellow for the leader and yellow on black for the rest. *Lost: five yellow signs are a list with colored rows, and amber stops meaning "this one, now".*
3. **The wet apron.** The one described above. *Chosen: every alert is one light with one path, rows and road are the same material, and light says who leads and how far.*

## The layers, from the back

| Layer | What it is | Kind |
|---|---|---|
| Ground (`LIGHT.ground`) | wet asphalt, grooves, paint, haze, headlights, the soft light and streaks of edge, field and green lamps | **static**, one picture for each size, day or night, listening or not. It is drawn again only when the set of lamps changes (first alert, last alert) |
| Light of the alerts (`stretch`, `pool`, `slab`, `aura`) | lit ground between least and most distance; light round one gate; the slab with the light from its lens; the spill of a lit plate | ready pictures, added on top (`BlendMode.Plus`) |
| Lamps and gates (`FORMS.road`, `bar`, `slab`, `beside`, `around`, `edge`) | hard dots and bars, core in glass | shapes. The edge lamps may go into a second cached picture |
| Groove, lens, ring, signs, words | paths, text; the leader's figures have a two-step gradient | live |
| Keys | the same concrete, smooth. Mute is lit by the pictogram of what it will mute | as slabs |

What each mark says: **one bar** = measured. **Lit ground between two rows of lamps, with a bar in it** = estimate, from least to most. **Three segments on both sides of the speed** = beside. **Dashed ring round the speed** = direction unknown. **Edge lamps of a whole half as bars** = direction known, no distance. **Grey, unlit** = muted or passed.

## For the Compose engineer

- **Light never carries a fact alone.** Without the canvas everything can still be read: size, seat, word, form of the mark. On a weak phone drop `stretch` and `pool` first.
- **The light yields to the words.** `FORMS.row` makes wash and hot spot smaller until no text of that row stands on more light than `cap`. Port that rule, not only the colors: it is what holds 7:1. Tests should read the pixels behind the text, as `measure()` in `hud.js` does.
- **Slabs.** Build one bitmap for each size, height of the lens (round to 4 dp) and tone, off the main thread, and keep them in a small LRU. A slab reaches 44 dp over its joints; draw all light first, then the words. While a slab slides, only its bitmap and its text move.
- **Pixels.** Light is added in linear space and dithered by half a step. Without the dither the dark falls show bands on OLED. `RuntimeShader` (Android 13) can do slab and stretch directly; the bitmap way works everywhere.
- **Wake-up, once, 400 ms, no loop** (`live.html`): words, bar and slab are complete on the first frame. The gate starts 1.7 times too bright and settles (0 to 300 ms), the light runs along the groove (0 to 150), the slab fills (70 to 330). It runs for a new alert and for a new leader. It changes the strength of ready pictures and one path, so no layout and no new bitmap. With "remove animations" on, start at 400 ms.
- **Calm draws nothing.** No frame is asked for until a fact changes. Speed does not move.
- **Font.** Saira variable (OFL), bundled, `wdth` 50 to 125, `wght` 400 to 800, `tnum`. Its own line box is far too tall: set ascent .94 and descent .24, or place text by its base line and the cap height .69. Large figures get narrower before they get smaller, and closer as they get narrower (`THEME.tight`).
- **Night** is a palette of its own (`THEME.tone.night`), not a filter: lamps at their lowest step, warm like a dimmed filament, no blue, no white plate, the leader's figures brightest.
- `tokens.json` is made from `theme.js` by `tests/tokens.mjs`. `tests/` holds only my checks and may be deleted.

## Known weak points

The light on a slab stops where 7:1 stops, so a lone alert is a dark amber, not a blaze. Lamps at the far end are 1.9 dp and are texture, not information. The haze and the far slabs are a cool grey; next to amber that is the look, but on a cheap LCD it will be a grey.
