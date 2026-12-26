#!/usr/bin/env python3
"""Builds web/rules/list-lines.txt: the lines of Crux's filter lists that name one of the five
sites Crux opens, so phones can fetch a few kilobytes often instead of several megabytes.

The app re-checks every line with its own parser, so this filter only has to keep a superset of
what the app would keep from the full lists (the same test as isForOurSites in CommunityRules.kt).

Lines of the three AdGuard lists are written as comments, "!~ <list> <line>". An app from before
they were added skips comments, and it must: it has neither the refusals those lists need nor the
link between a line and the person's switch. Newer apps read them (SwitchedLists.kt).

Usage: build.py OUT_FILE [--live URL] [--diff-url URL]
--diff-url only adds the per-site +/- comparison against the live copy to the job summary.
With --live, exits 3 (nothing to deploy) when the rules match the live copy and it is under
REBUILD_HOURS old and built from the same commit, so the site is not redeployed every half hour for nothing.
Exit 1 on any fetch or sanity failure: the live copy then stays as it is, and the app goes back
to the full lists once the live copy is two days old.
"""

import os
import re
import sys
import time
import urllib.request

SOURCES = [
    # id, url, licence, minimum lines in the full list
    ("ubo-quick-fixes", "https://ublockorigin.github.io/uAssetsCDN/filters/quick-fixes.min.txt", "GPL-3.0", 50),
    ("ubo-filters", "https://ublockorigin.github.io/uAssetsCDN/filters/filters.min.txt", "GPL-3.0", 500),
    ("brave-firstparty", "https://raw.githubusercontent.com/brave/adblock-lists/master/brave-lists/brave-firstparty.txt", "MPL-2.0", 500),
    ("easylist", "https://ublockorigin.github.io/uAssetsCDN/thirdparties/easylist.txt", "GPL-3.0 or CC BY-SA 3.0", 500),
]

# Read by newer apps only, each line under a switch of the person's. Without them the mirror is still
# good, so a failed fetch keeps the live copy's lines instead of stopping the build.
SWITCHED_SOURCES = [
    ("adguard-app-banners", "https://filters.adtidy.org/extension/ublock/filters/20.txt", "GPL-3.0", 500),
    ("adguard-other-annoyances", "https://filters.adtidy.org/extension/ublock/filters/21.txt", "GPL-3.0", 500),
    ("adguard-mobile-ads", "https://filters.adtidy.org/extension/ublock/filters/11.txt", "GPL-3.0", 500),
]
SWITCHED_MARK = "!~ "

# Who wrote the lists, and where each licence can be read, for the notice at the top of the file.
CREDITS = [
    "uBlock Origin filters and quick fixes, by the uBlock Origin team, GPL-3.0: https://github.com/uBlockOrigin/uAssets/blob/master/LICENSE",
    "Brave first-party list, by Brave Software, MPL-2.0: https://github.com/brave/adblock-lists/blob/master/LICENSE",
    "EasyList, by the EasyList authors (https://easylist.to/), GPL-3.0 or later, or CC BY-SA 3.0 or later: https://easylist.to/pages/licence.html",
    "AdGuard Mobile App Banners, Other Annoyances and Mobile Ads, by AdGuard, GPL-3.0: https://github.com/AdguardTeam/AdguardFilters/blob/master/LICENSE",
]
# The app looks for the build stamp in the first 20 lines and keeps no more of them than that.
MAX_HEADER_LINES = 20

SITE_HOSTS = {
    "x.com": ["x.com", "twitter.com", "mobile.x.com", "mobile.twitter.com"],
    "instagram.com": ["instagram.com", "www.instagram.com"],
    "reddit.com": ["reddit.com", "www.reddit.com"],
    "linkedin.com": ["linkedin.com", "www.linkedin.com"],
    "mastodon.social": ["mastodon.social"],
}
HOSTS = [host for hosts in SITE_HOSTS.values() for host in hosts]

# The fewest kept lines per site. One site's lines can vanish (a list renamed its rules, a fetch
# came back half empty) while the total stays above MIN_KEPT, and the phones would lose that
# site's rules for a day. Mastodon has few list rules, so it is not enforced.
SITE_FLOORS = {"x.com": 20, "linkedin.com": 15, "reddit.com": 8, "instagram.com": 2}

LINE = re.compile(r"^([^#\s]*)(#@?\??#)(.+)$", re.ASCII)
NEWLINES = re.compile(r"\r\n|\r|\n")
MAX_LINE_CHARS = 4000
MAX_LIST_CHARS = 12 * 1024 * 1024
MAX_OUT_BYTES = 400 * 1024
MIN_KEPT = 40
REBUILD_HOURS = 20
COMMIT = os.environ.get("GITHUB_SHA", "local")
TIMEOUT = 30
USER_AGENT = "Crux-list-mirror"


def covers(domain, host):
    # "com" alone is a list's way of saying "many sites", not one of these five.
    return host == domain or ("." in domain and host.endswith("." + domain))


def for_our_sites(line):
    match = LINE.match(line.strip())
    if not match:
        return False
    domains = [d.strip().lower() for d in match.group(1).split(",")]
    return any(not d.startswith("~") and d and any(covers(d, h) for h in HOSTS) for d in domains)


def sites_of(line):
    """The sites (keys of SITE_HOSTS) a kept line names, by the same test as for_our_sites."""
    match = LINE.match(line.strip())
    if not match:
        return set()
    domains = [d.strip().lower() for d in match.group(1).split(",")]
    return {
        site
        for site, hosts in SITE_HOSTS.items()
        if any(not d.startswith("~") and d and any(covers(d, h) for h in hosts) for d in domains)
    }


def site_counts(rules):
    """How many of the rule lines name each site (a line naming two sites counts for both)."""
    counts = {site: 0 for site in SITE_HOSTS}
    for line in rules:
        for site in sites_of(line):
            counts[site] += 1
    return counts


def floor_problems(counts):
    """One message per site below its floor; empty when the mirror is fit to deploy."""
    return [
        f"{site}: {counts.get(site, 0)} rules, floor is {floor}"
        for site, floor in SITE_FLOORS.items()
        if counts.get(site, 0) < floor
    ]


def summary_table(counts, live_rules, new_rules):
    """Markdown for the job summary: per-site counts and the +/- against the live copy."""
    live_counts = site_counts(live_rules) if live_rules is not None else None
    rows = ["### List mirror", "", "| Site | Rules | Live | Floor |", "| --- | --- | --- | --- |"]
    for site in SITE_HOSTS:
        live = "n/a" if live_counts is None else str(live_counts[site])
        floor = SITE_FLOORS.get(site, "none")
        rows.append(f"| {site} | {counts[site]} | {live} | {floor} |")
    if live_rules is not None:
        added = len(set(new_rules) - set(live_rules))
        removed = len(set(live_rules) - set(new_rules))
        rows += ["", f"Against the live copy: +{added} / -{removed} lines."]
    return "\n".join(rows) + "\n"


def write_summary(text):
    path = os.environ.get("GITHUB_STEP_SUMMARY")
    if not path:
        return
    try:
        with open(path, "a", encoding="utf-8") as handle:
            handle.write(text)
    except OSError as error:  # a summary is a courtesy; never fail the build for it
        print(f"summary not written ({error})", file=sys.stderr)


def fetch(url):
    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(request, timeout=TIMEOUT) as response:
        if response.status != 200:
            raise RuntimeError(f"{url}: HTTP {response.status}")
        body = response.read(MAX_LIST_CHARS + 1)
    if len(body) > MAX_LIST_CHARS:
        raise RuntimeError(f"{url}: too large")
    return body.decode("utf-8", errors="replace")


def split_lines(text):
    """Lines as the app reads them: only CR, LF and CRLF end a line (str.splitlines also breaks
    at other characters, which could cut a rule into one no list wrote)."""
    return NEWLINES.split(text)


def has_control(line):
    return any(ord(c) < 32 or 0x7F <= ord(c) <= 0x9F for c in line)


def rules_of(text):
    """The lines an app acts on: rules, and the marked ones of the AdGuard lists."""
    return [line for line in split_lines(text) if line and (line.startswith(SWITCHED_MARK) or not line.startswith("!"))]


def kept_lines(source, text):
    """The lines of one list that name a site of ours, each once. Raises when it is no filter list."""
    source_id, _, _, min_lines = source
    lines = split_lines(text)
    if len(lines) < min_lines:
        raise RuntimeError(f"{source_id}: only {len(lines)} lines, not a filter list")
    kept = [l for l in lines if len(l) <= MAX_LINE_CHARS and not has_control(l) and for_our_sites(l)]
    print(f"{source_id}: kept {len(kept)} of {len(lines)} lines", file=sys.stderr)
    return list(dict.fromkeys(kept))


def source_line(source):
    source_id, url, licence, _ = source
    return f"! Source: {source_id} ({licence}) {url}"


def main_body(read):
    """The lists every app reads, with a line naming each. Any failure stops the build."""
    body = []
    for source in SOURCES:
        body += [source_line(source)] + kept_lines(source, read(source[1]))
    return body


def is_hide_line(line):
    """Hide rules and exceptions to them: the app runs no script from the AdGuard lists."""
    rule = LINE.match(line.strip()).group(3)
    return not rule.startswith(("+js(", "^"))


def switched_body(read, live_text):
    """The AdGuard lists' hide lines, marked. A list that cannot be read keeps its live lines."""
    body = []
    for source in SWITCHED_SOURCES:
        mark = SWITCHED_MARK + source[0] + " "
        try:
            lines = [mark + line for line in kept_lines(source, read(source[1])) if is_hide_line(line)]
        except Exception as error:  # these lists are extra: the four above must still go out
            lines = [line for line in split_lines(live_text or "") if line.startswith(mark)]
            print(f"{source[0]}: not read ({error}); keeping {len(lines)} live lines", file=sys.stderr)
        body += [source_line(source)] + lines
    return body


def header_lines(now, commit):
    """What the file is, when it was changed and from what (GPL-3.0 section 5, MPL-2.0, CC BY-SA)."""
    day = time.strftime("%Y-%m-%d", time.gmtime(now))
    return [
        "! Crux list mirror: the lines of public filter lists that name x.com, twitter.com,",
        "! instagram.com, reddit.com, linkedin.com or mastodon.social, for the Crux app.",
        f"! Generated-At: {int(now)}",
        f"! Commit: {commit}",
        f"! Modified by the Crux project on {day}, from the lists named below: every line that names none of",
        f"! those sites was left out, and so were repeated lines, damaged ones and ones over {MAX_LINE_CHARS} characters.",
        "! AdGuard's script and HTML lines were left out too, and its other lines were marked with",
        '! "!~" and the name of their list. Nothing else was changed. The rules are their authors\' work:',
        *[f"! - {credit}" for credit in CREDITS],
        "! Each part keeps its own licence. The full lists are at the addresses in the Source lines.",
        "! Made by https://github.com/tejalogs/crux/blob/main/tools/list-mirror/build.py",
    ]


def check_floors(body, live_text):
    """Stops the build when a list lost too much, and writes the comparison for the job summary."""
    main_rules = [line for line in rules_of("\n".join(body)) if not line.startswith(SWITCHED_MARK)]
    if len(main_rules) < MIN_KEPT:
        raise RuntimeError("too few rules kept; a list may have changed format")
    counts = site_counts(main_rules)
    print("per site: " + ", ".join(f"{site} {n}" for site, n in counts.items()), file=sys.stderr)
    live_rules = None if live_text is None else rules_of(live_text)
    write_summary(summary_table(counts, live_rules, rules_of("\n".join(body))))
    problems = floor_problems(counts)
    if problems:
        raise RuntimeError("a site fell below its floor: " + "; ".join(problems))


def live_is_current(live_text, body, now):
    """True when the live copy holds the same rules, from the same commit, and is young enough."""
    stamp = re.search(r"^! Generated-At: (\d+)$", live_text, re.M)
    age_hours = (now - int(stamp.group(1))) / 3600 if stamp else 1e9
    # A scheduled run can replace a queued push deploy (one pending run per concurrency
    # group), so it also deploys whenever the live site was built from another commit.
    commit = re.search(r"^! Commit: (\S+)$", live_text, re.M)
    same_commit = commit is not None and commit.group(1) == COMMIT
    return same_commit and rules_of(live_text) == rules_of("\n".join(body)) and 0 <= age_hours < REBUILD_HOURS


def read_live(url):
    """The live copy, or None: a missing one just means there is nothing to compare with."""
    if not url:
        return None
    try:
        return fetch(url)
    except Exception as error:
        print(f"live copy not read ({error})", file=sys.stderr)
        return None


def main():
    args = sys.argv[1:]
    if not args:
        print(__doc__)
        return 2
    out_path = args[0]
    live_url = args[args.index("--live") + 1] if "--live" in args else None
    diff_url = args[args.index("--diff-url") + 1] if "--diff-url" in args else live_url
    live_text = read_live(diff_url)

    now = time.time()
    body = main_body(fetch) + switched_body(fetch, live_text)
    check_floors(body, live_text)
    if live_url and live_text is not None and live_is_current(live_text, body, now):
        print("unchanged and recent: nothing to deploy", file=sys.stderr)
        return 3

    text = "\n".join(header_lines(now, COMMIT) + body) + "\n"
    if len(text.encode("utf-8")) > MAX_OUT_BYTES:
        raise RuntimeError("mirror too large")
    with open(out_path, "w", encoding="utf-8") as handle:
        handle.write(text)
    print(f"wrote {out_path}: {len(text.encode('utf-8'))} bytes", file=sys.stderr)
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Exception as error:
        print(f"list mirror failed: {error}", file=sys.stderr)
        sys.exit(1)
