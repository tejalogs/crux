# Crux: F-Droid release plan and pending steps

Updated 20 Dec 2026. App ID `org.crux.social`, version 2.4.0 (versionCode 39), AGPL-3.0-only.

**Who does what**
- **Teja:** anything involving accounts, passwords, publishing or pushing. That covers GitHub, GitLab, signing keys and the merge request itself.
- **Claude:** code, metadata, builds and checks.

---

## 1. Where things stand

### Ready
- [x] FOSS-only build: no Firebase, no Google Play Services, no SNAPSHOT dependencies.
- [x] `dependenciesInfo` is off, and no timestamps or git hashes are written into the APK.
- [x] The only non-free Gradle plugin (the foojay toolchain resolver) sits between `// START/END Non-FOSS component` markers in `settings.gradle.kts`, and the recipe's prebuild strips it.
- [x] Unicode data is vendored in `third_party/unicode-ucd-16.0.0`, so the build downloads nothing beyond Maven and the ad-block engine's pinned crates from crates.io.
- [ ] The recipe for the version with the ad-block engine installs Rust 1.100.1 with `aarch64-linux-android` and `armv7-linux-androideabi`, and names an NDK (r25 or later). Not tried yet.
- [x] JDK 17 is enough. The toolchain is set to 17, and the recipe deletes `gradle/gradle-daemon-jvm.properties`.
- [x] Version lives in `fdroid.properties` (`versionName=2.4.0`, `versionCode=39`).
- [x] Store text in `fastlane/metadata/android/en-US/`: title, short and full description, changelogs for the releases (`changelogs/1.txt` to `39.txt`; none for 19, 20, 23 and 24), `images/icon.png`.
- [x] Draft fdroiddata recipe at `docs/fdroid/org.crux.social.yml`, with the NonFreeNet anti-feature declared.
- [x] Privacy policy at `docs/PRIVACY.md`. About screen with an open-source licenses screen.
- [x] Backups are off (`allowBackup=false`, and the data extraction rules exclude everything).
- [x] Release APK builds (about 17.4 MB at 2.4.0, ARM only). 1,399 app unit tests pass at v2.4.0.

### Status
- [x] Unshallowed and pushed repository to **https://github.com/tejalogs/crux** (AGPL-3.0)
- [x] Tagged and released **v1.0.0** with attached release APK
- [x] Verified feed scrolling performance on phone (1.39% jank, 120 FPS)
- [x] Verified Onboarding and Privacy counter screens on device
- [x] 8 phone screenshots (1080×1920, captioned) in `fastlane/metadata/android/en-US/images/phoneScreenshots/`, built by `docs/brand/store-shots/`
- [x] All unit test suites passed
- [x] Forked `fdroid/fdroiddata` to `tejalogs/fdroiddata`
- [x] Created branch `org.crux.social` with `metadata/org.crux.social.yml`
- [x] Opened Merge Request: **https://gitlab.com/fdroid/fdroiddata/-/merge_requests/56349**
- [ ] **Closed on 2026-11-08 by linsui (F-Droid), not merged.** The reasons given:
  1. The merge request template was not followed.
  2. The app had not been maintained for more than 3 months (inclusion policy). The first release was v1.0.0 on 2026-11-08, so the earliest new request is about **2027-02-08**.
  3. "This app doesn't provide unique features." A new request has to say plainly what Crux does that others (Nora, Native Alpha, SlimSocial) do not: one app for five sites with a separate WebView profile per site; uBlock Origin scriptlets and filter lists that remove X ads from its own data; link cleaning that also skips ad-address redirects; a native RSS/OPML reader with a paged view; and on-device writing help.

### Before a new request (not before 2027-02-08)
- Fill in fdroiddata's merge request template completely.
- [ ] Add a `fdroid` build flavor without the GitHub update check and REQUEST_INSTALL_PACKAGES. Not started; the app still has one build.
- [x] `docs/fdroid/org.crux.social.yml` points at v2.4.0 and lists the four proprietary sites under NonFreeNet (Mastodon is free software). Point it at the flavor once it exists, and test the recipe again (step 5); it was last built at 1.0.0.
- By 8 Feb 2027 the repository will have three months of releases (v1.0.0 to v2.4.0 and later), which meets the maintenance rule.
- Expect a question about LiteRT-LM's prebuilt native library; have a variant without on-device AI ready.

---

## 2. Upload steps, in order

### Step 1: Finish and commit (Claude, after Teja says yes)
1. Rebuild, install on the phone, and check onboarding, the Privacy screen, X, Reddit and the reader.
2. Run the full gate:
   ```bash
   ./gradlew :app:assembleRelease :app:testDebugUnitTest
   ```
3. Commit on `crux/live-web-and-reader` in logical chunks.
4. Run a secret scan before pushing. Keep `signing.properties`, `local.properties` and keystores out of git.

### Step 2: Capture store screenshots (Claude, phone connected)
- Capture 1080×2340 PNGs into `docs/brand/store-shots/raw/`, then run `make.py` and `export.py` there. They write `phoneScreenshots/1.png` to `8.png` and the website images.
- Suggested set:
  1. Home dock with the X tab
  2. Reddit tab
  3. Feeds list
  4. Paged reader
  5. Ads and distractions
  6. Onboarding welcome
- Use a clean test account or signed-out pages. No personal timelines, names or DMs: these images go public.
- Optional: `images/featureGraphic.png` at 1024×500.

### Step 3: Create the public GitHub repo (Teja)
1. On GitHub, create **tejalogs/crux** as public and empty: no README and no license, since the repo already has both.
2. Add it as a new remote and push. These commands are for Teja to run:
   ```bash
   cd ~/Documents/Flare
   git remote add crux https://github.com/tejalogs/crux.git
   git push -u crux crux/live-web-and-reader:main
   ```
3. Optional but recommended: rename upstream so nothing ever pushes there by accident:
   ```bash
   git remote rename origin upstream
   git remote set-url --push upstream DISABLED
   ```
4. Check that the repo page shows the AGPL-3.0 license and that the README says Crux is a fork of Flare.

### Step 4: Tag the release (Teja)
```bash
git tag -a v1.0.0 -m "Crux 1.0.0"
git push crux v1.0.0
```
Optional: create a GitHub Release for `v1.0.0` and attach an APK signed with your own key (see step 7). F-Droid doesn't need it.

### Step 5: Test the recipe locally (Claude can run this; it uses Docker or fdroidserver)
1. Clone fdroiddata: `git clone https://gitlab.com/fdroid/fdroiddata.git`.
2. Copy `docs/fdroid/org.crux.social.yml` to `fdroiddata/metadata/org.crux.social.yml`. Delete the "Notes for whoever submits this" comment block.
3. Run each of these and fix any errors:
   ```bash
   fdroid readmeta
   fdroid rewritemeta org.crux.social
   fdroid lint org.crux.social
   fdroid build -v -l org.crux.social
   fdroid checkupdates --allow-dirty org.crux.social
   ```
4. Things that commonly go wrong:
   - **JDK on the build server.** If the default JDK is older than 17, add a `sudo:` line to the recipe that installs `openjdk-17-jdk-headless`.
   - **The `UpdateCheckData` pattern** for `fdroid.properties`.
   - **The prebuild `sed`** that removes the Non-FOSS block.
   - **The scanner.** It flags any leftover binary jars or blobs. `gradle-wrapper.jar` is fine.

### Step 6: Open the merge request (Teja)
1. Sign in to GitLab and fork **gitlab.com/fdroid/fdroiddata**.
2. Push a branch `org.crux.social` that contains only `metadata/org.crux.social.yml`.
3. Open the merge request with the "App inclusion" template. Fill in:
   - **Summary:** "Crux is a privacy-focused social reader for X, Reddit, Instagram, LinkedIn and Mastodon in isolated WebView profiles, with uBlock Origin scriptlets and public filter lists, plus an RSS reader. Fork of Flare (AGPL-3.0)."
   - **Anti-features:** NonFreeNet, already declared.
   - **Confirmations:** the app has no trackers, no proprietary libraries and no ads.
4. Reply to reviewer comments. Claude can draft the replies and make code changes. Expect a few rounds, typically 1 to 4 weeks.
5. After it's merged, the app shows up in the F-Droid client within about 1 to 3 days, after the next index build.

### Step 7: Signing key and reproducible builds (Teja, optional)
- F-Droid signs its own build by default, so you don't need a key for step 6.
- If you want GitHub release APKs and F-Droid builds to update each other, set up reproducible builds:
  1. Create your own keystore. Keep it out of git and back it up.
  2. Sign your release with it.
  3. Add `Binaries:` and `AllowedAPKSigningKeys:` to the recipe.
- This is a later improvement, not needed for 1.0.0.

### Step 8: Updates after 1.0.0
1. Bump `fdroid.properties` (`versionName`, `versionCode`).
2. Add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`.
3. Tag `v<versionName>` and push the tag.
4. `AutoUpdateMode: Version` with `UpdateCheckMode: Tags` picks the new tag up automatically. No new merge request is needed.

---

## 3. Other pending work, not blocking F-Droid

| Item | Owner | Notes |
|---|---|---|
| Verify the new onboarding on the phone | Done | Verified v1.0.1 onboarding + added haptic sign-in confirmation, staggered pillar entrance, and dock accessibility descriptions. |
| Privacy counter labels | Done | Fixed so the two labels no longer run together. |
| Reworded strings in other languages | Done | Cleaned Mastodon/Flare/Prism traces from `values-*` user-facing copy and renamed legacy `pixiv_*`, `fanbox_*`, and `mastodon_*` XML keys across all 62 localized `strings.xml` files. |
| Image and video share targets | Accepted | Web composer URL intents only support text + link; users attach media via each WebView's `onShowFileChooser`. |
| Remove the unused `androidx.browser` dependency | Done | Removed unused `androidx.browser` from `app/build.gradle.kts` and `libs.versions.toml` (`HardenedBrowserScreen` intentionally retained under *Settings → Browser and links*). |
| Instagram and LinkedIn "shadow account" code | Done | Sign-in and sign-out use each site's isolated cookie jar directly (`LiveWebSite.hasSession()`); legacy shadow DB rows are cleaned up after tab migration. |
| X tweak hides "Subscribe" on creator profiles too | Accepted | Side effect of the Premium upsell filter. |
| Play Store | Not planned | Play would likely reject it as a WebView wrapper of third-party sites. F-Droid is the target. |

## 4. Rules that still apply
- Commit and push only to `crux` (`tejalogs/crux`).
- Commit and push only after Teja says yes.
- Claude never enters passwords or signs in to anything: Teja handles GitHub, GitLab and every social login.
- On logged-in sites, Instagram stays on Standard protection and hide-only, except the two ad-data rules Teja chose on 20 Dec 2026 (`INSTAGRAM_STORY_REEL_AD_SCRIPTLETS`, `INSTAGRAM_FEED_AD_SCRIPTLETS`). Don't add request blocking or other API patching there.
