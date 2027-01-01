# Building a release

## Two builds

| Build | For | Donations |
|---|---|---|
| `play` | Google Play | Hidden, because Play only allows payments through Play billing |
| `direct` | APK download, itch.io, GitHub Releases | Shown, using the wallets in `gradle.properties` |

Both use the app ID `io.github.hbasheer.bugsquash`. It can never change once the app is on Play.

## 1. Create your upload key (once)

Run this and choose a strong password when asked. Keep the file outside the project.

```
mkdir -p ~/keys
~/.local/toolchains/jdk17/bin/keytool -genkeypair -v \
  -keystore ~/keys/bug-squash-upload.jks -alias upload \
  -keyalg RSA -keysize 2048 -validity 10000
```

Back up `~/keys/bug-squash-upload.jks` and its password in two places, for example a USB drive and a password manager. Without it you can't publish updates until Google resets the key, which takes days.

## 2. Point the build at the key (once)

Create `keystore.properties` in the project root. Git ignores it, so it never gets pushed.

```
storeFile=/home/hbasheer/keys/bug-squash-upload.jks
storePassword=YOUR_PASSWORD
keyAlias=upload
keyPassword=YOUR_PASSWORD
```

## 3. Build

```
export JAVA_HOME=~/.local/toolchains/jdk17
./gradlew :app:bundlePlayRelease      # app/build/outputs/bundle/playRelease/app-play-release.aab, upload this to Play
./gradlew :app:assembleDirectRelease  # app/build/outputs/apk/direct/release/app-direct-release.apk, share this directly
```

Without `keystore.properties` a release build stops with an error that names the missing file.

### Signing from environment variables (CI)

If `keystore.properties` doesn't exist, the build reads the key from these instead. Set all four, and keep them in your CI's secret store, never in the repo.

```
export BUGSQUASH_STORE_FILE=/path/to/bug-squash-upload.jks
export BUGSQUASH_STORE_PASSWORD=...
export BUGSQUASH_KEY_ALIAS=upload
export BUGSQUASH_KEY_PASSWORD=...
./gradlew bundleRelease
```

`./gradlew bundleRelease` builds both flavors. Upload only `app-play-release.aab` to Play. The R8 mapping file is embedded in the bundle, so Play shows readable crash stack traces without a separate upload.

## 4. Test on a phone before uploading

The release build shrinks the code, which can break things the debug build doesn't show.

```
./gradlew :app:assemblePlayRelease
adb install -r app/build/outputs/apk/play/release/app-play-release.apk
```

## 5. Every update

1. Raise `versionCode` in `app/build.gradle.kts` by 1. Play rejects a code it has already seen.
2. Set `versionName` to what players see, for example `1.1`.
3. Build the bundle again and upload it as a new release.

## Daily development

```
./gradlew :app:installDirectDebug
```

## What's in the build for Play

| Requirement | Where | Value |
|---|---|---|
| App ID | `app/build.gradle.kts` | `io.github.hbasheer.bugsquash` |
| Version | `app/build.gradle.kts` | `versionCode 2`, `versionName 1.1` |
| Target SDK | `app/build.gradle.kts` | 36 (Android 16) |
| Shrinking | release build type | R8 minify and resource shrinking on |
| 16 KB page size | native libs | The only native lib (`libandroidx.graphics.path.so`) is 16 KB aligned on all ABIs |
| Large screens | `AndroidManifest.xml` | `appCategory="game"` keeps the game landscape on tablets and foldables, which Android 16 would otherwise force to rotate |
| Permissions | merged manifest | None that users see. AndroidX adds `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`, which is internal to the app |
| Icon and name | `res/drawable-v26/ic_launcher.xml`, manifest | Adaptive icon with a monochrome layer, label "Bug Squash" |

## Left to do in Play Console

None of this can be done from code. The text to paste is in `LISTING.md`.

1. **Privacy policy URL.** Host `privacy-policy.html` (GitHub Pages works), and paste the URL in Policy > App content and in Store settings. The app shows the same text under Settings > Privacy policy, from `Privacy.kt`. Change both together, a test compares them.
2. **Data safety.** Answer "No data collected or shared": the app has no internet permission, ads SDK, analytics or accounts. One thing to check against Google's current Data safety help before you submit: the manifest has `allowBackup="true"`, so Android Auto Backup can copy progress and settings to the player's Google account. Decide whether that counts for the form, or set `allowBackup="false"` if you'd rather not back up at all.
3. **Content rating.** Fill in the IARC questionnaire with the answers in `LISTING.md`. Expect Everyone or PEGI 3.
4. **Target audience, ads, app access.** 16+ and 18+, no ads, no login. Answers are in `LISTING.md`.
5. **Store listing.** Name, short and full description, and release notes are in `LISTING.md`. Category is Game, Strategy.
6. **Graphics.**
   - App icon: `graphics/icon-512.png`, 512 x 512 PNG, up to 1 MB. Ready.
   - Feature graphic: `graphics/feature-graphic-1024x500.png`, 1024 x 500 PNG or JPG, no transparency. Ready.
   - Phone screenshots: 2 to 8, PNG or JPG, each side 320 to 3840 px, long side at most twice the short side. For a landscape game, 16:9 at 1920 x 1080 is the safe choice. Still to capture from the current build.
   - Tablet screenshots (7" and 10"): optional, same rules. They help the listing show up on tablets.
7. **Testing before production.** A personal developer account must run a closed test with at least 12 testers for 14 days before it can publish to production. Upload `app-play-release.aab` under Testing > Closed testing.
8. **Play App Signing.** On the first upload, let Google manage the app signing key. Your `~/keys/bug-squash-upload.jks` stays the upload key. Back it up.
9. **Test the release build on a phone.** R8 can break things the debug build doesn't show, such as puzzle loading through kotlinx.serialization. Install `app-play-release.apk` (section 4) and play a level with code reviews on, then one with them off.
