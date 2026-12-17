#!/usr/bin/env python3
"""Builds web/rules/list-lines.txt: the lines of Crux's four filter lists that name one of the
five sites Crux opens, so phones can fetch a few kilobytes often instead of about 1.4 MB.

The app re-checks every line with its own parser, so this filter only has to keep a superset of
what the app would keep from the full lists (the same test as isForOurSites in CommunityRules.kt).

Usage: build.py OUT_FILE [--live URL]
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

HOSTS = [
    "x.com", "twitter.com", "mobile.x.com", "mobile.twitter.com",
    "instagram.com", "www.instagram.com",
    "reddit.com", "www.reddit.com",
    "linkedin.com", "www.linkedin.com",
    "mastodon.social",
]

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

    body = []
    for source_id, url, licence, min_lines in SOURCES:
        lines = split_lines(fetch(url))
        if len(lines) < min_lines:
            raise RuntimeError(f"{source_id}: only {len(lines)} lines, not a filter list")
        kept = [l for l in lines if len(l) <= MAX_LINE_CHARS and not has_control(l) and for_our_sites(l)]
        body.append(f"! Source: {source_id} ({licence}) {url}")
        body.extend(dict.fromkeys(kept))
        print(f"{source_id}: kept {len(kept)} of {len(lines)} lines", file=sys.stderr)

    if len(rules_of("\n".join(body))) < MIN_KEPT:
        raise RuntimeError("too few rules kept; a list may have changed format")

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
