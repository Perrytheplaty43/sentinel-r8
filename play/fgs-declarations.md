# Foreground service declaration (App content > Foreground service permissions)

The `play` build declares one type: **location** (`FOREGROUND_SERVICE_LOCATION`). `connectedDevice` is removed from its merged manifest because the radar-detector bridge is not in this edition.

## What to enter

**Type:** Location

**Use case:** Google's list for this type has user-initiated location sharing, navigation or ride tracking, and geofencing. None of them describes this app, and the list allows a case of your own. Enter it by hand (the option may be called "Other") and paste:

> While the user drives, the app shows their speed and gives spoken and on-screen alerts about nearby traffic enforcement: signals from patrol-car equipment, license-plate cameras and police aircraft. It needs continuous location to tell whether an alert is ahead or behind, how far away it is, and whether the user has muted that place.

**What the user sees and how it starts:**

> The user taps START in the app (or the app's Quick Settings tile, shortcut or widget, which open the app). A notification with Mute and Stop buttons stays visible the whole time, if the user allowed notifications. Every scan begins with a tap by the user: when the car's Bluetooth connects, the app only posts a notification that the user can tap. If Android closes the app in the middle of a scan, the scan does not resume by itself: the app posts a notification, and the user taps to start again.

**Impact if the task is deferred by the system:**

> Alerts are only useful in the seconds before the driver reaches them. If the start were delayed, the driver would pass patrol cars and cameras with no alert and believe the road is clear.

**Impact if the task is interrupted:**

> Speed, direction and alerts would stop in the middle of a drive, usually while a navigation app is on screen, without the driver noticing.

**How it ends:**

> It ends when the user taps Stop in the app or notification, when the car's Bluetooth disconnects or the car stays parked (if the user chose that), and always after about 30 minutes without driving.

**Video link:** the unlisted YouTube link from the shot list below.

## Video: shot list

Aim for 60 to 90 seconds. Record the phone screen with sound (Quick Settings > Screen record > Device audio). Record **parked**, with an install of the Play build that has never been opened. Use Test alert, not a real drive, so no real address shows.

| # | Do | Must be visible |
| --- | --- | --- |
| 1 | Open Harkway for the first time | "Welcome to Harkway" with the safety text |
| 2 | Tap **I UNDERSTAND**, scroll the data page slowly to the end | The sentence about background location, and what leaves the phone |
| 3 | Tap **AGREE AND CONTINUE**, then **CONTINUE**, and allow each permission | Android's location dialog appears after the disclosure |
| 4 | Tap **START** | The user's own tap starts the scan; speed panel and "Listening" |
| 5 | Pull down the notification shade | The ongoing Harkway notification with its buttons |
| 6 | Go to the Home screen, open Google Maps, wait 5 seconds | The scan continues in the background; the location dot shows in the status bar |
| 7 | Return to Harkway and tap **TEST** | An alert on screen with distance and direction, and the spoken line |
| 8 | Go Home again and pull down the shade | The notification now shows the alert |
| 9 | Tap **Stop** in the notification | The notification disappears and the location dot goes away |

Upload to YouTube as **Unlisted** (not Private: the reviewer could not open it). Check the link in a private browser window.
