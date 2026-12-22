# Releasing Harkway (the `play` edition)

For the first launch, follow [docs/play-launch/HUMAN-CHECKLIST.md](docs/play-launch/HUMAN-CHECKLIST.md). This page is for every upload after it.

## Once per computer

`local.properties` (never committed) needs two lines, with forward slashes:

```properties
stadia.apiKey=<your Stadia Maps key>
play.keystoreProperties=C:/path/outside/the/repo/keystore.properties
```

`keystore.properties`, kept outside this repository next to the keystore:

```properties
storeFile=C:/path/outside/the/repo/upload.jks
storePassword=...
keyAlias=upload
keyPassword=...
```

Keep two offline copies of the keystore and its password. A lost **upload** key can be reset through Play Console, because Google holds the app-signing key; a leaked one should be reset at once.

## Every release

1. **Version.** In `gradle.properties`, raise `APP_BUILD` by one for each upload on any track. For a new version raise `APP_VERSION` and set `APP_BUILD` back to 0. The code is `major*1,000,000 + minor*10,000 + patch*100 + APP_BUILD`; Play never accepts the same or a lower one.
2. **Did data use change?** A new network call, permission or SDK means updating all four together: `docs/privacy-policy.md`, `play/data-safety.md`, the first-run page (with its dialogs, `SharingDialogs.kt`) and the store description.
3. **Test and build:**
   ```powershell
   .\gradlew.bat testLabDebugUnitTest testPlayDebugUnitTest lintPlayRelease bundlePlayRelease assembleLabDebug
   ```
   It must not print `no stadia.apiKey` (the bundle would have no map).
4. **Check the signature.** This must say `jar verified` and show your upload certificate, not `Android Debug`:
   ```powershell
   & "C:\Program Files\Android\Android Studio\jbr\bin\jarsigner.exe" -verify -verbose:summary -certs app\build\outputs\bundle\playRelease\app-play-release.aab
   ```
5. **Upload** `app/build/outputs/bundle/playRelease/app-play-release.aab` to **Internal testing**, with notes from `play/listing/en-US/release-notes.txt`.
6. **Install it from Play on a real phone.** Drive once. Check: first run, START, an alert by voice, screen off for 20 minutes, Stop.
7. **Promote** the same release to Closed testing, then to Production. Do not rebuild in between.
8. **Production:** the very first release goes to all users at once (Play offers no percentage for it), so finish every check in the closed test. For later updates start at 20%, look at Android vitals after two days (crashes, ANRs, excessive partial wake locks), then go to 100%. Halt the rollout if the crash rate jumps.
9. **Tag** the commit: `git tag play-1.0.0-1` (version, then `APP_BUILD`).

## Rules that must hold

- Never rename a preference key, database column or notification channel. New settings get new keys and start off.
- `lab` keeps `com.sentinelr8` and the debug key, and is updated only with `adb install -r`. `play` is a separate app beside it, and starts empty. Settings move over with Setup's backup file; history does not.
- Never attach an APK of `com.harkway.app` to a GitHub release: it would carry another signature than Play's, and Play could not update it.
- US only, on every track, until someone has checked the law in another country.

## Uploading from the command line (later)

After the first manual upload, Gradle Play Publisher 3.x can send builds to the internal track. It needs a service account that you create in Google Cloud and invite in Play Console with permission to release to **testing tracks only**. Its JSON key stays outside the repository. Production stays a manual step.

## If something goes wrong

| Problem | Do |
| --- | --- |
| "Version code already used" | Raise `APP_BUILD`, rebuild |
| Upload rejected: wrong key | You signed with another keystore. Check `play.keystoreProperties` |
| Policy rejection | Read the whole message, fix that point, and answer in Console. Do not resubmit unchanged: repeated violations count against the account |
| Aircraft data stops | adsb.lol is down or has changed its terms (`play` has no other source; `lab` falls back to airplanes.live). The app keeps working and shows the status in Setup |
| Map is empty | Check the key and the monthly credits at client.stadiamaps.com |
