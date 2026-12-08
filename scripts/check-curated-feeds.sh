#!/usr/bin/env bash
# Checks that every curated RSS feed URL still answers 200 with a feed body.
# Run manually before each release:  scripts/check-curated-feeds.sh
#
# Reads the URLs from the Kotlin sources (CuratedRssDirectory in RssModels.kt and
# BestReadsDirectory.kt). The Hacker News API URL must return a JSON array; every other URL must
# return a body containing <rss, <feed or <rdf. Redirects are followed; each request has a 25 s limit.
set -u

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
RSS_DIR="$ROOT/app/src/main/java/org/crux/rss"
HN_URL="https://hacker-news.firebaseio.com/v0/beststories.json"
TIMEOUT=25

urls="$(grep -hoE '"https?://[^"]+"' "$RSS_DIR/RssModels.kt" "$RSS_DIR/BestReadsDirectory.kt" | tr -d '"' | sort -u)"

if [ -z "$urls" ]; then
  echo "No feed URLs found under $RSS_DIR" >&2
  exit 2
fi

tmp="$(mktemp)"
trap 'rm -f "$tmp"' EXIT
fail=0
total=0

while IFS= read -r url; do
  [ -z "$url" ] && continue
  total=$((total + 1))
  code="$(curl -sS -L --compressed --max-time "$TIMEOUT" -o "$tmp" -w '%{http_code}' -H 'Accept: application/rss+xml, application/atom+xml, application/json, text/xml;q=0.9, */*;q=0.8' "$url" 2>/dev/null || echo 000)"
  if [ "$code" != "200" ]; then
    echo "FAIL  $code  $url"
    fail=$((fail + 1))
    continue
  fi
  if [ "$url" = "$HN_URL" ]; then
    if head -c 64 "$tmp" | grep -q '\['; then
      echo "ok    $code  $url"
    else
      echo "FAIL  not a JSON array  $url"
      fail=$((fail + 1))
    fi
  elif grep -qiE '<(rss|feed|rdf)' "$tmp"; then
    echo "ok    $code  $url"
  else
    echo "FAIL  no <rss/<feed/<rdf in body  $url"
    fail=$((fail + 1))
  fi
done <<EOF_URLS
$urls
EOF_URLS

echo
echo "$((total - fail))/$total feeds ok"
[ "$fail" -eq 0 ]
