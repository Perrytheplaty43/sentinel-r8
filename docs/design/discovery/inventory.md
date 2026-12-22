# Screen and state inventory (today's UI)

Coverage checklist for the redesign. One row per screen state that exists today. Tick `Done` when the new design of that state has been rendered and looked at.

- Flavors: `play` = Harkway: Driver Awareness, `lab` = Sentinel R8. Shared code is in `app/src/main`; differences come from `Edition.kt`.
- Renders: `app/build/outputs/roborazzi/<flavor>/<render name>.png`. Re-record with `tools/render.sh [play|lab] [name filter]`.
- Contact sheets of today's UI: `docs/design/discovery/current/<sheet>-NN.png`.
- Configs: P = phone 412x915 dp, L = phone landscape, P130 / P200 = font scale 1.3 / 2.0, land-f* and small-f* = landscape / small at those scales, S = small 360x640, SL = small landscape.
- Source paths are relative to `app/src/main/java/com/sentinelr8/` (`res/` is `app/src/main/res/`). Line numbers are for the tree on branch `ui-redesign` when this was written.
- Fixtures are in `app/src/test/java/com/sentinelr8/screenshots/`.
- Totals: 189 states in 12 groups; 383 play and 400 lab pictures (lab includes 17 from the full matrix).
- `both*` = drawn for both, but the state can occur only in play. See "Pictures that show what cannot happen" at the end.

## HUD (driving screen) (88 states)

| Done | State | Flavor | Render name (`screen__state__config`) | Configs | Source | Fixture | Sheet |
|---|---|---|---|---|---|---|---|
| [ ] | air-no-gps | both | `hud__air-no-gps__*` | P | ui/hud/HudStatusText.kt:26 ; ui/hud/HudScreen.kt:1776 | GapRenders.kt:62 | lab-1-hud-01, play-1-hud-01 |
| [ ] | air-rate-limited | both | `hud__air-rate-limited__*` | P | ui/hud/HudStatusText.kt:26 ; ui/hud/HudScreen.kt:1776 | GapRenders.kt:61 | lab-1-hud-01, play-1-hud-01 |
| [ ] | alert-aircraft-high | both | `hud__alert-aircraft-high__*` | P L | ui/hud/HudScreen.kt:355 | HudRenders.kt:57 | lab-1-hud-01, play-1-hud-01 |
| [ ] | alert-aircraft-low | both | `hud__alert-aircraft-low__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:57 | lab-1-hud-01, play-1-hud-01 |
| [ ] | alert-aircraft-medium | both | `hud__alert-aircraft-medium__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:57 | lab-1-hud-01, play-1-hud-01 |
| [ ] | alert-behind | both | `hud__alert-behind__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:95 | lab-1-hud-01, play-1-hud-01 |
| [ ] | alert-beside | both | `hud__alert-beside__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:96 | lab-1-hud-01, play-1-hud-01 |
| [ ] | alert-camera-high | both | `hud__alert-camera-high__*` | P L | ui/hud/HudScreen.kt:355 | HudRenders.kt:57 | lab-1-hud-01, play-1-hud-01 |
| [ ] | alert-camera-low | both | `hud__alert-camera-low__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:57 | lab-1-hud-01, play-1-hud-01 |
| [ ] | alert-camera-medium | both | `hud__alert-camera-medium__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:57 | lab-1-hud-01, play-1-hud-01 |
| [ ] | alert-crowd-high | both | `hud__alert-crowd-high__*` | P L | ui/hud/HudScreen.kt:355 | HudRenders.kt:57 | lab-1-hud-01, play-1-hud-01 |
| [ ] | alert-crowd-low | both | `hud__alert-crowd-low__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:57 | lab-1-hud-01, play-1-hud-01 |
| [ ] | alert-crowd-medium | both | `hud__alert-crowd-medium__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:57 | lab-1-hud-02, play-1-hud-02 |
| [ ] | alert-custom-high | lab only | `hud__alert-custom-high__*` | P L | ui/hud/HudScreen.kt:355 | HudRenders.kt:57 | lab-1-hud-02 |
| [ ] | alert-custom-low | lab only | `hud__alert-custom-low__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:57 | lab-1-hud-02 |
| [ ] | alert-custom-medium | lab only | `hud__alert-custom-medium__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:57 | lab-1-hud-02 |
| [ ] | alert-direction-unknown | both | `hud__alert-direction-unknown__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:97 | lab-1-hud-02, play-1-hud-02 |
| [ ] | alert-fire-or-ambulance | both | `hud__alert-fire-or-ambulance__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:104 | lab-1-hud-02, play-1-hud-02 |
| [ ] | alert-likely-fixed-router | both | `hud__alert-likely-fixed-router__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:103 | lab-1-hud-02, play-1-hud-02 |
| [ ] | alert-locked-out | both | `hud__alert-locked-out__*` | P | ui/hud/HudScreen.kt:2054 | GapRenders.kt:58 | lab-1-hud-02, play-1-hud-02 |
| [ ] | alert-muted-master | both | `hud__alert-muted-master__*` | P L | ui/hud/HudScreen.kt:2054 | HudRenders.kt:93 | lab-1-hud-02, play-1-hud-02 |
| [ ] | alert-muted-one | both | `hud__alert-muted-one__*` | P | ui/hud/HudScreen.kt:2054 | HudRenders.kt:94 | lab-1-hud-02, play-1-hud-02 |
| [ ] | alert-no-distance | both | `hud__alert-no-distance__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:100 | lab-1-hud-02, play-1-hud-02 |
| [ ] | alert-pacing | both | `hud__alert-pacing__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:99 | lab-1-hud-02, play-1-hud-02 |
| [ ] | alert-passed | both | `hud__alert-passed__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:98 | lab-1-hud-02, play-1-hud-02 |
| [ ] | alert-patrol-ble-high | both | `hud__alert-patrol-ble-high__*` | play: P L P130 P200 S SL; lab: P L P130 P200 S SL small-f130 small-f200 phone-land-f130 phone-land-f200 | ui/hud/HudScreen.kt:355 | HudRenders.kt:57 | lab-1-hud-03, lab-7-full-matrix-01, play-1-hud-02 |
| [ ] | alert-patrol-ble-low | both | `hud__alert-patrol-ble-low__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:57 | lab-1-hud-03, play-1-hud-03 |
| [ ] | alert-patrol-ble-medium | both | `hud__alert-patrol-ble-medium__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:57 | lab-1-hud-03, play-1-hud-03 |
| [ ] | alert-patrol-router-high | both | `hud__alert-patrol-router-high__*` | P L | ui/hud/HudScreen.kt:355 | HudRenders.kt:57 | lab-1-hud-03, play-1-hud-03 |
| [ ] | alert-patrol-router-low | both | `hud__alert-patrol-router-low__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:57 | lab-1-hud-03, play-1-hud-03 |
| [ ] | alert-patrol-router-medium | both | `hud__alert-patrol-router-medium__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:57 | lab-1-hud-03, play-1-hud-03 |
| [ ] | alert-radar-band-high | lab only | `hud__alert-radar-band-high__*` | P L | ui/hud/HudScreen.kt:355 | HudRenders.kt:57 | lab-1-hud-03 |
| [ ] | alert-radar-band-low | lab only | `hud__alert-radar-band-low__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:57 | lab-1-hud-04 |
| [ ] | alert-radar-band-medium | lab only | `hud__alert-radar-band-medium__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:57 | lab-1-hud-04 |
| [ ] | alert-range-hidden | both* | `hud__alert-range-hidden__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:102 | lab-1-hud-04, play-1-hud-03 |
| [ ] | alert-signal-lost | both | `hud__alert-signal-lost__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:101 | lab-1-hud-04, play-1-hud-03 |
| [ ] | android-auto | both | `hud__android-auto__*` | P | ui/hud/HudScreen.kt:2533 | HudRenders.kt:158 | lab-1-hud-04, play-1-hud-03 |
| [ ] | area-activity | both* | `hud__area-activity__*` | P L | ui/hud/HudScreen.kt:2499 | HudRenders.kt:138 | lab-1-hud-04, play-1-hud-03 |
| [ ] | area-activity-with-alert | both* | `hud__area-activity-with-alert__*` | P L | ui/hud/HudScreen.kt:2499 | HudRenders.kt:139 | lab-1-hud-04, play-1-hud-03 |
| [ ] | battery-low | both | `hud__battery-low__*` | P L | ui/hud/HudScreen.kt:2613 | GapRenders.kt:63 | lab-1-hud-04, play-1-hud-03 |
| [ ] | battery-optimized | both | `hud__battery-optimized__*` | P | ui/hud/HudScreen.kt:2343 | HudRenders.kt:120 | lab-1-hud-04, play-1-hud-04 |
| [ ] | bluetooth-off | both | `hud__bluetooth-off__*` | P L | ui/hud/HudScreen.kt:2343 | HudRenders.kt:113 | lab-1-hud-04, play-1-hud-04 |
| [ ] | crowd-and-aircraft | both | `hud__crowd-and-aircraft__*` | P L | ui/hud/HudScreen.kt:355 | HudRenders.kt:89 | lab-1-hud-05, play-1-hud-04 |
| [ ] | crowd-awaiting-approval | both | `hud__crowd-awaiting-approval__*` | P | ui/hud/HudStatusText.kt:26 ; ui/hud/HudScreen.kt:1776 | HudRenders.kt:118 | lab-1-hud-05, play-1-hud-04 |
| [ ] | crowd-no-plugin | both | `hud__crowd-no-plugin__*` | P | ui/hud/HudStatusText.kt:26 ; ui/hud/HudScreen.kt:1776 | HudRenders.kt:117 | lab-1-hud-05, play-1-hud-04 |
| [ ] | crowd-parked-silent | both | `hud__crowd-parked-silent__*` | P | ui/hud/HudScreen.kt:2054 | GapRenders.kt:59 | lab-1-hud-05, play-1-hud-04 |
| [ ] | encounter-recap | both | `hud__encounter-recap__*` | P | ui/hud/HudScreen.kt:2533 | HudRenders.kt:152 | lab-1-hud-05, play-1-hud-04 |
| [ ] | feeds-offline | both | `hud__feeds-offline__*` | P | ui/hud/HudStatusText.kt:26 ; ui/hud/HudScreen.kt:1776 | HudRenders.kt:119 | lab-1-hud-05, play-1-hud-04 |
| [ ] | gps-lost | both | `hud__gps-lost__*` | P L | ui/hud/HudScreen.kt:2343 | HudRenders.kt:112 | lab-1-hud-05, play-1-hud-04 |
| [ ] | idle | both | `hud__idle__*` | play: P L P130 P200 S SL; lab: P L P130 P200 S SL small-f130 small-f200 | ui/hud/HudScreen.kt:136 | HudRenders.kt:42 | lab-1-hud-05, lab-7-full-matrix-01, play-1-hud-04/05 |
| [ ] | just-started | both | `hud__just-started__*` | P L | ui/hud/HudScreen.kt:136 | HudRenders.kt:44 | lab-1-hud-06, play-1-hud-05 |
| [ ] | location-off | both | `hud__location-off__*` | P | ui/hud/HudScreen.kt:2343 | HudRenders.kt:116 | lab-1-hud-06, play-1-hud-05 |
| [ ] | lockouts-waiting | both | `hud__lockouts-waiting__*` | P | ui/hud/HudScreen.kt:2343 | HudRenders.kt:156 | lab-1-hud-06, play-1-hud-05 |
| [ ] | longest-text | both | `hud__longest-text__*` | P L P200 S | ui/hud/HudScreen.kt:355 | HudRenders.kt:105 | lab-1-hud-06, play-1-hud-05 |
| [ ] | muted-clear | both | `hud__muted-clear__*` | P L | ui/hud/HudScreen.kt:136 | HudRenders.kt:51 | lab-1-hud-06, play-1-hud-05 |
| [ ] | night | both | `hud__night__*` | P L | ui/display/DisplayCare.kt:20 | HudRenders.kt:52 | lab-1-hud-06, play-1-hud-06 |
| [ ] | not-ready | both | `hud__not-ready__*` | P L | ui/hud/HudScreen.kt:2435 | HudRenders.kt:144 | lab-1-hud-06, play-1-hud-06 |
| [ ] | notifications-off | play only | `hud__notifications-off__*` | P | ui/hud/HudScreen.kt:2343 | HudRenders.kt:131 | play-1-hud-06 |
| [ ] | off-route-report | both | `hud__off-route-report__*` | P | ui/hud/HudScreen.kt:2054 | HudRenders.kt:90 | lab-1-hud-07, play-1-hud-06 |
| [ ] | on-foot | lab only | `hud__on-foot__*` | P | ui/hud/HudScreen.kt:2054 | HudRenders.kt:164 | lab-1-hud-07 |
| [ ] | parked-quiet | both | `hud__parked-quiet__*` | P | ui/hud/HudScreen.kt:1353 | HudRenders.kt:50 | lab-1-hud-07, play-1-hud-06 |
| [ ] | patrol-spot-ahead | both | `hud__patrol-spot-ahead__*` | P L | ui/hud/HudScreen.kt:2575 | HudRenders.kt:148 | lab-1-hud-07, play-1-hud-06 |
| [ ] | phone-overheating | both | `hud__phone-overheating__*` | P | ui/hud/HudScreen.kt:2613 | HudRenders.kt:122 | lab-1-hud-07, play-1-hud-06 |
| [ ] | power-saver | both | `hud__power-saver__*` | P | ui/hud/HudScreen.kt:2613 | HudRenders.kt:121 | lab-1-hud-07, play-1-hud-06 |
| [ ] | quiet-ride-empty | both | `hud__quiet-ride-empty__*` | P | ui/hud/HudScreen.kt:136 | GapRenders.kt:64 | lab-1-hud-07, play-1-hud-06 |
| [ ] | r8-and-radio | lab only | `hud__r8-and-radio__*` | P L P130 P200 S SL | ui/hud/HudScreen.kt:355 | HudRenders.kt:171 | lab-1-hud-07 |
| [ ] | r8-bluetooth-off | lab only | `hud__r8-bluetooth-off__*` | P | ui/hud/HudStatusText.kt:26 ; ui/hud/HudScreen.kt:1776 | GapRenders.kt:70 | lab-1-hud-07 |
| [ ] | r8-confirmed | lab only | `hud__r8-confirmed__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:173 | lab-1-hud-07 |
| [ ] | r8-connected | lab only | `hud__r8-connected__*` | P L | ui/hud/HudStatusText.kt:26 ; ui/hud/HudScreen.kt:1776 | HudRenders.kt:169 | lab-1-hud-08 |
| [ ] | r8-error | lab only | `hud__r8-error__*` | P | ui/hud/HudStatusText.kt:26 ; ui/hud/HudScreen.kt:1776 | GapRenders.kt:71 | lab-1-hud-08 |
| [ ] | r8-history-ahead | lab only | `hud__r8-history-ahead__*` | P L | ui/hud/HudScreen.kt:2533 | HudRenders.kt:174 | lab-1-hud-08 |
| [ ] | r8-muted-on-detector | lab only | `hud__r8-muted-on-detector__*` | P | ui/hud/HudScreen.kt:2054 | HudRenders.kt:172 | lab-1-hud-08 |
| [ ] | r8-no-permission | lab only | `hud__r8-no-permission__*` | P | ui/hud/HudStatusText.kt:26 ; ui/hud/HudScreen.kt:1776 | GapRenders.kt:69 | lab-1-hud-08 |
| [ ] | r8-not-paired | lab only | `hud__r8-not-paired__*` | P | ui/hud/HudStatusText.kt:26 ; ui/hud/HudScreen.kt:1776 | GapRenders.kt:68 | lab-1-hud-08 |
| [ ] | r8-searching | lab only | `hud__r8-searching__*` | P | ui/hud/HudStatusText.kt:26 ; ui/hud/HudScreen.kt:1776 | HudRenders.kt:170 | lab-1-hud-08 |
| [ ] | ready | both | `hud__ready__*` | P | ui/hud/HudScreen.kt:2435 | HudRenders.kt:143 | lab-1-hud-08, play-1-hud-06 |
| [ ] | reduced-motion | both | `hud__reduced-motion__*` | P | ui/hud/HudScreen.kt:355 | HudRenders.kt:53 | lab-1-hud-08, play-1-hud-06 |
| [ ] | scan-was-killed | play only | `hud__scan-was-killed__*` | P | ui/hud/HudScreen.kt:2343 | GapRenders.kt:66 | play-1-hud-06 |
| [ ] | scanning-clear | both | `hud__scanning-clear__*` | P L P130 P200 S SL | ui/hud/HudScreen.kt:136 | HudRenders.kt:43 | lab-1-hud-08/09, play-1-hud-07 |
| [ ] | scene | both | `hud__scene__*` | P L | ui/hud/HudScreen.kt:2510 | HudRenders.kt:140 | lab-1-hud-09, play-1-hud-07 |
| [ ] | seen-before | lab only | `hud__seen-before__*` | P L | ui/hud/HudScreen.kt:2054 | HudRenders.kt:160 | lab-1-hud-09 |
| [ ] | several | both | `hud__several__*` | play: P L P130 P200 S SL; lab: P L P130 P200 S SL small-f130 small-f200 phone-land-f130 phone-land-f200 | ui/hud/HudScreen.kt:2054 | HudRenders.kt:88 | lab-1-hud-09, lab-7-full-matrix-01, play-1-hud-07 |
| [ ] | sources-off | both | `hud__sources-off__*` | P | ui/hud/HudStatusText.kt:26 ; ui/hud/HudScreen.kt:1776 | GapRenders.kt:60 | lab-1-hud-09, play-1-hud-08 |
| [ ] | voice-missing | play only | `hud__voice-missing__*` | P | ui/hud/HudScreen.kt:2343 | HudRenders.kt:130 | play-1-hud-08 |
| [ ] | what-is-it-button | both | `hud__what-is-it-button__*` | P | ui/hud/HudScreen.kt:2599 | HudRenders.kt:157 | lab-1-hud-09, play-1-hud-08 |
| [ ] | wifi-off | both | `hud__wifi-off__*` | P L | ui/hud/HudScreen.kt:2343 | HudRenders.kt:114 | lab-1-hud-10, play-1-hud-08 |
| [ ] | wifi-slow | both | `hud__wifi-slow__*` | P L | ui/hud/HudScreen.kt:1615 ; ui/hud/HudScreen.kt:2343 | HudRenders.kt:115 | lab-1-hud-10, play-1-hud-08 |
| [ ] | worst-case | both | `hud__worst-case__*` | play: P L P130 P200 S SL; lab: P L P130 P200 S SL small-f130 small-f200 phone-land-f130 phone-land-f200 | ui/hud/HudScreen.kt:2343 | HudRenders.kt:123 | lab-1-hud-10, lab-7-full-matrix-01, play-1-hud-08 |

## Threat detail sheet (6 states)

| Done | State | Flavor | Render name (`screen__state__config`) | Configs | Source | Fixture | Sheet |
|---|---|---|---|---|---|---|---|
| [ ] | aircraft | both | `detail__aircraft__*` | P | ui/hud/ThreatDetailSheet.kt:33 | HudRenders.kt:193 | lab-2-detail-dialog-firstrun-01, play-2-detail-dialog-firstrun-01 |
| [ ] | camera | both | `detail__camera__*` | P L | ui/hud/ThreatDetailSheet.kt:33 | HudRenders.kt:191 | lab-2-detail-dialog-firstrun-01, play-2-detail-dialog-firstrun-01 |
| [ ] | crowd | both | `detail__crowd__*` | P | ui/hud/ThreatDetailSheet.kt:33 | HudRenders.kt:192 | lab-2-detail-dialog-firstrun-01, play-2-detail-dialog-firstrun-01 |
| [ ] | patrol | both | `detail__patrol__*` | P L P130 P200 S SL | ui/hud/ThreatDetailSheet.kt:33 | HudRenders.kt:189 | lab-2-detail-dialog-firstrun-01, play-2-detail-dialog-firstrun-01 |
| [ ] | r8 | lab only | `detail__r8__*` | P | ui/hud/ThreatDetailSheet.kt:33 | HudRenders.kt:204 | lab-2-detail-dialog-firstrun-01 |
| [ ] | router | both | `detail__router__*` | P | ui/hud/ThreatDetailSheet.kt:33 | HudRenders.kt:190 | lab-2-detail-dialog-firstrun-01, play-2-detail-dialog-firstrun-01 |

## Dialogs raised from the HUD / shell (5 states)

| Done | State | Flavor | Render name (`screen__state__config`) | Configs | Source | Fixture | Sheet |
|---|---|---|---|---|---|---|---|
| [ ] | keep-running | both | `dialog__keep-running__*` | P L P200 S | ui/hud/NewUserGuides.kt:86 | HudRenders.kt:199 | lab-2-detail-dialog-firstrun-01, play-2-detail-dialog-firstrun-01 |
| [ ] | permission-blocked | both | `dialog__permission-blocked__*` | P P200 S | MainActivity.kt:278 | GapRenders.kt:102 | lab-2-detail-dialog-firstrun-02, play-2-detail-dialog-firstrun-01/02 |
| [ ] | permission-needed | both | `dialog__permission-needed__*` | P P200 S | MainActivity.kt:278 | GapRenders.kt:103 | lab-2-detail-dialog-firstrun-02, play-2-detail-dialog-firstrun-02 |
| [ ] | permission-still-denied | both | `dialog__permission-still-denied__*` | P | MainActivity.kt:278 | GapRenders.kt:104 | lab-2-detail-dialog-firstrun-02, play-2-detail-dialog-firstrun-02 |
| [ ] | wifi-speed | both | `dialog__wifi-speed__*` | P L P200 | ui/hud/HudScreen.kt:2641 | HudRenders.kt:194 | lab-2-detail-dialog-firstrun-02, play-2-detail-dialog-firstrun-02 |

## First run (play only) (10 states)

| Done | State | Flavor | Render name (`screen__state__config`) | Configs | Source | Fixture | Sheet |
|---|---|---|---|---|---|---|---|
| [ ] | 1-welcome-01 | play only | `first-run__1-welcome-01__*` | P L P130 P200 S SL | ui/onboarding/FirstRunScreen.kt:63 | PageRenders.kt | play-2-detail-dialog-firstrun-02 |
| [ ] | 1-welcome-02 | play only | `first-run__1-welcome-02__*` | L P200 SL | ui/onboarding/FirstRunScreen.kt:63 | PageRenders.kt | play-2-detail-dialog-firstrun-02/03 |
| [ ] | 2-data-01 | play only | `first-run__2-data-01__*` | P L P130 P200 S SL | ui/onboarding/FirstRunScreen.kt:63 | PageRenders.kt | play-2-detail-dialog-firstrun-03 |
| [ ] | 2-data-02 | play only | `first-run__2-data-02__*` | P L P130 P200 S SL | ui/onboarding/FirstRunScreen.kt:63 | PageRenders.kt | play-2-detail-dialog-firstrun-03 |
| [ ] | 2-data-03 | play only | `first-run__2-data-03__*` | L P130 P200 S SL | ui/onboarding/FirstRunScreen.kt:63 | PageRenders.kt | play-2-detail-dialog-firstrun-03/04 |
| [ ] | 2-data-04 | play only | `first-run__2-data-04__*` | L P200 S SL | ui/onboarding/FirstRunScreen.kt:63 | PageRenders.kt | play-2-detail-dialog-firstrun-04 |
| [ ] | 2-data-05 | play only | `first-run__2-data-05__*` | P200 SL | ui/onboarding/FirstRunScreen.kt:63 | PageRenders.kt | play-2-detail-dialog-firstrun-04 |
| [ ] | 2-data-06 | play only | `first-run__2-data-06__*` | SL | ui/onboarding/FirstRunScreen.kt:63 | PageRenders.kt | play-2-detail-dialog-firstrun-04 |
| [ ] | 3-permissions-01 | play only | `first-run__3-permissions-01__*` | P L P130 P200 S SL | ui/onboarding/FirstRunScreen.kt:63 | PageRenders.kt | play-2-detail-dialog-firstrun-04/05 |
| [ ] | 3-permissions-02 | play only | `first-run__3-permissions-02__*` | SL | ui/onboarding/FirstRunScreen.kt:63 | PageRenders.kt | play-2-detail-dialog-firstrun-05 |

## Map (7 states)

| Done | State | Flavor | Render name (`screen__state__config`) | Configs | Source | Fixture | Sheet |
|---|---|---|---|---|---|---|---|
| [ ] | busy | both | `map__busy__*` | play: P L P130 P200 S SL; lab: P L P130 P200 S SL phone-land-f200 | ui/map/RadarMapScreen.kt:120 | PageRenders.kt:31 | lab-3-map-logs-01, lab-7-full-matrix-01, play-3-map-logs-01 |
| [ ] | clear | both | `map__clear__*` | P L | ui/map/RadarMapScreen.kt:120 | PageRenders.kt:32 | lab-3-map-logs-01, play-3-map-logs-01 |
| [ ] | history | both | `map__history__*` | P L | ui/map/RadarMapScreen.kt:497 | PageRenders.kt:33 | lab-3-map-logs-01, play-3-map-logs-01 |
| [ ] | marker-bubble | both | `map__marker-bubble__*` | P | ui/map/RadarMapScreen.kt:689 | GapRenders.kt:179 | lab-3-map-logs-01, play-3-map-logs-01 |
| [ ] | no-key | play only | `map__no-key__*` | P | ui/map/RadarMapScreen.kt:425 | PageRenders.kt:48 | play-3-map-logs-01 |
| [ ] | trip | both | `map__trip__*` | P | ui/map/RadarMapScreen.kt:120 | PageRenders.kt:41 | lab-3-map-logs-01, play-3-map-logs-01 |
| [ ] | waiting-for-gps | both | `map__waiting-for-gps__*` | P | ui/map/RadarMapScreen.kt:410 | PageRenders.kt:46 | lab-3-map-logs-01, play-3-map-logs-01 |

## Logs: sightings, lockouts, trips, encounter review (15 states)

| Done | State | Flavor | Render name (`screen__state__config`) | Configs | Source | Fixture | Sheet |
|---|---|---|---|---|---|---|---|
| [ ] | clear-dialog | both | `logs__clear-dialog__*` | P | ui/logs/SightingsLogScreen.kt:315 | PageRenders.kt:71 | lab-3-map-logs-01, play-3-map-logs-02 |
| [ ] | encounter-review | both | `logs__encounter-review__*` | P L P200 S | ui/logs/EncounterReviewSheet.kt:81 | PageRenders.kt:88 | lab-3-map-logs-02, play-3-map-logs-02 |
| [ ] | export-menu | both | `logs__export-menu__*` | P | ui/logs/SightingsLogScreen.kt:193 | PageRenders.kt:70 | lab-3-map-logs-02, play-3-map-logs-02 |
| [ ] | lockout-delete-dialog | both | `logs__lockout-delete-dialog__*` | P | ui/logs/SightingsLogScreen.kt:347 | PageRenders.kt:80 | lab-3-map-logs-02, play-3-map-logs-02 |
| [ ] | lockout-suggestions | both | `logs__lockout-suggestions__*` | P | ui/logs/SightingsLogScreen.kt:631 | PageRenders.kt:73 | lab-3-map-logs-02, play-3-map-logs-02 |
| [ ] | lockouts | both | `logs__lockouts__*` | P L P200 S | ui/logs/SightingsLogScreen.kt:507 | PageRenders.kt:72 | lab-3-map-logs-02, play-3-map-logs-02 |
| [ ] | lockouts-empty | both | `logs__lockouts-empty__*` | P | ui/logs/SightingsLogScreen.kt:577 | PageRenders.kt:79 | lab-3-map-logs-02, play-3-map-logs-02 |
| [ ] | review-marked-not-police | both | `logs__review-marked-not-police__*` | P | ui/logs/EncounterReviewSheet.kt:81 | GapRenders.kt:167 | lab-3-map-logs-02, play-3-map-logs-02 |
| [ ] | review-marked-police | both | `logs__review-marked-police__*` | P | ui/logs/EncounterReviewSheet.kt:81 | GapRenders.kt:166 | lab-3-map-logs-02, play-3-map-logs-02 |
| [ ] | review-while-driving | both | `logs__review-while-driving__*` | P | ui/logs/EncounterReviewSheet.kt:81 | GapRenders.kt:168 | lab-3-map-logs-02, play-3-map-logs-02 |
| [ ] | sightings | both | `logs__sightings__*` | play: P L P130 P200 S SL; lab: P L P130 P200 S SL small-f130 small-f200 | ui/logs/SightingsLogScreen.kt:398 | PageRenders.kt:68 | lab-3-map-logs-02/03, lab-7-full-matrix-01, play-3-map-logs-02/03 |
| [ ] | sightings-empty | both | `logs__sightings-empty__*` | P L | ui/logs/SightingsLogScreen.kt:577 | PageRenders.kt:69 | lab-3-map-logs-03, play-3-map-logs-03 |
| [ ] | trips | both | `logs__trips__*` | P L P200 S | ui/logs/TripsPanel.kt:52 | PageRenders.kt:85 | lab-3-map-logs-03, play-3-map-logs-03 |
| [ ] | trips-empty | both | `logs__trips-empty__*` | P | ui/logs/TripsPanel.kt:52 | PageRenders.kt:86 | lab-3-map-logs-03, play-3-map-logs-03 |
| [ ] | trips-recorder-off | both | `logs__trips-recorder-off__*` | P | ui/logs/TripsPanel.kt:52 | PageRenders.kt:87 | lab-3-map-logs-03, play-3-map-logs-03 |

## Setup: sections and dialogs (30 states)

| Done | State | Flavor | Render name (`screen__state__config`) | Configs | Source | Fixture | Sheet |
|---|---|---|---|---|---|---|---|
| [ ] | about-and-privacy | play only | `setup__about-and-privacy__*` | P L S | ui/settings/SettingsAndSignaturesScreen.kt:2308 | PageRenders.kt:150 | play-4-setup-01 |
| [ ] | add-rule | lab only | `setup__add-rule__*` | P P200 S | ui/settings/SettingsAndSignaturesScreen.kt:1791 | PageRenders.kt:133 | lab-4-setup-01 |
| [ ] | all | both | `setup__all-NN__*` | P P200 | ui/settings/SettingsAndSignaturesScreen.kt:122 | PageRenders.kt:113 | lab-4-setup-01/02/03, play-4-setup-01/02 |
| [ ] | all-switched-on | both | `setup__all-switched-on-NN__*` | P | ui/settings/SettingsAndSignaturesScreen.kt:122 | PageRenders.kt:114 | lab-4-setup-03, play-4-setup-02/03 |
| [ ] | audio-and-filtering | both | `setup__audio-and-filtering__*` | P L S | ui/settings/SettingsAndSignaturesScreen.kt:422 | PageRenders.kt:150 | lab-4-setup-03, play-4-setup-03 |
| [ ] | backup | both | `setup__backup__*` | P L S | ui/settings/SettingsAndSignaturesScreen.kt:2367 | PageRenders.kt:150 | lab-4-setup-04, play-4-setup-03 |
| [ ] | car-automation | both | `setup__car-automation__*` | P L S | ui/settings/SettingsAndSignaturesScreen.kt:1164 | PageRenders.kt:150 | lab-4-setup-04, play-4-setup-04 |
| [ ] | car-picker | both | `setup__car-picker__*` | P | ui/settings/SettingsAndSignaturesScreen.kt:1442 | PageRenders.kt:125 | lab-4-setup-04, play-4-setup-04 |
| [ ] | car-picker-empty | both | `setup__car-picker-empty__*` | P | ui/settings/SettingsAndSignaturesScreen.kt:1442 | GapRenders.kt:110 | lab-4-setup-04, play-4-setup-04 |
| [ ] | crowd-consent | both | `setup__crowd-consent__*` | P L P200 S | ui/onboarding/SharingDialogs.kt:34 | PageRenders.kt:116 | lab-4-setup-04, play-4-setup-04 |
| [ ] | crowd-reports | both | `setup__crowd-reports__*` | P L S | ui/settings/SettingsAndSignaturesScreen.kt:664 | PageRenders.kt:150 | lab-4-setup-04, play-4-setup-04 |
| [ ] | custom-rule-row | lab only | `setup__custom-rule-row__*` | P | ui/settings/SettingsAndSignaturesScreen.kt:1696 | GapRenders.kt:135 | lab-4-setup-04 |
| [ ] | delete-drive-logs-dialog | lab only | `setup__delete-drive-logs-dialog__*` | P | ui/settings/SettingsAndSignaturesScreen.kt:992 | GapRenders.kt:149 | lab-4-setup-04 |
| [ ] | delete-location-data | play only | `setup__delete-location-data__*` | P | ui/settings/SettingsAndSignaturesScreen.kt:2308 | PageRenders.kt:141 | play-4-setup-04 |
| [ ] | delete-rule-dialog | lab only | `setup__delete-rule-dialog__*` | P | ui/settings/SettingsAndSignaturesScreen.kt:1115 | GapRenders.kt:141 | lab-4-setup-05 |
| [ ] | direction-and-ranging | lab only | `setup__direction-and-ranging__*` | P L S | ui/settings/SettingsAndSignaturesScreen.kt:818 | PageRenders.kt:150 | lab-4-setup-05 |
| [ ] | display | both | `setup__display__*` | P L S | ui/settings/SettingsAndSignaturesScreen.kt:1299 | PageRenders.kt:150 | lab-4-setup-05, play-4-setup-04 |
| [ ] | drive-history | both | `setup__drive-history__*` | P L S | ui/settings/SettingsAndSignaturesScreen.kt:2110 | PageRenders.kt:150 | lab-4-setup-05, play-4-setup-04/05 |
| [ ] | field-diagnostics | lab only | `setup__field-diagnostics__*` | P L S | ui/settings/SettingsAndSignaturesScreen.kt:961 | PageRenders.kt:150 | lab-4-setup-05 |
| [ ] | floating-mini-hud | both | `setup__floating-mini-hud__*` | P L S | ui/settings/SettingsAndSignaturesScreen.kt:322 | PageRenders.kt:150 | lab-4-setup-05/06, play-4-setup-05 |
| [ ] | import-profile | both | `setup__import-profile__*` | P P200 S | ui/settings/SettingsAndSignaturesScreen.kt:2424 | GapRenders.kt:122 | lab-4-setup-06, play-4-setup-05 |
| [ ] | licenses | both | `setup__licenses__*` | P L P200 S | ui/settings/LicensesDialog.kt:109 | PageRenders.kt:122 | lab-4-setup-06, play-4-setup-05 |
| [ ] | location-disclosure | both | `setup__location-disclosure__*` | P L P200 S | ui/onboarding/SharingDialogs.kt:39 | PageRenders.kt:119 | lab-4-setup-06, play-4-setup-05 |
| [ ] | permissions-missing | both | `setup__permissions-missing__*` | P | ui/settings/SettingsAndSignaturesScreen.kt:188 | PageRenders.kt:115 | lab-4-setup-06, play-4-setup-05 |
| [ ] | police-aircraft | both | `setup__police-aircraft__*` | P L S | ui/settings/SettingsAndSignaturesScreen.kt:743 | PageRenders.kt:150 | lab-4-setup-06, play-4-setup-05/06 |
| [ ] | router-filters | both | `setup__router-filters__*` | P L S | ui/settings/SettingsAndSignaturesScreen.kt:630 | PageRenders.kt:150 | lab-4-setup-06/07, play-4-setup-06 |
| [ ] | signatures | both | `setup__signatures__*` | P L S | ui/settings/SettingsAndSignaturesScreen.kt:1042 | PageRenders.kt:150 | lab-4-setup-07, play-4-setup-06 |
| [ ] | status-bar-and-watch | both | `setup__status-bar-and-watch__*` | P L S | ui/settings/SettingsAndSignaturesScreen.kt:1344 | PageRenders.kt:150 | lab-4-setup-07, play-4-setup-06 |
| [ ] | voice | both | `setup__voice__*` | P L S | ui/settings/SettingsAndSignaturesScreen.kt:2169 | PageRenders.kt:150 | lab-4-setup-07, play-4-setup-06 |
| [ ] | voice-menu | both | `setup__voice-menu__*` | P | ui/settings/SettingsAndSignaturesScreen.kt:2169 | GapRenders.kt:116 | lab-4-setup-07, play-4-setup-06 |

## Floating mini HUD (View, not Compose) (11 states)

| Done | State | Flavor | Render name (`screen__state__config`) | Configs | Source | Fixture | Sheet |
|---|---|---|---|---|---|---|---|
| [ ] | aircraft | both | `mini-hud__aircraft__*` | P | ui/overlay/FloatingMiniHudController.kt:77 ; ui/overlay/FloatingOverlayPolicy.kt:84 | SystemRenders.kt:60 | lab-5-system-01, play-5-system-01 |
| [ ] | area-activity | both* | `mini-hud__area-activity__*` | P | ui/overlay/FloatingMiniHudController.kt:77 ; ui/overlay/FloatingOverlayPolicy.kt:84 | SystemRenders.kt:61 | lab-5-system-01, play-5-system-01 |
| [ ] | behind | both | `mini-hud__behind__*` | P | ui/overlay/FloatingMiniHudController.kt:77 ; ui/overlay/FloatingOverlayPolicy.kt:84 | SystemRenders.kt:57 | lab-5-system-01, play-5-system-01 |
| [ ] | beside | both | `mini-hud__beside__*` | P | ui/overlay/FloatingMiniHudController.kt:77 ; ui/overlay/FloatingOverlayPolicy.kt:84 | SystemRenders.kt:56 | lab-5-system-01, play-5-system-01 |
| [ ] | camera | both | `mini-hud__camera__*` | P | ui/overlay/FloatingMiniHudController.kt:77 ; ui/overlay/FloatingOverlayPolicy.kt:84 | SystemRenders.kt:58 | lab-5-system-01, play-5-system-01 |
| [ ] | clear | both | `mini-hud__clear__*` | P L | ui/overlay/FloatingMiniHudController.kt:77 ; ui/overlay/FloatingOverlayPolicy.kt:84 | SystemRenders.kt:54 | lab-5-system-01, play-5-system-01 |
| [ ] | crowd | both | `mini-hud__crowd__*` | P | ui/overlay/FloatingMiniHudController.kt:77 ; ui/overlay/FloatingOverlayPolicy.kt:84 | SystemRenders.kt:59 | lab-5-system-01, play-5-system-01 |
| [ ] | muted | both | `mini-hud__muted__*` | P | ui/overlay/FloatingMiniHudController.kt:77 ; ui/overlay/FloatingOverlayPolicy.kt:84 | SystemRenders.kt:62 | lab-5-system-01, play-5-system-01 |
| [ ] | muted-all | both | `mini-hud__muted-all__*` | P | ui/overlay/FloatingMiniHudController.kt:77 ; ui/overlay/FloatingOverlayPolicy.kt:84 | GapRenders.kt:192 | lab-5-system-01, play-5-system-01 |
| [ ] | patrol | both | `mini-hud__patrol__*` | P L P130 P200 S SL | ui/overlay/FloatingMiniHudController.kt:77 ; ui/overlay/FloatingOverlayPolicy.kt:84 | SystemRenders.kt:55 | lab-5-system-01, play-5-system-01 |
| [ ] | r8 | lab only | `mini-hud__r8__*` | P | ui/overlay/FloatingMiniHudController.kt:77 ; ui/overlay/FloatingOverlayPolicy.kt:84 | SystemRenders.kt:63 | lab-5-system-02 |

## Home screen widget (RemoteViews) (4 states)

| Done | State | Flavor | Render name (`screen__state__config`) | Configs | Source | Fixture | Sheet |
|---|---|---|---|---|---|---|---|
| [ ] | alert | both | `widget__alert__*` | P P200 | service/QuickWidget.kt:16 ; res/layout/widget_quick.xml:1 | SystemRenders.kt:87 | lab-5-system-02, play-5-system-02 |
| [ ] | armed | both | `widget__armed__*` | P P200 | service/QuickWidget.kt:16 ; res/layout/widget_quick.xml:1 | SystemRenders.kt:86 | lab-5-system-02, play-5-system-02 |
| [ ] | muted | both | `widget__muted__*` | P | service/QuickWidget.kt:16 ; res/layout/widget_quick.xml:1 | GapRenders.kt:202 | lab-5-system-02, play-5-system-02 |
| [ ] | off | both | `widget__off__*` | P P200 | service/QuickWidget.kt:16 ; res/layout/widget_quick.xml:1 | SystemRenders.kt:85 | lab-5-system-02, play-5-system-02 |

## Notifications (system templates) (9 states)

| Done | State | Flavor | Render name (`screen__state__config`) | Configs | Source | Fixture | Sheet |
|---|---|---|---|---|---|---|---|
| [ ] | auto-stopped | both | `notification__auto-stopped__*` | P P200 | service/CarBluetoothReceiver.kt:48 | SystemRenders.kt:122 | lab-5-system-02, play-5-system-02 |
| [ ] | car-connected | both | `notification__car-connected__*` | P P200 | service/CarBluetoothReceiver.kt:48 | SystemRenders.kt:121 | lab-5-system-02, play-5-system-02 |
| [ ] | no-gps-warning | both | `notification__no-gps-warning__*` | P | service/SentinelScanService.kt:2521 | GapRenders.kt:205 | lab-5-system-02, play-5-system-02 |
| [ ] | scan-aircraft | both | `notification__scan-aircraft__*` | P | service/SentinelScanService.kt:2722 ; service/SentinelScanService.kt:2747 | GapRenders.kt:204 | lab-5-system-02, play-5-system-02 |
| [ ] | scan-alert | both | `notification__scan-alert__*` | P P200 | service/SentinelScanService.kt:2722 ; service/SentinelScanService.kt:2747 | SystemRenders.kt:119 | lab-5-system-02, play-5-system-02 |
| [ ] | scan-area-activity | both* | `notification__scan-area-activity__*` | P P200 | service/SentinelScanService.kt:2722 ; service/SentinelScanService.kt:2747 | SystemRenders.kt:120 | lab-5-system-02, play-5-system-02 |
| [ ] | scan-armed | both | `notification__scan-armed__*` | P P200 | service/SentinelScanService.kt:2722 ; service/SentinelScanService.kt:2747 | SystemRenders.kt:118 | lab-5-system-03, play-5-system-02/03 |
| [ ] | scan-muted | both | `notification__scan-muted__*` | P | service/SentinelScanService.kt:2722 ; service/SentinelScanService.kt:2747 | GapRenders.kt:203 | lab-5-system-03, play-5-system-03 |
| [ ] | watch-buzz | both | `notification__watch-buzz__*` | P | service/SentinelScanService.kt:2798 | GapRenders.kt:213 | lab-5-system-03, play-5-system-03 |

## Launcher and shortcut icons (2 states)

| Done | State | Flavor | Render name (`screen__state__config`) | Configs | Source | Fixture | Sheet |
|---|---|---|---|---|---|---|---|
| [ ] | launcher | both | `icon__launcher__*` | P | app/src/main/AndroidManifest.xml:1 | SystemRenders.kt:136 | lab-5-system-03, play-5-system-03 |
| [ ] | shortcuts | both | `icon__shortcuts__*` | P | AppShortcuts.kt:18 | GapRenders.kt:220 | lab-5-system-03, play-5-system-03 |

## Motion frames (radar sweep, alert pulse) (2 states)

| Done | State | Flavor | Render name (`screen__state__config`) | Configs | Source | Fixture | Sheet |
|---|---|---|---|---|---|---|---|
| [ ] | alert | both | `motion__alert-f00..f07__phone` | P | ui/hud/HudScreen.kt:943 | HudRenders.kt:209 | lab-6-motion-01, play-6-motion-01 |
| [ ] | scanning | both | `motion__scanning-f00..f07__phone` | P | ui/hud/HudScreen.kt:943 | HudRenders.kt:208 | lab-6-motion-01, play-6-motion-01 |

## Exists but is not rendered

Check these by hand or add a fixture before calling a redesign complete.

| Surface or state | Flavor | Source | Why not |
|---|---|---|---|
| Runtime permission dialogs, overlay / battery / developer settings screens | both | MainActivity.kt:204 | Drawn by Android |
| File pickers (profile export/import) and share sheet (logs, drive log) | both (drive log: lab) | ui/settings/SettingsAndSignaturesScreen.kt:2367 | Drawn by Android |
| Toasts (mute, lockout, export, clear, mini HUD mute) | both | MainActivity.kt:148 ; ui/logs/SightingsLogScreen.kt:211 ; ui/overlay/FloatingMiniHudController.kt:288 | Not captured by the harness |
| Quick Settings tile: scan (off, scanning, muted, alert) | both | service/ScanTileService.kt:24 | Drawn by System UI |
| Quick Settings tile: lock out threat (inactive, active with name) | both | service/LockoutTileService.kt:16 | Drawn by System UI |
| Launcher long-press shortcut menu (only the icons are rendered) | both | AppShortcuts.kt:18 | Drawn by the launcher |
| Android 16 status-bar Live Update chip; its "ALLOW" row in Setup | lab | service/LiveAlerts.kt:17 | Needs API 36; harness is SDK 35 |
| Watch notification as shown on a watch | both | service/SentinelScanService.kt:2798 | Phone template only is rendered |
| System splash screen | both | res/values/themes.xml:1 | Drawn by Android |
| TEST alert fired from the HUD | both | ui/hud/HudScreen.kt:1761 | No fixture |
| HUD at night with no alert (`hud__night` has one) | both | ui/display/DisplayCare.kt:20 | No fixture |
| HUD just after STOP, with the last speed, heading and Quiet Ride badge | both | service/SentinelScanService.kt:2437 | No fixture |
| HUD in "Visual Only" mode or with alert volume 0 | both | engine/audio/SentinelAudioEngine.kt:360 | No fixture; looks normal today |
| HUD during Quiet Ride with an alert; with an alert whose kind is switched off in Setup | both | engine/audio/SentinelAudioEngine.kt:360 ; engine/intelligence/ThreatFusionEngine.kt:811 | No fixture |
| HUD: camera remembered from earlier drives, not heard now | both | engine/intelligence/KnownSiteIndex.kt:196 | No fixture |
| HUD: radio with a bearing but wide doubt (drawn as a wedge); fast closing | both | ui/hud/HudScreen.kt:1195 | No fixture |
| HUD: POLICE SCENE • OFFICERS OUT; a custom rule with a very long name | lab | ui/hud/HudScreen.kt:2510 | No fixture |
| Detail sheet: custom rule, remembered camera, alert ending while it is open | both (custom rule: lab) | ui/hud/ThreatDetailSheet.kt:33 | No fixture |
| Map: GPS lost, offline, not scanning with a known position, no location permission, history loading or empty | both | ui/map/RadarMapScreen.kt:120 | No fixture |
| Mini HUD: direction unknown, moving with you, R8 muted on the detector | both (R8: lab) | ui/overlay/FloatingOverlayPolicy.kt:84 | No fixture |
| Widget and start tile during area activity (they say "Scanning, all clear" and "Scanning") | play | service/QuickControls.kt:26 | No fixture |
| Widget at 130 dp wide, and in landscape | both | res/layout/widget_quick.xml:1 | Only three wider sizes |
| Voice menu with installed voices (only "System default") | both | ui/settings/SettingsAndSignaturesScreen.kt:2169 | Robolectric has no voices |
| Car picker when the Bluetooth permission is missing | both | ui/settings/SettingsAndSignaturesScreen.kt:1442 | No fixture |
| Map: real tiles, history filtered by kind or time, lockout bubbles | both | ui/map/RadarMapScreen.kt:120 | Demo tiles; no fixture |
| Real brightness boost and burn-in shift | both | ui/display/DisplayCare.kt:1 | Window effect, not in a picture |
| Screen and sheet transitions, ripples, keyboard | both | - | Still pictures only |
| Rest of the full matrix (L and S at font 1.3 / 2.0) | both | RenderConfig.kt | Only with `tools/render.sh --full`; lab has a sample in sheet lab-7-full-matrix, play has none |

Lab also has no visible LAB mark today, so that mark has no "before" render.

## Pictures that show what cannot happen

The fixtures set these states by hand. Do not design for them, and do not take them as evidence.

| Picture | What is wrong |
|---|---|
| `lab/` `hud__area-activity`, `hud__area-activity-with-alert`, `mini-hud__area-activity`, `notification__scan-area-activity`, the area strip in `hud__worst-case` | Only play has area activity |
| `lab/hud__alert-range-hidden` | Lab always shows the distance |
| `play/hud__alert-range-hidden` | Shows 63 MPH; the range is hidden only below 10 mph or without a fresh fix |
| `play/hud__gps-lost`, `play/hud__worst-case` | Show "~450 ft" for a patrol car; without a fresh fix play hides it |
| `hud__alert-crowd-low`, `hud__alert-aircraft-low` | Driver reports and aircraft are only ever HIGH or MEDIUM |
| `lab/hud__alert-radar-band-medium`, `lab/hud__alert-radar-band-low` | R8 alerts are always HIGH. The low one is still the only picture of `R8 Laser` |
