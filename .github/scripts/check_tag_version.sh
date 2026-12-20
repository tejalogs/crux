#!/usr/bin/env bash
# Fails a tag build when the tag and fdroid.properties disagree, or the version code did not go up.
# Usage: check_tag_version.sh <tag, e.g. v2.4.0 or v2.4.0-rc1>
# Needs a full clone (fetch-depth 0) so earlier tags can be read.
set -euo pipefail

TAG="${1:?tag name}"
PROPS="fdroid.properties"

fail() { echo "ERROR: $*" >&2; exit 1; }
prop() { grep -E "^$1=" | head -n1 | cut -d= -f2 | tr -d ' \r'; }

TAG_VERSION="${TAG#v}"
# A pre-release tag such as v2.4.0-rc1 is compared by the part before the dash.
TAG_BASE="${TAG_VERSION%%-*}"
FILE_NAME=$(prop versionName < "$PROPS")
FILE_CODE=$(prop versionCode < "$PROPS")

[[ -n "$FILE_NAME" && -n "$FILE_CODE" ]] || fail "$PROPS has no versionName or versionCode"
[[ "$TAG_BASE" == "$FILE_NAME" ]] || fail "tag $TAG does not match versionName=$FILE_NAME in $PROPS"

# Compare with the newest earlier release (a different base version) that had a properties file.
PREVIOUS_CODE=""
while read -r OTHER; do
  [[ "$OTHER" == "$TAG" ]] && continue
  OTHER_BASE="${OTHER#v}"; OTHER_BASE="${OTHER_BASE%%-*}"
  [[ "$OTHER_BASE" == "$TAG_BASE" ]] && continue
  OTHER_CODE=$(git show "$OTHER:$PROPS" 2>/dev/null | prop versionCode || true)
  if [[ -n "$OTHER_CODE" ]]; then
    PREVIOUS_CODE="$OTHER_CODE"
    echo "Previous release $OTHER has versionCode $OTHER_CODE"
    break
  fi
done < <(git tag --list 'v*' --sort=-v:refname)

if [[ -n "$PREVIOUS_CODE" ]] && (( FILE_CODE <= PREVIOUS_CODE )); then
  fail "versionCode $FILE_CODE must be greater than the previous release's $PREVIOUS_CODE"
fi
echo "OK: $TAG matches versionName=$FILE_NAME, versionCode=$FILE_CODE"
