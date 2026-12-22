---
title: Harkway privacy policy
---
# Harkway privacy policy

**Effective date: [EFFECTIVE DATE]**

This policy covers the Android app **Harkway** (`com.harkway.app`), published on Google Play by **[DEVELOPER NAME AS SHOWN ON GOOGLE PLAY]** ("we"). Questions and requests: **[CONTACT EMAIL]**.

## The short version

- Harkway has no account, no advertising, no analytics and no crash-reporting service. We run no server, and nothing the app records is sent to us.
- It uses your precise location while a scan is running, including when the app is in the background or the screen is off, and while the Map screen is open. A scan starts only when you start it.
- Some location leaves your phone so that the map and two optional features can work. The table below lists every case.
- You can delete the stored history in the app at any time.

## What the app uses, and why

| Data | Why | Where it is kept |
| --- | --- | --- |
| Precise location, speed and heading, during a scan and on the Map screen | Show your speed, tell whether an alert is ahead or behind, remember places you mute. Each alert is saved with its place, your speed and the time, and saved places are used to warn you on later drives. If you turn on trips, your route is saved too | On your phone |
| Bluetooth and Wi-Fi signals from devices around you (identifier, broadcast name, signal strength) | Compare them with known police-equipment signatures. Signals that match nothing are discarded | Matches only, in the alert history on your phone |
| Names of Bluetooth devices paired with your phone | Only if you choose your car for the car reminder. The chosen car's name and address are saved | On your phone, left out of Android's backup |
| Your settings and muted places | Make the app work the way you set it up | On your phone |
| Wi-Fi names that you mark as "not police" | So that they never alert you again | On your phone, left out of Android's backup |

**Equipment an officer may be carrying**, such as a body camera or portable radio, is treated differently. When Harkway recognizes a signal as one that could come from such equipment, it does not list it, place it on a map or save it. While you are driving it may show a short "Police activity nearby" notice for the general area.

## What leaves your phone, and who receives it

| Sent | To | When |
| --- | --- | --- |
| Your **approximate** location (rounded to 0.03 degrees, about 2 miles) and the search distance | The aircraft-tracking service [adsb.lol](https://www.adsb.lol/) | Every 15 to 30 seconds during a scan, only while Aircraft alerts are on |
| Your adsb.lol key | adsb.lol | Only if you entered one |
| The area of the map you are looking at. The map opens centered on your location and follows it, so this can show your **precise** location | [Stadia Maps](https://stadiamaps.com/privacy-policy/) | Only while the Map screen is open |
| Your **precise** location | The address service built into your phone (Google on most phones) | During a scan, to match crowd reports to the road you are on. Only while Crowd reports and their Same-Road filter are on, and only after your plug-in has answered |
| Your **precise** location and the search distance | A crowd-report plug-in app that you installed yourself | Every 30 seconds during a scan, only while Crowd reports are on. They are off until you turn them on, and the app asks you each time you do |

Like any internet service, these services also see your IP address and the app's name and version. They handle what they receive under their own privacy policies. Data goes to the internet services over encrypted connections (HTTPS). The plug-in gets it directly on your phone.

Alerts are spoken only with voices that work without an internet connection.

We do not sell personal data, and we do not share it for advertising.

## How long it is kept

Older entries are removed when a scan runs or the app starts, so if you stop using the app they stay until you open it again, delete them or uninstall it.

- Alert history: about 90 days. If there are fewer than 10,000 entries, older ones may stay longer.
- Trips and saved police reports (both off until you turn them on): 90 days.
- Session statistics: 14 days.
- Muted places and settings: until you delete them or remove the app.
- Map images: until they expire, at most about 30 days.

The history is excluded from Android's cloud backup and device transfer. Your settings may be included in Android's own backup if you use it, but not the name and address of your car, the Wi-Fi names you marked as "not police" or your adsb.lol key. Files that you export go wherever you choose to save or share them.

## Deleting your data

- **In the app:** Setup > About & Privacy > Delete all location data. Stop the scan first. This removes the alert history, trips, saved reports, muted places and stored map images.
- **Everything:** uninstall the app, or clear its storage in Android's settings.

We hold no copy, so there is nothing for us to delete. To ask about data held by one of the services above, contact that service.

## Permissions

| Permission | Used for |
| --- | --- |
| Location (precise, while in use) | Speed and position, and because Android allows Wi-Fi and Bluetooth scans only with it |
| Nearby devices | Hearing Bluetooth signals; choosing your car |
| Notifications | Showing that a scan is running, with mute and stop buttons. Without it a scan still runs, and you stop it in the app |
| Display over other apps (optional) | The floating mini display |

You can refuse or withdraw any of them in Android's settings. Scanning needs precise location. Without nearby devices, Bluetooth signals are not heard.

## Children

Harkway is made for drivers. It is not directed at children, and we do not knowingly collect data from them.

## Changes

If this policy changes, the new version appears on this page with a new date. If the app starts sending more data, it will ask you first.
