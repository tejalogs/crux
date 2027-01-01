# Crux status — 27 Dec 2026

**Repository:** `https://github.com/tejalogs/crux` (`main` branch, AGPL-3.0, fork of Flare)
**Website:** `https://tejalogs.github.io/crux/`
**Latest release:** `v2.5.1` (`versionCode=41`, 27 Dec 2026), signed `app-release.apk` (about 20.2 MB, ARM only) plus `SHA256SUMS`.
**Release history:** 40 releases from `v1.0.0` (8 Nov 2026) to `v2.5.1`, and the test version `v2.5.0-rc1`. Their notes are in `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (none for 19, 20, 23 and 24) and on GitHub Releases.

## Distribution and updates
- **GitHub Releases** is the official channel. CI (`.github/workflows/android.yml`) builds, tests, signs with the Crux release key (SHA-256 `572ecc66…1c7c`) and publishes on every `v*` tag. The release text is that version's changelog.
- **GitHub Pages** (`web/`) serves the website and the published site fixes file, `web/rules/site-rules.json`. A push to `main` that touches `web/` deploys it.
- **In-app updates:** Settings → About can check `releases/latest` and install the APK. Off until the user turns it on (since 2.1.0).
- **F-Droid:** the first request was closed on 8 Nov 2026. The earliest new request is about 8 Feb 2027. See `docs/FDROID_RELEASE.md`.
- **Play Store:** not planned.

## New in 2.5.1 (21–27 Dec)
Pull request 43 (the 16 fixes from the UX audit) and pull request 44 (everything below, and the last three commits of v2.4.0), both merged on 27 Dec. The app code is the same as in the test version `v2.5.0-rc1` (`versionCode=40`); there is no full release called 2.5.0. The new rules for Reels, X's viewer and Instagram's feed were tested on copies of the pages and still need a check on a phone with signed-in accounts.
- **Updating from 2.4.0:** the settings step that brings the calm defaults is schema 6, because 2.4.0 already used 5. The feed database goes to version 4, which an older Crux cannot open.
- **Calm by default** (`docs/CALM_RULES.md`): a pause before a feed, a check after 15 minutes, an end after 30 posts, on Instagram also where only suggested posts are left, video on tap on every site; a daily limit and quiet nights on request. Instagram's suggested posts, LinkedIn's suggested posts and X's For you tab are hidden, and Instagram and X open on Following. People who update get these defaults once and are told what changed.
- **Short video:** an opened Reel, or a video in X's full-screen viewer, stays on its own. The page for endless Reels opens Home instead, with "Show for 10 minutes".
- **X's new web client:** Crux's page rules, the leak check, saving a post and Smart Reply work on it as well as on the old one. Posts X marks "Paid partnership" are hidden.
- **Crux's own browser:** links that leave a site open in it by default. It runs Brave's engine (`adblock-rust`, built from source, see `docs/ADBLOCK_ENGINE.md`) with the full public lists, keeps nothing when it closes, and never touches the five signed-in sites.
- **What was hidden, one tap away:** a shield in the dock with the number of ads removed on this page, the site's switches behind it, "Show everything for 10 minutes", and "I still see an ad", which prepares a report without a name or an address.
- **Settings:** "Ads and distractions" and "Calm" come first, every site switch can be found by search, and the long texts are gone.
- **More lists:** AdGuard's lists for the five sites through the mirror, and Brave's rules for cleaning links.
- **Feeds:** posts a publisher clearly marks as sponsored are left out. Where the mark could just as well be the subject of an article, the post stays.
- **One screen per site:** Instagram and LinkedIn no longer have screens of their own; all five sites share one, with the same rules as the home tabs.

## In v2.4.0 (17–20 Dec)
- **Leaning on the lists** (17 Dec): the list mirror, checks every two hours, the X ad-leak alert and the "I still see ads" report.
- **Crash safety** (20 Dec): a tab whose WebView renderer dies rebuilds on its own at most once in 30 minutes; after that it shows "Page stopped" and loads nothing until you tap Reload. Hidden tabs never reload by themselves. Every WebView client handles a dead renderer, so the app no longer closes. A broken saved rules file can't crash the launch, and a clock set backwards can't stop the update checks.
- **Links from other apps** (20 Dec): "Open in Crux" in the share sheet, and x.com, reddit.com, instagram.com, linkedin.com and mastodon.social links open in their tab once allowed under Settings > Browsing and feeds > Links from other apps (Android 12+); on Android 11 and older, Android asks whether to open them in Crux or the browser. A system dark-mode switch no longer reloads every tab.
- **English only** (20 Dec): the 30 inherited Flare languages covered about a third of the strings and none of Crux's own screens, so the app now ships English only until translations exist.
- **Smaller changes** (20 Dec): the RSS reader no longer loads read-receipt pixels; release logs keep saved titles and feed URLs out; exported backups blank leftover API keys; settings that did nothing are hidden; onboarding and the store text say what is on by default and that Get site fixes contacts GitHub.
- **Instagram ad data, LinkedIn and Reddit hiding** (20 Dec): Instagram's story, Reels and feed ads are taken out of the data its page reads (two switches, both on by default, but off for anyone who had turned off Instagram's ad hiding before: settings schema 5 and backup imports); LinkedIn hides sponsored posts by their "sponsored" tracking scope in any language; Reddit hides comment ad slots, the right-rail promoted post, ad trackers and the divider before an ad.
- **Gates** (20 Dec): Pages deploys a changed `site-rules.json` only after Android CI passed for it (checked against every released app's parser), and the mirror must keep a minimum number of lines per site. A `v*` tag must match `fdroid.properties`; the release APK is checked for package, version, signer, debuggable flag and exported components; tags with `-` publish as pre-releases; an emulator launch test runs on tags without blocking the release. Tests pin every control Crux once hid by mistake as must-stay-visible.

## What Crux is now
Android only. **Five sites in live web tabs**, each with its own browser profile: **X, Reddit, Instagram, LinkedIn, Mastodon**. There is also a built-in **RSS/Atom/JSON Feed reader** (OPML, offline articles, paged reader, Digest and Best reads), a Reading List with bookmark folders, and optional on-device writing help (LiteRT-LM, Smart Reply).

**Not released yet** (on `feat/better-reads-and-posts`, 27 Dec; not seen on a phone):
- **Digest:** up to seven stories, one per feed first, chosen by depth, by how often a feed posts and by what the reader really reads. The same event in several feeds is one story. Suggested feeds: 90 in 16 topics; setup ticks 11 of them.
- **Posts and slides from an article** replace Omni-Scribe. They use the article's own sentences, name the source and link to it, and need no model. The on-device model only shortens lines, on a tap. Nothing is posted by itself.
- **Mastodon sign-in:** a signed-out Mastodon tab shows a "Sign in" button. The site itself keeps "Log in" in its menu and asks for a server on reply or boost.
- **Rules date:** the line now says when the phone last checked as well as when Crux's own rules last changed. It showed only the second, which looked like an update that did not take.
- **Bookmarks:** one name for the place everywhere, a filter for Mastodon, folder and delete actions in menus with words, and the starter folders can be changed or deleted (all but Quick Saves). "Download pictures only on Wi-Fi" and the switch above it now do what they say; until now nothing read them.
- **Two widgets, the first Crux has.** "Today's digest" shows up to three of the day's picks, the same as in the app; it hides them while the app lock is on and fetches the feeds about once a day, only while it is placed. "Open in Crux" has a button for each site that is a tab, plus Bookmarks and Write once if there is room; it loads nothing before a tap, and the pause before a feed still comes. Neither shows a count, and a tap carries only a story's id or a site's name. Not tried on a home screen yet.

### How each site is protected
- **Counting:** each page counts the ads, suggestions and prompts it hid and the requests it stopped. The numbers show in the dock and the site's sheet. Per day, only numbers are kept: openings, seconds, posts and hidden things for each site, for 35 days, on the phone.
- **Hide rules:** built-in CSS and label rules per site and tweak, such as promoted posts, Who to follow, Reels and app nags. A hide rule that starts matching the whole feed switches itself off (since 2.1.0).
- **uBlock Origin scriptlets and public lists** (since 2.2.0): uBlock Origin filters (two lists), EasyList and Brave's list, with the uBO scriptlets pinned to commit `107ff911`. On X they remove ads from X's own data before X draws them. These run with "Get site fixes" on, the default.
- **Instagram and LinkedIn are hide-only, except Instagram's ad-data switches.** No list scriptlets and no request blocking there. This is deliberate, after Instagram flagged the account for automation on 29 Oct 2026. The exceptions, chosen by Teja on 20 Dec 2026, both on by default and each switchable off remotely: "Remove story and Reels ads from Instagram's data" runs `json-prune, data.xdt_injected_story_units.ad_media_items data.xdt_injected_reels_units.ad_media_items` (uBlock Origin's story rule, as Brave runs it, and the narrow form of AdGuard's Reels rule); "Remove feed ads from Instagram's data" is Crux's own json-edit, read only at the two places the feed sits (a later answer's `data` and the first batch in the page's own HTML), that drops feed posts whose `node.ad` is not null, only from a batch that keeps a post with `"ad": null`, and leaves what the page reads at once whole when more than five posts are marked. Both edit only what the page reads with `JSON.parse`. LinkedIn has no data rule: its feed comes as React Server Components and server-rendered HTML, which none of uBlock Origin's, AdGuard's, Brave's or EasyList's lists edit (checked Dec 2026); it gets AdGuard's language-independent "sponsored" tracking-scope hiding instead. Reddit's ads come as their own HTML elements, so hiding catches them; we found no data rule for it in those lists (Dec 2026).
- **Protection levels:** Standard hides things and never blocks a request. Strict also blocks trackers and is the default for Reddit and Mastodon.
- **Site fixes file and list mirror:** a declarative overlay that cannot carry code, plus a copy of the four lists' lines rebuilt several times a day (GitHub runs the half-hourly schedule every 3 to 6 hours in practice) for the five sites. Both are checked at start, on return to the app and after a reported problem, at most every two hours; new rules apply at the next app start. The full lists become a weekly Wi-Fi backstop while the mirror is current. It can add or remove selectors and labels, switch a tweak off remotely, add list rules and list forwarding domains. See `docs/SITE_RULES.md`.

### Links
- Links to the five sites open in their Crux tab. A link that another installed app handles goes to that app. Every other link opens in Crux's own browser with tracking parameters removed, or in the phone's browser if you choose that (for all links, or for one site).
- t.co, lnkd.in, bit.ly and similar short links are looked up without cookies first, on a tap only.
- **Ad addresses** (since 2.3.0): when you tap a bare domain that redirects to another company's page as an ad address, Crux opens the real page directly. Known ones are also labelled in the feed.

## Testing and release gate
- `./gradlew :app:testDebugUnitTest` (1,399 tests at v2.4.0, 2,731 at v2.5.1) and `./gradlew :app:assembleRelease`.
- CI keeps the screens the tests draw for 7 days, as `screen-pictures` on each run.
- The unit tests also draw the main screens to `app/build/screens/`, and write what each site's page gets to `app/build/page-scripts/`, so both can be looked at without a phone.
- Before tagging, regenerate the compat fixture: `python3 -I tools/site-rules-compat/extract.py <earlier tags…> HEAD` (see `docs/RELEASE_AND_PACKAGING.md`).
- Before tagging: an independent review, CI green on the release commit, and a check of the APK's version, signer and that it is not debuggable.
- After bumping `fdroid.properties`, confirm the built APK's `versionCode`. Gradle's configuration cache can miss the change, so rebuild with `--no-configuration-cache` if the version is stale.

## Known limits
- **Sites change without notice.** Most of Crux's value is adjusting five sites it does not control. When one changes its page or data, a hide rule or ad filter can stop working until a fix ships, either through the fixes file (no app update needed) or a release.
- **X can notice** that Crux wraps its network calls to remove ads from its data.
- **Short video and the feed's end depend on each site's page.** The lock on Reels and on X's viewer has been tried on copies of the pages in a real browser engine, not on a phone with a signed-in account.
- **One maintainer, no outside users yet**, so problems on other phones and Android versions are mostly unknown.
- `registrableDomain()` knows only a short list of two-part country endings (such as co.uk), not the full public suffix list.

## Backlog
- A slower, steadier release rhythm: site breakage fixed through the fixes file, app releases batched.
- An `fdroid` build flavor without the in-app updater, and the new F-Droid request (not before 8 Feb 2027).
- Dependencies at v2.4.0: Gradle 9.8.2, AGP 9.5.1, Kotlin 2.4.21. LiteRT-LM stays on 0.19.1 (newer versions pull in Play Services dependencies).
