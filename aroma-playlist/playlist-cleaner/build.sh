#!/usr/bin/env bash
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
OUT="${1:-$HERE/build/standalone}"
mkdir -p "$OUT/classes"
javac -encoding UTF-8 --release 8 -d "$OUT/classes" \
  "$HERE/src/main/java/il/morin/aromaplaylist/SongIdentity.java" \
  "$HERE/src/main/java/il/morin/aromaplaylist/PlaylistDeduplicator.java"
jar cf "$OUT/playlist-cleaner.jar" -C "$OUT/classes" .
