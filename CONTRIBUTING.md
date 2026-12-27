# Contributing to Crux

Thanks for helping. Crux is an open-source Android app licensed under AGPL-3.0, so contributions are accepted under the same license.

## Issues

Search open and closed issues first. If nothing matches, file a new one at https://github.com/tejalogs/crux/issues with your Android version, Crux version (Settings > About) and steps to reproduce. Please do not paste cookies, tokens or screenshots of private accounts.

## Development environment

- JDK 17 or newer
- Android SDK
- Rust, and for release builds an Android NDK, for the ad-block engine ([native/adblock/README.md](native/adblock/README.md)). Without Rust its tests are skipped.

## Code style

Crux uses [ktlint](https://github.com/pinterest/ktlint). Run `./gradlew ktlintFormat` before opening a pull request.

## Building and testing

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

## Project structure

Crux is one Gradle module, `app`, plus convention plugins in `build-logic`. Inside `app/src/main/java/org/crux/`:

- `ui`: Jetpack Compose screens, including the live web tabs (`ui/screen/home/LiveWeb*.kt`) and the page scripts they inject.
- `rss`: the RSS and OPML reader.
- `data`, `model`, `di`: settings, storage, models and dependency injection.
- `update`: the GitHub release update check.
- `common`: shared helpers.

Posts and slides made from an article come from plain rules in `data/ai/scribe`, without a model. The optional smart replies, summaries and shortening run only on the device (LiteRT-LM). Crux has no cloud AI.

## Free-software rules

Crux keeps to F-Droid's rules, so it can be listed there. Do not add proprietary SDKs (Firebase, Google Play services, ML Kit, analytics, ad or crash reporting libraries), snapshot dependencies or binary blobs. `.github/scripts/check_fdroid_nonfoss_pr.sh` checks Gradle files against the F-Droid scanner signatures.
