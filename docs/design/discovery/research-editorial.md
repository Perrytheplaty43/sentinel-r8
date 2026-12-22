# Research: bold graphic, editorial and hardware design

Checked 2026-12-22. Question: which visual idea could Harkway own, given that its core act is **listening**?

**[V]** = page opened. **[S]** = search excerpt only, page not opened. **[M]** = from memory, unverified. **[T]** = tested here with quick sketches. **[J]** = my judgement.

## Bottom line

1. **Best signature found: "the skin".** A thin, still ring around the speed, like a drum skin or an ear drum. Sound pushes it outward toward the source. Silence is a perfect circle.
2. **It draws what the app already knows, and no more.** Direction = where it swells. Certainty = how narrow. Strength = how tall. These match the direction states already in the HUD code.
3. **One curve gives three pictures:** a ring (HUD), a flat strip (mini HUD, widget), a stack of lines (trip history). The stack is the album-cover image a stranger would screenshot.
4. **It moves the story from radar to radio telescope.** Radar sends, sweeps and hunts. A radio telescope waits and receives. That is calmer, civil, and closer to what the app does. Use it as a picture, not as a claim: phone Wi-Fi and Bluetooth scans can send short requests of their own [M], and maps, aircraft and crowd features use the network.
5. **It fits the owner's glass-cockpit pick.** It is one custom instrument in a strict, dark, fixed layout.
6. **Avoid the sound clichés:** waveforms, equalizer bars, glowing orbs, Wi-Fi arcs. They now say "music app", "AI assistant" or "radar detector".
7. **Not proven yet.** The sketches passed an informal blur check, not a test with people. The launcher icon version is weak and needs its own work.

```
  calm            ahead-right        beside            behind          direction unknown
                       __
   ____            ___/  \          ____              ____              - -- -
  /    \          /    \  |       _/    \_           /    \           /  ____  \
 |  63  |        |  63  |/       (_| 63  |_)        |  63  |          | | 63 | |
  \____/          \____/            \____/          \\____//          \  ----  /
                                                     \____/             - -- -
 thin, grey      one amber swell   two cups          rear swell       broken ring,
 no motion       wide = unsure     (left or right?)                   no direction claimed
```

## What was tested [T]

Twelve quick sketches, one ink colour, each in calm plus five alert states. Then a heavy blur, as a stand-in for a glance. "Lit" = share of pixels on in the sketch square, calm / alert ahead-right. The skin was measured on its first version, then tuned.

| Sketch | Blur result | Lit | Verdict |
|---|---|---|---|
| **Skin** (ring swells toward the source) | All states distinct by outline alone | 6% / 10% | **Lead candidate** |
| Heavy arc on or off a ring | All states distinct, most robust | 6% / 11% | Safe fallback. Looks like a fitness or progress ring |
| Fixed windows (8 segments, one lit) | Distinct, but all alerts equally wide, so certainty is lost | 28% / 28% | Good for a status row, not for direction |
| One line that bulges | Front is clear. "Behind" is awkward | 4% / 9% | Use as the strip form of the skin |
| Sign panel (words on solid amber) | Panel is seen first, words second | 8% / 79% | Best for *what* it is. Very bright at night |
| Pulsar road (stacked lines) | "Beside" and "unknown" turn to mush | 11% / 14% | Not for driving. Excellent for trip history |
| Pulsar map (rays with ticks) | Direction clear, ticks vanish | 3% / 5% | Too thin, looks like a science diagram |
| Dot field | Direction clear, edges ragged | 5% / 11% | Belongs to Nothing |
| Ear cup (arc opening toward the source) | Direction ambiguous: which side is it on? | 6% / 9% | Good meaning, poor reading |
| Ring with a gap | Gap is harder to find than a mark | 6% / 15% | Reject. A gap ring is the eye-chart test figure [M] |

What the sketches taught:

- **Naive mapping fails at the worst moment.** If narrow = certain, the surest alert gets the *smallest* mark. Rule: keep the amount of ink constant, so narrower means taller. Set a minimum width of about 40 degrees.
- **A gap between ring and swell matters.** Without it, "beside" looks like an eye (surveillance) and "behind" looks like a map pin. With it, "beside" reads as two ears or headphones.
- **A calm grey ring nearly vanishes under blur.** That is right: calm should not call. The speed must carry the calm screen.
- **At 24-48 px the ring with a swell looks like a finger ring with a stone.** The launcher icon needs a cropped, much heavier version.

## The signature in detail

**Meaning.** "Hark" = listen. An ear drum does nothing until sound moves it. Copy and picture then say the same thing: "Hearing nothing is normal."

**Mapping to existing states** (read from the HUD drawing code and direction model; no logic change needed):

| App state today | Skin |
|---|---|
| Scanning, nothing heard | Closed thin ring, still |
| AHEAD (110-degree sector) | Wide, low swell at 12 o'clock |
| AHEAD_LEFT / AHEAD_RIGHT (75 degrees) | Medium swell |
| Bearing with an uncertainty figure | Swell as wide as that figure |
| Exact bearing (15 degrees or better) | Narrow, tall, blunt swell |
| BESIDE (side not known) | Two equal cups, left and right |
| BEHIND | Swell at 6 o'clock |
| PACING (today: dashed front and rear arcs) | Two swells, front and rear, plus the word. Must differ from BESIDE |
| UNKNOWN | Broken outer ring all round. Never a direction |
| Two or more sources | One amber swell for the top alert, the others in quiet white |
| Not scanning | No ring at all. Absence must differ from calm |

**Limits.** The skin says *where*. A word and a shape must say *what* (camera, patrol car, aircraft), and a number says *how far*. So the alert is always: swell + category shape + large word + distance.

**Motion.** One rise when an alert starts, then hold. Later changes ease at the once-per-second update. Calm has zero motion. Reduced motion: show the final shape at once. Today's HUD runs an endless sweep and pulse that redraw every frame; removing both is a battery gain as well as a calmer picture [J].

**Three forms, one curve**

| Form | Where | Note |
|---|---|---|
| Ring | HUD, portrait and landscape | Fixed place and size in every state |
| Strip (ring unrolled, ahead in the middle) | Mini HUD, widget, notification art | "Behind" splits across both ends. Either draw it below the line or keep to front / side / rear labels |
| Stack (one strip per minute) | Trip history, empty Logs, store feature graphic | Looks at the drive as sound over time, not as a map of police |

```
 TRIP PRINT                       why it is worth having
 ______________________________
 ______________/\______________   - one glance = "quiet drive, two events"
 _____________/  \_____________   - unique to every drive
 ______________________________   - no map, no address, no place shown
 ______________________________   - fields already stored: trip start/end, sighting time,
 ________/\____________________     direction class, peak signal (no schema change)
 _______/  \___________________   - direction class exists for radio sightings only
 ______________________________
 46 min                3 heard    Sharing it would be a NEW feature: ask the owner first.
```

**Ownership risks**

- **"Hark" is taken as a word, and one icon is close.** Hark Pro (Hark Labs, 500K+ installs, 4.6 stars) uses a white, concave, fan-like shape on black [V, Play search]. **Do not use a filled white horn or ear cone on black.** Hark Audio is a podcast app [S]. Always write "Harkway" in full. A trademark check is the owner's call.
- **Stacked white lines on black say Joy Division.** Keep our version coloured only where something was heard, unrolled by direction, and never as the logo.
- **Ring + number is common** (thermostats, fitness). What is ours is the swelling outline, so it must appear in the store shots, not only the calm ring.

## References: listening and radio

| Reference | Why it works | Transfers | Does not |
|---|---|---|---|
| **Calm technology**, Weiser and Brown 1995, with the "Dangling String" [V][calm] | A string twitches with network traffic. It lives at the edge of attention and moves to the centre only when it changes. Their own example is driving: you ignore engine noise until it sounds wrong | The whole behaviour model. Calm = periphery, alert = centre | Constant small twitches. In a car that is noise |
| **Radio telescope** (Green Bank has receivers and no transmitters [V][nrao]) | A receiver with nothing to send: patient, civil, scientific | Story and mood: patient listening. **Never write "only receives" or "never transmits"** (see point 4 above) | Dish pictures. They read as surveillance |
| **Magic eye tube** in old radios [V][eye] | One glowing shape narrows as the signal is tuned in. No number needed, and it is a clearer cue than the sound itself | Proof that *shape* can carry signal strength. Narrower = surer | Green glow, retro styling |
| **Sound mirrors**, English coast, 1920s-30s [V][mirror] | Huge concave walls gather sound before radar existed. The form itself says "listening" | The idea of a form facing the sound | Military history, and the concave form read poorly in the sketches |
| **Pulsar map**, Pioneer and Voyager [V][nasa][pbs] | You are the centre. Each line shows direction and relative distance, and its marks identify the source | "You in the centre, each source has a signature" | Hairlines and codes. Unreadable at a glance |
| **Unknown Pleasures**, Joy Division; plot by Harold Craft [V][pulsar] | Real radio data, repeated, one ink. Craft first drew every line, found it confusing, then hid lines behind peaks | The trip print, including the hidden-line trick | Any driving screen |
| **Immaterials**, Wi-Fi light painting, 2011 [V][immat] | An 80-light rod rises with signal strength, so invisible Wi-Fi becomes a wall of light | Height = strength is understood at once | Long-exposure drama |
| **Architecture of Radio** [S][aor] | Shows nearby radio as an open interpretation and says it is not a measuring tool | The honesty | Dense, sci-fi fog of waves |
| **Merlin Bird ID** Sound ID [S][merlin] | A listening app that names what it hears, then re-highlights the same row when it hears it again | Stable rows: light up the existing row, never re-sort while driving | Scrolling spectrogram |
| **Google Assistant in cars** [V][gem] | Logo has distinct shapes for listening, recognizing, thinking, responding, and for "no connection" | Distinct shapes for listening / heard / degraded / off | A constantly moving logo. Clips long text |

## References: hardware and product graphics

| Reference | Why it works | Transfers | Does not |
|---|---|---|---|
| **Teenage Engineering OP-1** [V][op1] | A green item on screen is changed by the green knob. Colour is a *wire* between control and picture, not decoration | Colour = one relation, everywhere | Four playful hues, tiny type, jokes |
| **Teenage Engineering, founder interview** [V][te] | Self-set limits give freedom; colour and shape are always paired; fixed meaning per colour. "I set up restrictions when I design" | Write the limits first: 1 alert hue, 1 family, 2 weights, 3 sizes on the HUD. Pair shape with colour | All-lowercase text for safety messages |
| **EP-133 display** [V][ep][eng] | 66 fixed icons that are simply on or off, like a digital watch. Nothing moves, so position is learned | Fixed slots for status. Off = nearly invisible, never re-flowed | 66 of anything. Abstract icons needed a web guide |
| **Braun / Dieter Rams** [V][rams][vitsoe] | Grey, white and black, with a bright accent on the one part that matters. On the regie 500 the orange FM button matches the orange scale digits. ET22: only the result key is yellow | Neutral screen, one accent. A control and its readout share the accent. "Honest" = never show more certainty than exists | Beige nostalgia |
| **Bang & Olufsen** Beosound Balance, by Layer [V][bo] | Controls almost disappear when idle and light up as you approach. The form shows how the sound works | Controls recede while driving, return on touch | Hidden controls. A driver must always find STOP and MUTE |
| **Nothing**: OS 3, Glyph Matrix [V][aa][dm] | Extreme consistency: one dot grid across type, widgets and hardware makes any crop recognisable | Consistency of one idea across all surfaces | The dots. A reviewer says they are not always the easiest to read, and Nothing itself used the dot font less in OS 3. They are also already owned |
| **Playdate** guide [V][pd] | A 1-bit screen forces shape to do all the work. It sets real minimums and a physical check: compare against a printed book | Every icon and alert must work in pure black and white first. Check at real size | Pixel art |
| **Swiss railway clock** [V][sbb] | One red moving part, shaped like a dispatcher's baton, on a plain black and white face | One coloured element on a neutral face, with a shape from the real world | Continuous sweep |
| **One-hand watches**, MeisterSinger [V][ms] | One pointer, read to about five minutes. Admits that rough is enough | Round numbers with a "~", bands instead of false precision | The slow pace |
| **Wear OS ambient mode** [V][wear] | At most 15% of pixels lit, essentials only | A yardstick for calm: the skin sketch used about 6% of its own square | The hard limit itself. It is for watches |

## References: road, print and identity

| Reference | Why it works | Transfers | Does not |
|---|---|---|---|
| **US road-sign shapes** [S][mutcd] | Octagon = stop, diamond = warning, pennant = no passing. Shape carries meaning before the words | One outline per category, taught once, used in HUD, map, logs and notification | Copying real signs. A fake STOP or badge shape could mislead |
| **Highway lettering**: Overpass, open licence (OFL) [S][over] | US drivers already know these letterforms from signs | A candidate for the alert word. Check weights and digits against the other fonts | Sign-green nostalgia |
| **Clearview debate** [S][clear] | Early tests promised gains, later ones did not, and the approval was ended and then restored | Font choice alone is not a safety claim. Size, weight and contrast come first | - |
| **MIT AgeLab car type study**, 2014 [S][mit] | A humanist face cut total glance time 10.6% versus a square grotesque, for men only | Prefer open, humanist shapes. Avoid squared "tech" fonts and mono for words | Quoting 10.6% as a general result |
| **Sign legibility review** [V][ab] | Light text on dark was read from 29% farther at night in one study. Fake double strokes cost about 25% | Dark-first is sound at night. Do not smear strokes with glow | Direct numbers for phones |
| **Kraftwerk, Autobahn**, UK sleeve [V][auto] | A photo cut down to two converging lines and a bridge. The road is still there | The store graphic and icon: remove until only one idea is left | The motif itself. It is theirs |
| **Sonos identity**, 2015 [V][sonos] | A *still* image that seems to pulse when scrolled. Sound without animation | For print and store only: radiating lines imply sound | On the HUD. False motion is still motion |
| **Visit Nordkyn** [V][nord] | A logo redrawn from live wind and temperature data. Rule-based, so always itself | Closest precedent for the skin: one form, driven by direction data | Changing the *launcher icon* live |
| **Whitney "responsive W"** [V][whit] | One thin line that adapts to the space it is given | One line that fits ring, strip and stack | Thin strokes |
| **Flighty** [V][fly] | Borrows decades of airport-board convention: one line per flight, aims to feel obvious | One line per signal. Every row has the same slots | Travel-poster styling |

## References: car HUD concept work

- **Cosmic Noir HMI**, Kontrolka [V][noir]. Speed is black text on one white glowing disc, "the sun". Everything else is dim grey and lit by it. *Works because* one object owns all the light, so the eye has nowhere else to go. *Take:* one brightest thing per state (calm: speed; alert: alert). *Leave:* tiny side text, soft gradients that band on OLED.
- **Dribbble "car hmi cluster", popular shots** [V][drib]. The visible default is a centred round dial, blue or violet glow, thin type, a dark 3D cabin. **Blue glow + centre dial is the genre template, so it cannot be distinctive.** Today's cyan palette sits right in it.
- **Anti Speed Radar Detector**, redesign concept for Yanosik [V][yan]. Dark tiles in a tidy grid. The part seen is a menu with a promotion, not a driving view. *Lesson:* tidying cards is not a redesign.
- **MINI round OLED** [V][mini]. First drafts were overloaded with 3D shapes and ribbons, and the team cut back to show less at once. A circle gives a brand anchor, but apps made for rectangles fit it badly. *Take:* let the ring be the anchor, keep text outside it in plain rows.
- **The Turn Signal**, cluster critique [V][turn]. Argues for few facts, layouts chosen by context instead of by settings, and shapes readable at the edge of vision. Also warns that digital copies of analog gauges waste the screen. *Take:* the skin is a shape for edge-of-vision reading, not a fake gauge.
- Behance refused automated access, so its projects were **not** reviewed.

## Clichés to avoid

| Cliché | What it says now |
|---|---|
| Sine wave, equalizer bars | "Audio app". A trade article calls them the default fallback for showing sound [V][gd] |
| Glowing orb or gradient blob | "AI assistant" [J] |
| Arcs radiating from a dot | "Wi-Fi", and Radarbot's icon. Also the wrong story: it shows sending, not listening |
| Rotating sweep, blips, crosshair | Military radar |
| Dot matrix | Nothing |
| Flat line with a spike | Heart monitor, flatline |
| Carbon fibre, neon blue, hex grids | Gamer dashboard |
| Eye, spyglass, dish | Surveillance |

## Rules worth stealing

1. **One light source.** Per state, exactly one element is brightest.
2. **One alert colour.** Category = shape + word. Colour = "something was heard". This removes most of the seven accents.
3. **Ink equals importance, width equals doubt.** Never let the surest alert be the smallest.
4. **Off means gone.** A healthy status shows no pill, no dot, no green. Only a fault lights up.
5. **Slots never move.** Things appear in place; nothing re-flows while driving.
6. **Say it as it is spoken.** The largest words on screen match the voice alert.
7. **Pass in black and white, blurred, at arm's length.** Before any colour is chosen.
8. **Texture is for parked screens.** Lines, patterns and prints: trips, onboarding, store. Never on the HUD.

## Three directions these references support

| | Idea | Built from | Risk |
|---|---|---|---|
| **1. The Skin** (recommended) | Glass-cockpit discipline, with the listening ring as the one custom instrument | Calm technology, magic eye, Nordkyn, Rams | "Smart thermostat" if the swell is timid |
| **2. The Sign** (outside the owner's pick) | No instrument. The alert is a poster: one shape, one huge word, one distance. Calm is just the speed | Road signs, Swiss clock, Autobahn | Bright at night. Direction becomes text or an arrow. Long words at font scale 2.0 |
| **3. The Panel** | Fixed slots like a segment display, near-invisible until lit | EP-133, Braun, dark cockpit | Reads as retro gear. Dense if every slot gets a label |

**Best mix [J]:** the skin for *where*, the sign for *what*, the fixed panel for *status*.

## To check next

- Skin versus plain arc with real people: 1-second exposure, phone at 60 cm, "where is it?"
- Swell height range in sunlight, and whether the calm ring is visible at all by day.
- BESIDE versus PACING: both are pairs, so rotation alone may not separate them.
- Colour-blind and greyscale runs once the palette exists.
- A heavier, cropped launcher icon next to Hark Pro's.

[calm]: https://calmtech.com/papers/designing-calm-technology
[nrao]: https://public.nrao.edu/?p=1350
[eye]: https://en.wikipedia.org/wiki/Magic_eye_tube
[mirror]: https://en.wikipedia.org/wiki/Acoustic_mirror
[nasa]: https://science.nasa.gov/mission/voyager/golden-record-cover
[pbs]: https://www.pbs.org/the-farthest/science/pulsar-map
[pulsar]: https://www.scientificamerican.com/blog/sa-visual/pop-culture-pulsar-origin-story-of-joy-division-s-unknown-pleasures-album-cover-video
[immat]: https://www.designboom.com/design/immaterials-light-painting-wifi-by-timo-arnall-jorn-knutsen-einar-sneve-martinussen/
[aor]: https://apps.apple.com/us/app/architecture-of-radio/id1035160239
[merlin]: https://www.dailykos.com/stories/2023/6/4/2172370/-Dawn-Chorus-Merlin-a-magical-tool-for-birdwatchers
[gem]: https://docs.partner.android.com/drivingux/gemini/voice-plate/behavior?hl=en
[op1]: https://teenage.engineering/guides/op-1/original/layout
[te]: https://www.sfmoma.org/read/stay-curious-stay-naive-an-interview-with-teenage-engineering-jesper-kouthoofd/
[ep]: https://teenage.engineering/guides/ep-133/screen
[eng]: https://www.engadget.com/teenage-engineerings-ko-ii-sampler-review-150038528.html
[rams]: https://rams-foundation.org/?p=7213
[vitsoe]: https://www.vitsoe.com/us/about/good-design
[bo]: https://www.dezeen.com/2020/03/06/bang-olufsen-speaker-layer/
[aa]: https://www.androidauthority.com/nothing-os-3-hands-on-3488739/
[dm]: https://design-milk.com/the-nothing-phone-3s-glyph-matrix-turns-notifications-into-pixel-art/
[pd]: https://help.play.date/developer/designing-for-playdate
[sbb]: https://en.wikipedia.org/wiki/Swiss_railway_clock
[ms]: https://monochrome-watches.com/the-intriguing-philosophy-of-time-that-carved-meistersinger-out-its-niche/
[wear]: https://developer.android.com/training/wearables/wff/ambient
[mutcd]: https://trafficsign.us/signshape.html
[over]: https://fonts.google.com/specimen/Overpass/about
[clear]: https://en.wikipedia.org/wiki/Clearview_(typeface)
[mit]: https://dspace.mit.edu/handle/1721.1/96509
[ab]: https://www.access-board.gov/research/communication/variable-message-signing/vms-legibility/
[auto]: https://eyeondesign.aiga.org/the-mysterious-origin-story-of-kraftwerks-now-iconic-autobahn-motorway-icon/
[sonos]: https://coolhunting.com/design/sonos-new-logo
[nord]: https://www.dandad.org/work/d-ad-awards-archive/where-nature-rules
[whit]: https://www.dezeen.com/2013/05/21/whitney-graphic-identity-by-experimental-jetset/
[fly]: https://developer.apple.com/news/?id=970ncww4
[noir]: https://dribbble.com/shots/22277749-Cosmic-Noir-HMI-Concept
[drib]: https://dribbble.com/search/car-hmi-cluster
[yan]: https://dribbble.com/shots/21502929-Anti-Speed-Radar-Detector-App-Redesign-Concept
[mini]: https://www.bmwblog.com/2025/11/28/mini-circular-oled-ui-designworks-homage/
[turn]: https://www.theturnsignalblog.com/the-problem-with-digital-instrument-clusters-and-how-to-design-a-better-one/
[gd]: https://gdusa.com/?p=58540
