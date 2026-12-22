# Finding testers

Google requires at least **12 testers opted in for 14 days in a row**. What counts is staying opted in, not having the app installed, and Google can ask for more testing if the testers do not use the app. People drop out, so aim for **20**. Ask people you know first; a tester who really drives with the app is worth more than one who only installs it.

**Read each community's rules on self-promotion before posting, and ask a moderator if they are unclear.** I have not checked the current rules. Do not trade installs or pay for testers: Google asks how they were recruited and what they did.

Replace `[OPT-IN LINK]` with the link from Console, `[GROUP LINK]` with your Google Group, `[FORM LINK]` with your form.

## Radar Detector Forum (rdforum.org)

**Title:** Looking for testers: Android app that listens for patrol-car Bluetooth and Wi-Fi

> I built an Android app called Harkway and need about 20 people to try it for two weeks before Google will let me publish it.
>
> It listens for Bluetooth and Wi-Fi from gear that is often fitted to patrol cars (mobile routers, light-bar controllers, in-car video) and from some plate-reader cameras, and it can show police aircraft from public ADS-B data. It speaks the alert and shows a rough direction and distance.
>
> What it is not: a replacement for a radar detector. It knows nothing about radar or laser. Plenty of cars are silent, and buses, tow trucks and utility trucks use the same routers, so expect false alerts. I want to hear about those.
>
> You need an Android phone (10 or newer) in the US and a regular drive. Non-Pixel phones are very welcome, especially Samsung, Xiaomi and OnePlus.
>
> No account, no ads, and the history stays on your phone. The code is public if you want to check that.
>
> To join: 1) join the group [GROUP LINK] with the Google account on your phone, 2) open [OPT-IN LINK] and tap Become a tester, 3) install from Google Play, use it on your normal drives, and **stay in the test (opted in) for at least 14 days in a row**. Feedback form: [FORM LINK]. Honest criticism is the point.

## r/radardetectors

**Title:** Need ~20 Android testers (US) for an app that listens for patrol-car Bluetooth/Wi-Fi

> I'm the developer. Harkway listens for Bluetooth/Wi-Fi from equipment often fitted to patrol cars and plate cameras, and speaks up when it hears some. It adds to a detector and does not replace one: no radar or laser, some misses, some false alerts from fleet vehicles.
>
> Google wants 12+ people to stay opted in to the test for 14 days in a row, and to really use the app, before it can go public. If you drive most days in the US with an Android 10+ phone and would tell me what is broken, I'd appreciate it.
>
> No account, no ads, open source. Join: [GROUP LINK], then [OPT-IN LINK]. Feedback: [FORM LINK].

## Message to people you know

> Could you help me test my Android app for two weeks? You install it from Google Play, drive as usual, and tell me what annoys you. Please stay in the test for 14 days in a row and don't tap "Leave the test": Google counts that, and it also looks at whether testers use the app. Send me the Gmail address on your phone and I'll send the link.

## Feedback form (Google Forms)

Do not collect names, addresses or places. Say at the top: "Please don't include where you live or exact locations."

1. Phone model, and Android version (short text)
2. How many days have you had it installed? (1-3 / 4-7 / 8-13 / 14+)
3. About how many minutes did you drive with it this week? (number)
4. Were the first screens clear about what the app does and what leaves your phone? (1-5, and "What was unclear?")
5. Alerts that matched a police vehicle or camera you saw (number)
6. False alerts (number, and "What was it: bus, tow truck, store...?")
7. Police you passed with no alert (number)
8. Did it ever stop by itself during a drive? (Yes / No / Not sure). Did you change any battery settings?
9. Battery use (fine / noticeable / too much)
10. Alerts were (too many / about right / too few) and the voice was (helpful / annoying)
11. Did it crash or freeze? What were you doing?
12. The one thing you would change
13. Would you keep using it? (Yes / Maybe / No, and why)

## During the 14 days

- Check the opted-in count in Console every day or two. Invite more people if it nears 12.
- Ship at least one update that fixes something testers reported, and write it down. Google asks what you learned and changed.
- Reply to every report. Post a short "fixed this week" note in the group.
- Keep a log: date, testers opted in, feedback received, what changed. It becomes your production application.

## Draft answers for the production application

Fill in the brackets from your log. **Write only what really happened.**

- **How did you recruit testers?** People I know who drive daily, and members of [communities]. No paid testers.
- **How easy was it to recruit them?** [your answer]
- **How did testers use the app?** On normal drives, [n] minutes a week on average, with a navigation app on screen. [What differed from how you expect real users to behave]
- **Feedback, and how you collected it:** A form and a group. Main points: [three points].
- **Who is it for?** Adults in the US who drive and want to know about traffic enforcement around them.
- **What value does it give?** Spoken notice of patrol vehicles, plate cameras and police aircraft, without looking at the phone.
- **How many installs do you expect in the first year?** [pick the lowest range you find realistic]
- **What did you change because of the test?** [changes, with version numbers]
- **How did you decide it is ready?** [crash-free rate and wake-lock figures from Android vitals; no open serious reports]
