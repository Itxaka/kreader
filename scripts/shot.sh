#!/usr/bin/env bash
# Usage: scripts/shot.sh <name>   -> screenshots/v<versionName>/<name>.png from the running emulator/device.
set -euo pipefail
cd "$(dirname "$0")/.."
V=$(grep -oP 'versionName = "\K[^"]+' app/build.gradle.kts)
mkdir -p "screenshots/v$V"
adb exec-out screencap -p > "screenshots/v$V/$1.png"
# keep the repo small: half width, palette PNG
if command -v magick >/dev/null; then magick "screenshots/v$V/$1.png" -resize 540x -strip -colors 128 "screenshots/v$V/$1.png"; fi
echo "screenshots/v$V/$1.png"
