# Research: premium in-car UI

Question: how do the best in-car displays show speed, a hazard with direction and distance, and a calm default?
What is the best design for "nothing is happening"? Written 2026-12-22.

**Evidence tags.** `[V]` read on the linked page. `[I]` looked at the maker's product image. `[S]` seen only in a search
excerpt, page not opened (several sites refused automated reading). `[M]` from memory, check before relying on it.
`[C]` own calculation. `[J]` own judgement.

## 1. Answers first

1. **"Nothing is happening" should be dark but not blank.** Show one big number (speed), one small proof that the app is
   really listening, and a visibly empty place where an alert will appear. Everything else is off until it is abnormal.
   Saab, Porsche, Polestar, BMW Motorrad and airliner cockpits all arrived at the same answer (section 2).
2. **Direction is a shape in a fixed place, not a word or a scope.** The strongest reference is the Valentine One arrow
   stack: three outlines that never move; the active one fills. Readable by shape and position, with no color (section 3).
3. **Distance is a position on one line.** Garmin's bike radar and TomTom's route bar both use a one-dimensional strip.
   It is faster to read than a round radar, and it does not claim a precision that radio signals do not have.
4. **Quiet must be told apart from broken.** A dead app and a calm app look the same. Every quiet reference above keeps
   its fault warnings alive in quiet mode. This is the main trust problem of this product.
5. **Today's HUD fails basic legibility numbers.** Most HUD labels are 8 to 11 sp, about 5 to 7 arcminutes tall at 60 cm.
   Google's in-car minimum is 24 dp. The alert red `#FF2A3B` is 5.6:1 on black: it misses the project's own AAA rule (7:1).
6. **Premium comes from subtraction**: one typeface, one accent, almost no boxes, big size steps. None of the
   product images looked at draws an outline around the speed.

## 2. The calm default: "nothing is happening"

### Saab Night Panel (1990s to 2000s): the best precedent
- One button leaves the speedometer lit, only up to 140 km/h, and turns the other gauges off. Each item returns by itself
  on its own condition: fuel under 15 L, engine hot, high revs, speed over 135 km/h. Setting changes light the display for
  10 seconds. Warning lights keep working. `[V]` [9-5 manual](https://www.manualsdir.com/manuals/746406/saab-2000-9-5.html?page=59)
- **Why it works:** every hidden item has a written rule for coming back, so darkness carries information: "fuel is fine".
- **Transfers:** write a *return rule* for every status item. GPS, Bluetooth, Wi-Fi, aircraft feed, crowd feed, battery, detector link:
  invisible while healthy, back by themselves when not. Changing a setting shows its state for a few seconds, then fades.
- **Does not transfer:** needles falling to zero. A phone that suddenly shows less reads as a crash; fade it.

### Porsche Taycan "Reduced", Polestar 3 "Calm", BMW Motorrad "Pure Ride"
- Porsche Reduced: speed, road signs, and navigation as one minimised arrow. `[V]` [Porsche](https://newsroom.porsche.com/en/products/taycan/interior-design-18552.html)
- Polestar Calm: speed, battery, range, plus warning symbols. `[V]` [Polestar manual](https://www.polestar.com/uk/manual/polestar-3/2025/article/47d2c97fd33effd3c0a8cc3718c999b7-ee82b598d3b6d663c0a8cc3706944a9f-8664b2fa77a7e089c0a8296870d1a409/)
- Pure Ride: content cut to a minimum for ordinary road riding. `[S]` [BMW Motorrad](https://support.bmw-motorrad.com/s/article/CE-02-Instrument-cluster-operating-elements-Av3qe)
- **Why it works:** three brands with different customers chose the same remainder: speed plus one or two facts. The sign or
  arrow keeps its place, so an exception shows up as *something in an empty area*, the strongest cue there is.
- **Transfers:** speed + road name + listening mark is our version. Make it the **default**, not a mode to be found.
- **Does not transfer:** car makers can go this low because other screens carry the rest. Our phone is the only screen, so
  one tap (or parking) must bring the details back.

### Airliner "dark cockpit" (the owner's chosen style, civil version)
- Airbus: lights on the systems panel show only where an action is needed. `[S]` [Airbus](https://www.airbus.com/sites/g/files/jlcbta136/files/2021-10/A330neo-cockpit-commonality-with-A350-innovations.pdf)
- US rule 14 CFR 25.1322: red means warning, amber or yellow means caution, advisories use any color except red or green;
  other uses of red and amber must be limited; false and nuisance alerts must be minimised; if an alert is
  suppressed, that must be shown clearly. `[V]` [Cornell LII](https://www.law.cornell.edu/cfr/text/14/25.1322)
- **Why it works:** color is a budget. When red appears twice a week it needs no animation.
- **Transfers:** (a) red and amber appear *only* in alerts and faults, never in a logo, tab or button; (b) **muted sound needs a
  permanent, plain mark on the HUD**; (c) this gives "cockpit" character with no military shapes.
- **Does not transfer:** dense engine pages, all-caps message lists, knobs and bezels drawn as decoration.

### Garmin Varia bike radar: how to end an alert
- After the last vehicle passes, a separate tone plays and the screen goes green. `[V]` [Garmin manual](https://www8.garmin.com/manuals/webhelp/GUID-00DDE23B-43B0-4A55-8168-14192C225EEB/EN-US/GUID-70E113FA-B41C-45BC-BBA3-BA60D0DE4ECC.html)
  The green then goes back to the normal color. `[S]` A small corner icon proves the link; if the link drops it turns red and says so.
  A reviewer finds another app confusing because it uses green for "car present". `[V]` [DC Rainmaker](https://dcrainmaker.com/2020/05/garmin-rtl515-cycling.html)
- **Why it works:** three states look different: *cleared just now* (green, short), *quiet* (neutral), *not working* (red + words).
- **Transfers:** after an alert, a short "passed" state, then neutral. **No permanent green.** A corner mark carries link health.
- **Does not transfer:** Varia can say "clear" because its radar actively looks for cars. We listen passively, so silence is not
  proof. "Listening" is honest; "All clear" is not. `play` already says LISTENING; `lab` still says ARMED, ALL CLEAR.

### Silence is ambiguous (Jakob Nielsen on always-on software)
- A quiet system and a crashed one look alike from outside. Give a regular sign of life, and a receipt of what was checked rather than a
  bare claim that all is well. `[V]` [Nielsen](https://jakobnielsenphd.substack.com/p/feedback)
- **Transfers:** on the HUD, one liveness mark fed by *real* data (last packet age), never a looping animation that keeps running after
  the scanner dies. On the parked or trip screen, the receipt: signals checked, minutes covered, alerts given.

### Does the driver even need speed?
- MIT: 88% of people name speed as the most useful item, yet most viewers of road video estimated it within 10 mph.
  The paper's method is to remove everything and add back only what is proven necessary. `[V]` [arXiv 1805.02787](https://arxiv.org/pdf/1805.02787)
- **Transfers:** speed earns the hero slot because people want it, and it proves GPS is alive. During an alert it is no longer the most
  important thing: shrink it, keep it in the same corner.

### Recommended default screen `[J]`

| Layer | Content | Rule |
|---|---|---|
| Hero | Speed, one number, no box, no "GPS SPEED" label | 96 sp or more in portrait, 120 or more in landscape |
| Quiet line | Road name, heading | 24 sp, mid grey, sentence case |
| Alert place | Empty. Faint outline of the direction marks at 10 to 15% | Never used for anything else |
| Liveness | One small mark + the word "Listening" | Tied to packet age; replaced by the fault text if stale |
| Status | Nothing | Each item returns only by its return rule |
| Controls | Start/stop and mute only | Dim, still 3:1 or better for the icon |

## 3. Hazard with direction and distance

### Valentine One Gen2: best direction display
- Three arrows: ahead, beside, behind. One lights per direction. If several sources are active, all their arrows glow and **only the most
  urgent one blinks**, matching the sound. A counter shows how many. Strength is a column of blocks. When idle, the counter shows
  one mode character. A dark display means power off, dark mode, or a separate display in use. `[V]` [Manual (PDF)](https://www.valentine1.com/wp-content/uploads/V1Gen2-online-manual.pdf)
- Product image: the arrow stack is the largest thing on the unit; the ahead arrow is clearly bigger than the other two; unlit band
  letters stay faintly visible. `[I]` [valentine1.com](https://www.valentine1.com/the-v1-difference/radar-locator/)
- **Why it works:** four cues at once (place, shape, fill, size) and none is color. The slots are fixed, so the driver learns
  *where* to look, then stops reading. Three directions is all that the hardware honestly knows, so that is all it shows.
- **Transfers almost completely:** fixed outline slots that fill; ahead drawn largest; blinking kept for ranking two alerts, not
  for decoration; a count next to the main alert instead of a list.
- **Does not transfer:** all-red everything, segment digits, and no name for the source. We know what it is, so say it.

### Uniden R8 OLED: useful as a warning
- Product image: arrow, band letter, then the frequency `24.150 GHz` as the brightest and widest text; a boxed compass takes about a third
  of the panel; a small rainbow bar for strength. `[I]` [uniden.com](https://uniden.com/products/r8)
- Strongest signal is the main item, up to three more are small bars at the left; a muted signal turns grey; color can follow strength. `[V]` [Manual](https://www.manualslib.com/manual/2576414/Uniden-R8.html)
- **What works:** true black, one main threat plus small others, grey for "known and muted".
- **What fails:** the number a driver can act on least gets the most contrast. Our HUD does the same with dBm and packet counts.
- **Transfers:** main + small others; grey for muted. Move frequency, dBm and ids to the detail sheet.

### Escort Redline 360c: the cost of a false direction
- For some radar types all four arrows light, so the reviewer cannot tell the direction. The automatic dimmer is also too dark on overcast
  days. `[V]` [TechGearLab](https://techgearlab.com/reviews/tools/radar-detector/escort-redline-360c)
- **Transfers:** "direction unknown" needs **its own look** (for example a ring or no arrow, plus the words "Direction unknown"),
  never all arrows. Automatic dimming needs a floor and a manual override.

### Garmin Varia and TomTom: distance as one line
- Varia: a mark moves up the screen edge as a vehicle gets closer; mark size follows vehicle size; screen edges tint
  orange or red by threat level; the high level also gets a warning symbol. `[V]` (Garmin manual above)
- TomTom: the route bar shows the camera icon, distance to it and its speed limit; the bar turns orange, then red, only if *you* are speeding. `[V]` [TomTom GO](https://download.tomtom.com/open/manuals/TomTom_GO_EXPERT/html/en-gb/SpeedCameraAlertNotifications.htm)
- **Why it works:** eyes judge position along a line faster than radius plus angle. The strip sits at an edge, so the center stays free.
- **Transfers:** replace or demote the radar scope while driving. Exact position (camera with coordinates, aircraft): a mark at a true distance.
  Estimated position (radio strength): a **soft band** spanning the min to max estimate, never a sharp dot. The app already computes both.
- **TomTom's idea worth taking:** color depends on what the driver should *do*, not on what the object *is*. A camera ahead at legal speed is
  information. Any such rule that changes alert logic is out of scope; use it only to choose color strength.
- **Does not transfer:** Varia works behind one lane; our sources sit ahead, beside and behind, so the line needs a "you are here" point.

### ustwo Auto cluster concept: alerts have an origin
- Priority sets the *width* of each block. New information enters from the side it comes from: road warnings from the top, messages from the
  console side. A **diamond** means attention, a **circle** means information. Speed shrinks when parked. Labels such as MPH can fade once learned. `[V]` [ustwo](https://ustwo.com/blog/ustwo-reimagines-the-in-car-cluster/)
- **Why it works:** movement carries the direction, so the motion is information, not decoration. Shape carries the severity without color.
- **Transfers:** ahead alerts enter from the top, behind from the bottom, once, in under 300 ms; with reduced motion they simply appear.
  Diamond for "act", circle for "know" is a color-blind-safe severity system that also matches US road-sign language.
- **Does not transfer:** speed only as a bar. Drivers want the number.

### Tesla: object at the side where it is
- Colored lines radiate from the car image on the side of the object, from white (far) through yellow and orange to red (near). `[S]` [Model 3 manual](https://www.tesla.com/ownersmanual/model3/en_ca/GUID-ADA05DFF-963D-477D-9A51-FA8C8F6429F1.html)
- **Transfers:** white first, hue only as it gets serious. Light the screen *edge* on the threat side: visible without a direct look.
- **Does not transfer:** drawing cars around you. Polestar itself warns that its surround view is not an accurate picture `[V]` (manual above).
  We know far less than a car with cameras, and drawn patrol cars would look like a cop tracker.

### Race dashes (MoTeC C125): take over the space
- The active alarm fills a whole row over the normal values until acknowledged or timed out; the manual advises adding a separate light. `[V]` [MoTeC](https://www.manualsdir.com/manuals/322345/motec-c125.html?page=47)
- **Why it works:** replacement beats addition. The driver never has to find the message among other data.
- **Transfers:** an alert **replaces** the calm layout, it does not add a card to it. The voice is our separate light.
- **Does not transfer:** shift-light strips, dense data grids and carbon texture. That is the look of a performance toy.

### NHTSA on warnings
- Imminent visual messages belong within 5 degrees of the driver's line of sight; do not rely on visuals alone, lead with sound. `[S]` [DOT HS 812 360](https://www.nhtsa.gov/node/33541)
- A dash phone is almost always further away than that `[J]`. So **voice is the alert; the screen answers "where, what, how far"** in one look.

### Recommended alert anatomy `[J]`

| Order read | Element | Form | Cue that is not color |
|---|---|---|---|
| 1 | Where | Filled direction shape in a fixed slot, 120 dp or larger | Place, shape, fill |
| 2 | What | One or two plain words, 32 sp or larger, sentence case | Words, diamond or circle |
| 3 | How far | Number if exact; "Near / Mid / Far" and a soft band if estimated | Position on the line |
| 4 | Closing or passing | The mark moves along the line; "Passed" at the end | Movement, word |
| 5 | How many more | "+2" next to the title | Number |
| Corner | Speed | Same corner as before, smaller | Constant place |

Everything else (confidence, dBm, bars, ids, source tag, age) belongs on the detail sheet or a single quiet line.

## 4. How premium brands show speed and look expensive

- **Polestar 3** `[I]` [technology page](https://www.polestar.com/uk/polestar-3/technology/): black and white with *one* orange, used for labels, charge and gear. Speed is the only large number, at about three
  times its label. Unit small, above or beside. The map is dark grey on black, so it never competes. The head-up display is just
  limit sign, speed, arrow, distance. *Mechanism:* one accent and one weight step. *Transfer:* all of it, and it is the closest match to our goal.
  Not the small unit text: it is sized for a large fixed panel, not a phone.
- **BMW Panoramic Vision** `[V]` [BMW](https://newsroom.bmwgroup.com/global/new-bmw-panoramic-idrive-revolutionises-vehicle-operation-visionary-technology-package-for-the-neue-klasse-celebrates-world-premiere-at-ces-2025_20260723103915309): a black band at the base of the windscreen. The area in front of the driver is **fixed**; only the middle and right take up to six
  chosen widgets. Wheel buttons light only while usable. *Mechanism:* safety content has a permanent address and personal content cannot move it.
  *Transfer:* lock the alert place; dim controls that do nothing now. *Not:* six widgets; a phone has room for about two.
- **Lucid Air "Glass Cockpit"** `[V]` [TechCrunch](https://techcrunch.com/2021/05/26/lucid-motors-reveals-all-the-tech-inside-its-all-electric-air-sedan): speed, range and one widget. It uses the cockpit name, yet its design head wanted to avoid anything "overly technical or
  sci-fi looking or spreadsheet-like". *Transfer:* this is our brief: cockpit discipline, not cockpit costume.
- **Porsche** `[V]` (above): one free-standing curved panel, round dials, 1963 911 reference. *Mechanism:* a shape that belongs to one brand.
  *Transfer:* own **one** signature shape and repeat it (direction mark, icon, liveness mark). *Not:* fake dials; a needle takes longer to read than a number.
- **Apple CarPlay Ultra** `[V]` [Apple](https://www.apple.com/newsroom/2025/05/carplay-ultra-the-next-generation-of-carplay-begins-rolling-out-today/): a curated set of cluster themes; users change color and wallpaper. Reviewers note that layouts are fixed. `[S]` *Mechanism:* freedom in skin, none in
  structure. *Transfer:* LAB is the same layout with a mark. *Apple's HIG* `[V]` [CarPlay](https://developer.apple.com/design/human-interface-guidelines/carplay.md): limited palette, important content in the upper half,
  never send a driver to the phone to fix an error, test colors in a real car.
- **Rivian** `[V]` [InsideEVs](https://insideevs.com/news/742830/rivian-software-artwork-hammoud-interview/): illustrated car and scenes, built around optimism. *Mechanism:* a personality no template has. *Transfer:* warmth belongs in onboarding, empty and
  parked screens. *Not* on the moving HUD; Rivian's designer agrees the art is not needed for function.
- **Mercedes** zero layer: the likely next action is on top, so there are no menus. `[S]` [Mercedes](https://group.mercedes-benz.com/technology/digitalisation/connectivity/mbux-hyperscreen.html) *Transfer:* show START when stopped and MUTE when alerting. *Not:* a layout that rearranges
  itself, which breaks learned positions. Its glossy wide-screen style also ages fast `[J]`.
- **TomTom design team** `[V]` [article](https://www.tomtom.com/newsroom/product-focus/designing-effective-in-car-user-interfaces/): head-up display = this moment, cluster = next action, center = whole trip. *Transfer:* HUD = this moment, Map = what is ahead, Logs = trip.
  Do not mix them on one screen.

## 5. Numbers to design against

| Topic | Value | Source |
|---|---|---|
| One look | 2 s to read content; 0.25 s response to a touch | `[V]` [Design for Driving](https://docs.partner.android.com/drivingux/foundations/design-principles) |
| Task limits | Mean glance 2.0 s or less; total 12.0 s or less; at most 15% of glances over 2.0 s (21 of 24 people) | `[V]` [NHTSA 2013](https://www.govinfo.gov/link/fr/78/24861) |
| Auto-scrolling text | Locked out while driving. **No marquee for long names** | `[V]` NHTSA 2013 (voluntary, written for built-in devices) |
| Text size | 32 dp primary, 24 dp secondary, 24 dp minimum body | `[V]` [Visual principles](https://developers.google.com/cars/design/design-foundations/visual-principles?hl=en), [Typography](https://docs.partner.android.com/drivingux/automotive-os/design-system/typography) |
| Touch target | 76 x 76 dp, 23 dp apart | `[V]` Visual principles |
| Contrast | 4.5:1 minimum; light on dark required at night | `[V]` Visual principles |
| Greys | Build up from black; white at 88 / 72 / 56% for three text levels; 96% cap at night; one accent, used rarely | `[V]` [Color](https://developers.google.com/cars/design/automotive-os/design-system/color?hl=en) |
| Weight | Medium for emphasis; avoid bold, it reads worse | `[V]` Typography |

**Conflict to settle:** the project floor is 56 dp, Google's driving minimum is 76 dp. Proposal: 76 dp for the two controls used while moving
(start/stop, mute), 56 dp for the rest `[J]`.

**Size check at 60 cm** (cap height 0.71 em, 1 dp = 0.159 mm) `[C]`: 8 sp = 5 arcmin, 11 sp = 7, 24 sp = 15, 32 sp = 21, 44 sp (today's speed) = 28,
96 sp = 62, 120 sp = 78. Google's 24 and 32 dp land near the 16 and 20 arcmin that in-vehicle standards are usually quoted with `[M]`.

**Color check** (contrast on black; sun column assumes 1000 nit screen, 20,000 lux, 1% reflection, a rough model) `[C]`

| Token | On black | In sun | Verdict |
|---|---|---|---|
| Alert red `#FF2A3B` | 5.6 | 4.6 | Fails AAA for alert text. Use it as a fill or shape; set the words in white on black |
| Blue `#3B82F6`, purple `#A855F7` | 5.7, 5.3 | 4.7, 4.4 | Fail AAA; weakest in sun |
| Amber `#FFB020` | 11.5 | 9.2 | Good; the safest attention color |
| Muted grey `#9CA3AF` | 8.3 | 6.7 | Fine for secondary text |
| Dim grey `#6B7280` | 4.3 | 3.6 | Not for anything that must be read |

**Typeface.** MIT AgeLab: a humanist face (Frutiger) was read faster than a square one (Eurostile), about 10% for men, little or no difference for women. `[V]` [MIT News](https://news.mit.edu/2012/agelab-automobile-dashboard-fonts-1005)
Limits: two typefaces, simulator, co-funded by a type foundry. Still, the square "cockpit" face is the one that lost, so do not reach for it to signal aviation.
**B612**, drawn for Airbus cockpit screens and open source, is a real aviation face `[S]` [Google Fonts](https://fonts.google.com/specimen/B612%2BMono/about); sources disagree on its license, so read the font
package's file first. Any face needs tabular figures so that a changing speed does not jitter. That solves what monospace is used for today. Prefer sentence case over all caps: `[V]` [Core77](http://www.core77.com/posts/80463/Reimagining-the-Design-of-Motorcycle-Clusters).

## 6. What not to borrow

1. **A round scope with a sweep line.** Implies a bearing we often lack, animates for nothing, costs battery, looks military. At most a parked or lab view.
2. **Permanent green "OK" lights.** Five green pills say less than none, and train the driver to ignore that area.
3. **Costume:** carbon fibre, bezels, chrome needles, screws, neon glow.
4. **Color by object type.** Seven hues must be memorised. Use shape and words for type, color for urgency.
5. **Drawn police cars, badges, light bars.** Trust and store-policy risk. Use plain direction and distance shapes.
6. **Touch-first hiding.** Nothing safety-related may need a swipe to be seen.
7. **Pure black with pure white at night, at full brightness.** Cap white and dim by ambient light, with a floor (Escort's mistake).

## 7. Tests for any proposed direction

1. **Dark count:** in the quiet state, no more than 4 separate elements, and 90% or more of pixels black.
2. **Squint:** blur the alert screen heavily. Direction must still be right.
3. **Grey:** remove all color. Severity, direction and mute state must survive.
4. **Kill:** stop the scanner in the quiet state. The screen must look clearly different within a few seconds.
5. **Two seconds:** show an alert for 2 s to someone new. They can say where, what and roughly how far.
6. **Unknown:** an alert with no direction must not look like one with a direction.
7. **Muted:** the mute state is visible in the quiet state, not only during an alert.
8. **Stranger:** ask what the app is for. "Radar gun", "police" or "army" is a fail; "driving display" is a pass.

## 8. Gaps

- No published side-by-side glance-time test of minimal and full clusters was found. The case for reduction rests on converging products and guidelines.
- Not opened (refused automated reading): Vortex Radar comparisons, NHTSA DOT HS 812 360, Tesla manual, Rivian's Unreal Engine article. Claims from these are `[S]` or left out.
- Phone brightness in direct sun through a windscreen is modelled, not measured. Test on a real dash at noon.
- OLED burn-in from hours of fixed marks is a known risk `[M]`. Keep fixed marks faint and shift them slightly over time.
