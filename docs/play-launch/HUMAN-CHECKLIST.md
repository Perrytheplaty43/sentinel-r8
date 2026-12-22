# Harkway on Google Play: your checklist

Do the steps in order. Each says what you do, where to click, which file to paste from, and what to tell Claude afterwards. Console moves its menus now and then: if a name differs, use Console's search box.

**Never send Claude a password, key file, ID document or card number.** "Tell Claude" lists all it needs.

**The slow parts** are identity verification (step 2, a few days) and the closed test (step 11, at least 14 days). Start step 2 and step 10 early.

**One date:** from **27 January 2027** Google requires a precise-location declaration from every app like this one. The form opens in December 2026, and the answer is ready to paste in `play/app-content-declarations.md`.

---

## 1. Update your own build on the Pixel

1. Connect the Pixel by USB with USB debugging on, and accept the prompt on the phone.
2. **Tell Claude:** "Pixel is connected." Claude saves a read-only copy of your settings, runs `adb install -r` for the `lab` build, and compares the settings before and after. Nothing is uninstalled or cleared.

## 2. Google Play developer account

1. You must be 18 or older. Decide on a **public developer name** and make a **separate email address** for the app. Both are shown to everyone on Google Play, and the email also goes in the privacy policy.
2. Go to <https://play.google.com/console/signup>. Choose a **personal** account.
3. Pay the $25 fee (once) and accept the agreement yourself.
4. Verify, in the order Console asks: your **identity** (legal name and address through a Google payments profile, plus an official ID), your **Android device** (sign in to the Play Console app on the Pixel), then your **phone number** and **contact email** (codes).
5. **Tell Claude:** the public developer name, the public email, and the date the policy should take effect. Claude puts them in `docs/privacy-policy.md`, which is public.

## 3. Publish the privacy policy

The app and the store both link to `https://perrytheplaty43.github.io/sentinel-r8/privacy-policy.html`. It must be live before you submit anything.

1. After step 2, **tell Claude:** "Push play-launch and open a pull request." Claude has not pushed anything so far.
2. Read the pull request on GitHub and **merge it into `main` yourself**.
3. In the GitHub repository: **Settings > Pages**. Under **Build and deployment**, Source: **Deploy from a branch**. Branch **main**, folder **/docs**, **Save**.
4. Wait a few minutes and open the address above in a private window. No `[SQUARE BRACKETS]` may be left.
5. **Tell Claude:** "The policy is live."

## 4. Map key

1. Sign up at <https://client.stadiamaps.com>, and read the terms before you accept them. The free plan is for **non-commercial** use and has a monthly limit. If you ever charge for the app or show ads, you need a paid plan.
2. Create a **property** for Harkway and an **API key**.
3. Open `local.properties` in the project folder (Git ignores it) and add this line with your key:
   ```properties
   stadia.apiKey=YOUR-KEY
   ```
   The key ends up inside the app, where a determined person can read it. That is normal for map keys. Watch the usage, and replace the key if it is abused.
4. **Tell Claude:** "Map key is in." Claude rebuilds, checks that the map really loads, and takes the map screenshot. This has not been tested yet, because it needs your key.

## 5. Upload key

You type the passwords; Claude must never see them.

1. Make a folder outside the project:
   ```powershell
   New-Item -ItemType Directory -Force "$HOME\harkway-keys"
   ```
2. Create the key. It asks for a password (use a password manager), then for a name and place, which may be left as "Unknown" except for your name:
   ```powershell
   & "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -genkeypair -v -keystore "$HOME\harkway-keys\upload.jks" -alias upload -keyalg RSA -keysize 4096 -validity 10000
   ```
3. In that folder, create a text file `keystore.properties` with these four lines. Use forward slashes and your Windows user name; both passwords are the one you just typed:
   ```properties
   storeFile=C:/Users/YOUR-USER/harkway-keys/upload.jks
   storePassword=YOUR-PASSWORD
   keyAlias=upload
   keyPassword=YOUR-PASSWORD
   ```
4. Add its path to `local.properties` in the project:
   ```properties
   play.keystoreProperties=C:/Users/YOUR-USER/harkway-keys/keystore.properties
   ```
5. Copy the whole `harkway-keys` folder to two offline places, such as two USB sticks. Do not put it in the project or in a public cloud folder.
6. **Tell Claude:** "Upload key is set up." Claude builds the signed bundle and checks its signature without opening the password file.

## 6. Create the app in Console

1. **Home > Create app.**
   - App name: `play/listing/en-US/title.txt`
   - Package name, if asked: `com.harkway.app` (**permanent**)
   - Default language: English (United States). **App**, **Free**. (A free app can never become a paid one.)
   - Read and accept the declarations yourself: program policies, US export laws, Play App Signing.
2. **Grow users > Store presence > Main store listing:**

   | Field | File |
   | --- | --- |
   | App name | `play/listing/en-US/title.txt` |
   | Short description | `play/listing/en-US/short-description.txt` |
   | Full description | `play/listing/en-US/full-description.txt` |
   | App icon | `play/listing/en-US/graphics/icon-512.png` |
   | Feature graphic | `play/listing/en-US/graphics/feature-graphic-1024x500.png` |
   | Phone screenshots | `play/listing/en-US/graphics/phone/`, in number order |

3. **Store settings:** category **Auto & Vehicles**, and the public email from step 2.

## 7. Film the foreground service video

1. Do step 9 first (the video needs the app from Play), then come back here.
2. **Parked**, with the app never opened before, follow the shot list in `play/fgs-declarations.md`. Use TEST, not a real drive, so that no real place shows.
3. Upload it to YouTube as **Unlisted** and open the link in a private window.
4. Watch it once more for anything personal: notifications, names, addresses, home Wi-Fi names.

## 8. App content forms

**Policy and programs > App content.** Fill in each form from its file, and read each question: if one does not match the file, stop and ask.

| Form | File |
| --- | --- |
| Privacy policy, App access, Ads, Target audience, Government, Financial, Health, News, Advertising ID | `play/app-content-declarations.md` |
| Reviewer instructions | `play/reviewer-access.md` |
| Content rating | `play/content-rating.md` |
| Data safety | `play/data-safety.md` |
| Foreground service permissions (appears after the first upload; needs the video link) | `play/fgs-declarations.md` |

**Tell Claude:** any question that the files do not cover, copied word for word.

## 9. First upload: Internal testing

1. **Tell Claude:** "Build the release bundle." It will be at `app/build/outputs/bundle/playRelease/app-play-release.aab`.
2. **Test and release > Testing > Internal testing.** On **Testers**, make an email list with your own Google address. On **Countries**, if the track has them: **United States only**.
3. **Create new release**, keep **Play App Signing** on, upload the `.aab`, and paste `play/listing/en-US/release-notes.txt`.
4. **Next > Save > Publish.** Open the opt-in link on the Pixel and install Harkway from Play. It sits beside your own Sentinel R8 and starts empty.
5. Drive with it once. Check: the first-run pages, an alert by voice, 20 minutes with the screen off, Stop. **Do not run both apps at the same time**: they would share the phone's Wi-Fi scan limit.
6. Look at the **Pre-launch report** a few hours later, if there is one.
7. **Tell Claude:** what you saw, and any crash or warning from Console, copied in full.
8. Now film the video (step 7) and finish the foreground service form (step 8). To film the first-run pages again, uninstall **Harkway only**. Never uninstall Sentinel R8.

## 10. Recruit testers

1. Create a Google Group and a feedback form. The questions are in `play/tester-recruitment.md`.
2. Read each forum's rules, then post the texts from that file yourself. Ask friends who drive daily first. Aim for **20**; Google needs **12**.
3. Try to get at least one **Samsung**, one **Xiaomi** or **OnePlus**, and one phone on **Android 10 or 11**. Harkway has only been tested on an emulator with Android 14 so far.
4. Email **adsb.lol**: say what Harkway is, that it is free, and that each running app asks for aircraft every 15 to 30 seconds, and ask whether that is all right. **No reply means no:** tell Claude what they answered, or that they did not, before going public. Harkway does not use airplanes.live. It can come back as a backup only with their written yes.

## 11. Closed test

1. **Testing > Closed testing > Create track** (or use the default one). **Countries: United States only.** Testers: your Google Group.
2. **Promote** the internal release to it, and **send it for review**. Post the opt-in link once it is approved.
3. Wait until **12 or more testers have been opted in for 14 days in a row**. A tester who leaves and comes back starts again from zero. Check the count every day or two.
4. Fix what testers report. **Tell Claude:** their reports, and what **Android vitals** shows for crashes, ANRs and **excessive partial wake locks**. Ship at least one update during the test.
5. Keep the log described in `play/tester-recruitment.md`.

## 12. Apply for production

1. On Console's **Dashboard**, choose **Apply for production** once it is available.
2. Answer the three parts (your closed test, your app, production readiness) from your log and the drafts in `play/tester-recruitment.md`. Write only what happened.
3. Google says the review usually takes seven days or less.

## 13. Go public

1. **Production > Countries: United States only.**
2. Create a release from the **same bundle** the testers have, and press submit yourself. Google offers no percentage rollout for a first release: it goes to **all US users at once**, so finish every check in the closed test (step 11).
3. After two days, look at Android vitals. Later updates can start with a **20%** rollout.
4. **Tell Claude:** "Harkway is live", or paste any rejection in full. Do not resubmit unchanged.

---

## Know before you start

- **Rejection is possible.** No Play policy was found that bans police-awareness apps, but a reviewer can decide otherwise, before or after launch. The wording, disclosures and limits lower that risk; they do not remove it.
- **The law differs by state and by country.** Nobody has given legal advice on this app. A short talk with a lawyer before step 13 is worth its price.
- **The name** was checked only with ordinary searches, not by a trademark lawyer.
- **The code is public**, including the list of signatures.
