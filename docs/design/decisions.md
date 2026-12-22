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

**Not decided:** which four or five go to the owner. The lead has not reviewed the boards yet; the scores alone do not decide it.
At least one finalist comes from outside the cockpit lead.

**Next:** the lead reviews the boards and picks finalists with grafts; full screen sets and red-team rounds; hero screens in Compose;
a comparison board; then the owner picks.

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
| L4 | Speed during an alert | Same size as in calm; smaller; hidden | Visible, 32 sp or more. No source gives this number |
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
