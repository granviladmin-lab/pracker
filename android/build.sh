#!/usr/bin/env bash
# Copies the tracker page into the app and builds the APK.
# Usage: ./build.sh            -> build
#        ./build.sh install    -> build and install on a USB-connected phone (adb)
set -euo pipefail
export JAVA_HOME="${JAVA_HOME:-$HOME/.local/share/mise/installs/java/temurin-21}"
cd "$(dirname "$0")"
cp ../index.html app/src/main/assets/index.html
./gradlew --quiet assembleDebug
mkdir -p out
cp app/build/outputs/apk/debug/app-debug.apk out/ProjectTracker.apk
echo "APK: $(pwd)/out/ProjectTracker.apk"
if [[ "${1:-}" == install ]]; then adb install -r out/ProjectTracker.apk; fi
