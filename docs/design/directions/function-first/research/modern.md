# What looks like 2026, and what fits this app

Checked 22 Dec 2026. **Seen** = I looked at the picture. *Opinion* = mine. The "looks old" column and sizes marked "about" are my reading of pictures, unless linked.

## 1. 2026 against 2010 to 2018

| | Looks 2026 | Looks old |
|---|---|---|
| Radius | Two or three clearly different ones together. Google's scale runs [4 to 48 dp, then full round](https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ShapeTokens.kt). A 96 dp key is fully round and goes to [16 dp when pressed](https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/ButtonLargeTokens.kt) | One small radius on everything ([4 dp in Material 2](https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material/material/src/commonMain/kotlin/androidx/compose/material/Shapes.kt)) |
| Bars | Float clear of the edges: [64 dp high, 16 dp off the side](https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/FloatingToolbarTokens.kt), picture edge to edge behind | Full-width strip stuck to the bottom, with gradient, curve or top line |
| Spacing | Tight inside a group (2 to 4 dp), wide between groups (16 to 24 dp) | The same gap everywhere, held apart by divider lines |
| Type | One sans family, medium to bold. Lead number about 4 times its label (WHOOP, CarPlay Ultra: seen) | Hairline numbers, or many sizes close together |
| Contrast | Solid dark plates, white text; one filled light key among dark ones (Android Auto: seen) | Grey on grey; text on see-through glass |
| Depth | Two or three flat tones, at most one soft shadow | Gloss, bevel, mirror image, a shadow under each card |
| Light | Light means something: a level, a side, "this works now" | Glow as decoration |
| Color | Near-black or one deep tint, one accent, color only for state | Rainbow icons, saturated gradients |
| Lines | Fine ticks and one strong data line (Tide Guide, CarPlay Ultra: seen) | A thin border round every box |

- **Icon over label is not dead.** 2026 award winner [Tide Guide](https://apps.apple.com/us/app/id1406371071), [Oura](https://apps.apple.com/us/app/id1043837948) and [Gentler Streak](https://apps.apple.com/us/app/id1576857102) still use it, but in a floating capsule (seen). What dates it is the docked strip, tiny labels and equal weight. *Opinion: avoid it here anyway; the owner has said no.*
- **Glass was corrected.** [NN/g](https://www.nngroup.com/articles/liquid-glass/) found poor contrast, crowded small targets and moving controls. iOS 27 added [a slider up to nearly opaque](https://9to5mac.com/2026/06/12/ios-27-fixes-liquid-glass-and-not-just-with-a-slider/) and more blur. *Opinion: copy the floating shape, not the material.*
- **Big and distinct is faster.** Google reports key buttons spotted [up to 4 times faster](https://design.google/library/expressive-material-design-google-research) in the Expressive style (its own tests). One critic finds it [too dense when everything sits in a container](https://9to5google.com/2025/12/27/recap-material-3-expressive/).
- **Show screens are mocked.** The Drive on the [2027 Mercedes C-Class](https://www.thedrive.com/news/mercedes-hyperscreen-gives-2027-c-class-the-tasteful-elegance-of-a-dave-and-busters): too saturated, too much lit empty space. [Polestar](https://insideevs.com/news/787615/polestar-buttons-color-personalization/) is bringing buttons back; [Euro NCAP](https://www.euroncap.com/en/press-media/press-releases/euro-ncap-announces-2026-protocol-changes-to-tackle-modern-driving-risks) now scores them.

## 2. Ten patterns without the tab bar

| # | Pattern and real example | Mount, one thumb? |
|---|---|---|
| 1 | **Stacked wide keys, one changes shape and color.** [Google Clock](https://9to5google.com/2025/12/27/recap-material-3-expressive/): coral *Stop* block over two dark pills (seen) | **Best.** Hit without aiming. For *Mute this* |
| 2 | **Floating capsule plus one separate key.** [Material toolbar](https://9to5google.com/2025/05/18/material-3-expressive-toolbars/) (seen). Google means it for actions, not for moving between pages | **Yes**, at 76 dp high with three icons at most |
| 3 | **Keys lit only when they work.** [BMW iX3 wheel](https://newsroom.bmwgroup.com/global/new-bmw-panoramic-idrive-revolutionises-vehicle-operation-visionary-technology-package-for-the-neue-klasse-celebrates-world-premiere-at-ces-2025_20260723103915309): the seat stays, the light changes | **Yes.** Fits "no key moves" |
| 4 | **Alert takes a fixed seat, and its close button shows the time left.** [Google Maps, June 2026](https://9to5google.com/2026/06/05/android-auto-google-maps-alerts-redesign/): it no longer covers the directions (seen) | **Yes**, for undo after mute |
| 5 | **Split pair, 2 dp gap.** Material split button, [96 dp high](https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/material3/material3/src/commonMain/kotlin/androidx/compose/material3/tokens/SplitButtonLargeTokens.kt) | **Yes**, if the small half is 76 dp wide too |
| 6 | **Loose round keys down one edge.** [Maps in Android Auto](https://9to5google.com/2026/05/12/android-auto-redesign-widgets-new-update/), Rivian right edge (seen) | **Landscape**, on the driver's side |
| 7 | **Upright capsule rail.** [RivianOS 2](https://electrek.co/2026/09/04/rivian-rivianos-2-software-update-r1-r2/), Android Auto (seen) | **Landscape.** Costs too much width upright |
| 8 | **Word capsule:** icon and word on one line for the chosen page, words alone for the rest. [Google Photos](https://9to5google.com/2026/02/12/google-photos-floating-toolbar/) (seen) | **Parked**, for app pages |
| 9 | **Card that opens upward**, with a visible arrow. Trip card in Maps (seen) | Parked; while driving only by tap, never by swipe |
| 10 | **Fill column**, the level is the key. [CarPlay Ultra climate](https://www.apple.com/newsroom/2025/05/carplay-ultra-the-next-generation-of-carplay-begins-rolling-out-today/) (seen) | Parked only; dragging needs eyes |

Facts for all: Google's car rule is [at least 76 x 76 dp](https://developers.google.com/cars/design/design-foundations/visual-principles); if space is short, give up width and keep height, because cars shake up and down. Fitbit swapped its floating bar for keys at the top and became [harder to use one-handed](https://9to5google.com/2026/03/12/fitbit-material-3-expressive-toolbar/).

*Opinion, upright: pattern 1 for* Mute this *(widest key, filled only while something is live, dark but in place otherwise), beside pattern 2 with two or three icons. Pattern 4 shows* Undo *in the seat of the muted alert, never under the same finger. Landscape: pattern 6 on the driver's side. App pages: pattern 8, parked.*

**Build note:** the app uses Compose BOM 2024.10.01, which gives [Material 3 1.3.1](https://dl.google.com/android/maven2/androidx/compose/compose-bom/2024.10.01/compose-bom-2024.10.01.pom). It has no floating toolbar and no split button. Draw them as plain shapes, or raise the version.

## 3. Five looks with the lamp as the idea

The designs are *opinion*; "from" is where the idea already works. All are flat paths, at most one gradient per lamp.

1. **Headlight road.** Dark road with labelled distance lines. Exact: a short bright bar. Estimate: the road is lit from nearest to farthest possible point. Unknown distance: a lit edge without a place on the road. *From:* CarPlay Ultra's driver-assist view, grey road, distance marks, white lit bars (seen). *Risk:* "behind" needs its own stretch of road below the car.
2. **Lamp bar.** A ring or frame of 48 to 60 separate segments around the car. The alert lights the segments it may be in: 3 for exact, 15 for a wide guess, all of them dimly for unknown. *From:* [Tesla 2026.14](https://www.teslaoracle.com/2026/05/25/2026-tesla-spring-update-feature-watch-the-blind-spot-warning-accent-lights-in-action/) lights the door strip on the side of the danger; the [BMW iX3](https://insideevs.com/reviews/793046/bmw-ix3-review-neue-klasse/) tail lamp is a row of slanted bars (seen). *Risk:* says direction only.
3. **Backlit panel.** Matte near-black surface; every scale, key and seat is faintly there, and lights up when true. This makes calm look ready instead of empty. *From:* BMW wheel keys (seen). *Risk:* faint marks must never look like data, so no faint numbers.
4. **Lamp blocks.** Each alert gets a column of 5 or 6 blocks for the shared steps (100 ft to 3 miles). Exact lights one, an estimate lights the whole span, coarse lights half-bright blocks. *From:* the reported [Nothing Phone (4a) Glyph Bar](https://www.androidauthority.com/nothing-phone-4a-series-glyph-bar-3642786/), six square lights. *Risk:* rough steps, so the number must stand beside it.
5. **Lit dial.** Broad ring filled with light behind fine ticks, big number inside. *From:* CarPlay Ultra gauges, Aston Martin theme (seen). *Risk:* beautiful for one alert, crowded for five. Better for speed.

*My pick: 1 as the main picture, 2 around the car for direction and "behind", 3 as the material for keys and calm. 4 is the fallback for five alerts on a small phone.*

**How to draw light:** the eye already [adds its own halo](https://sid.org/Portals/sid/Files/SID-Digest/docs/50-3.pdf) to bright marks on black, and 8-bit screens can show very dark gradients as visible steps (same paper). *So:* hard-edged lamp, near-white core, colored body, one short falloff at most; no glow behind text; no large, very dark gradients. Ground: neutral near-black such as `#0B0C0E`, plates `#16181B` and `#22252A`, lamp white `#FFF4E0`, amber `#FFB02E` (8:1 or better on all three). Red, if used, never next to blue.

## Limits

No good close picture found of BMW's Panoramic Vision, Lucid's or Polestar's screens, or Teenage Engineering's displays; nothing here rests on them. Google Play's 2026 winners did not turn up, and [2025's](https://blog.google/products-and-platforms/platforms/google-play/best-apps-games-2025/) say little about looks. Side effect: opening one Google picture link saved a 42 KB file to this PC's Downloads folder (`How_were_reimagining_Maps_with_G.width-1200.format-webp.webp`); it can be deleted.
