#!/usr/bin/env bash
# Uploads the built release APK to a private Google Drive folder, using the
# same rclone connection as the media library. Every upload
# replaces HomeApp.apk. The versioned files of older builds stay untouched.
set -euo pipefail
OUT=~/android/home-console/android/app/build/outputs/apk/release
DEST="flatshare-drive:Projects/home-automation/home-app"
VERSION=$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["elements"][0]["versionName"])' "$OUT/output-metadata.json")
~/.local/bin/rclone copyto "$OUT/app-release.apk" "$DEST/HomeApp.apk"
echo "Uploaded version $VERSION as HomeApp.apk to Google Drive: Projects/home-automation/home-app"
