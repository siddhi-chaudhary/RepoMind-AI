#!/bin/sh
# Minimal Maven launcher: downloads the version in .mvn/wrapper/maven-wrapper.properties once.
# To replace it with the official Apache wrapper, run: mvn wrapper:wrapper
set -e
BASE=$(cd "$(dirname "$0")" && pwd)
URL=$(sed -n 's/^distributionUrl=//p' "$BASE/.mvn/wrapper/maven-wrapper.properties" | tr -d '\r')
NAME=$(basename "$URL" -bin.zip)
DEST="$HOME/.m2/repomind-wrapper"
if [ ! -x "$DEST/$NAME/bin/mvn" ]; then
  mkdir -p "$DEST"
  echo "Downloading $URL"
  curl -fsSL "$URL" -o "$DEST/$NAME.zip"
  unzip -oq "$DEST/$NAME.zip" -d "$DEST"
fi
exec "$DEST/$NAME/bin/mvn" -f "$BASE/pom.xml" "$@"
