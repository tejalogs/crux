#!/usr/bin/env python3
"""Writes app/src/test/resources/site-rules-compat.json: for each released app version, the
tweak names and patch field names its site-rules parser accepts. A released parser rejects the
whole published file on any name it does not know, so SiteRulesCompatTest checks the live file
against this fixture.

Run once per release, from the repo root, BEFORE tagging, passing HEAD (the version-bump commit)
as the last argument, then commit the fixture and only then tag:
    python3 -I tools/site-rules-compat/extract.py v2.1.0 v2.1.1 v2.1.2 v2.2.0 v2.3.0 HEAD
Any commit-ish works (a tag, a sha, HEAD). The names are read from git (never from the working
tree), so they are what shipped. Until the fixture is regenerated, SiteRulesCompatTest treats the
current source as the entry for the current versionCode.
"""

import json
import re
import subprocess
import sys

OVERLAY = "app/src/main/java/org/crux/ui/screen/home/SiteRulesOverlay.kt"
TWEAKS = "app/src/main/java/org/crux/ui/screen/home/LiveWebTweaks.kt"
PROPERTIES = "fdroid.properties"
OUT = "app/src/test/resources/site-rules-compat.json"
ENUM_START = "enum class SiteTweak("
TWEAK_ENTRY = re.compile(r"^\s+([A-Z][A-Za-z0-9]*)\(LiveWebSite\.\w+")
FIELD_CONST = re.compile(r'^private const val FIELD_[A-Z_]+ = "(\w+)"', re.M)
VERSION_CODE = re.compile(r"^versionCode=(\d+)$", re.M)


def show(tag, path):
    return subprocess.run(
        ["git", "show", f"{tag}:{path}"], check=True, capture_output=True, text=True
    ).stdout


def tweak_names(source):
    """Enum entries are the lines of the form Name(LiveWebSite.Site...) after the enum header."""
    start = source.index(ENUM_START)
    names = []
    for line in source[start:].splitlines()[1:]:
        match = TWEAK_ENTRY.match(line)
        if match:
            names.append(match.group(1))
        elif line.startswith(");") or line.startswith("}"):
            break
    return names


def entry_for(tag):
    code = int(VERSION_CODE.search(show(tag, PROPERTIES)).group(1))
    names = tweak_names(show(tag, TWEAKS))
    fields = FIELD_CONST.findall(show(tag, OVERLAY))
    if not names or not fields:
        raise RuntimeError(f"{tag}: found {len(names)} tweaks and {len(fields)} fields")
    return str(code), {"tag": tag, "tweaks": sorted(names), "fields": sorted(fields)}


def main():
    tags = sys.argv[1:]
    if not tags:
        print(__doc__)
        return 2
    versions = {}
    for tag in tags:
        code, entry = entry_for(tag)
        if code in versions:
            # Usually HEAD passed before the version bump was committed: it would silently replace
            # the released version's entry with today's source.
            raise SystemExit(f"{tag} has versionCode {code}, same as {versions[code]['tag']}: commit the version bump first")
        versions[code] = entry
    with open(OUT, "w", encoding="utf-8") as handle:
        json.dump({"versions": versions}, handle, indent=2, sort_keys=True)
        handle.write("\n")
    print(f"wrote {OUT}: version codes {', '.join(sorted(versions))}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
