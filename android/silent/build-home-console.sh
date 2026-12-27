#!/usr/bin/env bash
# Runs the unit tests and builds the signed release APK from ~/android/home-console.
# Then offers it to the app on Silent and uploads it to Google Drive. Set UPLOAD=no to skip both.
# Signs with ~/.android/debug.keystore. Keep that file: updates need the same key.
set -euo pipefail
. ~/android/env.sh
cd ~/android/home-console/android
nice -n 15 ionice -c3 ./gradlew --no-daemon --max-workers=2 --console=plain \
  -PhomeConsoleSignLocalRelease=true -PhomeConsoleReleaseResDir="$HOME/android/home-console-res" \
  :app:testDebugUnitTest :app:assembleRelease -x lintVitalRelease "$@"
ls -l "$PWD"/app/build/outputs/apk/release/*.apk
[ "${UPLOAD:-yes}" = no ] && exit
python3 ~/android/home-console/android/silent/publish_release.py
~/android/home-console/android/silent/upload-home-console.sh
