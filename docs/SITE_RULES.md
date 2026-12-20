# Site rules overlay

Crux hides parts of Instagram, X, Reddit, LinkedIn and Mastodon with built-in rules. When a site changes its page, a rule can go stale. The overlay lets us fix that without an app release.

It is a small JSON file served from GitHub Pages. The app fetches it while the "Get site fixes" switch is on, which it is by default; a person who turned it off keeps it off. Apps check at start, when they come back to the screen, and when a page reports a problem, at most every two hours. New rules apply at the next app start, so a page never rebuilds under someone.

## Why it is declarative only

The file can add or remove selectors, add labels, or switch a tweak off. It cannot carry JavaScript or raw CSS. The app rejects the whole file if it tries. Its `listRules` are filter list lines, read like a public list's: they can hide things or name one of uBlock Origin's scriptlets built into the app, with its settings, but never one uBlock Origin keeps for its own trusted lists. So if the file were ever tampered with, the worst case is that it hides content, prunes or edits site data, or turns off some of a page's own scripts on these sites, with the uBlock Origin scriptlets listed below; it cannot add code.

## Format

```json
{
  "schema": 1,
  "version": "2026-12-10.2",
  "minAppVersionCode": 34,
  "maxAppVersionCode": 99,
  "tweaks": {
    "XPromoted": {
      "addCss": ["[data-testid=\"placementTracking\"]"],
      "removeCss": ["div.old-selector"],
      "addPostLabels": ["Ad"],
      "disable": false
    }
  },
  "listRules": [
    "x.com##+js(json-edit-fetch-response, '..items[?..promotedMetadata!=null]', propsToMatch, graphql)",
    "reddit.com#@#+js(addEventListener-defuser, touchmove, .preventDefault())"
  ],
  "forwardingDomains": {
    "whatwentviraltoday.com": "tryvolume.app"
  }
}
```

- Tweak keys must match a `SiteTweak` name exactly.
- Fields: `disable`, `addCss`, `removeCss`, `addPostLabels`, `addHeadingLabels`, `addTabLabels`, `addPromptLabels`, `addButtonLabels`.
- `removeCss` matches a built-in selector by exact text.
- Selectors may not contain `{ } < @ ; \` or a backtick, nor `url(`, `expression(` or `javascript:`.
- `listRules`: uBlock Origin filter syntax. Each line must name one of the five sites. An exception (`#@#`) also switches off the same rule from the public lists, so a list rule that breaks a site can be turned off here. Apps before 2.2.0 ignore this field.
- `forwardingDomains`: known forwarding addresses, keyword domains that only redirect to another company's page with tracking tags. Each key is the domain a post shows, each value the site it forwards to. Links whose visible text is one of these get an "ad address for …" label in the page; nothing is fetched and the link is not changed. Both must be plain host names on different sites; at most 500. Apps before 2.3.0 ignore this field.
- Limits: 64 KiB file, 100 tweaks, 40 entries per list, 300 chars per selector, 60 per label, 200 list rules of 2,000 chars.
- Any problem rejects the whole file. The app keeps its last good file.

## Ship a fix

1. Edit `web/rules/site-rules.json`.
2. Bump `version`.
3. Push to `main`. GitHub Pages deploys it at `https://tejalogs.github.io/crux/rules/site-rules.json`.
4. Apps with "Get site fixes" on (the default) download it within about two hours of their next use and apply it at their next start.

## Kill a broken switch remotely

Set `"disable": true` for that tweak and bump `version`. The tweak turns off for every opted-in app on the next check.

## Tests

`SiteRulesOverlayTest` parses the real `web/rules/site-rules.json`. If the file is invalid, the test fails, so a bad file cannot be published unnoticed. Run the unit tests before you push.

## Public block lists

The same "Get site fixes" switch downloads four lists Brave turns on by default (uBlock Origin turns on
three of them too):
uBlock Origin's quick fixes (every 12 hours) and filters (daily), EasyList (every 3 days) and Brave's
first-party list (daily). Annoyance and AdGuard lists, off by default in uBlock Origin too, are left
out: on signed-in accounts they lifted Reddit's 18+ gate, collapsed X's timeline cells, hid an
Instagram style class and wrote site storage. On mobile data only the quick fixes and Brave's list
are fetched, except when the switch is turned on, which fetches all four once. On Instagram and
LinkedIn the lists only hide things (no scriptlets), and on a site set to Standard no list scriptlet
may block a request. No list scriptlet may click, close or navigate, write cookies or site storage,
or add HTML on any of the five sites. Crux keeps only the lines for the five sites. Nothing
from them ships in the app. Plain selectors become CSS; `:has-text`, `:upward` and nested `:has` run
in the page. Style rewrites are ignored. A list rule is dropped on a page when it would hide what
someone wrote, most of the feed or the page. A text step on a post matches a whole short label only.
Downloads made in the background apply at the next app start.

### The list mirror (since 2.4.0)

`tools/list-mirror/build.py` keeps only the four lists' lines that name the five sites and writes them
to `web/rules/list-lines.txt` (about 17 KB, 4 KB compressed), with a `! Generated-At:` stamp. The
Pages workflow runs it on every deploy and on a half-hourly schedule (GitHub runs it every 3 to 6 hours in practice), and redeploys only when the lines changed
or the live copy is nearly a day old. Apps fetch it on any network with the fixes file. While its
stamp is under two days old the app reads its rules instead of the full lists, and fetches the full
lists only weekly on Wi-Fi as a backstop; if the mirror stops updating, the app goes back to the full
lists on their own schedule. Mirror lines are read like Crux's own file: they may hide things and run
only the scriptlets Crux's own file may name, and on Instagram and LinkedIn list lines only hide things
(Crux's own two Instagram ad-data switches are the built-in exceptions).

### Lines Crux reads and refuses

Crux reads `;` inside a quoted attribute value and a backslash that escapes the open quote (uBlock
Origin's Instagram sponsored-post rule and EasyList's Reddit promoted rule need both), and treats
`selector:remove()` as a hide. Some list rules are refused in code, because Crux decides these
itself: on X anything keyed on an impression pixel (it makes the feed jump), on Reddit the 18+ gate
(Crux's own NSFW switch decides), and on LinkedIn `aria-label*="Promo"` and text rules on the whole
message list (both hide far more than ads).

### Scriptlets

`+js(...)` rules run uBlock Origin's own scriptlets, the same code Brave runs. The code is built into
the app (`app/src/main/assets/ubo-scriptlets.json`, GPL-3.0, from uBlock Origin's
`src/js/resources`); a list only picks a scriptlet by name and gives its settings. As in uBlock
Origin, the `trusted-*` scriptlets run only from uBlock Origin's own lists, `#@#+js(...)` turns one
off, and `#@#+js()` turns them all off on a site. Scriptlets run before the site's code, in the page.

To update them: set `UBO_TAG` and `UBO_COMMIT` in `tools/ubo-scriptlets/build.mjs` (the commit from
`git ls-remote https://github.com/gorhill/uBlock refs/tags/<tag>`), run
`node tools/ubo-scriptlets/build.mjs` from the repository root, and read the diff of the asset. Then
update the asset's sha256 in the build.mjs comment and in `ListScriptletsTest`, the version in the
uBlock Origin credit in `OpenSourceLibrary.kt`, and run the unit tests.

Crux's own `listRules` file is not signed, so its `+js(...)` lines may only name scriptlets that hide
or edit what a page shows: `json-prune`, `json-prune-fetch-response`, `json-prune-xhr-response`,
`json-edit`, `json-edit-fetch-response`, `json-edit-xhr-response`, `remove-class`, `remove-attr`,
`remove-node-text`, `set-constant`, `abort-current-script`, `abort-on-property-read`,
`abort-on-property-write`, `prevent-addEventListener`, `prevent-setTimeout`, `prevent-setInterval` and
`proxy-apply-config` (aliases such as `set` and `aeld` count). Any other is ignored. `set-constant` on a browser API the
WebView lacks (such as `Notification`) is skipped, so a site's own checks for it keep working.

The "Remove ads from X's data" switch uses the same scriptlets with Crux's own rule
(`X_AD_SCRIPTLETS`), so it works without the lists. On Instagram,
"Remove story and Reels ads from Instagram's data" (`INSTAGRAM_STORY_REEL_AD_SCRIPTLETS`, uBlock
Origin's story rule plus the narrow form of AdGuard's Reels rule) and "Remove feed ads from Instagram's
data" (`INSTAGRAM_FEED_AD_SCRIPTLETS`, Crux's own capped json-edit) are the only scriptlets that run. A
fixes file can switch either off under `tweaks` with `"InstagramStoryReelAdData": {"disable": true}` or
`"InstagramFeedAdData": {"disable": true}`. Apps older than those switches reject a file that names
them, so such a file must set `minAppVersionCode` to the first release that has them.
