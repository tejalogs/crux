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

# Every tag, release candidates included, must carry a higher versionCode than every other tag
# that has a properties file. Take the highest one rather than "the newest by name": git's
# version sort ranks v2.4.0-rc2 above v2.4.0, so name order can pick the wrong tag.
PREVIOUS_CODE=""
PREVIOUS_TAG=""
while read -r OTHER; do
  [[ "$OTHER" == "$TAG" ]] && continue
  OTHER_CODE=$(git show "$OTHER:$PROPS" 2>/dev/null | prop versionCode || true)
  if [[ "$OTHER_CODE" =~ ^[0-9]+$ ]] && { [[ -z "$PREVIOUS_CODE" ]] || (( OTHER_CODE > PREVIOUS_CODE )); }; then
    PREVIOUS_CODE="$OTHER_CODE"
    PREVIOUS_TAG="$OTHER"
  fi
done < <(git tag --list 'v*')
[[ -n "$PREVIOUS_TAG" ]] && echo "Highest earlier tag: $PREVIOUS_TAG with versionCode $PREVIOUS_CODE"

if [[ -n "$PREVIOUS_CODE" ]] && (( FILE_CODE <= PREVIOUS_CODE )); then
  fail "versionCode $FILE_CODE must be greater than $PREVIOUS_TAG's $PREVIOUS_CODE"
fi

# The site-rules compat fixture must cover the version being released, or later fixes files are
# never checked against this version's parser (docs/RELEASE_AND_PACKAGING.md, step 3).
COMPAT="app/src/test/resources/site-rules-compat.json"
python3 -I -c 'import json, sys; sys.exit(0 if sys.argv[2] in json.load(open(sys.argv[1]))["versions"] else 1)' "$COMPAT" "$FILE_CODE" \
  || fail "$COMPAT has no entry for versionCode $FILE_CODE: run tools/site-rules-compat/extract.py with HEAD before tagging"
echo "OK: $TAG matches versionName=$FILE_NAME, versionCode=$FILE_CODE"
