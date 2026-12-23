# The look

The function is settled in `fn/skeletons/`. Now it must become something the owner wants to show people. His words: *"make it look insanly nice and upto date"*, *"truly impressive and super nice"*, *"straight out of 2010 iphone"* about the old bar. He did not really like five polished dark designs; the one with light on a night road was the best of them. He picked **aviation glass cockpit** as the family at the start: civil, precise, light from inside.

## The bar

Put next to the instrument display of a 2026 sports car, Flighty, a Garmin glass cockpit and the best of this year's design awards, yours must hold. *A dark app with a nice font* is a failure. So is *a settings list with colored rows*. A stranger must recognise it as a thumbnail, and must want the calm screen on his phone in the car.

What usually kills it: flat grey rounded boxes on black; everything the same weight; one amber thing on black; outlines instead of light; decoration that means nothing; a picture on top and a dull list below that do not belong together. **The rows must be part of the scene, not a table under it.**

What makes it: one idea carried by every part; real depth (what is far is dimmer, cooler, smaller; what is lit throws light on what is next to it); material you can feel in the road, the keys and the number; jumps in scale; fine line work at the edge of what is visible beside very large type; color used rarely and with full conviction; perfect optical spacing.

## What is allowed

- **Static layers may be as rich as you like**: texture, soft light, grain, haze, terrain, blur. The app draws them once into a cached picture. Build them in SVG, CSS or canvas in the page (no picture files from the web, no AI pictures). Only what changes with an alert must be cheap: paths, gradients, text, a ready-made light spot moved to its place. Name in `notes.md` which layer is static.
- Light budget (the kit prints it): calm 6% or less, alerts 16% or less, night five alerts 6%, night calm 2.5%.
- Contrast: alert text 7:1 on what is really behind it, everything a driver needs 7:1, marks 3:1. Colors: at most four that mean something, never alone, no red with blue. **Amber or its warmer cousins mean "acts on you now"**; not a general brand color on ten parts.
- Fonts: open license with tabular figures. Look for character: Google Sans Flex, Mona Sans, Roboto Flex with width, Archivo with width, Geist, Instrument Sans, Saira, Sofia Sans, Red Hat Display. Not Inter, Barlow or Overpass. Drawing the big figures yourself is welcome.
- Night is its own composition of light: warm, nearly black, the leader's number the brightest thing, no blue, no white plates.
- Nothing may lose function: sizes, seats, certainty text, order and marks of the skeleton stay. You may move things a little when it helps both. If the light makes a number harder to read, the light loses.

## Deliver, in `fn/looks/<slug>/`

Copy the engine of your skeleton and build on it. `index.html` with all scenes of `scenes.js` in order; `live.html` as in the skeleton, with your look, where an alert waking up is worth watching (readable on its first frame, then light settles in 400 ms, no loops); `tokens.json` (`name`, `thesis` in one line, `colors` with default and night, `type`, `shape`); `notes.md` (one page: the idea, what each layer is, what is static, what a Compose engineer must know).
Draw with `--views flash,deutan,sun`. Look at every frame at full size, then `flash` for `five-p`, then the thumbnail of the board. Work in rounds: first one frame, `five-p`, until it is truly good, then `calm-p`, `one-p`, `night5-p`, then the rest. At least five rounds of looking. After each: *what would an award jury mark down first?* Fix that.
