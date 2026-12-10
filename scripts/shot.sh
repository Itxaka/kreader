#!/usr/bin/env bash
# Usage: scripts/shot.sh <feature>   -> screenshots/<feature>.png from the running emulator/device.
# One file per feature (home, libraries, settings, reader-comic, ...): retake it when that screen changes.
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p screenshots
adb exec-out screencap -p > "screenshots/$1.png"
# keep the repo small: half width, palette PNG
if command -v magick >/dev/null; then magick "screenshots/$1.png" -resize 540x -strip -colors 128 "screenshots/$1.png"; fi
echo "screenshots/$1.png"
