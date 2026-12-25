#!/usr/bin/env python3
"""Packages Brave's two lists of tracking parameters for Crux's link cleaning.

  query-filter.json  what Brave removes by itself while browsing: used for links that are opened
  clean-urls.json    what Brave removes with "Copy clean link": used for links that are shared or copied

Both are MPL-2.0 (https://mozilla.org/MPL/2.0/), by Brave Software, from
https://github.com/brave/adblock-lists. The entries go into the asset unchanged; only white space is
left out and a notice added. Crux's own few names are in LinkCleaning.kt, not here.

Usage, from the root of the repository:
  python3 -I tools/link-cleaning/build.py                 fetches the two files at COMMIT
  python3 -I tools/link-cleaning/build.py --from FOLDER   uses copies already on disk

To update: set COMMIT and both sha256 values, run it, read the diff of the asset, run the unit tests.
"""

import hashlib
import json
import os
import re
import sys
import urllib.request

COMMIT = "da2714a1d53221a6377a8e4c939291646dc26673"  # 23 December 2026
FILES = {
    # file: (its key in the asset, sha256 of the file as published)
    "query-filter.json": ("opened", "cdea32cdabdabcadc737b87c75d4e6408850b6e09d506491b7fb278c11ee5f24"),
    "clean-urls.json": ("shared", "bda82d7cf6e62a61f03fd12f90c5f4eb09e8a1216ad92951fee84cd4ae2bf988"),
}
ADDRESS = "https://raw.githubusercontent.com/brave/adblock-lists/{commit}/brave-lists/{name}"
OUT = "app/src/main/assets/link-cleaning.json"
NOTICE = (
    "Tracking parameters from Brave's adblock-lists. This Source Code Form is subject to the terms of the "
    "Mozilla Public License, v. 2.0. If a copy of the MPL was not distributed with this file, You can "
    "obtain one at https://mozilla.org/MPL/2.0/."
)
# The only shape LinkCleaningRules.kt reads: scheme, host (any, one, or one and all below it), path.
PATTERN = re.compile(r"^(?:\*|https?)://(?:\*|(?:\*\.)?[a-z0-9.-]+)/\S*$")


def read(name, folder):
    if folder:
        with open(os.path.join(folder, name), "rb") as handle:
            return handle.read()
    with urllib.request.urlopen(ADDRESS.format(commit=COMMIT, name=name), timeout=30) as response:
        return response.read()


def checked_entries(name, data, sha256):
    """The entries of one file, or an error: a file that changed shape must be looked at first."""
    found = hashlib.sha256(data).hexdigest()
    if found != sha256:
        raise RuntimeError(f"{name}: sha256 is {found}, expected {sha256}")
    entries = json.loads(data)
    for entry in entries:
        if set(entry) != {"include", "exclude", "params"} or not entry["include"] or not entry["params"]:
            raise RuntimeError(f"{name}: an entry has another shape: {sorted(entry)}")
        for pattern in entry["include"] + entry["exclude"]:
            if not PATTERN.match(pattern):
                raise RuntimeError(f"{name}: cannot read the pattern {pattern}")
    return entries


def main():
    args = sys.argv[1:]
    folder = args[args.index("--from") + 1] if "--from" in args else None
    asset = {
        "notice": NOTICE,
        "source": f"https://github.com/brave/adblock-lists/tree/{COMMIT}/brave-lists",
        "commit": COMMIT,
    }
    for name, (key, sha256) in FILES.items():
        asset[key] = checked_entries(name, read(name, folder), sha256)
    text = json.dumps(asset, ensure_ascii=False, separators=(",", ":")) + "\n"
    with open(OUT, "w", encoding="utf-8", newline="\n") as handle:
        handle.write(text)
    print(f"wrote {OUT}: {len(text.encode('utf-8'))} bytes")
    return 0


if __name__ == "__main__":
    sys.exit(main())
