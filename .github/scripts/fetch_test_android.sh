#!/usr/bin/env bash
# Puts the Android builds that the unit tests run on where Robolectric looks for them, so that no
# test has to download one. Maven Central now and then turns a shared CI runner away with "429 Too
# Many Requests"; Robolectric tries once and fails every test class, this script waits and tries again.
# Usage: fetch_test_android.sh [local Maven repository]
#
# After a Robolectric update, or a test for another Android version, change BUILDS to match. A build
# that is missing here is still downloaded by the tests themselves.
set -euo pipefail

REPOSITORY="${1:-$HOME/.m2/repository}"
# The second is Google's copy of Maven Central. Which one answers does not matter: every file must
# have the checksum below.
SOURCES="${CRUX_MAVEN_SOURCES:-https://repo1.maven.org/maven2 https://maven-central.storage-download.googleapis.com/maven2}"
FOLDER="org/robolectric/android-all-instrumented"

# version, then the SHA-512 of the jar: Android 15 (sdk 35) and Android 9 (sdk 28)
BUILDS=(
  "15-robolectric-13954326-i7 5fc64ffccf4788154162686b3966ddd63abea8326542c465e2a7f0129fc92770d0e1e8ddcfabd7f1500e491ec02e3b4104b9e51b61fccd9cf08006c9dc02987c"
  "9-robolectric-4913185-2-i7 24687b9ea919eb20f5e27e47274f2aa711e98eb332d4769d34044a3b4952a71393831d0a3f61ba726dc8fe220673a76138c11a0716f304999e5b029146fe88eb"
)

is_genuine() { [[ -f "$1" ]] && echo "$2  $1" | sha512sum --check --status; }

download() {
  local url="$1" file="$2"
  # curl waits longer after each refusal, and as long as the server asks for.
  curl --fail --silent --show-error --location --retry 6 --retry-max-time 180 --max-time 300 \
    --output "$file" "$url"
}

fetch() {
  local version="$1" sum="$2"
  local path="$FOLDER/$version/android-all-instrumented-$version.jar"
  local file="$REPOSITORY/$path" source
  if is_genuine "$file" "$sum"; then
    echo "$version: already here"
    return
  fi
  mkdir -p "$(dirname "$file")"
  for source in $SOURCES; do
    if download "$source/$path" "$file.part" && is_genuine "$file.part" "$sum"; then
      mv "$file.part" "$file"
      echo "$sum" > "$file.sha512"
      echo "$version: downloaded"
      return
    fi
    echo "$version: no usable file from $source" >&2
    rm -f "$file.part"
  done
  echo "ERROR: could not get $version" >&2
  return 1
}

for build in "${BUILDS[@]}"; do
  read -r version sum <<< "$build"
  fetch "$version" "$sum"
done
