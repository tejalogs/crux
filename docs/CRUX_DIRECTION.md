# Crux direction — from 21 Dec 2026, updated 25 Dec 2026

Confirmed by Teja on 21 Dec 2026. On 24 Dec Teja added two goals, worked into the rules below: no ads or sponsored posts anywhere in the app, and no feeds built to keep you scrolling. `docs/CRUX_STATUS.md` says what Crux is today; this file says where it goes next and how to decide what gets built.

## Where Crux stands

- 39 releases in six weeks (v1.0.0 on 8 Nov to v2.4.0 on 20 Dec). The app is feature-rich and has one maintainer and no outside users yet.
- The work since v2.1.0 has moved in one direction: away from Crux's own fragile hide rules, towards public lists (uBlock Origin, Brave, EasyList, AdGuard), ads removed from the site's data, and fixes that ship without an app update (site fixes file and list mirror).
- The 17–20 Dec work added the safety net around that: crash recovery, release gates, a compatibility check for the fixes file, and tests that pin every control Crux once hid by mistake.
- 1,396 unit tests pass on `main` at `50c084e2c`.

## What Crux is for

The five sites you still use, and the writing you follow, without the parts built to keep you scrolling. Nothing leaves the phone, and Crux never breaks the site to do it.

Someone who installs Crux and signs in, without opening Settings once, should meet no ad, no Reel and no post from a stranger, and should reach the end of each feed.

A change belongs in Crux if it makes a site calmer, more private or more reliable. If it only adds a feature, it waits.

## Rules for deciding

1. **Ads and trackers belong to the lists.** uBlock Origin, Brave, AdGuard and EasyList do that work, and Crux carries their rules through the mirror. Crux writes no new ad or tracker rules of its own. An ad the lists miss is reported to the list, not patched in Crux. Crux's existing own ad rules (Instagram feed ads, ad-address labels) are frozen: if one breaks it is switched off remotely, not chased. Crux's time goes to the interface. Two things are not a rule of its own, because Crux only reads what the publisher says: X's "Paid partnership" mark, and a feed post its own publisher calls sponsored.
2. **Fix without a release.** Anything that depends on a site's page or data goes in the site fixes file or the mirror. App releases are for app code.
3. **Fail visible, never hide the wrong thing.** A rule that misfires switches itself off. Every control hidden by mistake becomes a must-stay-visible test.
4. **Account safety beats ad removal.** Instagram and LinkedIn stay hide-only apart from Instagram's two ad-data switches chosen on 20 Dec. Every data rule has a remote off switch. No request blocking on those two sites unless the person picks Strict there, behind a warning. Brave's blocking engine runs only in Crux's own browser, never on a signed-in site. Crux never taps, scrolls, follows or saves for the person, and when a site shows a warning about the account, Crux steps back.
5. **Calm is the default, not a setting to find.** Whatever keeps people scrolling is off until the person asks for it: Reels and swipe video, suggested posts, For you, video that plays by itself, feeds without an end. Showing one of them again takes one tap and lasts a few minutes. Limits never stand between a person and their messages, and Crux never scolds, scores or keeps streaks. The rules and the evidence for them are in `docs/CALM_RULES.md`.
6. **Say what it does.** Onboarding, settings and store text state what is on by default and what contacts the network.
7. **No telemetry, no account, no proprietary dependencies.** LiteRT-LM stays on 0.19.1. Feedback comes from the "I still see ads" report and GitHub issues.

## Order of work

### 1. Settle v2.4.0 (now)
- The `v2.4.0` tag (`3b8e91f37`) has three commits that are not on `main`: the version bump, the compat fixture and the release review fix. Merge them so `main` carries versionCode 39.
- Watch the Instagram data switches for two weeks. They are on by default and Instagram flagged an account for automation on 29 Oct. No new data rules on any site until that window passes clean (3 Jan 2027). Hiding, labels and start addresses are not data rules.

### 2. Slow the release rhythm (from now)
- Site breakage goes through the fixes file within a day.
- App releases are batched, about one every two weeks. Release candidates use `-rc` tags, which already publish as pre-releases.

### 3. First outside users (January)
- This is the largest unknown: Crux has run on one phone.
- Run the emulator launch test across Android 8, 12 and 16 and make it block a release once it is steady.
- Give the "I still see ads" report a GitHub issue template so a report arrives in a usable form.
- Share through Obtainium and the website first. Play Store stays not planned.

### 4. F-Droid (by 8 Feb 2027)
- Add the `fdroid` build flavor without the in-app updater in January.
- File the new request on or after 8 Feb 2027.

### 5. UI and UX (the main work from now)
- Start with a walk through the main flows on a real phone: first launch and onboarding, moving between the five tabs, the dock, Settings, the reader and the Reading List. List what is slow, confusing or inconsistent before building anything.
- Make the tabs feel like one app: the same dock behaviour, back behaviour, loading, error and "Page stopped" states on every site.
- Accessibility as a floor: 48dp tap targets, TalkBack labels, reduced motion, text scaling.
- Smoothness: no scroll hitches, no layout jumps when something is hidden, fast tab switches.
- The RSS reader, Digest, Best reads and Reading List are the part of Crux no site can break, so new features go there first.
- Per-site tweaks that are about calm, not ads (Reels, trends, counts, video on tap), stay Crux's own work and are treated as interface.
- The calm defaults of 25 Dec have never met a real phone. Watch the first week: does the Reels lock hold, does a feed end where it should, does anyone turn the pause off?

### 6. Debt
- Use the full public suffix list in `registrableDomain()`.
- Bring a language back only when it covers all of Crux's own screens.
- Remove leftover Flare code and docs that describe screens Crux no longer has.

## Not doing

- More sites, until the five are steady for a month.
- iOS, desktop or a Play Store build.
- Cloud AI, a sync server or accounts. On-device writing help stays optional: posts and slides made from an article work without a model, and say only what the article says (27 Dec 2026).
- Request blocking by default, or list scriptlets, on Instagram and LinkedIn.
- Brave's engine on the five signed-in sites.
- Scores, streaks, or a daily report that praises or blames.

## How to tell it is working

- No release hides a control by mistake.
- A site change is fixed through the fixes file in under a day, with no app update.
- Three app releases a month or fewer.
- No account flag on any of the five sites.
- No Crux-written ad or tracker rule added after 21 Dec 2026, other than reading a publisher's own label.
- A fresh install shows no ad, no Reel and no suggested post on any of the five sites before Settings is opened.
- Each release changes something a user can see or feel in the interface.
- At least ten outside installs reporting back before the F-Droid request.

## Building on this machine (Windows + WSL)

- Build and test: `./gradlew :app:assembleDebug :app:testDebugUnitTest`, from a WSL terminal that stays open. WSL stops the distro when nothing is attached, which kills a detached build.
- `C:\Users\saite\.wslconfig` needs `memory=6GB` and `swap=8GB`. `~/.gradle/gradle.properties` caps the Gradle heap at 2.5 GB.
- Releases are built and signed by the tag CI, not here.
