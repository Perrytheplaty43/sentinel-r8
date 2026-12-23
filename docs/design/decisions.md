# Design decisions

Every significant choice, with at least three real alternatives and the reason one was picked.
Newest phase last. "Owner" is the person the app belongs to; "lead" is the design lead.

## Phase 0: taste calibration (2026-12-22)

| # | Question | Options | Picked | By |
|---|---|---|---|---|
| 0.1 | Aesthetic references | Premium automotive; aviation glass cockpit; Apple-grade consumer; bold graphic/editorial; surprise me | **Aviation glass cockpit** | Owner |
| 0.2 | Does `lab` get the redesign? | Same system with a LAB mark; same system with its own accent color; Harkway only | **Same system, LAB mark** | Owner |
| 0.3 | Tones and haptics | Redesign both; haptics only; visuals only | **Visuals only** | Owner |

What this means for later phases:

- **0.1 is the lead, not a fence.** Most directions explore what a glass cockpit can be. At least one shown direction must
  come from outside it, so that the owner compares real alternatives.
- **0.1 pulls against a product truth.** Cockpit styling can read as military or tactical, which would hurt how
  Google Play sees the app. The reference is therefore civil: airliner and general-aviation displays, the "quiet, dark cockpit"
  idea (nothing is lit while all is normal), and strict meaning for every color. No reticles, target locks, or stencil type.
- **0.3 is a hard limit.** No change to any tone, vibration pattern, or when they play. The "haptics map" that Phase 3 asks for
  only documents what exists today.
- **Not covered by the three answers:** where the LAB mark goes, and whether the words on the screen may change. Both are listed under "Open".

## Phase 1: tooling

| # | Question | Options | Picked | Why |
|---|---|---|---|---|
| 1.1 | How to explore 12+ directions | All in Compose; all as static pictures; HTML at real phone size, then Compose for the finalists | **HTML, then Compose for finalists** | HTML makes wide exploration quick. Building the finalists in Compose proves that the type, the drawing cost and the layouts are real before the owner picks one. |

## Phase 2: directions (in progress)

**Done:** 16 directions drawn as nine real screens each, critiqued, revised, and scored by nine judges against today's app.
Boards: `directions/explore/<slug>/board.png`. All votes, problems and grafts: `directions/explore/panel.json`. Redraw a page with `directions/kit/frames.mjs`.

| Direction | In the cockpit lead | Average, 1-10 | Ranking points | Note |
|---|---|---|---|---|
| 07 Chronometer | yes | 6.88 | 28 | First with four judges. Accessibility is its weak side (4.5) |
| 04 Night panel | yes | 6.72 | 18 | Strong calm screen |
| 06 Horizon | yes | 6.71 | 25 | Strongest ownable idea. The enthusiast gave it 4.5 |
| 01 Flight display | yes | 6.67 | 16 | No judge below 6.5 |
| 05 Honest scope | yes | 6.64 | 17 | Best for safety and accessibility (8 and 8) |
| 14 Road ahead | half | 6.46 | 9 | |
| 08 Road studs | no | 6.32 | 12 | Best for the Play reviewer (8.5) |
| 13 Road H | half | 6.24 | 16 | Strong brand (8), costly to build (4) |
| 15 Contrarian | no | 6.16 | 9 | |
| 10 Native, 03 Memo, 02 Annunciator | - | 5.89, 5.87, 5.76 | 0, 5, 15 | |
| 11 Poster, 09 Road sign, 12 Tuning eye, 16 Warm object | no | 5.64 to 4.22 | 2, 8, 8, 1 | At least one judge named a fatal flaw in each |
| Today's app (control) | - | 2.39 | 0 | |

The panel calls none of them award level yet, so the finalists need another real round, not only more screens.

The lead then looked at every board. Findings that changed the plan:

- **The sixteen are about six ideas.** Four are "the round one" (05, 07, 10, 12), two are the vertical road (01, 14), two the road in perspective (08, 13),
  three a solid shape leaning to the source (09, 15, 16), two the big yellow plate (02, 11), two the number alone (03, 04).
- **Nobody drew the rich glass cockpit** the owner had picked. All seven cockpit designers reduced it.
- **Nobody showed the second in which the screen wakes up,** and nearly all share one amber on black.
- **The night setting is off by default,** so the default colors are what most people see in the dark. Bright plates fail there.

| # | Question | Options | Picked | Why |
|---|---|---|---|---|
| 2.1 | Who goes on | The five best scores (07, 04, 06, 01, 05); one per idea, merged with the best parts of its relatives; one winner only | **One per idea, merged** | The five best scores would show the owner one round dial twice and no rich cockpit |
| 2.2 | The five | see below | **Flight Deck, Chronometer, Horizon, Runway, Beacon** | Three inside the wish (rich, behaving, quiet), one half outside, one outside |
| 2.3 | Which cockpit to draw for the literal wish | 01 as it is; 01 merged with 14; a new, denser one | **New, denser, from 01, 14, 08, 02** | "He may ask where everything went" (judge) |
| 2.4 | Honest scope (05) as a finalist of its own | Yes: best for safety and access; no: its parts move into others | **No** | Looks like Chronometer in small, "a parking-assist screen". Its second sector goes to all five. Reopen it if the owner misses the car in the middle |
| 2.5 | Speed during an alert (L4) | Moves; shrinks; keeps seat and size | **Keeps seat and size** | Named by most judges as the best thing in 07 |
| 2.6 | *Mute this* | Replaces another key; behind a tap; a slot that is empty in calm | **Empty slot** | No key may change meaning under a moving finger |
| 2.7 | How certainty looks | Color; words; outline | **Outline: sharp, blunt, closed** | Survives grey, blur and glare. From 15 |
| 2.8 | Light | Free; a budget | **Budget:** calm 4%, alert 14%, night alert 5% | See the default-colors finding. 07 gave off 24% |
| 2.9 | Pictograms | Each direction its own; one shared family, drawn in its own contest | **Shared** | The camera failed in nearly every direction |

| Finalist | From | Why its relatives lost |
|---|---|---|
| Flight Deck | 01, 14, 08, 02 | 14 had the better distance law, 01 the better system: merged |
| Chronometer | 07, 04, 11, 15, 05 | 12 lights the side away from the source; 10 looks like a template |
| Horizon | 06, 04, 03, 13 | 03 is close to a text file. 04 has the best numerals and no identity: its numerals move here and to Chronometer |
| Runway | 08, 13, 14 | 13 is the stronger mark but costly and looks like a ladder: its H moves here |
| Beacon | 15, 11, 12 | 16 is a lit teal panel in a dark car. 09 imitates official signs, which a store reviewer may refuse. 11 floods the cabin |

### The five finalists, drawn out and judged

Each finalist got every driving state, map, logs, Setup, first run, detail sheet, widget, mini window, notification and icon, the first 3.4 seconds of an alert
as a function of time, three red-team critics, a full repair, one more hard check and a second repair. Ten screens of each were then built in Compose and
rendered on the JVM, so what the owner sees can really be built: `directions/finalists/real-app-renders.webp`.
Pages and pictures: `directions/finalists/<slug>/`. All scores, problems, grafts and drawing costs: `directions/finalists/panel.json`.

Five new judges (driver safety, brand, enthusiast, Play reviewer, accessibility and Compose cost), 1-10:

| Finalist | Average | Driving | Parked | Identity | First choice of | Main weakness |
|---|---|---|---|---|---|---|
| **Runway** | **8.3** | 8.7 | 7.3 | 8.3 | 3 of 5 | Blue light at night, no speed on the map, camera drawn twice, dim amber as "muted" |
| Chronometer | 7.4 | 7.5 | 7.2 | 8.0 | 1 of 5 | Two large numbers in one dial, thin speed, reads as a watch |
| Beacon | 7.2 | 8.0 | 7.6 | 7.2 | none | No cockpit and no road in it; the calm rings pull the eye |
| Horizon | 7.1 | 6.7 | 7.6 | 8.1 | 1 of 5 | Sun beside the speed, glow fades in daylight, thin speed |
| Flight Deck | 6.6 | 6.5 | 7.4 | 6.3 | none | Busy while nothing happens, smallest numbers |

**The lead recommends Runway with these parts of the others:**

1. The boxed speed window of Flight Deck, without its tape, compass or terrain. It is the one true cockpit instrument the owner asked for.
2. The warm night palette of Chronometer in place of blue light, with the status bar dimmed too.
3. Speed always on the map, 44 sp or more.
4. The camera once, not twice, and no mirrored number. The room goes to "Ahead, right".
5. Flight Deck's honest forms: a hollow sign for muted, a white outlined sign for "From memory", a dashed one for a weak match.
6. "Ahead" is always the crossbar, so lit edges only ever mean a side.
7. The icon rail of Flight Deck's Setup in place of the string of dots; direction pictograms in Logs from Horizon.
8. A solid mark at 24 dp. The H of dots gets thin there.

Rejected as the recommendation: **Flight Deck,** though it is the most literal answer to the owner's pick, because it is the busiest when nothing happens and has the
smallest numbers at 70 mph. **Chronometer,** the best single object and the best at night, because speed and distance compete in one dial. **Beacon,** the loudest
alert, because it has nothing of the style the owner asked for. **Horizon,** the most beautiful calm screen, because its beauty fades in daylight.

**The owner's answer (2026-12-22):** none of the five is approved. Runway is "definitly the best". The bottom bar "looks straight out of 2010 iphone". It is hard to get all the information of one alert or of several at a glance, and accurate range, direction and distance are missing. Wanted: as functional as possible first, then an impressive, current look.

### Phase 2d: function first (style being redone)

What went wrong: our own rules caused it. "At most four lines", "the second alert in one line, then +3" and "no scale" made calm posters. They are cancelled.

| # | Choice | Alternatives | Decision | Why |
|---|---|---|---|---|
| 2d.1 | How to go on from the feedback | Polish Runway and swap its bar; mix Runway with Flight Deck; settle the information layout in grey first, then style it | **Layout in grey first** | The complaint is about information, not polish. Color and light can hide a weak layout, grey cannot |
| 2d.2 | How to compare layouts | Judges only; measured text sizes; blind readers who answer questions from blurred pictures, scored against the known facts, then judges | **Blind readers, then judges** | It measures the actual complaint: what can be read at a glance |
| 2d.3 | How to show a radio estimate | Only the best guess (~450 ft); only a word; the guess plus its span drawn to scale | **Guess plus span** | The engine's estimate reaches from half to double the figure (`RfDirectionEstimator.estimateDistance`). Showing the span is the honest form of accurate ranging |
| 2d.4 | Seconds until a fixed thing ahead | Leave out; show it for all; show it for cameras and reports ahead only | **Cameras and reports only** [W] | Distance over speed is a display fact there. For a moving car it would be invented |

**Eight grey layouts, tested and judged** (`directions/function-first/`, pictures `five-alerts.webp`, `one-and-calm.webp`, `five-sideways.webp`). Average of four judges, 0 to 10:

| Layout | Idea | Score | Verdict |
|---|---|---|---|
| free | One ruler, one card per alert in road order, everything written once | 7.5 | **Base of ROAD** (first choice of three judges) |
| scope-rows | View from above plus rows | 7.4 | **Base of PICTURE** (first choice of the instrument designer) |
| road-gates | Runway's road with measured gates | 7.3 | Its road goes into both |
| tape | Tall distance tape | 7.2 | Its scale and heavy arrows are taken over |
| leader-stack | One in full, four beside it | 7.0 | Its one-alert screen is taken over |
| dial | Ring around the speed | 6.8 | Its speed hub is taken over into PICTURE |
| board | Timing tower | 6.4 | Its count by direction is taken over. Can only ever be a table |
| zones | Tiles around the car | 5.8 | Out. Restless, room is wasted |

What the blind test showed, and did not: every printed distance was read in every layout, blurred and sharp, so at that blur the test does not separate the layouts. Certainty was the one fact that got lost (52 to 79% in four layouts). The next round uses a much stronger blur. The low "sharp" scores in five first results were a fault in the scoring script (file names), found and corrected.

| # | Choice | Alternatives | Decision | Why |
|---|---|---|---|---|
| 2d.5 | Which skeleton | One of the eight as it is; one merged; two merged | **Two merged: ROAD and PICTURE** | The judges split on them. They differ in kind (each alert once, or a true picture plus rows), so the owner should see both with a real look |
| 2d.6 | What replaces the bottom bar | Hub around the speed, Deck, mute in the row, words, rail, island, touch anywhere (`controls.webp`) | **Deck** [W]: one wide *Mute* key that names its target, then *Mute all*, *Menu*, *Stop* | The hub was the study's favourite, but it takes the speed away from the car's place on the road, and three of four judges said no to it |
| 2d.7 | A tap on an alert while driving | Opens details, as today; mutes it | **Mutes it** [W, needs the owner's yes: a change of behavior] | One large target instead of a small button. Details stay for when the car stands |

**Six looks on the two skeletons** (`directions/function-first/looks/`, five pictures each; the engine of each skeleton in `skeletons/`). Six judges, weighted (the owner's view counts double), 0 to 10:

| Look | Skeleton | Score | Blind glance test, blurred / sharp | Verdict |
|---|---|---|---|---|
| synthetic-vision, "Glass cockpit" | PICTURE | 7.69 | 100 / 100 | **Lead's pick.** The only one that is wanted as a thumbnail, and the only calm screen people want to own. It is the cockpit family the owner picked at the start |
| grand-tourer, "Sports car" | ROAD | 7.65 | 100 / 100 | **Shown beside it.** Best for many alerts: every row grows out of its own spot on the road, all numbers large. Calm screen says less |
| halo, "Ring of light" | PICTURE | 7.24 | 100 / 100 | Shown as a third. Cleanest finish, but the round scope everybody expects |
| open, "Road sign" | PICTURE | 6.66 | 100 / 100 | Shown as a fourth. Most trustworthy for a store, too flat to impress |
| headlights | ROAD | 6.63 | 99 / 100 | Out. The painted grass and asphalt drift toward the dated look the owner complained about |
| runway-lights | ROAD | 6.51 | 100 / 100 | Out. A measured strip leaves no room for the big road that made Runway likeable |

The judges' scores are from before the repair; the glance test of the first four was run again after it. The best four were then repaired, attacked by a last critic (6.8, 6.8, 6.6, 6.4: strict, before its points were fixed) and polished. The glance test does not separate the looks any more, all are read; so beauty, crowding and trust decided.

| # | Choice | Alternatives | Decision | Why |
|---|---|---|---|---|
| 2d.8 | How to show the result to the owner | Still pictures; a video; both favourites playing the same invented drive side by side | **Playing side by side**, plus stills by button | A driving screen is about change: a new alert, a new leader, numbers that move. Stills hide that |
| 2d.9 | What the lead recommends | Glass cockpit; Sports car; a mix | **Glass cockpit** [W] | It wins the first second and the 95% of the time when nothing happens. The Sports car reads better with five or more alerts, but both pass the glance test |
| 2d.10 | *Turn on* in the "Bluetooth is off" strip | Leave it out; add it | **Out until the owner says yes** | The app has no such action today. It would be a change of behavior |

**The owner's answer (2026-12-23):** he likes where Glass cockpit is going and some elements of Sports car, to be brought over where they fit. He does not like the style: "it looks like a xbox 360 windows 7 style and the random globe or smoke in the background just look stupid", "the whole thing looks like a old mobile game". Wanted: "a sleek cool modern design".

**What this says about our judging.** Six judges and a fresh jury of three had rated that same look modern (8.2 to 8.5). They reward spectacle, and spectacle is what dates it. From here on judges only sort out faults; what is modern is decided by the owner, with early drawings instead of finished ones. A counted check stands in for taste where it can: one Glass cockpit screen with five alerts had 59 gradients, 25 tones and 13 text sizes.

| # | Choice | Alternatives | Decision | Why |
|---|---|---|---|---|
| 2d.11 | What to do with the look | Tone Glass cockpit down; restyle it from zero on the same layout; switch to Sports car | **Restyle from zero, layout kept** | Land, glow, gradients and wavy edges are the look itself. Less of them would still be the same look |
| 2d.12 | How to work | Finish one version; six rough versions, three screens each, shown early | **Six rough versions** | Two rounds were spent polishing things the owner then rejected at first sight |
| 2d.13 | Limits for every version | Free hand; counted limits | **Counted limits** (`directions/sleek/SLEEK.md`, `lint.mjs`): no background art, glow, shadow or gradient, at most 8 tones, 6 text sizes, one signal color | They remove exactly what he named |

**First look at six sleek versions (2026-12-23, 2:45 AM).** Drawn, attacked by a critic for anything dated or untrue, reworked, compared by three judges, then sorted by the design lead. Folder: `directions/sleek/<version>/`.

| Version | Sleek (3 judges) | Risk of looking dated | Shown? | Why |
|---|---|---|---|---|
| One line | 8.5, 8.7, 8.6 | 1.5 | **Yes, the lead's favorite** | The alert grows out of its place on the road as one shape. But it has the skeleton of Sports car, not of Glass cockpit |
| Fine line | 8.5, 7.6, 7.8 | 2.0 to 2.5 | **Yes** | Glass cockpit without everything he disliked. The thin stick from place to field is weak |
| Clean plates | 8.0, 7.7, 7.1 | 1.5 to 2.5 | **Yes** | The best screen of all for one alert: the road fills up to it. Five alerts fall back to a table |
| Day and night | 7.5, 6.3, 6.3 | 1.8 to 2.5 | **As a question:** white by day? | The best answer to sun, but no road and no car feeling |
| Black road | 5.5, 6.4, 6.7 | 4.5 to 5.5 | No | The drawn car looks like a train and brings the old game back |
| Color block | 7.0, 5.3, 5.6 | 2.4 to 3.0 | No | Orange covers everything beyond the alert, so it says danger where there is none |

| # | Choice | Alternatives | Decision | Why |
|---|---|---|---|---|
| 2d.14 | Next step while the owner looks | Wait; polish One line; mix the two best | **Three mixes of Fine line's round picture and One line's flowing shape** | All three judges asked for it on their own, and it is what he asked for: Glass cockpit with parts of Sports car |

**The owner's answer to the sleek versions (2026-12-23, 2:50 AM):** a mix of One line and Fine line; directional information has to come across, "one of the coolest features"; alerts shown like in One line, because that is "easier to decode at a glance"; and "make sure the design maximizes the sense of situational awareness". Full words and what they mean for the drawing: `directions/sleek/OWNER.md`.

| # | Choice | Alternatives | Decision | Why |
|---|---|---|---|---|
| 2d.15 | How an alert's facts are arranged | Fine line: name first, small signs in front, number at the far right; One line: number first at the left edge, name, one quiet line, trend alone at the right, each on its own plate | **One line's block, everywhere** | The owner reads it faster, and the reason is sound: all numbers start on one line, so the eye runs down one column |
| 2d.16 | How direction is told | Words and arrows in each row; position on a round picture; position of the block on the screen; one pointer sign, large in the picture and small in each block | **Three mixes, one for each of the last three ideas**, tested blind with blurred pictures | Words alone do not survive a glance, so the picture has to carry it |
| 2d.17 | The first try at a mix, started before his answer | Let it finish; stop it | **Stopped after 11 minutes** | One of its three ideas (road as a tube) made direction weaker, which is the opposite of what he asked for |

Nothing of Phase 3 starts before the owner says yes to the new driving screen.

## Open: nothing below has been decided

The brief needs a working value for each of these and marks it **[W]**, or leaves it to the designers. A recommendation in a
research or audit file is that writer's opinion. When one is decided, move it to its phase above with the reason.

### For the owner

| # | Question | Options | The brief assumes meanwhile |
|---|---|---|---|
| O1 | May the screen call an alert by its short spoken name? The words on screen would change, not when it fires or what the voice says | Short name ("Flock camera"); full name as today; short name with the full one a tap away | Short name; the full name is in the details |
| O2 | May the wording around an alert change in the notification, mini HUD and widget (`ALERT:`, `(HIGH)`, `Bars 6/8`)? | Keep; plain words; plain words in play only | Draw the wish, mark it as a wish |
| O3 | Does lab keep its own words (`ARMED — ALL CLEAR`)? | Keep; same words as Harkway; keep "Armed", drop "all clear" | Nothing |
| O4 | Where does the LAB mark go? | App and launcher icon only; also widget and notification; everywhere | App and icon, the rest if it is legible at 24 dp |
| O5 | Smallest touch target while driving | 56 dp (owner's figure); 64 dp (Euro NCAP 2026); 76 dp (Android for Cars) | 56 as the floor, 76 for mute and stop |
| O6 | In play, the beep rate still follows closeness while the distance is hidden | Leave it (sound is frozen); allow one sound change for privacy | Leave it |
| O7 | Do exports hide full addresses and exact places? | No; in play only; ask at each export | No change |
| O8 | In play, say next to the aircraft switch that it sends a rough location | Yes; no | Not drawn |
| O9 | An About page for lab | None; version and licenses; also "delete all location data" | Version and licenses are needed if a font is bundled |
| O10 | Speech: "Reset to 1.12x", and preview at the chosen volume | Each yes or no. Both change behavior | No |

### For the lead

| # | Question | Options | The brief assumes meanwhile |
|---|---|---|---|
| L1 | How many extra lines while driving? | One "cannot hear" and one road line plus a count; one line in all; every line, as today | One and one plus a count |
| L2 | Show a live alert on Map, Logs and Setup | The same alert everywhere; a thin strip; Map only; none, as today | It is visible on all; the form is open |
| L3 | Size of the direction in words | 25 sp always (research, "secondary"); 32 sp always (audit 1, 20'); 25 beside a large sign and 32 alone | The third |
| L5 | Which three controls stay on the driving screen, and where lab's RAW RF goes | Any three of the seven in the brief | Nothing. RAW RF stays one tap away in lab |
| L6 | Font cap of 1.15 on the HUD in play | Remove; keep; raise | Remove |
| L7 | Is red used at all? | Never; only for "not hearing"; only as the second step of the strongest alert | Nothing |
| L8 | Night: a palette of its own, or the tint as today? | Palette; milder tint; both | Palette, behind the same setting |
| L9 | Which facts make an alert faint, normal or strongest? | Confidence; the existing "strong alert" rule; confidence and distance | Nothing |
| L10 | The top alert may change four times a second. May the screen hold one for a moment? | No hold; hold the picture for about a second while the voice goes on; hold unless the new one is stronger | No hold. A hold would let the screen and the voice disagree |
| L11 | Which silent states get a mark while driving? | Only "all silent"; also this alert; all ten | "All silent" in calm, and silence on the alert itself |
| L12 | Aircraft on the driving screen | "Police aircraft"; operator and type; tail number, as today | "Police aircraft" |
| L13 | Map tiles | Play: as delivered; another Stadia style; tinted after a yes from Stadia. Lab: OpenStreetMap; a Stadia key of its own | As delivered |
| L14 | Shape of Setup | One scroll, reordered; a home with one page per topic; basic and advanced | Nothing. `code-settings.md` argues for the second |
| L15 | Words in play that break the brief's own list (`Lock out threat`, `Scanning, all clear`, `POLICE SCENE • 3 UNITS`) | Change; keep | Draw the wish, mark it as a wish |
