# Typefaces and icons: what to bundle

![Specimen sheet](type-specimens.png)

Tags: **[V]** read on the linked page. **[C]** computed here from the font files or in Chrome. **[S]** seen in search results only, page not opened. **[M]** from memory, check before relying on it.

## Answer

1. **Numbers and alert words: B612 Bold.** Airbus had it drawn for cockpit screens. It suits a glass-cockpit look without any costume.
2. **Everything else: Asap (variable).** Humanist, narrow figures, a real width axis, and text keeps its width at every weight.
3. **If one family is wanted: Asap alone.** If the direction is road rather than aviation: **Overpass**, drawn from US highway signs.
4. **Icons: draw 8 to 10 of our own for the alert categories.** Use Material Symbols Rounded (filled) for ordinary controls. No existing set covers both a patrol car and a helicopter.
5. **Do not pick a square "techno" face** (Rajdhani, Oxanium, Saira, Chakra Petch, Eurostile lookalikes). They signal "cockpit" and "tactical", and the square style is the one that lost in the driving studies.
6. **Do not pick Barlow, Mona Sans or Archivo for the speed.** They look right for this app, but their 6 and 8 are among the hardest to tell apart of everything measured.

Cost of B612 (two files) plus Asap: about 617 KB raw, about 292 KB compressed [C].

## What the glance research says

| Finding | Size of effect | Source |
|---|---|---|
| Square face (Eurostile) against humanist (Neue Frutiger), simulator, 30 young drivers | 60% more reading errors, 18% slower, 9.1% more time looking | [UCF release](https://www.eurekalert.org/news-releases/1156561) [V] |
| Condensed against regular width | Condensed needs 11.2% more time | [Sawyer 2017](https://flatisbad.com/resources/Sawyer-HFES17.pdf) [V] |
| Lowercase against capitals, single words | Lowercase needs 26% more time; the gap is widest at small sizes | same paper [V], [NN/g summary](https://www.nngroup.com/articles/glanceable-fonts/) [V] |
| 3 mm against 4 mm letters | Bigger is faster; 3 mm capitals are close to 4 mm lowercase | same paper [V] |
| Eight sans faces compared | Frutiger won; open shapes beat closed ones | [Readability Matters](https://readabilitymatters.org/articles/the-great-typography-bake-off) [V] |
| Light text on dark against dark on light | Light on dark is harder to read | [AgeLab 2018](https://agelab.mit.edu/static/uploads/typetester-case-study.pdf) [V] |

**Read these with care.** Monotype, which sells fonts, helped fund much of this work. The UCF result was a white paper still in review. AgeLab's own 2018 phone pilot found *no* difference between Frutiger and Eurostile (86.6% against 86.1% correct), though it was small and uncontrolled [V].

**What to do with it**
- Our dark screen starts at a disadvantage. Pay it back with size and stroke weight, not with glow.
- Keep the alert name at full width. Use narrower widths only for secondary text in landscape.
- One-word status labels (AHEAD, BEHIND) may be capitals. Alert names and sentences stay in sentence case.
- Google's car guidance: 24 dp minimum for body text, medium weight for emphasis, avoid bold as less legible ([Android Automotive typography](https://developers.google.com/cars/design/automotive-os/design-system/typography)) [V]. B612 has only regular and bold, so check Bold for glow at night on the phone.

**Size needed at 60 cm.** 20 arcminutes is 3.5 mm, or about 22 dp of capital height [C]. The 20 (recommended), 16 (acceptable), 12 (minimum) levels are quoted from ISO 15008 [M]. Fonts differ in how tall capitals are, so the text size that reaches 22 dp differs: B612 29 sp, Encode Sans 30, Asap and Overpass 31, IBM Plex 32, Sofia Sans and Familjen 34 [C]. **Compare fonts by capital height, never by sp.**

## How the fonts were tested

- **Tabular figures:** read from the font tables, then measured in Chrome at the weight we would use. This matters: Commissioner's table says yes, but at weight 600 its digits differ in width. Red Hat Display and National Park also fail.
- **Digit separation score:** each digit drawn at equal height, blurred, then compared with the digits it is confused with (3/8, 6/8, 5/6, 0/8, 9/8 and nine more). The score is the average difference of the five closest pairs. Higher is better.
- 24 settings were re-run at three blur strengths. The same eight families led each time (SUSE, Overpass, Familjen, B612, Asap, Google Sans Flex, TikTok Sans, IBM Plex) and the same three came last (Barlow, Mona Sans, Archivo). Order inside the top group moved, so treat scores within about 1 point as equal.
- Scores below are at weight 600, except B612, Overpass, Sofia Sans, Red Hat Display and Rajdhani at 700. At matching weights the leaders stay level: at 700, SUSE 15.1, Overpass 14.1, B612 13.8, Asap 13.7; at 400, SUSE 11.9, B612 11.4, Barlow 6.2.
- **This is a computed stand-in, not a test on drivers.** It rewards wide and heavy digits. It says nothing about words.
- Rendering was Chrome on Windows, not Android. Confirm the choice on the phone.

## Ranked candidates

Rank weighs the score with character, fit to a driving display, widths and risk; it is a judgement, not the score order. All are OFL 1.1 in the Google Fonts repository [V]. "Adv" is digit width per 100 units of capital height (lower fits landscape better). "Sep" is the separation score. KB is the raw upright file [C].

| # | Family | Tabular | Weights and widths | KB | Adv | Sep | 1 l I / 0 O | Glance reading and personality | Risk |
|---|---|---|---|---|---|---|---|---|---|
| 1 | [B612](https://github.com/polarsys/b612) | Always | 400, 700; one width; italics; mono sibling | 150 + 99 | 87 | 13.8 | Good / width only | Flat-topped 3 and open 6 are hard to mistake for 8. Calm, technical, clearly not a default font | Two weights, wide word spacing, no Cyrillic, repo quiet since 2020 |
| 2 | [Asap](https://github.com/Omnibus-Type/Asap) | Always | 100 to 900, width 75 to 125 | 368 | 76 | 13.4 | Good / width only, slashed 0 optional | Best separation for its width. Soft corners, friendly, plain | Less memorable alone; no Cyrillic or Greek |
| 3 | [Overpass](https://github.com/RedHatOfficial/Overpass) | With `tnum` | 100 to 900, one width | 311 | 88 | 14.1 | Weak / width only, slashed 0 optional | Highway-sign shapes, open 6 and 9. Belongs on a road | l and I nearly alike; wide; associated with Red Hat |
| 4 | [SUSE](https://github.com/SUSE/suse-font) | Always | 100 to 900, one width | 215 | 86 | 14.4 | Best here / width only | Very open digits, distinctive l and I | Small lowercase (0.67 of capitals) hurts words; a company's brand face |
| 5 | [Encode Sans](https://github.com/thundernixon/Encode-Sans) | With `tnum` | 100 to 900, width 75 to 125 | 279 | 82 | 12.7 | Poor / width only | Clean, open, wide range | Digit width changes with weight; reserved name |
| 6 | [Reddit Sans Condensed](https://github.com/reddit/redditsans) | With `tnum` | 200 to 900, narrow only | 256 | 73 | 12.3 | Good / width only, slashed 0 optional | Best naturally narrow face | Narrow costs reading time; brand face |
| 7 | [IBM Plex Sans](https://github.com/IBM/plex) | Always | 100 to 700, width 75 to 100 | 525 | 86 | 13.3 | Best here / slashed 0 optional | Precise, engineered, widest language cover | Common in tech products; reserved name "Plex" |
| 8 | [Google Sans Flex](https://github.com/googlefonts/googlesans-flex) | With `tnum` | 1 to 1000, width 25 to 151, roundness | 3819 | 90 | 13.5 | Poor / slashed 0 optional | Most adjustable of all | 3.8 MB; looks like a Google app; no arrow glyphs |
| 9 | [Radio Canada](https://github.com/cbcrc/radiocanadafonts) | Always | 300 to 700, width 75 to 100 | 445 | 84 | 12.2 | Good / width only | Warm, sturdy, broadcaster's face | No arrow glyphs |
| 10 | [TikTok Sans](https://github.com/tiktok/TikTokSans) | With `tnum` | 300 to 900, width 75 to 150 | 744 | 86 | 13.5 | Poor / slashed 0 optional | Open and neutral | Name in our licence list invites questions |
| 11 | [Familjen Grotesk](https://github.com/Familjen-Sthlm/Familjen-Grotesk) | Always | 400 to 700, one width | 88 | 87 | 14.0 | Good / slashed 0 optional | Strong character, tiny file | Round "a" is easily read as "o" at a glance |
| 12 | [Atkinson Hyperlegible Next](https://github.com/googlefonts/atkinson-hyperlegible-next) | With `tnum` | 200 to 800, one width | 112 | 95 | 12.3 | Best here / always slashed | Built for low vision | The slash cannot be turned off, so "400 ft" looks busy |
| 13 | [Hanken Grotesk](https://github.com/marcologous/hanken-grotesk) | Always | 100 to 900, one width | 130 | 80 | 12.1 | Weak / width only | Neutral, tidy | Reads as a generic app |
| 14 | [Fira Sans Condensed](https://github.com/googlefonts/FiraGFVersion) | With `tnum` | 100 to 900, static files | 478 each | 73 | 11.4 | Good / slashed 0 optional | Humanist and narrow | Several large files; dated |

## Considered and rejected

| Family | Tabular | Sep | Why not |
|---|---|---|---|
| Barlow, Semi Condensed, Condensed | With `tnum` | 7.5 / 6.8 / 6.1 | Closed 6, 8 and 9. California road-sign story is good, digits are not. Asap at its narrowest still scores 11.5 |
| Mona Sans, Hubot Sans | With `tnum` | 8.0 / 6.7 | Same closed digits; tabular zero is slashed or barred; reserved names |
| Archivo | With `tnum` | 8.6 | Closed digits |
| Instrument Sans, Schibsted Grotesk, Special Gothic, Funnel Display, Stack Sans Headline | With `tnum` or always | 9.3 to 10.4 | Attractive editorial faces, tight apertures |
| Geist, Roboto Flex, Public Sans | Yes | 10.2 to 10.7 | Good quality, but the default look we are leaving |
| Zalando Sans | With `tnum` | 10.8 | Slashed tabular zero; `tnum` also widens the space character |
| Sofia Sans (three widths) | With `tnum` | 8.3 to 10.2 | "Condensed" keeps wide digits, so it saves little |
| Saira, Oxanium | Yes | 11.5 / 11.2 | Digits are fine; squared letters are the style that lost, and look tactical |
| Science Gothic | With `tnum` | 17.5 | Highest score only because it is very wide and heavy; 2.7 MB |
| Pathway Extreme | With `tnum` | 8.8 | Light and closed at small sizes |
| Rajdhani, Chakra Petch | **No** | 9.8 / not scored | Not tabular, squared, gaming and military feel |
| Big Shoulders, Smooch Sans | **No** | not scored | Not tabular, far too narrow |
| Lexend, DM Sans, Inclusive Sans, Momo Trust Sans | **No** | not scored | No tabular figures, so a changing speed would jitter |
| Red Hat Display, National Park, Radio Canada Big, Commissioner | **Fails when measured** | 9.9 to 12.0 | Digits differ in width at the weights we need |
| Martian Mono, Sometype Mono, B612 Mono | Always | not scored | Monospace everywhere is what makes today's app look basic |
| Inter, Manrope, Space Grotesk | not tested | not scored | Overused, excluded by the brief |

## Why the winners work

**B612**
- *Mechanism:* the designers set out to push letter shapes as far apart as possible while keeping each letter's basic structure ([project README](https://github.com/polarsys/b612)) [V]. The measurement supports this but does not single it out: B612 is in the leading group, level with Overpass and Asap and slightly behind SUSE [C]. It ranks first because it adds the cockpit origin, a look of its own, and fixed widths.
- *Transfers:* speed, distance, alert name, status words.
- *Does not transfer:* long text. Its spacing is loose and it has no medium weight.
- *Claims:* "designed for Airbus cockpit screens" is supported. Which aircraft use it is not, so do not say. Do not imply Airbus endorses the app.
- *Trap:* **do not link to b612-font.com.** The old project address now serves a page about betting sites [V]. Credit the GitHub repository.

**Asap**
- *Mechanism:* every weight has the same character width. "Plate camera" measured 583 px at 400, 500, 600, 700 and 900 [C]. Overpass grew from 588 to 636, Encode Sans from 566 to 649.
- *Transfers:* an alert can go from regular to bold without moving anything beside it, and nothing re-wraps. B612 behaves the same way to within 2 px.
- *Does not transfer:* on its own it is pleasant rather than memorable.

## Products and guidance worth copying

| Reference | Why it works | Take | Leave |
|---|---|---|---|
| [Rivian by Pentagram](https://www.pentagram.com/work/rivian) [V] | Opened up the counters, and made an equal-width version just for the speedometer so digits change without pulling the eye | Equal-width digits; no digit animation | A custom typeface |
| [ustwo car cluster](https://ustwo.com/blog/ustwo-reimagines-the-in-car-cluster/) [V] | Size shows what matters now: speed leads when moving, range when parked. Units fade back | Small, quiet "mph"; alert replaces speed as the largest item | Layout that changes shape all the time |
| TCAS traffic display, [FAA booklet](https://skybrary.aero/sites/default/files/bookshelf/3340.pdf) [V] | Shape, fill and colour change together: hollow diamond, solid diamond, amber circle, red square. Readable without colour | The same ladder for our alert levels | Its red "act now" meaning; we inform, we do not command |
| [Google Sans Flex](https://design.google/library/google-sans-flex-font) [V] | Letter shapes adjust to size | Set display and small text separately | Expressive axes on a driving screen |

## Icons

Counts are from the repositories on 22 Dec 2026 [V].

| Set | Licence | Icons | Patrol car | Plate camera | Helicopter | Filled | Verdict |
|---|---|---|---|---|---|---|---|
| [Material Symbols](https://developers.google.com/fonts/docs/material_symbols) | Apache 2.0 | 4,279 | No, badge only | `speed_camera` | Yes | All | **Use for controls.** Ready as Android vectors |
| [Phosphor](https://github.com/phosphor-icons/core) | MIT | 1,512 in 6 weights | **Yes** | `security-camera` | **No** | All | Best-drawn set; the gap rules it out alone |
| [Tabler](https://github.com/tabler/tabler-icons) | MIT | 5,654 outline, 1,373 filled | No | `device-cctv` | Yes | Some | Thin lines vanish when blurred |
| [Lucide](https://github.com/lucide-icons/lucide) | ISC, some parts from Feather | 2,209 | No, `siren` only | `cctv` | Yes | None | Outline only; wrong for a glance |

**Today's library must go anyway.** Google says `material-icons-extended`, which the app uses, is no longer maintained or recommended and slows builds ([Compose icon page](https://developer.android.com/develop/ui/compose/graphics/images/material)) [V]. Download only the Material Symbols we use as vector files.

**Why draw our own for alerts**
- Mixing sets shows. Each has its own corners, line weight and slant.
- A plate camera is our most specific idea and every set offers only a security camera. Camera plus plate says it at once.
- The stock choice for police is a badge or shield. That looks like an official police app, which is wrong for Google Play.
- About ten drawings is a small job, and it is the cheapest way to look like nobody else.

**Drawing rules**
- 48-unit grid, solid shapes, one idea each. Nothing thinner than 4.5 units, no gap under 3 units.
- Must be recognisable at 24 dp with a blur of about 1.5 dp.
- No badge, star, shield, crosshair, weapon or siren.
- The outer shape carries the level (diamond, circle, square). The glyph carries the category. Colour only repeats it.
- Always next to a word while driving. Icon-only controls need a TalkBack label.
- Glyphs needed: patrol car, plate camera, aircraft, crowd report, radio signal, own watch-list item, muted, all clear.

**First sketches** (48 x 48, `fill-rule` even-odd, shown on the specimen sheet; ours, so no licence needed). Starting points, not finals:

```text
car   M13 11h9v-4h-7.5a1.5 1.5 0 0 0-1.5 1.5zM26 11h9V8.5A1.5 1.5 0 0 0 33.5 7H26zM14.5 14h19a4 4 0 0 1 3.8 2.7L40 24.5a5 5 0 0 1 3 4.6V38a3 3 0 0 1-3 3h-4a3 3 0 0 1-3-3v-1H15v1a3 3 0 0 1-3 3H8a3 3 0 0 1-3-3v-8.9a5 5 0 0 1 3-4.6l2.7-7.8A4 4 0 0 1 14.5 14zM15.2 18l-2.1 6h21.8l-2.1-6zM9.5 28.5v4h6.5v-1.5a2.5 2.5 0 0 0-2.5-2.5zM38.5 28.5h-4a2.5 2.5 0 0 0-2.5 2.5v1.5h6.5z
cam   M6 9.5A2.5 2.5 0 0 1 9.3 7.1L33 14.2a3 3 0 0 1 2 3.9l-2 5.7a3 3 0 0 1-3.7 1.9l-11.3-3.4V28h-4v-7.1l-6.1-1.8A2.7 2.7 0 0 1 6 16.5zM36.8 17.5l5.2 1.6a1.5 1.5 0 0 1 1 1.9l-1.4 4a1.5 1.5 0 0 1-1.9 1l-4.9-1.5zM9 31h30a3 3 0 0 1 3 3v7a3 3 0 0 1-3 3H9a3 3 0 0 1-3-3v-7a3 3 0 0 1 3-3zM11.5 35.5v4h6v-4zM21 35.5v4h6v-4zM30.5 35.5v4h6v-4z
air   M6 8h32v4H24v4h3c8 0 14 6 15 13.5a3 3 0 0 1-3 3.5H22a6 6 0 0 1-5.3-3.2L13.5 24 7 22.8A2.5 2.5 0 0 1 5 20.3V14.5h4l2.5 4.5 8.5-1.8V12H6zM29 20v8h8.5c-1-4.3-4.3-7.5-8.5-8zM16 37h22a3.5 3.5 0 0 0 3.5-3h3a6.5 6.5 0 0 1-6.5 7H16z
crowd M24 4c9.4 0 17 7.3 17 16.4C41 32 29.5 40.6 25.8 43.9a2.7 2.7 0 0 1-3.6 0C18.5 40.6 7 32 7 20.4 7 11.3 14.6 4 24 4zM24 11a5 5 0 1 0 0 10 5 5 0 0 0 0-10zM14.5 29.5a24 24 0 0 0 1.6 1.9h15.8a24 24 0 0 0 1.6-1.9C32.5 26 28.8 24 24 24s-8.5 2-9.5 5.5z
```

## Shipping them

**Licence duties** ([OFL FAQ](https://openfontlicense.org/ofl-faq/)) [V]
- The app stays under its own licence. Include each font's copyright line and the OFL text, best shown on the licences screen.
- Cutting unused glyphs or axes counts as changing the font. A font with a reserved name must then be renamed. B612, Asap and Overpass list no reserved name in Google's copy; Encode Sans, IBM Plex, Lexend, Mona, Hubot and Zalando do.
- Simplest: bundle the files unchanged from [google/fonts](https://github.com/google/fonts/tree/main/ofl).
- B612 is offered under EPL, EDL or OFL [V]. Use it under OFL, which settles the conflict between sources.
- Material Symbols needs the Apache 2.0 notice.

**Compose**
- Variable fonts need Android 8 or later ([Compose fonts](https://developer.android.com/develop/ui/compose/text/fonts)) [V]. The app starts at Android 10, so no fallback is needed.
- They cannot come from downloadable fonts [V]. Bundle in `res/font`, which also works offline.
- Declare one `Font(...)` entry per weight, all pointing at the Asap file, each with its own `FontVariation.Settings`. Without that, Compose may fake the bold [M].
- B612 and Asap digits are equal width by default. Overpass needs `fontFeatureSettings = "tnum"`, on the digits only.
- Equal-width digits keep the speed's box the same size each second, so neighbours need no new layout. Reserve room for three digits.
- Android Auto screens use the car's own font [M]. Check the home-screen widget separately.

**Suggested roles** (sizes to be tuned on the phone)

| Role | Face | Size |
|---|---|---|
| Speed | B612 Bold | 96 sp or more, sized to its box so font scale 2.0 cannot clip it |
| Alert name, distance | B612 Bold | 32 sp or more |
| Unit, direction, second alert | Asap 500 | 24 sp or more while driving |
| Titles | Asap 600 | 20 to 24 sp |
| Settings and history text | Asap 400 / 500 | 16 sp |
| Narrow landscape labels | Asap 500 at 85% width | 24 sp or more, never the alert name |

## Not settled

- No test on a real phone at arm's length, in sun or at night. B612 Bold against Asap 600 at night is the one to check first.
- ISO 15008 was not opened (paid). Its size levels are from memory, and the 2017 edition changed that clause.
- The 2016 and 2017 AgeLab papers on polarity could not be opened. The polarity row rests on AgeLab's 2018 paper.
- Trademark status of font names was not checked.
