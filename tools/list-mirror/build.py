#!/usr/bin/env python3
"""Builds web/rules/list-lines.txt: the lines of Crux's four filter lists that name one of the
five sites Crux opens, so phones can fetch a few kilobytes often instead of about 1.4 MB.

The app re-checks every line with its own parser, so this filter only has to keep a superset of
what the app would keep from the full lists (the same test as isForOurSites in CommunityRules.kt).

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
    return host == domain or host.endswith("." + domain)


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
    return [line for line in split_lines(text) if line and not line.startswith("!")]


def main():
    args = sys.argv[1:]
    if not args:
        print(__doc__)
        return 2
    out_path = args[0]
    live_url = args[args.index("--live") + 1] if "--live" in args else None
    diff_url = args[args.index("--diff-url") + 1] if "--diff-url" in args else live_url

    body = []
    for source_id, url, licence, min_lines in SOURCES:
        lines = split_lines(fetch(url))
        if len(lines) < min_lines:
            raise RuntimeError(f"{source_id}: only {len(lines)} lines, not a filter list")
        kept = [l for l in lines if len(l) <= MAX_LINE_CHARS and not has_control(l) and for_our_sites(l)]
        body.append(f"! Source: {source_id} ({licence}) {url}")
        body.extend(dict.fromkeys(kept))
        print(f"{source_id}: kept {len(kept)} of {len(lines)} lines", file=sys.stderr)

    kept_rules = rules_of("\n".join(body))
    if len(kept_rules) < MIN_KEPT:
        raise RuntimeError("too few rules kept; a list may have changed format")
    counts = site_counts(kept_rules)
    print("per site: " + ", ".join(f"{site} {n}" for site, n in counts.items()), file=sys.stderr)
    live_rules = None
    if diff_url:
        try:
            live_rules = rules_of(fetch(diff_url))
        except Exception as error:  # the comparison is only for the summary
            print(f"live copy not read for the summary ({error})", file=sys.stderr)
    write_summary(summary_table(counts, live_rules, kept_rules))
    problems = floor_problems(counts)
    if problems:
        raise RuntimeError("a site fell below its floor: " + "; ".join(problems))

    if live_url:
        try:
            live = fetch(live_url)
            stamp = re.search(r"^! Generated-At: (\d+)$", live, re.M)
            age_hours = (time.time() - int(stamp.group(1))) / 3600 if stamp else 1e9
            # A scheduled run can replace a queued push deploy (one pending run per concurrency
            # group), so it also deploys whenever the live site was built from another commit.
            commit = re.search(r"^! Commit: (\S+)$", live, re.M)
            same_commit = commit is not None and commit.group(1) == COMMIT
            if same_commit and rules_of(live) == rules_of("\n".join(body)) and 0 <= age_hours < REBUILD_HOURS:
                print(f"unchanged, live copy {age_hours:.1f} h old: nothing to deploy", file=sys.stderr)
                return 3
        except Exception as error:  # a missing live copy just means deploy
            print(f"live copy not read ({error}); deploying", file=sys.stderr)

    header = [
        "! Crux list mirror: the lines of uBlock Origin filters and quick fixes, Brave first-party and",
        "! EasyList that name x.com, twitter.com, instagram.com, reddit.com, linkedin.com or mastodon.social.",
        "! Each source keeps its own licence (named below); built by tools/list-mirror/build.py.",
        f"! Generated-At: {int(time.time())}",
        f"! Commit: {COMMIT}",
    ]
    text = "\n".join(header + body) + "\n"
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
