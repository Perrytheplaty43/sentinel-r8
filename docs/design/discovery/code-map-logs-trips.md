# Code audit: Map, Logs, Trips, Encounter review

What these screens show and do today, what a redesign must keep, what the map can and cannot look like, and how to
split the code. Read on 2026-12-22 from branch `ui-redesign`. No code was changed.

How sure each statement is:

- **Code**: read in this repo, or in the bytecode of osmdroid 6.1.20, the version the app uses.
- **Computed**: arithmetic from values in the code. Not measured on a phone.
- **Provider**: read on the provider's own page on 2026-12-22 (links at the end). A plain reading, not legal advice.
- Nothing here was measured on a device. No Stadia key is set up in this checkout, so real Stadia tiles were not seen.

Files: `ui/map/RadarMapScreen.kt` (893 lines), `ui/map/MapTiles.kt` (82), `ui/logs/SightingsLogScreen.kt` (761),
`ui/logs/TripsPanel.kt` (118), `ui/logs/EncounterReviewSheet.kt` (179).

---

## 1. The ten things that matter most

1. **The Map tab does not show the alert.** `topThreat` is never read there. When something fires, the driver gets sound
   and one more dot. The floating mini-HUD is hidden while the app is open, so it does not help either.
2. **Night dimming and the burn-in shift do not reach the Map.** `Modifier.displayCare` wraps only the HUD. (The full-brightness
   boost by day does reach it, because it is set on the window.)
3. **Map labels are drawn too small.** osmdroid's `setTilesScaledToDpi` is off. On a 412 dp wide phone an OSM tile made for
   256 dp is drawn at about 98 dp (38%), a Stadia tile at about 195 dp (76%). One line fixes both (section 4.3).
4. **The lab map's recolouring erases roads.** The invert filter turns minor road fills, secondary fills and land all to
   near-black (1.0:1), primary fills to 1.15:1. What stays visible is mostly road outlines and text (section 4.2).
5. **The driver's car and the alert cover each other.** A radio alert is placed where the signal was strongest, which is the
   car's own position while the signal is still rising. In `lab` the car dot (8.5 dp) hides the alert dot (8 dp). In `play`
   the order is reversed by accident and the alert hides the car (section 3.4).
6. **"Show on the map" for a trip may show nothing.** It draws the line but does not move the camera, and follow mode keeps
   the map on the car.
7. **Tapping a marker opens osmdroid's stock white bubble** with black 12 dp text, ignores the font size setting, is not
   readable by TalkBack, and the map jumps back to the car at the next GPS fix.
8. **Every control on the Map is under 56 dp.** Chips are drawn about 28 dp high (Compose stretches the touch area to 48 dp at
   most), the recenter button is 48 dp, marker dots are about 20 dp and are not stretched. There are no zoom buttons.
9. **Custom map colours are possible, in three grades.** Another ready-made Stadia raster style: yes, one URL. Our own
   raster style: only by quote. Our own vector style: free on any Stadia plan, but osmdroid cannot draw vector tiles, so it
   needs a second map library (section 5).
10. **A heading-up map is not workable with raster tiles**: street names are part of the picture and turn upside down.
    Design for north-up with a car symbol that points the way it is heading.

---

## 2. Rules a redesign must keep

These are behaviour, privacy or legal points, not styling.

| # | Keep | Where |
|---|---|---|
| K1 | Radio addresses always go through `PatrolCarPrivacy.screenId(...)`. `play` shows only the maker's half of a patrol car's address. | all lists, sheet, marker text |
| K2 | If `threat.rangeHidden` is true, show neither distance nor dBm. | marker text |
| K3 | No "directions to", "share this place" or similar action on a patrol sighting. None exists today. | all |
| K4 | Verdict buttons work only when not scanning, or below 3 mph (`EncounterReviewText.canLabel`). | review sheet |
| K5 | Deleting a lockout, and clearing history, each ask first. | Logs |
| K6 | The tile credits stay on the map, readable, not covered and not behind a tap (section 4.5). | Map |
| K7 | No "download this area". Both tile sources are marked no-bulk, and OSM forbids prefetching. | Map |
| K8 | Crowd report types go through `HudStatusText.crowdLabel`, never the raw enum. | marker text |
| K9 | R8 parts appear only if `Edition.HAS_R8_BRIDGE`; Capture RF only if `Edition.HAS_RF_DIAGNOSTICS`. | Map, Logs |
| K10 | `lab` says SABRE, `play` says CROWD (`Edition.CROWD_LABEL`). | Map badge |
| K11 | Map filters are screen state, not settings. No new preference keys (out of scope). | Map |
| K12 | The Map tab keeps the screen awake while scanning (set in `MainActivity`), because BLE scanning drops with the screen off. | Map |
| K13 | History, trip line: off until asked for, because they read months of data. | Map |
| K14 | Exports go out as a file through `FileProvider`, never as text in the intent. | Logs |

Names other code or tests depend on. Moving them within the same package is safe, renaming is not:
`captureAndShareRawRf` (HUD, Setup), `shareExportFile` (Setup), `MapTiles.deleteExpired` and `MapTiles.deleteAll` (app
start, Setup), `MapAttribution.TEXT` and `PARTS`, `MapTiles.stadiaUrl` (test compares the exact URL), `TripMapSelection`,
`TripListText`, `EncounterReviewText`, `RadarMapScreen(hudState, modifier)`, `SightingsLogScreen(modifier, onShowOnMap)`.

---

## 3. Map: data contract

### 3.1 Inputs

| Input | Source | Used for |
|---|---|---|
| `activeThreats` | `SentinelHudState` | RF layer and chip count. Contains radio alerts, known plate cameras and R8 alerts |
| `crowdAlerts`, `aircraftAlerts` | `SentinelHudState` | Crowd and Air layers and counts |
| `currentLatitude/Longitude`, `speedMph`, `crowdStatus` | `SentinelHudState` | Car, follow mode, badge |
| Sightings, newest 500 | `observeSightings()` | Sightings layer |
| Lockouts, all | `observeLockouts()` | Lockout circles |
| Heat points | `heatPoints()`, read once when History is first turned on | History layer |
| Trip track | `trackOf(id)`: the trip picked in Logs, else the newest of `observeTrips(1)` | Trip line |
| Last known position | Android `LocationManager` | Car position with no scan running |

Available in the state but **not used on the Map**: `topThreat`, `isScanning`, `gpsStale`, `headingDegrees`, `headingValid`,
`currentRoadName`, `settings.masterMuted`, `patrolSpotAhead`, `r8HotspotAhead`, `areaActivity`, `scene`. A redesign can show
any of these with no change to detection.

### 3.2 Filters

One horizontally scrolling row. Order and defaults:

| Chip | Label | Default | Colour today | Note |
|---|---|---|---|---|
| RF | `RF (n)` | on | crimson | n = all active threats, muted ones included |
| Crowd | `CROWD (n)` | on | blue | n includes reports with no position, which are not drawn |
| Air | `AIR (n)` | on | violet | n includes aircraft far outside the visible map |
| Sightings | `SIGHTINGS (n)` | on | cyan | says up to 500, draws at most 150 (see 3.7) |
| Lockouts | `LOCKOUTS (n)` | on | amber | |
| History | `HISTORY` | off | crimson | no count, no loading text, no empty text |
| Kind (History on) | `ALL KINDS`, `PATROL SIGNALS`, `ALPR CAMERAS`, `R8 KA/LASER` (lab), `POLICE REPORTS` | all | crimson | each tap goes to the next value |
| Time (History on) | `ANY TIME`, `NOW ±2 H`, `WEEKDAYS`, `WEEKENDS` | any | crimson | each tap goes to the next value |
| Trip | `LAST TRIP`, or `TRIP` if one was picked in Logs | off | cyan | turning it off forgets the picked trip |

State survives rotation and tab changes (`rememberSaveable`), not an app restart. The chips are plain `clickable`, so
TalkBack does not say whether one is on. On a phone in portrait the last chips are off-screen with nothing to hint at them.

### 3.3 Actions

| Action | Result |
|---|---|
| Drag with one finger | Follow mode off. Pinch and tap keep it on |
| Recenter button | Follow on, zoom 15.5, 450 ms move. No permission: toast "Grant Location permission in Setup first". No fix: toast "Acquiring GPS fix…" and one fresh fix is requested (Android 11+) |
| Tap a marker, heat cell or lockout circle | Stock bubble (3.5) |
| Double-tap | Zoom in (osmdroid built-in) |
| Tap a credit (`play`) | Opens the browser |

Camera: zoom 15 on the car, or zoom 4.5 on the middle of the US with no position. Kept across rotation and tabs.

### 3.4 What is drawn, bottom to top

| Layer | Drawing | Tap text |
|---|---|---|
| Tiles | section 4 | |
| History | up to 400 squares of about 150 m, red, opacity 50 to 200 of 255 by count relative to the highest cell | "6 occasions" + summary per kind |
| Trip | cyan line, 6 **px** wide, no start or end mark, no speed or alerts on it | none |
| Lockouts | amber circle with the lockout's radius (at least 25 m), 2.5 px outline | "Lockout: label (150m)" |
| Sightings | 5 dp dot in the category colour at 70%, black ring | "label (peak -61 dBm)"; vendor, address, name |
| Crowd | 9 dp dot, white ring; 38% opacity when off route | name; vendor, miles, report type |
| Aircraft | 30 dp violet plane turned to its course (10° steps); 38% when muted | name; operator, tail number and type, altitude, knots, miles, ORBITING |
| RF | 8 dp dot in the category colour, white ring | name; vendor, then miles, or dBm "(strongest here)" |
| Car | 8.5 dp cyan dot, white ring, no direction | none |
| Credit (`lab`) | osmdroid's text overlay, 12 dp, bottom left | none |

Problems for the design to solve:

- **Shape carries almost nothing.** Crowd, RF, sightings and car are all dots that differ by colour and 1 to 4 dp of size.
  Only aircraft have a shape. This fails "colour is never the only signal". The car and a plate camera are the same cyan.
- **A radio dot is not where the patrol car is.** It is where *our* car was when the signal was strongest, or our car's
  current position if nothing else is known. A solid pin overstates it. Draw it as "heard here": an open ring or a soft area,
  different from crowd reports, plate cameras and aircraft, which have real positions.
- **Car and alert overlap.** The code inserts the car "below the attribution" as second to last. That is right in `lab`. In
  `play` there is no attribution overlay, so the last item is the live layer and the car goes under it. A redesign should
  fix the order on purpose: alert ring around the car, car symbol on top, in both flavors.
- **Muted and locked-out RF alerts look like live ones.** Only crowd (off route) and aircraft (muted) fade.
- Aircraft up to the search radius (15 mi by default) and crowd reports up to 3 mi are listed in the counts, but the map at
  zoom 15 shows 1 to 3 miles across (4.3). Something must say "outside the view": an edge arrow with distance, or a zoom that
  fits the alert.

### 3.5 The marker bubble

osmdroid's own layout: white 9-patch, black text, 12 dp description, narrow. Found in the code:

- **It fights follow mode.** A tap moves the map to the marker but does not turn follow off, so the next GPS fix moves it back.
- **Two kinds in one heat cell run together.** The summary uses a line break per kind, but the bubble renders text as HTML,
  where a line break is only a space.
- **Names received over the air are rendered as HTML** (a Wi-Fi name with tags would change the formatting).
- It is an Android view on the map: no theme, no font scaling, nothing for TalkBack.

Replace it with a Compose card at the bottom, opened by `setOnMarkerClickListener` and `Polygon.setOnClickListener`, which
return true. That fixes all four. Set follow off while the card is open.

### 3.6 Badge, credit, messages

- Badge, bottom left: latitude and longitude to four decimals, or `WAITING FOR GPS FIX`; then `67 MPH • CROWD: status`, where
  status is the raw client text. Coordinates are no use to a driver. The road name (`currentRoadName`) would be, and exists.
- **After Stop the badge keeps the last speed and the car keeps its last position**, because Stop resets the alerts but not
  position or speed. With no scan running nothing says "not scanning". `gpsStale` (no fix for 10 s) is not shown either.
- `play` without a key: "This build has no map key: alerts are drawn without a map."
- No text exists for: phone offline, tile server refusing, history loading, history empty, no trip recorded, trip has no points.
  Offline looks like a black screen with a faint grid.

### 3.7 Numbers that do not match

`SIGHTINGS (500)` counts loaded rows. The map takes the newest 150 rows and then skips those without a position, so fewer than
150 dots may show. Logs shows the true table size. Suggest no number on this chip, or "latest 150".

---

## 4. How the map is themed today

### 4.1 Tile source per flavor

| | `lab` (Sentinel R8) | `play` (Harkway) |
|---|---|---|
| Server | `tile.openstreetmap.org`, osmdroid's MAPNIK source | `tiles.stadiamaps.com`, style `alidade_smooth_dark`, `@2x.png` |
| Tile size | 256 px | 512 px |
| Max zoom | 19 | 20 |
| Key | none | `STADIA_API_KEY` from `local.properties`. Empty: no network use, black map |
| Dark look | colour filter (4.2) | dark already, no filter |
| Tile loading | osmdroid grid, darkened by the filter | black with thin lines `rgb(24,26,32)` |
| Policy flags | set by osmdroid | no bulk, no preventive download, meaningful User-Agent, 2 at a time |
| Credit | osmdroid overlay, not tappable | Compose row of three links |

Shared, in `SentinelApp`: tiles stored in app files, trimmed to 160 MB once past 200 MB; 9 tiles in memory (osmdroid adds what
the screen needs). In `play`, tiles past their expiry are deleted at app start and none is kept over 30 days. The disk store is
keyed by the **source name**, so a new style needs a new name or old and new tiles mix on screen.

### 4.2 The lab colour filter

One matrix: invert (offsets 235, 238, 245), then 35% saturation. Computed with OSM's published road colours:

| Map part | Original | After filter | Contrast with land after filter |
|---|---|---|---|
| Land | `#f2efe9` | `#000003` | |
| Minor road fill | `#ffffff` | `#000000` | 1.00:1 |
| Secondary fill | `#f7fabf` | `#00000e` | 1.01:1 |
| Primary fill | `#fcd6a4` | `#071529` | 1.15:1 |
| Trunk fill | `#f9b29c` | `#19333d` | 1.58:1 |
| Motorway fill | `#e892a2` | `#304f4c` | 2.35:1 |
| Motorway outline | `#dc2a67` | `#69a896` | 7.63:1 |
| Primary outline | `#a06b00` | `#6d81a8` | 5.35:1 |
| Water | `#aad3df` | `#2d201e` (brown) | 1.34:1 |
| Text | `#000000` | `#edeef0` | 18.07:1 |

So roads look hollow, water looks brown, and place names are the brightest thing on screen, brighter than most alerts.

A matrix cannot fix this, since it treats all pale colours alike. A better hook exists: `BitmapTileSourceBase.getDrawable(InputStream)`
is where every tile is decoded, from the network and from disk. A `lab` source that overrides it can remap each pixel through
a lookup (pale yellow, white and orange become light road greys, blue becomes navy, text gets dimmer) once per tile, off the
main thread. The file on disk stays as delivered, and drawing gets cheaper because no filter runs per frame.

### 4.3 Scale: the cheapest large win

`setTilesScaledToDpi(true)` makes every tile 256 dp, whatever the source. `setTilesScaleFactor(f)` multiplies that.
Call both before the first zoom, because they change what a zoom number means. Miles across the screen, computed for 1080 px, density
2.625, latitude 34°:

| | Tile | Zoom 13 | Zoom 14 | Zoom 15 |
|---|---|---|---|---|
| `lab` today | 98 dp | 10.6 mi | 5.3 mi | 2.7 mi |
| `play` today | 195 dp | 5.3 mi | 2.7 mi | 1.3 mi |
| Scaled to dpi | 256 dp | 4.1 mi | 2.0 mi | 1.0 mi |
| Scaled, factor 1.25 | 320 dp | 3.2 mi | 1.6 mi | 0.8 mi |

- Today the same code shows twice as much road in `lab` as in `play`. After the change both match.
- The start zoom (15) and recenter zoom (15.5) must drop to about 14 to keep a useful view. At 70 mph one mile is 51 seconds.
- `play` at 512 px stays close to sharp (drawn at 672 px). `lab` at 256 px gets soft, but readable.
- Fewer tiles fill the screen, so it also means less memory and fewer requests.

### 4.4 What osmdroid allows

Yes: any `ColorFilter` on tiles; own drawing above or below other layers (`Overlay`); lines with an outline, dashes or colour by
value (`Polyline.outlinePaintLists`, `ColorMapping...`); arrows along a line (`MilestoneManager`); fit to an area
(`zoomToBoundingBox`); fractional zoom; a rotated marker (`Marker.rotation`, counted counter-clockwise, so a heading of h is `-h`);
scale bar. No: vector tiles, changing or hiding labels, 3D tilt, blur behind panels over the map view.

### 4.5 Credit duties

| Provider | Asks for |
|---|---|
| Stadia | "© Stadia Maps © OpenMapTiles © OpenStreetMap" with links kept if possible. May be restyled to fit the app, but must stay prominent. Notices must not be obscured |
| Stamen styles from Stadia | also "© Stamen Design", linked to stamen.com |
| OSM tile server (`lab`) | Credit visible on the map, not under other UI, not behind a toggle, not off-screen |
| OSM Foundation guideline | Any corner. It recommends WCAG for size and contrast |

- Stadia's page links its name to `https://stadiamaps.com/attribution/`. The app links to `https://stadiamaps.com/` (map and
  licenses page). Small fix, tests allow it.
- Today's `play` credit is 9 dp and fixed, on purpose, so that all three fit. Keep one reserved line for it in every layout, on
  a dark backing, out of reach of the recenter button: a missed tap opens the browser while driving.
- Collapsing the credit after five seconds is allowed by the OSM Foundation guideline, but not stated by Stadia. Keep it always visible.

---

## 5. Custom map styling without new terms

"Without new terms" means: same Stadia account, same agreement, no new provider.

| Option | Look | Cost and risk | Verdict |
|---|---|---|---|
| A. Keep `alidade_smooth_dark`, fix scale, own markers and panels | Quiet dark grey, muted labels | One line, new markers | **Do this first** |
| B. Another Stadia raster style: `stamen_toner_dark` or `stamen_toner_blacklite` | Strict black and white, closest to a cockpit chart | New URL, new source name, fourth credit, test and licenses text. Same price per tile. White roads may compete with alerts | Try once a key exists. Compare side by side |
| C. Two raster layers: Toner background or lines below, data, Toner labels on top | Place names stay above our shapes | Twice the tiles and credits used. Max zoom of the parts is not documented | No |
| D. Tint Stadia tiles in the app with a filter | Navy cockpit tone | See note below | Only after a yes from Stadia |
| E. Own raster style rendered by Stadia | Exactly our palette | Quote only | No |
| F. Own vector style on Stadia vector tiles | Exactly our palette, labels chosen by us, upright labels when the map turns | Stadia: free on any plan, 1 credit per tile, same credits. But needs MapLibre Native | A later project |

**Note on D.** Stadia's custom-style guide says users are generally free to modify its styles, and covers vector styles; for raster
it says to ask for a quote. Its terms (section 18) restrict altering "the Services", without naming map pictures. Tinting
raster tiles is not addressed. One email to Stadia support settles it. Until then draw the tiles as delivered.

**Note on F.** MapLibre Native 13.8.0: BSD licence, an 18.8 MB library file before it is split per phone type, plus okhttp, fragment
and Kotlin library 2.2.10 (the app is built with 2.0.21, so probably a compiler upgrade too). It draws with the GPU in its own surface. This app already had memory trouble:
the crowd plug-in was killed by Android when the app reached about 405 MB. Also, `lab` has no Stadia key today, so it
would need one or keep osmdroid. Too much risk for a visual redesign, but the right route if the map must match the brand exactly.

**For `lab`** the tile lookup from 4.2 gives almost full palette control over the OSM tiles today, with no new provider. The two
flavors will still not look the same: different sources draw different roads and labels. Design both, or give `lab` a Stadia key.

**Budget.** Stadia's free plan has 200,000 credits a month, one per tile, no extra purchase, no commercial use. Estimate: at zoom 15, today's scale and
70 mph, a map in follow mode crosses about 111 tile rows an hour and loads 300 to 450 tiles, so the plan covers roughly 450 to 650 map
hours a month over **all** users. Zoom 14 halves the rows. When credits run out the map stops loading, so the "no map right now" state in
3.6 is not a rare case and needs a real design.

---

## 6. Logs: data contract

### 6.1 Header, on all three tabs

| Element | Content | Notes |
|---|---|---|
| Title | `TELEMETRY LOGS` | one line, cut with "…" when squeezed by the buttons |
| Count | `812 sightings (latest 500 shown) • 3 GPS lockouts` | |
| Capture RF (`lab`) | Saves the last 45 s of raw signals, then opens the share sheet. Not scanning: a toast first, but it still captures | icon text and label are both read by TalkBack |
| Export | Menu: `Export as CSV`, `Export as JSON` | always exports **all sightings**, also from the Lockouts and Trips tabs |
| Clear (icon) | Only on Sightings and only if there are rows | |

Toasts: `Export failed: …`, `Share failed: …`, `Captured 212 KB of raw RF`, `Capture failed: …`. No progress is shown during an export.

Tabs: `SIGHTINGS (n)`, `LOCKOUTS (n)`, `TRIPS`. Saved across rotation. Plain `clickable`, so no tab role or selected state for TalkBack.

### 6.2 Sightings

Newest 500, no search, no filter, no day headers. Kept 90 days, and always at least the newest 10,000.

| Shown in a row | From | Style today |
|---|---|---|
| Colour bar | category | 4 dp |
| Label | `label` | 14 sp mono, one line, cut |
| Category badge | `PATROL BLE`, `PATROL ROUTER`, `FIXED ALPR`, `CROWD POLICE`, `R8 RADAR`, `POLICE AIR`, `CUSTOM RF` | 10 sp |
| Vendor • source • address | `vendor`, `source`, `macOrId` | 11 sp, one line, cut |
| "name" • matched … • confidence • `legacy row (old rules)` | `observedName`, `matchEvidence`, `confidence`, `ruleId` null | **10 sp**, dimmest grey, cut |
| Time | `Dec 22, 17:04:31` | 11 sp, dimmest grey |
| `peak -61 dBm • 64 MPH` | `peakRssi`, `speedMph` | 11 sp, category colour |

In the record but only in the sheet, or nowhere: position, `directionClass`, `passed`, `rssiTrace`, `userLabel`. **The verdict is not
visible in the list**, so nobody can see which rows are already reviewed.

Tap a row: review sheet. Empty: "No Sightings Logged Yet" / "Matched RF threats and crowd alerts will automatically record here with
peak RSSI and GPS coordinates."

### 6.3 Lockouts

*Suggested lockouts* card, always on top, does nothing until `FIND` is tapped:

| State | Text |
|---|---|
| Not run | "Finds devices logged while you were stopped at the same place on 3+ days (home, work)." |
| Running | `SEARCHING…` |
| None (or an error) | "No repeat stationary sightings in the last 30 days." |
| Found, first 5 | label, address, `4 days • 12 sightings`, button `LOCK OUT` |

The service already counts suggestions in the background and the HUD says `n LOCKOUT SUGGESTION(S) • SEE LOGS TAB`, but the tab makes the user
press FIND again. The panel could run the search when `lockoutSuggestionCount > 0`.

List row: label, address, `Radius 150m`, latitude and longitude to five decimals, date, delete button. No place name, no "show on map", no
edit. Radius is in meters while the rest of the app uses feet and miles. Empty: "No GPS Lockouts Saved" / "Tap the Lockout icon on any active
threat in the HUD to mute false positives at that GPS location."

### 6.4 Trips

Newest 60, kept 90 days. The recorder is **off by default**, so most new users see only the empty text.

| Shown | From |
|---|---|
| `MON DEC 22, 5:04 PM`, plus ` • NOW` for the running trip | `startMs`, `endMs` null |
| `38 min, 24 mi • 3 patrol units, 1 ALPR camera • R8: 2 Ka • 4 police reports • Wi-Fi throttled 3 min` | `TripSummary.text()`, one string, worked out per card; `…` while loading and also forever if it fails |
| `Tap to show on the map` | |

The parts exist as fields in `TripSummary` (`durationMs`, `distanceMeters`, `patrolUnits`, `alprCameras`, `r8ByBand`, `policeReports`,
`throttledMinutes`, `r8Confirmed`), so a trip card can have a real layout with no new logic. `maxSpeedMph` is stored and never shown. Leave
it hidden: a top speed is not a calm thing to show.

- **The running trip shows 0.0 mi**: distance is written only when the trip ends.
- `R8 SPOTS` card (lab, only with hotspot memory on): one line per place, from a plain variable, so it does not refresh while open.
- Empty: "No trips yet. A trip is recorded each time scanning runs with GPS." or "Trips are off. Turn on Trip Recorder in Setup > Drive
  History…". Plain text in the corner, not the empty card the other tabs use. No button to go to Setup.
- No delete, rename or share for one trip.

### 6.5 Dialogs

| Dialog | Title and text | Buttons |
|---|---|---|
| Clear history | "Clear Sightings History?" / "This permanently deletes all n logged RF sightings. GPS Lockouts will not be affected." | CLEAR ALL, CANCEL |
| Delete lockout | "Delete Lockout?" / "\"label\" will alert again at this spot." | DELETE, CANCEL |

### 6.6 Encounter review sheet

Order: label, vendor, signal graph (from two points up: 64 dp, scale fixed at -100 to -30 dBm, no axis text or time), then rows, then the verdict.

| Row | Example | Shown when |
|---|---|---|
| When | `Mon Dec 22, 5:04:31 PM` | always |
| Device | address | always |
| Name | "…" | present |
| Confidence | high | always |
| Rule, Matched | rule id, `OUI 00:30:44` | present |
| Peak, Speed | `-61 dBm`, `64 mph` | always |
| Called | `ahead, then passed` | present |
| Where | latitude, longitude | present |

Verdict: `POLICE ✓`, `NOT POLICE`, `WRONG DIR`. Tapping the chosen one again clears it. While moving: disabled, title "YOUR VERDICT • AVAILABLE
WHEN PARKED". Then, as it applies: "Marked police: this device will never be learned as a fixed router."; button `ADD GPS LOCKOUT HERE` (not police,
has position, parked); "Your verdicts for this rule: 2 police, 1 not police". Toasts: `Couldn't save: …`, `Locked out here`, `Couldn't add lockout: …`.

- **The verdict texts are probably cut off on narrow phones.** Computed at 360 dp and normal font size: about 56 dp for text, "NOT POLICE" needs
  about 69 dp. Each button is limited to one line. At font scale 2.0 all three are cut on any phone. Stack them.
- The chosen verdict differs only by text colour.
- `ADD GPS LOCKOUT HERE` can be tapped again and again. Each tap adds another lockout.
- The sheet closes by itself if new sightings push the row out of the newest 500.

### 6.7 Text sizes and contrast

Computed on the card colour `#161B22` (badges: on their own tint over it). AA needs 4.5:1 at these sizes.

| Text colour | Contrast | Used for |
|---|---|---|
| Primary, Secondary | 15.7, 11.7 | titles |
| Muted | 6.8 | second lines |
| **Dim** | **3.6, fails** | time, evidence, coordinates, hints |
| **Crimson, crowd blue, custom purple in a category badge** | **4.1, 3.8, 3.7, all fail** | 10 sp text on a 16% tint of the same colour |
| Crimson and crowd blue without the tint | 4.7 | signal and speed in the row |

Times are 24-hour in the lists and 12-hour in Trips and the sheet. Pick one, or follow the phone's setting.

---

## 7. Performance

| # | Finding | Effect | Fix |
|---|---|---|---|
| P1 | The whole Map screen recomposes on every state change. While driving that is at least twice a second (1 s tick and 1 Hz GPS are separate updates), up to 4 more per second for new signals | Chips, badge and all layers are redone each time | Give each part only its values: a small `MapUiState` with `distinctUntilChanged` |
| P2 | `render()` always ends in `mapView.invalidate()` | Full map redraw even when parked and nothing changed | Redraw only if position, a live item or a layer changed |
| P3 | `FolderOverlay.add` recomputes the bounds over all items, and the list copies itself on every add | 400 heat cells cost about 80,000 bound reads on the main thread in one go; 150 sightings about 11,000 | Own overlay that draws the list itself. Quick version: add through `folder.items`, which skips the bounds work |
| P4 | `observeSightings().map { … }` has no `flowOn`, so it turns 500 rows into objects on the main thread at every logged sighting. The Map then uses 150 | Possible jank while driving with Map or Logs open | `.flowOn(Dispatchers.Default)` where the screen collects it |
| P5 | Follow mode jumps once per fix: about 31 m at 70 mph | Stepped movement | Keep it. Smooth panning means drawing at full frame rate for the whole drive, which costs battery |
| P6 | Each trip card runs its queries again when it scrolls back in | Small | Remember summaries by trip id and end time |
| P7 | Icons are cached per colour and size; aircraft per 10° | Good | Keep. Use `Marker.rotation` for the car's direction, not a bitmap per angle |
| P8 | History points are read once and never again while the screen lives; a running trip's line also stands still | Old data on a long drive | Reload when the layer is turned on, and every 30 s for a running trip (points are saved at that pace) |

Avoid in the design: pulsing or sweeping things on the map (each frame redraws all tiles), blur, large translucent layers over the tiles, and
a second full-screen tile layer.

---

## 8. What the redesign needs to define

**Map, driving**: alert strip on top of the map using `topThreat` (same component as the HUD's, small form) · car symbol with direction, and a
version for "direction unknown" (`headingValid` false) and "GPS lost" (`gpsStale`) · five marker shapes that work without colour: heard-here
ring, plate camera, crowd report, aircraft, past sighting · faded state for muted, locked-out and off-route · edge arrow for alerts out of view ·
zoom in, zoom out and recenter at 56 dp or more on the driver's side · one "Layers" button instead of nine chips · road name and speed instead of
coordinates · one line reserved for credits.

**Map, parked**: layers sheet with every filter from 3.2, on/off states read by TalkBack · kind and time as visible choices, not tap-to-cycle ·
detail card · trip view: line with start and end, fitted to the screen, follow off, and a card with the trip's facts · history legend.

**Map states**: not scanning · waiting for GPS · GPS lost · offline or tiles refused · no key · history loading · history empty · no trip · no location
permission.

**History colours.** Red squares marked "Patrol signals" read as "where police are". One calm single-hue scale with a legend ("seen here 1 / 3 / 6+
times") says the same with less drama. The words themselves come from `HeatKind` and are checked by a unit test.

**Logs**: day headers · two lines per row in plain words, technical details only in the sheet · verdict mark in the row · filter by category (in the
screen only) · same empty card on all tabs · trip card with separate figures · destructive actions away from everyday ones.

**TalkBack on the map.** Markers are pixels, so TalkBack cannot reach them. Offer the same items as a list (in the detail card or the Layers sheet).

---

## 9. How to split the code

Goal: small files, a stateless surface for every visible part so that it can be previewed and rendered in tests without a `MapView`, and no
change in behaviour until the split is done. Packages and public names stay as they are (section 2).

### `ui/map`

| File | Holds | Now in |
|---|---|---|
| `RadarMapScreen.kt` | Entry point. Collects flows, builds state, places the parts. Under 200 lines | same |
| `MapUiState.kt` | `MapFilters` (one saver for all nine values), `MapUiState`, `MapSelection`; pure mapping from `SentinelHudState` | spread over the screen |
| `MapCameraState.kt` | `MapCamera`, follow flag, auto-center, fit to trip | screen and `MapCamera` |
| `OsmMap.kt` | The `MapView`: creation, lifecycle, touch, `AndroidView` | screen |
| `MapLayers.kt` | Overlay order, change checks, redraw only when needed | `MapLayers` |
| `MapMarkers.kt` | Icon drawing and cache; colours come from the theme, no literals | `createDotDrawable`, `createAircraftDrawable`, literals in `MapLayers` |
| `MapItemText.kt` | Titles and details of every item, pure and unit tested. Applies K1, K2, K8 | inside `MapLayers` |
| `MapChrome.kt` | Alert strip slot, buttons, status, credit line, message panel. Stateless | screen |
| `MapLayersSheet.kt` | Filters | chip row |
| `MapDetailCard.kt` | Replaces the bubble | new |
| `MapLocation.kt` | Last known position, one fresh fix | bottom of the screen file |
| `MapTiles.kt` | Sources and expiry. Later: style name as one constant shared by URL, source name and test | same |

### `ui/logs`

| File | Holds | Now in |
|---|---|---|
| `SightingsLogScreen.kt` | Entry point, tabs, dialogs | same |
| `LogsHeader.kt` | Title, counts, actions | screen |
| `SightingsTab.kt`, `LockoutsTab.kt` | Lists; the second also holds the suggestions panel | screen |
| `TripsPanel.kt` | Trips list, trip card, R8 spots | same |
| `EncounterReviewSheet.kt` | Sheet split into facts, graph, verdict | same |
| `LogText.kt` | `formatTimestamp`, counts, day headers, row text; pure and tested | screen |
| `LogExport.kt` | `captureAndShareRawRf`, `shareExportFile`, `shareExportFileSafely` | bottom of the screen file |

`EmptyStateCard`, the segmented tabs, `StatusBadge` and `SignalGraph` (both now in `ui/hud`) belong in a shared component package.

### Order

1. **Move only.** Split the files, same pixels, tests pass. Nothing else in this commit.
2. **Pure text and state** (`MapItemText`, `MapUiState`, `LogText`) with unit tests: K1, K2 and K8 in both flavors.
3. **Fixes that need no design decision**: tile scale and start zoom, car order in `play`, redraw check, `flowOn`, credit link.
4. **Map chrome, markers, detail card** on the new design system.
5. **Logs, Trips, sheet** on the new design system. Can run beside step 4: no shared files after step 1.
6. **Map colours**: tile lookup for `lab`; style comparison for `play` once a key exists.

`TripMapSelection` (picked trip) and `onShowOnMap` (tab change) are the only links between Logs and Map. Whoever does step 4 owns "fit to trip".

### Checks before it is called done

Portrait and landscape · font scale 1.0 and 2.0 · both flavors · no key, offline, no GPS, GPS lost, not scanning · trip far from the car · alert while
follow is off · two alerts at the car's position · 150 sightings and 400 history cells while moving · TalkBack through layers, card and lists ·
grayscale screenshot still tells the marker types apart · all credits visible at every size.

---

## 10. Open questions

1. May Stadia raster tiles be tinted in the app? (Email to Stadia support.) Needed only for option D.
2. Should `lab` stay on OSM tiles? If the owner puts a Stadia key into the lab build, both flavors can share one map look.
3. Is an alert strip on the Map tab wanted? It shows an existing alert in one more place and changes no alert rule. Recommended.
4. How do the real Stadia tiles look at the new scale, and how strong are their labels next to alerts? Needs a key.

## Sources

[Stadia terms](https://stadiamaps.com/terms-of-service/) ·
[Stadia attribution](https://docs.stadiamaps.com/attribution/) ·
[Stadia custom styles](https://docs.stadiamaps.com/custom-styles/) ·
[Stadia FAQ](https://stadiamaps.com/faqs/) ·
[Stadia pricing](https://stadiamaps.com/pricing/) ·
[Alidade Smooth Dark](https://docs.stadiamaps.com/map-styles/alidade-smooth-dark/) ·
[Stamen Toner](https://docs.stadiamaps.com/map-styles/stamen-toner/) ·
[OSM tile policy](https://operations.osmfoundation.org/policies/tiles/) ·
[OSM Foundation attribution guideline](https://osmfoundation.org/wiki/Licence/Attribution_Guidelines) ·
[OSM road colours](https://github.com/gravitystorm/openstreetmap-carto/blob/master/style/road-colors-generated.mss) ·
MapLibre Android 13.8.0 on Maven Central
