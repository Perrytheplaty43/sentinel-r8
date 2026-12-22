# Research: safety, legibility and accessibility numbers
Scope: turn driver-distraction and legibility evidence into numbers for a phone on a dash mount, 60 cm from the eye.

Source labels: **[V]** read on the source page (URLs in section 13). **[S]** seen only in a search extract; page blocked, paywalled or not opened. **[M]** from memory, not checked. **[D]** derived here, arithmetic shown.

## 1. The numbers to design with
`'` = arc minutes. Text sizes are Roboto cap height at 60 cm.

| Item | Floor | Target | Why |
|---|---|---|---|
| Hero number (speed, alert distance) | 56 sp | 72-96 sp portrait, up to 120 sp landscape | 36' to 62' cap height; almost immune to font scale 2.0 |
| Primary words (what the alert is) | 32 sp | 40 sp, weight 600 | 20.7' / 25.9' |
| Secondary (direction, road, status) | 25 sp | 26-28 sp, weight 500 | 16.2' / 16.8-18.1' |
| Tertiary (never needed while moving) | 19 sp | 20 sp | 12.3' / 12.9' |
| Below 19 sp on a driving screen | not allowed | delete the item instead | under the 12' absolute minimum |
| Alert symbol | 66 dp | 96 dp | 1 degree / 86' |
| Other driving icons | 38 dp | 44-48 dp | 34' / 41' |
| Icon and gauge strokes, and gaps | 2.5 dp | 3-4 dp; 5-6 dp in a 96 dp symbol | 2' detail = 20/40 vision |
| Driving touch target | **64 dp** | 76 dp, 24 dp apart | Euro NCAP 10 mm = 63 dp |
| Alert text contrast | 7:1 | 13:1 or more | AAA, and still readable in direct sun |
| Secondary text contrast | 7:1 | 8:1 or more | 7:1 is what keeps 3:1 in daylight |
| Tertiary text contrast | 4.5:1 | 7:1 | AA |
| Information in one alert | - | 3 items: what, where, how far | about 1 s of reading |
| Alert pulse | 0.8-2 Hz | 1 Hz, 3 cycles, then steady | FAA blink range, WCAG flash limit |
| Motion with no alert | - | **zero frames** | Google car rule SA-1, battery |
| Tap feedback | 250 ms | 100 ms or less | NHTSA best practice |

## 2. The size arithmetic
Geometry [D]:
- 1 arc minute at 600 mm = 600 x tan(1/60 deg) = **0.1745 mm**
- 1 dp = 25.4 / 160 = **0.159 mm**, so 1 dp = **0.91'** at 60 cm
- Check: a 6.3 in, 422 ppi phone [S] at density 2.625 [M] gives 1 dp = 0.158 mm, 0.5% off
- Cap height / em: Roboto 0.711, Inter 0.728, B612 0.750, Barlow 0.700 [V, Capsize metrics]
- `sp = arcmin x 0.1745 / 0.159 / capRatio`

| Target | Cap height | Roboto | Inter | B612 | Meaning |
|---|---|---|---|---|---|
| 12' | 2.09 mm | 18.6 sp | 18.1 | 17.6 | ISO 15008 minimum, only where speed and accuracy matter little [S] |
| 16' | 2.79 mm | 24.7 sp | 24.2 | 23.5 | ISO acceptable [S] |
| 20' | 3.49 mm | 30.9 sp | 30.2 | 29.3 | ISO recommended [V via Dobres 2016, S] |
| 25' | 4.36 mm | 38.7 sp | 37.8 | 36.6 | Best size for older drivers at night, Imbeau 1987 [V] |

Cross-check: Google's car guidance lands in the same place from another direction: 24 dp secondary, 32 dp primary [V]. For another mount distance, multiply by distance / 60: 20' is 25.8 sp at 50 cm, 36.1 at 70 cm, 41.2 at 80 cm. 40 sp still gives 19.4' at 80 cm, which is why the target is 40 and not 32.

**Where the app is today** [D, sizes read from the HUD and theme code]:

| Current style | Size | At 60 cm | Verdict |
|---|---|---|---|
| Smallest labels / pills / small telemetry | 8 / 10 / 11 sp | 5.2' / 6.5' / 7.1' | Imbeau: 7' "should never be used" |
| Telemetry | 13 sp | 8.4' | under the 12' minimum |
| Alert banner title | 20 sp, 16 sp in landscape | 12.9', 10.4' | tertiary size used for the most important words |
| Speed, compact | 26 sp | 16.8' | acceptable |
| Speed readout | 44 sp | 28.5' | good |

- **Only the speed number reaches the ISO "acceptable" size today.** This is the strongest argument for the redesign
- **Icons** [D]: 34' = 37.4 dp, 41' = 45.1 dp, 86' = 94.6 dp. These are NHTSA's figures for non-urgent minimum, time-critical minimum and optimum [S]. FAA asks for alerts of at least 1 degree (66 dp) and time-critical warnings of 2 square degrees (about 93 x 93 dp) [V]. Google's car icons are 44 / 36 / 24 dp [V].
- **Strokes** [D]: 20/40 vision, a common licence limit [M], resolves 2'. 2 x 0.1745 / 0.159 = 2.2 dp, rounded up to 2.5 dp. A 1 dp border is 0.9', so it cannot carry meaning. Use space or a filled shape.
- **Parked screens** (settings, logs, map detail) are read at about 35 cm: 14 sp = 15.5', 16 sp = 17.7'. Normal Material sizes are fine there. Keep two separate type scales.

## 3. Glance budget
**NHTSA Phase 1** passes a task only if each of these holds for at least 21 of 24 test drivers [V]: mean glance away from the road 2.0 s or less; no more than 15% of glances over 2.0 s; total eyes-off-road time 12.0 s or less.

Its other rules that apply here ("driving" means above 5 mph) [V]:
- No automatically scrolling text at all, so no marquee for long names. No typing, video, photos, web or message text
- Maps are allowed; satellite, photo-real and 3D detail are not recommended
- One-handed and interruptible. Moving content that is not safety information can be dimmed or blanked
- Show current status and any malfunction that affects safety. Display centre at most about 30 degrees below eye level

Phase 2 (2016, phones) is a **proposal**; no final version was found. It says an app made mainly for driving that meets Phase 1 counts as always being in "driver mode" [V]. That is the right frame for this HUD.

What 2 s means [D]: 70 mph = 31.3 m/s, so 1 s = 31 m and 2 s = 63 m. In novice drivers a longest glance over 2 s went with 3.8 times the crash or near-crash odds [V, abstract].

**Reading budget** [D]: real radio-tuning glances average 0.9-1.4 s [V], so design for 1.0 s. Take off about 0.3 s for the eye to move and refocus [M]; 0.7 s at 0.25 s per fixation [M] leaves **2-3 fixations**. So:
- An alert shows 3 things, always in the same order and place: what, where, how far
- The calm state shows 2 things: speed, and that the app is listening
- Everything else goes behind a tap, or to parked screens

Text length [D]: 379 dp usable portrait width, average letter 0.445 em. 40 sp fits 21 characters, 26 sp fits 32. Headlines: 18 characters a line, 2 lines at most, never cut with an ellipsis. Google's 120-character ceiling [V] is far too long for an alert.

## 4. Typeface
| Finding | Numbers | Use |
|---|---|---|
| Humanist beats square grotesque (Dobres 2016) [V] | light-on-dark: 112.7 vs 124.0 ms at 4 mm | Choose open, humanist forms |
| Shrinking hurts square faces far more [V] | 4 to 3 mm (20' to 15'): humanist +26%, square +62% | Square "tech" fonts fail exactly where text is small |
| In a simulator, men's glance time fell 10.6% with the humanist face; little or no effect for women [V, abstract] | error rate 3.1% lower for both | Real but modest |
| Phone field test: Frutiger 86.6% vs Eurostile 86.1% correct, no clear difference [V] | 151 people | Do not oversell the font. Size and contrast matter more |
| Reading threshold rises with age [V] | 70 ms at 20, 126 ms at 65 | Design for 65 |
| Light weights are fine only if rendered well [V, abstract] | - | Use 500-600; skip hairline and Black |

- **Avoid** for words: wide square faces (Eurostile, Orbitron, Michroma types) and monospace. They look "cockpit"; the square faces are measurably worse when small, monospace wastes width [M].
- **B612** was commissioned by Airbus with ENAC for cockpit screens and is on Google Fonts under the OFL [S]. Tall caps (0.750) mean 20' at 29 sp. It is wide, has two weights only, and looks technical. A good candidate for numerals; test it for headlines.
- **Numerals**: tabular figures so the number does not jitter each second. Check 1/7, 3/8, 5/6 and 0/O at 26 sp.
- **Case**: FAA accepts all caps for short labels and prefers mixed case for messages; avoid abbreviations [V]. "Plate camera", not "FIXED ALPR".
- **On maps**: blur plus a translucent scrim keeps glance text readable best [V, abstract].

## 5. Contrast in sunlight
ISO 15008 minimum contrast: night 5:1, twilight 3:1, day 3:1, direct sun 2:1, tested at 45,000 lux [S].

Method [D]: the screen reflects light onto every pixel, `Lr = lux x R / pi`.
- R = 4.5%, a good OLED phone measured by DisplayMate [S], treated as diffuse; a mirror reflection of the sun is worse
- Panel at 1,000 nits (assumed for a hot phone) and 2,000 nits (rated HDR brightness [S])
- `effective = (Y x peak + Lr) / Lr` on black. Example, white at 45,000 lux: Lr = 645; (1000 + 645) / 645 = 2.6

| Color on black | WCAG | 10k lux @1000 | 45k lux @1000 | 45k lux @2000 |
|---|---|---|---|---|
| White | 21.0 | 8.0 | 2.6 | 4.1 |
| Text secondary #D1D5DB | 14.3 | 5.6 | 2.0 | 3.1 |
| Amber #FFB020 | 11.5 | 4.7 | 1.8 | 2.6 |
| Cyan #00E5FF | 13.7 | 5.4 | 2.0 | 3.0 |
| Text muted #9CA3AF | 8.3 | 3.5 | 1.6 | 2.1 |
| **Crimson #FF2A3B** | 5.6 | 2.6 | **1.4** | **1.7** |
| **Blue #3B82F6** | 5.7 | 2.6 | 1.4 | 1.7 |
| Text dim #6B7280 | 4.3 | 2.2 | 1.3 | 1.5 |
| Card #161B22 | 1.2 | 1.1 | **1.0** | 1.0 |
| Border #262D36 | 1.5 | 1.2 | 1.0 | 1.1 |

What follows:
1. **7:1 is the daylight number, not only an accessibility grade.** Holding 3:1 at 10,000 lux and 1,000 nits needs WCAG 6.7:1.
2. **Direct sun needs near-white.** Holding 2:1 at 45,000 lux and 1,000 nits needs WCAG 13.9:1. Critical text is white on black, or black on a light fill.
3. **Saturated red and blue disappear in sun.** Red never carries the words or the only signal.
4. **Dark-grey cards and borders vanish outdoors.** Grouping must survive on spacing, size and alignment alone.
5. White on crimson (used on the current Stop button) is 3.7:1 and fails AA for normal text.

- **WCAG "large text" does not transfer.** One CSS px is 1.28' at desktop distance; 1 sp is 0.91' at 60 cm. WCAG's 24 px becomes **34 sp**, and 18.66 px bold becomes **26 sp bold**. Below that, use the normal-text ratios.
- **APCA** as a second check: body text Lc 75 minimum, 90 preferred; other content text 60; large text 45 [V]. On black: secondary 81, amber 69, muted 52, crimson 39, dim 28 [D]. Crimson and dim fail for text; muted fails for small text.

**Dark or light?**
- In near-dark, light-on-dark text was the hardest to read; in daylight-level light, polarity made no significant difference (Dobres 2017) [V, abstract and NN/g review]. In dim light the cost was 119 vs 85 ms per word (Dobres 2016) [V]
- Android Auto uses a black background day and night [V]
- At full brightness, dark mode saved 39-47% of power, but only 3-9% at 30-50% brightness [S, Purdue]

Conclusion: dark-first is right for glare, cabin fit and battery, but it costs legibility. Pay for it with size. **Exception: make the alert a filled light plate with black text.** That gives the easier polarity at the moment it matters, and a big bright shape in sun.

## 6. Night
- Rural road surface under headlamps: 0.03-0.17 cd/m2. Older car clusters measured: 0.5-3.4 [V, Imbeau]. A display maker's customer studies suggest 150 cd/m2 as the night maximum [S]
- **Red light does not protect night vision here.** The gain is very small and headlights cancel it; hue had negligible effect on reading or driving, while character size had a marked one [V, Imbeau]
- Bluer light is rated more glaring [V, UMTRI abstract]. Small cyan marks are fine; large cyan or blue fills are not
- Light at the eye [D] (phone 0.0096 m2, 0.6 m away, white at 100 cd/m2): full white screen 2.7 lux, full-screen amber flood 1.6, amber plate of 379 x 180 dp 0.29, black HUD 5% lit 0.13. So **plate, not flood**: a full-screen flash gives 5.6 times the glare and says nothing more

**Problem in the current night mode.** It multiplies the whole screen by an amber tint (#9C6A34) [D]:
- Primary text falls from 19.1:1 to 4.2:1, muted text from 8.3 to 2.3, blue from 5.7 to 1.6: below AA
- White-to-amber separation (OKLab x100) falls from 22.8 to **6.5**: all text turns amber, so an amber alert no longer stands out
- Fix: a separate night color set. Warm white text at 7:1 or more, same hue meanings, smaller bright areas, no large cyan. If a multiply must stay, a mild one such as #C8B8A0 keeps white at 10.0:1 and amber at 7.2:1

## 7. Color meaning and color blindness
**The aviation rule** (14 CFR 25.1322) [V]: **warning** = aware now *and act now* = red. **Caution** = aware now, act later = amber or yellow. **Advisory** = be aware = any color except red or green. It also limits red, amber and yellow to alerts, asks for two senses for warnings and cautions, and requires removing an alert when its condition ends.

Applied here (recommendation): no detection in this app demands an immediate manoeuvre, so by this rule **every detection is a caution or an advisory. None is red.** Three separate reasons agree: red has the wrong meaning, it fails in sunlight, and it makes the app look like an alarm. Amber means "attention now"; white or cyan means "for your information". Keep red, if used at all, for "the app is not listening".

FAA display colors [V, AC 25-11B]:
- Six colors at most for coding, and always a second cue (shape, size or position)
- White for scales and data, green for normal or engaged, cyan for selected, amber for caution, light grey for units
- Avoid: red on black, blue on black, saturated red with green or blue. Magenta on black only for minor items
- No meaning carried by shades of one color

**Color blindness**: about 1 in 12 men [V, NEI]. Simulated separation, OKLab x100, full deficiency [D]; my rule of thumb is 10 or more to tell apart:

| Palette | Worst pair, red-blind | Worst pair, green-blind |
|---|---|---|
| Current accents | purple / magenta 2.9 | **blue / purple 0.9** |
| Candidate: white #F2F5F7, amber #FFC24A, cyan #5CC8F2, grey #9AA7B2 | cyan / grey 10.9 | cyan / grey 9.1 |
| Candidate plus green #4CC38A and red #FF6B5E | amber / green 9.7 | green / red 6.1 |

So: seven category hues become **zero**. Category = symbol shape + word. Color = urgency only. The four-color candidate holds up best; never separate cyan from grey by color alone (9.1), and do not add both green and red. Contrast on black: white 19.2, amber 13.1, cyan 11.0, grey 8.5.

## 8. Motion and refresh
Sources: Google car apps must not show animated elements or auto-scrolling text (SA-1, ST-1) [V]. FAA: blink at 0.8-4 Hz, sparingly, and allow cancelling after about 10 s [V]. WCAG 2.3.1: no more than 3 flashes in any second [V].

| Moment | Rule |
|---|---|
| Calm, scanning (about 95% of the time) | No animation. One redraw a second at most, only if a value changed |
| Alert arrives | Text fully readable on the first frame. Plate may fade in 150 ms or less; no slide, no bounce |
| Alert pulse | 1 Hz, 3 cycles (3 s), brightness only, never below 60%, then steady |
| Two alerts; distance changes | One pulse at a time; swap the digits, no rolling counters |
| Alert ends | Fade 300 ms or less |
| Reduced motion | No pulse. The plate, symbol and size do the work |

Today the radar sweep (one turn per 3.2 s) and the "armed" pulse run the whole time the app scans, unless reduced motion is on. That is up to 60 frames a second for no information, against 1 needed [D]. Removing them is a safety gain and a battery gain. Show "listening" with a steady word and symbol; if scanning stops, the display must visibly change.

## 9. Touch
| Source | Size | In dp |
|---|---|---|
| WCAG 2.5.8 AA | 24 CSS px | 24 |
| Project brief | 8.9 mm | 56 |
| **Euro NCAP 2026** | 10 x 10 mm, 4 mm apart [V] | **63, 25 apart** |
| Google cars | 12.1 mm, at least 23 dp apart [V] | 76 |

- The 56 dp in the brief falls just short of the 2026 car-safety criterion. Use 64 dp as the floor and 76 dp for mute and stop. Euro NCAP relaxes the gap when targets are larger than the minimum.
- Current HUD buttons are 48 dp high (7.6 mm), the small ones 44-56 dp wide, 6 dp apart: too small on all counts.
- At most 3 controls on the driving screen: 3 x 76 + 2 x 24 = 276 dp, which fits 379 dp.

## 10. Font scale, TalkBack, haptics
**Font scale 2.0 is not linear** (Android 14+, values from the platform source [V], interpolated [D]):

| sp | 19 | 26 | 32 | 40 | 56 | 72 | 96 |
|---|---|---|---|---|---|---|---|
| dp at 2.0 | 32.0 | 36.7 | 39.8 | 46.9 | 61.0 | 75.2 | 96.5 |
| growth | +68% | +41% | +24% | +17% | +9% | +4% | +1% |

- Big type barely grows, so a large-type HUD passes 2.0 almost for free. Small type breaks layouts.
- Hierarchy flattens: 72 against 26 goes from 2.8x to 2.0x. Back it up with weight, position and color.
- No fixed-height text containers. At 2.0, 40 sp fits 18 characters a line and 26 sp fits 23.
- **TalkBack**: announce the alert headline once as a short sentence. Do not put a live region on a distance or speed that changes every second. The app already speaks alerts, so check the two voices do not overlap. The main text is a "polite" live region today; test whether alerts need "assertive".
- **Haptics** (reference only; sounds and vibration are not being changed): Android advises short clear effects over long buzzy ones, strength matched to importance, and a key click of 10-20 ms [V]. On a dash mount vibration is barely felt [M], so the visual design must never rely on it.

## 11. References: why they work, what transfers
| Reference | Why it works | Take | Leave |
|---|---|---|---|
| **Android Auto** [V] | Black, greys, one accent. Hierarchy by white at 88 / 72 / 56% and by size, so color stays free for meaning | Black base, one accent, few text levels, 76 dp targets | Generic look; grey elevation steps that vanish in sun |
| **FAA glass-cockpit colors** [V] | One color, one meaning, everywhere. Trained eyes search by color, then confirm by shape | White data, amber only for caution, fixed positions, boxed current value, a tape with a fixed pointer | Magenta and green on black, small text [M], jargon, dense pages built for trained crews |
| **25.1322 alert levels** [V] | Ranks by how soon you must act, not by type of threat | Amber / white levels, one alert on top, remove when over | Red warnings |
| **Airbus "dark cockpit"** [S] | Normal means unlit, so any light is news. Attention comes from contrast with quiet | The calm state is nearly empty; the alert is the only bright shape | Fully dark: a silent failure looks like "all clear". Keep one steady "listening" sign |
| **Frutiger / B612** [V / S] | Open shapes stay distinct when small, dim or blurred | Humanist letterforms, distinct numerals | Expecting the font to fix 10 sp text |
| **SAE J2400** (collision warning) [S, abstract only] | Alerts near the road view were seen 120-160 ms sooner than in the instrument panel | Advise a high mount, near the line of sight | It is for collision warnings; do not copy the urgency |
| **SAE J2802** (blind spot) [S, scope only] | A visual sign in a fixed place says "something is there" and only adds to looking | The same modest tone: an aid, not a guarantee | Detailed values are paywalled, not checked |

Aviation is a good fit through its **discipline** (quiet, one meaning per color, fixed places). Its **costume** (bezels, tiny green type, crosshairs) breaks the size rules and reads as military.

## 12. Acceptance checks for the redesign
1. No text under 19 sp on a driving screen; nothing needed while moving under 25 sp.
2. Alert headline 32 sp or more, symbol 66 dp or more, at most 3 items.
3. Day set: alert text 13:1 or more; everything else needed while moving 7:1 or more.
4. Set the screen to greyscale: urgency and category are still clear.
5. Delete all borders and card fills: grouping is still clear.
6. Zero animation frames over 60 s of calm scanning, apart from the 1 Hz update.
7. Alert readable on its first frame; pulse 1 Hz, 3 cycles, none with reduced motion.
8. Driving targets 64 dp or more. No marquee, no ellipsis on alert text.
9. Night set: text 7:1 or more, amber still separate from white, no full-screen flood.
10. Font scale 2.0, portrait and landscape: nothing clipped.
11. Blur test: at 60 cm, one look of 1 s, a new person can say what, where and how far.

## 13. Limits and sources
Limits: ISO 15008 and the SAE standards are paywalled, so their values come from papers and extracts. NHTSA's 2016 design guidance (DOT HS 812 360) refused access; its icon figures are from an extract. The sunlight model is simplified, so check on a real phone in real sun. No study was found that tests dark and light phone screens on a mount in direct sun.

Read [V]:
- NHTSA: Phase 1 https://www.govinfo.gov/content/pkg/FR-2013-04-26/html/2013-09883.htm ; Phase 2 proposal https://www.govinfo.gov/content/pkg/FR-2016-12-05/html/2016-29051.htm
- Google cars: https://developers.google.com/cars/design/design-foundations/visual-principles ; sizing https://developers.google.com/cars/design/android-auto/design-system/sizing ; color https://developers.google.com/cars/design/android-auto/design-system/color ; quality rules https://developer.android.com/docs/quality-guidelines/car-app-quality
- Euro NCAP Driver Engagement v1.2: https://cdn.euroncap.com/cars/assets/Euro_NCAP_Protocol_Safe_Driving_Driver_Engagement_v1_2_ebce03a443.pdf
- FAA: https://www.faa.gov/documentLibrary/media/Advisory_Circular/AC_25-11B.pdf ; https://www.faa.gov/documentLibrary/media/Advisory_Circular/AC_25.1322-1.pdf ; rule text https://www.faa.gov/sites/faa.gov/files/2022-11/25.1322.pdf
- Type: Dobres 2016 https://doi.org/10.1080/00140139.2015.1137637 ; phone test https://agelab.mit.edu/static/uploads/typetester-case-study.pdf ; abstracts only: Reimer 2014 https://doi.org/10.1080/00140139.2014.940000 , weight https://doi.org/10.1145/3003715.3005454 , text over images https://doi.org/10.1080/00140139.2020.1758348
- Dark mode: Dobres 2017 (abstract) https://doi.org/10.1016/j.apergo.2016.11.001 ; https://www.nngroup.com/articles/dark-mode/
- Night: Imbeau 1987 https://vtechworks.lib.vt.edu/server/api/core/bitstreams/1f595b2a-0148-4796-b023-1944c5532fc0/content ; UMTRI 2001 (abstract) https://deepblue.lib.umich.edu/bitstreams/233b54f7-6634-498d-94a4-a74d084cebab/download
- Novice driver glances (abstract): https://doi.org/10.1016/j.jadohealth.2013.11.021
- WCAG: https://www.w3.org/WAI/WCAG22/Understanding/contrast-enhanced.html ; https://www.w3.org/WAI/WCAG22/Understanding/three-flashes-or-below-threshold.html ; APCA https://a11yreadtech.github.io/ARC/tests/bronze-simple-mode
- Android: https://developer.android.com/develop/ui/views/haptics/haptics-principles ; AOSP `FontScaleConverterFactory` ; NEI https://www.nei.nih.gov/learn-about-eye-health/eye-conditions-and-diseases/color-blindness

Extracts only [S]:
- ISO 15008:2017 https://www.iso.org/standard/62784.html ; night luminance https://doi.org/10.1002/j.2637-496x.2016.tb00902.x ; NHTSA icon sizes https://www.nhtsa.gov/sites/nhtsa.gov/files/documents/13494_812555_l2l3automationhfguidance.pdf
- SAE: https://saemobilus.sae.org/content/2009-01-0547 , https://saemobilus.sae.org/content/J2802_202110 ; screen reflectance https://www.macrumors.com/2017/11/06/displaymate-iphone-x-display/ ; phone specs: https://store.google.com/us/product/pixel_10a_specs
- OLED power: https://engineering.purdue.edu/ECE/News/2021/dark-mode-may-not-save-your-phones-battery-life-as-much-as-you-think-but-there-are-a-few-silver-linings ; B612 https://fonts.google.com/specimen/B612+Mono/about ; Airbus dark cockpit: training deck, ICAO regional seminar 2017 (host unreachable)
