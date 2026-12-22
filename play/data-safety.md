# Data safety form (Play Console > App content > Data safety)

Answers for the `play` build. **Before every release, check them against the app**: any new network call or permission changes this form. Google's definitions: "collected" means sent off the device by the app; "shared" means passed to a third party, including another app on the phone.

## Every way data leaves the phone

| # | Code | Sent | To | Default | On the form |
| --- | --- | --- | --- | --- | --- |
| 1 | `engine/aircraft/AdsbAircraftClient.kt` | Position rounded to 0.03° (at least 3 km², Google's line for "approximate"), radius, optional user key | `api.adsb.lol` (HTTPS). The `lab` fallback, airplanes.live, is off in `play` | On unless switched off on the first-run page | Approximate location: collected, shared |
| 2 | `ui/map/MapTiles.kt` | Tile coordinates of the visible map, API key of the app | `tiles.stadiamaps.com` (HTTPS) | Only while the Map screen is open | **Precise** location: collected, shared. The map opens at street level centered on the user, and one tile covers about 1 km², under the 3 km² line |
| 3 | `engine/location/CurrentRoadResolver.kt` (Android `Geocoder`) | Precise position | The phone's address service (Google on most phones) | Off: runs only while Crowd reports and their Same-Road filter are on, and only after a plug-in has answered | Precise location: collected, shared |
| 4 | `engine/crowd/AndroidSabreTransport.kt` | Precise position, radius, app name | A plug-in app the user installed, by broadcast on the phone | Off. The app explains this and asks each time it is turned on | Precise location: shared |
| 5 | `ui/logs/SightingsLogScreen.kt` (exports), backup file | What the user picks | Where the user saves or shares it | Only on a tap | Not declared: user-initiated |
| 6 | Android's own backup and device transfer (`res/xml/backup_rules.xml`, `data_extraction_rules.xml`) | App settings. Left out: the history database, and the file with the car's name and address, the Wi-Fi names marked "not police" and the adsb.lol key | The user's own Google account or new phone | Follows the user's Android backup setting | Not declared: done by Android for the user, and we receive nothing |

There is no analytics, advertising, crash-reporting or account code, and no server of our own.

## Answers, in the order of the form

1. **Does your app collect or share any of the required user data types?** Yes
2. **Is all of the user data collected by your app encrypted in transit?** Yes (rows 1 to 3 use HTTPS; row 4 stays on the phone)
3. **Which account creation methods does your app support?** My app does not allow users to create an account
4. **Do you provide a way for users to request that their data is deleted?** Answer **No**: we hold no user data, so there is nothing for us to delete on request. In-app deletion covers what is on the phone and is described in the privacy policy.

**Data types:** tick only **Location > Approximate location** and **Location > Precise location**.

| Question | Approximate location | Precise location |
| --- | --- | --- |
| Collected, shared or both? | Both | Both |
| Processed ephemerally? | No (we cannot vouch for how long the services keep it) | No |
| Required, or can users choose? | Users can choose (Aircraft alerts switch) | Users can choose (Crowd reports are off by default; the map is optional) |
| Why is it collected? | App functionality | App functionality |
| Why is it shared? | App functionality | App functionality |

## Types considered and not declared

- **Device or other IDs:** Bluetooth and Wi-Fi identifiers of nearby devices are matched and stored on the phone. The app never sends them, and the files that hold them are left out of Android's backup (row 6). They leave the phone only in a file that the user exports.
- **Spoken alerts:** handed to the phone's speech engine, with voices that work without a network only (`engine/audio/OfflineVoice.kt`). If there is none, alerts have tones only.
- **App activity, diagnostics:** not collected. Google's own Android vitals is not collection by the app.
- **IP address:** seen by services 1 to 3 as part of any connection, and not used by us to work out location.

## Must match

`docs/privacy-policy.md`, the first-run page and later dialogs (`ui/onboarding/FirstRunScreen.kt`, `SharingDialogs.kt`) and the store description. If one changes, change all four.
