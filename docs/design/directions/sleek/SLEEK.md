# Sleek

The owner saw `ref/REJECTED-glass-cockpit.png` and `ref/sports-car.png` running live and said:

> i actually like where glass cockpit is going. i also kinda like elements in sports car, if you could maybe incorporate some stuff you see fit into glass cockpit it would be nice. but i still dont overall like the design style of it like it looks like a xbox 360 windows 7 style and the random globe or smoke in the background just look stupid. the whole thing looks like a old mobile game. im looking for a sleek cool modern design

Six AI judges and a jury had called the same picture modern, 8 of 10. **They were wrong and he is right.** So distrust the first thing that looks impressive to you. Spectacle is what dated it.

## Why it looks old

| What he saw | What it is | Instead |
|---|---|---|
| Globe, smoke | drawn land, horizon light, contour lines, haze | **Nothing.** The ground is one flat tone. What is on the screen is information |
| Windows 7 | gradients on plates, light upper edges, wavy edges, shadows, see-through layers | One flat color per shape, clean straight or perfectly round edges |
| Xbox 360 | glow round every live thing, teal with amber, bevelled round badges with a tick ring | No glow at all. Black, white, greys and **one** signal color. Bare pictograms |
| Old mobile game | squared techno letters, outlined words, heavy icons, every part decorated | One calm, excellent modern sans. Weight and size do the work |
| Busy | everything has a frame, a second sign and a second label; rows pressed together | Each fact once. Air. Alignment to few, strict lines |

## What sleek means here

Look at `ref/carplay-ultra-road.jpg` (the road in the middle of the cluster: black, a grey road, plain white bars, three small labels, lots of empty black) and `ref/rivianos-2.jpg` (flat light plates, black dock, few sizes of type). Also in your mind: Flighty, Linear, Nothing, Polestar, Waymo, the current Google Maps and Apple's own Weather and Fitness. Common to all: **fewer things, drawn perfectly.** Confidence instead of effects. Big jumps in size (4 to 1). Very tight inside a group, very wide between groups. Optical alignment. Continuous, generous corners or none. Color appears once and means something.

It must still be cool: somebody should want it in his car. The coolness comes from proportion, one strong and unexpected graphic idea, superb figures and how the alert takes the screen, never from texture or light.

## Hard rules (`node (the working folder)/sleek/lint.mjs <page>` counts them)

- No background art. No glow, blur, shadow, bevel, texture, grain, see-through glass, outline round text.
- No gradient, with one exception: a line or road may fade into the ground at its far end.
- At most 8 tones in a frame including black and white, one signal color family. No teal with amber. A second hue only if you can defend it.
- At most 6 text sizes and 3 weights in a frame. Nothing below 17 px, second lines 19 or more. No squared or techno typeface (Saira, Rajdhani, Orbitron, Exo, Michroma are out). Good: Geist, Google Sans Flex, Instrument Sans, Hanken Grotesk, Host Grotesk, Schibsted Grotesk, Onest, Figtree, Inter Tight, Funnel Display, Bricolage only if you must. Tabular figures, open license.
- Contrast 7:1 for all words on an alert, 4.5:1 for scale labels, 3:1 for marks. Touch keys 76 high, 56 wide at least.

## What stays from Glass cockpit

Car in the middle of the upper picture with the speed at it, alerts around it at their **true side and true distance** (logarithmic scale, fixed labels 100, 300, 1,000 ft, ½, 2, 6 mi, ahead up, behind down), rows below in the order of the road (farthest ahead on top, then *You*, then beside and behind). The most important alert has the one filled row with the largest number. An estimate is an area from its smallest to its largest value, an exact place is one crisp mark.

## What comes from Sports car

Choose what serves your idea, at least three: one straight, honest scale with evenly aligned labels (the staircase of labels in the old picture is ugly) · an alert is visibly **one piece** with its place on the road · every number large, not only the first · solid signal color with near-black figures · the lane that shows how far you drive in ten seconds · keys as one well-cut group with *Stop* set apart.

## Each row says, once each

What (pictogram and name) · how far (the largest thing) · which way (word, plus one clear sign) · closer, steady or away (sign and word) or *in 17 s* · how sure (`225–900 ft`, `±80 ft`, `4 min old`, `rough`). Find the quietest arrangement that still reads in a glance: that is the design task. Drop what is not in this list. Counts by direction on top may go if the picture tells it; *+2 muted* stays.

Known faults of the old one, do not repeat: labels climbing diagonally; a *100* standing in the gap of the next ring; rows 2 px from the filled plate; three alerts becoming a "3"; the span of a near alert drawn outside its true range.

## Deliver

Folder `sleek/v/<key>/`. `index.html` with three frames 412x915 from `fn/scenes.js`: **calm-p, one-p, five-p**, in this order (scripts: `../../../kit/icons.js`, `../../../fn/scenes.js`, your `draw.js`, at the end `../../../kit/kit.js`; frame markup as in `fn/looks/grand-tourer/index.html`). Draw from the data with one function, no traced numbers. You may take pictograms from `kit/icons.js` or draw simpler, better ones: one family, one weight. `idea.md`: ten lines at most: the graphic idea in one sentence, what came from Sports car, tones, font, what you threw out.
Draw with `node --no-warnings --experimental-websocket (the working folder)/kit/frames.mjs <page> <folder>/out`.
