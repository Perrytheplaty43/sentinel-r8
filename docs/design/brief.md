# Design brief

For every designer working on a direction. Work alone; do not look at other directions.

**[W]** marks a working assumption: nobody has decided it yet. Use it, or argue against it in your direction. The list is in `decisions.md` under "Open". Everything the `research-*.md` files "recommend" is one researcher's opinion, not a decision.

| You need | Read in `discovery/` |
|---|---|
| Every screen and state that exists, with pictures | `inventory.md` (189 states); contact sheets in `current/` |
| HUD facts, exact texts, update rates | `code-hud.md` 1.2 to 1.13 |
| Map, logs, trips, encounter review | `code-map-logs-trips.md` 2, 3, 6, 8 |
| Setup, first run, texts that may not change | `code-settings.md` 3, 6, 7 |
| Mini HUD, widget, notifications, tiles, icon, splash, toasts | `code-surfaces.md` 2 to 10 |
| What is wrong today, ranked | `audit.md` |
| Where the size and contrast numbers come from | `research-safety-standards.md` |

**Product.** An Android app that sits in a car mount and listens for radio signals from police equipment, plate cameras, police aircraft and driver reports. One codebase, two editions: **Harkway: Driver Awareness** (`play`, for the store) and **Sentinel R8** (`lab`, personal). About 95% of driving time has no alert.

**The owner** has high expectations and prefers pictures to text: show, do not explain. Lead style: **aviation glass cockpit**, civil and quiet (airliner, light aircraft), never military. It is a lead, not a fence. Say at the top of your direction whether you are inside or outside it.

**Fixed.** What is detected; alert, voice and sound logic; vibration; setting names and defaults; database; permission steps; consent texts. You design what is seen.

## 1. Diagnosis: why it looks basic

```
 NOW                                WHAT THE EYE GETS
 [ LISTENING, green box           ]  1  STOP, solid red: 23% of all light
 ( radar sweep ) [ 63 MPH box     ]  2  a green wedge that means nothing
                 [BLE 4.8k][WIFI37]  3  green sign
 [ STOP red ][AUDIO][CROWD][TEST ]   4  63
 [ empty box, 41% of the height,  ]
 [ 30 words in monospace          ]  With an alert: 33 text items. The alert
 [ HUD     MAP     LOGS   SETUP   ]  title is 20 sp, the distance 16 sp
                                     (landscape: 16 and 14).
```

1. **No composition.** Every fact got a rounded box of the same grey with the same thin border, about 38 of them. Nothing is large because everything is present. It is a list of features, not a view of the road.
2. **It decorates the effect instead of showing the fact.** The moving wedge covers ten times the area of the arc that shows the true direction. The scope even places a camera at 410 ft and a report at 0.4 mi on the same spot.
3. **It is loud when nothing happens and small when something does.** An alert adds a banner of 11% of the height and moves everything else down. The most important moment is the least designed one.
4. **It speaks engineer.** BLE, RF, 7/8, dBm, OUI, "Radar / Lightbar Cont…". The voice already says "Radar controller". The screen does not.
5. **Color has no grammar.** Red is patrol, high, approaching, STOP and error. The same facts are said again in badges, bars and borders, so none is believed.
6. **It can look calm while deaf.** With Bluetooth off, the big green sign stays. In a safety display that is the worst bug, and it is a visual one.
7. **There is no idea to remember.** Terminal type, neon on black and a sweep are what every radar app has. Remove the name and nobody could tell whose app it is.

## 2. The jobs, by moment

| Moment | The driver's question | The screen's job |
|---|---|---|
| Parked, not listening | Is it ready? What do I press? | One start control. Problems shown before starting, each with its fix |
| Starting (until the sources answer and the first GPS fix arrives: seconds, or minutes in a garage) | Did it start? | Show it settling. Speed unknown is not 0. No early "all well" |
| **Driving, calm (95%)** | Is it still working? How fast am I going? | Answer both in under 1 s. Then disappear. No motion |
| Faint or distant signal | Should I care yet? | Visible to someone who looks, not calling for a look |
| Strong alert | What, where, how far? | Three facts in one glance of 2 s or less. Speed, mute and stop stay visible, and no control jumps under a finger |
| Several alerts | Which one matters? | One leads. The second is one line. The rest is a number [W]. The leader can change up to 4 times a second: a swap is a cut, never a morph or a slide |
| Passing, clearing | Can I relax? | Calmer than live, clearly "behind you" or "last heard", then back to calm by itself |
| Activity in the area (play) | What does this mean? | Its own state. No direction, distance or object: the app does not know them |
| Something on the road ahead (opt-in) | Is this about now, or about before? | A police scene is live: several signals together. A patrol spot and R8 history are memory. The two must not look alike, and neither has a side |
| A sensor is down | Can I trust the silence? | "Not hearing everything" looks different from calm in word, shape and color |
| Silent | Will it make a sound? | Seen both in calm and in an alert, with scope. There are many reasons (section 3) |
| On another tab | Did I miss something? | A live alert and the listening state are visible on Map, Logs and Setup too [W] |
| Night | Is it blinding me? | Its own palette. Almost all black. The alert is still the brightest thing |
| Landscape | Same questions | Its own composition; sizes at least as large as portrait |

## 3. Content by moment

P0 = visible at a glance. P1 = visible on a second look. P2 = one tap away or parked only. Words in *italics* are suggestions; alert headlines are settled by the lead later [W]. Everything else is real data.

**Calm driving**

| | Content | Example | Longest or worst case |
|---|---|---|---|
| P0 | Listening state | *Listening* | *Not hearing Bluetooth* |
| P0 | Speed | `63` | `112`; unknown = no number at all |
| P1 | Sound state, only when not normal | *Sound off* | *Quiet below 15 mph* |
| P1 | Road. **Usually missing in Harkway:** it exists only with driver reports on (off by default), the plug-in answering and the Same-Road filter on | `Highway 9 N` | `Old Juniper Creek Canyon Road Southwest` (39); or no road at all |
| P1 | Lab: R8 detector linked (voltage is P2) | *R8 linked* | *R8 not connected*; `R8 LINKED • 12.4V` |
| P2 | Sources, counters, heading | `Bluetooth 4.8k` | not on the driving screen |

**Alert (one)**

| | Content | Example | Longest or worst case |
|---|---|---|---|
| P0 | What (short spoken name) | `Flock camera` (12) | `Possible Flock battery` (22); no short name exists for driver reports and remembered cameras: use a kind word such as *Plate camera*, *Police report*. Lab custom rules: the user's own text, any length |
| P0 | Where | *Ahead, right* | *Beside you, side unknown*; often **unknown** for radio, and always unknown for radio below 8 mph or without a fresh GPS fix |
| P0 | How far | `410 ft` exact, `~450 ft` estimate, `1.3 mi` | `100–300 ft`; `NEAR`; **none** (always for R8, often for radio, and patrol cars in play below 10 mph or without a fresh GPS fix) |
| P1 | Trend, or fast closing (today only a blinking arrow: it needs a still form) | *Getting closer* | *Moving with you 1:35* (opt-in) |
| P1 | Speed; match quality when weak; mute this one | `63`; *Possible*; icon and word | `112` |
| P2 | Full name, maker, signal graph, evidence | `Radar / Lightbar Controller` | `Possible Flock Ext Battery (XUNTONG module)` (43) |

**Other moments**

| Moment | P0 | P1 | Worst case to draw |
|---|---|---|---|
| Parked | Start; what is wrong | sound, sources, last drive | `YOUR PHONE STOPPED THE LAST SCAN AT 12:45 PM • TAP TO PREVENT IT` |
| Starting | *Starting*, no speed | which sources are up | no GPS fix for minutes; opt-in card `NOT READY • GPS: NO FIX YET • R8: SEARCHING • CROWD: SABRE NOT INSTALLED • AIR: OFFLINE` |
| Stopped after a drive | *Not listening* | Start | today the last speed, heading and Quiet Ride badge can stay on screen: do not show them |
| Several | first alert, as above | second: kind, side, distance; *+3 more* | five live, two muted; the first can change up to 4 times a second |
| Passing | *Passed* or `LAST HEARD 12s` | what, last distance | a card at half strength whose state word must stay readable |
| Driver report | what, where, how far | street and age: `4 min ago` | `Mobile Speed Camera · I-405 N Exp Toll Ln` (41), `2 h ago` |
| Remembered camera | *Plate camera*, side, exact distance | that it comes from memory, not from a live signal | no short name exists; the strength bars are computed, not heard |
| Router | *Patrol router*, side, distance | `FIRE / EMS`, or *likely fixed here* | a router that is probably a bus or an ambulance, listed but silent |
| Aircraft | *Police aircraft*, side, `3.2 mi` | circling; altitude `2,400 ft` | full title up to 66 characters: never on the driving screen |
| Area activity (play) | `POLICE ACTIVITY NEARBY • GENERAL AREA ONLY` | speed | together with a normal alert. Lasts a fixed 20 s, only from 15 mph; it never grows or fades |
| Worn device (lab) | `Body camera`, side, distance | *on foot?* (opt-in) | a normal alert in lab; must never appear in Harkway |
| Road notice (opt-in) | `POLICE SCENE • 3 UNITS` or `PATROL SPOT AHEAD • 0.3 MI • SEEN 4 DAYS` | distance | lab also `KA HISTORY AHEAD • 0.4 MI • 4 OF 9 PASSES`; two of them during an alert |
| After an alert (opt-in) | nothing | nothing | P2: `LAST: PATROL ROUTER • CLOSEST ~150 FEET • 2 MIN • 4:32 PM`, shown for 90 s |
| Sample alert (TEST) | that it is a sample | - | today five alerts plus area activity at once for 18 s (lab: seven alerts) |
| Sensor down | what is lost | how to fix, when stopped | `WI-FI SCANNING IS OFF • ROUTERS AND SOME CAMERAS ARE NOT HEARD • TAP TO TURN ON`, with five more notices behind it; in lab Bluetooth off has no notice at all today |
| GPS lost (no fix for 10 s) | that the speed is old | age | with an alert: radio directions go unknown, and in play a patrol car also loses its distance |
| R8 alert (lab) | `Ka`, side, strength | `34.712 GHz`; its own mute state | `R8 MRCD 24.150 GHz` (18); `R8 Laser` with no frequency; never a distance |

While moving, show at most **one** "cannot hear" line and **one** road line, plus a count. The rest waits until the car stops. [W]

**Direction: the seven answers the app can give**

| Answer | Certainty | Drawn today as |
|---|---|---|
| Ahead | front sector | 110 degree arc |
| Ahead left, ahead right | front, one side | 75 degree arc |
| Beside | level with the car. **Radio cannot tell the side**; cameras, reports and aircraft can | two 60 degree arcs, left and right |
| Behind | rear sector | 110 degree arc |
| Moving with you | same speed, front or rear unknown | two dashed arcs, front and rear |
| Unknown | nothing | full dashed ring |
| Any of these with a bearing | camera, report, aircraft; seldom radio | a dot when known within 15 degrees, else a wedge as wide as the doubt |

Radio needs 8 mph and a fresh fix. Reports and aircraft need 5 mph. A remembered camera keeps the last heading for 90 s, so it still has a side at a red light. The R8's arrow works at any speed.

**Why it can be silent.** An alert is on screen and the app says nothing. The driver must not take that for a fault.

| Reason | Covers | Lasts | Shown today |
|---|---|---|---|
| Master Mute | everything | until switched back | MUTED button; no mark on an alert |
| "Visual Only", or alert volume at 0 | everything | until changed in Setup | nothing: the button still says AUDIO |
| This alert muted | one alert | 5 minutes | badge on its card |
| Locked out | one device near one place | until removed | badge on its card |
| Quiet Ride, **on by default** | all but HIGH matches | below 15 mph | `QUIET RIDE <15` |
| This kind is switched off in Setup | one kind | until changed | nothing |
| Report on another road, behind you, or far away while parked | driver reports | while true | `OFF-ROUTE (MUTED)`, `PARKED – SILENT`, or nothing |
| Listed only: weak first packet, bus or fire router, likely fixed | one device | while true | `LIKELY FIXED`, `FIRE / EMS`, or nothing |
| A phone call | everything | the call | nothing |
| R8 alert (lab) | every R8 alert: the detector sounds itself | always | nothing; its own mute has a badge |

The first two belong on the calm screen. Which of the others deserve a mark while driving is open.

## 4. Hard constraints

Measured at 60 cm: 1 dp = 0.91 arc minutes. Sizes assume Roboto-like capitals; compare capital height if your face differs.

| Driving screens | Floor | Aim for |
|---|---|---|
| Hero number (whatever your hero is) | 56 sp | 72-96 sp, up to 120 in landscape |
| Speed when it is not the hero | 32 sp (derived, not from research) | 44 sp, as today |
| What (alert headline) | 32 sp | 40 sp, semibold; 2 lines at most, never "…"; see the width check |
| Where: words beside a direction sign of 66 dp or more | 25 sp | 26-28 sp |
| Where: words alone | 32 sp [W] | 40 sp |
| Road, status | 25 sp | 26-28 sp |
| Smallest text of any kind | 19 sp; only the map credits may be smaller | delete it instead |
| Alert symbol / direction sign | 66 dp | 96 dp |
| Other icons | 38 dp | 44-48 dp |
| Strokes and gaps | 2.5 dp | 3-4 dp |
| Touch target | 56 dp (owner), 64 dp (Euro NCAP): see `decisions.md` | 76 dp for mute and stop, 24 dp apart, 3 controls at most |
| Alert text contrast | 7:1 | 13:1 |
| Other text needed while moving | 7:1 | 8:1 |
| Symbols, state shapes, edges that carry meaning | 3:1 (WCAG 1.4.11) | 7:1, which keeps 3:1 in daylight |

- **Width check** (characters on one line, average letters):

| | 412 dp phone | 360 dp phone | 412 dp beside a 96 dp symbol |
|---|---|---|---|
| 40 sp | 21 | 18 | 15 |
| 40 sp at font scale 2.0 | 18 | 15 | 12 |
| 26 sp | 32 | 28 | 23 |

- `Possible Flock battery` (22) needs two lines nearly everywhere. Draw 360x640 and 640x360 too. **Parked screens** (Logs, Setup, sheets) use normal sizes: 14 to 16 sp, 48 dp targets, 4.5:1.
- **Which 3 controls?** Today's candidates: Stop, Master Mute, mute this alert, driver reports on/off, Test, What is it? (opt-in), and in lab RAW RF. RAW RF saves the last 45 seconds, so it is useful only right after passing a car: lab needs it one tap away while driving. Say which three you keep and where the others go.
- **Motion:** calm = zero frames, at most one redraw a second. The alert is readable on its first frame. Then at most 3 slow pulses at 1 Hz, never below 60% strength, then still. Nothing else moves. Every meaning also has a still form.
- **Sun:** only near-white on dark, or black on a light fill, survives. Red, blue and dark grey surfaces vanish. The layout must still group correctly with all borders and card fills deleted.
- **Night:** text at 7:1 or more, no full-screen flood of light, tabs and map included. The setting has Off, Auto (by the sun) and Always; it is Off by default. A new setting is out of scope.
- **OLED:** a calm screen that never changes burns in. The pixel shift is opt-in, so keep fixed parts small or dim, and leave a few pixels free at the edges for the shift.
- **Font scale 2.0:** nothing clipped, no hidden cap [W]. Android 14 and later grow large type little: 40 sp becomes 47 dp, 26 sp 37, 19 sp 32; only 12 sp and less doubles. Android 10 to 13 enlarge everything by the full factor. **TalkBack:** one short sentence per alert. Every icon has a label.
- **Honesty:** draw a narrow pointer only if the direction is known within about 15 degrees; otherwise a sector. Unknown never looks like ahead. Estimates carry "~" or "about". Never print a stale number as live.
- **Play, range hidden:** no bar, size, color or word may change with closeness.
- **Cost:** plain shapes and text. No blur, no shaders that run all the time, no full-screen redraw. **Platform:** map tiles are flat pictures, north up, with credits visible. The widget cannot use custom fonts. The mini HUD floats over a navigation app where the driver put it, so keep it small. The notification keeps Mute and Stop.

## 5. Coding: kind and severity

**Kind** needs a silhouette *and* a word. Never color alone. Must work in one color at 24 dp and at 96 dp.

| Kind | Today | Must not look like |
|---|---|---|
| Patrol car (radio) | Bluetooth or Wi-Fi icon | badge, shield, person, weapon |
| Router, may be fire, ambulance or bus | same icon as camera | certainty |
| Plate camera | diamond on the scope | own car |
| Driver report | shield with star | official source |
| Aircraft | plane | navigation arrow |
| R8 radar or laser (lab) | text | target |
| Custom rule (lab) | the radio icon in purple | any built-in kind |
| Area activity (play) | red strip | any object: it has none |

Worn devices (lab) use the patrol kind today. In Harkway no symbol may suggest a person.

**Severity** needs at least three of these to change together, so that it survives greyscale. "Place" is wherever your design puts it; it need not be a separate box.

| Level | Shape or container | Icon | Text | Position | Color |
|---|---|---|---|---|---|
| Calm | none | listening mark at rest | *Listening* | status place | neutral |
| Faint | outline, open | kind, outline | what and where | alert place, quiet | neutral or cool |
| Alert | solid | kind, solid | what, where, how far | alert place | the alert color |
| Strongest | solid plus one more difference (size, bar, notch) | same | same | same | same, or one step more |
| Passed | open, moves back or down | outline | *Passed*, full contrast | leaves the alert place | neutral |
| Cannot hear | broken or hatched | crossed or gapped | what is lost | status place | different from alert and from calm |

Four coding colors or fewer: the four-color set held up in the color-blindness simulation, the six-color set did not (`research-safety-standards.md` 7). Never let two hues be the only difference. No red-and-blue pair. Signal strength is not danger.

**What may decide faint, alert or strongest?** Only facts the app already has. No new alert logic. The mapping is open; propose one.

| Fact | What it really says |
|---|---|
| `HIGH`, `MEDIUM`, `LOW` | Radio: how sure the match is, not how dangerous. Aircraft: HIGH = circling, or close and low. Driver report: HIGH = confirmed, or a mobile speed camera. R8: always HIGH |
| Listed only, muted, locked out, off route | the app never makes these the main alert |
| Passed, last heard | on the way out |
| Exact distance | cameras, reports, aircraft. Not a measure of danger |
| Bars 1 to 8 | loudness of the radio. **Never in play while the range is hidden** |
| The rule behind today's brightness boost | "HIGH, or any R8 alert, and not silenced": a ready two-step split, if you want one |

## 6. The two editions

| | Harkway (`play`) | Sentinel R8 (`lab`) |
|---|---|---|
| Identity | calm driver awareness | same system plus a **LAB** mark. In the app and on the launcher icon; widget and notification too, if it stays legible at 24 dp [W] |
| Quiet word today | `LISTENING` | `ARMED — ALL CLEAR` (whether lab keeps its own words is open) |
| Only here | first run, consents, guides, notices for Bluetooth, voice and notifications off, area activity, hidden range below 10 mph or without fresh GPS, "no plug-in" state, no-map-key panel, About & Privacy | R8 detector, voltage, hotspots, `CONFIRMED`, RAW RF recorder, drive log, custom rules, Wi-Fi ranging, "seen before", "on foot?", status-bar chip (Android 16) |
| In both, off by default | moving with you, police scene, patrol spot, readiness card, recap, What is it?, Android Auto card, trip recorder, watch buzz | the same |
| Worn devices | never named; only "general area" | full alerts |
| Radio address, distance at walking pace | hidden | shown |
| Driver reports | off until agreed to | on by default; plug-in named SABRE |

Lab extras must fit the same grid; they are not a second design. Draw lab with the opt-in features on: that is its hard case.

## 7. Every other surface

The driving screen comes first, but a direction that works only there is half a direction. Show how yours reaches each of these. Exact texts and limits are in the `code-*.md` files.

| Surface | Must do | Cannot change | Play / lab | States to cover |
|---|---|---|---|---|
| **Map** | own car (with and without heading), kinds by shape, live alert, 56 dp controls | north up; picture tiles; credits always visible, never behind a tap; no "directions to"; a radio dot is where it was *heard*, not where the car is | play: Stadia tiles, short address, hidden range. Lab: OpenStreetMap tiles with a color filter | driving, alert, clear, trip, history, tapped marker, waiting for GPS, GPS lost, offline, not scanning, no permission, no key (play) |
| **Logs**: sightings, lockouts, trips | find a drive, see what was heard, undo a lockout | deleting asks first; exports are files | lab: raw capture, R8 spots, full address | filled, empty, suggestions, export menu, clear and delete dialogs, recorder off |
| **Encounter review** | what, when, where, signal graph, "was it police?" | verdict only when not scanning or below 3 mph | short address in play | open, marked police, marked not police, while driving |
| **Detail sheet** | title, one distance, labelled graph, why it matched, *Say it* | hidden range hides distance and signal | lab: R8, seen before | patrol, router, camera, report, aircraft, R8; alert ends while it is open |
| **Setup** | 43 settings (lab 55) in groups; switches visible when off | stays named **Setup**; **About & Privacy** stays last; locked texts; crowd switch opens the consent | lab: R8, ranging, diagnostics, custom rules, no About page | all off, all on, permission missing, a setting without effect, pickers and dialogs |
| **First run** (play) | three pages: safety, location and data, permissions | every word; Back never means yes; both buttons stay visible | - | each page at font 2.0 and at 640x360 |
| **Dialogs** | permission (3), location disclosure, crowd consent, keep running, Wi-Fi speed, clear, delete, import, licenses, car picker | consent and disclosure texts | lab: delete rule, delete drive logs, add rule | long text at font 2.0 |
| **Mini HUD** | direction, name, distance, mute | plain Android views (own font is possible); gestures; where the driver put it | play: area activity | calm, each kind, beside, behind, unknown, muted one, muted all |
| **Widget** | state, alert, start or stop | system fonts only; no custom drawing except a picture | play: area activity, missing today | off, listening, muted, alert, each at 130, 180 and 340 dp wide |
| **Notifications** (4) | state, alert, Mute, Stop | Android's template; one-color 24 dp icon; changes seldom; alert text needs a yes [W] | lab: status-bar chip, about 7 characters | listening, alert, aircraft, area (play), muted, stopped by itself, car connected, no GPS |
| **Tiles (2), shortcuts (4)** | one icon per action or state | the system draws them; actions, order and ids | - | off, listening, muted, alert |
| **Icon, themed icon, splash** | one mark, also in one color at 24 dp | no badge, shield, crosshair, radar; splash adds no delay | lab: LAB variant | color, themed, 48 dp, store picture 512 px |
| **Toasts** | say what happened | drawn by Android with the launcher icon; inside the app they may become a bar with *Undo* | - | saved, waiting for GPS, removed, failed |

A watch shows only Android's copy of a notification. The app has no Android Auto screen.

## 8. Words, for the store edition

- **Use:** heads-up, plate camera ahead, police activity in this area, police aircraft nearby, listening, about, estimate, possible, last heard.
- **Avoid:** cop, speed trap, radar detector, tracker, threat, target, lock, armed, standby, all clear, surveillance, unit, avoid tickets.
- The subject is the driver's own road; police are one thing among others on it. Never suggest following, finding or identifying a car or a person.
- One state has one word on every surface. Today it has six.
- Several texts in the app still break the list above (`Lock out threat`, `Scanning, all clear`, `POLICE SCENE • 3 UNITS`, `Armed`). Changing them is the lead's call, not yours: draw what you would like to see and mark it.
- "Listening" says what the app does. "All clear" promises what it cannot know. In mock-ups use invented roads, no agency names, no real plates.

## 9. Open questions (take a position in your direction, and say why)

| Question | Options (none is preferred) |
|---|---|
| Navigation | A: four tabs, always. B: tabs when parked, gone while driving, with a clear way back. C: Drive and Garage, two modes. D: HUD and map as one driving surface, the rest behind one button. E: rail on the long edge in landscape |
| Hero when calm | A: speed. B: the listening mark. C: the road name. D: almost nothing, a small speed. E: the alert place, empty but visible |
| Hero in an alert | A: distance. B: direction as a shape. C: the name. D: one sign that fuses kind and direction |
| Alert container | A: solid light or amber plate, black text. B: edge of the screen plus white text on black. C: the calm element itself changes form. D: takes half the screen, no box |
| Light mode | A: dark only. B: dark, but the alert is a light plate. C: day, dusk and night sets. D: light for parked screens only |
| Map's role | A: a separate tab with the alert on it. B: quiet background of the driving screen. C: for parked review only. D: replaced while driving by a simple "road ahead" strip |
| Radar metaphor | A: none; fixed places for ahead, sides, behind. B: a still ring that swells toward the source. C: one line for distance. D: a horizon or road in perspective. E: an honest, still scope in lab or parked only |
| Type | A: B612 with Asap (cockpit). B: Asap alone (soft, narrow). C: Overpass (highway sign). D: SUSE or IBM Plex Sans (engineered). E: your own case, open license, with tabular figures and an open 6 and 9 |
| Brand idea | A: quiet dark with one glint. B: road studs that wake. C: an H made of road lines. D: the "magic eye" tuning lamp. E: a horizon. F: leading lights that line up. G: a tuner scale |
| Red | A: never. B: only for "not hearing". C: only as the second step of the strongest alert |

**Facts that limit an option.** They do not rule it out; your direction must answer them.

| Option | Fact |
|---|---|
| Navigation, all | The privacy policy and the notes for Google's reviewer name a tab called Setup with About & Privacy as its last row. It must stay reachable by that name |
| Navigation B, C | "Driving" can come only from what the app knows: speed, and scanning on or off. No new setting. Say what a passenger does |
| Navigation D, Map B | Tiles need a connection, and in play a key. Tinting or dimming them in play waits for a yes from Stadia |
| Calm hero C, ideas 4 and 9 | In Harkway most drivers will never have a road name |
| Calm hero D | Speed must still pass 32 sp |
| Alert hero A | R8 alerts never have a distance, radio alerts often have none. `NEAR` and `FAR` are words |
| Alert hero B | Direction is unknown for all radio below 8 mph. Unknown must look finished |
| Light mode C | No dusk setting exists; dusk would have to come from the sun's height |
| Radar E | If it is in lab only, Harkway needs its own answer |

## 10. What "calm" could look like (ten different ideas)

```
1 One number     2 Unlit lamp    3 Resting ring   4 Three words    5 Horizon
                                      ____         Listening
      63             [ . ]          /      \       Sound on        ----- 63 -----
                       63           \_ 63 _/       Highway 9 N

6 Studs asleep   7 Open eye      8 Empty tape     9 Road sign     10 Empty place
   .  .  .         \      /         |              Highway 9 N       .-------.
   .  .  .    63    \    /     63   |                                :       :
   .  .  .           \  /           +-- you   63      63             '-------'  63
```

1. **One number.** Speed alone on black, as in Saab's Night Panel. Silence is trusted because one tiny mark says "listening".
2. **Unlit lamp.** Airliner logic: the alert window is there, dark. You check that nothing is lit.
3. **Resting ring.** A still skin around the car. It bends toward a sound. Flat means quiet.
4. **Three words.** Pure text. Any word that is not normal changes weight and shape.
5. **Horizon.** One line across the screen. A signal breaks the line where it is.
6. **Studs asleep.** Road studs in lane perspective, hardly visible. The ones toward the source light up.
7. **Open eye.** An old radio's tuning eye: wide open when quiet, closing as a signal grows. (In play it must hold one fixed position while range is hidden.)
8. **Empty tape.** A vertical distance scale with only "you" on it, like an altitude tape.
9. **Road sign.** The road you are on, set like a well-made sign. The app is about the road, not about police.
10. **Empty place.** A reserved space with faint direction outlines. An alert fills it and nothing else moves.

The order means nothing, and yours may be an eleventh. Every idea must also answer: what does it look like when the app has stopped, and when it cannot hear?

## 11. Traps

Glass cards with blur. Neon cyan on black. Purple gradients. Green radar sweep, rings that promise a distance the app does not have, crosshairs, corner brackets. Inter in rounded cards. A dashboard of equal tiles. Monospace as "technical". Square sci-fi type. Fake gauges and carbon fiber. Badges, shields, light bars, eyes that spy. Waveforms and pulsing rings as a "listening" sign. Glow in place of size. A new color for every kind. A beautiful calm screen with no plan for the alert.

## 12. Before you hand in

Draw at least, for Harkway: not listening, starting with no fix, calm, camera `Flock camera` ahead right 410 ft, a **faint** alert, patrol alert with **no** distance and **no** direction, beside with the side unknown, five alerts, passed, last heard 12 s, area activity, Bluetooth off, GPS lost during an alert, calm but muted, alert but muted, night calm **and** night alert, and landscape at 640x360. For lab: R8 `Ka` plus a patrol radio, with the LAB mark. Then one picture each of Map with an alert, Setup, the mini HUD, the widget and the icon.

A finalist covers all 12 groups of `inventory.md`, plus its lists of states without a picture. Then test:

| Test | Pass |
|---|---|
| Count | Calm has at most 4 separate elements and is about 90% black (dark set) |
| Blur the alert | Direction is still right |
| Remove all color | Kind, severity, direction and mute remain |
| Delete borders and fills | Groups remain |
| Stop the scanner | The screen clearly changes |
| Show for 2 s to a stranger | They say what, where, how far |
| Swap the leading alert four times in a second | Nothing slides, morphs or flickers |
| Longest strings, font 2.0 | Nothing cut, controls still there |
| Ask what the app is for | "Something for driving". Not radar gun, police or army |
| Cover the name | You could still tell it is this app. In five words, why? |
