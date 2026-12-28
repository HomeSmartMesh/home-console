#!/usr/bin/env bash
# Builds the tunnel library on one CPU core, runs the unit tests and builds the signed release APK from ~/android/home-console.
# Then offers it to the app on Silent and uploads it to Google Drive. Set UPLOAD=no to skip both.
# Signs with ~/.android/debug.keystore. Keep that file: updates need the same key.
set -euo pipefail
. ~/android/env.sh
cd ~/android/home-console/android
export GO_HOME=~/android/go ANDROID_NDK_HOME=~/android/sdk/ndk/android-ndk-r30
nice -n 19 ionice -c3 env TEST=yes tunnel/build.sh app/src/main/jniLibs
nice -n 15 ionice -c3 ./gradlew --no-daemon --max-workers=2 --console=plain \
  -PhomeConsoleSignLocalRelease=true -PhomeConsoleReleaseResDir="$HOME/android/home-console-res" \
  :app:testDebugUnitTest :app:assembleRelease -x lintVitalRelease "$@"
ls -l "$PWD"/app/build/outputs/apk/release/*.apk
[ "${UPLOAD:-yes}" = no ] && exit
python3 ~/android/home-console/android/silent/publish_release.py
~/android/home-console/android/silent/upload-home-console.sh
