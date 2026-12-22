# Research: store perception, competitors, policy (play-perception)

Checked 2026-12-22. **[V]** = seen on the page linked. **[S]** = search-result summary only, page not opened. **[M]** = from memory, unverified. **[J]** = my judgement.

## Bottom line
- Nothing found says Play bans enforcement-awareness apps: Waze, Radarbot, Highway Radar and DeFlock are all listed, rated Everyone [V]. The nearest removal precedent is apps that publish where officers or agents are.
- Today's Harkway look (radar sweep, red blip, shield-star, dBm, red "POLICE" banner) reads closer to "detector / tracker" than the listing text does [J].
- Target look: a **car instrument**, not a sensor console. Aviation glass cockpit supplies the discipline (quiet dark field, one colour per meaning, fixed positions), not military trappings.

```
 TRACKER / TACTICAL                      CALM DRIVER AWARENESS
 +---------------------+                 +---------------------+
 |  (( sweep  o  ))    |                 |  63 mph             |
 |  red blips, rings   |                 |                     |
 |  -60 dBm  matched   |                 |  [^]  Plate camera  |
 |  [POLICE NEARBY]    |                 |       400 ft ahead  |
 |  BLE* WIFI* AIR*    |                 |  Listening  .       |
 +---------------------+                 +---------------------+
   "I am hunting them"                     "Heads up, drive on"
```

## Policy

| Rule / event | What it says | Meaning for us |
|---|---|---|
| Red Dot removal, 2025 [V][heise] | Google: apps must not "reveal the location of vulnerable groups following violent attacks" tied to such apps; also UGC moderation failures and high abuse risk | The risk is officer location, not camera awareness. Never draw officers, personal gear or a live "where they are" view. Crowd data is UGC: keep it optional, off, third-party |
| Apple removed ICEBlock and similar, 2025 [S][tc] | Cited law-enforcement safety information | Store sentiment toward "track the officers" apps is hostile |
| Play: misleading claims / metadata [V][dpp] | Listing (title, icon, screenshots, description) must show real functionality | New UI means new screenshots. No invented states, no range or accuracy the app lacks |
| Play: impersonation [V][dpp] | No implied affiliation | No badge, shield-star, light bar, agency blue-red, seal |
| Play: illegal activities [V][dpp] | No facilitating or promoting them | Never frame as ticket or checkpoint evasion, or "speed freely" |
| Play: foreground service [V][dpp] | Only user-facing, only as long as needed | Visible "scanning on" state plus stop control is good evidence |
| Play: background location [V][dpp] | Minimum scope, user benefit | First-run disclosure screens must look plain and official-neutral, never dramatic |
| Location declaration, enforced 2027-01-27 [V title only][loc] | Precise-location compliance steps; requirements not retrieved | Not a design item. **Lead: check Play Console** |
| Apple 1.4.4 [V][apple] (not our store) | DUI checkpoints only if police-published; never encourage speed | Good self-imposed bar |

Waze precedent: in 2015 sheriffs asked Google to drop police reports ("police stalker"); Google defended it as making drivers more careful [S][fox][npr]. NYPD later demanded removal over DUI checkpoints [S][nypd]. The winning argument was **driver behaviour**, so copy should end in what the driver does ("ease off, eyes ahead"), not in what was found [J].

Not verified: how Play reviewers judge radio-scanning for police equipment specifically. No guidance or case found. The policy page was only partly read.

## Competitors

| App [V store page unless noted] | Look / icon | Why it works / fails | Take | Leave |
|---|---|---|---|---|
| [Waze] 500M+, 4.4 | Friendly face on cyan; light map; one-line captions | Character + daylight palette recasts "police" as a neighbour's heads-up. Police is one item in a list with potholes and crashes | Police as one hazard among several; plain caption per screenshot | Mascot, social game, pop-ups (top review complains of a report pop-up covering the screen while driving) |
| [Radarbot] 50M+, 4.1 | Saturated blue, red dot + emission arcs, "RADAR" in icon; big speed + limit roundels | Road-sign roundel is read instantly. Listing still says "avoid fines"; reviews report a promo banner covering alerts and harsh sounds [S] | Road-sign shapes for limits and cameras; nothing may overlap an alert | Icon text, emission arcs, hype claims |
| [Highway Radar] 100K+, 4.2, Auto & Vehicles | Orange arrow on black; white list of coloured bars; dense map chrome | Icon is the best in class: one shape, one colour, says "direction ahead". A review praises a clean, ad-free UI. Screens are dense: many rings, tiny bottom strip | Single-glyph icon; alert = colour bar + arrow + name + distance | Density, "speed traps" wording, police list rows in store shots |
| [JBV1] 50K+, 4.8 | Black, neon red/orange/green tiles, frequency numbers, range circle | Loved by experts for data completeness; to a stranger it is a weapons console | Persistent fixed slots; direction arrows | Nearly all of the look: this is the "tactical" reference |
| [DeFlock] 100K+, 4.2 | Line-art bird with camera on navy; OSM map full of dots | Illustration + civic-privacy copy reads as advocacy, not evasion. Reviews: clunky in-drive nav | Calm navy, privacy-first wording, "report/notice" verbs | Map saturated with points; activist tone |
| [Scanner Radio] 10M+, 4.8 | Flat orange radio labelled "POLICE" | Survives because it is flat, toy-like, warm, literal (a radio) | Warm flat shapes defuse a charged topic | The word in the icon (we detect, we do not relay public audio) |
| Play search "radar detector police" [V][search] | Neon cyan scopes, map pins with police cars, "AI Police Find" | This shelf is the category to NOT resemble | Stand apart by restraint | Scope, pins, glow, car-with-rings render |
| [Drive Smarter] [V site] | Navy-to-plum gradient, thin type, "safer, smarter drive" | Marketing is calm and benefit-led; users report pairing/map problems [S][rdf] | Lead with safety benefit, device second | Thin hairline type (bad in a car) |
| Flock alert apps [V][flk] | Mostly iOS; "heads up before you pass" framing, heavy disclaimers | Estimate and non-affiliation language builds trust | Say "estimate", show confidence | Disclaimer walls in the driving view |
| Valentine One [M] | Three arrows + bogey count | Fixed spatial mapping, no reading needed | Direction as a large, fixed-position arrow | Enthusiast lamp clutter |

## Harkway listing today [V: repo graphics]
| Seen | Problem | Fix |
|---|---|---|
| Icon: rings, sweep wedge, red dot on black | Reads "radar / target lock"; thin rings vanish at small size; black edge disappears on dark launcher | One solid glyph (road horizon + forward chevron, or sound arcs from a road), no dot, no sweep, lifted navy field |
| HUD radar scope with rotating green sweep | Military metaphor; implies ranging and bearing the radios cannot give; constant motion | Forward road/heading view or a static "listening" state |
| Shield-star on "CROWD" button | Police badge | People or speech-bubble glyph |
| Red filled "POLICE ACTIVITY NEARBY" in mono caps | Loudest words on the screenshot | Sentence case, amber, "Police activity in this area" (wording is the lead's call if it touches alert strings) |
| "-60 dBm", "6/8", "matched TEST", "ADS-B" | Surveillance jargon, unreadable at a glance | Move to a detail view |
| "State Patrol Ces..." aircraft row, "ORBITING" | Looks like tracking a specific unit; truncated | "Police aircraft, 3 mi"; keep it out of the lead screenshot |
| "BLE C", "Plate re..." | Clipped text reads unfinished | Reflow; never ellipsise primary text |
| "Calm until it matters" | Best line in the listing | Keep; make the screenshot look like it |

Listing text is already good (limits stated, officer-carried gear never mapped, "never use it to find, follow or interfere"). Watch: "warning before places where police were seen on several days" and "a patrol car keeps pace with you" sound like tracking; prefer "places with repeat activity" [J].

## Driving design references
| Source | Numbers / rule [V unless marked] | Transfer |
|---|---|---|
| [Android Auto colour] | 4.5:1 min; near-black field, grey elevation, muted added colour, one accent used sparingly; no decorative coloured outlines | Delete the outline-on-everything style and six of seven accents |
| [Cars visual principles] | Primary 32dp, secondary 24dp; targets 76dp; night = light-on-dark; text max 120 chars | Use as ceiling-grade targets (brief's 56dp is the floor). The empty-state paragraph fails the 120-char limit |
| [Car quality] SA-1, ST-1, AD-1 | No animated elements, no scrolling text, no ads | The sweep animation would fail SA-1 in a car app |
| [NHTSA] [S] | Glances 2 s, 12 s total per task (voluntary, OEM) | One alert = shape + 2-4 words + distance |
| [Calm Technology] | Minimum attention; periphery first, centre only when needed | 95% no-alert state is nearly empty: speed + one "listening" mark |

WCAG AAA 7:1 for alert text; pair every hue with shape and word [M].

## Calm vs tracker cues
| Dimension | Reads calm awareness | Reads cop tracker / tactical |
|---|---|---|
| Metaphor | Road ahead, road sign, car instrument, navigator | Radar scope, crosshair, range rings, sonar, HUD reticle |
| Colour | Navy/graphite; white text; amber = caution; red rare | Black + neon green/cyan; red everywhere; police blue+red |
| Type | Humanist sans, sentence case, tabular numerals | All-caps monospace, hex-like codes |
| Shape | Solid, rounded, few borders | Hairline boxes, pills, corner brackets, hazard stripes |
| Motion | Still; one change when an alert arrives | Sweeps, pulses, blinking |
| Data | Distance, direction, confidence in words | dBm, MAC, "matched", "hits", counts of units |
| Subject | The driver's road | The officer, vehicle, unit |
| Verbs | notice, hear, heads-up, ahead, ease off | detect cops, track, hunt, lock, target, evade, beat, avoid tickets |

## Do / Don't

**Visuals**
- Do keep one screen = one message; speed and listening state at rest.
- Do use amber for enforcement-type alerts; reserve red for the Stop control or nothing.
- Do give each category a distinct silhouette (camera, car, aircraft, people) plus its word.
- Do draw direction as one large arrow; show low confidence as wider/dimmer wedge plus "about".
- Do glass-cockpit discipline: fixed slots, colour = meaning, "dark cockpit" when nothing is wrong [M].
- Don't use sweeps, scopes, rings, reticles, camo, stencil, carbon fibre, glow.
- Don't show signal bars in green-amber-red (reads as threat level and fails CVD).
- Don't put radio internals on the drive screen.

**Icon**
- Do: one bold glyph, 2 tones, legible at 48px, works as monochrome themed icon.
- Do: road/chevron/sound motif tied to "hark" (listen) and "way".
- Don't: badge, shield, star, police car, light bar, siren, eye, crosshair, radar, red dot, officer, text such as RADAR or POLICE.
- Don't: resemble Waze or Highway Radar's up-arrow too closely (use road or sound element to differ).

**Wording (UI, captions, feature graphic)**
- Do: "heads-up", "plate camera ahead", "police activity in this area", "police aircraft nearby", "estimate", "Listening".
- Do: captions about eyes on road, spoken alerts, quiet when parked, privacy.
- Don't: "cop", "speed trap", "radar detector", "tracker", "threat", "target", "lock", "surveillance" (store app), "avoid tickets", "never get caught", "#1".
- Don't: name agencies or units in screenshots; use generic demo data.

**Screenshots, suggested order [J]:** 1 resting screen ("Calm until it matters"), 2 plate-camera alert, 3 landscape mount, 4 voice/quiet settings, 5 privacy. No "police" headline in shot 1; no police banner stacked on another alert.

**Lab flavour:** may show radio detail in a diagnostics screen; same visual system, so no tactical skin leaks into shared code or screenshots.

## Sources
[heise]: https://www.heise.de/en/news/Now-Google-too-Group-takes-action-against-ICE-tracking-apps-10712255.html
[tc]: https://techcrunch.com/2025/10/03/apple-removes-iceblock-and-similar-tracking-apps-from-the-app-store
[dpp]: https://support.google.com/googleplay/android-developer/answer/17517561?hl=en
[loc]: https://support.google.com/googleplay/android-developer/thread/479832550/mandatory-steps-for-location-permission-policy-compliance-by-january-27-2027?hl=en
[apple]: https://developer.apple.com/app-store/review/guidelines/
[fox]: https://www.foxbusiness.com/features/sheriffs-push-google-to-disable-police-tracker-from-popular-traffic-smartphone-app-waze
[npr]: https://www.npr.org/sections/thetwo-way/2015/01/28/382013185/officers-ask-map-app-to-remove-police-tracking
[nypd]: https://news.yahoo.com/nypd-demands-google-remove-police-141803291.html
[Waze]: https://play.google.com/store/apps/details?id=com.waze
[Radarbot]: https://play.google.com/store/apps/details?id=com.vialsoft.radarbot_free
[Highway Radar]: https://play.google.com/store/apps/details?id=com.highwayradar.app
[JBV1]: https://play.google.com/store/apps/details?id=com.johnboysoftware.jbv1
[DeFlock]: https://play.google.com/store/apps/details?id=me.deflock.deflockapp
[Scanner Radio]: https://play.google.com/store/apps/details?id=com.scannerradio
[search]: https://play.google.com/store/search?q=radar%20detector%20police&c=apps
[Drive Smarter]: https://drivesmarter.com/
[rdf]: https://www.rdforum.org/threads/141179/
[flk]: https://flockcamera.app/guides/flock-camera-alert-apps-compared
[Android Auto colour]: https://developers.google.com/cars/design/android-auto/design-system/color
[Cars visual principles]: https://developers.google.com/cars/design/design-foundations/visual-principles
[Car quality]: https://developer.android.com/docs/quality-guidelines/car-app-quality
[NHTSA]: https://www.govinfo.gov/link/fr/78/24861
[Calm Technology]: https://calmtech.com/
