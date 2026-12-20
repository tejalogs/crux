# Crux privacy policy

Crux is an Android app published under the GNU AGPL-3.0. This page says what it stores on your device and what it sends over the network. If the code and this page ever disagree, the code is the source of truth, and an issue at https://github.com/tejalogs/crux/issues is welcome.

## Short version

- Crux has no servers, no account, no ads, no analytics and no crash reporting. Nothing is ever sent to the Crux developer.
- Everything Crux stores stays on your device. Android backup and device-to-device transfer are switched off for the app.
- Crux talks directly to the sites you open, to the RSS feeds you follow, to GitHub to check for app updates (only if you turn this on), to GitHub for "Get site fixes" (Crux's own fixes and four public block lists; on by default, you can turn it off), and to Hugging Face when you download an on-device AI model.
- Inside a site you are signed in to, that site still sees and records what you do there. See [What Crux cannot protect inside a signed-in site](#what-crux-cannot-protect-inside-a-signed-in-site).

## What Crux stores on your device

All of this lives in the app's private storage and is removed when you uninstall the app or clear its data.

- **Web sessions.** Instagram, X, LinkedIn, Reddit and mastodon.social each load in their own WebView profile when the device's WebView supports multiple profiles, so the cookies, local storage and cache of one site are not shared with another. On a device without that support the sites share one WebView cookie jar and storage, which is still private to Crux. Third-party cookies are allowed by default, because Google and Apple sign-in popups need them; turn on "Block third-party cookies" in Settings > Privacy and security > Web protection to stop them. Where the sites share one cookie jar, that matters more, since a tracker embedded on two of the sites could recognise you across them. You sign in on the site's own page; Crux never sees or stores your password. Inside Crux you can clear one site's data (Settings > Accounts and sites > Web sessions) or sign out on the site.
- **RSS data.** The feeds you follow, articles you opened, cached feed content, your reading list (including offline copies of the text and formatting of articles you saved), and the place where you stopped reading each article.
- **Your choices.** Settings, content filters, search history and the list of platforms you turned on. Current versions of Crux have no field for AI or translation API keys. Translation keys saved by an older version can still be in your settings; they are stored encrypted, with a key kept in the app's private storage. An AI server address and key saved by an older version are dropped when Crux reads its settings.
- **Local history.** Posts and articles you viewed can be kept for searching on your device, with a retention period you set under Storage.
- **Diagnostics.** An optional on-device app log, and an optional traffic log of the hosts Crux's own HTTP client contacts (feeds, articles and similar), with what was removed or blocked. The traffic log does not include requests made by the web tabs. Both stay on the device.

### Data export

Settings > Storage > Export data writes a JSON file to a location you choose. It contains your feeds, filters, search history and settings. API keys left over from older versions (cloud translation or AI) are blanked in the file, since Crux no longer uses them. It does not contain web sessions or cookies: those stay in each site's WebView profile. Treat the file as private; Crux shows a warning before exporting.

## What Crux sends over the network

- **The web sites you open.** The Instagram, X, LinkedIn, Reddit and mastodon.social tabs load the real sites in a WebView, so those companies receive the usual requests and see your activity while you are signed in, under their own privacy policies. Most of Crux's page tweaks only change what is displayed. The optional Strict level refuses requests to known tracker hosts; it is the default for Reddit and mastodon.social only. Crux removes tracking parameters from links it opens. If you turn on Global Privacy Control (off by default), Crux sets the `navigator.globalPrivacyControl` JavaScript property on sites set to Strict only. It is not sent as a `Sec-GPC` request header, and sites may ignore it.
- **RSS feeds.** Crux fetches the feeds you add, and the article pages and images they point to, directly from their publishers. Images inside an article load from wherever the publisher hosts them, often a content delivery network (for example substackcdn.com for Substack publications or i0.wp.com for WordPress sites). Crux does not route feeds through RSSHub or any other proxy.
- **Full articles.** If a feed already contains the whole article, Crux shows it without contacting the publisher's site. If the feed has only a summary, Crux fetches the article page from the publisher when you open it, never in the background.
- **Best reads: Hacker News.** The optional "Hacker News: Best" source uses Hacker News's official API (hacker-news.firebaseio.com) instead of a feed. Crux asks it for the current best-stories list and then for each of the top 30 stories: about 31 small requests, at most once every 30 minutes. Crux keeps stories with at least 150 points and 20 comments; that filtering happens on your device. Y Combinator hosts this API on Google Firebase, so Google, as the host, sees your IP address and these requests. The source is off unless you add it.
- **Discussions.** When you tap Discussion on a Hacker News or Lobsters story, Crux fetches that one comments page from the site itself (news.ycombinator.com or lobste.rs) and shows it in the reader. Nothing is fetched until you tap.
- **Links.** Links you tap open in your phone's default browser. Links to the sites Crux shows can open in that site's own Crux tab instead.
- **App update check.** Off until you turn it on, at setup or in Settings > About. (An install that already checked under an older version, where checks were on by default, keeps them on.) When it is on, Crux asks the GitHub releases API (api.github.com) whether a newer version exists, at most once per app launch and at least 6 hours after the last check, with the user agent `Crux-Android-App`. GitHub sees your IP address and that a Crux install checked for updates. If you choose to install an update, the APK is downloaded from GitHub.
- **Get site fixes.** On by default, as in Brave and uBlock Origin; turn it off in Settings > About (if you had turned it off before, it stays off). When it is on, Crux checks, when it starts or comes back to the screen and at most every two hours, for a small file of rule fixes and a small copy of the block lists' lines for the five sites (a few KB, rebuilt several times a day), both published from its GitHub repository (tejalogs.github.io). It also downloads four public block lists that Brave turns on by default (uBlock Origin turns on three of them too): uBlock Origin's quick fixes and filters and EasyList (all from ublockorigin.github.io), and Brave's own list (raw.githubusercontent.com). On mobile data it fetches only the two small lists (uBlock Origin's quick fixes and Brave's), about 100 KB a day; the other two, about 1.3 MB together, wait for Wi-Fi and are fetched every one to three days. While Crux's small copy is current (built within two days), all four full lists are fetched only weekly as a backstop, the small lists on any network and the large ones on Wi-Fi; the copy itself is a few KB per check, at most every two hours, on any network. Turning the switch back on fetches all four at once, about 1.4 MB, even on mobile data. Those hosts see your IP address and the request. Crux keeps only the lines for Instagram, X, LinkedIn, Reddit and mastodon.social. It uses them to hide things on screen and to run uBlock Origin's scriptlets, which are built into the app, on those sites; a list chooses a scriptlet and its settings; only uBlock Origin's own lists may use its "trusted" scriptlets, which can rewrite a page's scripts or data, as in uBlock Origin. On Instagram and LinkedIn the lists may only hide things: no list scriptlet runs there, and nothing blocks a request. The exceptions are Crux's own two Instagram ad-data switches, below. On a site set to Standard no list may block a request. No list may click, close or navigate, write cookies or site storage, or add HTML on any of the five sites. Crux also always skips list lines that would tell Instagram the visitor is a crawler. Turning the switch off deletes the downloaded files.
- **"I still see ads" report.** In a site's settings, this button opens a pre-filled GitHub issue in your browser. It holds only the app and Android versions, that site's protection level and switches, whether Get site fixes is on and its version, and how many ads got past X's data filter in this session. Nothing is sent unless you submit the issue yourself on GitHub.
- **Remove ads from X's data.** On by default. Crux reads X's own feed responses inside the X tab and drops promoted entries before X draws them, with uBlock Origin's own scriptlets, as Brave and uBlock Origin do. Nothing is downloaded or sent anywhere for this, but it changes X's network functions in that page, which X could notice; turn it off in Settings if that worries you. While it is off, no filter list may change X's network functions either.
- **Remove story and Reels ads from Instagram's data** and **Remove feed ads from Instagram's data** (in the next release). Both on by default. Inside the Instagram tab, Crux drops the ads Instagram slots between stories and between Reels (its separate ad lists `data.xdt_injected_story_units.ad_media_items` and `data.xdt_injected_reels_units.ad_media_items`, with uBlock Origin's story rule, as Brave runs it, and a narrower form of AdGuard's Reels rule) and the feed posts Instagram itself marks as ads (Crux's own rule, which reads only the two places Instagram keeps its feed, never leaves a batch of posts empty, and leaves data in any other shape as sent) from the data the page reads. Nothing is downloaded or sent anywhere for this, and no request is changed or blocked, but it changes how that page reads its data (`JSON.parse`), which Instagram could notice; turn either off in Settings if that worries you. They are the only scriptlets Crux runs on Instagram and its only changes to Instagram's data; other ads there are only hidden. On an Android System WebView too old to run scripts as a page starts, they start only once the page has loaded, so the first stories or posts may still show ads.
- **On-device AI model downloads.** When you download an AI model, it comes from Hugging Face (huggingface.co and its download servers). Hugging Face sees your IP address and which model you chose. Your prompts are not sent.
- **Safe Browsing.** Android's WebView checks page addresses against Google Safe Browsing in every site tab and in the built-in browser page. It compares a hash of the address with a list kept on the device; only when part of a hash matches does it ask Google about that short hash prefix, not the full address. It needs Google Play Services and does nothing on devices without them. This is a WebView feature, not something Crux operates.

### AI features (smart replies, summaries, carousels)

Crux AI features run on your device with an on-device model. Prompts and the text they are about are not sent to any AI server, and no cloud AI accounts or keys are used. The only network traffic is the model download described above. If you enter the local address of an Ollama server running on this phone (off unless you change it; only loopback addresses are accepted), the AI agent sends prompts to that server. Any app on the phone could be listening on that address.

Older versions of Crux could point AI at an OpenAI-compatible server. A setting like that is never used. When Crux reads its settings it switches that setting to on-device and drops the server address and key, so AI features, the AI agent, Smart Reply and exports all see on-device. Importing a backup never changes the AI setting on this device.

## What Crux cannot protect inside a signed-in site

Crux shows each site's real web page. Some things no app can stop without changing how the site works, and trying would make your account look like it runs a modified client, which is how accounts get flagged or locked.

- **The site's own tracking.** While you are signed in, the site's pages record what you view, how long you look at it, how far you scroll, which videos you watch, what you type and search, and what you tap. This goes to the same servers that send you the feed, so it cannot be blocked separately.
- **Ads.** Ads are still requested, chosen using your profile and delivered inside the feed. On X, Crux takes the ads X marks out of the feed's data before X draws them (on by default), so X's page does not draw them; elsewhere Crux can hide some of them on screen, but the site still counts them as shown. Either way the site chose and sent them.
- **Your activity on the site.** The site knows everything you do on it: follows, likes, messages, posts and searches. That is the service itself.
- **Linking across sites.** All sites see the same IP address and the same device details (screen, fonts, graphics, time zone, and a browser version that says it is an Android WebView). Sites and ad networks can use these to link your visits even with separate profiles. Crux does not fake these details, because faking them on signed-in accounts is detectable and gets accounts flagged. Only a VPN changes the IP address, and some sites challenge sign-ins from VPN or Tor addresses.
- **Signing in with Google or Apple.** Using Google or Apple to sign in tells that company which service you use. Instagram's sign-in can also link your account with Facebook and Meta's Accounts Center. Signing in with an email address and password avoids this.
- **Short links.** Opening a t.co or lnkd.in link tells X or LinkedIn that the link was opened.
- **Links to a bare domain.** With Clean outgoing links on, when you tap a link to a site's front page (for example whatwentviraltoday.com) in a site tab, Crux first sends that site one HEAD request, without cookies, to see whether it redirects. If it redirects to another company's page as an ad address (its own tracking tags say so, or the domain is on Crux's list), Crux opens that page directly with the tracking tags it knows removed, and names both sites. Otherwise the link opens as usual. That site therefore gets one extra request from Crux's own client just before your browser visits it. Links whose text shows a domain on that list also get an "ad address" label in the page; the label needs no request.
- **The WebView's own traffic.** The Android WebView, which is part of your phone, downloads its own updates and Safe Browsing lists and may send crash reports if you allowed usage and diagnostics on your phone. Crux turns off the WebView's usage statistics, which is the only switch an app has.
- **Keyboard and accessibility apps.** Your keyboard app can learn from, and sometimes sync, what you type. Accessibility tools you installed can read the screen. Crux cannot fully control either.

What you can do: change the settings on the site itself. Settings > Privacy > Privacy Checkup opens the privacy settings each site offers (for example ad personalisation, off-site activity, AI training on X and LinkedIn, and download your data) in that site's Crux tab. Crux only opens the page; you make the change there.

## Permissions

- **Internet**, for all of the above.
- **Network state**, to tell Wi-Fi from mobile data, so the large block lists wait for Wi-Fi.
- **Notifications**, for update and download notices.
- **Install other apps** (`REQUEST_INSTALL_PACKAGES`), so Crux can hand an update you downloaded from GitHub to Android's installer. Android asks you before anything is installed.
- **Write to external storage**, requested only on Android 9 and older, to save images you export.

## Children

Crux is not directed at children and collects no data about anyone.

## Changes

Changes to this policy are made in the public repository, where the history is visible.

## Contact

Open an issue at https://github.com/tejalogs/crux/issues.
