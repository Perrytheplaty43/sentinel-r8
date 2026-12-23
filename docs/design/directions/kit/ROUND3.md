# Round 3: the rest of the app, and the last fixes to the driving screen

Order of authority: the owner's brief (`docs/design/brief.md`), then this page, then `FINAL.md`. The owner sees the five finalists next to each other after this round and taps one. He is not good with words: the pictures must do it.

## Lead decisions for all five

- **Bluetooth off:** *Bluetooth is off* and *Most signals are not heard*. That is the app's own claim (`HudScreen.kt:2354`). Not "patrol cars": it is wrong and a store reviewer may refuse it.
- **Five keys in the Sentinel R8 frame are accepted** (*Save signals* is the fifth, set apart).
- **Speed and its unit belong together.** *mph* stands beside or under the number, not in another corner.
- **Nothing that means something may touch or run through the speed.**
- **Tell the truth at every bearing.** Your engine must be right for 0, 38, 60, 90, 135, 180, 225, 270 and 330 degrees, for 40 ft, 1,000 ft, 0.8 mi and a range of 100 to 300 ft, for 112 mph and at 360x640. Fix what is not.
- **No sentence that explains the picture.** If it needs one, change the picture.

## Lead notes per finalist (drive.html, wake.html)

**flight-deck.** The best answer to the wish; the calm screen is what he will fall for. (1) *mph* sits in the bottom corner, 250 px from the number: bring it to the window. (2) The unknown disc covers the speed window's tip: give both room. (3) The name is squeezed between the status row and the sign. (4) The lamps along the road are Runway's idea: the two must not look related. Draw yours as synthetic vision, the thing a real glass cockpit shows: crisp solid road edges, a faint terrain grid, low ridges on the horizon in two or three tones. On an alert the stretch of edge from you to the point lights up. Try it beside the present version and keep the better picture, but not the lamps. (5) The sky shows bands: finer steps, a little dither. (6) The wake is a cut; let the horizon line carry the light to the sign's post in the first 300 ms while the sign is readable from the first frame.
**chronometer.** The best object. (1) The calm screen has 260 px of nothing between *Listening* and the keys: move the whole composition or make the dial larger; the dial is the product. (2) Make the engraving a bit richer where light falls, as on a real sunburst dial. (3) `beside-p` still has ears: thinner or longer arcs. (4) The wake's best frame (half engraving, half plate) lasts one frame: let it live.
**horizon.** The most beautiful calm. (1) The flank of the peak runs into the 3 of 63: never. (2) The peak with the camera on top reads as a flag on a mountain: anchor the picture in the form (inside it, at its foot, or beside the point) so that it says "camera, there". (3) The resting line must stay visibly lit in an alert: it is the idea. (4) `calm-p` needs one more degree of craft: layered light, not more objects.
**runway.** The best feeling of night. (1) The glowing tubes are neon signs, not runway lights. Everything here is a row of lamps: a sector ahead is a full bar of lamps across the road, beside is both edge rows lit next to you, unknown is a closed ring of lamps around you, behind is the bar behind you. Big, close together, so that they survive the blur view. (2) The closed-runway X for Bluetooth off is excellent: keep it. (3) Speed and distance have nearly the same size: the distance must clearly lead.
**beacon.** The boldest. (1) The calm body looks like a smart speaker: give it something alive and worth wanting without a second object, and no glossy floor. (2) The dots of `area-p` are stock: draw it with the body's own means. (3) `passed-p` looks like a map pin. (4) The wake swaps one object for another: the same outline must grow.

## `rest.html`: the frames, in this order

Facts are fixed, invented, and the same for all five. No other data.

| id | Size | Content |
|---|---|---|
| `map-p` | 412x915, driving | `HK.streets()` as the map (Stadia Alidade Smooth Dark look; never restyle it into something the tile server does not send). Own car in the middle, road up. Live alert: Flock camera, ahead right, 410 ft, with its name and distance readable while driving. One remembered camera, one driver report, one aircraft, told apart by shape. Recenter and layers controls. `© Stadia Maps © OpenMapTiles © OpenStreetMap` readable. Tabs Drive / Map / Logs / Setup; the Drive tab shows the live state |
| `logs-p` | 412x915, parked | Today. Drive 1: 5:12 to 5:42 PM, 14 mi, 4 alerts. Drive 2: 8:03 to 8:29 AM, 11 mi, 3 alerts. Entries with kind, side, distance, time, e.g. *Flock camera, ahead right, 410 ft, 5:41 PM*; *Radar controller, direction unknown, 5:33 PM*; *Possible Flock battery, behind, about 800 ft, 5:20 PM*. Views Sightings / Trips / Muted places. One export action |
| `setup-p` | 412x915, parked | Groups with a one-line summary: Alerts, Voice and sound, Detection, Display, Car, Sharing, About & Privacy last. One group (Display) open with three switches: *Night colors* off, *Keep screen on* on, *Reduce motion* off. On and off must differ by more than color |
| `setup-lab-p` | 412x915, parked | Sentinel R8: the same page with the LAB mark and two more groups, R8 detector (*Connected*) and Custom rules (*3 rules*) |
| `first-p` | 412x915, parked | Page 1 of the first run. The words exactly as in `app/src/main/java/com/sentinelr8/ui/onboarding/FirstRunScreen.kt`, all of them, not one changed. This is the first thing a new customer and the store reviewer see: it must have a picture that is worth it, and calm trust |
| `detail-p` | 412x915, parked | The sheet behind the alert: Flock camera, 410 ft, ahead right; first heard 5:41:12 PM; signal strong; how sure: high; what it is, in one sentence taken from the app's text; *Mute this place*, *Not a camera* |
| `empty-p` | 412x915, parked | Logs with nothing in it yet, in the voice of the app |
| `mini` | 900x420, `data-parked data-nobars` | The floating window over a light navigation map: calm, alert, unknown, muted. Real size about 170x72 dp |
| `widget` | 900x420, same | Roboto only (a system limit). 130, 180 and 340 px wide: listening, alert, off |
| `notif` | 900x420, same | Android notification with the 24 px glyph: listening, alert, and the status-bar chip *410 ft* |
| `icon` | 900x420, same | 512-style icon in rounded square and circle; 48 px on dark and light; one-color themed; 24 px glyph; the same with the LAB mark; wordmark *Harkway* |
| `f200-p` | 412x915, driving | `alert-p` with font scale 2.0: nothing clipped, nothing overlapping |

Also write **`icon.svg`**: the launcher icon alone, 512x512, square with no rounded corners, all type as outlines, no external file. And **`icon-lab.svg`**.

Reading pages: 16 px body or more, 48 px targets, contrast 4.5:1 or more; density of a good list, not cards inside cards. They belong to the driving screen: same light, same type, same thread. They are not a settings template with your colors.
