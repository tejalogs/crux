<p align="center">
  <img src="fastlane/metadata/android/en-US/images/icon.png" width="96" height="96" alt="Crux app icon" />
</p>

<h1 align="center">Crux: private social tabs and an RSS reader for Android</h1>

<p align="center">
  <strong>Crux is a free, open-source Android app that runs Instagram, X (Twitter), Reddit, LinkedIn and Mastodon in separate private tabs, with an RSS reader built in.</strong><br>
  It takes out the ads it recognises, the Reels tab, suggested posts and trends, and it gives a feed an end. No account, no ads of its own, no Crux telemetry.
</p>

<p align="center">
  <a href="https://github.com/tejalogs/crux/releases/latest/download/app-release.apk"><img src="https://img.shields.io/badge/Download-APK-brightgreen?logo=android&logoColor=white" alt="Download the latest Crux APK" /></a>
  <a href="https://github.com/tejalogs/crux/releases/latest"><img src="https://img.shields.io/github/v/release/tejalogs/crux?color=7952b3&logo=github&logoColor=white&label=Release" alt="Latest release" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-AGPL%20v3-blue.svg" alt="License: AGPL v3" /></a>
  <img src="https://img.shields.io/badge/Platform-Android%208.0+-3DDC84?logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Crux%20telemetry-none-success" alt="No Crux telemetry" />
</p>

<p align="center">
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/tejalogs/crux"><img src="docs/brand/badge_obtainium.png" height="54" alt="Get Crux on Obtainium" /></a>
</p>

<p align="center"><sub>Crux is an independent project. It is not affiliated with or endorsed by Meta, X Corp., Reddit, LinkedIn or Mastodon.</sub></p>

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="190" alt="All your feeds in one calm app: the Crux menu with Feeds, X, Instagram, LinkedIn, Reddit and Mastodon" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="190" alt="No promoted posts, no trends: Crux switches for X that hide promoted posts, Who to follow and trends" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="190" alt="Trackers blocked and links cleaned: the Crux privacy screen counting blocked trackers and removed link parameters" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="190" alt="Just the article, no ads or pop-ups: an EFF article in the Crux paged reader" />
</p>
<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" width="190" alt="Writing worth your time: the Best reads directory with Aeon Essays and Quanta Magazine" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" width="190" alt="Scroll less on purpose: Crux grayscale and paper tint settings" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/7.png" width="190" alt="AI that stays on your phone: the Crux on-device model settings" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/8.png" width="190" alt="No account, no ads, no telemetry: Crux is free and open source under AGPL-3.0" />
</p>

---

## What is Crux?

Crux puts the social sites you still use and the blogs and news you follow into one Android app. Each site opens its own mobile web page inside Crux, so you sign in on the real site and never hand Crux a password. Crux then adds what the sites leave out: switches to hide the distracting parts, a separate profile per site, cleaner links and a calm RSS reader.

- **Sites:** Instagram, X (Twitter), Reddit, LinkedIn and Mastodon (mastodon.social).
- **Fewer ads:** uBlock Origin's scriptlets and the public lists of uBlock Origin, EasyList, AdGuard and Brave work on the five sites. A shield in the dock shows what was hidden on the page you are on.
- **Calm from the start:** the Reels tab and swiping from video to video are off, Instagram and X open on the people you follow, videos wait for a tap, and there is a short pause before a feed and a stopping point inside it.
- **Links with ads blocked:** links open in Crux's own browser, which runs Brave's open-source blocking engine and forgets everything when you close it.
- **Reading:** RSS and Atom feeds, OPML import and export, a paged reader, offline saved articles, a Best reads directory and a Digest ranked on your phone.
- **On your home screen, if you like:** a widget with today's digest, and one with a button for each of your sites. No site loads until you tap, and neither shows counts.
- **Privacy:** a separate WebView profile per site, tracking parameters stripped from links, known tracker hosts blocked in Strict mode, optional app lock and screenshot protection.
- **Writing help:** a post and slides made from an article's own sentences, with the source and the link. Optional AI for replies and summaries runs on the phone, with no account and no API key.

## What can Crux hide?

Every switch is per site, and you can turn each one on or off. One more switch per site turns all of them off at once and remembers your choices. "Show everything for 10 minutes" does the same for a moment.

| Site | What you can hide |
|---|---|
| Instagram | The Reels tab and suggested Reels (a Reel you open stays on its own: swiping does not bring the next one), ads and sponsored posts, the Explore grid, suggested posts and people, Stories tray, Meta AI prompts, "use the app" prompts, video posts in the feed |
| X (Twitter) | Promoted posts, posts X marks as a paid partnership, "Who to follow", trends and "What's happening", the "For you" tab, swiping on to the next video, Grok and Premium upsells, Spaces bar, "Discover more" under posts, video posts, "use the app" prompts, replies that push Telegram, bio links or crypto addresses (off by default) |
| Reddit | Promoted posts, app and login nags, recommended posts, Reddit Answers and AI summaries, "Trending Today" |
| LinkedIn | Promoted posts, suggested and celebration posts, Premium upsells, LinkedIn News, AI assistants, Games and job promos, "use the app" prompts |
| Mastodon | Trending hashtags and news |

Across all sites videos play only when you tap them, and you can also hide like, repost and reply counts where the page allows it. In your RSS feeds, Crux leaves out posts the publisher clearly marks as sponsored. Adverts nobody marked can still appear.

These switches hide things on your screen. On X, "Remove ads from X's data" (on by default) also takes ads out of what X sends to the page before X draws them, with uBlock Origin's scriptlets, as Brave does. On Instagram, "Remove story and Reels ads from Instagram's data" and "Remove feed ads from Instagram's data" (both on by default) also take the ads between stories, between Reels and in the feed out of the data the page reads. On LinkedIn and Reddit Crux only hides the promoted posts it recognises (LinkedIn stays hide-only by Crux's own rule). Set a site to **Strict** and Crux also refuses requests to known tracker and ad hosts; Reddit and Mastodon start in Strict. The site still serves its page and can see that the switches ran.

## How does Crux help you stop scrolling?

These rules are on from the first start. Each one can be changed or turned off under Settings > Calm, and [docs/CALM_RULES.md](docs/CALM_RULES.md) says where each one comes from and how sure we are that it helps.

| Rule | What happens |
|---|---|
| No Reels tab, no swiping on | Instagram's Reels tab and Reels page are hidden. A Reel or video you open plays on its own, and the next one does not come. Reels by people you follow stay in the feed; one more switch hides them too. |
| Feeds from people you follow | Instagram and X open on Following, though some accounts still get the usual feed. Suggested posts are hidden. |
| A pause before a feed | Six seconds, with "Not now" ready from the first moment. |
| An end to the feed | After 30 posts, and on Instagram also where only suggested posts are left, Crux asks whether to go on. |
| A check after 15 minutes | One question, then you decide. |
| Video on tap | Nothing plays by itself. |

A daily limit for the five sites together and quiet nights are there too, off until you choose them. None of these stands in the way of messages. Crux counts openings, minutes and posts on your phone only, for 35 days, and never shows scores or streaks.

## How does Crux keep each site separate?

On a current Android System WebView, Instagram, X, Reddit, LinkedIn and Mastodon each get their own WebView profile. One site's cookies, sessions, local storage and cache are not visible to another site, or to the RSS reader. A per-site button wipes one site's data without touching the others.

Links you open out of a tab lose tracking parameters such as `utm_*` and `fbclid`, and open in Crux's own browser unless you choose your phone's. Android backup is turned off, so cookies and login tokens are not copied off the phone. An optional app lock asks for your fingerprint, face or screen lock.

## What Crux cannot do

- **Signed-in sites still see you.** While you are signed in, a site sees your IP address, your device and everything you do on it. Crux cannot stop a site's own tracking or the ads it counts.
- **Older WebViews share cookies.** If your phone's WebView does not support profiles, all sites share one cookie store inside Crux. Crux tells you at setup. Links then open in your phone's browser, not in Crux's own. Updating Android System WebView fixes both.
- **The tweaks are visible to the site.** They are scripts injected into the page, so the site's own JavaScript can see them.
- **The video rules are new.** Stopping the swipe from one Reel or X video to the next has been tried on copies of the pages, not on a phone yet.
- **Some suggestions are found by their English label.** That is so for LinkedIn's suggested posts and "People you may know", and for part of X, such as "Discover more". If you use these sites in another language, they can still show.
- **Following is not certain.** Some accounts get Instagram's usual feed under it. X's older web page opens on the tab it showed last: tap Following there once.
- **Mastodon means mastodon.social.** Other Mastodon servers are not supported yet.

Read the details in [docs/PRIVACY.md](docs/PRIVACY.md).

## How does the RSS reader work?

- Add a feed by URL, pick from the curated list, or import an OPML file. Export your feeds as OPML at any time.
- **Best reads** is a ready-made list of long-form sources: Aeon, Quanta Magazine, Noema, Hacker News Best (150+ points, filtered on your phone), Lobsters top of the week and more.
- **The Digest** picks up to seven stories each day, from as many of your feeds as it can. It is ranked on your phone, favours long reads and big discussions, and learns from your thumbs up and down and from what you read through, save, share or make a post from. What it learns stays on the device. The "Today's digest" widget shows the first stories on your home screen, and no titles while the app lock is on.
- **The paged reader** turns pages like a book, remembers your place, and has a sepia paper mode. For Hacker News and Lobsters posts, "Discussion" opens the comments in the same reader.
- **Saved articles** keep a copy, so they open offline.
- **Post from an article** makes a short or long post and a set of slides from the article's own sentences, and names the source with a link. You can change every word. Crux posts nothing by itself: you share it, or paste it on the site and press Post there.

## Does the AI send my text anywhere?

No. Smart replies, summaries and "Shorten", which makes the lines of a post shorter when you tap it, run on your phone with an open-weights model (LiteRT). The model is optional: posts and slides from an article are made without one. There are no AI accounts or API keys, and prompts are not sent to an AI server. When you download a model, it comes from Hugging Face, which sees your IP address and which model you chose. Crux has no translation feature and no cloud AI.

## What does Crux send over the network?

The sites and feeds you open, straight from your phone. Crux has no server, no account system, no analytics, no ad networks and no crash reporter, and nothing is sent to its developer. While the "Today's digest" widget is on your home screen, Crux also fetches your feeds in the background, about once a day. "Get site fixes" is on by default, as in Brave: it downloads Crux's own fixes and the lines of public block lists (uBlock Origin, EasyList, AdGuard and Brave) that concern the five sites, and you can turn it off. Once you have opened a link in Crux's own browser, it also downloads the full lists that browser needs, about 2.5 MB. Two things are opt-in: update checks against GitHub releases, and model downloads from Hugging Face.

## Is Crux a Nora alternative?

They overlap. [Nora](https://github.com/nonbili/Nora) covers more networks (including Facebook and Threads) and is on Google Play and F-Droid. Crux covers five sites and adds a full RSS reader, a separate profile per site and on-device AI. Pick Crux if you want your social sites and your reading in one app; pick Nora if you need more networks or an app-store install.

## How do I install Crux on Android?

Crux runs on **Android 8.0 (API 26)** and newer. The APK is about 20 MB.

1. **[Download the latest Crux APK](https://github.com/tejalogs/crux/releases/latest/download/app-release.apk)** from GitHub ([all releases](https://github.com/tejalogs/crux/releases)).
2. Allow your browser or files app to install it when Android asks.
3. Pick your sites at setup and sign in on each site's own page.

**Automatic updates:** add Crux to [Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/tejalogs/crux), which watches this repo's releases. Crux can also check GitHub for new versions itself. That is off until you turn it on, at setup or in Settings > About.

Crux is not on Google Play or F-Droid yet. An F-Droid request is planned for February 2027, when the project meets F-Droid's three-month rule.

**Verify a download:** every release ships a `SHA256SUMS` file and a GitHub build-provenance attestation, and the APK is signed with this certificate:
`SHA-256 57:2E:CC:66:D3:0C:C3:56:F7:AF:0A:BE:5B:9B:D9:18:3E:F4:17:B4:1E:D1:9B:18:AF:7D:E6:9F:4D:98:1C:7C`

```bash
apksigner verify --print-certs app-release.apk
gh attestation verify app-release.apk -R tejalogs/crux
```

The website is at **[tejalogs.github.io/crux](https://tejalogs.github.io/crux/)**.

## Frequently asked questions

### Is Crux an official Instagram, X or Reddit app?
No. Crux shows each site's own mobile web page in a private tab. It is independent and not affiliated with or endorsed by Meta, X Corp., Reddit, LinkedIn or Mastodon.

### Can Crux hide Reels on Instagram?
Yes, and it does so from the start. The Reels tab, links to it and suggested Reels are hidden. A Reel a friend sends you still opens, but swiping does not bring up another. Reels by people you follow stay in the feed. In Instagram's switches, "Hide video and Reel posts in feed" hides those too, and turning "Hide Reels" off brings the tab back.

### Does Crux make Instagram or X ad-free?
Not completely. On X and Instagram, Crux takes the ads it recognises out of the site's data before they are drawn (on by default); on LinkedIn and Reddit it hides promoted posts on screen. Crux itself shows no ads. Signed in, the site still chooses and sends its ads and sees what you do. If one gets through, the shield in the dock has "I still see an ad", which shows you a report without your name or any address in it. You read it first and send it yourself.

### Can I turn the pause and the limits off?
Yes. Settings > Calm changes each rule on its own, and "Turn all of this off" does it in one step.

### Can links from other apps open in Crux?
Yes. Share a link to "Open in Crux". On Android 12 and newer, links to the five sites open in their Crux tab once you allow them under Settings > Browsing and feeds > Links from other apps. On Android 11 and older, Android asks whether to open them in Crux or your browser until you pick one. Other links open in your browser.

### Does Crux store my password?
No. You sign in on each site's real login page inside its own tab. Crux never asks for or reads your password.

### Can I use Crux without signing in?
Yes. Every site opens signed out, and the RSS reader needs no account at all.

### Can I import my feeds from another RSS reader?
Yes. Export OPML from your old reader and import it in Crux. You can export your Crux feeds as OPML too.

### Is Crux on Google Play or F-Droid?
Not yet. Install the APK from GitHub Releases or through Obtainium.

### Does Crux work on degoogled phones?
It needs a WebView (Android System WebView or a fork of it) and no Google account or Play Services. The optional AI model downloads from Hugging Face.

### Was Crux built with AI?
Yes. Crux was built with a lot of help from Claude, and many commits say so. The maintainer reviews and maintains the code, and every release is built and signed in GitHub Actions.

## Building from source

Prerequisites: JDK 17+ and the Android SDK (API 34+). A release build also needs Rust with both Android targets and an Android NDK (r25 or later), for the ad-block engine ([details](native/adblock/README.md)). A debug build works without them; its browser then blocks with a smaller built-in list.

```bash
# Debug APK, the one to install for testing
./gradlew :app:assembleDebug

# Release APK (unsigned unless signing.properties is set up)
./gradlew :app:assembleRelease

# Unit tests
./gradlew :app:testDebugUnitTest
```

Outputs: `app/build/outputs/apk/debug/app-debug.apk` and `app/build/outputs/apk/release/app-release.apk` (`app-release-unsigned.apk` without signing set up, which will not install).

## Contributing

Contributions are welcome. Please read [CONTRIBUTING.md](CONTRIBUTING.md) before opening a pull request, and [SECURITY.md](SECURITY.md) to report a vulnerability privately.

## License and acknowledgments

Crux is free and open-source software under the **[GNU Affero General Public License v3.0](LICENSE)**.

Crux is built on [Flare](https://github.com/DimensionDev/Flare) by DimensionDev, also licensed under AGPL-3.0. Thank you to DimensionDev and the open-source community for that foundation.

Crux ships the scriptlets of [uBlock Origin](https://github.com/gorhill/uBlock) by Raymond Hill and contributors (GPL-3.0), in `app/src/main/assets/ubo-scriptlets.json`, and reads the public filter lists of uBlock Origin, EasyList and Brave through "Get site fixes" (on by default). A few of Crux's built-in rules, for LinkedIn's sponsored posts and Instagram's Reels ads, come from [AdGuard Filters](https://github.com/AdguardTeam/AdguardFilters) (GPL-3.0). Crux's own browser runs [adblock-rust](https://github.com/brave/adblock-rust), the engine of Brave's ad blocker (MPL-2.0), and links are cleaned with [Brave's rules](https://github.com/brave/adblock-lists) (MPL-2.0). Thank you to everyone who keeps those lists and that engine current.
