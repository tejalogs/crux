# Site rules overlay

Crux hides parts of Instagram, X, Reddit, LinkedIn and Mastodon with built-in rules. When a site changes its page, a rule can go stale. The overlay lets us fix that without an app release.

It is a small JSON file served from GitHub Pages. The app fetches it only if the user turned on the switch. Apps check at most every 12 hours.

## Why it is declarative only

The file can add or remove selectors, add labels, or switch a tweak off. It cannot carry JavaScript or raw CSS. The app rejects the whole file if it tries. So if the file were ever tampered with, the worst case is that it hides content on these sites.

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
  }
}
```

- Tweak keys must match a `SiteTweak` name exactly.
- Fields: `disable`, `addCss`, `removeCss`, `addPostLabels`, `addHeadingLabels`, `addTabLabels`, `addPromptLabels`, `addButtonLabels`.
- `removeCss` matches a built-in selector by exact text.
- Selectors may not contain `{ } < @ ; \` or a backtick, nor `url(`, `expression(` or `javascript:`.
- Limits: 64 KiB file, 100 tweaks, 40 entries per list, 300 chars per selector, 60 per label.
- Any problem rejects the whole file. The app keeps its last good file.

## Ship a fix

1. Edit `web/rules/site-rules.json`.
2. Bump `version`.
3. Push to `main`. GitHub Pages deploys it at `https://tejalogs.github.io/crux/rules/site-rules.json`.
4. Apps that opted in pick it up within 12 hours.

## Kill a broken switch remotely

Set `"disable": true` for that tweak and bump `version`. The tweak turns off for every opted-in app on the next check.

## Tests

`SiteRulesOverlayTest` parses the real `web/rules/site-rules.json`. If the file is invalid, the test fails, so a bad file cannot be published unnoticed. Run the unit tests before you push.

## Public block lists

The same "Get site fixes" switch downloads four public lists weekly (uBlock Origin filters and
annoyances, EasyList, AdGuard annoyances) and keeps only the lines for the five sites. Nothing from
them ships in the app. Plain selectors become CSS; `:has-text`, `:upward` and nested `:has` run in the
page. Scriptlets and style rewrites are ignored. A list rule is dropped on a page when it would hide
what someone wrote, most of the feed or the page. A text step on a post matches a whole short label
only. Downloads made in the background apply at the next app start.
