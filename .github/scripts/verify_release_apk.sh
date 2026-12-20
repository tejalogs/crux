#!/usr/bin/env bash
# Checks a built APK against the release tag and the properties file, using aapt2 only.
# Usage: verify_release_apk.sh <apk> <expected-version-name> <expected-version-code>
# Run it in CI after signing, or on a laptop against app/build/outputs/apk/release/*.apk.
# Needs AAPT2 (path to aapt2) or aapt2 on PATH.
set -euo pipefail

APK="${1:?apk path}"
EXPECTED_NAME="${2:?expected versionName}"
EXPECTED_CODE="${3:?expected versionCode}"
AAPT2="${AAPT2:-aapt2}"
EXPECTED_PACKAGE="org.crux.social"
# Components that may be reachable from other apps. Anything else exported is a leak
# (for example the Compose tooling PreviewActivity that once shipped by accident).
ALLOWED_EXPORTED="org.crux.MainActivity
org.crux.ui.screen.compose.ShortcutComposeActivity
org.crux.ui.screen.rss.AddRssSourceActivity
org.crux.common.ComposeTileService
org.crux.OpenLinkActivity
androidx.profileinstaller.ProfileInstallReceiver"

fail() { echo "ERROR: $*" >&2; exit 1; }

BADGING=$("$AAPT2" dump badging "$APK")
PACKAGE_LINE=$(echo "$BADGING" | grep -m1 '^package:')
echo "$PACKAGE_LINE"

field() { echo "$PACKAGE_LINE" | sed -n "s/.*[ :]$1='\([^']*\)'.*/\1/p" | head -n1; }
[[ "$(field name)" == "$EXPECTED_PACKAGE" ]] || fail "package is '$(field name)', expected $EXPECTED_PACKAGE"
[[ "$(field versionName)" == "$EXPECTED_NAME" ]] || fail "versionName is '$(field versionName)', expected $EXPECTED_NAME"
[[ "$(field versionCode)" == "$EXPECTED_CODE" ]] || fail "versionCode is '$(field versionCode)', expected $EXPECTED_CODE"

if echo "$BADGING" | grep -q 'application-debuggable'; then
  fail "release APK is debuggable"
fi

TREE=$("$AAPT2" dump xmltree --file AndroidManifest.xml "$APK")
EXPORTED=$(ALLOWED="$ALLOWED_EXPORTED" python3 -I - "$TREE" <<'PY'
import os, re, sys

COMPONENTS = {"activity", "activity-alias", "service", "receiver", "provider"}
allowed = set(os.environ["ALLOWED"].split())
lines = sys.argv[1].splitlines()

# aapt2 prints the manifest as an indented tree: "E:" opens an element, "A:" is an attribute.
components, current = [], None
for line in lines:
    indent = len(line) - len(line.lstrip())
    text = line.strip()
    if text.startswith("E:"):
        name = text.split()[1]
        if name in COMPONENTS:
            current = {"kind": name, "indent": indent, "name": None, "exported": None, "filter": False}
            components.append(current)
        elif current and indent > current["indent"]:
            if name == "intent-filter":
                current["filter"] = True
        else:
            current = None
    elif text.startswith("A:") and current and indent == current["indent"] + 2:
        match = re.match(r'A: (?:http://schemas.android.com/apk/res/android:)?(\w+)(?:\(0x[0-9a-f]+\))?=(?:"([^"]*)"|(true|false|\(type [^)]*\)\w+))', text)
        if match and match.group(1) == "name":
            current["name"] = match.group(2)
        elif match and match.group(1) == "exported":
            current["exported"] = match.group(3) in ("true", "(type 0x12)0xffffffff")

bad = []
for c in components:
    # With no explicit flag, an intent filter makes a component exported on older targets.
    exported = c["exported"] if c["exported"] is not None else c["filter"]
    if exported and c["name"] not in allowed:
        bad.append(c["name"])
print("\n".join(bad))
PY
)
if [[ -n "$EXPORTED" ]]; then
  echo "$EXPORTED" >&2
  fail "unexpected exported components (listed above)"
fi
echo "OK: $EXPECTED_PACKAGE $EXPECTED_NAME ($EXPECTED_CODE), not debuggable, exported components as expected"
