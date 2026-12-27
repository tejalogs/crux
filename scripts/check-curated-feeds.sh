#!/usr/bin/env bash
# Checks that every suggested feed still answers, has items in it and is still being written.
# Run manually before each release:  scripts/check-curated-feeds.sh
# Or check addresses of your own:    scripts/check-curated-feeds.sh https://example.org/feed
#
# Reads the URLs from the Kotlin sources (BestReadsDirectory.kt and Curated*.kt). Fails on anything
# but status 200, on a body that is no feed, and on a feed without a single item. Warns, without
# failing, when the newest item is over 90 days old or carries no date. The Hacker News API URL must
# return a JSON array with something in it. Redirects are followed; each request has a 25 s limit.
# Needs curl and python3.
set -u

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
RSS_DIR="$ROOT/app/src/main/java/org/crux/rss"

if [ "$#" -gt 0 ]; then
  urls="$(printf '%s\n' "$@")"
else
  urls="$(grep -hoE '"https?://[^"]+"' "$RSS_DIR/BestReadsDirectory.kt" "$RSS_DIR"/Curated*.kt | tr -d '"' | sort -u)"
fi

if [ -z "$urls" ]; then
  echo "No feed URLs found under $RSS_DIR" >&2
  exit 2
fi

URLS="$urls" python3 - <<'PYTHON'
import html
import json
import os
import re
import subprocess
import sys
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
from email.utils import parsedate_to_datetime

HN_URL = "https://hacker-news.firebaseio.com/v0/beststories.json"
TIMEOUT_SECONDS = 25
STALE_DAYS = 90
AT_ONCE = 12
ACCEPT = "Accept: application/rss+xml, application/atom+xml, application/json, text/xml;q=0.9, */*;q=0.8"
# What the app's own requests say; some sites turn other names away.
USER_AGENT = "ktor-client"


def fetch(url):
    done = subprocess.run(
        ["curl", "-sSL", "--compressed", "--max-time", str(TIMEOUT_SECONDS), "-A", USER_AGENT, "-H", ACCEPT,
         "-w", "\n%{http_code}", url],
        capture_output=True,
    )
    body, _, code = done.stdout.rpartition(b"\n")
    # Read as text on purpose, and not as XML: the app also reads feeds with small mistakes in them.
    problem = done.stderr.decode("utf-8", "replace").strip()
    return code.decode("ascii", "replace"), body.decode("utf-8", "replace"), problem


def date_of(item):
    found = re.search(r"<(?:\w+:)?(?:pubDate|published|updated|date)\b[^>]*>(.*?)</", item, re.S | re.I)
    if not found:
        return None
    raw = html.unescape(re.sub(r"<!\[CDATA\[|\]\]>", "", found.group(1))).strip()
    for read in (parsedate_to_datetime, lambda text: datetime.fromisoformat(text.replace("Z", "+00:00"))):
        try:
            date = read(raw)
        except (TypeError, ValueError):
            continue
        return date if date.tzinfo else date.replace(tzinfo=timezone.utc)
    return None


def judge(url):
    code, body, problem = fetch(url)
    if code != "200":
        return "FAIL", f"{code} {problem}".strip()
    if url == HN_URL:
        try:
            stories = json.loads(body)
        except ValueError:
            stories = None
        if isinstance(stories, list) and stories:
            return "ok", f"{len(stories)} stories"
        return "FAIL", "not a JSON array with stories"
    if not re.search(r"<(?:\w+:)?(?:rss|feed|rdf)\b", body, re.I):
        return "FAIL", "no <rss/<feed/<rdf in body"
    items = re.findall(r"<(?:\w+:)?(item|entry)\b[^>]*>(.*?)</(?:\w+:)?\1>", body, re.S | re.I)
    if not items:
        return "FAIL", "no items"
    dates = [date for date in (date_of(item) for _, item in items) if date]
    if not dates:
        return "WARN", f"{len(items)} items, none with a date"
    age = (datetime.now(timezone.utc) - max(dates)).days
    return ("WARN" if age > STALE_DAYS else "ok"), f"{len(items)} items, newest {max(age, 0)} days old"


urls = os.environ["URLS"].split()
with ThreadPoolExecutor(AT_ONCE) as pool:
    results = list(zip(urls, pool.map(judge, urls)))
for url, (verdict, detail) in results:
    print(f"{verdict:<5} {url}  ({detail})")

failed = sum(verdict == "FAIL" for _, (verdict, _) in results)
warned = sum(verdict == "WARN" for _, (verdict, _) in results)
print(f"\n{len(results) - failed}/{len(results)} feeds ok, {warned} to look at")
sys.exit(1 if failed else 0)
PYTHON
