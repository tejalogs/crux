# Crux UX audit — 21 Dec 2026

Code audit of `main` at `50c084e2c` (after v2.3.0, before the v2.4.0 tag commits). First step of the UI and UX work in `docs/CRUX_DIRECTION.md`.

## How this was done, and its limits

- Four read-only audits of the code: first launch and writing help, the home shell and live tabs, Settings, and the reader. They produced 69 findings.
- The 49 that mattered most were then re-checked by a second, independent pass that tried to disprove each one against the code: 40 confirmed, 7 partly right (corrected below), 2 wrong (dropped).
- The other 20 are minor and were not re-checked. They are listed under "Not re-checked".
- **Nothing here was seen on a phone.** No device or emulator was available. Layout, timing and TalkBack claims need the checklist at the end.

Impact and size below are the second pass's ratings. Size: S is under about 30 lines in one file, M is one screen, L crosses screens.

## Where the findings stand

Written 25 Dec 2026. File names and line numbers below are those of 21 Dec and no longer all exist.

- **1 to 16: fixed** on `ux/fix-first` (pull request 43).
- **17, 18, 19, 20: fixed.** A shield in the dock, or in a site's own bar, opens that site's switches. All five sites share one screen for links and sign-in, with one menu, one error page and one meaning of the arrow. Settings search finds single switches.
- **21: fixed.** Crux still gives sites no camera, microphone or location, and now says so when a site asks.
- **22, 23: fixed.** Settings starts with "Ads and distractions" and "Calm". "Get site fixes" is on the first of them.
- **24: fixed.** A note explains the tap zones once, and the screen may go dark after five minutes without a page turn.
- **25, 26, 28: fixed.** Roles and states for the site picker and the site cards, 48dp for everything in the dock and for its handle.
- **27: fixed** on 27 Dec. A new post sheet replaces Omni-Scribe. Its choices show and announce which one is selected, and 48dp arrows with "2 of 5" replace the page dots.
- "Decisions for Teja" and "Low priority" are as they were, except: "Blocked hosts" are gone as a separate tool where Brave's engine does that work, and the outdated strings named there were removed. Since 27 Dec a day without a Digest says so above the full list, and the picks no longer change once you have started reading them.

None of this has been seen on a phone. The checklist at the end still applies.

## Fix first: small changes, real harm

| # | Problem | Where | Size |
|---|---|---|---|
| 1 | Reading List items delete on one tap of a 34dp icon beside Mark read. No confirmation, no undo. The detail sheet's Delete does the same. | `ui/screen/readinglist/ReadingListScreen.kt` ~782, ~1093 | S |
| 2 | "Remove subscription" in the feed edit sheet deletes at once. The same action on the Subscriptions screen asks first. | `ui/screen/rss/RssSourceEditSheet.kt` ~485 | S |
| 3 | Snackbars on a live tab can sit under the floating dock, including "Also save this post to Crux?" with its Save button. | `ui/screen/home/LiveWebTab.kt` ~1746, `HomeTimelineScreen.kt` ~480 | S |
| 4 | The "Clear all sites' data" dialog names four sites; the code clears five. Mastodon is missing from the text. | string `web_tweaks_clear_all_message`, `settings/WebSessionsCard.kt` | S |
| 5 | The reader opens as a fixed cream (Sepia) page even when the app is dark. | `ui/screen/rss/ReaderSettings.kt` ~78 | S |
| 6 | A failed or offline feed refresh shows nothing while articles are on screen, and no "last updated" time exists. `errorCount` and `lastSyncedAt` are recorded but never shown. | `ui/screen/rss/NativeRssFeedList.kt`, `rss/RssModels.kt` | S |
| 7 | Adding a feed or importing OPML shows raw exception text. A plain-language mapper already exists (`toRssSyncError()`). | `RssSourceEditSheet.kt` ~202, `OPMLImportSheet.kt` | S |
| 8 | The Reading List note field saves on every keystroke and rebuilds its draft from the saved value, so typing can lose characters. | `ReadingListScreen.kt` ~1136, ~1265 | S |

## Fix next: the app says something it does not do

These break the direction's rule "say what it does".

| # | Problem | Where | Size |
|---|---|---|---|
| 9 | "Skip" in onboarding finishes setup and subscribes a new user to two starter feeds per category, without showing the list. | `ui/screen/crux/CruxOnboarding.kt` ~361, ~579 | S |
| 10 | The first launch contacts `tejalogs.github.io`, `ublockorigin.github.io` and `raw.githubusercontent.com` before onboarding mentions it. The disclosure is one sentence in a long paragraph on the last step, and there is no switch there. A code comment says a new install makes no network call. | `MainActivity.kt` ~236, `SiteRulesUpdater.kt` | S |
| 11 | Smart Reply's main button says "Reply in thread" but opens a new-post composer. | `status/action/SmartReplyBottomSheet.kt` ~935 | S |
| 12 | Omni-Scribe's "Attach carousel images" says text and slides are sent together. On the Composer path the slides are rendered and thrown away. (True for the Share path.) | `status/action/OmniScribeBottomSheet.kt` ~900 | S |
| 13 | Editing the post text in Omni-Scribe silently replaces hand-edited slides. | `OmniScribeBottomSheet.kt` ~181 | S |
| 14 | The Reading List empty state tells you to bookmark on X, Instagram, LinkedIn or Reddit even when the list is empty because of a filter. It leaves out RSS and Mastodon. | `ReadingListScreen.kt` ~744 | S |
| 15 | "Share image" shares a link, not the image. | `LiveWebTab.kt` ~1879 | M |
| 16 | The Browsing subtitle promises a "Refresh" setting that does not exist. | string `settings_browsing_subtitle` | S |

## Then: reach and consistency

| # | Problem | Where | Size |
|---|---|---|---|
| 17 | Hide switches (Reels, promoted posts) are four taps from a site tab, the screen does not open on that site, and each card starts collapsed. Search finds the screen but not a single switch. | `settings/PrivacyTweaksScreen.kt` ~199, `SettingsSearchIndex.kt` | M |
| 18 | Instagram and LinkedIn opened from the side panel are separate screens with their own WebView, menu, error page and back behaviour. The same site from a dock pill is a different page. Sign-in is shared; scroll, history and menus are not. | `instagram/InstagramWebScreen.kt`, `linkedin/LinkedInWebScreen.kt` | L |
| 19 | On those two screens a crashed page shows "Unable to connect… check your internet connection". The other tabs show "Page stopped". | `InstagramWebScreen.kt` ~909, `LinkedInWebScreen.kt` ~493 | S |
| 20 | The top-bar arrow leaves the page on X, Reddit and Mastodon side-panel screens but walks back through history on Instagram and LinkedIn. | `home/LiveWebShare.kt` ~728 | S |
| 21 | Camera, microphone and location requests from a site are refused with no message, so story camera, voice notes and calls look broken. File uploads still work. | `LiveWebTab.kt` ~949 | M |
| 22 | Privacy controls are spread over Privacy, Site tweaks, About ("Get site fixes"), Advanced (Blocked hosts, reset) and Accounts (clear all). Storage housekeeping and the AI engine sit in Advanced, away from Storage and AI. The app carries "this moved" notes to explain. | `ui/screen/settings/` | L |
| 23 | "Get site fixes", the switch for the ad and tracker lists, is in About with a description of about 700 characters. | `settings/AboutScreen.kt` ~233 | S |
| 24 | In Pages mode (the default) the left and right 30% of the screen turn pages and hide the bar; only a centre tap brings it back, and nothing says so. The screen is kept on while an article is open. | `rss/RssDetailScreen.kt` | S |

## Accessibility floor

| # | Problem | Where | Size |
|---|---|---|---|
| 25 | The onboarding platform picker has no checkbox role or state, so TalkBack never says whether a site is selected. | `CruxOnboarding.kt` ~966 | S |
| 26 | Dock targets are under 48dp: pills 44dp high, action buttons 42dp, hamburger 44dp. The handle that brings the dock back on Reels, Stories and DMs is 20dp. With six or seven tabs the pills are also narrow. | `home/HomeExpressiveComponents.kt` | S |
| 27 | Omni-Scribe chips are about 30–40dp with no selected state; page dots are 6dp tap targets. | `OmniScribeBottomSheet.kt` | M |
| 28 | The expandable site card in Site tweaks has no button role or expanded state. | `PrivacyTweaksScreen.kt` ~211 | S |

## Decisions for Teja, not bugs

- **Feeds only refresh when the app opens or you pull.** There is no background sync. That may be deliberate for privacy and battery; if so, say it in the reader.
- **Mastodon is mastodon.social only.** The tagline says so, but a saved `mastodonInstance` setting is read nowhere. Either support other servers or delete the setting.
- **Grayscale and Paper tint appear on the Settings hub and in Appearance.** The hub copies are deliberate shortcuts. Keep or drop.
- **With four or more tabs the dock shows icons only**, including the selected one. Fine for the five brand icons; several RSS tabs look alike.
- **Save and Smart reply have no dock button in landscape or on tablets.** The site's own bookmark button and the long-press menu still work there.

## Low priority and cleanup

- Tapping an article marks it read before it loads; there is no "mark unread" inside the reader (it exists on the list card).
- The Digest chip shows the full list when the Digest is empty (rare), and the Digest is rebuilt each time something is marked read.
- OPML import counts feeds you already follow as "imported", and overwrites their titles.
- Removing a tab in Tab settings has no undo, and the last tab can be removed.
- Clearing the traffic log or app logs, and "Replay welcome tour", run on one tap.
- Blocked hosts sits under Advanced > Diagnostics and does not apply to the five web tabs.
- No handling for HTTP or SSL page errors; the "Opening…" splash can wait a long time on a stalled connection.
- The sign-in step has two buttons that do the same thing.
- Hard-coded English in onboarding, the bookmark sheet, the reader and the Reading List.
- `Route.Settings.AppearanceDisplay` is never opened; seven AI and web-tweak strings are unused.
- `docs/ux/daily-brief.md` describes components that no longer exist. Delete it.
- No explicit reduced-motion handling. Compose may already follow the system setting; check on a phone.

## Checked and dropped

- **"A background rules update reloads the page you are reading."** Wrong. New rules are written to disk and applied at the next app start.
- **"Leftover Flare timeline settings are reachable."** Wrong. The tab editor shows only the controls that apply; the old timeline options are not rendered.

## Not re-checked (20 minor findings)

The largest theme, reported independently by two audits: one thing has several names. The saved list is called Bookmarks, Universal Bookmarks, Reading List, Bookmark Folder and Quick Saves. Feeds are called Feeds, Subscriptions and All Subscriptions. Others: jargon in AI and storage labels ("Hardware Backend", "Auto-prune expired cache"), three different switch-row components in Settings, three empty-state layouts in the reader, small text sizes in Smart Reply, and a crowded reader top bar.

## Phone checklist

1. First launch on a small phone at 1.3× and 2× text: scroll length of each step, whether Skip and Continue read as clear choices.
2. Snackbar and dock overlap on a live tab (finding 3).
3. Tab switching, rotation and return from the side panel: any blank flash or lost scroll.
4. Dock with 6 to 10 tabs, and the 20dp handle on Reels, Stories and DMs.
5. TalkBack on the Settings hub rows, the site cards, the dock pills and the onboarding picker.
6. Reader in Pages mode: tap zones against links near the edges; the cream page in a dark app.
7. Reading List: mis-taps between Mark read and Delete; typing a note quickly.
8. Feeds offline: what the list shows, and for how long.
9. System "Remove animations" on: what still moves.
10. Landscape phone: what is missing from a live tab.
