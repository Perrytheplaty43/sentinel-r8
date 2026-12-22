# App content: every form

Play Console > your app > **Policy and programs > App content** (the menu name moves; search "App content"). Work from top to bottom. Forms not listed here: read them and answer truthfully; if one is unclear, ask before submitting.

| Form | Answer |
| --- | --- |
| **Privacy policy** | `https://perrytheplaty43.github.io/sentinel-r8/privacy-policy.html` (open it first in a private window; it must load and hold no `[PLACEHOLDER]`) |
| **App access** | "All functionality is available without special access". Then paste the note from `reviewer-access.md` if there is a field for instructions |
| **Ads** | No, my app does not contain ads |
| **Content rating** | See `content-rating.md` |
| **Target audience** | **18 and over** only. The store listing does not appeal to children |
| **Data safety** | See `data-safety.md` |
| **Government apps** | No |
| **Financial features** | My app doesn't provide any financial features |
| **Health** | My app does not have any health features |
| **News** | No, not a news app |
| **Advertising ID** | No, the app does not use it (the permission is not in the manifest) |
| **Foreground service permissions** | See `fgs-declarations.md` (type: location) |
| **Precise location** | Use case **Live tracking**. The text is below. The form opens in December 2026 and every app that requests precise location must complete it by **2027-01-27** (Console offers a 60-day extension) |
| **Background location** | Not shown: the app does not request `ACCESS_BACKGROUND_LOCATION`. If the **background** form appears, something is wrong with the bundle: stop. The precise-location form above is expected |

## Precise location: what to enter

Source: [Google's help page](https://support.google.com/googleplay/android-developer/answer/17033915?hl=en). Read the questions as Console shows them; the form is new. The rule about Android's location button is for apps that target API 37 or higher. This one targets 36.

> While the user drives, the app continuously shows their speed, tells whether an alert is ahead or behind and how far away it is, and recognizes places the user has muted, which are about 150 meters in radius. Approximate location covers an area of about 3 square kilometers, which is too coarse for any of this. Android also gives Wi-Fi and Bluetooth scan results only to apps that hold precise location, so without it the app would hear nothing. Location is used only during a scan that the user starts and while the app's map is open. The app does not request background location.

## Store settings

- **App category:** Auto & Vehicles. **Tags:** pick only ones that fit, for example Driving or Vehicles.
- **Contact details:** the email is public. Use an address made for this app. Phone and website are optional.
- **Price:** free. **Countries:** United States only, on **every** track (each track has its own list).

## Permissions, and why each is needed

| Permission | Feature |
| --- | --- |
| `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` | Speed, direction, muted places; Android also requires it for Wi-Fi and Bluetooth scans |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION` | The scan while a navigation app is on screen |
| `BLUETOOTH_SCAN` | Hearing equipment signals |
| `BLUETOOTH_CONNECT` | Asked for only when the user picks their car for the reminder |
| `POST_NOTIFICATIONS` | The ongoing scan notification |
| `SYSTEM_ALERT_WINDOW` | The floating mini display. Optional, off until the user grants it |
| `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE` | Reading and requesting Wi-Fi scans |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Map and aircraft data |
| `WAKE_LOCK` | Keeps the scan running with the screen off |

## The main policy risk

The app shows alerts about police. No Play policy was found that bans this kind of app, but a reviewer can still read one that way. What the build does about it: equipment recognized as something an officer may carry is never listed, mapped or saved, the wording asks for lawful driving, nothing is presented as official, and every data flow is disclosed. If the app is rejected, do not resubmit straight away: send me the full text of the message.
