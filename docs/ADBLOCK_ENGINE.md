# The ad-block engine of Crux's own browser

Links in a feed open in Crux's own browser. It stops ads and trackers with the engine Brave uses, [`adblock-rust`](https://github.com/brave/adblock-rust), and with the public lists Brave and uBlock Origin use. Crux writes no blocking rules of its own there: when an ad gets through or a page breaks, the fix belongs in the lists, where it helps everybody.

The engine is a Rust library of about 3 MB. It is built from source in `native/adblock` with the app and never fetched as a finished file.

Nothing on this page was seen on a phone yet. What was measured was measured on a Linux computer, and the Android library is only built on CI.

## Where it runs, and where it never does

Only in Crux's own browser (`ui/screen/browser`). It must never run in the tabs of the five sites people sign in to: Instagram, LinkedIn, X, Reddit and Mastodon. Their accounts can notice missing requests and changed pages, and Instagram flagged an account for automation in October 2026. Those tabs have their own, much gentler rules ([`SITE_RULES.md`](SITE_RULES.md), `CommunityListsUpdater.kt`).

Two things keep it that way:

- `PageBlockers` is used by the browser only. Do not hand it to a site tab.
- When someone opens a page of one of the five sites in the browser, `isLeftAlone` answers for every request and every page that nothing is stopped, hidden or run there.

A page itself always loads, whatever the lists say about its address. The engine only judges what a page asks for.

## The parts

| File in `data/adblock` | What it does |
| --- | --- |
| `PageBlocker.kt` | What the browser sees of all this. |
| `PageBlockers.kt` | The one blocker of the app, and the ways to load it early and to fetch lists by hand. |
| `AdblockPageBlocker.kt` | Asks the engine, or the built-in host list while there is none. Never throws. |
| `CurrentEngine.kt` | The engine at work, asked by many threads while a newer one takes its place. |
| `EngineKeeper.kt` | Loads, builds, refreshes and recovers. |
| `BrowserList.kt` | The lists. |
| `ListFetcher.kt`, `ListStore.kt` | Fetching and keeping them. |
| `EngineScriptlets.kt` | uBlock Origin's scriptlets in the engine's form. |
| `RequestStandIns.kt` | What to answer a stopped request, where a list names something for it. |
| `AdblockNative.kt` | The native methods. |

## The lists

| List | From | Needed |
| --- | --- | --- |
| EasyList | ublockorigin.github.io | yes |
| EasyPrivacy | ublockorigin.github.io | |
| uBlock filters | ublockorigin.github.io | yes |
| uBlock filters: Unbreak | ublockorigin.github.io | yes |
| uBlock filters: Badware risks, Privacy, Quick fixes | ublockorigin.github.io | |
| EasyList: Cookie Notices, uBlock filters: Cookie Notices | ublockorigin.github.io | |
| Brave Unbreak | raw.githubusercontent.com | |
| IndianList, on phones in India, Sri Lanka and Nepal | easylist-downloads.adblockplus.org | |

There is no engine without the three needed ones. Any other may be missing: some networks refuse `raw.githubusercontent.com`, for example. The browser's details show when the needed ones were last current; `BlockerStatus.lists` has the names of all in use.

**When they are fetched.** Never for someone who does not use the browser. While it is in use Crux looks at most every half hour whether a list is due: three days after it was last known to be current. A try that failed is repeated after an hour at the earliest, and by the same rule. On mobile data the first time counts all the same, because without the lists there is no engine, but after that a list is due only when it is two weeks old. By itself Crux fetches nothing while Android's Data Saver is on, or while "Get site fixes" is off. "Get them now" fetches on any network. The first time comes to about 2.5 MB compressed, 2.7 MB with the IndianList (December 2026, added up from the servers' answers). Later ones come to the lists that changed, which is most of them.

**How.** Encrypted, only from the three hosts above, no redirects, no cookies, a User-Agent that is the same on every phone, and only the text that changed (ETag). A new text takes the place of the old one only when it arrived whole, begins like a filter list and is long enough. Otherwise the last good copy stays. The hosts see the phone's IP address and that a Crux app asks for lists. They never see what someone reads: every request and page is judged on the phone.

**Where the phone is** comes from its languages and its time zone. Nothing is looked up.

**Cookie notices** are hidden, never answered. Hiding a notice is neither a yes nor a no to it.

To add a list, add an entry to `BrowserList` (and its name to `strings_ux_engine.xml`); for one country, give it `regions`. A new host also goes into `LIST_HOSTS`. Only uBlock Origin's own lists may be `trusted`.

## What a rule can do

- **Stop a request.** Android's WebView does not say what a request is for, so the browser may give two guesses, for example script and fetch. A request is stopped when a rule fits either guess, unless an exception fits either guess too. Exceptions are written after a page broke, and an ad that gets through is a smaller fault than a broken page. `$important` rules stand above exceptions, as in uBlock Origin.
- **Name a stand-in** for a stopped request (`$redirect`): an empty script, a clear picture, a moment of silence. `stand_ins.rs` has the common ones, about seven in ten of those rules. The others imitate one ad company's script and are not here; those requests get an empty answer.
- **Hide something**, or style it. A style is used only when it cannot load anything and cannot break out of its rule (`style.rs`).
- **Run one of uBlock Origin's scriptlets** that ship with the app (`assets/ubo-scriptlets.json`). A list names it and gives its settings; it cannot bring code. Two limits hold for every list. A scriptlet uBlock Origin keeps for trusted sources runs only for its own lists. And those that click, navigate, or write cookies or site storage are left out (`neverRuns` in `ListScriptlets.kt`), so some cookie-notice rules do nothing here.

Rules that need powers an app does not have are dropped by the engine or before it: changing headers, filtering HTML on its way in, `$removeparam`. uBlock Origin's `!#if` blocks are read for a Chromium browser on a phone without an extension's powers. Where a condition holds a word nobody here knows, neither side is used.

## The saved engine

Building from the lists takes about half a second on a computer and will take a few seconds on a phone, so the built engine is saved (about 12 MB) and read back at the next start in a few milliseconds. All of it, lists included, lies in the app's private storage (`no_backup/browser_lists`).

The engine accepts any file of its own format, even one made from other lists. So the file's name holds a fingerprint of the engine's version, the app's version and the text of every list. When anything of it changed, the file does not exist and a new engine is built.

## When something fails

| What happens | What the person gets |
| --- | --- |
| No lists yet, or a needed one is missing | The built-in host list, and the shield says so |
| This build has no library | The built-in host list for good, and the shield says that this copy was built without the engine (`BlockerStatus.engineMissing`). Nothing is fetched |
| A list cannot be fetched | The last good copy. That list is tried again an hour later |
| A host cannot be reached at all | The same, for all of its lists at once. It is not tried again for each of them |
| The saved engine is damaged | It is built anew from the saved lists |
| A build fails | The engine at work stays |
| One question fails inside the engine | That request goes through, and a fresh engine is loaded. When the third fresh one fails too, the host list stays until the lists change, the person asks for them or the app starts again |
| The native code takes the app down while loading | The next start builds a new engine. After three such starts in a row it is left alone until the lists change or the person asks for them |

No page ever waits for any of this. Reasons go to Android's log under `PageBlockers`.

## Building and testing

[`native/adblock/README.md`](../native/adblock/README.md) says what is needed and how to do it by hand. In short:

- A debug build without Rust or an NDK warns, and its browser uses the host list.
- A release build without them stops. `-Pcrux.withoutAdblock=true` lets it through on purpose.
- The JVM tests in `org.crux.data.adblock` use the real engine, built for the computer they run on. Without Rust they are skipped; on CI they fail.
- CI installs a pinned Rust with both Android targets, uses the NDK its runner brings, and looks into the finished APK: the library must be there for both processors, laid out for 16 KB memory pages.

F-Droid's build server needs Rust with both targets and an NDK in the recipe. F-Droid may also mark the app with "TetheredNet", because the addresses of the lists are fixed in the app.

## Updating the engine

1. Read the [releases](https://github.com/brave/adblock-rust/releases) of `adblock` since the version in `Cargo.toml`. Look for changes to the format of saved engines, to resources and to which rules are understood.
2. Raise the exact version in `native/adblock/Cargo.toml`, in both places, and `ENGINE_VERSION` in `src/engine.rs`, which is part of the saved engine's name. Then `cargo update -p adblock`.
3. `cargo test` there, then the measurement on real lists. Compare how many rules each list loses with the table below.
4. `./gradlew :app:testDebugUnitTest --tests "org.crux.data.adblock.*"`.
5. Read the licences anew for the README, and the version in `OpenSourceLibrary.kt`.

Raise the crate's own version whenever our code reads the lists differently, so phones build a new engine.

## Measured

On a Linux computer (x86-64, 4 cores), release build, with twelve real lists of December 2026: 7.7 MB, about as much as the set above, though not the very same files (an annoyance list stood in for the cookie lists).

| | |
| --- | --- |
| Library | 3.1 MB, 1.3 MB compressed |
| Building from the lists | 0.42 to 0.44 s, 47 MB of memory on top while it runs |
| Saving, and reading back | 13 ms, 12 ms |
| The saved engine | 11.7 MB on disk, about 11 MB in memory |
| One request with one guess, with two | 10 to 14 µs, 21 to 28 µs |
| Rules for one page | 0.1 to 1.1 ms, 2 to 34 KB of CSS |
| 1,000 class names | 0.2 ms |

Asked from Java, through the native methods the app uses, one request took 13 to 33 µs and one page about 0.7 ms. All of it, building included, also ran on threads with a stack of only 256 KB. Memory did not keep growing over 430,000 requests, 12,000 pages and 60 engines loaded and let go.

The engine answers one request at a time. Eight threads asking without a pause got about 21,000 answers a second together. The time grows with the length of an address: 0.25 ms for 8,000 characters, but a third of a second for a million made up of nothing but ad words. So the app hands over the first 32,000 characters at most (`CurrentEngine.kt`), which took 9 ms at worst.

Rules each list lost there, of all it has: EasyList 7 of 84,860, EasyPrivacy 3 of 57,179, uBlock filters 154 of 11,474 (its main file and those for 2024 to 2026 and for phones), Privacy 275 of 1,775, Quick fixes 25 of 496, Unbreak 96 of 2,553, Brave Unbreak 22 of 898.
