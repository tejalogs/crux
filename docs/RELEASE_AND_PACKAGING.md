# Release & Packaging

## Build

```bash
./gradlew :app:assembleRelease
# app/build/outputs/apk/release/app-release.apk with signing.properties,
# app/build/outputs/apk/release/app-release-unsigned.apk without it
```

A release needs Rust with both Android targets and an NDK ([native/adblock/README.md](../native/adblock/README.md)). Without them the build stops. `-Pcrux.withoutAdblock=true` builds one whose browser has only the built-in host list; do not publish that one.

The release build runs R8 minification and resource shrinking (`app/proguard-rules.pro`). `dependenciesInfo` is disabled so the APK carries no dependency metadata block, and no timestamps or git hashes are injected into the build.

## Versioning

`fdroid.properties` holds `versionName` and `versionCode`. `BUILD_VERSION` and `BUILD_NUMBER` environment variables override them. The About screen shows `versionName (versionCode)`.

## Signing

Create `signing.properties` in the project root (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) to sign the release APK with your key. Without it the release APK stays unsigned and will not install; use `./gradlew :app:assembleDebug` for a build you can install. CI also builds the release unsigned and signs it with apksigner in a separate step. F-Droid signs its own build.

## Cutting a release

1. Bump `fdroid.properties` and add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`. Keep it plain text, 500 bytes or less, no Markdown (ChangelogRulesTest checks this): stores show it as is, and it is also the GitHub release notes.
2. Run the tests: `./gradlew :app:testDebugUnitTest`.
3. Regenerate the site-rules compatibility fixture with the bump commit as the last argument, then commit it: `python3 -I tools/site-rules-compat/extract.py <earlier tags...> HEAD` (see the script's header). Do this before tagging so the tagged commit carries the new entry.
4. Tag `v<versionName>` and push the tag. Every tag, release candidates included, needs a higher `versionCode` than every earlier `v*` tag (checked by `.github/scripts/check_tag_version.sh`).
   After a test version (`v2.5.0-rc1`), give the final release a higher `versionName` (2.5.1). The test version calls itself 2.5.0, and the in-app update check compares only the numbers, so it would never offer 2.5.0 to the people who installed it.
5. CI signs, verifies and publishes the release (`app-release.apk`, `SHA256SUMS`, provenance attestation) from the tag run. Check the Android CI tag run, its emulator smoke job and the release page; do not upload assets by hand.

## F-Droid

`docs/fdroid/org.crux.social.yml` is a draft of the fdroiddata metadata file. Store listing text lives in `fastlane/metadata/android/en-US/`. Phone screenshots (`images/phoneScreenshots/`) are built from real captures by `docs/brand/store-shots/` (see its README).
